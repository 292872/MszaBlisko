"""Pobiera kościoły katolickie w Polsce z OpenStreetMap i zapisuje churches.json.

Uruchamiane co piątek przez GitHub Actions. Tylko biblioteka standardowa.
Dane: (c) autorzy OpenStreetMap, licencja ODbL.
"""
import datetime
import json
import math
import os
import re
import sys
import time
import urllib.parse
import urllib.request

OUT = "churches.json"
SEED = "parafie_reczne.json"
BROADCASTS = "transmisje.json"
# Publiczne serwery z danymi OpenStreetMap; gdy pierwszy nie odpowiada, pytamy następny
SERVERS = ["https://overpass-api.de/api/interpreter", "https://overpass.private.coffee/api/interpreter"]
QUERY = """[out:json][timeout:300];
area["ISO3166-1"="PL"][admin_level=2]->.pl;
nwr["amenity"="place_of_worship"]["religion"="christian"](area.pl);
out center;"""

DAYS = ["Mo", "Tu", "We", "Th", "Fr", "Sa", "Su"]
MONTHS = ["Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"]
CATHOLIC = {"catholic", "roman_catholic", "greek_catholic"}
NAMES = re.compile(r"(kościół|bazylika|katedra|archikatedra|konkatedra|kolegiata|sanktuarium|parafia)", re.I)
SHRINES = {"wayside_shrine", "wayside_cross", "cross", "lourdes_grotto"}


# ---------- Godziny mszy ----------

def expand(text, names):
    """'Mo-Fr,Su' -> [1,2,3,4,5,7]; obsługuje też zakresy przez koniec, np. Sep-Jun."""
    result = set()
    for part in text.split(","):
        ends = [names.index(x.strip()) for x in part.split("-")]
        if len(ends) == 1:
            result.add(ends[0] + 1)
        elif len(ends) == 2:
            i = ends[0]
            while True:
                result.add(i + 1)
                if i == ends[1]:
                    break
                i = (i + 1) % len(names)
        else:
            raise ValueError(part)
    return sorted(result)


DAY = "(?:%s)" % "|".join(DAYS)
MONTH = "(?:%s)" % "|".join(MONTHS)
TIME = r"\d{1,2}:\d{2}(?:\s*-\s*\d{1,2}:\d{2}|\+)?"
RULE = re.compile(
    rf"^(?:(?P<months>{MONTH}(?:\s*[-,]\s*{MONTH})*)\s*:?(?:\s+|$))?"
    rf"(?:(?P<days>(?:{DAY}|PH)(?:\s*[-,]\s*(?:{DAY}|PH))*)\s*:?(?:\s+|$))?"
    rf"(?:(?P<times>{TIME}(?:\s*,\s*{TIME})*)|(?P<off>off|closed))"
    r"(?:\s*\"(?P<note>[^\"]*)\")?$"
)
# "Mo-Sa 07:00, We 17:00": przecinek przed nową grupą dni dokłada godziny, średnik je zastępuje
ADDED_RULE = re.compile(rf"(?<=[\d+\"])\s*,\s*(?=(?:{DAY}|PH|{MONTH})\b)")
LONGEST_MASS = 150  # minut; dłuższy przedział to godziny otwarcia kościoła, a nie msza


def start_time(text):
    """'9:00-10:00' -> '09:00'. None, gdy to nie wygląda na mszę."""
    minutes = []
    for part in text.rstrip("+").split("-"):
        hour, minute = map(int, part.strip().split(":"))
        if hour > 24 or minute > 59:
            return None
        minutes.append(hour * 60 + minute)
    if minutes[0] >= 24 * 60 or (minutes[-1] - minutes[0]) % (24 * 60) > LONGEST_MASS:
        return None
    return f"{minutes[0] // 60:02d}:{minutes[0] % 60:02d}"


def parse_hours(value):
    """Zamienia service_times na listę mszy. Niezrozumiałe reguły pomija, niczego nie zgaduje.

    Tak jak w opisie formatu OSM późniejsza reguła zastępuje wcześniejszą w tych samych dniach:
    "Mo-Fr 18:00; Jul-Aug Mo-Fr 08:00" oznacza, że w wakacje jest tylko msza o 8:00.
    """
    plan = {}  # (miesiąc, dzień) -> lista (godzina, uwaga)
    value = re.sub(r"\b(\d{1,2})\.(\d{2})\b", r"\1:\2", value.split("||")[0])
    for group in value.split(";"):
        for index, rule in enumerate(ADDED_RULE.split(group)):
            match = RULE.match(rule.strip())
            if not match:
                continue
            try:
                days = range(1, 8)
                if match["days"]:
                    names = [d for d in re.sub(r"\s", "", match["days"]).split(",") if d != "PH"]
                    if not names:
                        continue
                    days = expand(",".join(names), DAYS)
                months = expand(re.sub(r"\s", "", match["months"]), MONTHS) if match["months"] else range(1, 13)
            except ValueError:
                continue
            starts = [t for t in map(start_time, (match["times"] or "").split(",")) if t] if match["times"] else []
            if match["times"] and not starts:
                continue
            note = (match["note"] or "").strip()[:60]
            for cell in ((m, d) for m in months for d in days):
                before = plan.get(cell, []) if index else []
                known = {time for time, _ in before}
                plan[cell] = before + [(t, note) for t in dict.fromkeys(starts) if t not in known]

    when = {}  # (godzina, uwaga) -> dzień -> miesiące
    for (month, day), masses in plan.items():
        for mass in masses:
            when.setdefault(mass, {}).setdefault(day, set()).add(month)
    result = []
    for (time_, note), by_day in when.items():
        groups = {}
        for day, months in by_day.items():
            groups.setdefault(tuple(sorted(months)), []).append(day)
        for months, days in groups.items():
            mass = {"time": time_, "days": sorted(days)}
            if len(months) < 12:
                mass["months"] = list(months)
            if note:
                mass["note"] = note
            result.append(mass)
    return sorted(result, key=lambda m: (m["days"], m["time"], m.get("months", [])))


# ---------- Kościoły ----------

def first_phone(value):
    """Pierwszy numer z listy, tylko cyfry, odstępy i plus."""
    for part in re.split(r"[;,/]", value):
        phone = re.sub(r"\s+", " ", re.sub(r"[^\d+ ]", " ", part)).strip()
        if 9 <= len(re.sub(r"\D", "", phone)) <= 13:
            return phone
    return ""


def clean_website(value):
    url = value.split(";")[0].strip()
    if not url or " " in url:
        return ""
    return url if re.match(r"https?://", url) else "https://" + url


def convert(element):
    tags = element.get("tags", {})
    name = re.sub(r"\s+", " ", tags.get("name", "")).strip()
    denomination = tags.get("denomination", "")
    if not name or (denomination and denomination not in CATHOLIC):
        return None
    if not denomination and not NAMES.match(name):
        return None
    if any(tags.get(key) == "yes" for key in ("disused", "abandoned", "ruins")):
        return None
    masses = parse_hours(tags.get("mass_times") or tags.get("service_times") or "")
    if tags.get("place_of_worship") in SHRINES and not masses:
        return None
    point = element.get("center", element)
    if "lat" not in point or not (48.9 < point["lat"] < 55 and 14 < point["lon"] < 24.3):
        return None
    street = tags.get("addr:street") or tags.get("addr:place") or ""
    address = f"{street} {tags.get('addr:housenumber', '')}".strip() if street else ""
    city = tags.get("addr:city", "")
    church = {
        "id": f"{element['type'][0]}{element['id']}",
        "lat": round(point["lat"], 5),
        "lng": round(point["lon"], 5),
        "name": name[0].upper() + name[1:],
        "address": ", ".join(x for x in [address, city if city != street else ""] if x),
        "masses": masses,
    }
    extra = {
        "phone": first_phone(tags.get("contact:phone") or tags.get("phone") or tags.get("contact:mobile") or ""),
        "website": clean_website(tags.get("contact:website") or tags.get("website") or ""),
        "wheelchair": tags.get("wheelchair", "") if tags.get("wheelchair") in {"yes", "limited", "no"} else "",
    }
    church.update({key: value for key, value in extra.items() if value})
    checked = tags.get("check_date:service_times", "")
    if masses and re.fullmatch(r"\d{4}-\d{2}-\d{2}", checked):
        church["verifiedOn"] = checked
    return church


def distance_m(a, b):
    x = math.radians(b["lng"] - a["lng"]) * math.cos(math.radians(a["lat"]))
    return math.hypot(x, math.radians(b["lat"] - a["lat"])) * 6371000


def words(name):
    skip = {
        "kościół", "kaplica", "bazylika", "archikatedra", "katedra", "sanktuarium", "świętego", "świętej", "święty",
        "parafia", "parafialny", "rzymskokatolicki", "rzymskokatolicka", "filialny",
    }
    return {w for w in re.findall(r"\w{4,}", name.lower()) if w not in skip}


def merge_duplicates(churches):
    """Ten sam kościół bywa w OSM dwa razy: jako punkt i jako obrys budynku."""
    grid, result = {}, []
    # Najpierw wpisy z godzinami, potem obrysy budynków
    for church in sorted(churches, key=lambda c: (not c["masses"], c["id"][0] == "n", c["id"])):
        row, column = round(church["lat"] / 0.002), round(church["lng"] / 0.003)
        near = [o for dr in (-1, 0, 1) for dc in (-1, 0, 1) for o in grid.get((row + dr, column + dc), [])]
        twin = next(
            (o for o in near if distance_m(o, church) < 100 and words(o["name"]) & words(church["name"])), None
        )
        if twin:
            for key in ("address", "phone", "website", "wheelchair"):
                if church.get(key) and not twin.get(key):
                    twin[key] = church[key]
            continue
        grid.setdefault((row, column), []).append(church)
        result.append(church)
    return result


def add_seed(churches, seed):
    """Godziny zebrane ze stron parafii uzupełniają kościoły, które w OSM ich nie mają."""
    for parish in seed:
        near = [c for c in churches if distance_m(c, parish) < 400 and words(c["name"]) & words(parish["name"])]
        if not near:
            churches.append(parish)
            continue
        target = min(near, key=lambda c: distance_m(c, parish))
        if not target["masses"]:
            target.update({key: parish[key] for key in ("masses", "source", "verifiedOn") if key in parish})
        for key in ("address", "phone", "website"):
            if parish.get(key) and not target.get(key):
                target[key] = parish[key]
    return churches


# ---------- Zapis ----------

def to_text(churches, broadcasts, day):
    """Poprawny JSON, ale każdy kościół w osobnej linii: aplikacja czyta go dzięki temu dużo szybciej."""
    header = json.dumps(
        {
            "schema": 2, "updatedAt": day, "count": len(churches),
            "attribution": "© autorzy OpenStreetMap, licencja ODbL", "broadcasts": broadcasts,
        },
        ensure_ascii=False, separators=(",", ":"),
    )
    first = ("id", "lat", "lng")
    lines = [
        json.dumps(
            {**{key: c[key] for key in first}, **{key: value for key, value in c.items() if key not in first}},
            ensure_ascii=False, separators=(",", ":"),
        )
        for c in churches
    ]
    text = header[:-1] + ',"churches":[\n' + ",\n".join(lines) + "\n]}\n"
    assert len(json.loads(text)["churches"]) == len(churches)
    return text


def build(elements, seed, previous_count):
    churches = merge_duplicates([c for c in map(convert, elements) if c])
    churches = add_seed(churches, seed)
    if previous_count > 1000 and len(churches) < previous_count * 0.8:
        raise SystemExit(f"Podejrzanie mało kościołów: {len(churches)} zamiast {previous_count}. Nie zapisuję.")
    churches.sort(key=lambda c: c["id"])
    return churches


def download():
    data = urllib.parse.urlencode({"data": QUERY}).encode()
    contact = os.environ.get("GITHUB_REPOSITORY", "lokalnie")
    for attempt in range(1, 5):
        for server in SERVERS:
            try:
                request = urllib.request.Request(server, data, {"User-Agent": f"MszaBlisko/2.0 (github.com/{contact})"})
                with urllib.request.urlopen(request, timeout=360) as response:
                    result = json.load(response)
                if "remark" in result:
                    raise RuntimeError(result["remark"])
                print("Dane z serwera", server, "| obiektów:", len(result["elements"]))
                return result["elements"]
            except Exception as error:  # noqa: BLE001 - serwer bywa zajęty, próbujemy dalej
                print(f"Próba {attempt}, {server}: {error}", file=sys.stderr)
        time.sleep(60 * attempt)
    raise SystemExit("Żaden serwer nie odpowiedział. Zostają dane z poprzedniego tygodnia.")


def read(path):
    with open(path, encoding="utf-8") as file:
        return json.load(file)


def main():
    previous = len(read(OUT)["churches"]) if os.path.exists(OUT) else 0
    churches = build(download(), read(SEED)["churches"], previous)
    text = to_text(churches, read(BROADCASTS), datetime.date.today().isoformat())
    with open(OUT, "w", encoding="utf-8") as file:
        file.write(text)
    print(
        "Kościoły:", len(churches),
        "| z godzinami mszy:", sum(1 for c in churches if c["masses"]),
        "| z telefonem:", sum(1 for c in churches if c.get("phone")),
        "| plik:", len(text.encode()) // 1024, "KB",
    )


if __name__ == "__main__":
    main()
