#!/usr/bin/env python3
"""What a dedicated server sends to its players after a nuclear burst in a dense city, and whether the game's own packets wait behind it.

  tools/line.py 15/near,far,near:10 15/near:2,far:2,near:10 [--flight] [--seconds 120] [--city 48] [--label main]      takes, one after another
  tools/line.py raid/near,far
  tools/line.py --table <dir>                      the tables of a run again

  tools/line.py 15/jump@2,die@6,out@6-26 --far-picture

A take is the yield in kilotons, or `raid` (Alpha's drones, missiles and rockets on the same city, 106 rounds in 25 s, no nuclear burst), and the players, as many in each take: near (--near blocks from the burst, in the city), far (--far blocks), or near and
seconds after the burst: jump@6 (2 km away), back@6-40 (the same, and home again), die@6 (stands up 2 km away), out@6-26 (leaves the server, and comes back to the same place); after a colon the rate of their line in Mbit/s (none: as fast as the loopback).
--far-picture: when each house of the city became its ruins in each player's far picture, against the wave, once all ruins are in the saved world (minutes more).
The rate is held on the server's own packets by the kernel (tc htb, a buffer of 256 KB before the line as a home router has): needs root, or the user and network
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
        (soak.SERVER / "defaultconfigs/incoming-server.toml").write_text("[nuclear]\nmax_yield = 1000\n")

    def shape(self, who):
        """The rate of each slow player's line on what the server sends to that client's port."""
        run = lambda *c: subprocess.check_call(["tc", *c])  # noqa: E731
        subprocess.run(["tc", "qdisc", "del", "dev", "lo", "root"], stderr=subprocess.DEVNULL)
        if all(not mbit for _, mbit in who):
            return
        run("qdisc", "add", "dev", "lo", "root", "handle", "1:", "htb", "default", "1")
        run("class", "add", "dev", "lo", "parent", "1:", "classid", "1:1", "htb", "rate", "10gbit", "quantum", "60000")
        for i, (client, (_, mbit)) in enumerate(zip(self.clients, who), 2):
            if not mbit:
                continue
            java = subprocess.run(["pgrep", "-s", str(client.pid), "java"], capture_output=True, text=True).stdout.split()[0]
            ss = subprocess.run(["ss", "-tnpH", "state", "established", f"( dport = :{self.port} )"], capture_output=True, text=True).stdout
            own = next(re.search(r":(\d+)\s", row)[1] for row in ss.splitlines() if f"pid={java}," in row)
            run("class", "add", "dev", "lo", "parent", "1:", "classid", f"1:{i}", "htb", "rate", f"{mbit}mbit", "burst", "16k", "cburst", "16k", "quantum", "60000")
            run("qdisc", "add", "dev", "lo", "parent", f"1:{i}", "handle", f"{i}:", "bfifo", "limit", "262144")
            run("filter", "add", "dev", "lo", "protocol", "ip", "parent", "1:", "prio", "1", "u32", "match", "ip", "dport", own, "0xffff", "flowid", f"1:{i}")

    def go(self):
        self.prepare()
        self.start_server(1)
        for n in range(len(self.line.takes)):
            t = time.time()
            self.rcon(f"line city {self.at(n)} 0 {self.line.city}")
            soak.say(f"city {n + 1} written in {time.time() - t:.0f} s")
        self.start_clients()
        self.rcon("gamemode spectator @a")
        for n, (kt, who) in enumerate(self.line.takes):
            self.take(n, kt, who)

    @staticmethod
    def at(n):
        """Where take n bursts: each in a city of its own, out of the others' reach; the players join at the world's middle, far from all."""
        return 16384 * (n + 1)

    def take(self, n, kt, who):
        x, z = self.at(n), 0
        for i, (name, (where, _)) in enumerate(zip(self.names, who)):
            off = self.line.far if where == "far" else self.line.near
            self.move(name, x - off, z + 24 * i, y=140)
            self.rcon(f"execute as {name} at @s run tp @s ~ ~ ~ -90 10")
        time.sleep(self.line.settle)
        if self.line.far_picture:
            self.tops(x, z, f"houses-{n + 1}.txt")
        self.shape(who)
        time.sleep(5)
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
        for name, (where, _) in zip(self.names, who):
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
            if what == "out":
                todo += [(float(first), lambda n=name: self.tell(n, "out")), (float(second), lambda n=name: self.tell(n, "in"))]
        for when, do in sorted(todo, key=lambda t: t[0]):
            time.sleep(max(0, marks["burst"] / 1000 + when - time.time()))
            do()
        while time.time() * 1000 < marks["burst"] + self.line.seconds * 1000:
            time.sleep(1)
        marks |= {"end": int(time.time() * 1000), "ticks": self.rcon("soak"), "online": self.rcon("list")}
        subprocess.run(["tc", "qdisc", "del", "dev", "lo", "root"], stderr=subprocess.DEVNULL)
        for name in self.names:
            shutil.copy(soak.SERVER / f"line-{name}.jsonl", soak.RUN)
        (soak.RUN / f"take-{n + 1}.json").write_text(json.dumps(marks))
        if self.line.far_picture and kt != "raid":
            t = time.time()
            # the far picture goes on meanwhile: what comes late is seen too
            while "settled=true" not in self.rcon("line settled") and time.time() - t < 1200:
                time.sleep(2)
            soak.say(f"all ruins written {time.time() - burst:.0f} s after the burst")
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


def table(d, take):
    marks = json.loads(take.read_text())
    print(f"\n{marks['kt']}{'' if marks['kt'] == 'raid' else ' kt after a flight' if marks['flight'] else ' kt'}; {marks['online'].strip()}; " + " ".join(marks["ticks"].split()[:6]))
    print("| player | sent, MB | KB/s most | packets/s most | largest, KB | queue most, MB | wait 50 % / 95 % / most, s | keep-alive most, s | seconds with wait > 1 s | out at, s |")
    print("|" + "---|" * 10)
    for name, (where, mbit) in zip(marks["names"], marks["who"]):
        rows = [json.loads(r) for r in open(d / f"line-{name}.jsonl")]
        rows = [dict(r, t=(r["t"] - marks["burst"]) / 1000) for r in rows if marks["launch"] <= r["t"] <= marks["end"]]
        out = next((f"{r['t']:.0f}" for r in rows if "closed" in r), "-")
        rows = [r for r in rows if "bytes" in r]
        wait, big = sorted(r["wait"] / 1000 for r in rows), max(rows, key=lambda r: r["largest"])
        print(f"| {where} {str(mbit) + ' Mbit/s' if mbit else 'fast'} | {sum(r['bytes'] for r in rows) / 2**20:.1f} | {max(r['bytes'] for r in rows) / 1024:.0f} | {max(r['packets'] for r in rows)} "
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


    far_picture(d, take, marks)


def far_picture(d, take, marks):
    """By player: of the houses that fall, when the far picture had them fallen, against the wave. A player who never saw the city is taken for one who knows it from before."""
    n = take.stem.split("-")[1]
    if not (d / f"ruins-{n}.txt").exists():
        return
    read = lambda f: {(x, z): (top, due) for x, z, top, due in (map(int, r.split()) for r in open(d / f))}  # noqa: E731
    houses, ruins = read(f"houses-{n}.txt"), read(f"ruins-{n}.txt")
    fall = {c: ruins[c] for c in ruins if c in houses and houses[c][0] - ruins[c][0] >= 3}
    print(f"\n{len(fall)} chunks of the city lose 3 blocks of height or more")
    print("| player | never fell in the far picture | stood up again | after the wave, s: 50 % / 95 % / most | sent ahead of the wave | of these before it |")
    print("|" + "---|" * 6)
    for name, (where, mbit) in zip(marks["names"], marks["who"]):
        seen, ahead = {}, {}
        for row in open(d / f"picture-{name}.txt"):
            t, x, z, top = row.split()
            c = int(x), int(z)
            if c not in fall:
                continue
            at = (int(t) - marks["burst"]) / 1000
            if top == "ahead":
                ahead.setdefault(c, at)
            else:
                seen.setdefault(c, []).append((at, int(top)))
        late, never, again = [], 0, 0
        for c, (top, due) in fall.items():
            down = [(at, abs(h - top) <= 1) for at, h in seen.get(c, [])]
            if not down or not down[-1][1]:
                never += 1
                continue
            again += sum(a[1] and not b[1] for a, b in zip(down, down[1:]))
            last = max((i + 1 for i, (_, ok) in enumerate(down) if not ok), default=0)
            late.append(down[last][0] - due / 20)
        late.sort()
        of = lambda q: f"{late[min(len(late) - 1, int(len(late) * q))]:.1f}" if late else "-"  # noqa: E731
        print(f"| {where} {str(mbit) + ' Mbit/s' if mbit else 'fast'} | {never} | {again} | {of(.5)} / {of(.95)} / {of(1)} | {len(ahead)} | {sum(at < fall[c][1] / 20 for c, at in ahead.items())} |")


def take(text):
    kt, _, players = text.partition("/")
    out = []
    for p in players.split(","):
        where, _, mbit = p.partition(":")
        if not re.fullmatch(r"near|far|(jump|die)@[\d.]+|(back|out)@[\d.]+-[\d.]+", where):
            raise argparse.ArgumentTypeError(p)
        out.append((where, float(mbit) if mbit else 0))
    return kt if kt == "raid" else int(kt), out


if __name__ == "__main__":
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("takes", nargs="*", type=take, default=[take("15/near,far,near:10"), take("15/near:2,far:2,near:10")])
    ap.add_argument("--flight", action="store_true", help="a missile's flight before the burst (the numbers begin at the launch); else the burst comes at once")
    ap.add_argument("--far-picture", action="store_true", help="when the far pictures show the ruins")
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
        subprocess.run(["tc", "qdisc", "del", "dev", "lo", "root"], stderr=subprocess.DEVNULL)
