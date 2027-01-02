#!/usr/bin/env python3
"""What every system of the mod costs a dedicated server, scene by scene, in ms a tick, cores, memory and bytes to a player.

  tools/server_bench.py run [scene …] [--label main] [--after 600] [--cores 2] [--runs 1] [--crowd 0]     no scene named: all
  tools/server_bench.py table <dir> [<dir> …]       the tables of runs again; of two: side by side
  tools/server_bench.py table --reread <dir>        from the recordings anew, after a change of ServerCost.java
  tools/server_bench.py cost <file.jfr>             the same of any recording of a server, one from a real game too

A scene has a server of its own (the mod with -PworldMods, Create and Sable beside it), three stand-in players on real lines over the loopback (devtest BenchProbe) and no client that
would eat its cores. `during` is the scene, `after` the --after seconds that follow it (a swarm: a window for each number of drones). Ticks are exact (zentix.Tick), the parts of a tick are samples, one every 5 ms: a part of
which few samples are told is a guess. Compare only runs taken in turn (before, after, before, after): the same build differed by 10 to 25 % between
two hours of one machine; `mobs of the game: spawning`, which no change of ours touches, shows it. Everything lands in mod/run/bench/<label>/<scene>: result.json, the recordings, server.log. About 5 GB of memory, no card.
"""
import argparse
import datetime
import json
import os
import pathlib
import re
import shutil
import signal
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import line  # noqa: E402
import soak  # noqa: E402

BENCH = soak.MOD / "run" / "bench"
# the middle of the city: a street crossing, for its chunk is a multiple of four; far from where the world's own ground was made
AT = 8192
CITY = 28  # chunks to its edge
PLAYERS = {"Alpha": (-120, 0), "Bravo": (300, 40), "Charlie": (-60, 1400)}  # in the city beside it, at its edge, far outside

# scene: seconds it lasts, what it is
SCENES = {
    "idle": (120, "three players in the city, nothing happens"),
    "raid30": (90, "30 missiles at the city, 8 posts of air defense"),
    "raid100": (120, "100 missiles at the city, 8 posts of air defense"),
    "tnt37": (60, "37 TNT under a tower of 30 storeys"),
    "tnt500": (90, "500 TNT under a tower of 30 storeys"),
    "tnt10000": (120, "10,000 TNT in a tower of 30 storeys and round it"),
    "falls": (120, "every second house within 160 blocks blown out from below"),
    "fire": (600, "every second house within 160 blocks lit"),
    "nuke15": (120, "15 kt on the ground 150 blocks outside the city"),
    "nuke1000": (180, "1 Mt on the ground 150 blocks outside the city"),
    "swarm": (30, "1, 150, 600 and 2550 drones on their way at once, a window of its own for each number, over flat land"),
    "swarm-hills": (30, "the same over the game's own hills"),
}
# how many are in the air, one number after another, and the seconds of their flight: the first still fly when the last are measured
SWARM = (1, 150, 600, 2550)
SWARM_FLIES = 300


class Patient(soak.Rcon):
    """The server says it is done a moment before it opens its console."""

    def __call__(self, command):
        until = time.time() + 30
        while True:
            try:
                return super().__call__(command)
            except ConnectionRefusedError:
                if time.time() > until:
                    raise
                time.sleep(.5)


class Bench(line.Line):
    beside = ["-PworldMods"]

    def __init__(self, scene, args):
        soak.Soak.__init__(self, argparse.Namespace(seed=1, players=2, keep=False, heap=args.heap))
        self.rcon = Patient(self.rport)
        self.names, self.scene, self.bench, self.marks = [], scene, args, []
        self.hills = scene.endswith("-hills")

    def do(self, command):
        """A command of BenchProbe: a scene that is not there is not measured."""
        if "done" not in (said := self.rcon("bench " + command)):
            raise RuntimeError(f"{command}: {said}")

    def prepare(self):
        super().prepare()
        if self.hills:
            p = soak.SERVER / "server.properties"
            p.write_text("\n".join(row for row in p.read_text().splitlines() if not row.startswith(("level-type", "generator-settings"))) + "\n")

    def jfr(self, what, *more):
        out = self.jcmd(f"JFR.{what}", "name=bench", *more)
        if "rror" in out or "Could not" in out:
            raise RuntimeError(out)

    def go(self):
        self.prepare()
        # one key; the game adds the rest
        (soak.SERVER / "config/incoming-server.toml").write_text((f"[launch]\n\tmax_salvo = 100\n\tlaunch_near_player = false\n\tdrone_flight_time = {SWARM_FLIES}\n" if self.scene.startswith("swarm") else "") + "[nuclear]\n\tmax_yield = 1000\n")
        self.start_server(1)
        self.rcon("gamerule doWeatherCycle false")
        self.rcon("weather clear")
        self.rcon("time set 6000")
        if not self.hills:
            self.rcon(f"line city {AT} 0 {CITY}")
        for name, (x, z) in PLAYERS.items():
            self.rcon(f"soak load {AT + x} {z}")
        time.sleep(15)
        for name, (x, z) in PLAYERS.items():
            self.do(f"player {name} {AT + x} 141 {z}")
        for i in range(self.bench.crowd):
            self.do(f"player Crowd{i} {AT - 120 + i % 8} 141 {4 + i // 8}")
        self.rcon("effect give @a minecraft:resistance infinite 4")
        self.rcon("effect give @a minecraft:slow_falling infinite 0")
        # the strike's classes are read and compiled before what is measured, out of the city's reach
        self.rcon(f"incoming salvo missile 4 20 at {AT - 1500} -1200")
        self.rcon(f"incoming salvo drone 4 20 at {AT - 1500} -1200")
        self.ready()
        self.settle_chunks()
        self.jfr("start", "settings=profile", "jdk.ExecutionSample#period=5ms", "jdk.NativeMethodSample#period=5ms", "jdk.ThreadPark#threshold=1ms", "jdk.JavaMonitorEnter#threshold=1ms", "jdk.JavaMonitorWait#threshold=1ms", "maxsize=2g", f"filename={self.out / 'bench.jfr'}")
        time.sleep(5)
        lasts, _ = SCENES[self.scene]
        if self.scene.startswith("swarm"):
            self.rcon("incoming clear")  # the first ones have as long a flight
            for before, count in zip((0, *SWARM), SWARM):
                self.swarm(count - before, count)
                self.span(str(count), lasts, lambda: None)
        else:
            self.span("during", lasts, self.begin)
            if self.scene != "idle":
                self.span("after", self.bench.after, lambda: None)
        self.jfr("stop")
        for name in PLAYERS:
            shutil.move(soak.SERVER / f"line-{name}.jsonl", self.out)
        self.stop_server()

    def settle_chunks(self):
        """Until the ground of three players is sent, the compiler is done with it and the first strikes are over."""
        time.sleep(self.bench.settle)
        for _ in range(60):
            if "idle=true" in self.rcon("soak"):
                return
            time.sleep(2)
        raise RuntimeError("the first strikes do not end")

    def span(self, name, seconds, act):
        self.rcon("soak")
        t, queued = time.time(), self.queued()
        act()
        time.sleep(max(0, t + seconds - time.time()))
        queued = self.queued() - queued
        now = dict(p.split("=", 1) for p in self.rcon("soak").split())
        self.marks.append({"name": name, "queued": queued / max(1, int(now["ticks"])), "from": int(t * 1000), "to": int(time.time() * 1000), "chunks": now["chunks"], "entities": now["entities"], "types": now["types"], "idle": now["idle"]})
        soak.say(f"{self.scene} {name}: " + " ".join(f"{k}={now[k]}" for k in ("ticks", "avg", "p95", "worst", "over50", "entities", "idle", "types")))

    def queued(self):
        """ms the server's thread was ready to work and had no core, since its start (the kernel's own count)."""
        found = []
        for t in pathlib.Path(f"/proc/{self.pid()}/task").iterdir():
            try:
                if (t / "comm").read_text().strip() == "Server thread":
                    found.append([int(n) for n in (t / "schedstat").read_text().split()])
            except OSError:  # it ended
                pass
        # threads it started and nobody named go by its name too: it is the one that worked most
        return max(found)[1] / 1e6 if found else 0

    def ready(self):
        """What a scene needs before it begins."""
        if self.scene.startswith("raid"):
            for x in (-160, 0, 160):
                for z in (-160, 0, 160):
                    if x or z:
                        self.do(f"sam {AT + x} {z}")
        if self.scene.startswith("tnt"):
            self.do(f"tower {AT} 0")

    def swarm(self, more, count):
        """Ordered by fives, for the rounds of one order leave one after another: all are in the air before they are measured."""
        for n in range(0, more, 5):
            said = self.rcon(f"incoming salvo drone {min(5, more - n)} 150 at {AT} 0")
            if "rounds admitted" not in said:
                raise RuntimeError(said)
        time.sleep(12)
        said = self.rcon("incoming status").splitlines()[0]
        flying = int(re.search(r"in flight (\d+)", said)[1])
        if "queued" in said or flying != count:
            raise RuntimeError(f"{count} drones are to be in the air: {said}")

    def begin(self):
        s = self.scene
        if s.startswith("raid"):
            # one order takes no more than the server's largest salvo
            left = int(s[4:])
            while left:
                said = self.rcon(f"incoming salvo missile {left} 150 at {AT} 0")
                taken = re.search(r": (\d+) rounds admitted", said)
                if not taken or taken[1] == "0":
                    raise RuntimeError(said)
                left -= int(taken[1])
        elif s.startswith("tnt"):
            self.do(f"tnt {AT} 0 {s[3:]}")
        elif s == "falls":
            self.do(f"fell {AT} 0 10")
        elif s == "fire":
            self.do(f"burn {AT} 0 10")
        elif s.startswith("nuke"):
            soak.say(self.rcon(f"incoming nuke now at {AT + 16 * CITY + 150} 61 0 {s[4:]} ground"))


def cost(jfr, marks=(), cores=0):
    """One dict a window (tools/ServerCost.java)."""
    env = {k: v for k, v in os.environ.items() if k not in ("JAVA_TOOL_OPTIONS", "_JAVA_OPTIONS")}
    out = subprocess.run(["java", "-Xmx3g", str(soak.ROOT / "tools/ServerCost.java"), str(jfr)] + ([f"cores={cores}"] if cores else []) + [f"{m['name']}:{m['from']}:{m['to']}" for m in marks], capture_output=True, text=True, env=env)
    if out.returncode:
        raise RuntimeError(out.stderr)
    return [json.loads(row) for row in out.stdout.splitlines() if row.startswith("{")]


def chunk_waits(log, mark):
    """ms the server's thread stood for a chunk being made, each over 50 (devtest SyncWait). It naps for them by tenths of a millisecond, which no event of the recording tells."""
    rows = re.findall(r"^\[(\S+ [\d:.]+)\].*SYNC WAIT ([\d.]+) ms", log.read_text(errors="replace"), re.M) if log.exists() else []
    return [float(ms) for at, ms in rows if mark["from"] <= datetime.datetime.strptime(at, "%d%b%Y %H:%M:%S.%f").timestamp() * 1000 <= mark["to"]]


def sent(out, mark):
    """MB a player was sent in a window, his worst second, the packets that weigh most."""
    all_ = {}
    for name in PLAYERS:
        rows = [json.loads(r) for r in open(out / f"line-{name}.jsonl")]
        rows = [r for r in rows if "bytes" in r and mark["from"] <= r["t"] <= mark["to"]]
        kinds = {}
        for r in rows:
            for k, (_, b) in r["kinds"].items():
                kinds[k] = kinds.get(k, 0) + b
        top = sorted(kinds.items(), key=lambda k: -k[1])[:4]
        all_[name] = {"mb": sum(r["bytes"] for r in rows) / 2**20, "worstKb": max((r["bytes"] for r in rows), default=0) / 1024, "most": {k: b / 2**20 for k, b in top}}
    return all_


def write(out, result, marks):
    rows = cost(out / "bench.jfr", marks, result["cores"])
    for row, mark in zip(rows, marks):
        mark["chunkWaits"] = chunk_waits(out / "server.log", mark)
        row |= {"scene": result["scene"], "mark": mark, "sent": sent(out, mark)}
    (out / "result.json").write_text(json.dumps(result | {"windows": rows}, indent=1))
    return rows


def signals():
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    signal.signal(signal.SIGINT, signal.default_int_handler)


def run(scene, args, label):
    soak.RUN = BENCH / label / scene
    soak.SERVER = soak.RUN / "server"
    shutil.rmtree(soak.RUN, ignore_errors=True)
    b = Bench(scene, args)
    b.line = argparse.Namespace(takes=[(0, [])], lss=False, wave=None)
    b.out = soak.RUN
    try:
        b.go()
    finally:
        soak.stop_all()
        soak.started.clear()
        # it holds the signals off for good, and there are scenes to come
        signals()
    shutil.copy(soak.SERVER / "logs/latest.log", soak.RUN / "server.log")
    commit = subprocess.check_output(["git", "-C", str(soak.ROOT), "rev-parse", "--short", "HEAD"], text=True).strip()
    r = {"scene": scene, "commit": commit, "cores": args.cores or os.cpu_count(), "after": args.after}
    rows = write(soak.RUN, r, b.marks)
    shutil.rmtree(soak.SERVER / "world")
    detail(rows)


# --- tables

def waited(r):
    m = r.get("mark", {})
    return (f"; ready but without a free core {m['queued']:.2f} ms for every tick, its naps between ticks counted too" if "queued" in m else "") + (
        f"; {len(m['chunkWaits'])} waits for a chunk over 50 ms, {sum(m['chunkWaits']):.0f} ms together" if m.get("chunkWaits") else "")


def detail(rows, least=.02):
    for r in rows:
        if not r["ticks"]:
            print(f"\n{r['name']}: no zentix.Tick in it (a recording of an older build, or not of a server)")
            continue
        chunks = r["mark"]["chunks"] + " chunks loaded at the end; " if "mark" in r else ""
        print(f"\n**{r.get('scene', '')} {r['name']}**: {r['ticks']:.0f} ticks in {r['seconds']:.0f} s; {r['avg']:.2f} ms a tick ({r['cpu']:.2f} of them work, {r['collectedInTick']:.2f} memory collected{waited(r)}), 95 % {r['p95']:.1f}, 99 % {r['p99']:.1f}, worst {r['worst']:.0f}, "
              f"{r['over50']:.0f} over 50 ms; allocated {r['allocatedMb'] / max(1, r['seconds']):.0f} MB/s; {r['pauses']:.0f} collections, {r['pausedMs']:.0f} ms, longest {r['longestPause']:.0f}; heap after them {r['heapAfterMb']:.0f} MB; {chunks} {r['samples']:.0f} samples"
              + (f"; {100 * r['cut']:.0f} % of the stacks are cut short and may stand in a wrong line (-XX:FlightRecorderOptions=stackdepth=200)" if r["cut"] > .05 else ""))
        print("| system | ms a tick | stands and waits | between ticks | on other threads, % | allocated, MB/s | what holds it |\n|---|---|---|---|---|---|---|")
        by = {k: {p["system"]: p for p in r[k]} for k in ("systems", "waits", "between", "background", "allocation")}
        names = sorted({n for v in by.values() for n in v}, key=lambda n: -sum(by[k].get(n, {"cost": 0})["cost"] for k in ("systems", "waits", "between")))
        for n in names:
            get = lambda k: by[k].get(n, {"cost": 0})["cost"]  # noqa: E731
            heap = get("allocation") / max(1, r["seconds"])
            if get("systems") + get("waits") + get("between") < least and get("background") < .02 and heap < 1:
                continue
            main = by["systems"].get(n) or by["waits"].get(n) or by["between"].get(n) or by["background"].get(n) or by["allocation"].get(n)
            print(f"| {n} | {get('systems'):.2f} | {get('waits'):.2f} | {get('between'):.2f} | {100 * get('background'):.0f} | {heap:.1f} | " + "; ".join(f"{m} {100 * c / max(1e-9, main['cost']):.0f} %" for m, c in list(main["methods"].items())[:4]) + " |")
        print("Cores: " + ", ".join(f"{k} {v:.2f}" for k, v in list(r["cores"].items())[:8] if v > .005))
        for s in r["slowest"][:3]:
            print(f"- {s['ms']:.0f} ms ({s['cpu']:.0f} of work, {s['stood']:.0f} stood waiting, {s['collected']:.0f} memory collected) at {s['at']:.0f} s: " + "; ".join(s["held"]))
        for name, p in r.get("sent", {}).items():
            print(f"- {name} was sent {p['mb']:.2f} MB, {p['worstKb']:.0f} KB in the worst second: " + ", ".join(f"{k} {b:.2f}" for k, b in p["most"].items()))


def runs(d):
    """The folders of a label: of one run, or of several (<label>.1, .2 …)."""
    d = pathlib.Path(d)
    return [x for x in [d, *sorted(d.parent.glob(d.name + ".[0-9]*"))] if x.is_dir()]


def load(d):
    """Result of a scene: of several runs the one in the middle by its mean tick."""
    found = {}
    for x in runs(d):
        for f in x.glob("*/result.json"):
            r = json.loads(f.read_text())
            if "waits" not in r["windows"][0]:
                sys.exit(f"{f} is of an older bench: table --reread")
            found.setdefault(r["scene"], []).append(r)
    # a swarm's first window has one drone: it is judged by the last
    return {s: sorted(rs, key=lambda r: r["windows"][-1 if s.startswith("swarm") else 0]["avg"])[(len(rs) - 1) // 2] for s, rs in found.items()}


def matrix(label, a, least=.3):
    """Every system in every scene, ms a tick, `during / after`; dearest first by its worst place. Work, waits and what goes on between ticks together."""
    scenes = [s for s in SCENES if s in a]
    cost_ = {}
    for s in scenes:
        for i, w in enumerate(a[s]["windows"]):
            for k in ("systems", "waits", "between"):
                for p in w[k]:
                    cell = cost_.setdefault(p["system"], {}).setdefault(s, [0] * len(a[s]["windows"]))
                    cell[i] += p["cost"]
    print(f"\n| {label}: ms a tick, window by window (during / after), between ticks too | " + " | ".join(scenes) + " |\n|---|" + "---|" * len(scenes))
    for name, of in sorted(cost_.items(), key=lambda c: -max(map(max, c[1].values()))):
        if max(map(max, of.values())) >= least:
            print(f"| {name} | " + " | ".join(" / ".join(f"{v:.1f}" for v in of.get(s, [0] * len(a[s]["windows"]))) for s in scenes) + " |")


def table(dirs, details):
    all_ = [load(d) for d in dirs]
    for d, a in zip(dirs, all_):
        print(f"{pathlib.Path(d).name}: " + "; ".join(sorted({f"commit {r['commit']}, {r['cores']} cores, {r['after']} s after a scene" for r in a.values()})))
    if details:
        for a in all_:
            for s in SCENES:
                if s in a:
                    detail(a[s]["windows"])
    print("\n| scene | " + " | ".join(f"tick mean / 95 % / worst, ms | over 50 ms | MB/s | longest collection, ms | background cores | dearest systems, ms a tick" for _ in all_) + " |")
    print("|---|" + "---|" * 6 * len(all_))
    for s in SCENES:
        for i in range(max((len(a[s]["windows"]) for a in all_ if s in a), default=0)):
            when = next(a[s]["windows"][i]["name"] for a in all_ if s in a and i < len(a[s]["windows"]))
            cells = []
            for a in all_:
                w = a[s]["windows"][i] if s in a and i < len(a[s]["windows"]) else None
                if not w:
                    cells.append(" | " * 5)
                    continue
                back = sum(v for k, v in w["cores"].items() if k != "Server thread" and k != "Bench sink")
                top = [p for p in w["systems"] if p["cost"] >= .05][:4]
                cells.append(f"{w['avg']:.1f} / {w['p95']:.1f} / {w['worst']:.0f} | {w['over50']:.0f} | {w['allocatedMb'] / max(1, w['seconds']):.0f} | {w['longestPause']:.0f} | {back:.2f} | " + ", ".join(f"{p['system']} {p['cost']:.2f}" for p in top))
            if any(c.strip(" |") for c in cells):
                print(f"| {s} {when} | " + " | ".join(cells) + " |")
    for d, a in zip(dirs, all_):
        matrix(pathlib.Path(d).name, a)


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("what", choices=["run", "table", "cost"])
    a.add_argument("of", nargs="*", help="scenes, folders of runs or a recording: " + ", ".join(SCENES))
    a.add_argument("--label", default="run")
    a.add_argument("--after", type=int, default=600, help="seconds measured after the scene")
    a.add_argument("--settle", type=int, default=45)
    a.add_argument("--runs", type=int, default=1)
    a.add_argument("--cores", type=int, default=0, help="processors the server may use, or had when it was recorded (0: all)")
    a.add_argument("--crowd", type=int, default=0, help="so many more players stand together beside Alpha, as bots of one team do")
    a.add_argument("--heap", default="4g")
    a.add_argument("--details", action="store_true", help="table: every scene by system")
    a.add_argument("--reread", action="store_true", help="table: count the recordings anew")
    args = a.parse_args()
    if args.what == "cost":
        return detail(cost(args.of[0], cores=args.cores))
    if args.what == "table":
        for f in [f for d in (args.of if args.reread else []) for x in runs(d) for f in x.glob("*/result.json")]:
            r = json.loads(f.read_text())
            marks = [w["mark"] for w in r.pop("windows")]
            write(f.parent, r, marks)
        return table(args.of or [BENCH / args.label], args.details)
    if wrong := [s for s in args.of if s not in SCENES]:
        a.error(f"no such scene: {wrong}")
    signals()
    # an older run of the same scenes under this label is not mixed into the table
    for x in runs(BENCH / args.label):
        for scene in args.of or SCENES:
            (x / scene / "result.json").unlink(missing_ok=True)
    os.environ["JAVA_TOOL_OPTIONS"] = os.environ.get("JAVA_TOOL_OPTIONS", "") + " -Dincoming.line=true -Dincoming.bench=true -XX:FlightRecorderOptions=stackdepth=200" + (f" -XX:ActiveProcessorCount={args.cores}" if args.cores else "")
    if args.cores:
        os.sched_setaffinity(0, range(args.cores))
    failed = []
    for n in range(args.runs):
        for scene in args.of or SCENES:
            soak.say(f"--- {scene}: {SCENES[scene][1]}")
            try:
                run(scene, args, args.label if args.runs == 1 else f"{args.label}.{n + 1}")
            except Exception as e:  # noqa: BLE001 the other scenes are still wanted
                soak.say(f"{scene} FAILED: {e!r}")
                failed.append(scene)
    table([BENCH / args.label], False)
    if failed:
        sys.exit("failed: " + ", ".join(failed))


if __name__ == "__main__":
    main()
