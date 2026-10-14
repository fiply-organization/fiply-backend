import glob
import sys
import xml.etree.ElementTree as ET

build = sys.argv[1]

tests = skipped = failures = errors = 0
timings = []
for path in glob.glob(f"{build}/test-results/test/*.xml"):
    suite = ET.parse(path).getroot()
    tests += int(suite.get("tests"))
    skipped += int(suite.get("skipped"))
    failures += int(suite.get("failures"))
    errors += int(suite.get("errors"))
    timings.append((float(suite.get("time")), suite.get("name"), int(suite.get("tests"))))

print("# Testy i pokrycie\n")
print(f"Testy: {tests}, pominięte: {skipped}, porażki: {failures}, błędy: {errors}, klasy: {len(timings)}, "
      f"suma czasu klas: {sum(t for t, _, _ in timings):.0f} s\n")
print("## Najwolniejsze klasy testowe\n")
print("| klasa | testy | s |")
print("|---|---:|---:|")
for seconds, name, count in sorted(timings, reverse=True)[:15]:
    print(f"| `{name.removeprefix('com.fiply.')}` | {count} | {seconds:.1f} |")

report = f"{build}/reports/jacoco/test/jacocoTestReport.xml"
try:
    root = ET.parse(report).getroot()
except (FileNotFoundError, ET.ParseError):
    print("\nBrak raportu JaCoCo.")
    sys.exit(0)


def ratio(node, kind):
    for counter in node.findall("counter"):
        if counter.get("type") == kind:
            missed, covered = int(counter.get("missed")), int(counter.get("covered"))
            return covered, missed + covered
    return 0, 0


def pct(pair):
    covered, total = pair
    return "–" if total == 0 else f"{100 * covered / total:.0f}% ({covered}/{total})"


print("\n## Pokrycie per moduł (linie, gałęzie)\n")
print("| moduł | linie | gałęzie |")
print("|---|---:|---:|")
modules = {}
for package in root.findall("package"):
    module = package.get("name").split("/")[2] if package.get("name").count("/") >= 2 else package.get("name")
    entry = modules.setdefault(module, [0, 0, 0, 0])
    lc, lt = ratio(package, "LINE")
    bc, bt = ratio(package, "BRANCH")
    entry[0] += lc
    entry[1] += lt
    entry[2] += bc
    entry[3] += bt
for module, (lc, lt, bc, bt) in sorted(modules.items()):
    print(f"| `{module}` | {pct((lc, lt))} | {pct((bc, bt))} |")

focus = sys.argv[2:] or [
    "scoring/", "predictions/internal/PredictionScoringApiImpl", "predictions/internal/ExactScoreRule",
    "predictions/internal/PredictionCommandService", "predictions/internal/SeasonPredictionCommandService",
    "predictions/internal/SeasonMarketResolver", "predictions/internal/SeasonMarketAvailability",
    "predictions/internal/PointsReconciliation", "users/internal/AuthService", "users/internal/identity/",
    "config/SecurityConfig", "config/AuthRateLimitFilter",
]
print("\n## Klasy krytyczne (rozliczenie, auth, deadline) — gałęzie poniżej 80%\n")
print("| klasa | linie | gałęzie | metody bez pokrycia |")
print("|---|---:|---:|---|")
for package in root.findall("package"):
    for cls in package.findall("class"):
        name = cls.get("name").removeprefix("com/fiply/")
        if "$" in name or not any(name.startswith(prefix) for prefix in focus):
            continue
        branches = ratio(cls, "BRANCH")
        if branches[1] == 0 or branches[0] / branches[1] >= 0.8:
            continue
        uncovered = [m.get("name") for m in cls.findall("method")
                     if ratio(m, "LINE")[0] == 0 and ratio(m, "LINE")[1] > 0 and not m.get("name").startswith("lambda$")]
        print(f"| `{name}` | {pct(ratio(cls, 'LINE'))} | {pct(branches)} | {', '.join(uncovered[:6]) or '–'} |")
