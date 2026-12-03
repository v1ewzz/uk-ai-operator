"""Точка входа: long polling MAX + webhook статусов + фоновая повторная отправка.

Запуск:  python -m max_bot.bot
"""
import logging
import threading
import time

from .config import load_config
from .dialog import Dialog
from .integration import IntegrationClient
from .llm import build_llm
from .max_client import MaxApiError, MaxClient
from .status_webhook import make_server
from .store import Store

log = logging.getLogger("bot")


def parse_update(u):
    """Приводит update MAX к простому виду. None — если событие не нужно обрабатывать."""
    t = u.get("update_type")
    if t == "bot_started":
        user = u.get("user") or {}
        return {"type": "start", "key": f"start:{user.get('user_id')}:{u.get('timestamp')}",
                "user_id": user.get("user_id"), "chat_id": u.get("chat_id"), "name": user.get("name")}
    if t == "message_created":
        m = u.get("message") or {}
        sender = m.get("sender") or {}
        if sender.get("is_bot"):
            return None
        body = m.get("body") or {}
        return {"type": "text", "key": f"msg:{body.get('mid')}", "user_id": sender.get("user_id"),
                "chat_id": (m.get("recipient") or {}).get("chat_id"),
                "name": sender.get("name") or sender.get("first_name"), "text": body.get("text")}
    if t == "message_callback":
        cb = u.get("callback") or {}
        user = cb.get("user") or {}
        return {"type": "callback", "key": f"cb:{cb.get('callback_id')}", "user_id": user.get("user_id"),
                "chat_id": ((u.get("message") or {}).get("recipient") or {}).get("chat_id"),
                "name": user.get("name"), "payload": cb.get("payload"), "callback_id": cb.get("callback_id")}
    return None


def handle_update(ev, store, dialog, max_client):
    if ev is None or ev.get("user_id") is None:
        return
    if not store.first_time(ev["key"]):  # повторная доставка того же события
        return
    try:
        if ev["type"] == "start":
            dialog.on_start(ev["user_id"], ev["chat_id"], ev["name"])
        elif ev["type"] == "text":
            dialog.on_text(ev["user_id"], ev["chat_id"], ev["name"], ev["text"])
        elif ev["type"] == "callback":
            note = dialog.on_callback(ev["user_id"], ev["chat_id"], ev["name"], ev["payload"])
            try:
                max_client.answer_callback(ev["callback_id"], note or None)
            except MaxApiError as e:
                log.warning("answer_callback: %s", e)
    except Exception:
        log.exception("Ошибка обработки события %s", ev.get("key"))
        try:
            max_client.send_message("Произошла ошибка. Попробуйте написать ещё раз чуть позже.",
                                    **_target(ev["user_id"], ev["chat_id"]))
        except Exception:
            pass


def _target(user_id, chat_id):
    return {"chat_id": chat_id} if chat_id else {"user_id": user_id}


def main():
    cfg = load_config()
    logging.basicConfig(level=cfg.log_level, format="%(asctime)s %(levelname)s %(name)s: %(message)s")
    if not cfg.max_token:
        raise SystemExit("Не задан MAX_BOT_TOKEN")
    store = Store(cfg.db_path)
    mx = MaxClient(cfg.max_token, cfg.max_base)

    def send(user_id, chat_id, text, buttons=None):
        try:
            mx.send_message(text, buttons=buttons, **_target(user_id, chat_id))
        except MaxApiError as e:
            log.error("Не удалось отправить сообщение жителю %s: %s", user_id, e)

    dialog = Dialog(store, build_llm(cfg), IntegrationClient(cfg.integration_url, cfg.integration_token), send)

    srv = make_server(cfg.webhook_host, cfg.webhook_port, cfg.webhook_secret, dialog.on_status_update)
    threading.Thread(target=srv.serve_forever, daemon=True).start()

    def retry_loop():
        while True:
            time.sleep(15)
            try:
                dialog.retry_pending()
            except Exception:
                log.exception("retry_loop")
    threading.Thread(target=retry_loop, daemon=True).start()

    log.info("Бот запущен, polling MAX")
    marker = store.kv_get("marker")
    while True:
        try:
            updates, new_marker = mx.get_updates(marker)
        except MaxApiError as e:
            log.error("get_updates: %s", e)
            time.sleep(5)
            continue
        for u in updates:
            handle_update(parse_update(u), store, dialog, mx)
        if new_marker is not None and new_marker != marker:
            marker = new_marker
            store.kv_set("marker", marker)


if __name__ == "__main__":
    main()
