#!/usr/bin/env python3
"""The tables of tools/client_bench.sh out of its files: `python3 tools/client_bench.py <dir> [<dir> …]`, several folders side by side (before and after). Rounds of a scene are averaged."""
import collections
import datetime
import glob
import os
import re
import sys

ORDER = "idle map salvo raid tower fire near two far city first".split()


def scaled(r):
    """The kernel's timer may tick more seldom than the profiler asks (every 4 ms in a virtual machine): the samples are shares of the processor time the machine itself counted."""
    for thread, known in (("render", "cpu_render_ms"), ("server", "cpu_server_ms")):
        rows = [x for x in r["prof"] if x[0] in ("cpu", "method") and x[1] == thread]
        seen = sum(float(x[4]) for x in rows if x[0] == "cpu")
        if not seen or known not in r["n"]: continue
        k = r["n"][known] / seen
        r.setdefault("scale", {})[thread] = k
        for x in rows:
            for i in (4, 5):
                if x[0] == "cpu" or i == 5: x[i] = str(float(x[i]) * k)
    # the others by the same measure
    k = r.get("scale", {}).get("render", 1)
    for x in r["prof"]:
        if x[1] in ("render", "server"): continue
        if x[0] == "cpu": x[4], x[5] = str(float(x[4]) * k), str(float(x[5]) * k)
        elif x[0] == "method": x[5] = str(float(x[5]) * k)


def read(folder):
    """scene -> list of rounds: numbers, pieces, the profile, the passes of the smoke"""
    scenes = collections.defaultdict(list)
    for f in sorted(glob.glob(f"{folder}/*.tsv")):
        r = dict(n={}, piece={}, prof=[], passes=collections.Counter(), pass_frames=0)
        for line in open(f):
            k, *v = line.rstrip("\n").split("\t")
            if k == "columns": r["columns"] = v
            elif k == "long": pass
            elif k == "piece": r["piece"][v[0]] = dict(zip(r["columns"], map(float, v[1:])))
            else:
                try: r["n"][k] = float(v[0])
                except ValueError: r["n"][k] = v[0]
        base = f[:-4]
        if os.path.exists(base + ".prof"): r["prof"] = [l.rstrip("\n").split("\t") for l in open(base + ".prof")]
        scaled(r)
        lines = open(base + ".passes", errors="replace").read().splitlines() if os.path.exists(base + ".passes") else []
        zone, stamps = "+0000", []
        for line in lines:
            if line.startswith("zone "): zone = line[5:]
            m = re.search(r"^\[(\S+ [\d:.]+)\].*PASSES of (\d+) frames, card's ms a frame [\d.]+:(.*)", line)
            if m: stamps.append((datetime.datetime.strptime(m[1] + zone, "%d%b%Y %H:%M:%S.%f%z").timestamp() * 1000, int(m[2]), m[3]))
        # a line tells of the period before the last (MatterCalls.card): only those that lie wholly in the window
        for i in range(2, len(stamps)):
            if stamps[i - 2][0] < r["n"]["from_ms"] or stamps[i - 1][0] > r["n"]["to_ms"]: continue
            n = stamps[i][1]; r["pass_frames"] += n
            for name, ms in re.findall(r" (\S.*?) (\d+\.\d+)(?= |$)", stamps[i][2]): r["passes"][name] += float(ms) * n
        scenes[os.path.basename(f).split(".")[0]].append(r)
    return scenes


def mean(rounds, of):
    got = [v for v in map(of, rounds) if v is not None]
    return sum(got) / len(got) if got else None


def show(v, digits=1): return "" if v is None else f"{v:.{digits}f}"


def table(head, rows):
    print("| " + " | ".join(head) + " |\n|" + "---|" * len(head))
    for r in rows: print("| " + " | ".join(r) + " |")
    print()


def systems(rounds, kind, thread, where, per):
    """system -> mean of the rounds, by `per` (round, row)"""
    out = collections.Counter()
    for r in rounds:
        for row in r["prof"]:
            if row[0] == kind and row[1] == thread and (where is None or row[2] == where): out[row[3]] += per(r, row) / len(rounds)
    return out


def matrix(title, scenes, columns, digits, least):
    names = collections.Counter()
    for c in columns.values(): names.update(c)
    rows = []
    for name in sorted(names, key=lambda n: (n.startswith("game"), -max(c[n] for c in columns.values()))):
        if max(c[name] for c in columns.values()) < least: continue
        rows.append([name] + [show(columns[s][name], digits) if columns[s][name] else "" for s in scenes])
    rows.append(["**all**"] + [show(sum(columns[s].values()), digits) for s in scenes])
    print(f"### {title}\n"); table(["system"] + scenes, rows)


def report(folder):
    data = read(folder)
    scenes = sorted(data, key=lambda s: ORDER.index(s) if s in ORDER else 99)
    print(f"## {os.path.basename(os.path.normpath(folder))}\n")
    if os.path.exists(f"{folder}/about"): print("```\n" + open(f"{folder}/about").read().strip() + "\n```\n")
    n = lambda key, scale=1: [show(mean(data[s], lambda r: r["n"][key] * scale if key in r["n"] else None), 1) for s in scenes]
    second = lambda key, scale: [show(mean(data[s], lambda r: r["n"][key] * scale / r["n"]["seconds"] if key in r["n"] else None), 1) for s in scenes]
    piece = lambda key, scale=1: [show(mean(data[s], lambda r: sum(p.get(key, 0) for p in r["piece"].values()) * scale), 1) for s in scenes]
    # a collection stops every thread: what is left of the longest (of those told one by one) is somebody's work or waiting
    moving = lambda kind: [show(mean(data[s], lambda r: max((float(x[3]) - float(x[5]) for x in r["prof"] if x[0] == "long" and x[1] == kind), default=None)), 1) for s in scenes]
    counted = any("card_textures_most" in r["n"] for rs in data.values() for r in rs)
    M = 1 / 2 ** 20
    rows = [["frames a second"] + second("frames", 1), ["frame, median, ms"] + n("frame_p50"), ["95 of 100 under, ms"] + n("frame_p95"), ["99 of 100 under, ms"] + n("frame_p99"), ["longest frame, ms"] + n("frame_max"), ["the same without the machine's stops, ms"] + moving("frame"),
            ["card, ms a frame"] + piece("card_ms"), ["render thread in the frame, ms"] + piece("work_ms"), ["card behind at the frame's end, ms"] + n("behind"),
            ["client tick, mean, ms"] + n("tick_mean"), ["of it our tick listeners, ms"] + [show(mean(data[s], lambda r: r["n"]["tick_ours"]), 2) for s in scenes], ["longest client tick, ms"] + n("tick_max"), ["the same without the stops, ms"] + moving("client tick"),
            ["server tick, mean, ms"] + n("server_mean"), ["server tick, 95 of 100 under, ms"] + n("server_p95"), ["longest server tick, ms"] + n("server_max"), ["the same without the stops, ms"] + moving("server tick"),
            ["garbage of all threads, MB/s"] + second("bytes_all", M), ["of the render thread, MB/s"] + second("bytes_render", M), ["the render thread without a core, ms"] + n("without_core_ms"), ["the game held by a limit of processor time, all threads, ms"] + n("held_ms"), ["collections"] + n("collections"), ["in them, ms"] + n("collecting_ms"), ["heap, most, MB"] + n("heap_most", M)]
    if counted:
        rows += [["draw calls a frame"] + piece("draws"), ["compute runs a frame"] + piece("dispatches"), ["uploads a frame"] + piece("uploads"), ["uploaded, KB a frame"] + piece("upload_bytes", 1 / 1024),
                 ["storage made on the card, KB a frame"] + piece("made_bytes", 1 / 1024), ["programs linked in the scene"] + n("programs"), ["calls that may wait, a frame"] + piece("waits"),
                 ["textures alive, most, MB"] + n("card_textures_most", M), ["buffers alive, most, MB"] + n("card_buffers_most", M)]
    if any("card_free_least" in r["n"] for rs in data.values() for r in rs): rows.append(["card's memory free, least, MB"] + n("card_free_least", M))
    print("### The scenes\n"); table([""] + scenes, rows)
    for s in scenes:
        for r in data[s]:
            if "refused" in r["n"]: print(f"{s}: the game refused: {r['n']['refused']}\n")

    frame = lambda r, row, col=4: float(row[col]) / max(r["n"]["frames"], 1)
    tick = lambda r, row: float(row[4]) / max(r["n"]["ticks"], 1)
    own = lambda r, row: (float(row[4]) - float(row[5])) / max(r["n"]["frames"], 1)
    whole = lambda r, row: float(row[4]) / r["n"]["seconds"]
    matrix("Render thread in the frame, processor ms a frame, without the driver", scenes, {s: systems(data[s], "cpu", "render", "frame", own) for s in scenes}, 2, 0.01)
    matrix("The same inside the driver", scenes, {s: systems(data[s], "cpu", "render", "frame", lambda r, row: frame(r, row, 5)) for s in scenes}, 2, 0.01)
    matrix("Client tick, processor ms a tick", scenes, {s: systems(data[s], "cpu", "render", "tick", tick) for s in scenes}, 2, 0.01)
    matrix("Server thread, processor ms a second", scenes, {s: systems(data[s], "cpu", "server", None, whole) for s in scenes}, 1, 0.5)
    matrix("Background threads, processor ms a second (1000: one core)", scenes, {s: systems(data[s], "cpu", "background", None, whole) for s in scenes}, 0, 2)
    print("### Threads, processor ms a second\n")
    rows = [["the whole game, by the system's own count"] + second("cpu_all_ms", 1)]
    known = {s: 0 for s in scenes}
    for t in ("render", "server", "background", "collector", "compiler"):
        part = {s: sum(systems(data[s], "cpu", t, None, whole).values()) for s in scenes}
        rows.append([t] + [show(part[s], 0) for s in scenes])
        for s in scenes: known[s] += part[s]
    rows.append(["the rest: a processor that draws, the profiler"] + [show(max(0, mean(data[s], lambda r: r["n"]["cpu_all_ms"] / r["n"]["seconds"]) - known[s]), 0) for s in scenes])
    table([""] + scenes, rows)

    def garbage(thread):
        def of(r, row):
            # the profiler gives the shares, the machine's own count the sum
            total = sum(float(x[2]) for x in r["prof"] if x[0] == "allocated" and (thread is None or x[1] == thread)) or 1
            known = r["n"]["bytes_render"] if thread == "render" else r["n"]["bytes_all"]
            return float(row[4]) / total * known * M / r["n"]["seconds"]
        return of
    matrix("Garbage of the render thread, MB/s", scenes, {s: systems(data[s], "bytes", "render", None, garbage("render")) for s in scenes}, 2, 0.02)
    every = {}
    for s in scenes:
        every[s] = collections.Counter()
        for t in {row[1] for r in data[s] for row in r["prof"] if row[0] == "bytes"}: every[s].update(systems(data[s], "bytes", t, None, garbage(None)))
    matrix("Garbage of all threads, MB/s", scenes, every, 1, 0.2)

    if any(r["passes"] for rs in data.values() for r in rs):
        got = {}
        for s in scenes:
            got[s] = collections.Counter()
            for r in data[s]:
                for k, v in r["passes"].items(): got[s][k] += v / max(r["pass_frames"], 1) / len(data[s])
        matrix("The smoke's passes on the card, ms a frame", scenes, got, 2, 0.02)
    for s in scenes:
        rows, columns = [], ["card_ms", "work_ms"] + (["draws", "dispatches", "uploads", "upload_bytes", "made_bytes", "waits"] if counted else []) + ["bytes"]
        names = dict.fromkeys(k for r in data[s] for k in r["piece"])
        value = lambda name, c: mean(data[s], lambda r: r["piece"].get(name, {}).get(c, 0))
        for name in names:
            if max(value(name, "card_ms"), value(name, "work_ms")) < 0.02 and value(name, "bytes") < 1024: continue
            rows.append([name, show(value(name, "card_ms"), 2), show(value(name, "work_ms"), 2)] + ([show(value(name, c), 1) for c in columns[2:-1]] if counted else []) + [show(value(name, "bytes") / 1024, 1)])
        print(f"<details><summary>{s}: the frame in pieces; the dearest methods; who makes the garbage</summary>\n")
        table(["piece", "card, ms", "processor, ms"] + (["draws", "computes", "uploads", "bytes up", "bytes of storage made", "waits"] if counted else []) + ["garbage, KB"], rows)
        tops, makers = collections.Counter(), collections.Counter()
        for r in data[s]:
            for row in r["prof"]:
                if row[0] == "method": tops[f"{row[1]} {row[2]} `{row[4]}` ({row[3]})"] += float(row[5]) / r["n"]["seconds"] / len(data[s])
                if row[0] == "maker":
                    total = sum(float(x[2]) for x in r["prof"] if x[0] == "allocated") or 1
                    makers[f"{row[1]} `{row[3]}` ({row[2]}): {row[4]}"] += float(row[5]) / total * r["n"]["bytes_all"] * M / r["n"]["seconds"] / len(data[s])
        table(["method (innermost of ours)", "ms a second"], [[k, show(v, 1)] for k, v in tops.most_common(18)])
        table(["garbage", "MB/s"], [[k, show(v, 2)] for k, v in makers.most_common(12)])
        print("</details>\n")
        print(f"<details><summary>{s}: the longest frames and ticks, and what stood in each</summary>\n")
        for i, r in enumerate(data[s], 1):
            seen, told = collections.Counter(), False
            for row in r["prof"]:
                if row[0] == "long":
                    seen[row[1]] += 1
                    told = seen[row[1]] <= 5
                    if not told: continue
                    print(f"- round {i}, **{row[1]} {row[3]} ms** at {row[2]} s: processor {row[4]}, without a core {row[8]}, all threads stood still {row[5]}" + (f" ({row[6]})" if row[6] else "") + (f"; {row[7]}" if row[7] else ""))
                elif row[0] == "stood" and told: print(f"    - {row[1]} `{row[2]}`")
            for row in r["prof"]:
                if row[0] == "gc" and "Cleanup" not in row[2]: print(f"- round {i}, collector at {row[1]} s: {row[2]}; {row[3]}")
            big = [row for row in r["prof"] if row[0] == "large"]
            if big: print(f"- round {i}, arrays of half a megabyte and more: " + "; ".join(f"{b[1]} of {b[5]} to {b[3]} MB {b[4]} `{b[6]}`" for b in big[:12]))
        print("\n</details>\n")


def beside(folders):
    """Before and after: the numbers a change is judged by, with the spread of the rounds."""
    all_data = [read(f) for f in folders]
    scenes = [s for s in ORDER if all(s in d for d in all_data)]
    keys = [("frames a second", lambda r: r["n"]["frames"] / r["n"]["seconds"]), ("frame, 95 of 100 under, ms", lambda r: r["n"]["frame_p95"]), ("card, ms a frame", lambda r: sum(p["card_ms"] for p in r["piece"].values())),
            ("client tick, ms", lambda r: r["n"]["tick_mean"]), ("our time on the render thread, ms/s", lambda r: sum(float(x[4]) for x in r["prof"] if x[0] == "cpu" and x[1] == "render" and not x[3].startswith(("game", "the bench"))) / r["n"]["seconds"]),
            ("our background time, ms/s", lambda r: sum(float(x[4]) for x in r["prof"] if x[0] == "cpu" and x[1] == "background" and not x[3].startswith(("game", "the bench"))) / r["n"]["seconds"]),
            ("garbage, MB/s", lambda r: r["n"]["bytes_all"] / 2 ** 20 / r["n"]["seconds"]), ("draw calls a frame", lambda r: sum(p.get("draws", 0) for p in r["piece"].values()))]
    rows = []
    for s in scenes:
        for name, of in keys:
            row = [s, name]
            for d in all_data:
                v = sorted(map(of, d[s])); row.append(f"{sum(v) / len(v):.1f}" + (f" ({v[0]:.1f}–{v[-1]:.1f})" if len(v) > 1 else ""))
            rows.append(row)
    table(["scene", "", *(os.path.basename(os.path.normpath(f)) for f in folders)], rows)


if __name__ == "__main__":
    if len(sys.argv) < 2: sys.exit(__doc__)
    report(sys.argv[1]) if len(sys.argv) == 2 else beside(sys.argv[1:])
