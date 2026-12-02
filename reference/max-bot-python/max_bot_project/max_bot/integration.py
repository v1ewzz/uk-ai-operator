"""Клиент общего слоя интеграции (контракт согласуется с разработчиком №2).

Предлагаемый интерфейс:
  POST {INTEGRATION_URL}/api/v1/requests
  Headers: Authorization: Bearer <token>, Idempotency-Key: <external_request_id>
  Body: заявка в общем формате (contract.py)
  201/200 -> {"request_id": "...", "external_ref": "УК-000123", "duplicate": false}
  400/422 -> данные не прошли проверку (повтор бессмысленен)
  5xx / сеть -> временная ошибка (повторять с тем же Idempotency-Key)
"""
import logging
from dataclasses import dataclass
from typing import Optional

import requests

log = logging.getLogger("integration")


@dataclass
class SubmitResult:
    ok: bool
    permanent: bool = False       # True — повторять нельзя
    ref: Optional[str] = None     # идентификатор заявки в целевой системе
    error: str = ""


class IntegrationClient:
    def __init__(self, base_url, token="", session=None):
        self.url = base_url.rstrip("/") + "/api/v1/requests"
        self.token = token
        self.s = session or requests.Session()

    def submit(self, payload: dict) -> SubmitResult:
        headers = {"Idempotency-Key": payload["external_request_id"]}
        if self.token:
            headers["Authorization"] = f"Bearer {self.token}"
        try:
            r = self.s.post(self.url, json=payload, headers=headers, timeout=15)
        except requests.RequestException as e:
            return SubmitResult(False, False, error=f"сеть: {e}")
        if r.status_code in (200, 201):
            try:
                j = r.json()
            except ValueError:
                return SubmitResult(False, False, error="ответ не JSON")
            ref = j.get("external_ref") or j.get("request_id")
            if not ref:
                return SubmitResult(False, False, error="нет идентификатора в ответе")
            return SubmitResult(True, ref=str(ref))
        if r.status_code in (400, 422):
            return SubmitResult(False, True, error=f"{r.status_code}: {r.text[:200]}")
        return SubmitResult(False, False, error=f"{r.status_code}: {r.text[:200]}")
