#!/usr/bin/env python3
"""What a dedicated server sends to its players after a nuclear burst in a dense city, and whether the game's own packets wait behind it.

  tools/line.py 15/near,far,near:10 15/near:2,far:2,near:10 [--flight] [--seconds 120] [--city 48] [--label main]      takes, one after another
  tools/line.py raid/near,far
  tools/line.py --table <dir>                      the tables of a run again

  tools/line.py 15/jump@2,die@6,out@6-26 --far-picture

A take is the yield in kilotons, or `raid` (Alpha's drones, missiles and rockets on the same city, 106 rounds in 25 s, no nuclear burst), and the players, as many in each take: near (--near blocks from the burst, in the city), far (--far blocks), or near and
seconds after the burst: jump@6 (2 km away), back@6-40 (the same, and home again), die@6 (stands up 2 km away), out@6-26 (leaves the server, and comes back to the same place), new@60 (enters the server for the first time then, and stands near; a name is new once, so in the first take only); after a colon the rate
of their line in Mbit/s and, after a tilde, its round trip in ms: near:2~150 (none: as fast as the loopback).
--far-picture: how many of the city's houses had fallen in each player's far picture, and how long after the wave.
Counted over all its houses: those whose ruins the server knows by then are the ones it was quick with.
The lines are tools/slow_line.py's: needs root, or the user and network
namespace of rigs.md. Clients are whole ones that draw nothing and stand in for Voxy (devtest LinePlayer), 2 GB each. The server's side: devtest LineProbe.
Everything lands in mod/run/line/<label>. `wait` is how long a ping sent now takes there and back: a game packet waits as long behind what is already sent.
"""
import argparse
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
import slow_line  # noqa: E402
import soak  # noqa: E402

RAID = (("drone", 30, 60), ("missile", 10, 50), ("rocket", 30, 60), ("loiter", 6, 40), ("rocket", 30, 80))
LINE = soak.MOD / "run" / "line"
GROUND = json.dumps({"biome": "minecraft:plains", "layers": [{"block": "minecraft:bedrock", "height": 1}, {"block": "minecraft:stone", "height": 120},
                                                               {"block": "minecraft:dirt", "height": 3}, {"block": "minecraft:grass_block", "height": 1}]})


class Line(soak.Soak):
    scenario = "line"

    def __init__(self, args):
        super().__init__(argparse.Namespace(seed=1, players=len(args.takes[0][1]), keep=False, heap=args.heap))
        self.line = args
        if args.lss:
            self.beside = ["-PwithLss"]
            os.environ["INCOMING_BESIDE"] = "lss"

    def prepare(self):
        super().prepare()
        p = soak.SERVER / "server.properties"
        p.write_text(p.read_text() + f"\nlevel-type=minecraft\\:flat\ngenerator-settings={GROUND}\n")
        # up to 1 Mt; a new server allows 100 kt
        (soak.SERVER / "defaultconfigs").mkdir(exist_ok=True)
        # the clients draw nothing, and smoke solved on the processor takes each 2 GB
        for name in self.names:
            (soak.RUN / name / "config").mkdir(parents=True, exist_ok=True)
            (soak.RUN / name / "config/zentix_effects-client.toml").write_text('smoke_quality = "OFF"\n')
        (soak.SERVER / "defaultconfigs/incoming-server.toml").write_text("[nuclear]\nmax_yield = 1000\n" + (f'wave_speed = {self.line.wave}\n[scale]\nscale_preset = "CUSTOM"\n' if self.line.wave else ""))

    def client_env(self, name):
        """A player with a slow line in any take goes through the tunnel in all of them."""
        i = self.names.index(name)
        return {"JAVA_TOOL_OPTIONS": os.environ["JAVA_TOOL_OPTIONS"] + f" -Dincoming.mp.host={slow_line.host(i)}"} if any(who[i][1] for _, who in self.line.takes) else {}

    def shape(self, who):
        for i, (_, mbit, trip) in enumerate(who):
            self.lines.set(i, mbit, trip)

    def go(self):
        self.prepare()
        self.start_server(1)
        for n in range(len(self.line.takes)):
            t = time.time()
            self.rcon(f"line city {self.at(n)} 0 {self.line.city}")
            soak.say(f"city {n + 1} written in {time.time() - t:.0f} s")
        self.lines = slow_line.Lines(len(self.names))
        self.rcon("defaultgamemode spectator")
        late = [n for n, (where, *_) in zip(self.names, self.line.takes[0][1]) if where.startswith("new@")]
        for n in late:
            (soak.RUN / n).mkdir(parents=True, exist_ok=True)
            (soak.RUN / n / "soak.txt").write_text("out")
        # from the first packet on: what else sends (LOD Server Support) measures the line too, and one that turned slow before the burst is no slow line
        self.shape(self.line.takes[0][1])
        self.start_clients([n for n in self.names if n not in late])
        self.rcon("gamemode spectator @a")
        for n, (kt, who) in enumerate(self.line.takes):
            self.take(n, kt, who)

    @staticmethod
    def at(n):
        """Where take n bursts: each in a city of its own, out of the others' reach; the players join at the world's middle, far from all."""
        return 16384 * (n + 1)

    def take(self, n, kt, who):
        x, z = self.at(n), 0
        self.shape(who)
        for i, (name, (where, *_)) in enumerate(zip(self.names, who)):
            if where.startswith("new@"):
                continue
            off = self.line.far if where == "far" else self.line.near
            self.move(name, x - off, z + 24 * i, y=140)
            self.rcon(f"execute as {name} at @s run tp @s ~ ~ ~ -90 10")
        time.sleep(self.line.settle)
        if self.line.far_picture:
            self.tops(x, z, f"houses-{n + 1}.txt")
        launched = time.time()
        if kt == "raid":
            self.rcon("soak")
            for weapon, count, spread in RAID:
                soak.say(f"{weapon} {count}: " + self.rcon(f"execute as {self.names[0]} run incoming salvo {weapon} {count} {spread} at {x} {z}").splitlines()[0])
                time.sleep(5)
            burst = launched
        else:
            burst = self.burst(x, z, kt, launched)
            self.rcon("soak")
        marks = {"launch": int(launched * 1000), "burst": int(burst * 1000), "who": who, "names": self.names, "kt": kt, "flight": self.line.flight}
        todo = []
        for name, (where, *_) in zip(self.names, who):
            what, _, when = where.partition("@")
            first, _, second = when.partition("-")
            there, home = f"tp {name} {x} 140 {z + 2000}", f"tp {name} {x - self.line.near} 140 {z}"
            if what in ("jump", "back"):
                todo.append((float(first), lambda c=there: self.rcon(c)))
            if what == "back":
                todo.append((float(second), lambda c=home: self.rcon(c)))
            if what == "die":
                self.rcon(f"spawnpoint {name} {x} 140 {z + 2000}")
                todo.append((float(first), lambda c=f"kill {name}": self.rcon(c)))
            if what == "new":
                # the world's spawn is where a new player appears: beside the city
                self.rcon(f"setworldspawn {x - self.line.near} 62 {z}")
                todo.append((float(first), lambda n=name: self.tell(n, "in")))
            if what == "out":
                todo += [(float(first), lambda n=name: self.tell(n, "out")), (float(second), lambda n=name: self.tell(n, "in"))]
        for when, do in sorted(todo, key=lambda t: t[0]):
            time.sleep(max(0, marks["burst"] / 1000 + when - time.time()))
            do()
        while time.time() * 1000 < marks["burst"] + self.line.seconds * 1000:
            time.sleep(1)
        for name, client in zip(self.names, self.clients):
            if client.poll() is not None:
                raise RuntimeError(f"the game of {name} ended by itself, not by the server (short of memory?): {soak.RUN / (name + '.out')}")
        marks |= {"end": int(time.time() * 1000), "ticks": self.rcon("soak"), "online": self.rcon("list")}
        for name in self.names:
            shutil.copy(soak.SERVER / f"line-{name}.jsonl", soak.RUN)
        (soak.RUN / f"take-{n + 1}.json").write_text(json.dumps(marks))
        if self.line.far_picture and kt != "raid":
            self.tops(x, z, f"ruins-{n + 1}.txt")
            for name in self.names:
                shutil.copy(soak.RUN / name / "picture.txt", soak.RUN / f"picture-{name}.txt")
        self.rcon("incoming clear")
        table(soak.RUN, soak.RUN / f"take-{n + 1}.json")
        # one that was thrown out comes back by itself
        self.wait_players(120)

    def tops(self, x, z, name):
        """How high the city stands in the saved world now."""
        self.rcon(f"line tops {x} {z} {self.line.city} {name}")
        while not (soak.SERVER / name).exists():
            time.sleep(.5)
        shutil.copy(soak.SERVER / name, soak.RUN)

    def burst(self, x, z, kt, launched):
        """Orders a burst and gives the time it went off: the server's own line tells, in flight ruins are planned and sent ahead."""
        log = soak.SERVER / "logs/latest.log"
        seen = log.read_text(errors="replace").count("Nuclear detonation #")
        soak.say("ordered: " + self.rcon(f"incoming nuke {'at' if self.line.flight else 'now at'} {x} 61 {z} {kt} ground").splitlines()[0])
        while log.read_text(errors="replace").count("Nuclear detonation #") == seen:
            if time.time() - launched > 300:
                raise RuntimeError("no burst")
            time.sleep(.2)
        return time.time()


def line_of(mbit, trip):
    return f"{mbit:g} Mbit/s" + (f", {trip:g} ms" if trip else "") if mbit else "fast"


def table(d, take):
    marks = json.loads(take.read_text())
    print(f"\n{marks['kt']}{'' if marks['kt'] == 'raid' else ' kt after a flight' if marks['flight'] else ' kt'}; {marks['online'].strip()}; " + " ".join(marks["ticks"].split()[:6]))
    print("| player | sent, MB | KB/s most | packets/s most | largest, KB | queue most, MB | wait 50 % / 95 % / most, s | keep-alive most, s | seconds with wait > 1 s | out at, s |")
    print("|" + "---|" * 10)
    for name, (where, mbit, trip) in zip(marks["names"], marks["who"]):
        rows = [json.loads(r) for r in open(d / f"line-{name}.jsonl")]
        rows = [dict(r, t=(r["t"] - marks["burst"]) / 1000) for r in rows if marks["launch"] <= r["t"] <= marks["end"]]
        out = next((f"{r['t']:.0f}" for r in rows if "closed" in r), "-")
        rows = [r for r in rows if "bytes" in r]
        if not rows:
            print(f"| {where} {line_of(mbit, trip)} | never in |")
            continue
        wait, big = sorted(r["wait"] / 1000 for r in rows), max(rows, key=lambda r: r["largest"])
        print(f"| {where} {line_of(mbit, trip)} | {sum(r['bytes'] for r in rows) / 2**20:.1f} | {max(r['bytes'] for r in rows) / 1024:.0f} | {max(r['packets'] for r in rows)} "
              f"| {big['largest'] / 1024:.0f} ({big['largestKind']}) | {max(r['queue'] for r in rows) / 2**20:.2f} | {wait[len(wait) // 2]:.2f} / {wait[int(len(wait) * .95)]:.2f} / {wait[-1]:.2f} "
              f"| {max(r['keep'] for r in rows) / 1000:.1f} | {sum(w > 1 for w in wait)} | {out} |")
        kinds = {}
        for r in rows:
            for k, (n, b) in r["kinds"].items():
                had = kinds.setdefault(k, [0, 0])
                had[0] += n
                had[1] += b
        top = sorted(kinds.items(), key=lambda k: -k[1][1])[:6]
        print(f"  {name}: " + ", ".join(f"{k} {n} = {b / 2**20:.1f} MB" for k, (n, b) in top), file=sys.stderr)


    if (d / f"ruins-{take.stem.split('-')[1]}.txt").exists():
        far_picture(d, take, marks)
        burnt_land(d, take, marks)


def far_picture(d, take, marks):
    """By player: of all houses of the city, how many had lost 3 blocks of height in the far picture by a time. A player who never saw the city is taken for one who knows it from before."""
    n = take.stem.split("-")[1]
    read = lambda f: {(x, z): (top, due) for x, z, top, due in (map(int, r.split()) for r in open(d / f))}  # noqa: E731
    ruins = read(f"ruins-{n}.txt")
    wave = {c: due / 20 for c, (_, due) in ruins.items()}
    houses = {c: top for c, (top, _) in read(f"houses-{n}.txt").items() if top >= 73 and c in wave}
    print(f"\n{len(houses)} houses in the city")
    print("| player | fallen in the far picture after 15 s | 30 s | 60 s | at the end | stood up again | after the wave, s: 50 % / 95 % | sent ahead of the wave | at the end: houses known | of them whole, though ruins for the server | whole, though fallen for the first player: 30 s after coming in | 90 s | at the end |")
    print("|" + "---|" * 13)
    first = tops_over_time(d, marks, 0)
    for i, (name, (where, mbit, trip)) in enumerate(zip(marks["names"], marks["who"])):
        fell, again, ahead, last = {}, 0, 0, {}
        for row in open(d / f"picture-{name}.txt"):
            t, x, z, top, *_ = row.split()
            c, at = (int(x), int(z)), (int(t) - marks["burst"]) / 1000
            if c not in houses or at >= (marks["end"] - marks["burst"]) / 1000:
                continue
            if at <= 0:
                if top != "ahead":
                    last[c] = int(top)
                continue
            if top == "ahead":
                ahead += at < wave[c]
                continue
            last[c] = int(top)
            if houses[c] - int(top) >= 3:
                fell.setdefault(c, at)
            elif c in fell:
                again += 1
        by = lambda s: sum(at <= s for at in fell.values())  # noqa: E731
        late = sorted(at - wave[c] for c, at in fell.items())
        of = lambda q: f"{late[int(len(late) * q)]:.1f}" if late else "-"  # noqa: E731
        print(f"| {where} {line_of(mbit, trip)} | {by(15)} | {by(30)} | {by(60)} | {len(fell)} | {again} | {of(.5)} / {of(.95)} | {ahead} | {len(last)} | {sum(houses[c] - t < 3 <= houses[c] - ruins[c][0] for c, t in last.items())} | {apart(houses, first, tops_over_time(d, marks, i), marks)} |")


def tops_over_time(d, marks, i):
    """How high the chunks stood in a player's far picture, change by change."""
    rows = (r.split() for r in open(d / f"picture-{marks['names'][i]}.txt"))
    return sorted((int(t), (int(x), int(z)), int(top)) for t, x, z, top, *_ in rows if top != "ahead")


def apart(houses, first, own, marks):
    """Of the houses both know and the first player has seen fall, those that stand in this one's far picture."""
    came = next((t for t, *_ in own if t > marks["burst"]), marks["end"])
    cells = []
    for at in (came + 30_000, came + 90_000, marks["end"]):
        a, b = ({c: top for t, c, top in rows if t <= min(at, marks["end"])} for rows in (first, own))
        fallen = [c for c in houses if c in a and c in b and houses[c] - a[c] >= 3]
        cells.append(f"{sum(houses[c] - b[c] < 3 for c in fallen)} of {len(fallen)}")
    return " | ".join(cells)


def burnt_land(d, take, marks):
    """Land round the city, by rings: what share of the chunks each player's far picture knows has lost half of its grass and more, at the end."""
    at = Line.at(int(take.stem.split("-")[1]) - 1) >> 4
    rings = [(r, r + 32) for r in range(56, 248, 32)]
    print("\n| player | " + " | ".join(f"{a * 16}-{b * 16} m: known, burnt" for a, b in rings) + " |")
    print("|" + "---|" * (len(rings) + 1))
    for name, (where, mbit, trip) in zip(marks["names"], marks["who"]):
        last = {}
        for row in open(d / f"picture-{name}.txt"):
            t, x, z, *of = row.split()
            if len(of) == 2 and int(t) <= marks["end"]:
                last[int(x), int(z)] = int(of[1])
        cells = []
        for a, b in rings:
            own = [g for (x, z), g in last.items() if a <= max(abs(x - at), abs(z)) < b]
            cells.append(f"{len(own)}, {100 * sum(g < 128 for g in own) / len(own):.0f} %" if own else "-")
        print(f"| {where} {line_of(mbit, trip)} | " + " | ".join(cells) + " |")


def take(text):
    kt, _, players = text.partition("/")
    out = []
    for p in players.split(","):
        where, _, line = p.partition(":")
        mbit, _, trip = line.partition("~")
        if not re.fullmatch(r"near|far|(jump|die|new)@[\d.]+|(back|out)@[\d.]+-[\d.]+", where):
            raise argparse.ArgumentTypeError(p)
        if trip and not mbit:
            raise argparse.ArgumentTypeError(f"{p}: a round trip needs a rate")
        out.append((where, float(mbit or 0), float(trip or 0)))
    return kt if kt == "raid" else int(kt), out


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("takes", nargs="*", type=take, default=[take("15/near,far,near:10"), take("15/near:2,far:2,near:10")])
    ap.add_argument("--flight", action="store_true", help="a missile's flight before the burst (the numbers begin at the launch); else the burst comes at once")
    ap.add_argument("--far-picture", action="store_true", help="when the far pictures show the ruins")
    ap.add_argument("--wave", type=float, help="the wave's speed far away (wave_speed of the settings, 0.15 to 1): a slow one leaves a small machine the time a large one needs less of")
    ap.add_argument("--diag", action="store_true", help="the windows of the far and the whole chunks, line by line, in the server's log (LODDIAG)")
    ap.add_argument("--lss", action="store_true", help="LOD Server Support on both sides: the clients' logs then compare the targeting map with the far picture")
    ap.add_argument("--plain", action="store_true", help="the last player has no Voxy: with --lss its log says how many houses of the city still stand on its targeting map")
    ap.add_argument("--near", type=int, default=500)
    ap.add_argument("--far", type=int, default=3500)
    ap.add_argument("--city", type=int, default=48, help="chunks from the burst to the city's edge")
    ap.add_argument("--seconds", type=int, default=120)
    ap.add_argument("--settle", type=int, default=40, help="seconds for the players' chunks before the burst")
    ap.add_argument("--heap", default="4g")
    ap.add_argument("--label", default="run")
    ap.add_argument("--table", type=pathlib.Path)
    a = ap.parse_args()
    if a.table:
        for t in sorted(a.table.glob("take-*.json")):
            table(a.table, t)
        sys.exit()
    soak.RUN = LINE / a.label
    soak.SERVER = soak.RUN / "server"
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    os.environ["JAVA_TOOL_OPTIONS"] = os.environ.get("JAVA_TOOL_OPTIONS", "") + " -Dincoming.line=true" + (" -Dincoming.lodDiag=true" if a.diag else "") + (f" -Dincoming.line.plain={soak.NAMES[len(a.takes[0][1]) - 1]}" if a.plain else "")
    try:
        Line(a).go()
    finally:
        soak.stop_all()
