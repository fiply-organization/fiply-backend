import csv
import json
import os
import socket
import subprocess
import sys
import time
import urllib.request

import psycopg2

OUT = sys.argv[1]
STOP = sys.argv[2] if len(sys.argv) > 2 else OUT + ".stop"
TOKEN = json.load(open(os.path.join(os.path.dirname(__file__), ".work", "tokens.json")))[0]["token"]
BASE = os.environ.get("LOAD_BASE_URL", "http://localhost:8080")
CONTAINERS = ["backend", "postgres", "redis"]
PROJECT = os.environ.get("COMPOSE_PROJECT_NAME", "fiply-load")

ids = {name: subprocess.check_output(["docker", "inspect", "-f", "{{.Id}}", f"{PROJECT}-{name}-1"]).decode().strip()
       for name in CONTAINERS}


def cpu_ns(cid):
    return int(open(f"/sys/fs/cgroup/cpuacct/docker/{cid}/cpuacct.usage").read())


def rss_mb(cid):
    for line in open(f"/sys/fs/cgroup/memory/docker/{cid}/memory.stat"):
        if line.startswith("total_rss "):
            return int(line.split()[1]) / 1048576
    return 0


def core0():
    for line in open("/proc/stat"):
        if line.startswith("cpu0 "):
            values = [int(x) for x in line.split()[1:]]
            return sum(values), values[3] + values[4]
    return 0, 0


def metric(name, tag=None):
    url = f"{BASE}/actuator/metrics/{name}" + (f"?tag={tag}" if tag else "")
    try:
        request = urllib.request.Request(url, headers={"Authorization": f"Bearer {TOKEN}"})
        body = json.load(urllib.request.urlopen(request, timeout=2))
        return body["measurements"][0]["value"]
    except Exception:
        return ""


def redis_info():
    try:
        with socket.create_connection(("127.0.0.1", 6379), timeout=1) as s:
            s.sendall(b"INFO stats\r\nINFO clients\r\n")
            time.sleep(0.05)
            data = s.recv(65536).decode()
        values = dict(line.split(":", 1) for line in data.splitlines() if ":" in line)
        return values.get("instantaneous_ops_per_sec", ""), values.get("connected_clients", "")
    except Exception:
        return "", ""


db = psycopg2.connect(host="127.0.0.1", port=5432, dbname="fiply", user="fiply", password="load-test-only")
db.autocommit = True
cursor = db.cursor()
PG_SQL = """
select count(*) filter (where state = 'active'),
       count(*) filter (where state = 'idle in transaction'),
       count(*) filter (where wait_event_type = 'Lock'),
       count(*)
from pg_stat_activity where datname = 'fiply' and pid <> pg_backend_pid()
"""
EVENTS_SQL = """
select count(*), coalesce(extract(epoch from now() - min(publication_date)), 0)
from event_publication where completion_date is null
"""
TYPES_SQL = "select event_type, min(publication_date) from event_publication group by event_type"

columns = ["t"] + [f"{c}_cpu_pct" for c in CONTAINERS] + [f"{c}_rss_mb" for c in CONTAINERS] + [
    "hikari_active", "hikari_pending", "hikari_idle", "async_active", "async_queued", "jvm_threads",
    "heap_used_mb", "pg_active", "pg_idle_in_tx", "pg_lock_waits", "pg_connections",
    "events_pending", "events_oldest_s", "redis_ops", "redis_clients", "loadgen_core0_pct"]
first_seen = {}
previous = {c: (time.time(), cpu_ns(ids[c])) for c in CONTAINERS}
core_previous = core0()
with open(OUT, "w", newline="") as handle:
    writer = csv.writer(handle)
    writer.writerow(columns)
    while not os.path.exists(STOP):
        started = time.time()
        row = [round(started, 1)]
        cpu = []
        for c in CONTAINERS:
            now_ns = cpu_ns(ids[c])
            t0, n0 = previous[c]
            cpu.append(round((now_ns - n0) / 1e9 / max(started - t0, 0.001) * 100, 1))
            previous[c] = (started, now_ns)
        row += cpu + [round(rss_mb(ids[c])) for c in CONTAINERS]
        heap = metric("jvm.memory.used", "area:heap")
        row += [metric("hikaricp.connections.active"), metric("hikaricp.connections.pending"),
                metric("hikaricp.connections.idle"),
                metric("executor.active", "name:applicationTaskExecutor"),
                metric("executor.queued", "name:applicationTaskExecutor"),
                metric("jvm.threads.live"), round(heap / 1048576) if heap != "" else ""]
        cursor.execute(PG_SQL)
        row += list(cursor.fetchone())
        cursor.execute(EVENTS_SQL)
        pending, oldest = cursor.fetchone()
        row += [pending, round(float(oldest), 1)]
        cursor.execute(TYPES_SQL)
        for event_type, published in cursor.fetchall():
            if event_type not in first_seen or published < first_seen[event_type][1]:
                first_seen.setdefault(event_type, (started, published))
        row += list(redis_info())
        total, idle = core0()
        busy = (total - core_previous[0]) - (idle - core_previous[1])
        row.append(round(100 * busy / max(total - core_previous[0], 1), 1))
        core_previous = (total, idle)
        writer.writerow(row)
        handle.flush()
        time.sleep(max(0, 1 - (time.time() - started)))
json.dump({k: [v[0], v[1].isoformat()] for k, v in first_seen.items()}, open(OUT + ".events.json", "w"), indent=1)
