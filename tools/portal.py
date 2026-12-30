#!/usr/bin/env python3
"""How long a player who goes through a portal into a Nether not yet made stops a dedicated server: alone, and while strikes load new ground of the overworld.

  tools/portal.py [--tries 6] [--ways quiet,strikes,back,back-strikes] [--label main] [--out mod/run/portal.jsonl]

One client that draws nothing (tools/soak.py), a true portal, the survival wait of four seconds in it. `back`: out of the Nether, into the world of the raid. Each try has a portal of its own on ground of its own, ways in turn. Per
try: the longest tick, the sum of the server's waits for chunks from entering to ten seconds after (`SYNC WAIT` in the log), who waited. 5 GB of memory, no card.
"""
import argparse
import json
import pathlib
import re
import signal
import sys
import time

sys.path.insert(0, str(pathlib.Path(__file__).resolve().parent))
import soak  # noqa: E402


class Portal(soak.Soak):
    def waits(self, start):
        text = (soak.SERVER / "logs/latest.log").read_text(errors="replace")[start:]
        out = []
        for m in re.finditer(r"SYNC WAIT ([\d.]+) ms for \[(-?\d+), (-?\d+)\](?: of (\S+), no block entity, (\d+) tasks)?[^\n]*\n((?:    .*\n)+)", text):
            by = next((f for word, f in (("PortalForcer", "portal"), ("NetherPortalBlock", "portal"), ("ServerPlayer.doTick", "player's tick"), ("changeDimension", "arrival")) if word in m[6]), "other")
            out.append({"ms": round(float(m[1])), "of": m[4], "queued": int(m[5] or -1), "by": by})
        return out

    def strikes(self, x, z):
        """A raid on ground nobody has seen, a few seconds before the player is taken: its areas are being made meanwhile."""
        for i, (w, n, s) in enumerate((("missile", 8, 60), ("drone", 12, 60), ("rocket", 20, 60), ("loiter", 6, 40), ("bunker", 3, 40))):
            self.strike(w, n, s, x + 900 + 500 * i, z + 1500)

    def back(self, i, way):
        """From the Nether into an overworld not yet made, the raid round the very place: the game's search asks for hundreds of chunks there one after another."""
        c, who = self.rcon, self.names[0]
        x, z = 1000 * (i + 1), 8
        self.move(who, x, z, "the_nether", 200)
        n = "execute in the_nether run "
        c(n + f"fill {x - 2} 199 {z} {x + 1} 203 {z} minecraft:obsidian")
        c(n + f"fill {x - 1} 200 {z} {x} 202 {z} minecraft:nether_portal[axis=x]")
        c(n + f"fill {x - 3} 199 {z - 3} {x + 3} 199 {z - 1} minecraft:obsidian")
        c(n + f"tp {who} {x} 200 {z - 2}")
        time.sleep(35)
        if "strikes" in way:
            self.strikes(8 * x - 1900, 8 * z - 1300)
            time.sleep(1.5)
        self.passage(i, way, n + f"tp {who} {x}.0 200 {z}.5", "overworld")
        c(n + f"tp {who} {x} 200 {z - 2}")
        time.sleep(15)

    def attempt(self, i, way):
        if way.startswith("back"):
            return self.back(i, way)
        c, x, z = self.rcon, 4000 * (i + 1) + 8, 8
        who = self.names[0]
        self.move(who, x, z)
        y = 200
        c(f"execute in overworld run fill {x - 2} {y - 1} {z} {x + 1} {y + 3} {z} minecraft:obsidian")
        c(f"execute in overworld run fill {x - 1} {y} {z} {x} {y + 2} {z} minecraft:nether_portal[axis=x]")
        c(f"execute in overworld run fill {x - 3} {y - 1} {z - 3} {x + 3} {y - 1} {z - 1} minecraft:obsidian")
        c(f"execute in overworld run tp {who} {x} {y} {z - 2}")
        time.sleep(35)
        if way == "strikes":
            self.strikes(x, z)
            time.sleep(1.5)
        self.passage(i, way, f"execute in overworld run tp {who} {x}.0 {y} {z}.5", "the_nether")
        c(f"execute in overworld run tp {who} {x} {y} {z - 2}")
        time.sleep(15)

    def passage(self, i, way, step, to):
        c, who = self.rcon, self.names[0]
        c("soak")
        start = len((soak.SERVER / "logs/latest.log").read_text(errors="replace"))
        c(step)
        t = time.time()
        while to not in c(f"data get entity {who} Dimension") and time.time() - t < 30:
            time.sleep(.5)
        inside = time.time() - t
        time.sleep(10)
        now = dict(p.split("=", 1) for p in c("soak").split())
        waits = [w for w in self.waits(start) if w["of"] == "minecraft:" + to]
        row = {"label": self.args.label, "way": way, "try": i, "in_s": round(inside, 1), "worst": int(now["worst"]), "waited_ms": sum(w["ms"] for w in waits), "waits": waits}
        soak.say(json.dumps(row))
        with open(self.args.out, "a") as f:
            f.write(json.dumps(row) + "\n")
        c("incoming clear")

    def go(self):
        self.prepare()
        self.start_server(1)
        self.start_clients()
        self.rcon(f"effect give {self.names[0]} minecraft:resistance infinite 4 true")
        self.rcon(f"effect give {self.names[0]} minecraft:fire_resistance infinite 0 true")
        self.rcon("gamerule doMobSpawning false")
        n = 0
        for _ in range(self.args.tries):
            for way in self.args.ways.split(","):
                self.attempt(n, way)
                n += 1
        self.stop_server()


def main():
    a = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    a.add_argument("--tries", type=int, default=6)
    a.add_argument("--ways", default="quiet,strikes")
    a.add_argument("--label", default="main")
    a.add_argument("--out", default=str(soak.MOD / "run/portal.jsonl"))
    a.add_argument("--heap", default="4g")
    a.add_argument("--seed", type=int, default=1)
    args = a.parse_args()
    args.players, args.keep, args.hours = 1, False, 1
    signal.signal(signal.SIGTERM, lambda *_: sys.exit(143))
    try:
        Portal(args).go()
    finally:
        soak.stop_all()


if __name__ == "__main__":
    main()
