#!/usr/bin/env python3
"""Ежемесячная проверка новых приказов Минспорта по ЕВСК.

Ищет на портале официального опубликования (publication.pravo.gov.ru) документы
со словами «спортивной классификации». Новые документы записывает в
docs/norms/known_documents.json и печатает список — GitHub Action создаёт по нему
задачу (issue) для сверки таблицы нормативов.

Если портал недоступен (бывает для зарубежных серверов), скрипт завершается
с кодом 2 — Action создаёт задачу-напоминание проверить вручную.
Код 0 — нового нет, код 1 — найдены новые документы (список в new_documents.md).
"""
import json
import os
import sys
import urllib.parse
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
STATE = os.path.join(ROOT, "docs/norms/known_documents.json")
OUT = os.path.join(ROOT, "new_documents.md")
QUERIES = ["спортивной классификации", "Единой всероссийской спортивной классификации"]
API = "https://publication.pravo.gov.ru/api/Documents"


def fetch(q):
    params = urllib.parse.urlencode({"Name": q, "PageSize": 50, "Index": 1})
    req = urllib.request.Request(f"{API}?{params}", headers={"User-Agent": "tvoy-start-norms-check"})
    with urllib.request.urlopen(req, timeout=30) as r:
        data = json.loads(r.read().decode("utf-8"))
    items = data.get("items") or data.get("Items") or []
    out = []
    for it in items:
        num = it.get("eoNumber") or it.get("EoNumber")
        name = it.get("complexName") or it.get("name") or it.get("Name") or ""
        date = it.get("publishDateShort") or it.get("viewDate") or ""
        if num and ("Минспорт" in name or "спорта" in name):
            out.append({"id": num, "name": name, "date": date,
                        "url": f"http://publication.pravo.gov.ru/document/{num}"})
    return out


def main():
    try:
        found = {}
        for q in QUERIES:
            for d in fetch(q):
                found[d["id"]] = d
    except Exception as e:  # noqa: BLE001
        print(f"Портал недоступен: {e}")
        return 2
    known = {}
    if os.path.exists(STATE):
        known = {d["id"]: d for d in json.load(open(STATE, encoding="utf-8"))}
    first_run = not known
    new = [d for k, d in found.items() if k not in known]
    known.update(found)
    with open(STATE, "w", encoding="utf-8") as f:
        json.dump(sorted(known.values(), key=lambda d: d["id"]), f, ensure_ascii=False, indent=1)
    if first_run or not new:
        print("Новых документов нет" if not first_run else f"Первый запуск: запомнено {len(known)} документов")
        return 0
    with open(OUT, "w", encoding="utf-8") as f:
        f.write("Найдены новые документы по ЕВСК. Проверьте, касаются ли они лёгкой атлетики:\n\n")
        for d in new:
            f.write(f"- [{d['name']}]({d['url']}) — {d['date']}\n")
        f.write("\nЕсли нормативы изменились: внесите новые значения в app/src/main/assets/norms.json, "
                "поднимите `version`, скопируйте файл в docs/norms/latest.json и загрузите оба — "
                "приложения получат таблицу при ближайшей ежемесячной проверке.\n")
    print(open(OUT, encoding="utf-8").read())
    return 1


if __name__ == "__main__":
    sys.exit(main())
