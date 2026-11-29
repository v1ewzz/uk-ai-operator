# -*- coding: utf-8 -*-
"""E2E-проверка сценариев ТЗ §8 против docker compose (localhost:8080)."""
import json
import time
import urllib.request
import http.cookiejar
import uuid
import sys

BASE = "http://localhost:8080"
jar = http.cookiejar.CookieJar()
opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))

results = []


def call(method, path, payload=None, raw=False):
    req = urllib.request.Request(BASE + path, method=method)
    data = None
    if payload is not None:
        data = json.dumps(payload, ensure_ascii=False).encode("utf-8")
        req.add_header("Content-Type", "application/json")
    try:
        with opener.open(req, data) as resp:
            body = resp.read()
            return resp.status, (body if raw else json.loads(body.decode("utf-8")))
    except urllib.error.HTTPError as e:
        body = e.read()
        try:
            return e.code, json.loads(body.decode("utf-8"))
        except Exception:
            return e.code, body


def check(name, ok, detail=""):
    results.append((name, ok, detail))
    print(("PASS " if ok else "FAIL ") + name + (" — " + str(detail) if detail else ""))


# 0. логин
status, body = call("POST", "/api/login", None)
# form-urlencoded вручную
req = urllib.request.Request(BASE + "/api/login", method="POST",
                             data="username=admin&password=admin".encode(),
                             headers={"Content-Type": "application/x-www-form-urlencoded"})
with opener.open(req) as resp:
    login_ok = resp.status == 200
check("вход администратора", login_ok)

# 1. Сценарий A: полный диалог в MAX
chat = "100001"


def say(text):
    st, body = call("POST", "/api/v1/dev/max/simulate",
                    {"chatId": chat, "name": "Иван", "text": text})
    return body["messages"][-1]["text"], body


reply, _ = say("Протекает труба под раковиной")
check("MAX шаг1: бот просит адрес", "адрес" in reply.lower(), reply)
reply, _ = say("ул Ленина 10 кв 5")
check("MAX шаг2: бот спрашивает квартиру/контакты", ("квартир" in reply.lower()) or ("телефон" in reply.lower()), reply)
reply, _ = say("нет")
reply, _ = say("не хочу оставлять")
check("MAX шаг4: бот показывает сводку", "всё верно" in reply.lower(), reply)
reply, msgs = say("да")
created_max = "принята" in reply.lower() or "№" in reply
check("MAX шаг5: заявка создана и номер назван", created_max, reply)

# 2. Заявка появилась в журнале с source=max
st, journal = call("GET", "/api/v1/requests?source=max&size=5")
item = journal["items"][0] if journal["items"] else None
check("журнал: заявка из MAX", item is not None and item["source"] == "max",
      item and (item["display_number"], item["property"]))
req_id = item["external_request_id"] if item else None

# 3. Дедупликация: повтор с тем же external_request_id (свежий UUID на каждый прогон)
dedup_id = str(uuid.uuid4())
canonical = {
    "external_request_id": dedup_id,
    "source": "web_form",
    "category": "plumbing",
    "description": "Проверка дедупликации",
    "property": {"address": "ул. Тестовая, д. 1"},
}
st1, r1 = call("POST", "/api/v1/requests", canonical)
st2, r2 = call("POST", "/api/v1/requests", canonical)
check("дедуп: первая отправка принята", r1.get("accepted") is True and r1.get("duplicate") is False, r1)
check("дедуп: повтор не создал дубль", r2.get("duplicate") is True and r2.get("display_number") == r1.get("display_number"), r2)

# 4. Сценарий B: голосовой канал — заявка с source=phone
phone_canonical = {
    "source": "phone",
    "category": "heating",
    "description": "Батарея холодная, отопление не работает",
    "property": {"address": "ул. Ленина, д. 10", "apartment": "5"},
    "resident": {"name": "Мария", "phone": "+79001234567"},
    "transcript": {"fullText": "Житель: батарея холодная"},
    "metadata": {"channel_session_id": "call:test"},
}
st, r_phone = call("POST", "/api/v1/requests", phone_canonical)
check("голосовой канал: заявка принята", r_phone.get("accepted") is True, r_phone)

# 5. Маршрутизация MAX -> Excel, ошибка первой доставки и «Повторить»
st, rules = call("GET", "/api/v1/routing")
rule = next(r for r in rules if r["source"] == "max")
saved_mapping = json.loads(rule["field_mapping"]) if rule.get("field_mapping") else None
st, upd = call("PUT", "/api/v1/routing", {"source": "max", "destination": "excel",
                                          "enabled": True, "field_mapping": saved_mapping})
chat2 = "100002"
def say2(text):
    st, body = call("POST", "/api/v1/dev/max/simulate",
                    {"chatId": chat2, "name": "Пётр", "text": text})
    return body["messages"][-1]["text"], body


say2("Отопление не работает, батарея холодная")
say2("ул Ленина 10 кв 5")
say2("нет")
say2("не хочу оставлять")
reply2, _ = say2("да")
st, summary = call("GET", "/api/v1/deliveries/summary")
check("Excel: первая доставка упала (демо-ошибка)", summary["error"] >= 1, summary)
st, errs = call("GET", "/api/v1/deliveries?status=error&size=5")
err_item = next((d for d in errs["items"] if d["destination"] == "excel"), None)
if err_item:
    st, retried = call("POST", f"/api/v1/deliveries/{err_item['id']}/retry")
    check("Excel: «Повторить» довёл до успеха", retried.get("status") == "success", retried)
else:
    check("Excel: найдена ошибочная доставка", False, errs)
# вернуть маршрут на БД
call("PUT", "/api/v1/routing", {"source": "max", "destination": "database",
                                "enabled": True, "field_mapping": saved_mapping})

# 6. Смена статуса -> уведомление жителю в MAX
if req_id:
    st, upd = call("PATCH", f"/api/v1/requests/{req_id}/status",
                   {"status": "in_progress", "comment": "Передано сантехнику", "actor": "диспетчер"})
    check("смена статуса", upd.get("status") == "in_progress", upd.get("status"))
    time.sleep(6)  # воркер уведомлений каждые 3с
    st, m = call("GET", f"/api/v1/dev/max/messages?chatId={chat}")
    last_out = [x for x in m["messages"] if x["direction"] == "out"][-1]["text"] if m["messages"] else ""
    check("уведомление о статусе дошло в MAX", "статус изменён" in last_out.lower(), last_out)
    st, hist = call("GET", f"/api/v1/requests/{req_id}")
    check("история статусов ведётся", len(hist["history"]) >= 2, len(hist["history"]))

# 7. Экспорт XLSX
st, xlsx = call("GET", "/api/v1/requests/export.xlsx", raw=True)
check("экспорт XLSX", st == 200 and len(xlsx) > 1000 and xlsx[:2] == b"PK", len(xlsx))

# 8. Обзор главной
st, ov = call("GET", "/api/v1/stats/overview?days=30")
check("статистика: заявки по источникам", any(s["source"] == "max" for s in ov["by_source"]), ov["by_source"])

# 9. SIP-заготовка
st, sip = call("GET", "/api/v1/sip/status")
check("SIP-заготовка отвечает", st == 200 and "configured" in sip, sip)

print()
failed = [r for r in results if not r[1]]
print(f"ИТОГО: {len(results) - len(failed)}/{len(results)} проверок пройдено")
sys.exit(1 if failed else 0)
