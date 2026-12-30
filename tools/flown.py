#!/usr/bin/env python3
"""How projectiles pass between the client's entity and the far view, as drawn, from `diag flown=1` (devtest FlownTrace).

    tools/sandbox.sh fx 'diag flown=1' 'launch missile' 'wait 200' 'diag flown=0'
    python3 tools/flown.py mod/run/sandbox/flown.csv

One line for each change of who draws it: speed in blocks a tick; the break where one tick's frames end and the next one's begin, and the steps of
the ticks round it, in ticks of flight along it (1.00 is even flight, 0 a stop); `gone` counts ticks in which nothing was drawn. The break and steps of
its path, which the smoke trail and the sound follow, stand behind in brackets.

    python3 tools/flown.py --frames mod/run/sandbox/flown-frames.csv

How even every flight is from drawn frame to drawn frame (after `diag line=3` on an uneven line): the greatest and the least step over a twentieth of a second
or more, in shares of the flight's own speed; the longest stand, in ticks; `short`: at its end, how far before its blast it was drawn last as
the blast was shown, in blocks and ticks. Standard library only."""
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


STAND = 0.2  # a step below this share of the flight's speed is a stand


def frames():
    rows = defaultdict(list)
    with open(sys.argv[2]) as f:
        for r in csv.DictReader(f):
            rows[r["id"], r["weapon"]].append((float(r["time"]), r["by"], [float(r[k]) for k in "xyz"], float(r["speed"])))
    print(f"{'weapon':16} {'frames':>6} {'speed':>6} {'greatest':>8} {'at':>8} {'least':>6} {'stand':>6}  short")
    for (_, weapon), all_ in sorted(rows.items(), key=lambda kv: kv[1][0][0]):
        drawn = [r for r in all_ if r[1] != "end" and r[3] > 1]
        if len(drawn) < 10:
            continue
        most, least, when, stand, stood = 0.0, 9.0, 0.0, 0.0, 0.0
        i = 0
        for j in range(1, len(drawn)):
            # frames closer than a tick are taken together: a share of a thousandth of a tick is rounding
            while i + 1 < j and drawn[j][0] - drawn[i + 1][0] >= 1:
                i += 1
            dt = drawn[j][0] - drawn[i][0]
            if dt >= 1:
                step = math.dist(drawn[j][2], drawn[i][2]) / dt / ((drawn[i][3] + drawn[j][3]) / 2)
                if step > most:
                    most, when = step, drawn[j][0]
                least = min(least, step)
            dt = drawn[j][0] - drawn[j - 1][0]
            if dt <= 0:
                continue
            still = math.dist(drawn[j][2], drawn[j - 1][2]) / dt / drawn[j][3] < STAND
            stood = stood + dt if still else 0.0
            stand = max(stand, stood)
        end = [r for r in all_ if r[1] == "end"]
        gap = math.dist(end[0][2], drawn[-1][2]) if end else None
        print(f"{weapon:16} {len(drawn):6} {drawn[len(drawn) // 2][3]:6.2f} {most:8.2f} {when:8.1f} {least:6.2f} {stand:6.1f}  "
              + (f"{gap:.1f} blocks, {gap / drawn[-1][3]:.1f} ticks" if end else "-"))


def main():
    if sys.argv[1] == "--frames":
        return frames()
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
