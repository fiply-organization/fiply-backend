import csv
import re
import sys
from datetime import datetime

fixture, fixture_csv, log_path, settlement_path = sys.argv[1:5]


def ts(value):
    return datetime.fromisoformat(value.replace("Z", "+00:00")).timestamp()


changes = list(csv.DictReader(open(fixture_csv)))
goals = []
previous = 0
finished_at = None
for row in changes:
    total = int(row["goals_home"] or 0) + int(row["goals_away"] or 0)
    if total > previous and row["status"] in ("LIVE", "FINISHED"):
        goals.append((ts(row["updated_at"]), f"{row['goals_home']}:{row['goals_away']}", row["status"]))
    previous = max(previous, total)
    if row["finished_announced_at"] and finished_at is None:
        finished_at = ts(row["finished_announced_at"])

line = re.compile(r"^\S+\s+(\S+)\s+INFO .*Push not sent, no provider configured: (push\.[a-z.]+)\.title/")
pushes = []
for raw in open(log_path, errors="replace"):
    match = line.match(raw)
    if match:
        pushes.append((ts(match.group(1)), match.group(2)))

print(f"# Opóźnienia zdarzenie → NotificationsApi.send, mecz {fixture}\n")
print("Zdarzenie = zapis wyniku w `fixtures` (ta sama transakcja publikuje zdarzenie); wysyłka = log `LoggingPushSender` "
      "(pierwszy i ostatni z paczki).\n")
print("| zdarzenie | czas zdarzenia (UTC) | pushy | pierwszy po (s) | ostatni po (s) |")
print("|---|---|---:|---:|---:|")
events = [(t, f"gol {score}", "push.goal") for t, score, status in goals if status == "LIVE"]
if finished_at:
    events.append((finished_at, "koniec meczu (rozliczenie)", "push.settled"))
events.sort()
for index, (start, label, prefix) in enumerate(events):
    end = events[index + 1][0] if index + 1 < len(events) else float("inf")
    burst = [t for t, key in pushes if key.startswith(prefix) and start - 1 <= t < end + 600 and (prefix != "push.goal" or t < end)]
    if burst:
        print(f"| {label} | {datetime.utcfromtimestamp(start).strftime('%H:%M:%S.%f')[:-3]} | {len(burst)} | "
              f"{min(burst) - start:.2f} | {max(burst) - start:.2f} |")
    else:
        print(f"| {label} | {datetime.utcfromtimestamp(start).strftime('%H:%M:%S.%f')[:-3]} | 0 | – | – |")

print("\n## Rozliczenie i skutki w tle\n")
print("| co | wierszy | od (s po gwizdku) | do (s po gwizdku) |")
print("|---|---:|---:|---:|")
for row in csv.reader(open(settlement_path), delimiter="\t"):
    if len(row) == 4 and row[1] != "0" and finished_at:
        print(f"| {row[0]} | {row[1]} | {ts(row[2].replace(' ', 'T')) - finished_at:.1f} | {ts(row[3].replace(' ', 'T')) - finished_at:.1f} |")
