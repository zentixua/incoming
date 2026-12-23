#!/usr/bin/env python3
"""What the libraries' scenes cost, from a run of tools/parts_cost.sh:  python3 tools/parts_cost.py <game folder>

Per scene: the empty place before it, the first 3 s, the rest; frame (Pre to Pre), thread CPU (the render thread at work while it draws
the frame: not its waits, client ticks or the swap of buffers), card, each half / 95 of 100 / worst;
the card's ms by who draws at which stage, above the empty place; ticks of the server and the longest frames with what they spent.
Frames next to a picture are left out, and how much of the first 3 s that took is printed."""
import csv
import json
import sys
from collections import defaultdict
from pathlib import Path

# whose handlers draw at a stage of the frame (after the game's own part of it)
WHO = {"after_entities+": "falling pieces", "after_block_entities+": "flames", "after_level+": "smoke and fireball"}


def quantiles(v):
    v = sorted(x for x in v if x is not None)
    return "-" if not v else f"{v[len(v) // 2]:.1f} / {v[min(len(v) - 1, len(v) * 95 // 100)]:.1f} / {v[-1]:.1f}"


def mean(v):
    return sum(v) / len(v) if v else 0.0


def number(s):
    return float(s) if s else None


def frames_of(folder):
    run = max((folder / "stand-observe").glob("run-*"), key=lambda p: p.stat().st_mtime)
    events = [json.loads(x) for x in (run / "events.jsonl").read_text().splitlines() if x.endswith("}")]
    zero = next(e["mono_ns"] - e["t_ms"] * 1e6 for e in events if e["type"] == "observe-start")
    rows = list(csv.reader((run / "frames.csv").open()))[1:]
    out = []
    for i, r in enumerate(rows):
        if len(r) < 9:
            continue
        # a row's interval is of the frame before it
        frame = number(rows[i + 1][2]) if i + 1 < len(rows) and len(rows[i + 1]) > 2 else None
        stages = {k: float(v) for k, _, v in (p.partition("=") for p in r[8].split(";")) if v}
        out.append({"t": zero + float(r[1]) * 1e6, "frame": frame, "wall": number(r[3]), "thread": number(r[4]), "gpu": number(r[5]), "stages": stages})
    return out


def main():
    folder = Path(sys.argv[1])
    log = [r for r in csv.reader((folder / "cost/log.csv").open()) if len(r) == 5]
    frames = frames_of(folder)
    marks, ticks, shots = defaultdict(dict), [], []
    names = {}
    for what, n, scene, when, ms in log:
        if what == "tick":
            ticks.append((int(when), float(ms)))
        elif what == "shot":
            shots.append((int(when), float(ms)))
        else:
            marks[int(n)][what] = int(when)
            names[int(n)] = scene
    clear = [f for f in frames if f["frame"] and not any(-3e8 < f["t"] - s < (ms + 300) * 1e6 for s, ms in shots)]
    for n, m in sorted(marks.items()):
        if "end" not in m:
            print(f"\n## {n} {names[n]}: did not end")
            continue
        parts = {"empty": (m["rest"], m["start"]), "first 3 s": (m["start"], m["start"] + 3e9), "after": (m["start"] + 3e9, m["end"])}
        print(f"\n## {n} {names[n]}\n\n| | FPS | frame | thread CPU | card | server tick |\n|---|---|---|---|---|---|")
        base = {}
        for part, (a, b) in parts.items():
            now = [f for f in clear if a <= f["t"] < b]
            if not now:
                continue
            print(f"| {part} | {1000 / mean([f['frame'] for f in now]):.0f} | " + " | ".join(quantiles([f[k] for f in now]) for k in ("frame", "thread", "gpu"))
                  + f" | {quantiles([ms for t, ms in ticks if a <= t < b])} |")
            who = {name: mean([f["stages"].get(stage, 0) for f in now]) for stage, name in WHO.items()}
            who["the game itself"] = mean([f["gpu"] or 0 for f in now]) - sum(who.values())
            if part == "empty":
                base = who
            else:
                parts[part] = (a, b, {k: v - base.get(k, 0) for k, v in who.items()})
        for part, p in parts.items():
            if len(p) == 3:
                print(f"\nCard above empty, {part}: " + ", ".join(f"{k} {v:+.2f}" for k, v in sorted(p[2].items(), key=lambda x: -x[1])))
        cut = sum(max(0, min(m["start"] + 3e9, s + (ms + 300) * 1e6) - max(m["start"], s - 3e8)) for s, ms in shots) / 1e9
        print(f"\nLeft out of the frames of the first 3 s for a picture: {cut:.1f} s (its ticks count)")
        during = [f for f in clear if m["start"] <= f["t"] < m["end"]]
        print("\nLongest frames (s: frame; drawing it, of that thread CPU; card): " + "; ".join(
            f"{(f['t'] - m['start']) / 1e9:.2f}: {f['frame']:.0f}; {f['wall'] or 0:.0f}, {f['thread'] or 0:.0f}; {f['gpu'] or 0:.0f}" for f in sorted(during, key=lambda f: -f["frame"])[:6]))
        late = sorted(((ms, (t - m["start"]) / 1e9) for t, ms in ticks if m["start"] <= t < m["end"]), reverse=True)[:6]
        over = sum(1 for t, ms in ticks if m["start"] <= t < m["end"] and ms > 50)
        print(f"Frames over 33 ms: {sum(f['frame'] > 33 for f in during)} of {len(during)}. Ticks over 50 ms: {over}. Longest ticks (ms at s): " + ", ".join(f"{ms:.0f} at {s:.2f}" for ms, s in late))
    text = folder / "log.txt"
    left = [x[x.index("LAB left ") + 9:] for x in text.read_text(errors="replace").splitlines() if "LAB left " in x] if text.exists() else []
    if left:
        print("\nBlocks left in their place, scene by scene: " + "; ".join(left))


if __name__ == "__main__":
    main()
