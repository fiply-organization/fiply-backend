import glob
import re
import sys

root = sys.argv[1] if len(sys.argv) > 1 else "src/main/resources/db/migration"
indexes = []
for path in sorted(glob.glob(f"{root}/V*.sql")):
    sql = open(path, encoding="utf-8").read()
    name = path.split("/")[-1]
    for m in re.finditer(r"CREATE\s+(?:UNIQUE\s+)?INDEX\s+(\w+)\s+ON\s+(\w+)\s*\(([^;]*?)\)\s*(WHERE[^;]*)?;", sql, re.S | re.I):
        columns = [c.strip().split()[0].lower() for c in m.group(3).split(",")]
        indexes.append((m.group(2), m.group(1), columns, bool(m.group(4)), name))
    for table in re.finditer(r"CREATE TABLE (\w+)\s*\((.*?)\n\);", sql, re.S):
        for c in re.finditer(r"CONSTRAINT\s+(\w+)\s+(?:UNIQUE|PRIMARY KEY)\s*\(([^)]*)\)", table.group(2)):
            indexes.append((table.group(1), c.group(1), [x.strip().lower() for x in c.group(2).split(",")], False, name))

for table, index, columns, partial, migration in indexes:
    for other_table, other, other_columns, other_partial, _ in indexes:
        if table != other_table or index == other or partial or other_partial:
            continue
        if len(columns) < len(other_columns) and other_columns[:len(columns)] == columns:
            print(f"{migration}: {table}.{index}{columns} is a prefix of {other}{other_columns}")
