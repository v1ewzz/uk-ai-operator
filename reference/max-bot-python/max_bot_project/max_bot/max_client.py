"""Тонкий клиент MAX Bot API (long polling + отправка сообщений).

ВАЖНО: форматы запросов собраны по публичной документации (dev.max.ru); перед
демо их нужно проверить на живом боте (задача №1 из ТЗ) — см. README, раздел «Что проверить».
"""
import logging
import time

import requests

log = logging.getLogger("max")
UPDATE_TYPES = ("message_created", "message_callback", "bot_started")


class MaxApiError(Exception):
    def __init__(self, status, body=""):
        super().__init__(f"MAX API {status}: {body}")
        self.status = status


class MaxClient:
    def __init__(self, token, base_url="https://platform-api.max.ru", session=None):
        self.base = base_url.rstrip("/")
        self.s = session or requests.Session()
        self.s.headers["Authorization"] = token  # токен бота передаётся в заголовке, без "Bearer"

    def _request(self, method, path, *, params=None, json=None, timeout=15, retries=3):
        last = None
        for attempt in range(retries):
            try:
                r = self.s.request(method, self.base + path, params=params, json=json, timeout=timeout)
            except requests.RequestException as e:
                last = e
                time.sleep(min(2 ** attempt, 8))
                continue
            if r.status_code == 429 or r.status_code >= 500:
                last = MaxApiError(r.status_code, r.text[:200])
                time.sleep(min(2 ** attempt, 8))
                continue
            if r.status_code >= 400:
                raise MaxApiError(r.status_code, r.text[:300])
            return r.json() if r.content else {}
        raise MaxApiError(0, f"недоступно после {retries} попыток: {last}")

    def me(self):
        return self._request("GET", "/me")

    def get_updates(self, marker=None, timeout=30):
        params = {"timeout": timeout, "limit": 100, "types": ",".join(UPDATE_TYPES)}
        if marker is not None:
            params["marker"] = marker
        data = self._request("GET", "/updates", params=params, timeout=timeout + 10, retries=1)
        return data.get("updates", []), data.get("marker")

    def send_message(self, text, *, user_id=None, chat_id=None, buttons=None):
        """buttons: список рядов [[(текст, payload), ...], ...] — inline-клавиатура."""
        if (user_id is None) == (chat_id is None):
            raise ValueError("нужен ровно один из user_id / chat_id")
        params = {"chat_id": chat_id} if chat_id is not None else {"user_id": user_id}
        body = {"text": text[:4000]}
        if buttons:
            body["attachments"] = [{
                "type": "inline_keyboard",
                "payload": {"buttons": [[{"type": "callback", "text": t, "payload": p} for t, p in row]
                                        for row in buttons]},
            }]
        return self._request("POST", "/messages", params=params, json=body)

    def answer_callback(self, callback_id, notification=None):
        body = {"notification": notification} if notification else {}
        return self._request("POST", "/answers", params={"callback_id": callback_id}, json=body)
