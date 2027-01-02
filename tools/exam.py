#!/usr/bin/env python3
"""The exam every part of the engine has to pass: scenes in a running server, what came of each, and whether that is in its band and no worse than today.

  tools/exam.py run                      the short set, a few minutes: at every merge
  tools/exam.py run --full               all of it: at night
  tools/exam.py run fire burst           all scenes of these parts (burst, solid, fire, craft, world, weapon, city), or scenes by a regular expression: 'tnt-.*' r1
      [--way old|new|both] [--repeat 3] [--label name] [--jobs 1] [--no-build]
  tools/exam.py cut [--way old]          scenes cut short: the server stopped in order, and killed right after a save, at several ticks; started again, and held to the same bands
  tools/exam.py hour [--minutes 60]      a server with two players and everything going on: bursts at home, strikes, fires, mending, sleep, leaving and joining in the middle, a restart; what each round left
  tools/exam.py table <label> [<label>]  the tables of a run again; of two: what the second has worse than the first
  tools/exam.py today <label>            keeps a run as what is today: mod/src/devtest/resources/exam/today.json (from --repeat 3 or more)
  tools/exam.py list                     every scene with its bands

A scene is built on flat ground of its own, a thousand blocks from the next, and watched until two seconds pass without a change (devtest exam/Scenes). Bands: exam/bands.json, each with its reason, and exam/cases.json (the
twenty and the real cases, written before any law was run on them). `worse than today` is beyond the worst of today's own runs by a margin of its own (WORSE below).
`new` is the developer's switch the engine is chosen by (-Plaw=new, blast/run/Bursts): what it does not do yet goes the old way there too.
--jobs over 1 is for outcomes alone: times are then not told. About 5 GB of memory a job, no card. Everything lands in mod/run/exam/<label>.
"""
import argparse
import json
import os
import pathlib
import re
import shutil
import signal
import statistics
import subprocess
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import line  # noqa: E402
import soak  # noqa: E402

RUN = soak.MOD / "run" / "exam"
HOME = soak.MOD / "src/devtest/resources/exam"
PARTS = ("burst", "solid", "fire", "craft", "world", "weapon", "city", "stirs")
# measure: how much over the worst of today's runs is worse (times it, plus it)
WORSE = {"hangs": (1, 2), "first": (1.3, 4), "most of it": (1.3, 10), "still at": (1.3, 40), "longest tick": (1.3, 10), "tick 95": (1.3, 2), "server ms": (1.3, 50), "work ms": (2, 200), "burns": (1.3, 5)}
TIMES = ("longest tick", "tick 95", "server ms", "work ms")


def server(where, chosen, way, repeat, extra=()):
    """One server on a world of its own; gives the process."""
    world = where / "server"
    world.mkdir(parents=True, exist_ok=True)
    port = soak.port()
    (world / "eula.txt").write_text("eula=true")
    (world / "server.properties").write_text("\n".join([
        "server-ip=127.0.0.1", f"server-port={port}", "online-mode=false", "enable-rcon=false", "spawn-protection=0", "level-seed=20260927", "difficulty=normal", "allow-flight=true", "view-distance=5",
        "simulation-distance=5", "max-tick-time=-1", "motd=exam", "level-type=minecraft\\:flat", "generate-structures=false", f"generator-settings={line.GROUND}"]))
    (world / "config/spark").mkdir(parents=True, exist_ok=True)
    (world / "config/spark/config.json").write_text('{"backgroundProfiler": false}')
    subprocess.check_call([sys.executable, str(soak.ROOT / "tools/rig_config.py"), str(world)])
    name = "exam-" + re.sub(r"\W", "-", str(where.relative_to(RUN)))
    subprocess.check_call(["./gradlew", "--daemon", "--console=plain", "-q", "rigLaunch", "-PworldMods", "-PrigRun=runServer", f"-PserverDir={world.relative_to(soak.MOD)}", f"-PrigOut={name}"], cwd=soak.MOD, stdout=open(where / "gradle.out", "a"), stderr=subprocess.STDOUT)
    env = dict(os.environ)
    (where / "chosen.txt").write_text(chosen)
    flags = ["-Xms5g", "-Xmx5g", "-Dincoming.bench=true", f"-Dincoming.exam={chosen}", f"-Dincoming.exam.out={where / 'scenes.jsonl'}", f"-Dincoming.exam.repeat={repeat}", *(["-Dzentix.law=new", "-Dzentix.laws=true"] if way == "new" else []), *extra]
    env["JAVA_TOOL_OPTIONS"] = env.get("JAVA_TOOL_OPTIONS", "") + " " + " ".join(f"'{f}'" if re.search(r"[|()*\s]", f) else f for f in flags)
    return soak.spawn([str(soak.MOD / f"build/rig/{name}.sh")], where / "server.out", env)


def rows(where):
    f = where / "scenes.jsonl"
    return [json.loads(r) for r in f.read_text().splitlines()] if f.exists() else []


def wait(jobs, limit):
    """Until every server has told `done`; one that ended without it is a fault of its own."""
    until, told = time.time() + limit, 0
    while any(p.poll() is None for p, _ in jobs):
        n = sum(len(rows(w)) for _, w in jobs)
        if n != told:
            told = n
            last = [rows(w)[-1]["scene"] for _, w in jobs if rows(w)]
            soak.say(f"{n}: {' '.join(last)}")
        if time.time() > until:
            soak.stop_all()
            raise SystemExit("out of time; what was told: " + str([str(w) for _, w in jobs]))
        time.sleep(2)
    for p, w in jobs:
        if p in soak.started:
            soak.started.remove(p)
        if not rows(w) or rows(w)[-1]["scene"] != "done":
            soak.say(f"THE SERVER ENDED BEFORE ITS TIME: {w}/server.out")
            (w / "broken").write_text("")


def scenes():
    """Ids, parts and the short set, read from the game's own list (exam/scenes.json, written by a run of it)."""
    return json.loads((HOME / "scenes.json").read_text())


def chosen(args):
    known = scenes()
    if not args.what:
        return [s["id"] for s in known if args.full or s["quick"]]
    out = []
    for s in known:
        if any(w in PARTS and w in s["parts"].split() or w not in PARTS and re.fullmatch(w, s["id"]) for w in args.what):
            out.append(s["id"])
    # new ones, which the list learns of when they are played
    return out + [w for w in args.what if w not in PARTS and not any(re.fullmatch(w, s["id"]) for s in known)]


def play(args, way, label):
    where, known = RUN / label, scenes()
    shutil.rmtree(where, ignore_errors=True)
    ids = chosen(args)
    # long ones apart, or one server would have them all
    # and a nuke after all others, in a world of its own: its ruins reach kilometres
    last = [s["id"] for s in scenes() if s["id"] in ids and "nuke" in s["parts"].split()]
    ids = [i for i in ids if i not in last]
    parts = [ids[i::args.jobs] for i in range(args.jobs)]
    began, jobs, all_jobs = time.time(), [], []
    for i, p in enumerate([x for x in parts if x] + [[x] for x in last]):
        if p[0] in last and jobs:
            wait(jobs, args.limit * 60)
            jobs = []
        d = where / f"job{i}"
        d.mkdir(parents=True)
        jobs.append((server(d, "|".join(p), way, args.repeat), d))
        all_jobs.append(jobs[-1])
    wait(jobs, args.limit * 60)
    jobs, ids = all_jobs, ids + last
    for _, d in jobs:
        if (d / "scenes.json").exists():
            shutil.copy(d / "scenes.json", HOME)
    # asked by an expression the list did not know yet
    ids = [s["id"] for s in scenes() if re.fullmatch("|".join(ids), s["id"])]
    strangers = [s["id"] for s in scenes() if s["id"] not in {k["id"] for k in known}]
    if strangers:
        soak.say("new scenes, which parts, --full and the short set take from the next run on: " + " ".join(strangers))
    (where / "run.json").write_text(json.dumps({"way": way, "jobs": args.jobs, "repeat": args.repeat, "asked": ids, "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], text=True, cwd=soak.ROOT).strip(), "seconds": round(time.time() - began)}))
    return label


# scene: ticks after the cause at which the server ends: blocks are going, pieces are in the air, most of it lies, a fire burns
CUTS = {"tnt-flats-in": (14, 40), "chest": (12,), "tnt-tower-foot": (14,), "fire-house": (600,), "tnt-heap-37": (16,)}


def cut(args):
    """What stands at the end has to be what it would have been, with the same belongings in it and nothing in the air, though the server went down on the way; something has to have been under way, and to go on."""
    label = args.label or f"cut-{args.way}"
    where = RUN / label
    shutil.rmtree(where, ignore_errors=True)
    todo = [(s, t, how) for s, ticks in CUTS.items() if not args.what or s in args.what for t in ticks for how in ("stop", "kill")]
    began = time.time()
    for scene, t, how in todo:
        d = where / f"job-{scene}-{t}-{how}"
        d.mkdir(parents=True)
        p = server(d, scene, args.way, 1, (f"-Dincoming.exam.cut={t}:{how}",))
        code = p.wait(timeout=600)
        soak.started.remove(p)
        if code != (9 if how == "kill" else 0):
            raise SystemExit(f"{scene}: the server was to {how}, and ended with {code}: {d}/server.out")
        if not (d / f"{scene}.before").exists():
            raise SystemExit(f"{scene} was not cut: {d}/server.out")
        p = server(d, scene, args.way, 1, ("-Dincoming.exam.resume=true",))
        wait([(p, d)], 900)
        for r in (told := rows(d)):
            r["scene"] = f"{scene}, {how} at {t}" if r["scene"] == scene else r["scene"]
        (d / "scenes.jsonl").write_text("".join(json.dumps(r) + "\n" for r in told))
    (where / "run.json").write_text(json.dumps({"way": args.way, "jobs": 1, "repeat": 1, "asked": [f"{s}, {h} at {t}" for s, t, h in todo], "commit": subprocess.check_output(["git", "rev-parse", "HEAD"], text=True, cwd=soak.ROOT).strip(), "seconds": round(time.time() - began)}))
    return label


class Hour(soak.Soak):
    """Two whole clients that draw nothing and a settlement of theirs; rounds of some eight minutes, each ended by asking the server and both clients what stands there."""
    beside = ["-PworldMods"]
    PLANS = (("r7d", 20, 0), ("t2a", 20, 24), ("t3a", 44, 0), ("t10a", 44, 24), ("t18a", 20, 46), ("r7d", 44, 46))

    def __init__(self, args):
        super().__init__(argparse.Namespace(seed=args.seed, players=2, keep=False, heap="4g", client_heap="2200m"))
        self.minutes, self.found, self.at = args.minutes, [], 200

    def find(self, what):
        self.found.append(what)
        soak.say("FOUND: " + what)

    def start(self, n):
        os.environ["JAVA_TOOL_OPTIONS"] = self.java + " -Dincoming.exam.hands=true"
        self.start_server(n)
        os.environ["JAVA_TOOL_OPTIONS"] = self.java
        for rule in ("doMobSpawning true", "playersSleepingPercentage 100", "doFireTick true"):
            self.rcon("gamerule " + rule)

    def ask(self, what, command, good):
        """A player's deed that has to succeed, or the round proves less than it says."""
        said = self.rcon("execute in overworld run " + command).strip()
        soak.say(f"{what}: {said[:200]}")
        if not re.search(good, said):
            self.find(f"{what} did not work: {said[:200]}")
        return said

    def quiet(self, limit):
        """Seconds until nothing falls and no strike is under way."""
        t = time.time()
        while time.time() - t < limit:
            if "busy=false" in self.rcon(f"execute in overworld run exam busy {self.mx} {self.y} {self.mz}"):
                return time.time() - t
            time.sleep(1)
        self.find(f"still busy after {limit} s")
        return limit

    def same(self, when, whole=False):
        """What stands in each house by the server's word and by the eyes of each player."""
        for name in self.names:
            self.rcon(f"execute in overworld run tp {name} {self.mx} {self.y + 22} {self.mz}")
        time.sleep(8)
        for plan, x, z in self.PLANS:
            a = (self.x + x - 3, self.y - 4, self.z + z - 3)
            b = (a[0] + 30, self.y + 40, a[2] + 20)
            hangs = self.rcon("execute in overworld run exam hangs {} {} {} {} {} {}".format(*a, *b)).strip()
            if not hangs.startswith("0 "):
                self.find(f"{when}: hangs in the air by {plan}: {hangs}")
            if whole and not (left := self.rcon(f"execute in overworld run exam whole {self.x + x} {self.y} {self.z + z}").strip()).startswith("0 "):
                self.find(f"{when}: {plan} is not as it was built: {left}")
            told = self.rcon("execute in overworld run exam land {} {} {} {} {} {}".format(*a, *b)).strip()
            for name in self.names:
                log = soak.RUN / name / "logs/latest.log"
                seen = log.read_text(errors="replace").count("SOAK sees")
                self.tell(name, "land {} {} {} {} {} {}".format(*a, *b))
                t = time.time()
                while log.read_text(errors="replace").count("SOAK sees") == seen and time.time() - t < 20:
                    time.sleep(.2)
                eyes = re.findall(r"SOAK sees (.*)", log.read_text(errors="replace"))
                if not eyes or eyes[-1].strip() != told:
                    again = self.rcon("execute in overworld run exam land {} {} {} {} {} {}".format(*a, *b)).strip()
                    if not eyes or eyes[-1].strip() != again:
                        self.find(f"{when}: {name} sees another {plan} than stands there: {eyes[-1:]} for {again}")

    def settle_in(self):
        c = self.rcon
        self.x, self.z = 200, 200
        self.move("Alpha", self.x, self.z)
        time.sleep(10)
        self.y = 90
        for plan, x, z in self.PLANS:
            soak.say(f"{plan}: " + c(f"execute in overworld run exam house {plan} {self.x + x} {self.y} {self.z + z}").strip())
        self.mx, self.mz = self.x + 38, self.z + 30
        c(f"execute in overworld run fill {self.x + 10} {self.y - 1} {self.z - 8} {self.x + 18} {self.y - 1} {self.z + 60} minecraft:stone_bricks")
        for i, name in enumerate(self.names):
            c(f"execute in overworld run tp {name} {self.x + 13} {self.y} {self.z + 6 * i}")
            c(f"gamemode survival {name}")
            c(f"execute in overworld run setblock {self.x + 12} {self.y} {self.z + 50 + 3 * i} minecraft:red_bed[facing=south,part=foot]")
            c(f"execute in overworld run setblock {self.x + 12} {self.y} {self.z + 51 + 3 * i} minecraft:red_bed[facing=south,part=head]")
        c("effect give @a minecraft:resistance infinite 2")

    def house(self, n):
        plan, x, z = self.PLANS[n]
        return self.x + x, self.z + z

    def play(self, n):
        c, here = self.rcon, "execute in overworld run "
        a, b = self.names
        c("time set 1000")
        for i, name in enumerate(self.names):
            c(here + f"tp {name} {self.x + 13} {self.y} {self.z + 6 * i}")
        # a TNT in one house, a creeper in the next, while both stand in the street
        x, z = self.house(n % 6)
        c(here + f"summon tnt {x + 3.5} {self.y} {z + 3.5} {{fuse:40}}")
        time.sleep(1)
        x2, z2 = self.house((n + 1) % 6)
        c(here + f"summon creeper {x2 + 3.5} {self.y} {z2 + 3.5} {{ignited:1b}}")
        # one leaves in the middle of it and is back while it still settles
        time.sleep(1.5)
        self.tell(b, "out")
        time.sleep(4)
        self.tell(b, "in")
        self.quiet(60)
        self.wait_players(90)
        self.same("after a burst at home")
        # he mends it, the other mines under a wall meanwhile
        self.ask("mends", f"exam mend {a} {x} {self.y} {z} 400", "placed [1-9].* refused 0")
        soak.say("digs: " + c(here + f"exam dig {b} {x2} {self.y} {z2} {x2 + 4} {self.y + 1} {z2}").strip())
        time.sleep(5)
        # fire in a third house, strikes on the fourth; the players look on
        x3, z3 = self.house((n + 2) % 6)
        self.ask("fire", f"exam light {a} {x3 + 3} {self.y + 3} {z3 + 3}", "SUCCESS|CONSUME|no floor")
        x4, z4 = self.house((n + 3) % 6)
        self.ask("drones", f"incoming salvo drone 2 10 at {x4 + 5} {z4 + 5}", "2")
        self.ask("rockets", f"incoming salvo rocket 10 25 at {x4 + 5} {z4 + 5}", "10")
        time.sleep(30)
        # a heap in the street: whoever stands there dies, and comes back
        c(here + f"fill {self.x + 32} {self.y} {self.z + 18} {self.x + 34} {self.y + 2} {self.z + 20} minecraft:tnt")
        c(here + f"tp {b} {self.x + 30} {self.y} {self.z + 19}")
        c(here + f"summon tnt {self.x + 33} {self.y + 3} {self.z + 19} {{fuse:5}}")
        time.sleep(3)
        # night falls upon it; both lie down
        c("time set 13500")
        for i, name in enumerate(self.names):
            c(here + f"tp {name} {self.x + 13} {self.y} {self.z + 50 + 3 * i}")
        self.quiet(90)
        said = [c(here + f"exam sleep {name} {self.x + 12} {self.y} {self.z + 51 + 3 * i}").strip() for i, name in enumerate(self.names)]
        time.sleep(8)
        now = int(re.search(r"(\d+)", c("time query daytime"))[1])
        soak.say(f"sleep: {said}, then {now} of the day")
        if any(s != "sleeps" for s in said) or now > 13000:
            self.find(f"round {n + 1}: they lay down ({said}), and it is {now} of the day")
        self.quiet(90)
        # far away and home again: its ground goes out of memory and comes back
        for name in self.names:
            self.move(name, 2500, 2500)
        time.sleep(40)
        for name in self.names:
            self.move(name, self.x + 13, self.z + 3, y=self.y)
        time.sleep(15)
        self.same("after a journey")
        for i in range(6):
            x, z = self.house(i)
            self.ask(f"mends {i}", f"exam mend {self.names[i % 2]} {x} {self.y} {z} 9000", "refused 0")
        time.sleep(5)
        self.same("mended", whole=True)

    def go(self):
        self.java = os.environ.get("JAVA_TOOL_OPTIONS", "")
        self.prepare()
        self.start(1)
        self.start_clients()
        self.settle_in()
        self.rcon("soak")
        began, n, out = time.time(), 0, []
        while time.time() - began < self.minutes * 60:
            self.play(n)
            n += 1
            tick = dict(p.split("=", 1) for p in self.rcon("soak").split())
            out.append({"round": n, **{k: tick[k] for k in ("ticks", "avg", "p95", "p99", "worst", "over50", "entities", "chunks")}})
            soak.say(json.dumps(out[-1]))
            if n % 3 == 0:  # the server goes down while a tower falls, and the players come back by themselves
                x, z = self.house(4)
                self.rcon(f"execute in overworld run summon tnt {x + 3.5} {self.y} {z + 3.5} {{fuse:1}}")
                time.sleep(1.5)
                for name in self.names:  # or each try to come in meanwhile is an error of theirs
                    self.tell(name, "out")
                self.stop_server()
                self.start(n)
                for name in self.names:
                    self.tell(name, "in")
                self.wait_players(300)
                time.sleep(20)
                self.quiet(120)
                self.same("after a restart in the middle of a fall")
                # what it remembered of the houses went with it
                for plan, hx, hz in self.PLANS:
                    self.rcon(f"execute in overworld run exam house {plan} {self.x + hx} {self.y} {self.z + hz}")
                self.rcon("soak")
        self.stop_server()
        for log in [*soak.SERVER.glob("logs/latest.log"), *soak.RUN.glob("server-*.log"), *(soak.RUN / x / "logs/latest.log" for x in self.names)]:
            for row in sorted({re.sub(r"^\[[^]]*\] ", "", r)[:200] for r in log.read_text(errors="replace").splitlines() if "/ERROR]" in r or "/FATAL]" in r}):
                self.find(f"{log.relative_to(soak.RUN)}: {row}")
        where = RUN / "hour"
        where.mkdir(parents=True, exist_ok=True)
        (where / "hour.json").write_text(json.dumps({"rounds": out, "found": self.found}, indent=1))
        print("\n| round | ticks | mean, 95 %, 99 %, longest, ms | over 50 ms | entities |\n|---|---|---|---|---|")
        for r in out:
            print(f"| {r['round']} | {r['ticks']} | {r['avg']}, {r['p95']}, {r['p99']}, {r['worst']} | {r['over50']} | {r['entities']} |")
        print("\n" + ("\n".join("- " + f for f in self.found) or "nothing was found"))
        return len(self.found)


def bands():
    out = {k: v for k, v in json.loads((HOME / "bands.json").read_text()).items() if not k.startswith("_")}
    for c in [c for f in ("cases", "stirs") for c in json.loads((HOME / f"{f}.json").read_text())["cases"]]:
        b = out.setdefault(c["id"], {})
        for z in c["bands"]:
            b.setdefault("zone " + z["of"], [100 * z["low"], 100 * z["high"], "twenty.md" if c["id"][0] == "t" else "laws-cases.md", "R"])
    return out


def value(row, measure):
    for head, of in (("zone ", "zones"), ("harm ", "harm"), ("gone ", "gone"), ("lies ", "lies")):
        if measure.startswith(head):
            return row.get(of, {}).get(measure[len(head):], 0 if of in ("gone", "lies") else None)
    return row.get(measure)


def gather(label):
    """scene: {measure: [of each run]}"""
    out, failed = {}, {}
    for d in sorted((RUN / label).glob("job*")):
        for r in rows(d):
            if r["scene"] == "done":
                continue
            # a house may burn for an hour and drop something in the very last tick it is watched
            if "failed" in r and not (r["parts"].startswith("fire") and r["failed"].startswith("still under way")):
                failed[r["scene"]] = r["failed"]
            s = out.setdefault(r["scene"], {})
            for k, v in r.items():
                if isinstance(v, dict) and k in ("zones", "harm"):
                    for z, n in v.items():
                        s.setdefault(("zone " if k == "zones" else "harm ") + z, []).append(n)
                elif isinstance(v, (int, float)) and not isinstance(v, bool) and k != "run":
                    s.setdefault(k, []).append(v)
            s.setdefault("rows", []).append(r)
    return out, failed


def table(label, against=None):
    """What is in, out and worse. Gives how many are out or worse."""
    told, failed = gather(label)
    run = json.loads((RUN / label / "run.json").read_text())
    want = bands()
    each, order = want.pop("every", {}), want.pop("order", [])
    alike = want.pop("alike", [])
    today = json.loads((HOME / "today.json").read_text())["scenes"] if (HOME / "today.json").exists() else {}
    if against:
        today = {k: {m: [min(v), statistics.median(v), max(v)] for m, v in s.items() if m != "rows"} for k, s in gather(against)[0].items()}
    timed = run["jobs"] == 1
    print(f"\n## {label}: {run['way']} way, {run['commit'][:10]}, {run['seconds']} s" + ("" if timed else ", several servers at once: times not told"))
    print("\n| scene | lost | hangs | first, half, most of it, still: ticks | longest tick, 95 %, ms | work, ms | out of its band | worse than today |\n|" + "---|" * 8)
    out = worse = inside = old = unknown = 0
    for scene in run["asked"]:
        if scene not in told:
            print(f"| {scene} | NOT PLAYED | | | | | | |")
            out += 1
            continue
        s = told[scene]
        if scene in failed and "blocks" not in s:
            print(f"| {scene} | FAILED: {failed[scene]} | | | | | | |")
            out += 1
            continue
        bad, more = ["FAILED: " + failed[scene]] if scene in failed else [], []
        if len(s["rows"]) < run["repeat"]:
            bad.append(f"played {len(s['rows'])} times of {run['repeat']}")
        mine = {**each, **want.get(scene.split(",")[0], {})}
        if "," in scene:  # when it was is another question after a start of the server
            mine = {m: b for m, b in mine.items() if m not in ("first", "most of it", "longest tick", "tick 95", "bursts", "lit", "not taken")}
            if value(s["rows"][0], "lost") <= value(s["rows"][0], "lost at the cut"):
                bad.append("nothing went on after the cut")
        outside = set()
        for m, (low, high, why, _) in mine.items():
            got = [value(r, m) for r in s["rows"]]
            if None in got:
                bad.append(f"{m}: not told")
                continue
            if m in TIMES and not timed:
                continue
            middle = statistics.median(got)
            if not low - 1e-9 <= middle <= high + 1e-9:
                outside.add(m)
                was = today.get(scene, {}).get(m)
                like = was and not low - 1e-9 <= was[1] <= high + 1e-9
                old += bool(like)
                bad.append(f"**{m} {middle:g}** for {low:g} to {high:g} ({why}" + (f"; today {was[1]:g}, out too" if like else f"; today {was[1]:g}" if was else "") + ")")
            else:
                inside += 1
        for m, (times, plus) in WORSE.items():
            if "," in scene or m not in s or m not in today.get(scene, {}) or m in TIMES and not timed:
                continue
            was, now = today[scene][m][2], statistics.median(s[m])
            if now > was * times + plus:
                more.append(f"{m} {now:g}, was {today[scene][m][1]:g}")
        out += bool(bad)
        worse += bool(more)
        if scene.split(",")[0] not in today:
            unknown += 1
            more.append("today is not known")
        mid = lambda m: statistics.median(s.get(m, [0]))  # noqa: E731
        zone = next((m for m in s if m.startswith("zone ")), None)
        lost = f"{mid('lost'):g}" + (f" ({mid(zone):g} % of {zone[5:]})" if zone else "")
        print(f"| {scene} | {lost} | {mid('hangs'):g} | {mid('first'):g}, {mid('half'):g}, {mid('most of it'):g}, {mid('still at'):g} | " + (f"{mid('longest tick'):g}, {mid('tick 95'):g} | {mid('work ms'):g}" if timed else "- | -") + f" | {'; '.join(bad)} | {'; '.join(more)} |")
    for a, b, m, within, why in alike:
        ma, mb = (m.split("|") * 2)[:2]
        if a in told and b in told and ma in told[a] and mb in told[b]:
            x, y = statistics.median(told[a][ma]), statistics.median(told[b][mb])
            if abs(x - y) > within:
                out += 1
                print(f"\nNOT ALIKE: {m} of {a} is {x:g}, of {b} {y:g}, within {within} was asked: {why}")
        elif a in run["asked"] and b in run["asked"]:
            out += 1
            print(f"\nNOT COMPARED: {a} and {b}, {m}")
    for less, more_, m, why in order:
        ma, mb = (m.split("|") * 2)[:2]
        if less in told and more_ in told and ma in told[less] and mb in told[more_]:
            a, b = statistics.median(told[less][ma]), statistics.median(told[more_][mb])
            if a > b + 8:
                out += 1
                print(f"\nOUT OF ORDER: {m} of {less} is {a:g}, of {more_} {b:g}: {why}")
    print(f"\n{len(run['asked'])} scenes; {inside} bands kept; {out} scenes out of a band ({old} bands that today misses as well); {worse} worse than {'today' if not against else against}" + (f"; of {unknown} today is not known" if unknown else ""))
    broken = [str(d.parent.name) for d in (RUN / label).glob("job*/broken")]
    if broken:
        out += 1
        print("A SERVER ENDED BEFORE ITS TIME: " + " ".join(broken))
    return out + worse


def keep(label):
    (told, failed), kept = gather(label), 0
    run = json.loads((RUN / label / "run.json").read_text())
    if run["way"] != "old" or run["repeat"] < 2 or list((RUN / label).glob("job*/broken")):
        raise SystemExit("today is a whole run of the old way, played more than once")
    f = HOME / "today.json"
    old = json.loads(f.read_text()) if f.exists() else {"scenes": {}}
    for scene, s in told.items():
        if scene in failed:
            continue
        if len(s["rows"]) == run["repeat"]:  # with several servers at once its times say nothing and are not kept
            old["scenes"][scene] = {m: [min(v), statistics.median(v), max(v)] for m, v in s.items() if m != "rows" and (run["jobs"] == 1 or m not in TIMES)}
            old["scenes"][scene]["of"] = [run["commit"][:10], run["repeat"]]
            kept += 1
    old["of"] = {"cores": os.cpu_count()}
    f.write_text("{\n\"of\": " + json.dumps(old["of"]) + ",\n\"scenes\": {\n" + ",\n".join(f"{json.dumps(k)}: {json.dumps(v)}" for k, v in sorted(old["scenes"].items())) + "\n}}\n")
    print(f"{kept} of {len(told)} scenes kept in {f.relative_to(soak.ROOT)}")


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = a.add_subparsers(dest="do", required=True)
    r = sub.add_parser("run")
    r.add_argument("what", nargs="*")
    r.add_argument("--full", action="store_true")
    r.add_argument("--way", choices=("old", "new", "both"), default="old")
    r.add_argument("--repeat", type=int, default=1)
    r.add_argument("--jobs", type=int, default=1)
    r.add_argument("--label", default=None)
    r.add_argument("--limit", type=int, default=90, help="minutes")
    c = sub.add_parser("cut")
    c.add_argument("what", nargs="*")
    c.add_argument("--way", choices=("old", "new"), default="old")
    c.add_argument("--label", default=None)
    h = sub.add_parser("hour")
    h.add_argument("--minutes", type=int, default=60)
    h.add_argument("--seed", type=int, default=1)
    for name in ("table", "today"):
        sub.add_parser(name).add_argument("label", nargs="+")
    sub.add_parser("list")
    args = a.parse_args()
    if args.do == "table":
        return table(*args.label[:2][::-1]) if len(args.label) == 2 else table(args.label[0])
    if args.do == "today":
        return keep(args.label[0])
    if args.do == "list":
        want = bands()
        for s in scenes():
            print(s["id"], f"({s['parts']}{', short set' if s['quick'] else ''})")
            for m, (low, high, why, mark) in want.get(s["id"], {}).items():
                print(f"    {m}: {low:g} to {high:g}  {mark}  {why}")
        return 0
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(1))
    try:
        if args.do == "hour":
            return Hour(args).go()
        if args.do == "cut":
            return table(cut(args))
        ways = ["old", "new"] if args.way == "both" else [args.way]
        labels = [play(args, w, (args.label or "last") + (f"-{w}" if len(ways) > 1 else "")) for w in ways]
    finally:
        soak.stop_all()
    bad = 0
    for lb in labels:
        bad = table(lb)
    if len(labels) == 2:
        bad = table(labels[1], labels[0])
    return bad


if __name__ == "__main__":
    sys.exit(1 if main() else 0)
