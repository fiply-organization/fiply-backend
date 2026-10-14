import csv
import gzip
import statistics
import sys
from collections import defaultdict

k6_path, monitor_path = sys.argv[1], sys.argv[2]
BUCKET = int(sys.argv[3]) if len(sys.argv) > 3 else 60


def pct(values, p):
    if not values:
        return float("nan")
    values = sorted(values)
    k = (len(values) - 1) * p / 100
    f = int(k)
    c = min(f + 1, len(values) - 1)
    return values[f] + (values[c] - values[f]) * (k - f)


durations = defaultdict(list)
by_name = defaultdict(lambda: defaultdict(list))
failed = defaultdict(int)
statuses = defaultdict(lambda: defaultdict(int))
vus = defaultdict(list)
start = None
with gzip.open(k6_path, "rt") as handle:
    for row in csv.DictReader(handle):
        t = int(row["timestamp"])
        start = t if start is None else min(start, t)
        metric = row["metric_name"]
        if metric == "http_req_duration" and row.get("name") != "setup":
            bucket = t // BUCKET
            value = float(row["metric_value"])
            durations[bucket].append(value)
            by_name[row["name"]][bucket].append(value)
            status = row.get("status") or "0"
            statuses[bucket][status] += 1
            if not status.startswith("2"):
                failed[bucket] += 1
        elif metric == "vus":
            vus[int(row["timestamp"]) // BUCKET].append(float(row["metric_value"]))

monitor = defaultdict(lambda: defaultdict(list))
with open(monitor_path) as handle:
    for row in csv.DictReader(handle):
        bucket = int(float(row["t"])) // BUCKET
        for key, value in row.items():
            if key != "t" and value not in ("", None):
                try:
                    monitor[bucket][key].append(float(value))
                except ValueError:
                    pass


def mean(bucket, key):
    values = monitor[bucket].get(key, [])
    return statistics.mean(values) if values else float("nan")


def peak(bucket, key):
    values = monitor[bucket].get(key, [])
    return max(values) if values else float("nan")


buckets = sorted(durations)
print(f"## Przebieg w przedziałach {BUCKET} s\n")
print("| min | VU | RPS | p50 ms | p95 ms | p99 ms | błędy % | statusy ≠2xx | CPU backend % | CPU PG % | CPU k6 rdzeń % | RSS backend MB | Hikari aktywne (max) | Hikari czekające (max) | async kolejka (max) | PG czeka na lock (max) | zdarzenia w kolejce (max) |")
print("|---:|---:|---:|---:|---:|---:|---:|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|")
for b in buckets:
    values = durations[b]
    total = len(values)
    bad = {k: v for k, v in statuses[b].items() if not k.startswith("2")}
    print(f"| {(b * BUCKET - start) // 60} | {max(vus.get(b, [0])):.0f} | {total / BUCKET:.0f} | {pct(values, 50):.0f} | {pct(values, 95):.0f} | "
          f"{pct(values, 99):.0f} | {100 * failed[b] / total:.2f} | {', '.join(f'{k}:{v}' for k, v in sorted(bad.items())) or '–'} | "
          f"{mean(b, 'backend_cpu_pct'):.0f} | {mean(b, 'postgres_cpu_pct'):.0f} | {mean(b, 'loadgen_core0_pct'):.0f} | "
          f"{mean(b, 'backend_rss_mb'):.0f} | {peak(b, 'hikari_active'):.0f} | {peak(b, 'hikari_pending'):.0f} | "
          f"{peak(b, 'async_queued'):.0f} | {peak(b, 'pg_lock_waits'):.0f} | {peak(b, 'events_pending'):.0f} |")

top_vus = max((max(v) for v in vus.values()), default=0)
peak_buckets = [b for b in buckets if max(vus.get(b, [0])) >= top_vus * 0.98]
print(f"\n## Endpointy przy szczycie ({top_vus:.0f} VU, {len(peak_buckets)} przedziałów)\n")
print("| endpoint | żądań | p50 ms | p95 ms | p99 ms | max ms |")
print("|---|---:|---:|---:|---:|---:|")
rows = []
for name, per_bucket in by_name.items():
    values = [v for b in peak_buckets for v in per_bucket.get(b, [])]
    if values:
        rows.append((pct(values, 95), name, values))
for _, name, values in sorted(rows, reverse=True):
    print(f"| `{name}` | {len(values)} | {pct(values, 50):.0f} | {pct(values, 95):.0f} | {pct(values, 99):.0f} | {max(values):.0f} |")
