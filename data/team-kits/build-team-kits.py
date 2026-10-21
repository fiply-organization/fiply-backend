import csv, importlib.util, json, math, re, sys, time, urllib.request
from collections import Counter
from pathlib import Path

HERE = Path(__file__).parent
spec = importlib.util.spec_from_file_location("research_wikipedia", HERE / "research-wikipedia.py")
wiki = importlib.util.module_from_spec(spec)
spec.loader.exec_module(wiki)

CSV_PATH = Path(sys.argv[1]) if len(sys.argv) > 1 else HERE / "team-season-kits.csv"
OVERRIDES_PATH = HERE / "kit-overrides.csv"
REPORT = wiki.WORK / "team-kits-report.tsv"
SEASON = "2026"
FIELDS = ["team_api_id", "team_name", "season_year", "kit", "outfield_primary", "outfield_secondary",
          "outfield_number", "goalkeeper_primary", "goalkeeper_secondary", "goalkeeper_number",
          "outfield_matches", "goalkeeper_matches", "source"]
BODY = re.compile(r"\|\s*body([12])\s*=\s*#?([0-9A-Fa-f]{6})\b")
ARM = re.compile(r"\|\s*leftarm([12])\s*=\s*#?([0-9A-Fa-f]{6})\b")
PATTERN = re.compile(r"\|\s*pattern_b([12])\s*=\s*(_[^\s|}<]+)")
KIT_BOX = re.compile(r"\{\{\s*Football kit\b(.*?)\}\}", re.S | re.I)
KIT_FIELD = re.compile(r"\|\s*(title|body|leftarm|pattern_b)\s*=\s*([^\n|}]*)")
GOALKEEPER = re.compile(r"(?i)goal\s*keeper|\bGK\b")
OVERRIDE_FIELDS = ["outfield_primary", "outfield_secondary", "outfield_number",
                   "goalkeeper_primary", "goalkeeper_secondary", "goalkeeper_number"]
SHOULDERS = 12 / 59
SAME_COLOUR = 0.18
SECOND_SHARE = 0.15
DISTINCT = 0.1
DISTINCT_RGB = 0.3
NEUTRAL = 0.03
NEUTRAL_LIGHTNESS = 0.4
SAME_HUE = 25


def oklab(hexa):
    def linear(c):
        c = int(c, 16) / 255
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    r, g, b = (linear(hexa[i:i + 2]) for i in (0, 2, 4))
    l = (0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b) ** (1 / 3)
    m = (0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b) ** (1 / 3)
    s = (0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b) ** (1 / 3)
    return (0.2104542553 * l + 0.793617785 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.428592205 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.7827717662 * m - 0.808675766 * s)


def rgb(hexa):
    return tuple(int(hexa[i:i + 2], 16) / 255 for i in (0, 2, 4))


def shading(first, second):
    l1, a1, b1 = oklab(first)
    l2, a2, b2 = oklab(second)
    c1, c2 = math.hypot(a1, b1), math.hypot(a2, b2)
    if c1 < NEUTRAL and c2 < NEUTRAL:
        return abs(l1 - l2) < NEUTRAL_LIGHTNESS
    if c1 < NEUTRAL or c2 < NEUTRAL:
        return False
    turn = abs(math.degrees(math.atan2(b1, a1) - math.atan2(b2, a2))) % 360
    return min(turn, 360 - turn) < SAME_HUE


def distinct(first, second):
    return (math.dist(oklab(first), oklab(second)) >= DISTINCT
            and math.dist(rgb(first), rgb(second)) >= DISTINCT_RGB
            and not shading(first, second))


def image_pixels(file_name):
    from PIL import Image
    local = wiki.IMAGES / re.sub(r"[^A-Za-z0-9._-]", "_", file_name)
    if not local.exists():
        info = wiki.get({"action": "query", "prop": "imageinfo", "iiprop": "url", "titles": "File:" + file_name})
        pages = (info or {}).get("query", {}).get("pages", {})
        url = next((p["imageinfo"][0]["url"] for p in pages.values() if p.get("imageinfo")), None)
        if not url:
            return None
        try:
            with urllib.request.urlopen(urllib.request.Request(url, headers={"User-Agent": wiki.UA}), timeout=30) as r:
                local.write_bytes(r.read())
        except Exception:
            return None
        time.sleep(0.2)
    image = Image.open(local).convert("RGBA")
    width, height = image.size
    top = round(height * SHOULDERS)
    opaque = Counter()
    for y in range(top, height):
        for x in range(width):
            r, g, b, a = image.getpixel((x, y))
            if a >= 200:
                opaque["%02x%02x%02x" % (r, g, b)] += 1
    return opaque, width * (height - top)


def clusters(counts):
    total = sum(counts.values())
    groups = []
    for colour, count in counts.most_common():
        for group in groups:
            if math.dist(rgb(group["colour"]), rgb(colour)) < SAME_COLOUR:
                group["count"] += count
                break
        else:
            groups.append({"colour": colour, "count": count})
    groups.sort(key=lambda group: -group["count"])
    return [(group["colour"], group["count"] / total) for group in groups]


def kit_colours(text, n):
    body = dict(BODY.findall(text)).get(n)
    arm = dict(ARM.findall(text)).get(n)
    pattern = dict(PATTERN.findall(text)).get(n)
    if pattern:
        pixels = image_pixels("Kit body" + pattern.replace("_", " ") + ".png")
        if pixels:
            counts, size = pixels
            covered = sum(counts.values())
            if body and covered < size:
                counts[body.lower()] += size - covered
            if counts:
                return clusters(counts), "kit image"
    if body:
        groups = [(body.lower(), 1.0)]
        if arm and distinct(arm.lower(), body.lower()):
            groups.append((arm.lower(), SECOND_SHARE))
        return groups, "infobox"
    return None, None


def goalkeeper_kits(title):
    base = title.split(" + ")[0]
    short = re.sub(r"\s*\(.*?\)", "", base)
    pages = dict.fromkeys(season + " " + name + " season" for season in ("2026–27", "2026") for name in (base, short))
    data = next((found for found in (wiki.get({"action": "parse", "prop": "wikitext", "redirects": 1, "page": page})
                                     for page in pages) if found and "parse" in found), None)
    if not data:
        return []
    kits = []
    for box in KIT_BOX.findall(data["parse"]["wikitext"]["*"]):
        fields = {key: value.strip() for key, value in KIT_FIELD.findall(box)}
        if not GOALKEEPER.search(fields.get("title", "")):
            continue
        text = "".join("|%s1=%s\n" % (key, value) for key, value in fields.items() if key != "title")
        groups, _ = kit_colours(text, "1")
        if groups:
            kits.append(outfield(groups))
    return kits


def research(title, n):
    for part in title.split(" + "):
        data = wiki.get({"action": "parse", "prop": "wikitext", "redirects": 1, "page": part})
        if data and "parse" in data:
            groups, how = kit_colours(data["parse"]["wikitext"]["*"], n)
            if groups:
                return groups, how
    return None, None


def outfield(groups):
    primary = groups[0][0]
    secondary = next((colour for colour, share in groups[1:]
                      if share >= SECOND_SHARE and distinct(colour, primary)), primary)
    return primary, secondary, wiki.number_for(primary, secondary)


def row(team, name, kit):
    return {field: "" for field in FIELDS} | {
        "team_api_id": team, "team_name": name, "season_year": SEASON, "kit": kit,
        "outfield_matches": "0", "goalkeeper_matches": "0"}


def apply_overrides(rows):
    if not OVERRIDES_PATH.exists():
        return 0
    by_key = {(r["team_api_id"], r["kit"]): r for r in rows}
    explicit = set()
    applied = 0
    for override in csv.DictReader(OVERRIDES_PATH.open(encoding="utf-8")):
        target = by_key.get((override["team_api_id"], override["kit"]))
        if target is None:
            target = row(override["team_api_id"], override["team_name"], override["kit"])
            rows.append(target)
            by_key[(target["team_api_id"], target["kit"])] = target
        for side in ("outfield", "goalkeeper"):
            if override.get(side + "_primary"):
                for derived in ("_secondary", "_number"):
                    if not override.get(side + derived):
                        target[side + derived] = ""
        for field in OVERRIDE_FIELDS:
            if override.get(field):
                target[field] = override[field].strip().lower()
                if field.endswith("_number"):
                    explicit.add((target["team_api_id"], target["kit"], field))
        target["source"] = (target["source"] + " + " if target["source"] else "") + "manual:" + override["source"]
        applied += 1
    for target in rows:
        for side in ("outfield", "goalkeeper"):
            primary = target[side + "_primary"]
            if primary:
                target[side + "_secondary"] = target[side + "_secondary"] or primary
                if (target["team_api_id"], target["kit"], side + "_number") not in explicit:
                    target[side + "_number"] = wiki.number_for(primary, target[side + "_secondary"])
    return applied


def share_goalkeeper(rows):
    by_team = {}
    for target in rows:
        by_team.setdefault(target["team_api_id"], []).append(target)
    shared = 0
    for kits in by_team.values():
        donor = next((k for k in kits if k["goalkeeper_primary"]), None)
        for target in kits:
            if donor and not target["goalkeeper_primary"]:
                for field in ("goalkeeper_primary", "goalkeeper_secondary", "goalkeeper_number"):
                    target[field] = donor[field]
                shared += 1
    return shared


def main():
    teams = {}
    for existing in csv.DictReader(CSV_PATH.open(encoding="utf-8")):
        teams.setdefault(existing["team_api_id"], existing["team_name"])
    rows, report = [], []
    for i, (team, name) in enumerate(sorted(teams.items(), key=lambda t: (t[1], int(t[0])))):
        title, _ = wiki.find_article(name)
        keepers = goalkeeper_kits(title) if title else []
        for kit, n in (("home", "1"), ("away", "2")):
            built = row(team, name, kit)
            groups, how = research(title, n) if title else (None, None)
            if groups:
                built["outfield_primary"], built["outfield_secondary"], built["outfield_number"] = outfield(groups)
                built["source"] = "wikipedia:" + title + " (" + how + ")"
            keeper = keepers[int(n) - 1] if len(keepers) >= int(n) else (keepers[0] if keepers else None)
            if keeper:
                built["goalkeeper_primary"], built["goalkeeper_secondary"], built["goalkeeper_number"] = keeper
            rows.append(built)
            report.append((name, team, kit, title or "-", built["outfield_primary"] + "/" + built["outfield_secondary"]
                           if groups else ("NOT FOUND" if not title else "no kit " + n + " in the infobox")))
        if i % 50 == 0:
            wiki.CACHE.write_text(json.dumps(wiki.cache), encoding="utf-8")
            print("...", i, "of", len(teams), file=sys.stderr, flush=True)
    wiki.CACHE.write_text(json.dumps(wiki.cache), encoding="utf-8")
    applied = apply_overrides(rows)
    shared = share_goalkeeper(rows)
    rows.sort(key=lambda r: (r["team_name"], int(r["team_api_id"]), r["kit"] != "home"))
    with CSV_PATH.open("w", encoding="utf-8", newline="") as out:
        writer = csv.DictWriter(out, fieldnames=FIELDS, lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)
    with REPORT.open("w", encoding="utf-8") as out:
        for line in report:
            out.write("\t".join(line) + "\n")
    print("teams", len(teams), "rows", len(rows), "with colours", sum(1 for r in rows if r["outfield_primary"]),
          "overrides", applied, "goalkeeper shared", shared, "report", REPORT)


if __name__ == "__main__":
    main()
