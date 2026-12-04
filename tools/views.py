#!/usr/bin/env python3
"""Mission views (not committed): candidate camera viewpoints for the three final clips, one Photon still each.

Built on tools/raid_rig.py (Project Zearth copy, full pack, Voxy, LSS, Flashback export through replayscan).
  raid  : reuses the rig's 150-strike raid take (work/fxg-main2-2560x1600, main fe841d5bf), new fixed cameras
  land  : reuses the close-land Shahed-136 take (close-land/work/a1cost), new fixed cameras
  gs    : one new take: a 40-rocket Grad salvo from the beach, then a SAM beside it shooting down a Shahed-136 from the east
Camera: eye (x, metres above the ground under the eye, z), aim point (x, y, z), vertical fov (raid_rig convention).

  python3 tools/views.py inside <phase>...   (runs inside one laptop_job --gpu --wait --full --acceptance)
"""
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import time

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import raid_rig as rig  # noqa: E402

R = "/mnt/data/projects/incoming/mod/run/agents/smoke-rig"
OUT = "/home/artem/views/stills"
MAIN_JAR = R + "/build/fe841d5bfa9f/mod/build/scenario-libs/incoming-3.14.3-dev+fe841d5bfa-scenario.jar"
LAND_JAR = R + "/close-land/build/fef6581096e4/mod/build/scenario-libs/incoming-3.14.3-dev+fef6581096-scenario.jar"
DAY = 6000

# --- candidates ---------------------------------------------------------------------------------------------------
RAID_CAMS = {
    # north-east over the water, 650 m, the volcano behind the town (the rig's angle-2)
    "1a": ((-660, 60, 110, 64), (-1150, 90, 560), 60),
    # south across the bay, 800 m, sea in front, volcano on the left, the town's skyline and the sky above it
    "1b": ((-920, 30, 1250, 64), (-1060, 110, 470), 50),
    # from the volcano's north-east shoulder (ground ~159), 430 m, looking down over the town to the sea
    "1c": ((-1354, 6, 760, 159), (-1040, 95, 440), 60),
}
RAID_AT = (90, 170)  # s after the first launch: the raid at its peak, the smoke hanging after it

LAND_CAMS = {
    # the rig's close-land camera: 140 m south-west, 20 m up on the beach slope
    "2a": ((-1180, 20, 640, 82), (-1080, 78, 540), 60),
    # 110 m south-east over the lagoon, 30 m up, above the beach palms
    "2b": ((-1010, 30, 620, 64), (-1080, 88, 540), 60),
    # 120 m east along the beachfront, 25 m up: the column against the sky beside the tower
    "2c": ((-960, 25, 560, 64), (-1080, 85, 540), 60),
}
LAND_AT = (19, 60)  # s after the launch: hit (~15 s) + 4 s fireball and cloud, then the fire's smoke column

GRAD = (-1150, 700)  # launcher on the beach sand (the rig's close-launch site)
GRAD_TARGET = (-350, 800)  # 800 m east, land across the bay
SAM = (-1130, 600)  # 100 m north of the launcher, on the beach
SHAHED_FROM, SHAHED_AT = (270, 600), (-1380, 600)  # from the east over the bay, straight over the SAM
GS_CAMS = {
    # 330 m south over the bay, square to the salvo's flight: launcher left, the arc across the frame
    "3a": ((-1000, 8, 1000, 64), (-850, 100, 720), 70),
    # 120 m south of the launcher over the water: launcher and launch cloud big, the arc leaving to the right
    "3b": ((-1150, 6, 820, 64), (-1060, 80, 690), 70),
    # behind and above, on the volcano's foot (ground ~85): along the flight over the bay, the SAM below
    "3c": ((-1300, 6, 700, 85), (-800, 100, 720), 60),
}
GRAD_AT = (3, 12)  # s after the salvo order
SAM_LAUNCH = 4096  # replay tick: the SAM missile appears (take.log SCENARIO engines `sam(` at client t=4090; t + 11 = replay tick, from the grad mark)
SAM_AT = (0.5, 1.5)  # s after the SAM launch: the launch cloud and the climb (it reaches the Shahed 1.2 km east in ~4 s)

LEGEND = {}
ONLY_SAM = True  # second pass: the Grad stills exist


def log(m):
    rig.log(m)


def cam(eye, aim, fov):
    """eye (x, h, z, ground): ground from the map's heightmap (region files), so the eye is right where the replay has
    no chunk under it (Voxy terrain only); rise re-checks it where the chunk exists"""
    (ex, h, ez, g) = eye
    return {"kind": "fixed", "eye": [ex + 0.5, g + h, ez + 0.5], "aim": list(aim), "fov": fov, "rise": [h]}


def film_plan(replay, d, shots, center, size):
    need = {"subject": 0, "near": 0, "keys": 0, "share": 0, "engine": 0, "loud": -1, "smother": -1}
    out = []
    for name, tick, c in sorted(shots, key=lambda s: s[1]):
        out.append({"name": name, "a": tick - 50, "b": tick + 40, "warm": 400, "hold": 100, "time": DAY, "need": need,
                    "cameras": [cam(*c)], "subject": {"area": {"pos": [center[0], 64, center[1]], "size": size}, "size": 10}})
    return {"replay": replay, "out": os.path.join(d, "film"), "width": rig.SIZE[0], "height": rig.SIZE[1], "fps": rig.FPS,
            "bitrate": rig.BITRATE, "tries": 1, "ready": 0, "distance": 12, "shots": out}


def no_essential_update(d):
    """Essential's update prompt blocks a launch for good: off in this copy (never in Artem's instance)"""
    p = os.path.join(d, "essential", "essential-loader.properties")
    if os.path.exists(p):
        text = re.sub(r"(?m)^autoUpdate=.*$", "autoUpdate=false", open(p).read())
        open(p, "w").write(re.sub(r"(?m)^pendingUpdateVersion=.*\n?", "", text))


def export(d, jar, plan, logdir):
    no_essential_update(d)
    scan = max(glob.glob(os.path.join(rig.TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime)
    shutil.copy2(scan, os.path.join(d, "mods"))
    shutil.rmtree(os.path.join(d, "film"), ignore_errors=True)
    pf = os.path.join(logdir, "plan.json")
    json.dump(plan, open(pf, "w"), indent=1)
    rig.options(d, True)
    rig.set_flashback(d, False)
    rig.no_shake(d)
    t = time.time()
    rc = rig.client(d, None, jar, 1200, {"replayscan.film": pf}, done="Film: done,")
    log(f"export {time.time() - t:.0f} s, exit {rc}")
    shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logdir, "film.log"))
    for f in glob.glob(os.path.join(d, "mods", "replayscan-*.jar")):
        os.remove(f)
    os.makedirs(OUT, exist_ok=True)
    for s in plan["shots"]:
        v = sorted(glob.glob(os.path.join(d, "film", s["name"], "*", "video.mkv")))
        if not v:
            log(f"no export for {s['name']}")
            continue
        # 50 ticks after the shot start = the planned moment (the shot starts 2.5 s early: the export settles)
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", "2.5", "-i", v[0], "-frames:v", "1", "-q:v", "2",
                        os.path.join(OUT, s["name"] + ".jpg")], check=True)


def copy_take(src_work, name, src_out):
    d = os.path.join(R, "work", name)
    if not os.path.exists(d):
        subprocess.run(["cp", "-a", "--reflink=always", src_work, d], check=True)
    logdir = os.path.join(R, name)
    os.makedirs(logdir, exist_ok=True)
    for f in ("take.log", "frametimes.txt"):
        if os.path.exists(os.path.join(src_out, f)):
            shutil.copy2(os.path.join(src_out, f), os.path.join(logdir, f))
    return d, logdir


def last_replay(d):
    return sorted(glob.glob(os.path.join(d, "flashback", "replays", "*.zip")), key=os.path.getmtime)[-1]


def raid():
    d, logdir = copy_take(R + "/work/fxg-main2-2560x1600", "views-raid", R + "/fxg-main2-2560x1600")
    start, _ = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    shots = [(f"{k}-{s:03d}s", start + s * 20, c) for k, c in RAID_CAMS.items() for s in RAID_AT]
    export(d, MAIN_JAR, film_plan(last_replay(d), d, shots, (-1050, 450), 360), logdir)


def land():
    d, logdir = copy_take(R + "/close-land/work/a1cost", "views-land", R + "/close-land/a1cost")
    start, _ = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    shots = [(f"{k}-{s:03d}s", start + s * 20, c) for k, c in LAND_CAMS.items() for s in LAND_AT]
    export(d, LAND_JAR, film_plan(last_replay(d), d, shots, (-1080, 540), 40), logdir)


def gs_datapack(world):
    root = os.path.join(world, "datapacks", "views")
    shutil.rmtree(root, ignore_errors=True)
    fn = os.path.join(root, "data", "views", "function")
    os.makedirs(fn)
    json.dump({"pack": {"pack_format": 48, "description": "views: Grad salvo and SAM"}}, open(os.path.join(root, "pack.mcmeta"), "w"))

    def mark(tag):
        return ["scoreboard objectives add views dummy", f"execute store result score #{tag} views run time query gametime",
                f'tellraw @a ["VIEWS {tag} ",{{"score":{{"name":"#{tag}","objective":"views"}}}}]']
    files = {
        "grad": mark("grad") + [f"incoming salvo grad 40 30 at {GRAD_TARGET[0]} {GRAD_TARGET[1]} from {GRAD[0]} {GRAD[1]}"],
        "sam": [f"execute positioned {SAM[0]} 0 {SAM[1]} positioned over motion_blocking_no_leaves run setblock ~ ~ ~ incoming:sam{{ready:4}}"],
        "shahed": mark("shahed") + [f"incoming salvo shahed 1 0 at {SHAHED_AT[0]} {SHAHED_AT[1]} from {SHAHED_FROM[0]} {SHAHED_FROM[1]}"],
        "burst": mark("burst"),
    }
    for k, lines in files.items():
        open(os.path.join(fn, k + ".mcfunction"), "w").write("\n".join(lines) + "\n")


def gs():
    name = "views-gs"
    d = os.path.join(R, "work", name)
    logdir = os.path.join(R, name)
    os.makedirs(logdir, exist_ok=True)
    if not glob.glob(os.path.join(d, "flashback", "replays", "*.zip")):
        shutil.rmtree(d, ignore_errors=True)
        subprocess.run(["cp", "-a", "--reflink=auto", os.path.realpath(os.path.join(R, "template")), d], check=True)
        rig.options(d, True)
        rig.no_shake(d)
        rig.set_flashback(d, True)
        no_essential_update(d)
        gs_datapack(os.path.join(d, "saves", "world"))
        # the recorder hangs between the launcher and the SAM (chunks of both sites and the bay in the replay)
        steps = ["gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "weather clear",
                 f"time set {DAY}", "tp @s -1120 150 700 180 30", "hud:off", f"wait:{rig.SETTLE_TICKS}",
                 "function views:grad", "wait:800", "function views:sam", "wait:40", "function views:shahed",
                 "wait:blast", "function views:burst", "wait:300", "leave"]
        t = time.time()
        rc = rig.client(d, "commands", MAIN_JAR, 1200, {"incoming.commands": ";".join(steps), "incoming.frametimes": "true",
                                                        "lss.test.integratedServer": "true"}, done=rig.replay_written(d))
        shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logdir, "take.log"))
        if os.path.exists(os.path.join(d, "logs", "frametimes.txt")):
            shutil.copy2(os.path.join(d, "logs", "frametimes.txt"), os.path.join(logdir, "frametimes.txt"))
        log(f"take {time.time() - t:.0f} s, exit {rc}")
    text = open(os.path.join(logdir, "take.log"), errors="replace").read()
    marks = {k: int(v) for k, v in re.findall(r"VIEWS (\w+) (\d+)", text)}
    first = int(open(os.path.join(logdir, "frametimes.txt")).readline().split()[0])
    downs = re.findall(r"shot down by a SAM at .*", text)
    log(f"marks {marks}, first frame {first}; {downs}")
    shots = []
    for k, c in GS_CAMS.items():
        if not ONLY_SAM:
            shots += [(f"{k}-grad{s:+d}s", marks["grad"] - first + s * 20, c) for s in GRAD_AT]
        shots += [(f"{k}-sam+{round(s * 10):02d}ds", SAM_LAUNCH + round(s * 20), c) for s in SAM_AT]
    export(d, MAIN_JAR, film_plan(last_replay(d), d, shots, (-1100, 680), 200), logdir)


# --- clip 3, second take: launchers on the islet Artem showed (north-west of the town), camera behind it on the hill -----
ISLET_GRAD = (-1212, 28)  # open grass, ground ~67
ISLET_SAM = (-1196, 52)  # 28 m south-east of the Grad, ground ~64
ISLET_GRAD_TARGET = (-400, -300)  # 870 m east-north-east over the bay: the rockets fly away from the camera
ISLET_SHAHED_FROM, ISLET_SHAHED_AT = (300, -500), (-1196, 52)  # from the east-north-east, downed far out over the bay
GS2_CAMS = {
    # Artem's spot: the hill west of the islet, 16 m above the ground, launchers right of centre, the arc to the left
    "3d": ((-1298, 16, 7, 74), (-1100, 100, 10), 70),
    # closer and lower on the same slope: launchers larger
    "3e": ((-1280, 6, 30, 70), (-1100, 95, 0), 70),
}


def gs2():
    name = "views-gs2"
    d = os.path.join(R, "work", name)
    logdir = os.path.join(R, name)
    os.makedirs(logdir, exist_ok=True)
    global GRAD, GRAD_TARGET, SAM, SHAHED_FROM, SHAHED_AT
    GRAD, GRAD_TARGET, SAM, SHAHED_FROM, SHAHED_AT = ISLET_GRAD, ISLET_GRAD_TARGET, ISLET_SAM, ISLET_SHAHED_FROM, ISLET_SHAHED_AT
    if not glob.glob(os.path.join(d, "flashback", "replays", "*.zip")):
        shutil.rmtree(d, ignore_errors=True)
        subprocess.run(["cp", "-a", "--reflink=auto", os.path.realpath(os.path.join(R, "template")), d], check=True)
        rig.options(d, True)
        rig.no_shake(d)
        rig.set_flashback(d, True)
        no_essential_update(d)
        gs_datapack(os.path.join(d, "saves", "world"))
        steps = ["gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "weather clear",
                 f"time set {DAY}", "tp @s -1230 150 30 -90 30", "hud:off", f"wait:{rig.SETTLE_TICKS}",
                 "function views:grad", "wait:800", "function views:sam", "wait:40", "function views:shahed",
                 "wait:1400", "leave"]
        t = time.time()
        rc = rig.client(d, "commands", MAIN_JAR, 1200, {"incoming.commands": ";".join(steps), "incoming.frametimes": "true",
                                                        "lss.test.integratedServer": "true"}, done=rig.replay_written(d))
        shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logdir, "take.log"))
        if os.path.exists(os.path.join(d, "logs", "frametimes.txt")):
            shutil.copy2(os.path.join(d, "logs", "frametimes.txt"), os.path.join(logdir, "frametimes.txt"))
        log(f"take {time.time() - t:.0f} s, exit {rc}")
    lines = open(os.path.join(logdir, "take.log"), errors="replace").read().splitlines()
    marks = {}
    t_after = {}
    sam_t = None
    pending = None
    for ln in lines:
        m = re.search(r"VIEWS (\w+) (\d+)", ln)
        if m:
            marks[m.group(1)] = int(m.group(2))
            pending = m.group(1)
            continue
        m = re.search(r"SCENARIO t=(\d+) ", ln)
        if m:
            if pending:
                t_after[pending] = int(m.group(1))
                pending = None
            if sam_t is None and "sam(" in ln:
                sam_t = int(m.group(1))
    first = int(open(os.path.join(logdir, "frametimes.txt")).readline().split()[0])
    offset = marks["grad"] - first - t_after["grad"]
    downs = [ln[-120:] for ln in lines if "shot down by a SAM" in ln]
    log(f"marks {marks}, first {first}, offset {offset}, sam client t {sam_t}; {downs}")
    shots = []
    for k, c in GS2_CAMS.items():
        shots += [(f"{k}-grad{s:+d}s", marks["grad"] - first + s * 20, c) for s in GRAD_AT]
        if sam_t is not None:
            shots += [(f"{k}-sam+{round(s * 10):02d}ds", sam_t + offset + round(s * 20), c) for s in SAM_AT]
    export(d, MAIN_JAR, film_plan(last_replay(d), d, shots, (-1204, 40), 60), logdir)


if __name__ == "__main__":
    if sys.argv[1] != "inside":
        sys.exit(__doc__)
    for phase in sys.argv[2:]:
        log(f"phase {phase}")
        try:
            {"raid": raid, "land": land, "gs": gs, "gs2": gs2}[phase]()
        except Exception as e:  # one failed phase does not stop the others
            log(f"phase {phase} failed: {e!r}")
