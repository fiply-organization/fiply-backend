import csv, json, re, sys, tempfile, time, unicodedata, urllib.parse, urllib.request
from pathlib import Path

HERE = Path(__file__).parent
CSV_PATH = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "team-season-kits.csv"
WORK = Path(tempfile.gettempdir()) / "fiply-kit-research"
WORK.mkdir(exist_ok=True)
CACHE = WORK / "wiki-cache.json"
UA = "FiplyKitResearch/1.0 (karolwojnar47@gmail.com)"
KIT = re.compile(r"\|\s*(leftarm|body|rightarm|shorts|socks)([12])\s*=\s*#?([0-9A-Fa-f]{6})\b")
PATTERN = re.compile(r"\|\s*pattern_(b|la)([12])\s*=\s*(_[^\s|}<]+)")
IMAGES = WORK / "kit-images"
IMAGES.mkdir(exist_ok=True)

cache = json.loads(CACHE.read_text(encoding="utf-8")) if CACHE.exists() else {}


def get(params):
    key = json.dumps(params, sort_keys=True)
    if key in cache:
        return cache[key]
    url = "https://en.wikipedia.org/w/api.php?" + urllib.parse.urlencode({**params, "format": "json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=30) as r:
                data = json.load(r)
            break
        except Exception:
            time.sleep(2 + attempt * 3)
    else:
        return None
    cache[key] = data
    time.sleep(0.2)
    return data


def norm(text):
    text = unicodedata.normalize("NFKD", text).encode("ascii", "ignore").decode().lower()
    return re.sub(r"[^a-z0-9 ]", " ", text)


STOP = {"fc", "f", "c", "cf", "afc", "sc", "fk", "nk", "ac", "as", "us", "sv", "club", "football", "the", "de", "s", "1", "cd", "sk", "ks"}


def tokens(text):
    return {t for t in norm(text).split() if t not in STOP and len(t) > 1}


BAD_TITLE = re.compile(r"(\bII\b|\bB\b|^Jong |\(women\)|\bwomen|Femen|Femení|Ladies|\bseason\b|Ilicitano|Reserves|\bU-?\d\d\b|under-\d\d|Brasil|Futebol)", re.I)
SEASON = "2026\u201327 %s season"


def kits_of(title):
    data = get({"action": "parse", "prop": "wikitext", "redirects": 1, "page": title})
    if not data or "parse" not in data:
        return None, None
    text = data["parse"]["wikitext"]["*"]
    if not re.search(r"\{\{\s*Infobox (football club|national football team|football club season)", text, re.I):
        return data["parse"]["title"], None
    found = {}
    for part, n, hexa in KIT.findall(text):
        found.setdefault(n, {}).setdefault(part, hexa.lower())
    patterns = {}
    for part, n, name in PATTERN.findall(text):
        patterns.setdefault(n, {}).setdefault(part, name)
    for n, parts in patterns.items():
        kit = found.setdefault(n, {})
        for part, key, prefix in (("b", "body", "Kit body"), ("la", "leftarm", "Kit left arm")):
            if key not in kit and part in parts:
                colour = image_colour(prefix + parts[part].replace("_", " ") + ".png")
                if colour:
                    kit[key] = colour
                    kit["from_image"] = True
    return data["parse"]["title"], {n: k for n, k in found.items() if k}


def image_colour(file_name):
    from collections import Counter
    from PIL import Image
    local = IMAGES / re.sub(r"[^A-Za-z0-9._-]", "_", file_name)
    if not local.exists():
        info = get({"action": "query", "prop": "imageinfo", "iiprop": "url", "titles": "File:" + file_name})
        pages = (info or {}).get("query", {}).get("pages", {})
        url = next((p["imageinfo"][0]["url"] for p in pages.values() if p.get("imageinfo")), None)
        if not url:
            return None
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": UA}), timeout=30) as r:
                local.write_bytes(r.read())
        except Exception:
            return None
        time.sleep(0.2)
    image = Image.open(local).convert("RGBA")
    counts = Counter((r, g, b) for r, g, b, a in image.getdata() if a >= 200)
    if not counts:
        return None
    (r, g, b), _ = counts.most_common(1)[0]
    return "%02x%02x%02x" % (r, g, b)


def complete(kits):
    return bool(kits) and all(n in kits and "body" in kits[n] for n in ("1", "2"))


def with_season(resolved, name, kits):
    if complete(kits):
        return resolved, kits
    for title in (SEASON % resolved, SEASON % name):
        season_title, season_kits = kits_of(title)
        if season_kits and any("body" in v for v in season_kits.values()):
            merged = dict(kits or {})
            for n, kit in season_kits.items():
                if "body" in kit and (n not in merged or "body" not in merged[n]):
                    merged[n] = kit
            return resolved + " + " + season_title, merged
    return resolved, kits


def usable(title, kits, wanted):
    return (kits and "1" in kits and "body" in kits["1"] and not BAD_TITLE.search(title)
            and (not wanted or wanted <= tokens(title)))


def find_article(name):
    wanted = tokens(name)
    for title in OVERRIDES.get(name, []):
        resolved, kits = kits_of(title)
        if kits and "1" in kits:
            return with_season(resolved, name, kits)
    for title in (name + " F.C.", name + " FC", name + " national football team", name):
        resolved, kits = kits_of(title)
        if resolved and usable(resolved, kits, wanted):
            return with_season(resolved, name, kits)
    for query in ('"%s" football club' % name, "%s football club" % name, "%s FC" % name):
        data = get({"action": "query", "list": "search", "srsearch": query, "srlimit": 8})
        for hit in (data or {}).get("query", {}).get("search", []):
            title = hit["title"]
            if BAD_TITLE.search(title) or (wanted and not wanted <= tokens(title)):
                continue
            resolved, kits = kits_of(title)
            if resolved and usable(resolved, kits, wanted):
                return with_season(resolved, name, kits)
    return None, None


OVERRIDES = {}
OVERRIDES_FILE = HERE / "wikipedia-overrides.json"
if OVERRIDES_FILE.exists():
    OVERRIDES.update(json.loads(OVERRIDES_FILE.read_text(encoding="utf-8")))


DARK_NUMBER = "0d0d0f"
LIGHT_NUMBER = "fafafa"


def luminance(hexa):
    def channel(c):
        c = int(c, 16) / 255
        return c / 12.92 if c <= 0.03928 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (channel(hexa[i:i + 2]) for i in (0, 2, 4))
    return 0.2126 * r + 0.7152 * g + 0.0722 * b


def contrast(first, second):
    high, low = sorted((luminance(first), luminance(second)), reverse=True)
    return (high + 0.05) / (low + 0.05)


def number_for(primary):
    return DARK_NUMBER if contrast(primary, DARK_NUMBER) >= contrast(primary, LIGHT_NUMBER) else LIGHT_NUMBER


def outfield(kit):
    if not kit or "body" not in kit:
        return None
    primary = kit["body"]
    secondary = kit.get("leftarm") or kit.get("rightarm") or primary
    return primary, secondary, number_for(primary)


rows = list(csv.DictReader(CSV_PATH.open(encoding="utf-8")))
fields = list(rows[0].keys())
if "source" not in fields:
    fields.append("source")
    for r in rows:
        r["source"] = "api-football" if r["outfield_primary"] else ""

by_team = {}
for r in rows:
    if r["season_year"] == "2026":
        by_team.setdefault(r["team_api_id"], {})[r["kit"]] = r


def outfield_set(r):
    return (r["outfield_primary"], r["outfield_secondary"], r["outfield_number"])


targets = []
for team, sides in by_team.items():
    home, away = sides.get("home"), sides.get("away")
    need_home = home is not None and not home["outfield_primary"]
    need_away = away is not None and (not away["outfield_primary"]
                                      or (home and home["outfield_primary"] and outfield_set(home) == outfield_set(away)))
    if need_home or need_away:
        targets.append((team, need_home, need_away))

report = []
for i, (team, need_home, need_away) in enumerate(sorted(targets, key=lambda t: by_team[t[0]]["home"]["team_name"])):
    sides = by_team[team]
    name = sides["home"]["team_name"]
    title, kits = find_article(name)
    status = []
    if not kits:
        report.append((name, team, "-", "NOT FOUND"))
        continue
    home_kit, away_kit = outfield(kits.get("1")), outfield(kits.get("2"))
    if need_home and home_kit:
        r = sides["home"]
        r["outfield_primary"], r["outfield_secondary"], r["outfield_number"] = home_kit
        r["source"] = "wikipedia:" + title + (" (kit image)" if kits["1"].get("from_image") else "")
        status.append("home " + "/".join(home_kit[:2]))
    if need_away and away_kit:
        r = sides["away"]
        r["outfield_primary"], r["outfield_secondary"], r["outfield_number"] = away_kit
        r["source"] = "wikipedia:" + title + (" (kit image)" if kits["2"].get("from_image") else "")
        status.append("away " + "/".join(away_kit[:2]))
    report.append((name, team, title, "; ".join(status) or "infobox without the needed kit"))
    if i % 20 == 0:
        CACHE.write_text(json.dumps(cache), encoding="utf-8")
        print("...", i, "of", len(targets), file=sys.stderr)

CACHE.write_text(json.dumps(cache), encoding="utf-8")
with CSV_PATH.open("w", encoding="utf-8", newline="") as out:
    writer = csv.DictWriter(out, fieldnames=fields, lineterminator="\n")
    writer.writeheader()
    writer.writerows(rows)
with (WORK / "wikipedia-report.tsv").open("w", encoding="utf-8") as out:
    for line in report:
        out.write("\t".join(line) + "\n")
print("targets", len(targets), "found", sum(1 for r in report if r[3] not in ("NOT FOUND",)),
      "not found", sum(1 for r in report if r[3] == "NOT FOUND"))
