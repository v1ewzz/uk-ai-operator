"""Диалог с жителем: сбор сведений, проверка, подтверждение, отправка заявки, статусы."""
import json
import logging
import re

from . import extraction as ex
from .contract import (CATEGORY_RU, COMMON_AREA, PRIORITY_RU, build_request, new_request_id, validate_request)
from .llm import LLMError

log = logging.getLogger("dialog")

MAX_TRIES = {"address": 3, "apartment": 2}
STATUS_RU = {
    "new": "принята и ожидает обработки", "accepted": "принята", "in_progress": "взята в работу",
    "done": "выполнена", "completed": "выполнена", "rejected": "отклонена", "cancelled": "отменена",
    "needs_info": "требует уточнений",
}
EMERGENCY_NOTE = ("⚠️ Если есть угроза жизни или здоровью (запах газа, пожар, искрит проводка, человек "
                  "застрял в лифте), сразу позвоните по номеру 112.")
GREETING = ("Здравствуйте! Я помогу оформить обращение в управляющую компанию. "
            "Опишите проблему одним сообщением: что случилось, адрес и номер квартиры.")
BACKOFF = [30, 60, 120, 300, 600, 1800]  # секунды между повторами отправки в интеграцию
MAX_ATTEMPTS = 30


def new_session(name=None):
    return {"stage": "collecting", "name": name, "texts": [], "awaiting": None, "tries": {},
            "draft": {"address": None, "apartment": None, "description": None,
                      "category": None, "priority": None, "phone": None},
            "unconfirmed": [], "external_request_id": None}


def _has_problem_text(text, found):
    """Есть ли в сообщении смысловой текст помимо адреса/квартиры/телефона."""
    rest = text
    for k in ("address", "apartment", "phone"):
        v = found.get(k)
        if v:
            rest = re.sub(re.escape(str(v)), " ", rest, flags=re.I)
    rest = re.sub(r"\b(?:ул|улица|дом|д|кв|квартира|квартире|корп|к|тел)\b\.?", " ", rest, flags=re.I)
    return len(re.findall(r"[А-Яа-яЁёA-Za-z]{3,}", rest)) >= 2


class Dialog:
    def __init__(self, store, llm, integration, send):
        """send(user_id, chat_id, text, buttons=None) — отправка сообщения жителю (инъекция для тестов)."""
        self.store, self.llm, self.integration, self.send = store, llm, integration, send

    # ---------- входящие события ----------
    def on_start(self, user_id, chat_id, name=None):
        self.store.save_session(user_id, chat_id, new_session(name))
        self.send(user_id, chat_id, GREETING)

    def on_text(self, user_id, chat_id, name, text):
        text = (text or "").strip()
        if not text:
            return self.send(user_id, chat_id, "Пока я понимаю только текстовые сообщения. Опишите проблему словами.")
        low = ex.norm(text)
        if low in ("/start", "start"):
            return self.on_start(user_id, chat_id, name)
        if low in ("отмена", "/cancel", "отменить"):
            self.store.save_session(user_id, chat_id, new_session(name))
            return self.send(user_id, chat_id, "Хорошо, обращение отменено. Напишите, если понадобится помощь.")
        if low in ("статус", "/status", "где моя заявка", "какой статус"):
            return self._send_status(user_id, chat_id)

        s = self.store.get_session(user_id) or new_session(name)
        s["name"] = s.get("name") or name

        if s["stage"] == "confirming":
            if ex.is_yes(text):
                return self._submit(user_id, chat_id, s)
            if ex.is_no(text):
                s["stage"] = "collecting"
                self.store.save_session(user_id, chat_id, s)
                return self.send(user_id, chat_id, "Что нужно исправить? Напишите верные данные.")
            s["stage"] = "collecting"  # любой другой текст — правка заявки
        elif s["stage"] == "submitted":
            s = new_session(name)  # начало нового обращения

        s["texts"].append(text)
        self._update_draft(s, text)
        self._advance(user_id, chat_id, s)

    def on_callback(self, user_id, chat_id, name, payload):
        """Возвращает текст уведомления для answer_callback."""
        s = self.store.get_session(user_id)
        if payload == "confirm":
            if s and s.get("stage") == "confirming":
                self._submit(user_id, chat_id, s)
                return "Отправляю…"
            return "Заявка уже обработана"
        if payload == "edit":
            if s:
                s["stage"] = "collecting"
                self.store.save_session(user_id, chat_id, s)
            self.send(user_id, chat_id, "Что нужно исправить? Напишите верные данные.")
            return "Хорошо"
        if payload == "cancel":
            self.store.save_session(user_id, chat_id, new_session(name))
            self.send(user_id, chat_id, "Обращение отменено.")
            return "Отменено"
        return ""

    # ---------- разбор сообщения ----------
    def _update_draft(self, s, text):
        d = s["draft"]
        all_text = "\n".join(s["texts"])
        found = {"address": None, "apartment": None, "phone": None, "description": None,
                 "category": None, "priority": None}

        # 1) быстрые детерминированные ответы на заданный вопрос
        if s["awaiting"] == "apartment" and ex.norm(text).replace(" ", "").isalnum() and any(c.isdigit() for c in text) and len(text) <= 6:
            found["apartment"] = "".join(ch for ch in text if ch.isdigit())

        # 2) LLM (с проверкой), при сбое — regex
        try:
            raw = self.llm.extract(text, {k: v for k, v in d.items() if v}, s["texts"][:-1])
            llm_res = ex.clean_llm_result(raw, all_text)
        except LLMError as e:
            log.warning("LLM недоступна, regex-режим: %s", e)
            llm_res = {}
        rx = ex.regex_extract(text)
        for k in ("address", "apartment", "phone", "description", "category", "priority"):
            found[k] = found[k] or llm_res.get(k) or rx.get(k)

        # 3) если ждали адрес и ничего не нашли — короткий ответ с цифрой считаем адресом (это слова жителя)
        if s["awaiting"] == "address" and not found["address"] and any(c.isdigit() for c in text) and len(text) <= 80:
            found["address"] = text.strip()

        for k in ("address", "apartment", "phone"):
            if found[k]:
                d[k] = found[k]
        # описание: берём найденное; если нет и описания ещё нет — исходный текст (если это не просто ответ на вопрос)
        if found["description"]:
            d["description"] = found["description"]
        elif not d["description"] and s["awaiting"] in (None, "description") and _has_problem_text(text, found):
            d["description"] = text[:500]
        d["category"] = found["category"] or d["category"] or ex.guess_category(all_text)
        d["priority"] = ex.max_priority(found["priority"] or d["priority"], ex.rule_priority(all_text))

    def _missing(self, s):
        d, miss = s["draft"], []
        if not d["description"]:
            miss.append("description")
        if not d["address"] and "address" not in s["unconfirmed"]:
            miss.append("address")
        if (not d["apartment"] and "apartment" not in s["unconfirmed"] and d["category"] not in COMMON_AREA):
            miss.append("apartment")
        return miss

    def _advance(self, user_id, chat_id, s):
        miss = self._missing(s)
        # не мучаем жителя бесконечно: после лимита попыток помечаем поле «не подтверждено»
        for f in list(miss):
            if f in MAX_TRIES:
                if s["awaiting"] == f:
                    s["tries"][f] = s["tries"].get(f, 0) + 1
                if s["tries"].get(f, 0) >= MAX_TRIES[f]:
                    s["unconfirmed"].append(f)
                    miss.remove(f)
        if miss:
            f = miss[0]
            s["awaiting"] = f
            s["tries"].setdefault(f, 0)
            q = {"description": "Опишите, пожалуйста, что случилось.",
                 "address": "Укажите адрес: улицу и номер дома.",
                 "apartment": "В какой квартире проблема? Напишите номер квартиры."}[f]
            if s["tries"][f] > 0:
                q = "Не удалось разобрать ответ. " + q
            self.store.save_session(user_id, chat_id, s)
            return self.send(user_id, chat_id, q)
        s["awaiting"] = None
        s["stage"] = "confirming"
        self.store.save_session(user_id, chat_id, s)
        self.send(user_id, chat_id, self._summary(s),
                  buttons=[[("✅ Да, отправить", "confirm")], [("✏️ Исправить", "edit"), ("✖ Отмена", "cancel")]])

    def _summary(self, s):
        d = s["draft"]
        addr = d["address"] or "не указан (уточнит диспетчер)"
        if d["apartment"]:
            addr += f", кв. {d['apartment']}"
        elif "apartment" in s["unconfirmed"]:
            addr += ", квартира не указана"
        lines = ["Проверьте заявку:", f"📍 Адрес: {addr}", f"🔧 Проблема: {d['description']}",
                 f"🏷 Категория: {CATEGORY_RU[d['category']]}", f"⏱ Срочность: {PRIORITY_RU[d['priority']]}",
                 "", "Всё верно? Нажмите «Да» или напишите, что исправить."]
        if d["priority"] == "emergency":
            lines += ["", EMERGENCY_NOTE]
        return "\n".join(lines)

    # ---------- отправка заявки ----------
    def _submit(self, user_id, chat_id, s):
        d = s["draft"]
        if s["external_request_id"] is None:  # создаётся один раз → идемпотентность при повторах
            s["external_request_id"] = new_request_id()
        ext_id = s["external_request_id"]
        if self.store.get_request(ext_id) is None:
            req = build_request(
                external_request_id=ext_id, source="max", contact=f"max:{user_id}", name=s.get("name"),
                phone=d["phone"], address=d["address"], apartment=d["apartment"], category=d["category"],
                description=d["description"], priority=d["priority"], session_id=f"max:{chat_id or user_id}",
                raw_messages=s["texts"], unconfirmed_fields=s["unconfirmed"])
            errs = validate_request(req)
            if errs:
                log.error("Заявка не прошла локальную проверку: %s", errs)
                return self.send(user_id, chat_id, "Не хватает данных для заявки. Опишите проблему и адрес ещё раз.")
            self.store.add_request(ext_id, user_id, chat_id, req)  # сначала в outbox, потом отправка
        s["stage"] = "submitted"
        self.store.save_session(user_id, chat_id, s)
        self._try_send(self.store.get_request(ext_id), first_attempt=True)

    def _try_send(self, row, first_attempt=False):
        ext_id, user_id, chat_id = row["external_request_id"], row["user_id"], row["chat_id"]
        res = self.integration.submit(json.loads(row["payload"]))
        if res.ok:
            self.store.mark_accepted(ext_id, res.ref)
            return self.send(user_id, chat_id,
                             f"✅ Заявка принята. Номер: {res.ref}.\nКогда статус изменится, я сообщу. "
                             f"Чтобы узнать статус сейчас, напишите «статус».")
        if res.permanent:
            self.store.mark_failed(ext_id, res.error)
            log.error("Интеграция отклонила заявку %s: %s", ext_id, res.error)
            return self.send(user_id, chat_id, "⚠️ Не удалось оформить заявку: данные не приняты системой. "
                             "Диспетчер уже уведомлён о проблеме. Попробуйте позже или позвоните в УК.")
        attempts = row["attempts"] + 1
        if attempts >= MAX_ATTEMPTS:
            self.store.mark_failed(ext_id, res.error)
            log.error("Заявка %s не доставлена за %s попыток", ext_id, attempts)
            return self.send(user_id, chat_id, "⚠️ Не удалось зарегистрировать заявку. Пожалуйста, позвоните в УК.")
        self.store.bump_attempt(ext_id, res.error, BACKOFF[min(attempts - 1, len(BACKOFF) - 1)])
        if first_attempt:  # честно: заявка НЕ зарегистрирована
            self.send(user_id, chat_id, "⏳ Сейчас не удаётся зарегистрировать заявку — система временно недоступна. "
                      "Я сохранил ваше обращение и повторю отправку автоматически. Номер пришлю, как только заявка "
                      "будет зарегистрирована.")

    def retry_pending(self):
        """Вызывается периодически: повторная отправка сохранённых заявок."""
        n = 0
        for row in self.store.due_requests():
            try:
                self._try_send(row)
                n += 1
            except Exception:
                log.exception("retry %s", row["external_request_id"])
        return n

    # ---------- статусы ----------
    def _send_status(self, user_id, chat_id):
        r = self.store.last_request_for_user(user_id)
        if not r:
            return self.send(user_id, chat_id, "У вас пока нет оформленных заявок.")
        if r["status"] == "pending":
            return self.send(user_id, chat_id, "Заявка сохранена, но ещё не зарегистрирована в системе — повторяю отправку.")
        if r["status"] == "failed":
            return self.send(user_id, chat_id, "Заявку не удалось зарегистрировать. Позвоните в УК.")
        known = self.store.kv_get(f"status:{r['external_request_id']}")
        label = STATUS_RU.get(known, known) if known else "принята"
        return self.send(user_id, chat_id, f"Заявка {r['external_ref']}: {label}.")

    def on_status_update(self, ext_id, status, comment=None):
        """Вызывается из webhook интеграционного слоя. Возвращает True, если уведомление отправлено."""
        row = self.store.get_request(ext_id)
        if not row:
            log.warning("статус для неизвестной заявки %s", ext_id)
            return False
        self.store.kv_set(f"status:{ext_id}", status)
        if not self.store.record_status(ext_id, status):
            return False  # повтор того же статуса
        label = STATUS_RU.get(status, status)
        text = f"Статус вашей заявки {row['external_ref'] or ''}: {label}."
        if comment:
            text += f"\nКомментарий: {comment}"
        self.send(row["user_id"], row["chat_id"], text)
        return True
