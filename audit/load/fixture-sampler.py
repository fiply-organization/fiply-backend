import csv
import os
import sys
import time

import psycopg2

fixture, out, stop = sys.argv[1], sys.argv[2], sys.argv[3]
db = psycopg2.connect(host="127.0.0.1", port=5432, dbname="fiply", user="fiply", password="load-test-only")
db.autocommit = True
cursor = db.cursor()
last = None
with open(out, "w", newline="") as handle:
    writer = csv.writer(handle)
    writer.writerow(["sampled_at", "status", "goals_home", "goals_away", "elapsed", "updated_at", "finished_announced_at"])
    while not os.path.exists(stop):
        cursor.execute("SELECT status, goals_home, goals_away, elapsed, updated_at, finished_announced_at "
                       "FROM fixtures WHERE api_id = %s", (fixture,))
        row = cursor.fetchone()
        if row and row[:3] + row[5:] != (last or (None,) * 6)[:3] + (last or (None,) * 6)[5:]:
            writer.writerow([time.time()] + [v.isoformat() if hasattr(v, "isoformat") else v for v in row])
            handle.flush()
            last = row
        time.sleep(0.5)
