#!/usr/bin/env python3
"""Mission fxgrid (not committed): Artem's three final clips on the final main, from his view picks (/home/artem/views/report.md).

Built on tools/raid_rig.py and tools/views.py (Project Zearth copy = the rig's template: the friends pack without Essential,
Voxy, LSS, Flashback; Photon, the pack Artem plays with). Each phase is a new take on the final jar, then a Flashback export
(replayscan film plan) at 1920x1080, 30 fps, with game sound and no HUD:
  raid : 150 strikes on the volcano town, camera 1a, one continuous shot from the first hits to the smoke over the town ~3 min in
  land : one Shahed-136 into the beachfront block, camera 2a: approach, flash, fireball, cloud, then the fire's smoke column
  gs   : a 40-rocket Grad salvo and a SAM launch from Artem's islet, camera 3d: the salvo, then the SAM's launch and climb

  python3 tools/fxfilm.py inside <phase>...   (inside one laptop_job --gpu --wait --full --acceptance)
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
import views  # noqa: E402

R = "/mnt/data/projects/incoming/mod/run/agents/smoke-rig"
OUT = R + "/fxfilm"
JAR = os.environ.get("FXFILM_FINAL_JAR", OUT + "/incoming-3.14.3-dev+2ed5fb58bb-scenario.jar")
DAY = 6000
SIZE = (1920, 1080)
BITRATE = 60_000_000

CAM_1A = ((-660, 60, 110, 64), (-1150, 90, 560), 60)
CAM_2A = ((-1180, 20, 640, 82), (-1080, 78, 540), 60)
CAM_3D = ((-1298, 16, 7, 74), (-1100, 100, 10), 70)
# the SAM on the islet's open crest beside the Grad: horizon toward the Shahed's approach 0.74 deg (the views site -1196 52 sits
# below a rise 10 m east-north-east: 2.9 deg, so a Shahed cruising at 120 m stayed hidden until 83 m; tools: /tmp/fxs/horizon.py)
SAM_SITE = (-1200, 25)


def log(m):
    rig.log(m)


def plan(replay, d, shots, center, size, warm=400):
    need = {"subject": 0, "near": 0, "keys": 0, "share": 0, "engine": 0, "loud": -1, "smother": -1}
    out = []
    for name, a, b, c in shots:
        out.append({"name": name, "a": a, "b": b, "warm": warm, "hold": 100, "time": DAY, "need": need,
                    "cameras": [views.cam(*c)], "subject": {"area": {"pos": [center[0], 64, center[1]], "size": size}, "size": 10}})
    return {"replay": replay, "out": os.path.join(d, "film"), "width": SIZE[0], "height": SIZE[1], "fps": rig.FPS,
            "bitrate": BITRATE, "tries": 1, "ready": 0, "distance": 12, "shots": out}


def fresh(name):
    d = os.path.join(R, "work", name)
    shutil.rmtree(d, ignore_errors=True)
    subprocess.run(["cp", "-a", "--reflink=auto", os.path.realpath(os.path.join(R, "template")), d], check=True)
    rig.options(d, True)
    rig.no_shake(d)
    rig.set_flashback(d, True)
    views.no_essential_update(d)
    logdir = os.path.join(OUT, name)
    os.makedirs(logdir, exist_ok=True)
    return d, logdir


def take(d, logdir, steps):
    t = time.time()
    rc = rig.client(d, "commands", JAR, 1500, {"incoming.commands": steps, "incoming.frametimes": "true",
                                               "lss.test.integratedServer": "true"}, done=rig.replay_written(d))
    shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logdir, "take.log"))
    if os.path.exists(os.path.join(d, "logs", "frametimes.txt")):
        shutil.copy2(os.path.join(d, "logs", "frametimes.txt"), os.path.join(logdir, "frametimes.txt"))
    log(f"take {time.time() - t:.0f} s, exit {rc}")


def export(d, p, logdir, shaders=True, jar=None, props=None):
    views.no_essential_update(d)
    scan = max(glob.glob(os.path.join(rig.TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime)
    shutil.copy2(scan, os.path.join(d, "mods"))
    shutil.rmtree(os.path.join(d, "film"), ignore_errors=True)
    pf = os.path.join(logdir, "plan.json")
    json.dump(p, open(pf, "w"), indent=1)
    rig.options(d, shaders)
    rig.set_flashback(d, False)
    rig.no_shake(d)
    t = time.time()
    rc = rig.client(d, None, jar or JAR, 7200, {"replayscan.film": pf, **(props or {})}, done="Film: done,")
    log(f"export {time.time() - t:.0f} s, exit {rc}")
    shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logdir, "film.log"))
    for f in glob.glob(os.path.join(d, "mods", "replayscan-*.jar")):
        os.remove(f)
    clips = []
    for s in p["shots"]:
        v = sorted(glob.glob(os.path.join(d, "film", s["name"], "*", "video.mkv")))
        if not v:
            log(f"no export for {s['name']}")
            continue
        mp4 = os.path.join(logdir, s["name"] + ".mp4")
        # Flashback's float loopback has no output limiter: limit the export's peaks as rigs.md prescribes (clip_check: < -0.5 dBFS)
        # the export's first frame is half written (clip_check: torn): dropped with its 1/30 s of sound
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-i", v[0], "-vf", "trim=start_frame=1,setpts=PTS-STARTPTS", "-c:v", "libx264",
                        "-preset", "slow", "-crf", "16", "-pix_fmt", "yuv420p", "-af",
                        "atrim=start=0.0333333,asetpts=PTS-STARTPTS,alimiter=limit=0.84:level=false:attack=1:release=50:asc=true",
                        "-c:a", "aac", "-b:a", "256k", "-movflags", "+faststart", mp4], check=True)
        clips.append(mp4)
    return clips


def raid():
    rig.SCENE = None
    d, logdir = fresh("F-raid")
    rig.datapack(os.path.join(d, "saves", "world"))
    take(d, logdir, rig.take_commands(DAY))
    start, hits = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    log(f"raid start at replay tick {start}; orders accepted {hits}")
    # from the first hits (the first flights take ~25 s) to the smoke hanging over the town 3 min after the first launch (Photon
    # tints the near water and town magenta from ~181 s: its own redstone light, not a strike's)
    shots = [("F1-raid-1a", start + 20 * 20, start + 180 * 20, CAM_1A)]
    export(d, plan(views.last_replay(d), d, shots, (-1050, 450), 360), logdir)


def land():
    rig.SCENE = rig.SCENES["close-land"]
    try:
        d, logdir = fresh("F-land")
        rig.datapack(os.path.join(d, "saves", "world"))
        take(d, logdir, rig.take_commands(DAY))
        start, hits = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    finally:
        rig.SCENE = None
    log(f"land start at replay tick {start}; orders accepted {hits}")
    # the hit comes ~15 s after the launch: from its approach to the fire's smoke column a minute on
    shots = [("F2-shahed-2a", start + 9 * 20, start + 85 * 20, CAM_2A)]
    export(d, plan(views.last_replay(d), d, shots, (-1080, 540), 40), logdir)


def gs():
    views.GRAD, views.GRAD_TARGET, views.SAM = views.ISLET_GRAD, views.ISLET_GRAD_TARGET, SAM_SITE
    views.SHAHED_FROM, views.SHAHED_AT = views.ISLET_SHAHED_FROM, views.ISLET_SHAHED_AT
    d, logdir = fresh(os.environ.get("FXFILM_GS", "F-gs"))
    views.gs_datapack(os.path.join(d, "saves", "world"))
    steps = ["gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "weather clear",
             f"time set {DAY}", "tp @s -1230 150 30 -90 30", "hud:off", f"wait:{rig.SETTLE_TICKS}",
             "function views:grad", "wait:800", "function views:sam", "wait:40", "function views:shahed",
             "wait:1400", "leave"]
    take(d, logdir, ";".join(steps))
    lines = open(os.path.join(logdir, "take.log"), errors="replace").read().splitlines()
    marks, t_after, sam_t, pending = {}, {}, None, None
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
    for f in sorted(glob.glob(os.path.join(d, "logs", "debug*.log"))):
        downs += [ln.strip()[-160:] for ln in open(f, errors="replace") if "SAM -1196" in ln or "Interceptor from SAM" in ln]
    log(f"marks {marks}, first {first}, offset {offset}, sam client t {sam_t}; {downs}")
    g = marks["grad"] - first
    shots = [("F3a-grad-3d", g - 2 * 20, g + 24 * 20, CAM_3D)]
    if sam_t is not None:
        s = sam_t + offset
        shots.append(("F3b-sam-3d", s - 3 * 20, s + 12 * 20, CAM_3D))
    clips = export(d, plan(views.last_replay(d), d, shots, (-1204, 40), 60), logdir)
    if len(clips) == 2:
        lst = os.path.join(logdir, "concat.txt")
        open(lst, "w").write("".join(f"file '{c}'\n" for c in clips))
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", lst, "-c", "copy",
                        os.path.join(logdir, "F3-grad-sam-3d.mp4")], check=True)


def probe_raid():
    """the raid clip's magenta ground (clip 161-183 s, replay ticks 6563-7003) and its smoke's hard edges (158 s, 180 s):
    the same window again with Photon, then without shaders"""
    d = os.path.join(R, "work", "F-raid")
    logdir = os.path.join(OUT, "F-raid")
    start, _ = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    for shaders in (True, False):
        pd = os.path.join(OUT, "probe-raid-" + ("photon" if shaders else "vanilla"))
        os.makedirs(pd, exist_ok=True)
        shots = [("P1-raid-" + ("photon" if shaders else "vanilla"), start + 170 * 20, start + 205 * 20, CAM_1A)]
        export(d, plan(views.last_replay(d), d, shots, (-1050, 450), 360), pd, shaders)


def probe_raid_bounds():
    """the final raid clip's rectangular blocks and flat dark disc (clip 135-156 s, launch + 155-176 s): the same window from the same
    replay with the carve walk bounds x4 (all, reads alone, enveloped alone), and with every volume in the per-pixel ray (no grid)"""
    d = os.path.join(R, "work", "F-raid")
    logdir = os.path.join(OUT, "F-raid")
    start, _ = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    final = os.environ["FXFILM_FINAL_JAR"]
    variants = [("main", final, {}), ("ray", final, {"INCOMING_DIAG_NEAR": "64"})] + [
        (v, os.path.join(OUT, "rjars", f"incoming-raid-{v}-scenario.jar"), {}) for v in ("b4", "r4", "e4")]
    for tag, jar, env in variants:
        pd = os.path.join(OUT, "probe-raidb-" + tag)
        os.makedirs(pd, exist_ok=True)
        saved = {k: os.environ.get(k) for k in env}
        os.environ.update(env)
        try:
            shots = [("P1-raidb-" + tag, start + 150 * 20, start + 176 * 20, CAM_1A)]
            # live from the raid's start (the clip's own warm-up start): the window holds every earlier strike's smoke
            export(d, plan(views.last_replay(d), d, shots, (-1050, 450), 360, 150 * 20 + 400), pd, True, jar)
        finally:
            for k, v in saved.items():
                if v is None:
                    os.environ.pop(k, None)
                else:
                    os.environ[k] = v


def probe_fix():
    """the jar in FXFILM_JAR (a client look fix) on the same replays: the raid window of probe-raid-bounds, live from the raid's
    start, and the Shahed-136 building clip whole; out to OUT/probe-fix-<FXFILM_TAG>"""
    jar = os.environ["FXFILM_JAR"]
    tag = os.environ.get("FXFILM_TAG", "probe")
    pd = os.path.join(OUT, "probe-fix-" + tag)
    os.makedirs(pd, exist_ok=True)
    d = os.path.join(R, "work", "F-raid")
    logdir = os.path.join(OUT, "F-raid")
    start, _ = rig.take_facts(os.path.join(logdir, "take.log"), os.path.join(logdir, "frametimes.txt"))
    shots = [("P1-raidfix-" + tag, start + 150 * 20, start + 176 * 20, CAM_1A)]
    export(d, plan(views.last_replay(d), d, shots, (-1050, 450), 360, 150 * 20 + 400), pd, True, jar)
    if os.environ.get("FXFILM_RAID_ONLY"):
        return
    p = json.load(open(os.path.join(OUT, "F-land", "plan.json")))
    for s in p["shots"]:
        s["name"] = s["name"].replace("F2", "P2") + "-" + tag
    export(os.path.join(R, "work", "F-land"), p, pd, True, jar)


def probe_gs():
    """the Grad take's salvo and SAM shots again with the jar in FXFILM_JAR (a look change on the client: same replay)"""
    jar = os.environ["FXFILM_JAR"]
    tag = os.environ.get("FXFILM_TAG", "probe")
    d = os.path.join(R, "work", "F-gs")
    p = json.load(open(os.path.join(OUT, "F-gs", "plan.json")))
    for s in p["shots"]:
        s["name"] = s["name"].replace("F3", "P3") + "-" + tag
    pd = os.path.join(OUT, "probe-gs-" + tag)
    os.makedirs(pd, exist_ok=True)
    props = dict(kv.split("=", 1) for kv in os.environ.get("FXFILM_PROPS", "").split(",") if kv)
    export(d, p, pd, True, jar, props)


def probe_close():
    """the young Shahed-136 cap at a close pixel footprint: the F-land replay from camera 2a zoomed to fov 32 (the cap's screen
    size from ~77 m, the binocular case; froxel depth slices stay those of 143 m, the harsher case), the first 30 s after the
    approach; jar FXFILM_JAR, out to OUT/probe-close-<FXFILM_TAG>"""
    jar = os.environ["FXFILM_JAR"]
    tag = os.environ.get("FXFILM_TAG", "probe")
    pd = os.path.join(OUT, "probe-close-" + tag)
    os.makedirs(pd, exist_ok=True)
    p = json.load(open(os.path.join(OUT, "F-land", "plan.json")))
    for s in p["shots"]:
        s["name"] = s["name"].replace("F2", "P4") + "-zoom-" + tag
        s["b"] = s["a"] + 30 * 20
        for c in s["cameras"]:
            c["fov"] = 32
    export(os.path.join(R, "work", "F-land"), p, pd, True, jar)


if __name__ == "__main__":
    if sys.argv[1] != "inside":
        sys.exit(__doc__)
    for phase in sys.argv[2:]:
        log(f"phase {phase}")
        try:
            {"raid": raid, "land": land, "gs": gs, "probe-raid": probe_raid, "probe-gs": probe_gs, "probe-raid-bounds": probe_raid_bounds, "probe-fix": probe_fix, "probe-close": probe_close}[phase]()
        except Exception as e:  # one failed phase does not stop the others
            log(f"phase {phase} failed: {e!r}")
