#!/usr/bin/env python3
"""Mass raid look rig: the same city raid, filmed the same way, for each Incoming variant.

A real map with the whole pack's far rendering (Voxy through Roxy, LOD Server Support), 150 strikes (Shahed-136,
Grad, cruise missile) over a town in about two minutes, filmed per variant: the town from 110 m up at its
edge by day and the street inside it by day, each one continuous 3 min take of the raid and its clouds, and the raid's
busiest minute from above at dusk. A variant is a jar (or a git ref): the raid, the
cameras and the export are fixed here, so two variants differ only by the jar.

  tools/raid_rig.py prepare --root R --world <map>/world      ← once: instance copy, world copy, Voxy import (~15 min)
  tools/raid_rig.py run --root R <name> <jar|scenario jar|git ref> [--shaders]   ← per variant (~40 min)

Each `run` is one GPU job (tools/laptop_job.sh --gpu --wait --full --acceptance: waits for Artem's game). Output in
R/<name>/: day-high.mp4, day-street.mp4, dusk-high.mp4 (1280x720, 30 fps, H.264 CRF 16), frametimes.txt (the take's own
frames: game tick and ms; an export has no frame rate of its own), summary.json (fps p50 / 1 % low over the raid, accepted strike orders, timings), check.jsonl
(tools/clip_check.py), take.log and film.log. The take runs in a reflinked copy R/work/<name> of R/template (only that
directory is replaced). A plain mod jar gets this tree's devtest scenarios added (scenarioJar layout); a git ref is
built with `./gradlew scenarioJar` in a cached worktree R/build/<sha>.

How: the take is Flashback recording a scripted world (`commands` scenario of tools/prod_client.py) while a datapack
(written here) schedules every launch to the tick; Flashback's export, driven by tools/replayscan's film mode, shoots
the fixed cameras from the replay, where Voxy reads the take's own LOD store (Flashback NeoForge Fixed), so distant
terrain is the same as in play. Clips are Flashback exports, never window grabs (rigs.md).
"""
import argparse
import glob
import json
import math
import os
import random
import re
import shutil
import subprocess
import sys
import time
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import paths  # noqa: E402
import showcase  # noqa: E402

TOOLS = os.path.dirname(os.path.abspath(__file__))

# Towns of the Project Zearth map (building-block sections per cell, region scan). Strikes land in a disc of `r` around
# `center`; `street`: the recording player and the street camera, a street (heightmap: open along the view, buildings
# on both sides; with leaves, so no tree fills the view; at the town's floor height, not an arcade roof) 120-200 m from
# the centre, looking at it along open ground, chosen from frames of five candidates, so the strikes are inside the
# player's loaded chunks; volcano: on the beach 6 m up (street_y), clear of the palm crowns whose burning leaves filled
# the frame from beside the first spot; `bearings`: launch directions
# (degrees from south toward east) keeping launch points inside the map (x -3072..5120, z -4608..3072); `views`: fixed
# cameras, eye (x, height above the ground under it, z) and aim point, found in the replay (`rise`).
TOWNS = {
    # high-rise downtown, about 500 m across, on the coast
    "downtown": {"center": (3070, 510), "r": 230, "ground": 64, "street": (3140, 489), "street_aim": (3140, 85, 289),
                 "bearings": (20, 60), "views": {
                     "high": ((3070, 110, 840), (3070, 64, 360), 70),  # under the vanilla cloud layer (y 192)
                     "angle-1": ((3070, 60, 1100), (3070, 100, 450), 60),
                     "angle-2": ((2450, 50, 560), (3070, 95, 520), 60),
                     "angle-3": ((3600, 70, 1000), (3070, 95, 480), 60)}},
    # town north-east of the volcano in the south-west (cone x -1504..-1312, z 704..900, peak y 193), about 360 m across
    "volcano": {"center": (-1050, 450), "r": 180, "ground": 70, "street": (-1114, 600), "street_y": 70, "street_aim": (-1050, 95, 450),
                "bearings": (120, 170), "views": {
                    # east, side-lit, the volcano left behind the town
                    "angle-1": ((-500, 50, 520), (-1100, 90, 560), 60),
                    # north-east, the volcano straight behind the town, sun ahead (Artem's pick for the comparisons)
                    "angle-2": ((-660, 60, 110), (-1150, 90, 560), 60),
                    # south-east, front-lit, the volcano on the left
                    "angle-3": ((-800, 50, 900), (-1050, 85, 450), 60)}},
}
TOWN = TOWNS["volcano"]

# Scenes (`--scene`): the raid, or one strike close up for an effect group's detail. A close-up's strike flies a short
# route so it lands a few seconds after launch; its camera stands 90-110 m off with the impact mid-frame; its shot runs
# `secs` from `at_s` after the launch. Points from the map (heightmap and blocks): a low building by the beach, and water
# in the bay east of the town.
SCENES = {
    "raid": None,
    # land: a Shahed-136 into the beachfront block (fire, crater fuel, debris trails, ground dust, the cloud)
    "close-land": {"strikes": [("shahed", (-1080, 540), (-1080 + 300, 540 - 260))], "secs": 60, "at_s": 4, "ticks": 1800,
                   "camera": ((-1180, 20, 640), (-1080, 78, 540), 60)},
    # launch: a Grad salvo (12 rockets in one command) from the open sand at the west end of the beach, the camera 40 m
    # east of the launcher over the water, clear line of sight (the first launcher spot on a wooded hill was hidden by
    # trees); the rockets fly 2.3 km off to the north-west (the launch cloud and the exhaust trails are the subject)
    "close-launch": {"strikes": [("grad12", (-2600, -400), (-1150, 700))], "secs": 45, "at_s": -2, "ticks": 1200,
                     "camera": ((-1110, 4, 700), (-1150, 72, 700), 70)},
    # water: a cruise missile into the bay (spray, mist, water column) seen from the beach
    "close-water": {"strikes": [("missile", (-1000, 650), (-1000 + 900, 650 - 900))], "secs": 50, "at_s": 8, "ticks": 1600,
                    "camera": ((-1070, 12, 730), (-1000, 72, 650), 60)},
}
# Weapon showcases (tools/showcase.py): one weapon from launch to the last dust, several cameras, joined into one clip.
SCENES.update({name: {"show": show} for name, show in showcase.SHOWS.items()})
SCENE = None
DAY_SHOW = showcase.DAY
SEED = 20261130
SHAHEDS, GRADS, MISSILES = 96, 42, 12
LAUNCH_SPAN_S = 100  # launches spread over this; flights 25-35 s, so hits fall over about two minutes
SETTLE_TICKS = 2400  # after the teleport: chunks, LOD Server Support and Voxy around the town finish before the raid
RAID_TICKS = 4200  # from the first launch to leaving: the last shot ends at 190 s
DAY, DUSK = 6000, 12600
# Shots: (name, start s after the first launch, seconds, camera, day time). One continuous take per view over the whole
# raid and the clouds' life after it (each shot replays from the start, so the same window films twice), and the
# raid's busiest minute at dusk. `--view` picks the side view; `--stills` films 3 s of each view instead.
def shots(view, stills):
    if show():
        return [(name, a, secs, cam, DAY) for name, a, secs, cam in showcase.shot_list(show())]
    if SCENE:
        return [("close", SCENE["at_s"], SCENE["secs"], "close", DAY)]
    if stills:
        return [(v, 75 + 3 * i, 3, v, DAY) for i, v in enumerate(TOWN["views"])]
    return [("day-" + view, 10, 180, view, DAY), ("day-street", 10, 180, "street", DAY), ("dusk-" + view, 50, 60, view, DUSK)]
SIZE = (1280, 720)
FPS = 30
BITRATE = 40_000_000  # the export, near lossless at 720p30; the delivered clip is x264 CRF 16 of it
CRF = 16  # dust detail survives (heavier compression turned it to mush)


def log(msg):
    print(time.strftime("%H:%M:%S"), msg, flush=True)


def java_env():
    return {**os.environ, "JAVA_HOME": os.environ.get("JAVA_HOME") or paths.JAVA}


# ------------------------------------------------------------------ raid plan

def vogel(n, radius, turn):
    """n points uniformly over a disc (Vogel sunflower), turned by `turn` radians."""
    golden = math.pi * (3 - math.sqrt(5))
    return [(radius * math.sqrt((i + 0.5) / n) * math.cos(i * golden + turn), radius * math.sqrt((i + 0.5) / n) * math.sin(i * golden + turn))
            for i in range(n)]


def raid():
    """[(tick, command)] from the first launch: every strike is its own command with spread 0 at a fixed point."""
    if show():
        return showcase.orders(show())
    if SCENE:
        out = []
        for w, (px, pz), (lx, lz) in SCENE["strikes"]:
            count = 12 if w == "grad12" else 1
            w = "grad" if w == "grad12" else w
            out.append((0, f"incoming salvo {w} {count} 0 at {px} {pz} from {lx} {lz}" + (f" via {px} {pz}" if w != "grad" else "")))
        return out
    rng = random.Random(SEED)
    weapons = ["shahed"] * SHAHEDS + ["grad"] * GRADS + ["missile"] * MISSILES
    rng.shuffle(weapons)
    points = vogel(len(weapons), TOWN["r"], rng.uniform(0, 2 * math.pi))
    rng.shuffle(points)
    out = []
    cx, cz = TOWN["center"]
    for i, (w, (dx, dz)) in enumerate(zip(weapons, points)):
        tick = round(i * LAUNCH_SPAN_S * 20 / len(weapons))
        px, pz = cx + dx, cz + dz
        # launch bearing from the town's range, at a distance per weapon: flights of 20-35 s
        bearing = math.radians(rng.uniform(*TOWN["bearings"]))
        dist = {"shahed": 1300, "missile": 1800, "grad": 2000}[w] + rng.uniform(-150, 150)
        lx, lz = px + dist * math.sin(bearing), pz + dist * math.cos(bearing)
        via = f" via {px:.0f} {pz:.0f}" if w != "grad" else ""
        out.append((tick, f"incoming salvo {w} 1 0 at {px:.0f} {pz:.0f} from {lx:.0f} {lz:.0f}{via}"))
    return out


def datapack(world):
    """raidrig datapack: `function raidrig:start` logs the game time and schedules every launch by tick."""
    root = os.path.join(world, "datapacks", "raidrig")
    shutil.rmtree(root, ignore_errors=True)
    fn = os.path.join(root, "data", "raidrig", "function")
    os.makedirs(fn)
    with open(os.path.join(root, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"pack_format": 48, "description": "Incoming raid rig launches"}}, f)
    if show():
        for name, lines in showcase.functions(show()).items():
            with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
                f.write("\n".join(lines) + "\n")
        return
    by_tick = {}
    for t, c in raid():
        by_tick.setdefault(t, []).append(c)
    start = ["scoreboard objectives add raidrig dummy",
             "execute store result score #start raidrig run time query gametime",
             'tellraw @a ["RAIDRIG start ",{"score":{"name":"#start","objective":"raidrig"}}]']
    for t, cmds in sorted(by_tick.items()):
        name = f"t{t:05d}"
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(cmds) + "\n")
        start.append(f"function raidrig:{name}" if t == 0 else f"schedule function raidrig:{name} {t}t append")
    with open(os.path.join(fn, "start.mcfunction"), "w") as f:
        f.write("\n".join(start) + "\n")


def take_commands(day):
    if show():
        x, y, z = showcase.stations(show())[0][1]["pos"]
        return ";".join([
            "gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
            "weather clear", f"time set {day}", f"tp @s {x} {y} {z} 180 -5", "wait:100", "hud:off", f"wait:{SETTLE_TICKS}",
            "function raidrig:start", f"wait:{showcase.take_ticks(show())}", "leave"])
    sx, sz = TOWN["street"]
    return ";".join([
        "gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false",
        "weather clear", f"time set {day}", f"tp @s {sx} 200 {sz}", "wait:100",
        f"execute positioned {sx} 0 {sz} positioned over motion_blocking_no_leaves run tp @s ~ ~2 ~ 180 -5",
        "hud:off", f"wait:{SETTLE_TICKS}", "function raidrig:start", f"wait:{SCENE['ticks'] if SCENE else RAID_TICKS}", "leave"])


def plan(replay, out, start_tick, shot_list):
    """replayscan film plan: fixed cameras, no subject checks (the town is the subject)."""
    cx, cz = TOWN["center"]
    g = TOWN["ground"]
    sx, sz = TOWN["street"]
    # street_y: the street's own ground (an arcade roof or a tree above it would otherwise be "the ground under the eye")
    sy = TOWN.get("street_y")
    cams = {"street": {"kind": "fixed", "eye": [sx + 0.5, (sy if sy else g) + 1.8, sz + 0.5], "aim": list(TOWN["street_aim"]), "fov": 70,
                       "rise": [0] if sy else [2]}}
    views = dict(TOWN["views"])
    if show():
        # exact eyes from the map (rise 0: the eye itself); shot ticks count from the first launch, LEAD_S after start
        start_tick += showcase.LEAD_S * 20
        cams = {name: {"kind": "fixed", "eye": list(eye), "aim": list(aim), "fov": fov, "rise": [0]}
                for name, (eye, aim, fov) in showcase.cameras(show()).items()}
        views = {}
    elif SCENE:
        views["close"] = SCENE["camera"]
    for name, ((ex, h, ez), aim, fov) in views.items():
        cams[name] = {"kind": "fixed", "eye": [ex + 0.5, g + h, ez + 0.5], "aim": list(aim), "fov": fov, "rise": [h]}
    need = {"subject": 0, "near": 0, "keys": 0, "share": 0, "engine": 0, "loud": -1, "smother": -1}
    shots = []
    area = {"pos": [cx, g, cz], "size": 2 * TOWN["r"]}
    if show():
        area = {"pos": list(showcase.target(show())), "size": 120}
    for name, at_s, secs, cam, day in shot_list:
        a = round(start_tick + at_s * 20)
        shots.append({"name": name, "a": a, "b": a + round(secs * 20) + 40, "warm": 400, "hold": 100, "time": day, "need": need,
                      "cameras": [cams[cam]], "subject": {"area": area, "size": 10}})
    return {"replay": replay, "out": out, "width": SIZE[0], "height": SIZE[1], "fps": FPS, "bitrate": BITRATE, "tries": 1,
            "ready": 0, "distance": 12, "shots": shots}


# ------------------------------------------------------------------ showcases

def show():
    """The selected showcase (tools/showcase.py), or None for the raid and the close-ups."""
    return SCENE.get("show") if SCENE else None


def select(scene, town="volcano"):
    global TOWN, SCENE
    TOWN = TOWNS[town]
    SCENE = SCENES[scene]


def scene_config(world, extra=None):
    """The scene's world rules (`config` of a show, plus `extra`) written into the copy's serverconfig/incoming-server.toml:
    each key replaces its line in place; the template's other values stay."""
    values = dict((show() or {}).get("config", {}))
    values.update(extra or {})
    if not values:
        return
    p = os.path.join(world, "serverconfig", "incoming-server.toml")
    text = open(p).read()
    for k, v in values.items():
        v = str(v).lower() if isinstance(v, bool) else v
        text, n = re.subn(rf"(?m)^(\s*){re.escape(k)} = .*$", rf"\g<1>{k} = {v}", text)
        if n != 1:
            sys.exit(f"{p}: no single line for {k}")
    open(p, "w").write(text)


def show_lead_ticks():
    return showcase.LEAD_S * 20 if show() else 0


def check_areas():
    """Areas (x, z, radius) a headless check keeps loaded: the stations a take's player holds and the targets."""
    if not show():
        cx, cz = TOWN["center"]
        return [(cx, cz, TOWN["r"] + 32)]
    out = [(st["pos"][0], st["pos"][2], showcase.STATION_REACH) for _, st in showcase.stations(show())]
    tx, _, tz = showcase.target(show())
    out.append((tx, tz, 64))
    return list(dict.fromkeys(out))


def check_seconds():
    """Seconds a headless check watches after the first launch: through the impact and a minute of aftermath."""
    if show():
        return show()["hit_s"] + 60
    return (SCENE or {}).get("ticks", RAID_TICKS) / 20


def join(clips, out):
    """The show's shots, in order, as one clip (cuts between the cameras; same size, fps and codecs)."""
    lst = out + ".txt"
    with open(lst, "w") as f:
        f.write("".join(f"file '{c}'\n" for c in clips))
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", lst, "-c", "copy", "-movflags", "+faststart", out],
                   check=True)
    os.remove(lst)


def check(a):
    """Plan rules and sight lines of the showcases over the template world's region files: exit 1 on any problem."""
    import map_sight
    world = map_sight.World(os.path.join(a.root, "template", "saves", "world"))
    bad = 0
    names = [a.scene] if a.scene != "raid" else [n for n in SCENES if SCENES[n] and "show" in SCENES[n]]
    for name in names:
        select(name)
        for p in showcase.problems(show()):
            print(f"{name}: {p}")
            bad += 1
        used = {cam for _, _, _, cam in showcase.shot_list(show())}
        for cam in sorted(used):
            eye, aim, fov = showcase.cameras(show())[cam]
            ground = world.ground(math.floor(eye[0]), math.floor(eye[2]))
            top = world.height(math.floor(eye[0]), math.floor(eye[2]))
            line = f"{name} {cam}: eye {eye} ground {ground}"
            if ground is None or top != ground or eye[1] < max(ground, 64) + 1:
                print(line + f" (surface {top}): the eye is not over open ground or water")
                bad += 1
            for point, hit in map_sight.sight_report(world, eye, showcase.sight_targets(show(), cam)).items():
                if hit is not None:
                    print(f"{line}: {point} hidden by {hit}")
                    bad += 1
            print(line + ": checked")
    print(f"{bad} problem(s)")
    sys.exit(1 if bad else 0)


# ------------------------------------------------------------------ jars

def scenario_jar(root, spec):
    """The jar to install: a scenario jar as is, a plain mod jar plus this tree's devtest classes, or a git ref built."""
    if os.path.isfile(spec):
        with zipfile.ZipFile(spec) as z:
            if any(n.startswith("ua/zentix/incoming/scenario/") for n in z.namelist()):
                return os.path.abspath(spec)
        return merged(root, spec)
    sha = subprocess.run(["git", "rev-parse", "--verify", spec + "^{commit}"], cwd=paths.ROOT, capture_output=True, text=True,
                         check=True).stdout.strip()
    tree = os.path.join(root, "build", sha[:12])
    if not os.path.isdir(tree):
        subprocess.run(["git", "worktree", "add", "--detach", tree, sha], cwd=paths.ROOT, check=True)
    log(f"scenarioJar of {sha[:12]}")
    subprocess.run([os.path.join(tree, "mod", "gradlew"), "-p", os.path.join(tree, "mod"), "scenarioJar", "-q", "--console=plain"],
                   check=True, env=java_env())
    return max(glob.glob(os.path.join(tree, "mod", "build", "scenario-libs", "incoming-*-scenario.jar")), key=os.path.getmtime)


def merged(root, jar):
    """Mod jar + this tree's devtest output (as scenarioJar: the mod's own entries win)."""
    subprocess.run([os.path.join(paths.MOD, "gradlew"), "-p", paths.MOD, "devtestClasses", "-q", "--console=plain"], check=True, env=java_env())
    out = os.path.join(root, "build", os.path.basename(jar)[:-4] + "-rig-scenario.jar")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    seen = set()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as o:
        with zipfile.ZipFile(jar) as z:
            for e in z.infolist():
                seen.add(e.filename)
                o.writestr(e, z.read(e))
        for base in (os.path.join(paths.MOD, "build", "classes", "java", "devtest"), os.path.join(paths.MOD, "build", "resources", "devtest")):
            for d, _, files in os.walk(base):
                for f in files:
                    name = os.path.relpath(os.path.join(d, f), base)
                    if name not in seen:
                        seen.add(name)
                        o.write(os.path.join(d, f), name)
    return out


# ------------------------------------------------------------------ steps

def client(d, scenario, jar, seconds, props, size="1600x900", done=None):
    cmd = [sys.executable, os.path.join(TOOLS, "prod_client.py")] + ([scenario] if scenario else []) + [
        "--no-copy", "--dir", d, "--incoming-jar", jar, "--size", size, "--seconds", str(seconds)]
    if scenario:
        cmd += ["--world", "world"]
    for k, v in props.items():
        cmd += ["--prop", f"{k}={v}"]
    if done is None:
        return subprocess.run(cmd, env=java_env()).returncode
    # the export client can hang for good in the replay server's "Saving worlds" after its work is done: once the log says
    # so, give it a minute to exit, then stop it (prod_client.py stops its whole process group on TERM)
    log_file = os.path.join(d, "logs", "latest.log")
    start = time.time()
    proc = subprocess.Popen(cmd, env=java_env())
    seen = None
    while proc.poll() is None:
        time.sleep(5)
        if seen is None and os.path.exists(log_file) and os.path.getmtime(log_file) >= start:
            if callable(done):
                if done():
                    seen = time.time()
            else:
                with open(log_file, errors="replace") as f:
                    if done in f.read():
                        seen = time.time()
        if seen is not None and time.time() - seen > 60:
            log("work finished but the client did not exit: stopping it")
            proc.terminate()
            try:
                proc.wait(60)
            except subprocess.TimeoutExpired:
                proc.kill()
            return 0
    return proc.returncode


def replay_written(d):
    """The take's replay is complete once a zip in flashback/replays has kept its size for 30 s: the client can hang in its
    world save after `leave` (it then never logs `SCENARIO left`), so client() stops it a minute later."""
    state = {"size": -1, "since": 0.0}

    def check():
        zips = glob.glob(os.path.join(d, "flashback", "replays", "*.zip"))
        if not zips:
            return False
        size = os.path.getsize(max(zips, key=os.path.getmtime))
        if size != state["size"]:
            state.update(size=size, since=time.time())
            return False
        return time.time() - state["since"] > 30
    return check


def set_flashback(d, record):
    p = os.path.join(d, "config", "flashback", "flashback.json")
    c = json.load(open(p))
    c["recordingControls"].update(automaticallyStart=record, quicksave=record, showRecordingToasts=False)
    c["exporting"]["exportRenderDummyFrames"] = 0
    json.dump(c, open(p, "w"), indent=2)


def no_shake(d):
    """Incoming's camera shake off in the copy: a filmed camera stands still (tools/replayscan README), and the jitter
    check would count a shaking frame's edges as smoke pops."""
    p = os.path.join(d, "config", "incoming-client.toml")
    if os.path.exists(p):
        text = open(p).read()  # read before opening for writing: that truncates the file
        open(p, "w").write(re.sub(r"(?m)^camera_shake = .*$", "camera_shake = 0.0", text))


def options(d, shaders):
    o = os.path.join(d, "options.txt")
    text = open(o).read()
    text = re.sub(r"(?m)^fullscreen:.*$", "fullscreen:false", text)
    text = re.sub(r"(?m)^renderDistance:.*$", "renderDistance:12", text)
    open(o, "w").write(text)
    i = os.path.join(d, "config", "iris.properties")
    if os.path.exists(i):
        open(i, "w").write(re.sub(r"(?m)^enableShaders=.*$", f"enableShaders={'true' if shaders else 'false'}", open(i).read()))


def prepare(a):
    t = os.path.join(a.root, "template")
    if os.path.exists(t):
        sys.exit(f"{t} exists: the template is built once (move it aside to rebuild)")
    os.makedirs(a.root, exist_ok=True)
    log("instance and world copy")
    subprocess.run([sys.executable, os.path.join(TOOLS, "prod_client.py"), "--copy-only", "--dir", t, "--world", a.world], check=True)
    w = os.path.join(t, "saves", os.path.basename(os.path.normpath(a.world)))
    if os.path.basename(w) != "world":
        os.rename(w, os.path.join(t, "saves", "world"))
        w = os.path.join(t, "saves", "world")
    subprocess.run(["chmod", "-R", "u+w", w], check=True)
    for f in ("session.lock",):
        if os.path.exists(os.path.join(w, f)):
            os.remove(os.path.join(w, f))
    # flights at their shortest (never shorter than the direct path): the raid lands within two minutes of launch
    os.makedirs(os.path.join(w, "serverconfig"), exist_ok=True)
    with open(os.path.join(w, "serverconfig", "incoming-server.toml"), "w") as f:
        f.write("[launch]\n\tdrone_flight_time = 5\n\tmissile_flight_time = 5\n")
    options(t, False)
    no_shake(t)
    set_flashback(t, False)
    datapack(w)
    # Voxy's store for the whole save, read by every take and its replay (rc-video: `voxy import current`)
    sx, sz = TOWN["street"]
    cmds = ";".join(["gamemode spectator", f"tp @s {sx} 300 {sz}", "wait:600", "voxy import current"] + ["wait:1200"] * 10 + ["leave"])
    job(a, "raid-rig-prepare", [sys.executable, __file__, "inside-prepare", "--root", a.root, "--cmds", cmds])


def inside_prepare(a):
    t = os.path.join(a.root, "template")
    jar = scenario_jar(a.root, "HEAD")
    rc = client(t, "commands", jar, 2400, {"incoming.commands": a.cmds, "lss.test.integratedServer": "true"})
    shutil.copy2(os.path.join(t, "logs", "latest.log"), os.path.join(a.root, "prepare.log"))
    for f in glob.glob(os.path.join(t, "mods", "incoming-*.jar")):
        os.remove(f)
    log(f"prepare client exit {rc}; Voxy store {du(os.path.join(t, 'saves', 'world', 'voxy'))}")


def du(p):
    return subprocess.run(["du", "-sh", p], capture_output=True, text=True).stdout.split("\t")[0] if os.path.exists(p) else "absent"


def run(a):
    job(a, f"raid-rig-{a.name}", [sys.executable, __file__, "inside-run", "--root", a.root, a.name, a.jar, "--town", a.town, "--view", a.view,
                                   "--scene", a.scene]
        + (["--shaders"] if a.shaders else []) + (["--stills"] if a.stills else []) + (["--reuse"] if a.reuse else [])
        + (["--only", a.only] if a.only else []) + [x for p in a.prop for x in ("--prop", p)]
        + [x for p in a.take_prop for x in ("--take-prop", p)])


def job(a, name, cmd):
    sys.exit(subprocess.run([os.path.join(TOOLS, "laptop_job.sh"), "--gpu", "--wait", "--full", "--acceptance", name, "--", *cmd]).returncode)


def inside_run(a):
    t0 = time.time()
    out = os.path.join(a.root, a.name)
    d = os.path.join(a.root, "work", a.name)
    os.makedirs(out, exist_ok=True)
    jar = scenario_jar(a.root, a.jar)
    log(f"variant {a.name}: {jar}, town {a.town}")
    ft = os.path.join(out, "frametimes.txt")
    take_s = 0
    if not a.reuse:  # --reuse: film the variant's existing take again (other views), no new raid
        if os.path.exists(d):
            shutil.rmtree(d)  # this rig's own work copy of the variant
        os.makedirs(os.path.dirname(d), exist_ok=True)
        # the template itself, not a link to it: a scene root links ../template, and copying the link would make the work
        # copy that link and the take would play in (and write) the template
        subprocess.run(["cp", "-a", "--reflink=auto", os.path.realpath(os.path.join(a.root, "template")), d], check=True)
        if os.path.islink(d) or os.path.realpath(d) == os.path.realpath(os.path.join(a.root, "template")):
            sys.exit(f"{d} is the template, not a copy")
        options(d, a.shaders)
        no_shake(d)
        set_flashback(d, True)
        datapack(os.path.join(d, "saves", "world"))
        scene_config(os.path.join(d, "saves", "world"))
        log("take")
        t1 = time.time()
        # a show runs as long as its last dust: the client's limit is the take's own ticks and the settling, plus a margin
        limit = 1200 if not show() else round((100 + SETTLE_TICKS + showcase.take_ticks(show())) / 20) + 600
        rc = client(d, "commands", jar, limit, {"incoming.commands": take_commands(DAY), "incoming.frametimes": "true",
                                               "lss.test.integratedServer": "true", **dict(p.split("=", 1) for p in a.take_prop)},
                    done=replay_written(d))
        take_s = time.time() - t1
        shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(out, "take.log"))
        if os.path.exists(os.path.join(d, "logs", "frametimes.txt")):
            shutil.copy2(os.path.join(d, "logs", "frametimes.txt"), ft)
        if rc != 0:
            sys.exit(f"take failed (client exit {rc}): {out}/take.log")
    replays = sorted(glob.glob(os.path.join(d, "flashback", "replays", "*.zip")), key=os.path.getmtime)
    if not replays:
        sys.exit(f"no replay in {d}: {out}/take.log")
    start, hits = take_facts(os.path.join(out, "take.log"), ft)
    log(f"take {take_s:.0f} s; raid start at replay tick {start}; orders accepted {hits}")
    plan_file = os.path.join(out, "plan.json")
    shot_list = [s for s in shots(a.view, a.stills) if not a.only or s[0] in a.only.split(",")]
    shutil.rmtree(os.path.join(d, "film"), ignore_errors=True)  # the previous export of this work copy
    json.dump(plan(replays[-1], os.path.join(d, "film"), start, shot_list), open(plan_file, "w"), indent=1)
    scan = max(glob.glob(os.path.join(TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime, default=None)
    if scan is None:
        subprocess.run([os.path.join(paths.MOD, "gradlew"), "-p", os.path.join(TOOLS, "replayscan"), "build", "-q", "--console=plain"],
                       check=True, env=java_env())
        scan = max(glob.glob(os.path.join(TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime)
    shutil.copy2(scan, os.path.join(d, "mods"))
    set_flashback(d, False)
    no_shake(d)
    log("export")
    t2 = time.time()
    # every shot replays from the start to its first tick: a show's late shots cost their offset again
    film_limit = 2400 if not show() else 2400 + sum(round(a + 4 * secs) for _, a, secs, *_ in shot_list)
    rc = client(d, None, jar, film_limit, {"replayscan.film": plan_file, **dict(p.split("=", 1) for p in a.prop)}, done="Film: done,")
    film_s = time.time() - t2
    shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(out, "film.log"))
    for f in glob.glob(os.path.join(d, "mods", "replayscan-*.jar")):
        os.remove(f)
    clips = []
    for name, *_ in shot_list:
        v = sorted(glob.glob(os.path.join(d, "film", name, "*", "video.mkv")))
        if not v:
            log(f"no export for {name}")
            continue
        if a.stills:  # a frame 2.5 s in (past the export's settling), full quality
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", "2.5", "-i", v[0], "-frames:v", "1", "-q:v", "2",
                            os.path.join(out, f"{a.town}-{name}.jpg")], check=True)
            continue
        c = os.path.join(out, name + ".mp4")
        # first 2 s: the export settling (rc-video); sound through the limiter live play has (rigs.md: exports lack it)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", "2", "-i", v[0], "-i", v[0], "-map", "0:v", "-map", "1:a",
                        "-c:v", "libx264", "-preset", "slow", "-crf", str(CRF), "-pix_fmt", "yuv420p",
                        "-af", "atrim=start=2,asetpts=PTS-STARTPTS,alimiter=limit=0.84:level=false:attack=1:release=50:asc=true",
                        "-c:a", "aac", "-b:a", "192k", "-shortest", "-movflags", "+faststart", c], check=True)
        clips.append(c)
    if show() and clips and not a.only and len(clips) == len(shot_list):
        whole = os.path.join(out, a.scene + ".mp4")
        join(clips, whole)
        clips.append(whole)
    check = subprocess.run([sys.executable, os.path.join(TOOLS, "clip_check.py"), *clips, "--fps", str(FPS), "--size", f"{SIZE[0]}x{SIZE[1]}",
                            "--audio"], capture_output=True, text=True) if clips else None
    if check:
        open(os.path.join(out, "check.jsonl"), "w").write(check.stdout)
    summary = {"variant": a.name, "jar": jar, "shaders": a.shaders, "raid_start_tick": start, "orders": hits,
               "take_s": round(take_s), "film_s": round(film_s), "total_s": round(time.time() - t0), "film_exit": rc,
               "clips": {os.path.basename(c): round(os.path.getsize(c) / 1e6, 1) for c in clips},
               "clip_check_exit": check.returncode if check else None, "frames": frame_stats(ft, start)}
    json.dump(summary, open(os.path.join(out, "summary.json"), "w"), indent=1)
    log(json.dumps(summary))


def take_facts(take_log, ft):
    """Replay tick of the first launch (game time at `raidrig:start` minus the game time of the take's first frame,
    where Flashback starts recording) and the strike count from the log."""
    text = open(take_log, errors="replace").read()
    m = re.search(r"RAIDRIG start (\d+)", text)
    if not m:
        sys.exit("no RAIDRIG start line in the take log")
    first = None
    if os.path.exists(ft):
        with open(ft) as f:
            line = f.readline().split()
            first = int(line[0]) if line else None
    start = int(m.group(1)) - (first if first is not None else int(m.group(1)) - SETTLE_TICKS - 200)
    return start, len(re.findall(r"Incoming/\]: Strike: ", text))


def frame_stats(ft, start):
    """Frames of the take (the street camera's own view) from the first launch to leaving: fps p50 and 1 % low."""
    if not os.path.exists(ft):
        return None
    rows = [line.split() for line in open(ft)]
    if not rows:
        return None
    g0 = int(rows[0][0])
    span = showcase.take_ticks(show()) if show() else RAID_TICKS
    ms = sorted(float(r[1]) for r in rows if len(r) == 2 and start <= int(r[0]) - g0 <= start + span)
    if not ms:
        return None
    pick = lambda q: ms[min(len(ms) - 1, int(q * len(ms)))]  # noqa: E731
    return {"frames": len(ms), "fps_p50": round(1000 / pick(0.5), 1), "fps_low1": round(1000 / pick(0.99), 1), "worst_ms": round(ms[-1], 1)}


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("prepare")
    p.add_argument("--root", required=True)
    p.add_argument("--world", required=True, help="Project Zearth world directory (copied; the original is read only)")
    p = sub.add_parser("inside-prepare")
    p.add_argument("--root", required=True)
    p.add_argument("--cmds", required=True)
    for n in ("run", "inside-run"):
        p = sub.add_parser(n)
        p.add_argument("--root", required=True)
        p.add_argument("name")
        p.add_argument("jar", help="mod jar, scenario jar or git ref")
        p.add_argument("--shaders", action="store_true", help="the instance's shader pack on (vanilla by default)")
        p.add_argument("--town", default="volcano", choices=sorted(TOWNS))
        p.add_argument("--scene", default="raid", choices=sorted(SCENES),
                       help="the raid, one strike close up (close-land, close-launch, close-water) or a weapon showcase (show-*)")
        p.add_argument("--view", default="angle-2", help="the side view filmed by day and at dusk (the town's `views`)")
        p.add_argument("--stills", action="store_true", help="one frame of each of the town's views, 75 s into the raid")
        p.add_argument("--reuse", action="store_true", help="film the variant's last take again, no new raid")
        p.add_argument("--only", help="comma list of shot names to export (e.g. day-angle-2 for a quick jitter check)")
        p.add_argument("--take-prop", action="append", default=[], metavar="KEY=VALUE",
                       help="JVM property of the live take's client (its frame times measure it), repeatable")
        p.add_argument("--prop", action="append", default=[], metavar="KEY=VALUE",
                       help="JVM property of the export client (a variant's diagnostic switch or log), repeatable")
    p = sub.add_parser("raid", help="print the strike plan (with --scene a show: its datapack functions and shots)")
    p.add_argument("--scene", default="raid", choices=sorted(SCENES))
    p = sub.add_parser("check", help="showcases: plan rules and camera sight lines over the template world (no game)")
    p.add_argument("--root", required=True)
    p.add_argument("--scene", default="raid", help="one show, or all of them")
    a = ap.parse_args()
    if a.cmd == "raid":
        select(a.scene)
        if show():
            for name, lines in showcase.functions(show()).items():
                print(f"# {name}\n" + "\n".join(lines))
            for sh in shots("angle-2", False):
                print("shot", *sh)
            return
        for t, c in raid():
            print(t, c)
        return
    a.root = os.path.abspath(a.root)
    if a.cmd == "check":
        check(a)
        return
    select(getattr(a, "scene", "raid"), getattr(a, "town", "volcano"))
    {"prepare": prepare, "inside-prepare": inside_prepare, "run": run, "inside-run": inside_run}[a.cmd](a)


if __name__ == "__main__":
    main()
