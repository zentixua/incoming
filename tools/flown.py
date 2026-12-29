#!/usr/bin/env python3
"""How projectiles pass between the client's entity and the far view, as drawn, from `diag flown=1` (devtest FlownTrace).

    tools/sandbox.sh fx 'diag flown=1' 'launch missile' 'wait 200' 'diag flown=0'
    python3 tools/flown.py mod/run/sandbox/flown.csv

One line for each change of who draws it: speed in blocks a tick; the break where one tick's frames end and the next one's begin, and the steps of
the ticks round it, in ticks of flight along it (1.00 is even flight, 0 a stop); `gone` counts ticks in which nothing was drawn. The break and steps of
its path, which the smoke trail and the sound follow, stand behind in brackets. Standard library only."""
import csv
import math
import sys
from collections import defaultdict

BEFORE, AFTER = 2, 8


def flights(path):
    rows = defaultdict(list)
    with open(path) as f:
        for r in csv.DictReader(f):
            v = {k: float(r[k]) for k in r if k not in ("id", "weapon", "by")}
            rows[r["id"], r["weapon"]].append((r["by"], v))
    return rows


def step(a, b, keys, speed):
    """From a's end to b's end along the flight, in ticks of flight (sign: against its direction when negative)."""
    d = [b[1][k] - a[1][k] for k in keys]
    n = math.sqrt(sum(x * x for x in d))
    way = [b[1][k] - b[1][k.replace("1", "0")] for k in keys]
    back = sum(x * y for x, y in zip(d, way)) < 0
    return (-n if back else n) / speed


def main():
    for (_, weapon), rows in flights(sys.argv[1]).items():
        seen = [r for r in rows if r[0] != "none"]
        for i in range(1, len(seen)):
            if seen[i][0] == seen[i - 1][0]:
                continue
            speed = seen[i][1]["speed"]
            if speed < 0.05:
                continue
            gone = int(seen[i][1]["tick"] - seen[i - 1][1]["tick"]) - 1
            window = range(max(1, i - BEFORE), min(len(seen), i + AFTER))
            drawn, path = ([step(seen[k - 1], seen[k], keys, seen[k][1]["speed"]) if seen[k][1]["speed"] > 0 else 0 for k in window]
                           for keys in (("x1", "y1", "z1"), ("px1", "py1", "pz1")))
            show = lambda s: " ".join(f"{x:.2f}" for x in s)
            print(f"{weapon} {seen[i - 1][0]} -> {seen[i][0]} at tick {int(seen[i][1]['tick'])}, {speed:.2f} blocks a tick, gone {gone}: {show(drawn)}  [{show(path)}]")


if __name__ == "__main__":
    main()
