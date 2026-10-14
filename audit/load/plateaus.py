import csv
import gzip
import sys
from collections import defaultdict

STEP = int(sys.argv[2]) if len(sys.argv) > 2 else 500
RAMP, HOLD = 120, 180


def pct(values, p):
    values = sorted(values)
    k = (len(values) - 1) * p / 100
    f = int(k)
    c = min(f + 1, len(values) - 1)
    return values[f] + (values[c] - values[f]) * (k - f)


rows = []
start = None
with gzip.open(sys.argv[1], "rt") as handle:
    for row in csv.DictReader(handle):
        if row["metric_name"] == "http_req_duration" and row.get("name") != "setup":
            t = int(row["timestamp"])
            rows.append((t, float(row["metric_value"]), row.get("status", "")))
            start = t if start is None else min(start, t)
plateaus = defaultdict(list)
for t, value, status in rows:
    offset = t - start
    level = offset // (RAMP + HOLD)
    if offset % (RAMP + HOLD) >= RAMP + 30:
        plateaus[(level + 1) * STEP].append((value, status))
print("| VU (faza stała) | RPS | p50 ms | p95 ms | p99 ms | błędy % |")
print("|---:|---:|---:|---:|---:|---:|")
for vus in sorted(plateaus):
    values = [v for v, _ in plateaus[vus]]
    errors = sum(1 for _, s in plateaus[vus] if not s.startswith("2"))
    seconds = HOLD - 30
    print(f"| {vus} | {len(values) / seconds:.0f} | {pct(values, 50):.0f} | {pct(values, 95):.0f} | {pct(values, 99):.0f} | {100 * errors / len(values):.2f} |")
