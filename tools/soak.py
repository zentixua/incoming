#!/usr/bin/env python3
"""A dedicated server with the mod under hours of play, and what it holds at equal moments (after a clear and a full collection).

  tools/soak.py run [--hours 4] [--rounds 3] [--players 2] [--seed 1] [--no-nuke] [--town] [--keep] [--dumps 3,7]
  tools/soak.py table <dir>          the table of a run again

One hour is `rounds` rounds of dense play (about seven minutes each, some 250 rounds of munition), a measurement after each, one 15 kt burst in every
third, the first among them, then a restart of the server. More rounds than three: hours without a restart. --town: in each round a dense city of its own besides, with a player in it:
100 missiles, a dozen flames in every second house, every second house blown out from below, and then a burst beside it (Soak.BURSTS, in turn) in place of the 15 kt above. Players are whole clients that draw nothing (devtest SoakPlayer) under Xvfb, about 3.2 GB each; the server answers /soak (devtest SoakProbe), which also counts the bytes sent and holds a checkerboard of claims.
Everything lands in mod/run/soak: soak.jsonl, histograms <n>.histo (jcmd GC.class_histogram: compare two for who grew), server.log of each hour.
Who holds what grew: tools/heap.sh grew, on two of --dumps (the numbers `n` of soak.jsonl). --keep: the world of the last run goes on, its rows too
(`--keep --hours 1 --rounds 0`: only a restart and what is held after it).
"""
import argparse
import fcntl
import hashlib
import json
import os
import pathlib
import random
import re
import shutil
import signal
import socket
import struct
import subprocess
import sys
import time
import uuid

ROOT = pathlib.Path(__file__).resolve().parent.parent
MOD = ROOT / "mod"
RUN = MOD / "run" / "soak"
SERVER = RUN / "server"
NAMES = ["Alpha", "Bravo", "Charlie", "Delta"]
PASSWORD = uuid.uuid4().hex
started = []


def say(text):
    print(time.strftime("%H:%M:%S"), text, flush=True)


def port():
    return int(subprocess.check_output([sys.executable, str(ROOT / "tools/free_port.py")]))


def offline(name):
    h = bytearray(hashlib.md5(("OfflinePlayer:" + name).encode()).digest())
    h[6], h[8] = h[6] & 0x0F | 0x30, h[8] & 0x3F | 0x80
    return uuid.UUID(bytes=bytes(h))


def spawn(cmd, out, env):
    p = subprocess.Popen(cmd, stdout=open(out, "ab"), stderr=subprocess.STDOUT, env=env, start_new_session=True)
    started.append(p)
    return p


def stop_all():
    """Every process started here is the head of a session of its own: the whole session goes, KILL after the 20 s a world needs to be saved (rigs.md)."""
    for sig in (signal.SIGINT, signal.SIGTERM):
        signal.signal(sig, signal.SIG_IGN)  # a second Ctrl+C does not leave the clients behind
    for p in started:
        subprocess.run(["pkill", "-TERM", "-s", str(p.pid)], check=False)
    until = time.time() + 20
    while time.time() < until and any(p.poll() is None for p in started):
        time.sleep(.2)
    for p in started:
        subprocess.run(["pkill", "-KILL", "-s", str(p.pid)], check=False)


class Rcon:
    def __init__(self, at):
        self.at, self.sock = at, None

    def _packet(self, kind, body):
        data = struct.pack("<ii", 7, kind) + body.encode() + b"\0\0"
        self.sock.sendall(struct.pack("<i", len(data)) + data)
        size = struct.unpack("<i", self._read(4))[0]
        data = self._read(size)
        return struct.unpack("<i", data[:4])[0], data[8:-2].decode("utf-8", "replace")

    def _read(self, n):
        buf = b""
        while len(buf) < n:
            part = self.sock.recv(n - len(buf))
            if not part:
                raise ConnectionError("rcon closed")
            buf += part
        return buf

    def __call__(self, command):
        if self.sock is None:
            self.sock = socket.create_connection(("127.0.0.1", self.at), timeout=180)
            if self._packet(3, PASSWORD)[0] == -1:
                raise PermissionError("rcon password")
        return self._packet(2, command)[1]

    def close(self):
        if self.sock:
            self.sock.close()
        self.sock = None


class Soak:
    scenario = "soak"  # of the clients (devtest ClientScenario); tools/line.py has its own, and Gradle properties of the server beside
    beside = []
    # round after round: kilotons, and whether a missile brings it
    BURSTS = ((15, True), (1000, False), None, (1000, True), (15, False), None)
    CITY = 12  # chunks from its middle to its edge

    def __init__(self, args):
        self.args, self.random = args, random.Random(args.seed)
        self.port, self.rport = port(), port()
        while self.rport == self.port:
            self.rport = port()
        self.rcon = Rcon(self.rport)
        self.server = None
        self.fired = 0
        self.n = 0
        self.names = NAMES[:args.players]
        self.clients = []

    # --- the rig

    def prepare(self):
        RUN.parent.mkdir(parents=True, exist_ok=True)
        self.lock = open(RUN.parent / "soak.lock", "w")
        fcntl.flock(self.lock, fcntl.LOCK_EX | fcntl.LOCK_NB)  # another run's world is not to be swept away
        if not self.args.keep:
            shutil.rmtree(RUN, ignore_errors=True)
        SERVER.mkdir(parents=True, exist_ok=True)
        (SERVER / "eula.txt").write_text("eula=true")
        (SERVER / "server.properties").write_text("\n".join([
            "server-ip=127.0.0.1", f"server-port={self.port}", "online-mode=false", "enable-rcon=true", f"rcon.port={self.rport}", f"rcon.password={PASSWORD}",
            "broadcast-rcon-to-ops=false", "enable-query=false", "spawn-protection=0", "level-seed=20260927", "difficulty=normal", "allow-flight=true", "view-distance=10",
            "simulation-distance=8", "max-tick-time=-1", "motd=soak"]))
        (SERVER / "ops.json").write_text(json.dumps([{"uuid": str(offline("Alpha")), "name": "Alpha", "level": 4, "bypassesPlayerLimit": False}]))
        # spark's own profiler, always on beside the mod in these runs, gathers tens of MB an hour: a line up that is not ours
        (SERVER / "config/spark").mkdir(parents=True, exist_ok=True)
        (SERVER / "config/spark/config.json").write_text('{"backgroundProfiler": false}')
        subprocess.check_call([sys.executable, str(ROOT / "tools/rig_config.py"), str(SERVER)])
        if getattr(self.args, "town", False):
            (SERVER / "config/incoming-server.toml").write_text("[nuclear]\n\tmax_yield = 1000\n")
        gradle = ["./gradlew", "--no-daemon", "--console=plain", "-q", "rigLaunch"]
        subprocess.check_call(gradle + ["-PrigRun=runServer", f"-PserverDir={SERVER.relative_to(MOD)}", "-PrigOut=soak-server"] + self.beside, cwd=MOD)
        env = dict(os.environ, INCOMING_SCENARIO=self.scenario, INCOMING_MP_PORT=str(self.port), INCOMING_CLIENT_HEAP=getattr(self.args, "client_heap", "1200m"), INCOMING_MATTER_BRICKS="64", INCOMING_SIZE="320x240")
        for name in self.names:
            subprocess.check_call(gradle + ["-PrigRun=runClientScenario", f"-PscenarioDir={(RUN / name).relative_to(MOD)}", f"-PscenarioUser={name}", f"-PrigOut=soak-{name}"], cwd=MOD, env=env)

    def start_server(self, hour):
        log = SERVER / "logs/latest.log"
        if log.exists():
            shutil.move(log, RUN / f"server-{hour - 1}.log")
        env = dict(os.environ)
        env["JAVA_TOOL_OPTIONS"] = env.get("JAVA_TOOL_OPTIONS", "") + f" -Xmx{self.args.heap} -Dincoming.soak=true"
        if getattr(self.args, "town", False):
            env["JAVA_TOOL_OPTIONS"] += " -Dincoming.line=true -Dincoming.bench=true"
        t = time.time()
        self.server = spawn([str(MOD / "build/rig/soak-server.sh")], RUN / "server.out", env)
        while not (log.exists() and "RCON running on" in log.read_text(errors="replace")):  # some ms after "Done": a command sent between them is refused
            if self.server.poll() is not None or time.time() - t > 900:
                raise RuntimeError("the server did not start: " + str(RUN / "server.out"))
            time.sleep(1)
        say(f"server up in {time.time() - t:.0f} s")
        for rule in ("keepInventory true", "doInsomnia false", "commandModificationBlockLimit 200000"):
            self.rcon("gamerule " + rule)

    def client_env(self, name):
        return {}

    def start_clients(self, awaited=None):
        env = dict(os.environ, LIBGL_ALWAYS_SOFTWARE="1", LP_NUM_THREADS="1", PIPEWIRE_REMOTE="none", PULSE_SERVER="none", MALLOC_ARENA_MAX="2")
        for name in self.names:
            d = RUN / name
            d.mkdir(parents=True, exist_ok=True)
            (d / "options.txt").write_text("onboardAccessibility:false\npauseOnLostFocus:false\nrenderDistance:10\nsimulationDistance:8\nmaxFps:20\nsoundCategory_master:0.0\ntutorialStep:none\njoinedFirstServer:true\n")
            # the server is what is measured: where cores are few it has them first
            self.clients.append(spawn(["nice", "-n", "15", "xvfb-run", "-a", "-s", "-screen 0 320x240x24", str(MOD / f"build/rig/soak-{name}.sh")], RUN / f"{name}.out", env | self.client_env(name)))
        self.wait_players(900, awaited)

    def wait_players(self, limit, awaited=None):
        t = time.time()
        while True:
            line = self.rcon("list")
            if all(n in line for n in (self.names if awaited is None else awaited)):
                break
            if time.time() - t > limit:
                raise RuntimeError("players are missing: " + line)
            time.sleep(3)
        say("all players are in")

    def stand_ins(self):
        """Somebody else is there too, where one client is all the machine has room for."""
        if self.args.town and len(self.names) == 1:
            for i, name in enumerate(("Yankee", "Zulu")):
                self.asked(f"bench player {name} {-14 - 3 * i} 151 -12", "done")

    def tell(self, name, word):
        """A line for a client; it takes one at a time."""
        f = RUN / name / "soak.txt"
        t = time.time()
        while f.exists() and time.time() - t < 60:
            time.sleep(.1)
        tmp = f.with_suffix(".new")
        tmp.write_text(word)
        tmp.rename(f)

    def stop_server(self):
        self.rcon("stop")
        self.rcon.close()
        t = time.time()
        self.server.wait(timeout=300)
        started.remove(self.server)
        shutil.copy(SERVER / "run.jfr", RUN / f"{time.strftime('%H%M')}.jfr")
        say(f"server stopped in {time.time() - t:.0f} s")

    def pid(self):
        out = subprocess.run(["pgrep", "-s", str(self.server.pid), "java"], capture_output=True, text=True).stdout.split()
        return int(out[0]) if out else None

    # --- play

    def strike(self, weapon, count, spread, x, z, tail=""):
        self.fired += count
        return self.rcon(f"incoming salvo {weapon} {count} {spread} at {x} {z} {tail}".strip())

    def site(self):
        """Mostly places struck before, sometimes new ground: near the players, in the claims, far from everybody."""
        r = self.random
        if r.random() < .75:
            return r.choice([(180, 0), (0, 220), (-160, -140), (300, 260), (-1200, 0), (-1240, 160), (-1100, -90), (2500, 2500), (-3000, 1800)])
        return r.randrange(-3500, 3500), r.randrange(-3500, 3500)

    def houses(self):
        """Something to fall and to burn at the struck places round the players."""
        for x, z in ((180, 0), (0, 220), (-160, -140), (300, 260)):
            self.rcon(f"execute in overworld positioned {x} 0 {z} positioned over motion_blocking_no_leaves run fill ~-6 ~ ~-6 ~6 ~12 ~6 minecraft:oak_planks hollow")
            self.rcon(f"execute in overworld positioned {x} 0 {z} positioned over motion_blocking_no_leaves run fill ~-5 ~-3 ~-5 ~5 ~-3 ~5 minecraft:glowstone")
            self.rcon(f"execute in overworld positioned {x} 0 {z} positioned over motion_blocking_no_leaves run fill ~-6 ~-8 ~-3 ~-6 ~-6 ~3 minecraft:glass")

    def base(self):
        """A launcher fed by a hopper from a chest, two air defence posts fed the same way, a substation: on a platform by the spawn."""
        bravo = "[I;" + ",".join(str(v) for v in struct.unpack(">4i", offline("Bravo").bytes)) + "]"
        c = self.rcon
        c("forceload add -32 -32 63 31")
        time.sleep(10)
        c("fill -30 150 -30 60 150 30 minecraft:stone_bricks")
        c("fill -30 151 -30 60 158 30 minecraft:air")
        c("kill @e[type=item]")
        for x, block, item in ((0, "incoming:fixed_launcher", "incoming:grad_rockets"), (20, f"incoming:sam{{owner:{bravo}}}", "incoming:interceptor"), (40, f"incoming:sam{{owner:{bravo}}}", "incoming:interceptor")):
            c(f"setblock {x} 151 0 {block}")
            c(f"setblock {x + 1} 151 0 minecraft:hopper[facing=west]")
            c(f"setblock {x + 1} 152 0 minecraft:chest")
            for slot in range(27):
                c(f"item replace block {x + 1} 152 0 container.{slot} with {item} 16")
        c("setblock -20 151 20 incoming:substation")
        c("fill -25 151 10 -10 151 14 minecraft:glowstone")
        say("launcher: " + c("incoming launcher 0 151 0 mission rocket 20 25 0 220"))

    def refill(self):
        for x, item in ((0, "incoming:grad_rockets"), (20, "incoming:interceptor"), (40, "incoming:interceptor")):
            for slot in range(27):
                self.rcon(f"item replace block {x + 1} 152 0 container.{slot} with {item} 16")

    def move(self, name, x, z, dimension="overworld", y=None):
        """The ground is loaded in the background first: a teleport of the game onto ground that is not there holds the server for seconds, and it is measured here."""
        at = f"execute in {dimension} "
        self.rcon(at + f"run soak load {x} {z}")
        t = time.time()
        while "passed" not in self.rcon(at + f"if loaded {x} 0 {z}") and time.time() - t < 60:
            time.sleep(1)
        self.rcon(at + (f"positioned {x} 0 {z} positioned over motion_blocking_no_leaves run tp {name} ~ ~1 ~" if y is None else f"run tp {name} {x} {y} {z}"))

    def home(self):
        for i, n in enumerate(self.names):
            self.rcon(f"execute in overworld run tp {n} {-5 - 3 * i} 151 -12")

    def play(self, nuke):
        c, r = self.rcon, self.random
        self.base()
        self.houses()
        self.refill()
        self.home()
        # an air defence post is fed by its hopper only while its alarm is off (the alarm locks the hopper): its rails and stock first
        time.sleep(40)
        c("effect give @a minecraft:resistance 5 4")
        for item in ("strike_designator 1", "shahed 16", "lancet 16", "cruise_missile 16", "grad_rockets 16", "bunker_buster 8"):
            c(f"give @a incoming:{item}")
        # every weapon alone, then in salvos, near and far, in claims
        for w in ("drone", "loiter", "missile", "rocket", "bunker"):
            self.strike(w, 1, 0, *self.site())
        time.sleep(25)
        for w, n, s in (("drone", 12, 40), ("loiter", 6, 30), ("missile", 8, 40), ("rocket", 30, 60), ("bunker", 3, 40)):
            self.strike(w, n, s, *self.site())
            time.sleep(4)
        # at the base, for the air defence (the launchers of the console are nobody's friends)
        self.strike("drone", 4, 60, 20, 0)
        self.strike("missile", 2, 60, 20, 0)
        # a player pays for a strike of his own, on a player
        for n in self.names[1:] or self.names:
            self.tell(n, "/incoming salvo drone 2 20 at 180 0")
        # an approach to a player who leaves in the middle and comes back, one who dies, one who changes worlds
        c(f"incoming salvo missile 3 10 {self.names[-1]}")
        c(f"incoming salvo drone 3 10 {self.names[0]}")
        self.fired += 6
        time.sleep(12)
        self.tell(self.names[-1], "out")
        c("setblock 0 152 0 minecraft:redstone_block")
        time.sleep(8)
        c("setblock 0 152 0 minecraft:air")
        self.fired += 20
        if len(self.names) == 1:
            self.tell(self.names[0], "in")
            self.wait_players(120)
        c("kill " + self.names[0])
        time.sleep(15)
        self.tell(self.names[-1], "in")
        self.move(self.names[0], 0, 0, "the_nether", 130)
        for w, n, s in (("rocket", 30, 80), ("drone", 10, 60), ("bunker", 2, 20)):
            self.strike(w, n, s, *self.site())
        c("execute in the_nether run incoming salvo rocket 10 30 at 20 100 20")
        self.fired += 10
        time.sleep(20)
        c(f"execute in overworld run tp {self.names[0]} -8 151 -12")
        # a blackout by a blast and by command, repairs
        self.strike("missile", 3, 5, -20, 20)
        time.sleep(35)
        c("incoming grid blackout 180 70 0 600")
        time.sleep(10)
        c("incoming grid restore")
        # players go to look, chunks come and go
        for n in self.names:
            self.move(n, *self.site())
        for w, n, s in (("drone", 15, 60), ("missile", 10, 50), ("loiter", 8, 40), ("rocket", 30, 60)):
            self.strike(w, n, s, *self.site())
            time.sleep(5)
        time.sleep(15)
        c("incoming clear")
        for w, n, s in (("missile", 10, 50), ("rocket", 30, 60), ("bunker", 3, 30)):
            self.strike(w, n, s, *self.site())
        if nuke:
            say("nuke: " + c("incoming nuke at 1600 70 -1600 15 ground prep 0"))
            time.sleep(150)
        time.sleep(60)

    def asked(self, command, answer):
        """What is not there is not measured."""
        if not re.search(answer, said := self.rcon(command)):
            raise RuntimeError(f"{command}: {said}")
        return said

    def town(self, n):
        """Each in a city of its own, out of the others' reach: a burst's ruins come back with every chunk that is read where it was."""
        who, x = self.names[0], 16384 * (n + 1)
        self.asked(f"line city {x} 0 {self.CITY}", "city written")
        for effect in ("resistance", "slow_falling"):
            self.rcon(f"effect give {who} minecraft:{effect} 900 4")
        self.move(who, x - 90, 8)
        time.sleep(20)
        left = 100
        while left:
            left -= int(re.search(r": (\d+) rounds admitted", self.asked(f"incoming salvo missile {left} 150 at {x} 0", r": [1-9]\d* rounds admitted"))[1])
        self.fired += 100
        time.sleep(90)
        for what in ("burn", "fell"):
            self.asked(f"bench {what} {x} 0 {self.CITY // 2}", "done")
            time.sleep(45)
        burst = self.BURSTS[n % len(self.BURSTS)]
        if burst:
            kt, flies = burst
            at = f"at {x + 16 * self.CITY + 150} 61 0 {kt} ground"
            say(f"{kt} kt: " + self.rcon("incoming nuke " + (at + " prep 0" if flies else "now " + at)))
        time.sleep(240)

    # --- measuring

    def client_heaps(self):
        """What each client holds after a full collection, MB. A client that is gone ends the run: hours of play without players prove nothing."""
        out = []
        for name, p in zip(self.names, self.clients):
            java = subprocess.run(["pgrep", "-s", str(p.pid), "java"], capture_output=True, text=True).stdout.split()
            if not java:
                raise RuntimeError(f"the client of {name} is gone: {RUN / (name + '.out')}")
            for _ in range(2):
                subprocess.run(["jcmd", java[0], "GC.run"], capture_output=True)
                time.sleep(2)
            info = subprocess.run(["jcmd", java[0], "GC.heap_info"], capture_output=True, text=True).stdout
            used = re.search(r"used (\d+)K", info)
            out.append(int(used[1]) // 1024 if used else None)  # the client did not answer in time
        return out

    def settle(self):
        c = self.rcon
        c("incoming clear")
        c("incoming grid restore")
        self.home()
        t = time.time()
        # a town comes down and burns for a quarter of an hour, and what is under way is not what gathers
        while time.time() - t < (1200 if getattr(self.args, "town", False) else 420):
            time.sleep(10)
            now = c("soak")
            if time.time() - t > 100 and "idle=true" in now and not (getattr(self.args, "town", False) and "Falls.all=" in now):
                break
        falls = re.search(r"Falls.all=(\d+)", now)
        say(f"at rest after {time.time() - t:.0f} s, falls left: {falls[1] if falls else 0}")
        c("kill @e[type=item]")
        c("kill @e[type=experience_orb]")
        c("save-all flush")
        time.sleep(15)

    def jcmd(self, *what):
        return subprocess.run(["jcmd", str(self.pid()), *what], capture_output=True, text=True).stdout

    def measure(self, hour, name, first):
        """`first` is /soak taken at the end of play, before settling: the ticks of play."""
        self.wait_players(60)
        clients = self.client_heaps()
        # a world the player left, asked for again: it stays in the client's memory (devtest OldWorldMixin)
        old = [(RUN / n / "logs/latest.log").read_text(errors="replace").count("OLD WORLD") for n in self.names]
        if any(old):
            say(f"FAULT: worlds that were left stay in the clients' memory: {old}, who asks is in their logs")
        self.n += 1
        for _ in range(2):
            self.jcmd("GC.run")
            time.sleep(2)
        # Java skips the collection before the count while native code holds an array, and the dead are counted with the living: up to 1 GB more
        skipped = lambda: (RUN / "server.out").read_text(errors="replace").count("pre-dump GC was skipped")  # noqa: E731
        for _ in range(8):
            before = skipped()
            histo = self.jcmd("GC.class_histogram", "-all=false")
            time.sleep(1)
            if skipped() == before:
                break
        else:
            say("the heap of the next row counts the dead too: Java skipped every collection")
        (RUN / f"{self.n:02d}.histo").write_text(histo)
        total = re.search(r"^Total\s+(\d+)\s+(\d+)", histo, re.M)
        status = pathlib.Path(f"/proc/{self.pid()}/status").read_text()
        now = dict(p.split("=", 1) for p in self.rcon("soak").split())
        ours = sum(int(m[1]) for m in re.finditer(r"^\s*\d+:\s+\d+\s+(\d+)\s+ua\.zentix", histo, re.M))
        world = SERVER / "world"
        size = lambda files: sum(f.stat().st_size for f in files if f.is_file())  # noqa: E731
        data = {f.name: f.stat().st_size for d in world.rglob("data") for f in d.glob("*.dat") if f.name.startswith(("incoming", "zentix"))}
        row = {"n": self.n, "hour": hour, "at": name, "time": time.strftime("%H:%M:%S"), "fired": self.fired, "heap_mb": round(int(total[2]) / 2**20, 1) if total else None,
               "ours_kb": ours // 1024, "rss_mb": int(re.search(r"VmRSS:\s+(\d+)", status)[1]) // 1024, "threads": int(re.search(r"Threads:\s+(\d+)", status)[1]),
               "chunks": now["chunks"], "holders": now["holders"], "tickets": now["tickets"], "ticketTypes": now["ticketTypes"], "entities": now["entities"], "types": now["types"], "came": now["came"], "held": now["held"],
               "play": {k: first[k] for k in ("ticks", "avg", "p95", "p99", "worst", "over50", "sent", "playerTicks")} if first else None, "rest": {k: now[k] for k in ("ticks", "avg", "p95", "worst")},
               "clients_mb": clients, "old_worlds": old, "data": data, "data_kb": round(sum(data.values()) / 1024, 1), "world_mb": round(size(world.rglob("*.mca")) / 2**20, 1),
               "sent_kbs": first and round(int(first["sent"]) / 1024 / max(1, int(first["playerTicks"]) / 20), 1)}
        with open(RUN / "soak.jsonl", "a") as f:
            f.write(json.dumps(row) + "\n")
        say(json.dumps(row))
        if self.n in self.args.dumps or row["heap_mb"] and row["heap_mb"] > getattr(self.args, "dump_over", 1e9):
            # the server stands still for it, before the next play is measured
            subprocess.check_call([str(ROOT / "tools/heap.sh"), "dump", str(self.pid()), str(RUN / f"{self.n:02d}.hprof")])

    def go(self):
        self.prepare()
        if (RUN / "soak.jsonl").exists():  # --keep: the rows, dumps and logs of the run before stay
            rows = [json.loads(line) for line in open(RUN / "soak.jsonl")]
            self.n, self.fired, before = len(rows), rows[-1]["fired"], rows[-1]["hour"]
        else:
            before = 0
        self.towns = sum(row["at"] != "start" for row in rows) if before else 0
        for hour in range(before + 1, before + self.args.hours + 1):
            self.start_server(hour)
            if self.clients:
                self.wait_players(300)
            else:
                self.start_clients()
            self.stand_ins()
            self.base()
            self.settle()
            self.measure(hour, "start", None)
            for i in range(self.args.rounds):
                self.rcon("soak")
                t = time.time()
                self.play(nuke=not self.args.no_nuke and not self.args.town and i % 3 == 0)
                if self.args.town:
                    self.town(self.towns)
                    self.towns += 1
                first = dict(p.split("=", 1) for p in self.rcon("soak").split())
                self.settle()
                self.measure(hour, f"round {i + 1}", first)
                say(f"round took {time.time() - t:.0f} s")
            self.stop_server()
        shutil.move(SERVER / "logs/latest.log", RUN / f"server-{hour}.log")


def table(d):
    print("| hour | after | rounds fired | heap, MB | mod's own objects, KB | threads | chunks | tickets | entities | tick avg / 95 % / worst, ms | saved data, KB | world, MB | sent per player, KB/s | clients' heaps, MB | left worlds kept |")
    print("|" + "---|" * 15)
    for line in open(pathlib.Path(d) / "soak.jsonl"):
        r = json.loads(line)
        p = r["play"] or r["rest"]
        print(f"| {r['hour']} | {r['at']} | {r['fired']} | {r['heap_mb']} | {r['ours_kb']} | {r['threads']} | {r['chunks']} | {r['tickets']} | {r['entities']} | {p['avg']} / {p['p95']} / {p['worst']} "
              f"| {r['data_kb']} | {r['world_mb']} | {r['sent_kbs'] or ''} | {' '.join(map(str, r.get('clients_mb', [])))} | {' '.join(map(str, r.get('old_worlds', [])))} |")


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("what", choices=["run", "table"])
    a.add_argument("dir", nargs="?", default=str(RUN))
    a.add_argument("--hours", type=int, default=4)
    a.add_argument("--rounds", type=int, default=3)
    a.add_argument("--players", type=int, default=2, choices=[1, 2, 3, 4], help="1, with --town: 9 GB instead of 13, and two stand-ins without a client (devtest BenchProbe) beside the one")
    a.add_argument("--heap", default="4g")
    a.add_argument("--client-heap", default="2200m", help="1200m is full within an hour of play")
    a.add_argument("--seed", type=int, default=1)
    a.add_argument("--dumps", type=lambda t: [int(n) for n in t.split(",")], default=[], help="heap dumps at these measurements, by their number")
    a.add_argument("--dump-over", type=float, default=1e9, help="a heap dump at every measurement of a larger heap than this, MB")
    a.add_argument("--no-nuke", action="store_true")
    a.add_argument("--town", action="store_true")
    a.add_argument("--keep", action="store_true")
    args = a.parse_args()
    if args.players == 1 and not args.town:
        a.error("--players 1 goes with --town: two stand-ins take the others' places")
    if args.what == "table":
        return table(args.dir)
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    try:
        Soak(args).go()
    finally:
        stop_all()
    table(RUN)


if __name__ == "__main__":
    main()
