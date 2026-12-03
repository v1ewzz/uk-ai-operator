"""Проверка результата LLM («заземление») и запасной разбор без LLM.

Главное правило: любое значение адреса, квартиры, телефона и описания должно
подтверждаться текстом, который житель реально написал. Иначе — отбрасывается.
"""
import re

from .contract import CATEGORIES, PRIORITIES

ADDR_STOP = {"ул", "улица", "дом", "пр", "проспект", "пер", "переулок", "корп", "корпус", "кв",
             "квартира", "бул", "бульвар", "наб", "набережная", "шоссе", "площадь", "город"}


def norm(s: str) -> str:
    return re.sub(r"\s+", " ", (s or "").lower().replace("ё", "е")).strip()


def _has_number(num: str, text: str) -> bool:
    return re.search(rf"(?<!\d){re.escape(num)}(?!\d)", text) is not None


def _tokens_present(value: str, text: str) -> bool:
    toks = re.findall(r"[a-zа-я]{3,}|\d+", norm(value))
    toks = [t for t in toks if t not in ADDR_STOP]
    if not toks:
        return False
    for t in toks:
        if t.isdigit():
            if not _has_number(t, text):
                return False
        elif t[:5] not in text:
            return False
    return True


def ground_address(value, user_text_norm):
    if not value or not isinstance(value, str):
        return None
    value = value.strip()
    if not re.search(r"\d", value):  # адрес без номера дома не принимаем
        return None
    return value if _tokens_present(value, user_text_norm) else None


def ground_apartment(value, user_text_norm):
    if value is None:
        return None
    m = re.search(r"\d+", str(value))
    if not m:
        return None
    return m.group(0) if _has_number(m.group(0), user_text_norm) else None


def ground_phone(value, user_text):
    if not value:
        return None
    d = re.sub(r"\D", "", str(value))
    if len(d) < 10:
        return None
    return str(value) if d[-10:] in re.sub(r"\D", "", user_text) else None


def ground_description(value, user_text_norm):
    """Краткое описание от LLM принимаем, только если ≥60% смысловых слов есть в тексте жителя."""
    if not value or not isinstance(value, str):
        return None
    words = re.findall(r"[a-zа-я]{4,}", norm(value))
    if not words:
        return None
    found = sum(1 for w in words if w[:5] in user_text_norm)
    return value.strip() if found / len(words) >= 0.6 else None


# ---------- запасной разбор (если LLM недоступна) ----------
_ADDR_RE = re.compile(
    r"((?:ул\.?|улица|пр-кт|просп\.?|проспект|пер\.?|переулок|б-р|бульвар|ш\.|шоссе|пл\.?|площадь|наб\.?|набережная)"
    r"\s*[А-Яа-яЁё\-\. ]+?[,\s]+(?:д\.?|дом)?\s*\d+\s*[а-яА-Я]?(?:\s*(?:к\.?|корп\.?|корпус)\s*\d+)?)", re.I)
_APT_RE = re.compile(r"(?:кв\.?|квартир[аеуы]?)\s*№?\s*(\d+)", re.I)
_PHONE_RE = re.compile(r"(?:\+7|8)[\s\-\(]*\d{3}[\s\-\)]*\d{3}[\s\-]*\d{2}[\s\-]*\d{2}")

_CATEGORY_KW = [
    ("elevator", r"лифт"),
    ("intercom", r"домофон"),
    ("heating", r"отоплен|батаре|радиатор|не греет"),
    ("electricity", r"электр|розетк|замыкан|искр|\bсвет|освещен|лампочк|щиток"),
    ("plumbing", r"труб|кран|протек|течет|течь|канализ|засор|сантех|унитаз|водопровод|гвс|хвс|вода|воды|затопил|прорвал"),
    ("cleaning", r"мусор|уборк|грязн|не убра"),
    ("yard", r"двор|площадк|снег|гололед|парковк|газон|дерев"),
]
_EMERGENCY_RE = re.compile(
    r"прорвал|затопил|хлещет|запах газа|пахнет газом|утечк[аи] газа|пожар|горит|дым|искрит|замыкани|"
    r"застрял[аи]? в лифте|обрушен", re.I)
_HIGH_RE = re.compile(r"течет|течёт|протекает|нет воды|нет света|не работает лифт|нет отопления|не греет", re.I)
_YES = {"да", "верно", "все верно", "ок", "ok", "отправить", "отправляй", "подтверждаю", "да, отправить"}
_NO = {"нет", "неверно", "не верно", "исправить", "изменить"}


def is_yes(t): return norm(t).strip(" .!") in _YES
def is_no(t): return norm(t).strip(" .!") in _NO


def guess_category(text):
    t = norm(text)
    for cat, pat in _CATEGORY_KW:
        if re.search(pat, t):
            return cat
    return "other"


def rule_priority(text):
    if _EMERGENCY_RE.search(text):
        return "emergency"
    if _HIGH_RE.search(text):
        return "high"
    return "normal"


def max_priority(a, b):
    a = a if a in PRIORITIES else "normal"
    b = b if b in PRIORITIES else "normal"
    return a if PRIORITIES.index(a) >= PRIORITIES.index(b) else b


def regex_extract(text):
    out = {"address": None, "apartment": None, "phone": None, "description": None}
    m = _ADDR_RE.search(text)
    if m:
        out["address"] = re.sub(r"\s+", " ", m.group(1)).strip(" ,")
    m = _APT_RE.search(text)
    if m:
        out["apartment"] = m.group(1)
    m = _PHONE_RE.search(text)
    if m:
        out["phone"] = m.group(0)
    return out


def clean_llm_result(raw: dict, all_user_text: str) -> dict:
    """Фильтрует ответ LLM: оставляет только подтверждённое текстом жителя."""
    tn = norm(all_user_text)
    raw = raw if isinstance(raw, dict) else {}
    cat = raw.get("category")
    return {
        "address": ground_address(raw.get("address"), tn),
        "apartment": ground_apartment(raw.get("apartment"), tn),
        "phone": ground_phone(raw.get("phone"), all_user_text),
        "description": ground_description(raw.get("description"), tn),
        "category": cat if cat in CATEGORIES else None,
        "priority": raw.get("priority") if raw.get("priority") in PRIORITIES else None,
    }
