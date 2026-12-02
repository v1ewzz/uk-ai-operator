"""Общий формат заявки (черновик контракта, согласуется с разработчиком №2).

Принципы:
- неизвестное значение = null, а не выдуманное;
- что именно не подтверждено жителем — в metadata.unconfirmed_fields;
- external_request_id создаётся ОДИН раз и используется при всех повторах
  (это ключ идемпотентности для защиты от дублей).
"""
import datetime as dt
import uuid

SOURCES = ("max", "phone", "web", "email", "mobile_app")
CATEGORIES = ("plumbing", "heating", "electricity", "elevator", "cleaning", "yard", "intercom", "other")
PRIORITIES = ("low", "normal", "high", "emergency")
# Категории про общедомовое имущество: номер квартиры не нужен.
COMMON_AREA = {"elevator", "cleaning", "yard", "intercom"}

CATEGORY_RU = {
    "plumbing": "Сантехника / водоснабжение",
    "heating": "Отопление",
    "electricity": "Электрика",
    "elevator": "Лифт",
    "cleaning": "Уборка",
    "yard": "Двор / придомовая территория",
    "intercom": "Домофон",
    "other": "Другое",
}
PRIORITY_RU = {"low": "низкая", "normal": "обычная", "high": "высокая", "emergency": "аварийная"}


def new_request_id() -> str:
    return str(uuid.uuid4())


def utc_now_iso() -> str:
    return dt.datetime.now(dt.timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def build_request(*, external_request_id, source, contact, name, phone, address, apartment,
                  category, description, priority, session_id, raw_messages, unconfirmed_fields):
    return {
        "external_request_id": external_request_id,
        "source": source,
        "created_at": utc_now_iso(),
        "resident": {"name": name, "contact": contact, "phone": phone},
        "property": {"address": address, "apartment": apartment},
        "category": category,
        "description": description,
        "priority": priority,
        "transcript": None,  # для телефона; для MAX — см. metadata.raw_messages
        "attachments": [],
        "metadata": {
            "channel_session_id": session_id,
            "raw_messages": raw_messages,
            "unconfirmed_fields": sorted(unconfirmed_fields),
        },
    }


def validate_request(d: dict) -> list:
    """Возвращает список ошибок (пусто — заявка корректна)."""
    errs = []
    for k in ("external_request_id", "source", "created_at", "category", "description", "priority"):
        if not d.get(k):
            errs.append(f"missing:{k}")
    if d.get("source") not in SOURCES:
        errs.append("bad:source")
    if d.get("category") not in CATEGORIES:
        errs.append("bad:category")
    if d.get("priority") not in PRIORITIES:
        errs.append("bad:priority")
    if not (d.get("resident") or {}).get("contact"):
        errs.append("missing:resident.contact")
    unconf = set((d.get("metadata") or {}).get("unconfirmed_fields") or [])
    prop = d.get("property") or {}
    if not prop.get("address") and "address" not in unconf:
        errs.append("missing:property.address")
    if (not prop.get("apartment") and "apartment" not in unconf
            and d.get("category") not in COMMON_AREA):
        errs.append("missing:property.apartment")
    return errs
