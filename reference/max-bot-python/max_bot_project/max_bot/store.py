"""SQLite-хранилище: сессии диалогов, дедупликация обновлений, заявки (outbox), статусы."""
import json
import sqlite3
import threading
import time


class Store:
    def __init__(self, path=":memory:"):
        self.db = sqlite3.connect(path, check_same_thread=False)
        self.db.row_factory = sqlite3.Row
        self.lock = threading.RLock()
        with self.lock:
            self.db.executescript("""
            CREATE TABLE IF NOT EXISTS kv(k TEXT PRIMARY KEY, v TEXT);
            CREATE TABLE IF NOT EXISTS sessions(user_id INTEGER PRIMARY KEY, chat_id INTEGER, state TEXT, updated REAL);
            CREATE TABLE IF NOT EXISTS seen(key TEXT PRIMARY KEY, ts REAL);
            CREATE TABLE IF NOT EXISTS requests(
                external_request_id TEXT PRIMARY KEY, user_id INTEGER, chat_id INTEGER, payload TEXT,
                status TEXT, external_ref TEXT, attempts INTEGER DEFAULT 0, next_attempt REAL DEFAULT 0,
                last_error TEXT, created REAL, updated REAL);
            CREATE TABLE IF NOT EXISTS status_events(external_request_id TEXT, status TEXT, ts REAL,
                PRIMARY KEY(external_request_id, status));
            """)

    # --- kv ---
    def kv_get(self, k, default=None):
        with self.lock:
            r = self.db.execute("SELECT v FROM kv WHERE k=?", (k,)).fetchone()
        return json.loads(r["v"]) if r else default

    def kv_set(self, k, v):
        with self.lock:
            self.db.execute("INSERT OR REPLACE INTO kv VALUES(?,?)", (k, json.dumps(v)))
            self.db.commit()

    # --- sessions ---
    def get_session(self, user_id):
        with self.lock:
            r = self.db.execute("SELECT state FROM sessions WHERE user_id=?", (user_id,)).fetchone()
        return json.loads(r["state"]) if r else None

    def save_session(self, user_id, chat_id, state):
        with self.lock:
            self.db.execute("INSERT OR REPLACE INTO sessions VALUES(?,?,?,?)",
                            (user_id, chat_id, json.dumps(state, ensure_ascii=False), time.time()))
            self.db.commit()

    # --- дедупликация входящих обновлений ---
    def first_time(self, key) -> bool:
        with self.lock:
            cur = self.db.execute("INSERT OR IGNORE INTO seen VALUES(?,?)", (key, time.time()))
            self.db.commit()
            return cur.rowcount == 1

    # --- заявки ---
    def add_request(self, ext_id, user_id, chat_id, payload):
        with self.lock:
            self.db.execute(
                "INSERT OR IGNORE INTO requests(external_request_id,user_id,chat_id,payload,status,created,updated)"
                " VALUES(?,?,?,?,?,?,?)",
                (ext_id, user_id, chat_id, json.dumps(payload, ensure_ascii=False), "pending", time.time(), time.time()))
            self.db.commit()

    def get_request(self, ext_id):
        with self.lock:
            r = self.db.execute("SELECT * FROM requests WHERE external_request_id=?", (ext_id,)).fetchone()
        return dict(r) if r else None

    def mark_accepted(self, ext_id, ref):
        with self.lock:
            self.db.execute("UPDATE requests SET status='accepted', external_ref=?, updated=? WHERE external_request_id=?",
                            (ref, time.time(), ext_id))
            self.db.commit()

    def mark_failed(self, ext_id, err):
        with self.lock:
            self.db.execute("UPDATE requests SET status='failed', last_error=?, updated=? WHERE external_request_id=?",
                            (str(err)[:500], time.time(), ext_id))
            self.db.commit()

    def bump_attempt(self, ext_id, err, delay):
        with self.lock:
            self.db.execute(
                "UPDATE requests SET attempts=attempts+1, last_error=?, next_attempt=?, updated=? WHERE external_request_id=?",
                (str(err)[:500], time.time() + delay, time.time(), ext_id))
            self.db.commit()

    def due_requests(self, now=None):
        now = now or time.time()
        with self.lock:
            rows = self.db.execute(
                "SELECT * FROM requests WHERE status='pending' AND next_attempt<=? ORDER BY created", (now,)).fetchall()
        return [dict(r) for r in rows]

    def last_request_for_user(self, user_id):
        with self.lock:
            r = self.db.execute("SELECT * FROM requests WHERE user_id=? ORDER BY created DESC LIMIT 1",
                                (user_id,)).fetchone()
        return dict(r) if r else None

    def record_status(self, ext_id, status) -> bool:
        """True, если такой статус для заявки приходит впервые (защита от повторных webhook)."""
        with self.lock:
            cur = self.db.execute("INSERT OR IGNORE INTO status_events VALUES(?,?,?)", (ext_id, status, time.time()))
            self.db.commit()
            return cur.rowcount == 1
