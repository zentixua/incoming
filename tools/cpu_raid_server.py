#!/usr/bin/env python3
"""Per-phase server statistics from a cpu-raid client log (CpuRaid `SCENARIO cpuraid srv` lines, once a second).

Usage: cpu_raid_server.py <client log>

Prints per phase: mean server tick (ServerTickEvent Pre to Post), worst tick, seconds and ticks over 50 ms, longest gap
between tick starts, peak entity, item and falling-block counts, explosions, and the peak TerrainSurvey queues
(generator orders waiting, disk reads waiting, generator nodes cached, live orders).
"""
import re
import statistics
import sys

PHASE = re.compile(r"cpuraid phase (\w+) epoch=(\d+)")
SRV = re.compile(r"cpuraid srv epoch=(\d+) .*?own_ms avg=([\d.]+) max=([\d.]+) over50=(\d+) gapmax=([\d.]+) vanilla_avg=([\d.]+)"
                 r" entities=(\d+) items=(\d+) falling=(\d+).*?explosions=(\d+)"
                 r"(?: survey\[toGenerate=(\d+) toRead=(\d+) points=(\d+) pending=(\d+))?")
FIELDS = ["epoch", "tick", "tick_max", "over50", "gap", "vanilla", "entities", "items", "falling", "explosions",
          "gen", "read", "points", "pending"]


def main():
    phases, rows = [], []
    for line in open(sys.argv[1], errors="replace"):
        m = PHASE.search(line)
        if m:
            phases.append((m.group(1), int(m.group(2))))
        m = SRV.search(line)
        if m:
            rows.append({k: float(v) if v else 0.0 for k, v in zip(FIELDS, m.groups())})
    for i, (name, start) in enumerate(phases):
        end = phases[i + 1][1] if i + 1 < len(phases) else float("inf")
        r = [x for x in rows if start <= x["epoch"] < end]
        if not r:
            continue
        col = lambda k: [x[k] for x in r]  # noqa: E731
        print(f"{name:9s} {len(r):4d} s: tick avg {statistics.mean(col('tick')):.1f} ms, max {max(col('tick_max')):.0f},"
              f" seconds with a tick over 50 ms {sum(1 for v in col('over50') if v > 0)}, ticks over 50 ms {sum(col('over50')):.0f},"
              f" longest gap {max(col('gap')):.0f} ms; peak entities {max(col('entities')):.0f}, items {max(col('items')):.0f},"
              f" falling {max(col('falling')):.0f}; explosions {sum(col('explosions')):.0f}; survey peak: generator queue"
              f" {max(col('gen')):.0f}, reads {max(col('read')):.0f}, nodes {max(col('points')):.0f}, live orders {max(col('pending')):.0f}")


if __name__ == "__main__":
    main()
