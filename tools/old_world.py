#!/usr/bin/env python3
# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy"]
# ///
"""A world made with a released Incoming opens in the next one with nothing lost: made, opened and compared by data.

    uv run tools/old_world.py <released jar> <new jar> [--client]

1. The released jar makes a flat world with every block, item and block entity of the mod, launchers with missions, a
   blackout, craters, fires, a nuclear strike whose ruins may be half settled, changed settings, and stops with rounds of
   every weapon in the air. With --client (cloud only: software rendering) a player joins it and leaves with a dose, a
   chosen load, statistics and advancements.
2. Copies of that world are opened by the released jar again (the control: what a minute of play changes by itself) and by
   the new jar, twice, with a restart between; with --client the player is in it each time.
3. With every setting changed, the new jar opens it once more: each must keep its value.

Everything the saves hold (blocks of the mod, block entities, entities, chunk and level attachments, saved data, players,
statistics, advancements, settings) is read from the files. Printed: what differs after the new jar and does not after the
released one; the reader judges it. All worlds, dumps (*.json) and logs stay under mod/run/old-world-*.
"""
import argparse
from concurrent.futures import ThreadPoolExecutor
import gzip
import json
import os
from pathlib import Path
import re
import shutil
import signal
import socket
import tempfile
import time
import zipfile

import clean_install
import nuke_survey as nbt
from release_checks import ROOT, properties

DAMAGED = 200  # x of the place that is struck; the shelf with the mod's blocks stands at x 0..60
BURST = 6000
PLAYER = "Keeper"
NUDGE = {"scale_preset": "CUSTOM", "effects_quality": "LOW", "glow": "FAST", "shown_hints": '["designator"]'}


# ---------------------------------------------------------------- the world

def shelf(jar):
    """Every block and item of the mod, by the jar's own lists."""
    with zipfile.ZipFile(jar) as z:
        names = z.namelist()
    mod = "incoming" if any(n.startswith("assets/incoming/") for n in names) else "airstrike"
    def ids(folder):
        found = (re.fullmatch(rf"assets/{mod}/{folder}/(\w+)\.json", n) for n in names)
        return sorted(m[1] for m in found if m)
    return ids("blockstates"), ids("models/item")


LOAD = "incoming:strike_designator[incoming:loadout={weapon:%s,count:%d,spread:%d,mode:%s,nuke:{yield:42,air_burst:1b,on_carrier:1b}}," \
       "incoming:launchers=[{dimension:\"minecraft:overworld\",pos:[I;0,-60,-20]}],custom_name='\"kept\"']"
MARKED = LOAD % ("rocket", 24, 60, "map")


def things(server, blocks, items):
    server.say("forceload add -32 -64 96 64", f"forceload add {DAMAGED - 48} -48 {DAMAGED + 48} 48",
               "gamerule doDaylightCycle true", "gamerule doMobSpawning false", "gamerule sendCommandFeedback true", "difficulty normal")
    time.sleep(3)
    for i, block in enumerate(blocks):
        server.say(f"setblock {2 * (i % 16)} -60 {40 + 2 * (i // 16)} incoming:{block}")
    # chests with everything, whole and opened packs; frames, a shulker box, a stand's and a mob's hands
    server.say("setblock 0 -60 -10 minecraft:chest", "setblock 2 -60 -10 minecraft:barrel", "setblock 4 -60 -10 minecraft:shulker_box")
    for i, item in enumerate(items):
        server.say(f"item replace block 0 -60 -10 container.{i} with incoming:{item} {1 if item in ('strike_designator', 'geiger_counter') else 3}",
                   f"setblock {2 * i} -60 -14 minecraft:stone",
                   f"summon minecraft:item_frame {2 * i} -59 -14 {{Facing:1b,Fixed:1b,Item:{{id:\"incoming:{item}\",count:1}}}}")
    server.say(f"item replace block 2 -60 -10 container.0 with {MARKED}", "item replace block 2 -60 -10 container.1 with incoming:grad_rockets[incoming:rounds=5]",
               f"item replace block 4 -60 -10 container.0 with {LOAD % ('drone', 7, 11, 'look')}",
               "summon minecraft:armor_stand 6 -60 -10 {ShowArms:1b,NoGravity:1b}",
               f"item replace entity @e[type=armor_stand,limit=1] weapon.mainhand with {MARKED}",
               "summon minecraft:husk 8 -60 -10 {NoAI:1b,Invulnerable:1b,PersistenceRequired:1b,HandItems:[{id:\"incoming:geiger_counter\",count:1},{id:\"incoming:shahed\",count:2}]}",
               "summon minecraft:item 10 -60 -10 {Age:-32768s,PickupDelay:32767s,Item:{id:\"incoming:icbm\",count:2}}")
    # fixed launchers with missions, routes, stock; one owned
    missions = ["drone 3 20 300 -60 300 via 150 150 200 250", "missile 2 10 320 -60 -300 via 100 -200", "rocket 12 60 400 0", "lancet 1 0 250 -60 250"]
    for i, mission in enumerate(missions):
        at = f"{4 * i} -60 -20"
        server.say(f"setblock {at} incoming:fixed_launcher", f"incoming launcher {at} mission {mission}", f"incoming launcher {at} load {i + 1}")
    owner = "[I;1,2,3,4]"
    server.say(f"data merge block 0 -60 -20 {{owner:{owner}}}",
               f"setblock 20 -60 -20 incoming:sam{{owner:{owner},stock:{{Size:1,Items:[{{Slot:0,id:\"incoming:interceptor\",count:5}}]}},ready:2,reload:70}}",
               "setblock 20 -50 -20 minecraft:stone", "setblock 24 -60 -20 incoming:substation",
               "summon incoming:launcher 28 -60 -20 {weapon:\"missile\",ordered:1b,mark_x:300d,mark_z:300d}",
               "incoming grid node add 40 -60 0 64", "incoming grid node add 60 -60 60 32")
    # lamps under a blackout: whole ones, and the first four broken afterwards
    lamps = ["glowstone", "sea_lantern", "shroomlight", "ochre_froglight[axis=x]", "lantern", "soul_lantern", "end_rod[facing=east]", "waxed_copper_bulb[lit=true]",
             "oxidized_copper_bulb[lit=true]", "light[level=11]"]
    for i, lamp in enumerate(lamps):
        server.say(f"setblock {40 + 2 * i} -60 30 minecraft:{lamp}")
    server.say("incoming grid blackout 50 -60 30 32")


def strikes(server):
    d = DAMAGED
    server.say(f"fill {d - 20} -60 -20 {d - 12} -54 -12 minecraft:oak_planks hollow", f"fill {d + 8} -60 8 {d + 16} -54 16 minecraft:glass hollow",
               f"setblock {d} -60 24 minecraft:sea_lantern",
               f"incoming salvo missile 2 0 at {d - 16} -58 -16 from {d - 300} -200", f"incoming salvo shahed 3 20 at {d + 30} -60 30 from {d - 100} 300", f"incoming salvo bunker 1 0 at {d + 24} -60 -24",
               f"incoming salvo rocket 12 20 at {d + 12} -60 12 from {d - 200} 200", f"incoming salvo lancet 1 0 at {d + 12} -58 12 from {d - 200} 100")


def nuke(server):
    """A small town in loaded land, and land on disk only, whose ruins are not done when the server stops."""
    for x in (BURST + 512, BURST + 768, BURST - 1536, BURST - 1280):
        server.say(f"forceload add {x} -128 {x + 255} 127")
        time.sleep(4)
        server.say(f"forceload remove {x} -128 {x + 255} 127")
    for corner in range(BURST - 640, BURST, 256):
        server.say(f"forceload add {corner} -128 {corner + 255} 127")
    time.sleep(10)
    for x in range(BURST - 624, BURST - 40, 24):
        for z in range(-120, 120, 40):
            server.say(f"fill {x} -60 {z} {x + 7} -52 {z + 7} minecraft:oak_planks hollow", f"fill {x + 1} -56 {z} {x + 6} -56 {z} minecraft:glass")
    server.say(f"incoming nuke now at {BURST} -60 0 15 ground")


def rounds(server):
    """Rounds of every weapon in the air, a salvo with more to come, an order with a name, one on its way beyond the loaded land."""
    d = DAMAGED
    server.say(f"incoming salvo shahed 6 30 at {d} -60 0 from {d - 500} 300 via {d - 200} 200 tag kept", f"incoming salvo missile 2 0 at {d} -60 0 from {d - 1500} 1200",
               f"incoming salvo lancet 1 0 at {d} -60 0 from {d - 300} -200", f"incoming salvo rocket 40 60 at {d} -60 0 from {d - 1200} -900",
               f"incoming salvo bunker 1 0 at {d} -60 30", f"incoming nuke at {BURST} -60 3000 20 air")


# ---------------------------------------------------------------- what the save holds

def plain(value):
    """An NBT value as JSON keeps it; big arrays as their length and hash, so that a difference still shows."""
    if isinstance(value, dict): return {k: plain(v) for k, v in value.items()}
    if isinstance(value, list): return [plain(v) for v in value]
    if isinstance(value, (bytes, nbt.np.ndarray)):
        flat = list(value) if isinstance(value, bytes) else value.tolist()
        return flat if len(flat) <= 64 else f"{len(flat)} values, {hash(tuple(flat)) & 0xffffffff:08x}"
    return "nan" if value != value else value  # so that it equals itself


def read(path):
    data = path.read_bytes()
    return plain(nbt.read_nbt(gzip.decompress(data) if data[:2] == b"\x1f\x8b" else data))


def states(chunk):
    """[(x, y, z in the world, state)] of the mod's blocks, fire and lamps."""
    np, out = nbt.np, []
    for s in chunk.get("sections", []):
        pal = s.get("block_states", {}).get("palette", [])
        names = [p["Name"] + (str(sorted(p["Properties"].items())) if "Properties" in p else "") for p in pal]
        wanted = [i for i, n in enumerate(names) if n.startswith(("incoming:", "airstrike:")) or re.match(r"minecraft:(soul_)?fire|minecraft:.*(lantern|lamp|bulb|glowstone|froglight|shroomlight)", n)]
        if not wanted: continue
        if len(pal) == 1: index = np.zeros(4096, dtype=np.int64)
        else:
            bits = max(4, (len(pal) - 1).bit_length())
            longs = np.asarray(s["block_states"]["data"], dtype=np.uint64)
            index = ((longs[:, None] >> (np.arange(64 // bits, dtype=np.uint64) * np.uint64(bits))[None]) & np.uint64((1 << bits) - 1)).reshape(-1)[:4096].astype(np.int64)
        for k in np.flatnonzero(np.isin(index, wanted)).tolist():
            out.append((chunk["xPos"] * 16 + (k & 15), s["Y"] * 16 + (k >> 8), chunk["zPos"] * 16 + (k >> 4 & 15), names[index[k]]))
    return out


def dump(world):
    """Everything of the save the mod or a player could miss, as flat `what/where/key` -> value."""
    all_ = {}

    def put(path, value):
        path = path.replace("airstrike", "incoming")
        if isinstance(value, dict) and value:
            for k, v in value.items(): put(f"{path}/{k}", v)
        elif isinstance(value, list) and value and any(isinstance(v, (dict, list)) for v in value):
            for i, v in enumerate(value): put(f"{path}/{i}", v)
        else: all_[path] = value.replace("airstrike", "incoming") if isinstance(value, str) else value

    for dim in ("", "DIM-1", "DIM1"):
        for path in sorted((world / dim / "region").glob("r.*.mca")):
            for raw in nbt.region_chunks(path).values():
                chunk = nbt.read_nbt(raw)
                if not chunk.get("Status", "").endswith("full"): continue
                at = f"chunk{dim} {chunk['xPos']} {chunk['zPos']}"
                for x, y, z, state in states(chunk): all_[f"block{dim}/{x} {y} {z}"] = state.replace("airstrike:", "incoming:")
                for be in chunk.get("block_entities", []): put(f"block entity{dim}/{be['x']} {be['y']} {be['z']} {be['id']}", plain(be))
                put(f"{at}/attachments", plain(chunk.get("neoforge:attachments", {})))
        for path in sorted((world / dim / "entities").glob("r.*.mca")):
            for raw in nbt.region_chunks(path).values():
                for e in nbt.read_nbt(raw).get("Entities", []): put(f"entity/{e['id']} {''.join(f'{int(i) & 0xffffffff:08x}' for i in e['UUID'])}", plain(e))
        for path in sorted((world / dim / "data").glob("*.dat")):
            if not path.name.startswith(("raids", "map", "random")): put(f"data{dim}/{path.stem}", read(path).get("data", {}))
    for path in sorted((world / "playerdata").glob("*.dat")): put(f"player/{path.stem}", read(path))
    for folder in ("stats", "advancements"):
        for path in sorted((world / folder).glob("*.json")): put(f"{folder}/{path.stem}", json.loads(path.read_text()))
    return all_


def toml(path):
    import tomllib
    flat = {}
    def walk(at, table):
        for k, v in table.items():
            if isinstance(v, dict): walk(f"{at}{k}.", v)
            else: flat[at + k] = v
    walk("", tomllib.loads(path.read_text()))
    return flat


NOISE = re.compile(r"/(Pos|Motion|Rotation|age|Age|Air|TicksFrozen|last_update|LastUpdate|DataVersion)(/|$)")


def changes(before, after):
    return {k: (before.get(k, "-"), after.get(k, "-")) for k in before.keys() | after.keys() if before.get(k, "-") != after.get(k, "-")}


def report(title, before, control, after):
    """What the control still has and the new jar has not, what only the new jar changed, what both did but not alike; of what is new the kinds and count."""
    own = changes(before, control).keys()
    groups = {"gone": {}, "changed": {}, "changed by both, not alike": {}, "new": {}}
    for k in sorted(before.keys() | control.keys() | after.keys()):
        was, meant, now = before.get(k, "-"), control.get(k, "-"), after.get(k, "-")
        if NOISE.search(k) or now in (was, meant): continue
        # what goes by itself (a round that landed) is gone in the control too
        kind = "gone" if now == "-" else "new" if was == "-" else "changed" if k not in own else "changed by both, not alike"
        groups[kind].setdefault(re.sub(r"[0-9a-f]{32}|[0-9a-f-]{36}|-?\d+( -?\d+)*", "#", k), []).append(k)
    for kind, alike in groups.items():
        print(f"\n== {title}, {kind}: {sum(map(len, alike.values()))} values of {len(alike)} kinds")
        for keys in alike.values():
            k = keys[0]
            print(f"  {k}: {str(before.get(k, '-'))[:60]} -> {str(after.get(k, '-'))[:60]}, control {str(control.get(k, '-'))[:60]}" + (f"   (and {len(keys) - 1} alike)" if len(keys) > 1 else ""))


# ---------------------------------------------------------------- settings

def changed_settings(path):
    """Every setting of the file moved to another allowed value; returns what was written."""
    lines, low = path.read_text().splitlines(), None
    for i, line in enumerate(lines):
        if m := re.search(r"Range: (.*?) ~ (.*)", line): low, high = float(m[1]), float(m[2])
        if m := re.search(r"Range: ([><]) (.*)", line): low, high = (float(m[2]), 1e6) if m[1] == ">" else (-1e6, float(m[2]))
        m = re.fullmatch(r"(\s*)(\w+) = (.*)", line)
        if not m: continue
        key, value = m[2], m[3]
        if key in NUDGE: value = NUDGE[key]
        elif value in ("true", "false"): value = "false" if value == "true" else "true"
        elif low is not None:
            whole, now = "." not in value, float(value)
            now = now + (high - now) / 8 if now < high else low + (high - low) / 2
            value = str(int(now)) if whole else repr(round(now, 3))
        if key in NUDGE and not value.startswith("["): value = f'"{value}"'
        lines[i], low = f"{m[1]}{key} = {value}", None
    path.write_text("\n".join(lines) + "\n")
    return toml(path)


# ---------------------------------------------------------------- the run

def free_port():
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        return sock.getsockname()[1]


class Run:
    """One server folder; copies of it (`copy`) run beside each other."""

    def __init__(self, work, home, port, client):
        self.work, self.home, self.port, self.client = work, home, port, client
        self.neo, self.java = properties()["neo_version"], str(Path(os.environ["JAVA_HOME"]) / "bin/java") if os.environ.get("JAVA_HOME") else "java"

    def play(self, name, jar, doing):
        """The server with this jar while `doing(server)` runs, then what it saved; its log is kept as <name>.game.log."""
        server, player = clean_install.Server(self.work, self.home, [jar], os.environ.copy(), name), None
        if jar.name.startswith("airstrike"):  # the mod's name before 3.0.0
            say = server.say
            server.say = lambda *commands: say(*(c.replace("incoming", "airstrike") for c in commands))
        try:
            server.ready()
            if self.client and doing:
                into = self.work / f"client-{name}"
                if not into.exists():
                    into.mkdir()
                    (into / "launcher").symlink_to(self.work / "launcher")
                    self.take_settings(into)
                player = clean_install.start_client(into, PLAYER, [jar], self.port, self.neo, self.java)
                server.wait(rf"{PLAYER} joined the game", 900, player)
            if doing: doing(server)
            if player:
                clean_install.terminate(player)
                player = None
                server.wait(rf"{PLAYER} left the game", 60)
            server.stop()
        finally:
            clean_install.terminate(player)
            clean_install.terminate(server.process)
            shutil.copy2(server.log, self.work / f"{name}.game.log")
        print(f"{name}: {jar.name} ran and stopped", flush=True)
        return self.saved(name, self.home / "world")

    def saved(self, name, world):
        found = dump(world)
        (self.work / f"{name}.json").write_text(json.dumps(found, indent=0, sort_keys=True))
        return found

    def client_settings(self, name):
        return self.work / f"client-{name}" / PLAYER / "config/incoming-client.toml"

    def take_settings(self, into):
        """The player brings the settings of the released version, every one changed."""
        chosen = self.work / "incoming-client.toml"
        if not chosen.exists(): return
        (into / PLAYER / "config").mkdir(parents=True)
        shutil.copy2(chosen, into / PLAYER / "config/incoming-client.toml")

    def alone(self, name, jar):
        """The world as a single-player one for a minute, and what it saved."""
        into, log = self.work / f"client-{name}", self.work / f"client-{name}" / PLAYER / "logs/latest.log"
        into.mkdir()
        (into / "launcher").symlink_to(self.work / "launcher")
        self.take_settings(into)
        shutil.copytree(self.home / "world", into / PLAYER / "saves/kept")
        player = clean_install.start_client(into, PLAYER, [jar], 0, self.neo, self.java, "world:kept")
        try:
            clean_install.wait_for(player, log, rf"{PLAYER} joined the game", 900)
            time.sleep(60)
            # the game alone is asked to stop, its screen stays: it saves the world on its way out
            asked = time.time()
            games = [int(p.name) for p in Path("/proc").glob("[0-9]*") if os.getpgid(int(p.name)) == player.pid and (p / "comm").read_text().strip() == "java"]
            for game in games: os.kill(game, signal.SIGTERM)
            for _ in range(120):
                if not any(Path(f"/proc/{game}").exists() for game in games): break
                time.sleep(1)
            if not games or (into / PLAYER / "saves/kept/level.dat").stat().st_mtime < asked: raise RuntimeError(f"The single-player world was not saved; see {log}")
        finally:
            clean_install.terminate(player)
        shutil.copy2(log, self.work / f"{name}.game.log")
        print(f"{name}: {jar.name} ran as a single-player world", flush=True)
        return self.saved(name, into / PLAYER / "saves/kept")

    def copy(self, name):
        """The stopped server as it is now, on a port of its own."""
        home, port = self.work / name, free_port()
        shutil.copytree(self.home, home, symlinks=True, ignore=shutil.ignore_patterns("mods", "logs", "libraries"))
        (home / "libraries").symlink_to((self.home / "libraries").resolve())
        text = (home / "server.properties").read_text()
        (home / "server.properties").write_text(re.sub(r"(?m)^server-port=.*$", f"server-port={port}", text))
        return Run(self.work, home, port, self.client)

    def settings(self):
        return next(p for p in (self.home / "world/serverconfig/incoming-server.toml", self.home / "config/incoming-server.toml", self.home / "config/airstrike-server.toml") if p.exists())

    def make(self, server):
        blocks, items = shelf(next((self.home / "mods").glob("*.jar")))
        things(server, blocks, items)
        if self.client:
            server.say(f"op {PLAYER}", f"gamemode survival {PLAYER}", f"effect give {PLAYER} minecraft:resistance infinite 4 true", f"tp {PLAYER} 30 -60 0",
                       f"item replace entity {PLAYER} weapon.mainhand with {MARKED}", f"item replace entity {PLAYER} weapon.offhand with incoming:geiger_counter",
                       f"item replace entity {PLAYER} enderchest.3 with {LOAD % ('bunker', 1, 0, 'look')}", f"incoming give {PLAYER}",
                       f"execute as {PLAYER} at {PLAYER} run incoming salvo missile 1 0 at {DAMAGED - 30} -60 30")
        if self.client:  # near enough for a dose, burnt eyes and hurt ears
            server.say(f"tp {PLAYER} {BURST - 1200} -60 0")
            time.sleep(5)
        nuke(server)
        time.sleep(45)  # the settling of land on disk starts once the wave has crossed all of it
        strikes(server)
        time.sleep(46)
        rounds(server)
        time.sleep(6)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("released", type=Path)
    parser.add_argument("new", type=Path)
    parser.add_argument("--client", action="store_true")
    args = parser.parse_args()
    if args.client and not clean_install.software(): parser.error("--client runs only in the cloud with LIBGL_ALWAYS_SOFTWARE=true")
    released, new = args.released.resolve(), args.new.resolve()
    (ROOT / "mod/run").mkdir(exist_ok=True)
    work = Path(tempfile.mkdtemp(prefix="old-world-", dir=ROOT / "mod/run"))
    print(f"Worlds and logs: {work}", flush=True)
    (work / "launcher").mkdir()
    old = Run(work, *clean_install.make_server(work, properties()["neo_version"], "java"), args.client)
    old.play("first-start", released, None)
    chosen = {"max_salvo": "77", "sight_memory": "44", "restore_hours": "30.0", "warning_radius": "12345", "rails": "6"}
    settings = old.settings()
    settings.write_text(re.sub(r"(?m)^(\s*)(\w+) = .*$", lambda m: f"{m[1]}{m[2]} = {chosen[m[2]]}" if m[2] in chosen else m[0], settings.read_text()))
    made, had = old.play("made", released, old.make), toml(settings)

    if args.client:
        theirs = work / "incoming-client.toml"
        shutil.copy2(old.client_settings("made"), theirs)
        liked = changed_settings(theirs)

    def minute(server): time.sleep(60)
    beside, home, other = old.copy("control"), old.copy("opened"), old.copy("settings")
    wrote = changed_settings(other.settings())
    with ThreadPoolExecutor() as pool:
        control = pool.submit(beside.play, "control", released, minute)
        opened = home.play("opened", new, minute)
        now = toml(home.settings())
        control = control.result()
        turned = pool.submit(other.play, "settings", new, None)
        reopened = home.play("reopened", new, minute)
        turned.result()
    report("On the server", made, control, opened)
    # what the new jar wrote, it reads back
    report("After a restart", opened, opened, reopened)
    if args.client:
        report("Single-player", made, control, old.alone("alone", new))
        print("\n== Every setting of the client changed:", changes(liked, toml(old.client_settings("alone"))) or "all kept")
    print("\n== Settings:", changes(had, now) or "all as they were")
    print("\n== Every setting changed:", changes(wrote, toml(other.settings())) or "all kept")
    for name in ("control", "opened", "reopened", "settings") + (("alone",) if args.client else ()):
        said = [l for l in (work / f"{name}.game.log").read_text(errors="replace").splitlines() if re.search(r"/(WARN|ERROR|FATAL)\]|World data|older version|Airstrike mod|Strike fuel", l)
                and not re.search(r"Assets URL|dedicated.DedicatedServer|dev/ryanhcode/sable", l)]
        print(f"\n== {name}: {len(said)} warnings, errors and words about old data")
        for l in said[:25]: print("  " + l[:260])


if __name__ == "__main__":
    main()
