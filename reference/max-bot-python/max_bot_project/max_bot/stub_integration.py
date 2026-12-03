"""Заглушка общего слоя интеграции — ТОЛЬКО для разработки и демо без разработчика №2.

  python -m max_bot.stub_integration --port 8081 --bot-webhook http://localhost:8082 --secret XXX
Принимает заявки (идемпотентно по Idempotency-Key), пишет в requests.jsonl.
  POST /dev/fail?n=2        — следующие n запросов вернут 503 (проверка повторов)
  POST /dev/status          — {"external_request_id":..., "status":"in_progress"} → отправит webhook боту
"""
import argparse
import json
import threading
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

import requests

STATE = {"seen": {}, "fail": 0, "counter": 0}
LOCK = threading.Lock()


def make_handler(bot_webhook, secret, out_file):
    class H(BaseHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def _json(self, code, obj):
            b = json.dumps(obj, ensure_ascii=False).encode()
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(b)

        def _body(self):
            return json.loads(self.rfile.read(int(self.headers.get("Content-Length", "0"))) or b"{}")

        def do_POST(self):
            u = urlparse(self.path)
            if u.path == "/dev/fail":
                with LOCK:
                    STATE["fail"] = int(parse_qs(u.query).get("n", ["1"])[0])
                return self._json(200, {"fail": STATE["fail"]})
            if u.path == "/dev/status":
                d = self._body()
                r = requests.post(bot_webhook + "/webhooks/status", json=d, headers={"X-Webhook-Secret": secret})
                return self._json(r.status_code, r.json())
            if u.path == "/api/v1/requests":
                with LOCK:
                    if STATE["fail"] > 0:
                        STATE["fail"] -= 1
                        return self._json(503, {"error": "temporarily unavailable"})
                    key = self.headers.get("Idempotency-Key")
                    if not key:
                        return self._json(400, {"error": "Idempotency-Key required"})
                    if key in STATE["seen"]:
                        return self._json(200, {"external_ref": STATE["seen"][key], "duplicate": True})
                    STATE["counter"] += 1
                    ref = f"УК-{STATE['counter']:06d}"
                    STATE["seen"][key] = ref
                    with open(out_file, "a", encoding="utf-8") as f:
                        f.write(json.dumps({"ref": ref, **self._body()}, ensure_ascii=False) + "\n")
                return self._json(201, {"external_ref": ref, "duplicate": False})
            self._json(404, {})

    return H


if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    ap.add_argument("--port", type=int, default=8081)
    ap.add_argument("--bot-webhook", default="http://localhost:8082")
    ap.add_argument("--secret", default="")
    ap.add_argument("--out", default="requests.jsonl")
    a = ap.parse_args()
    ThreadingHTTPServer(("0.0.0.0", a.port), make_handler(a.bot_webhook, a.secret, a.out)).serve_forever()
