"""Приём обновлений статуса от интеграционного слоя (webhook).

POST /webhooks/status   Header: X-Webhook-Secret
Body: {"external_request_id": "...", "status": "in_progress", "comment": "..."}
"""
import hmac
import json
import logging
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

log = logging.getLogger("webhook")


def make_server(host, port, secret, on_status):
    class H(BaseHTTPRequestHandler):
        def log_message(self, *a):
            pass

        def _reply(self, code, body=b"{}"):
            self.send_response(code)
            self.send_header("Content-Type", "application/json")
            self.end_headers()
            self.wfile.write(body)

        def do_POST(self):
            if self.path != "/webhooks/status":
                return self._reply(404)
            if secret and not hmac.compare_digest(self.headers.get("X-Webhook-Secret", ""), secret):
                return self._reply(401)
            try:
                n = int(self.headers.get("Content-Length", "0"))
                data = json.loads(self.rfile.read(n) or b"{}")
                ext_id, status = data["external_request_id"], data["status"]
            except (ValueError, KeyError):
                return self._reply(400)
            try:
                sent = on_status(ext_id, status, data.get("comment"))
            except Exception:
                log.exception("on_status")
                return self._reply(500)
            self._reply(200, json.dumps({"notified": bool(sent)}).encode())

    return ThreadingHTTPServer((host, port), H)
