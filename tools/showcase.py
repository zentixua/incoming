#!/usr/bin/env python3
"""Weapon showcases: one clip per weapon, launch to last dust, plus the 150-strike raid, for final look acceptance.

Each showcase is a real strike in the raid rig's town (tools/raid_rig.py: the Project Zearth copy with the whole pack,
Voxy and LOD Server Support): the launcher set up where the order puts it (`/incoming salvo … from`), a Flashback take
of the strike, and two cameras from the replay: one at the launcher from 2 s before the launch, one at the target from
before the hit to the end of the dust; the clip is the two cut together (SAM and B-2: the target camera alone). The raid
is raid_rig's own run (day from the side, day from the street, its busiest minute at dusk). Camera shake stays as the
player has it. Day by default; `--dusk` also exports every showcase at dusk (the raid always has its dusk take).

  tools/showcase.py plan [names]                        ← dry run: datapack, take steps, film plan, stills, legend, jobs
  tools/showcase.py run --root R --out OUT <jar|scenario jar|git ref> [names] [--shaders [--shaderpack Photon]] [--dusk]
  tools/showcase.py run … --look                        ← camera check: 4 s at the launch and at the hit, a still of each

`R` is raid_rig's root (its `prepare` made R/template once). `run` starts one GPU job per showcase
(tools/laptop_job.sh --gpu --wait --full --acceptance: waits for Artem's game) and goes on past a failed one. OUT gets
<name>.mp4 (1280x720, 30 fps, H.264 CRF 16, sound through the live-play limiter), <name>-dusk.mp4 with --dusk,
frames/<name>-<event><±s>.jpg at fixed seconds from the launch and the hit (the same moments in every variant),
legend.txt (one plain Russian line per clip), check.jsonl (tools/clip_check.py) and logs/<name>/ (take and film logs,
plan, summary). Names: shahed, lancet, grad, missile, b2, sam, raid (default all).

The hit is the first server explosion after the launch (`wait:blast` of the commands scenario; SAM: the interceptor's
burst), logged with its game time by the take's datapack; the ground height of each site is read in the take by a
marker on the heightmap. Cameras: the raid rig's proven spots first (the beach launch site from over the water, the
beachfront block from 100 m south-west), then tripods around the site scored on that event's visibility by replayscan.
"""
import argparse
import glob
import json
import os
import re
import shutil
import subprocess
import sys
import time
from dataclasses import dataclass, field

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import raid_rig as rig  # noqa: E402

TOOLS = rig.TOOLS
TOWN = "volcano"
GROUND = rig.TOWNS[TOWN]["ground"]
DAY, DUSK = rig.DAY, rig.DUSK
SIZE, FPS, CRF = rig.SIZE, rig.FPS, rig.CRF
SETTLE_TICKS = rig.SETTLE_TICKS  # Voxy, LSS and chunks around the target before the strike
TRIM_S = 2  # an export's first seconds settle (rc-video): every shot starts this much earlier and the clip drops them
PRE_S = 2  # the launch shot starts this long before the launch
RECORDER_Y = 150  # the recording player hangs above the site: chunks load by column, the take is never filmed

# Sites (x, z) from raid_rig's close-up scenes, checked in their frames: the open sand at the west end of the beach with
# its camera 40 m east over the water, and the low beachfront block with its camera 140 m south-west.
BEACH = (-1150, 700)
BEACH_CAM = {"kind": "fixed", "eye": (-1110, 700), "rise": [4], "aim": (-1150, 72, 700), "fov": 70}
BLOCK = (-1080, 540)
BLOCK_CAM = {"kind": "fixed", "eye": (-1180, 640), "rise": [20], "aim": (-1080, 78, 540), "fov": 60}
# The route's turn point north-east of the town: guided weapons leave the beach, fly out and come back over the town
# (flight 1.7 km: ~40 s Shahed-136, ~55 s Lancet before its orbit, ~20 s cruise missile at game speeds)
TURN = (-400, 150)
# Grad: a ballistic salvo (no waypoints) from 1 km north-east of the block, inside the raid's launch sector
GRAD_SITE = (-380, -160)
# SAM: beside the beach between the block and its camera; the Shahed-136 comes from 1400 m north through it (the
# sandbox `sam` scene's geometry) and is shot down before it
SAM = (-1130, 600)
# B-2: approaches from the north-east, the raid's launch sector, over the town to the block
B2_FROM = (BLOCK[0] + 700, BLOCK[1] - 700)


@dataclass
class Showcase:
    name: str
    legend: str  # one plain Russian line: what the clip shows
    strike: list  # commands of the launch tick (the order sets up its launcher)
    target: tuple  # (x, z) of the hit, the target camera's site
    launcher: tuple = None  # (x, z) of the launcher: the launch shot; None: the target camera alone
    setup: list = field(default_factory=list)  # commands before the launch (SAM placement)
    launch_s: float = 8  # launch shot length after the launch
    approach_s: float = 12  # the target shot starts this long before the hit
    tail_s: float = 150  # and ends this long after it: the visible dust's life
    away_s: float = None  # the recorder moves from the launcher to the target this long after the launch
    hit_event: bool = True  # the hit is a ground impact at `target` (False: the burst in the air, SAM)
    aim_up: float = 0  # the target camera aims this high above the target (SAM: the sky its missile climbs into)
    comes_from: tuple = None  # (x, z) the weapon arrives from when there is no launch shot (B-2's side, the SAM's target)
    est_flight_s: float = 30  # dry run only: launch to hit
    stills_launch: tuple = (0.5, 2, 5)
    stills_hit: tuple = (-3, 0.2, 1, 3, 10, 30, 60, 120)


def salvo(weapon, count, spread, at, frm, via=()):
    cmd = f"incoming salvo {weapon} {count} {spread} at {at[0]} {at[1]} from {frm[0]} {frm[1]}"
    return cmd + "".join(f" via {x} {z}" for x, z in via)


SHOWCASES = {s.name: s for s in [
    Showcase("shahed", "«Шахед-136» стартует с катапульты на пляже, уходит на маршрут, возвращается над городом и бьёт в дом "
             "у пляжа; огонь, дым и пыль до их конца.",
             [salvo("shahed", 1, 0, BLOCK, BEACH, [TURN])], BLOCK, BEACH, launch_s=10, approach_s=15, tail_s=150, est_flight_s=45),
    Showcase("lancet", "«Ланцет» уходит с катапульты на пляже, кружит над домом у пляжа и пикирует в него; дым и пыль до их "
             "конца.",
             [salvo("lancet", 1, 0, BLOCK, BEACH, [TURN])], BLOCK, BEACH, launch_s=8, approach_s=35, tail_s=120, est_flight_s=80),
    Showcase("grad", "Залп «Града», 12 ракет: пуск с позиции в километре от города и разрывы вокруг дома у пляжа; пыль и дым "
             "до их конца.",
             [salvo("grad", 12, 20, BLOCK, GRAD_SITE)], BLOCK, GRAD_SITE, launch_s=4, approach_s=4, away_s=3, tail_s=180,
             est_flight_s=12),
    Showcase("missile", "Крылатая ракета стартует с пусковой на пляже, уходит на маршрут, низко возвращается над городом и бьёт "
             "в дом у пляжа; огонь, дым и пыль до их конца.",
             [salvo("missile", 1, 0, BLOCK, BEACH, [TURN])], BLOCK, BEACH, launch_s=6, approach_s=8, tail_s=180, est_flight_s=22),
    Showcase("b2", "B-2 проходит над городом, бетонобойная бомба падает на дом у пляжа и рвётся в земле; выброс и пыль до их "
             "конца.",
             [salvo("bunker", 1, 0, BLOCK, B2_FROM)], BLOCK, None, comes_from=B2_FROM, approach_s=25, tail_s=240,
             est_flight_s=50),
    Showcase("sam", "ЗРК у пляжа: «Шахед-136» летит с севера, зенитная ракета уходит вертикально и сбивает его в воздухе; "
             "облако разрыва до его конца.",
             [salvo("shahed", 1, 0, (SAM[0], SAM[1] + 250), (SAM[0], SAM[1] - 1400))], SAM, None,
             setup=[f"execute positioned {SAM[0]} 0 {SAM[1]} positioned over motion_blocking_no_leaves run setblock ~ ~ ~ "
                    "incoming:sam{ready:4}"],
             comes_from=(SAM[0], SAM[1] - 1400), approach_s=20, tail_s=90, hit_event=False, aim_up=60, est_flight_s=35, stills_hit=(-10, -3, 0.2, 1, 3, 10, 30, 60)),
]}
RAID = "raid"
NAMES = list(SHOWCASES) + [RAID]
# raid_rig's raid shots (view angle-2, Artem's pick): its clip → our clip, legend, stills (s into the clip)
RAID_VIEW = "angle-2"
RAID_CLIPS = [
    ("day-" + RAID_VIEW, "raid-day", "Налёт: 150 ударов (96 «Шахедов-136», 42 ракеты «Града», 12 крылатых ракет) по городу у "
     "вулкана, вид сбоку с высоты, день, три минуты налёта и его пыли.", (10, 30, 60, 90, 120, 170)),
    ("day-street", "raid-street", "Тот же налёт с улицы внутри города, день.", (10, 30, 60, 90, 120, 170)),
    ("dusk-" + RAID_VIEW, "raid-dusk", "Самая плотная минута того же налёта на закате, вид сбоку.", (5, 20, 40, 55)),
]


def log(msg):
    rig.log(msg)


# ------------------------------------------------------------------ take

def datapack(world, s):
    """showcase datapack: `probe_<site>` logs the site's ground height (a marker on the heightmap), `setup` places what
    the strike needs, `start` logs the game time and gives the order, `hit` logs the game time of the first blast."""
    root = os.path.join(world, "datapacks", "showcase")
    shutil.rmtree(root, ignore_errors=True)
    fn = os.path.join(root, "data", "showcase", "function")
    os.makedirs(fn)
    with open(os.path.join(root, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"pack_format": 48, "description": "Incoming showcase strike"}}, f)
    files = {"setup": list(s.setup) or ["say showcase: no setup"],
             "start": ["scoreboard objectives add showcase dummy",
                       "execute store result score #start showcase run time query gametime",
                       'tellraw @a ["SHOWCASE start ",{"score":{"name":"#start","objective":"showcase"}}]', *s.strike],
             "hit": ["execute store result score #hit showcase run time query gametime",
                     'tellraw @a ["SHOWCASE hit ",{"score":{"name":"#hit","objective":"showcase"}}]']}
    for site, (x, z) in sites(s).items():
        files["probe_" + site] = [
            "scoreboard objectives add showcase dummy",
            f"execute positioned {x} 0 {z} positioned over motion_blocking_no_leaves run summon marker ~ ~ ~ {{Tags:[\"showcase\"]}}",
            "execute store result score #y showcase run data get entity @e[type=marker,tag=showcase,limit=1] Pos[1]",
            f'tellraw @a ["SHOWCASE ground {site} ",{{"score":{{"name":"#y","objective":"showcase"}}}}]',
            "kill @e[type=marker,tag=showcase]"]
    for name, lines in files.items():
        with open(os.path.join(fn, name + ".mcfunction"), "w") as f:
            f.write("\n".join(lines) + "\n")
    return files


def sites(s):
    out = {"target": s.target}
    if s.launcher:
        out["launcher"] = s.launcher
    return out


def far_apart(s):
    """The launcher beyond the recorder's reach from the target (render distance 12: 192 blocks): the recorder stands at
    each in turn; otherwise it hangs between them and holds both."""
    return s.launcher is not None and dist(s.launcher, s.target) > 2 * 150


def dist(a, b):
    return ((a[0] - b[0]) ** 2 + (a[1] - b[1]) ** 2) ** 0.5


def take_commands(s, day=DAY):
    """Steps of the `commands` scenario: settle at the target (its chunks enter the replay), stand at the launcher, launch,
    come back to the target, wait for the hit, record the dust's life, leave."""
    def at(p):
        return f"tp @s {p[0]} {RECORDER_Y} {p[1]} 180 30"
    t = s.target
    home = t if not s.launcher or far_apart(s) else ((t[0] + s.launcher[0]) // 2, (t[1] + s.launcher[1]) // 2)
    steps = ["gamemode spectator", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "weather clear",
             f"time set {day}", at(home), "hud:off", f"wait:{SETTLE_TICKS}", "function showcase:probe_target"]
    if s.launcher and far_apart(s):
        steps += [at(s.launcher), "wait:600"]
    if s.launcher:
        steps += ["function showcase:probe_launcher"]
    steps += ["function showcase:setup", "wait:40", "function showcase:start"]
    if s.launcher and far_apart(s):
        steps += [f"wait:{round((s.away_s if s.away_s is not None else s.launch_s) * 20)}", at(home)]
    steps += ["wait:blast", "function showcase:hit", f"wait:{round(s.tail_s * 20) + 200}", "leave"]
    return steps


def take_facts(text, first_tick):
    """Replay ticks of the launch and the hit and each site's ground height from the take log; `first_tick` is the game
    time of the take's first frame (Flashback starts recording there)."""
    def one(pattern):
        m = re.search(pattern, text)
        return int(m.group(1)) if m else None
    start, hit = one(r"SHOWCASE start (\d+)"), one(r"SHOWCASE hit (\d+)")
    ground = {m.group(1): int(m.group(2)) for m in re.finditer(r"SHOWCASE ground (\w+) (-?\d+)", text)}
    return {"launch": None if start is None else start - first_tick, "hit": None if hit is None else hit - first_tick, "ground": ground}


# ------------------------------------------------------------------ film plan

def cameras(s, part, ground):
    """Ordered cameras of a part: the rig's proven spot, then tripods around the site scored on the event."""
    out = []
    if part == "launch":
        site, size = s.launcher, 12
        if s.launcher == BEACH:
            out.append(fixed(BEACH_CAM))
        heading = unit(s.launcher, s.target)
        dists, elev, share = [35, 50, 70], [5, 12], 0.3
    else:
        site, size = s.target, 30 if s.hit_event else 60
        if s.target in (BLOCK, SAM):
            cam = dict(BLOCK_CAM)
            if s.aim_up:
                cam["aim"] = (s.target[0], ground.get("target", GROUND) + s.aim_up, s.target[1] - 120)
            out.append(fixed(cam))
        heading = unit(s.launcher or s.comes_from or s.target, s.target)
        dists, elev, share = [90, 130, 180], [8, 16], 0.35
    y = ground.get("launcher" if part == "launch" else "target", GROUND)
    out.append({"kind": "tripod", "around": [site[0] + 0.5, y + 1, site[1] + 0.5], "heading": list(heading), "dist": dists,
                "elev": elev, "az_step": 45, "size": size, "share": share})
    return out


def fixed(c):
    (x, z), (ax, ay, az) = c["eye"], c["aim"]
    return {"kind": "fixed", "eye": [x + 0.5, GROUND, z + 0.5], "aim": [ax, ay, az], "fov": c["fov"], "rise": list(c["rise"])}


def unit(a, b):
    d = dist(a, b)
    return (0.0, 1.0) if d < 1 else (round((b[0] - a[0]) / d, 4), round((b[1] - a[1]) / d, 4))


def parts(s, facts, look=False):
    """Shots of the clip in replay ticks: (part, a, b, event tick, event pos) with the export's settling seconds in front;
    the launch shot ends before the target shot begins. `look`: 4 s around each event."""
    launch, hit = facts["launch"], facts["hit"]
    g = facts["ground"]
    hit_pos = [s.target[0] + 0.5, g.get("target", GROUND) + 1, s.target[1] + 0.5]
    out = []
    hit_a = hit - round(s.approach_s * 20)
    if look:
        hit_a = hit - 40
    if s.launcher:
        la = launch - PRE_S * 20
        lb = launch + round(s.launch_s * 20)
        if look:
            lb = launch + 40
        lb = min(lb, hit_a)
        if lb - la >= 60:  # at least 3 s of launch, else the target camera alone tells it
            out.append(("launch", la - TRIM_S * 20, lb, launch, [s.launcher[0] + 0.5, g.get("launcher", GROUND) + 1, s.launcher[1] + 0.5]))
    hb = hit + (40 if look else round(s.tail_s * 20))
    out.append(("hit", hit_a - TRIM_S * 20, hb, hit, hit_pos))
    return out


def film_plan(s, replay, out_dir, facts, times=(DAY,), look=False):
    shots = []
    for day in times:
        for part, a, b, t, pos in parts(s, facts, look):
            event = part == "launch" or s.hit_event
            shots.append({"name": shot_name(s.name, part, day), "a": a, "b": b, "warm": 400, "hold": 100, "time": day,
                          "need": {"subject": 0, "near": 0, "keys": 1 if event else 0, "share": 0, "engine": 0, "loud": -1,
                                   "smother": -1},
                          "cameras": cameras(s, part, facts["ground"]),
                          "subject": {"keys": [{"t": t, "pos": pos, "size": 30 if part == "hit" else 12}] if event else [],
                                      "area": {"pos": pos, "size": 60}, "size": 10}})
    return {"replay": replay, "out": out_dir, "width": SIZE[0], "height": SIZE[1], "fps": FPS, "bitrate": rig.BITRATE,
            "tries": 3, "ready": 0, "distance": 12, "shots": shots}


def shot_name(name, part, day):
    return f"{name}-{part}" + ("-dusk" if day == DUSK else "")


def clip_name(name, day):
    return name + ("-dusk" if day == DUSK else "")


def stills(s, facts, look=False):
    """(file stem, second in the clip) at fixed seconds from the launch and the hit, inside the clip."""
    ps = parts(s, facts, look)
    lengths = [(b - a) / 20 - TRIM_S for _, a, b, _, _ in ps]
    out = []
    offset = 0.0
    for (part, a, b, t, _), length in zip(ps, lengths):
        event_at = offset + (t - a) / 20 - TRIM_S  # the event's second in the clip
        marks = (2,) if look else (s.stills_launch if part == "launch" else s.stills_hit)
        for sec in marks:
            at = event_at + sec if not look else offset + sec
            if offset <= at < offset + length:
                label = f"{part}{sec:+g}s" if not look else f"{part}-look"
                out.append((f"{s.name}-{label}", round(at, 2)))
        offset += length
    return out


# ------------------------------------------------------------------ clip

def compose(videos, out):
    """Cut the shots together: each export without its settling seconds, the sound through the live-play limiter (rigs.md:
    an export has none)."""
    cmd = ["ffmpeg", "-v", "error", "-y"]
    for v in videos:
        cmd += ["-i", v]
    chains = []
    for i in range(len(videos)):
        chains.append(f"[{i}:v]trim=start={TRIM_S},setpts=PTS-STARTPTS[v{i}]")
        chains.append(f"[{i}:a]atrim=start={TRIM_S},asetpts=PTS-STARTPTS[a{i}]")
    cat = "".join(f"[v{i}][a{i}]" for i in range(len(videos)))
    chains.append(f"{cat}concat=n={len(videos)}:v=1:a=1[v][ac]")
    chains.append("[ac]alimiter=limit=0.84:level=false:attack=1:release=50:asc=true[a]")
    cmd += ["-filter_complex", ";".join(chains), "-map", "[v]", "-map", "[a]", "-r", str(FPS), "-c:v", "libx264", "-preset", "slow",
            "-crf", str(CRF), "-pix_fmt", "yuv420p", "-c:a", "aac", "-b:a", "192k", "-movflags", "+faststart", out]
    return cmd


def still_cmd(video, sec, out):
    return ["ffmpeg", "-v", "error", "-y", "-ss", f"{sec:.2f}", "-i", video, "-frames:v", "1", "-q:v", "2", out]


def write_legend(out, lines):
    """legend.txt: `<clip> — <line>`, one per clip, kept across runs into the same OUT (later runs replace their lines)."""
    p = os.path.join(out, "legend.txt")
    have = {}
    if os.path.exists(p):
        for line in open(p, encoding="utf-8"):
            if " — " in line:
                k, v = line.rstrip("\n").split(" — ", 1)
                have[k] = v
    have.update(lines)
    with open(p, "w", encoding="utf-8") as f:
        for k in sorted(have):
            f.write(f"{k} — {have[k]}\n")


def legend_line(s, day):
    return s.legend if day == DAY else s.legend.rstrip(".") + "; на закате."


# ------------------------------------------------------------------ steps

def job_cmd(a, name):
    cmd = [sys.executable, os.path.abspath(__file__), "inside-run", "--root", a.root, "--out", a.out, a.jar, name]
    cmd += (["--shaders"] if a.shaders else []) + (["--shaderpack", a.shaderpack] if a.shaderpack else [])
    cmd += (["--dusk"] if a.dusk else []) + (["--look"] if a.look else []) + (["--reuse"] if a.reuse else [])
    return [os.path.join(TOOLS, "laptop_job.sh"), "--gpu", "--wait", "--full", "--acceptance", f"showcase-{name}", "--", *cmd]


def run(a):
    if not os.path.isdir(os.path.join(a.root, "template")):
        sys.exit(f"{a.root}/template is missing: tools/raid_rig.py prepare --root {a.root} --world <Project Zearth world>")
    os.makedirs(a.out, exist_ok=True)
    codes = {}
    for name in a.names or NAMES:
        log(f"showcase {name}")
        codes[name] = subprocess.run(job_cmd(a, name)).returncode
    log("exit codes " + json.dumps(codes))
    sys.exit(1 if any(codes.values()) else 0)


def inside_run(a):
    if a.names[0] == RAID:
        return inside_raid(a)
    s = SHOWCASES[a.names[0]]
    t0 = time.time()
    logs = os.path.join(a.out, "logs", s.name)
    d = os.path.join(a.root, "work", "showcase-" + s.name)
    os.makedirs(logs, exist_ok=True)
    jar = rig.scenario_jar(a.root, a.jar)
    ft = os.path.join(logs, "frametimes.txt")
    if not a.reuse:
        if os.path.exists(d):
            shutil.rmtree(d)  # this tool's own work copy
        os.makedirs(os.path.dirname(d), exist_ok=True)
        subprocess.run(["cp", "-a", "--reflink=auto", os.path.realpath(os.path.join(a.root, "template")), d], check=True)
        if os.path.islink(d) or os.path.realpath(d) == os.path.realpath(os.path.join(a.root, "template")):
            sys.exit(f"{d} is the template, not a copy")
        rig.options(d, a.shaders, a.shaderpack)
        rig.set_flashback(d, True)
        datapack(os.path.join(d, "saves", "world"), s)
        log(f"take {s.name}")
        rc = rig.client(d, "commands", jar, 1200, {"incoming.commands": ";".join(take_commands(s)), "incoming.frametimes": "true",
                                                    "lss.test.integratedServer": "true"}, done=rig.replay_written(d))
        shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logs, "take.log"))
        if os.path.exists(os.path.join(d, "logs", "frametimes.txt")):
            shutil.copy2(os.path.join(d, "logs", "frametimes.txt"), ft)
        if rc != 0:
            sys.exit(f"take failed (client exit {rc}): {logs}/take.log")
    replays = sorted(glob.glob(os.path.join(d, "flashback", "replays", "*.zip")), key=os.path.getmtime)
    if not replays or not os.path.exists(ft):
        sys.exit(f"no replay or frame times in {d}: {logs}/take.log")
    first = int(open(ft).readline().split()[0])
    facts = take_facts(open(os.path.join(logs, "take.log"), errors="replace").read(), first)
    if facts["launch"] is None or facts["hit"] is None:
        sys.exit(f"no SHOWCASE start/hit line (no explosion within 180 s of the launch?): {logs}/take.log")
    log(f"launch at replay tick {facts['launch']}, hit {(facts['hit'] - facts['launch']) / 20:.1f} s later, ground {facts['ground']}")
    times = (DAY, DUSK) if a.dusk else (DAY,)
    plan_file = os.path.join(logs, "plan.json")
    film = os.path.join(d, "film")
    shutil.rmtree(film, ignore_errors=True)
    json.dump(film_plan(s, replays[-1], film, facts, times, a.look), open(plan_file, "w"), indent=1)
    rc = export(d, jar, plan_file, logs)
    best = json.load(open(os.path.join(film, "best.json"))) if os.path.exists(os.path.join(film, "best.json")) else {}
    clips, legend, frames = [], {}, os.path.join(a.out, "frames")
    os.makedirs(frames, exist_ok=True)
    for day in times:
        videos = []
        for part, *_ in parts(s, facts, a.look):
            b = best.get(shot_name(s.name, part, day), {})
            v = os.path.join(b.get("dir", ""), "video.mkv")
            if not b.get("dir") or not os.path.exists(v):
                log(f"no export for {shot_name(s.name, part, day)}: {b.get('why', 'not filmed')}")
                videos = []
                break
            if not b.get("pass"):
                log(f"{shot_name(s.name, part, day)}: best camera failed its check ({b.get('why')}), used as is")
            videos.append(v)
        if not videos:
            continue
        clip = os.path.join(a.out, clip_name(s.name, day) + (".look" if a.look else "") + ".mp4")
        subprocess.run(compose(videos, clip), check=True)
        clips.append(clip)
        legend[os.path.basename(clip)] = legend_line(s, day)
        for stem, sec in stills(s, facts, a.look):
            subprocess.run(still_cmd(clip, sec, os.path.join(frames, clip_name(stem, day) + ".jpg")), check=True)
    finish(a, s.name, clips, legend, {"facts": facts, "film_exit": rc, "best": best, "total_s": round(time.time() - t0)})


def export(d, jar, plan_file, logs):
    scan = max(glob.glob(os.path.join(TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime, default=None)
    if scan is None:
        subprocess.run([os.path.join(rig.paths.MOD, "gradlew"), "-p", os.path.join(TOOLS, "replayscan"), "build", "-q", "--console=plain"],
                       check=True, env=rig.java_env())
        scan = max(glob.glob(os.path.join(TOOLS, "replayscan", "build", "libs", "replayscan-*.jar")), key=os.path.getmtime)
    shutil.copy2(scan, os.path.join(d, "mods"))
    rig.set_flashback(d, False)
    log("export")
    rc = rig.client(d, None, jar, 3600, {"replayscan.film": plan_file}, done="Film: done,")
    shutil.copy2(os.path.join(d, "logs", "latest.log"), os.path.join(logs, "film.log"))
    for f in glob.glob(os.path.join(d, "mods", "replayscan-*.jar")):
        os.remove(f)
    return rc


def inside_raid(a):
    """raid_rig's raid with the player's camera shake, its clips and stills into OUT."""
    rig.TOWN, rig.SCENE = rig.TOWNS[TOWN], None
    name = "showcase-raid"
    ns = argparse.Namespace(root=a.root, name=name, jar=a.jar, town=TOWN, view=RAID_VIEW, scene="raid", shaders=a.shaders,
                            shaderpack=a.shaderpack, stills=a.look, reuse=a.reuse, only=None, prop=[], take_prop=[], shake=True)
    rig.inside_run(ns)
    src = os.path.join(a.root, name)
    if a.look:  # raid_rig's stills: one frame of each town view
        os.makedirs(os.path.join(a.out, "frames"), exist_ok=True)
        for f in glob.glob(os.path.join(src, "*.jpg")):
            shutil.copy2(f, os.path.join(a.out, "frames", "raid-look-" + os.path.basename(f)))
        return
    clips, legend, frames = [], {}, os.path.join(a.out, "frames")
    os.makedirs(frames, exist_ok=True)
    for shot, ours, line, marks in RAID_CLIPS:
        v = os.path.join(src, shot + ".mp4")
        if not os.path.exists(v):
            log(f"no raid clip {shot}")
            continue
        clip = os.path.join(a.out, ours + ".mp4")
        shutil.copy2(v, clip)
        clips.append(clip)
        legend[ours + ".mp4"] = line
        for sec in marks:
            subprocess.run(still_cmd(clip, sec, os.path.join(frames, f"{ours}-{sec}s.jpg")), check=True)
    logs = os.path.join(a.out, "logs", RAID)
    os.makedirs(logs, exist_ok=True)
    for f in ("take.log", "film.log", "plan.json", "summary.json", "frametimes.txt"):
        if os.path.exists(os.path.join(src, f)):
            shutil.copy2(os.path.join(src, f), logs)
    finish(a, RAID, clips, legend, {"raid_rig": name})


def finish(a, name, clips, legend, summary):
    check = subprocess.run([sys.executable, os.path.join(TOOLS, "clip_check.py"), *clips, "--fps", str(FPS), "--size",
                            f"{SIZE[0]}x{SIZE[1]}", "--audio"], capture_output=True, text=True) if clips and not a.look else None
    if check:
        with open(os.path.join(a.out, "check.jsonl"), "a") as f:
            f.write(check.stdout)
    write_legend(a.out, legend)
    summary.update(clips=[os.path.basename(c) for c in clips], clip_check_exit=check.returncode if check else None, shaders=a.shaders,
                   shaderpack=a.shaderpack)
    logs = os.path.join(a.out, "logs", name)
    os.makedirs(logs, exist_ok=True)
    json.dump(summary, open(os.path.join(logs, "summary.json"), "w"), indent=1)
    log(json.dumps({k: summary[k] for k in ("clips", "clip_check_exit")}))
    if not clips or check and check.returncode:
        sys.exit(1)


def dry(a):
    """Everything the run decides before the game: per showcase the datapack, the take's steps, the film plan and stills
    with a launch at replay tick 4000 and the hit after est_flight_s, the legend, and the laptop commands."""
    import tempfile
    for name in a.names or NAMES:
        print(f"== {name}")
        if name == RAID:
            print("raid_rig.py raid (150 strikes), view", RAID_VIEW, "with the player's camera shake")
            for shot, ours, line, marks in RAID_CLIPS:
                print(f"  {shot} → {ours}.mp4, stills at {marks} s: {line}")
            continue
        s = SHOWCASES[name]
        with tempfile.TemporaryDirectory() as w:
            for fn, lines in datapack(w, s).items():
                print(f"function showcase:{fn}")
                for line in lines:
                    print("   ", line)
        print("take:", "; ".join(take_commands(s)))
        facts = {"launch": 4000, "hit": 4000 + round(s.est_flight_s * 20), "ground": {}}
        plan = film_plan(s, "<replay>", "<film>", facts, (DAY, DUSK) if a.dusk else (DAY,))
        for shot in plan["shots"]:
            print(f"shot {shot['name']}: ticks {shot['a']}-{shot['b']} ({(shot['b'] - shot['a']) / 20 - TRIM_S:.0f} s), cameras "
                  + ", ".join(c["kind"] for c in shot["cameras"]))
        print("stills:", ", ".join(f"{n}@{t}s" for n, t in stills(s, facts)))
        print("legend:", s.legend)
    if a.root and a.out and a.jar:
        print("== laptop jobs")
        for name in a.names or NAMES:
            print(" ".join(job_cmd(a, name)))


def main():
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    sub = ap.add_subparsers(dest="cmd", required=True)
    for n in ("plan", "run", "inside-run"):
        p = sub.add_parser(n)
        req = n != "plan"
        p.add_argument("--root", required=req, help="raid_rig root (its template)")
        p.add_argument("--out", required=req, help="clips, frames, legend.txt, logs")
        if req:
            p.add_argument("jar", help="mod jar, scenario jar or git ref")
        else:
            p.add_argument("--jar", help="with --root and --out: print the laptop jobs too")
        p.add_argument("names", nargs="*", help="showcases: " + ", ".join(NAMES) + " (default all)")
        p.add_argument("--shaders", action="store_true", help="the shader pack on (vanilla by default)")
        p.add_argument("--shaderpack", default="Photon", help="with --shaders: the pack whose file name contains this")
        p.add_argument("--dusk", action="store_true", help="also every showcase at dusk (the raid always has its dusk take)")
        p.add_argument("--look", action="store_true", help="camera check: 4 s at each event and one still, no clip check")
        p.add_argument("--reuse", action="store_true", help="film the showcase's last take again")
    a = ap.parse_args()
    bad = [x for x in a.names if x not in NAMES]
    if bad:
        ap.error(f"unknown showcase {', '.join(bad)} (known: {', '.join(NAMES)})")
    if not a.shaders:
        a.shaderpack = None
    for k in ("root", "out"):
        if getattr(a, k):
            setattr(a, k, os.path.abspath(getattr(a, k)))
    if a.cmd == "plan":
        return dry(a)
    if a.cmd == "inside-run" and len(a.names) != 1:
        ap.error("inside-run takes one name")
    {"run": run, "inside-run": inside_run}[a.cmd](a)


if __name__ == "__main__":
    main()
