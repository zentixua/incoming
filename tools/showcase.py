"""Weapon showcases for the raid rig (tools/raid_rig.py --scene show-*): one weapon each, from launch to the last dust, one
take per showcase, several fixed cameras filmed from that take's replay, joined into one clip.

Geometry (volcano town of the Project Zearth map, block coordinates; heights from its region files, tools/map_sight.py):
- World air of every take: the template world's game time at the take (about 2 040 626 000: the `RAIDRIG start` lines of
  the rig's takes) gives Pasquill class C and a 7.3 m/s wind at 10 m blowing toward (-0.36, -0.93), north-north-west
  (util/Air.of at that game time and the noon sun; it turns by about 10° over half an hour). A strike's cloud and dust drift
  with it, so every impact camera stands upwind of the target and looks downwind: the cloud recedes along the view axis and
  stays in frame to its end, where a camera across the wind loses it out of the side of the frame within seconds.
- Target (TARGET): the two-storey stone building on the town's promenade (roof y 77), a 64 m tower right behind it. Every
  ground strike takes it: each take runs on a fresh copy of the template world, and the clips compare weapon with weapon.
- Launch area (LAUNCH): the sand strip on the shore of the southern landmass across the bay, 1.26 km from the target along
  the wind axis, so the projectile crosses the bay and passes over the impact camera's shoulder (client-scenario.md, page
  media: against the sky over the camera). The mod puts the launcher at the nearest firing position within 96 m of the
  ordered point (strike/LaunchSite); tools/show_check.py found where (LAUNCHERS), and the launch cameras look at it.
- The recording player (`stations`): Flashback keeps only what the player's client received (render distance 12, 192
  blocks), so the player settles at the target, moves to the launch site LEAD_S before the launch (its chunks load), and
  returns to the target once the launch shot is over, well before the impact. A shot's camera stays within STATION_REACH
  of the station the player holds over that shot's whole window (`problems`).
- Lifetimes (client/fx/smoke/CloudModel in this air; seconds after impact): Shahed-136 ground dust 191, crater fuel fire 151;
  Lancet ground dust 49; Grad ground dust 69 a rocket; cruise missile ground dust 269, crater fuel fire 941; the B-2's
  bomb 9.5 m deep: ground dust 746. The last shot of a show ends when the longest of them has run out (`end_s`); the blast cloud itself stays
  above the visibility threshold for 4-40 min, but drifting at 7 m/s it is kilometres downwind by then.
"""
import math
import re

WIND_TO = (-0.36, -0.93)
# The target: open sand on the town's beach, the promenade and its 64 m towers 40-60 m behind. A Shahed-136 or cruise
# missile holds its height over the highest relief within 256 m ahead (guidance/Autopilot.reliefAhead), so one coming from
# the sea over the town's towers stays 45 m above them (160) and cannot dive onto anything in front of them (show_check:
# from the south it overshot a promenade roof and a tower facade into the towers). Coming from the west along the coast,
# the relief 300 m before and 256 m beyond the beach target is at most 87 (palms, beach houses): it dives onto the sand.
TARGET = (-1058, 64, 559)  # orders say `at x z` (the surface there); nothing above it, nothing between it and the cameras
LAUNCH = (-2350, 560)  # ordered launch point on the coast 1.29 km west (ground 69, dry land)
# Ordered launch point on the land 3.46 km east, for the weapons whose flight from the west is too short to film the launch
# and be back at the target before it arrives (show_check: a cruise missile lands 21 s after launch, the Grad salvo's first
# rockets 20.7 s after the first launch, inside its own 20 s ripple): about 45 s of flight from here.
LAUNCH_EAST = (2400, 560)
# The Shahed's order point: from LAUNCH the mod set its catapult up in a clearing (-2351.5 578.5) that birches hide from
# every side within 80 m; the Lancet's catapult from LAUNCH stood in the open at -2369.5 546.5, so the Shahed is ordered there.
LAUNCH_SHAHED = (-2369, 546)
LEAD_S = 30  # the player stands at the launch site this long before the first launch
STATION_REACH = 160  # blocks from the player within which a camera has the world (render distance 12 = 192, less a margin)
DAY = 6000
# where the mod set the launcher up for an order from LAUNCH (show_check.py, launcher entity position), per weapon
LAUNCHERS = {"lancet": (-2369.5, 69, 546.5), "shahed": (-2370.5, 69, 546.5), "grad": (2428.5, 64, 484.5),
             "missile": (2428.5, 64, 484.5)}

# Cameras of the ground strikes: eye (absolute), aim point, vertical fov. Eyes 1.7 m over open water at the beach's edge
# (sea surface y 64); rays to their subject points are clear of every block (`sight_targets`, tools/raid_rig.py check).
CAMS = {
    # 95 m upwind (south-south-east over the bay): the projectile crosses in from the left, the cloud rises in front of the
    # promenade's towers and drifts away from the camera over the town
    "impact": ((-1037.5, 65.7, 649.5), (-1058, 92, 559), 60),
    # 210 m off, 30° west of the wind axis, eye 3 m over the water: a salvo's spread and the cloud's whole rise (nearer the
    # wind axis a beach fence and a promenade slab cut the spread's ground)
    "wide": ((-1089.8, 67.0, 767.0), (-1058, 100, 559), 70),
    # under the incoming path 100 m short of the target, 30 m off it over the water, looking up 12° toward the launch:
    # the projectile grows against the sky and passes over the camera (farther west the shore's trees hide its last 350 m)
    "approach": ((-1157.5, 65.7, 589.6), (-1458, 130, 559), 70),
    # 55 m beside the western catapults (the Shahed's -2370.5 546.5, the Lancet's -2369.5 546.5; both fire east), south
    # of them, square to the line of fire, eye 1.7 m: the catapult, the launch and the first 200 m of the climb
    "launch": ((-2366.5, 68.7, 491.5), (-2339.5, 81.0, 546.5), 60),  # 3 m east: a grass knoll 13 m short hid the Shahed's rail
    # the eastern approach: 100 m short of the target, 30 m off the path over the water, looking up toward the east; a
    # house 450 m out hides the path beyond (the last 350 m are in view)
    "approach-east": ((-957.5, 65.7, 589.5), (-658, 130, 559), 70),
    # 45 m beside the eastern launcher (2428.5 64 484.5, the Grad's and the missile's), north of it, square to its line of
    # fire west, eye 1.7 m: the launcher, the launch cloud and the first 200 m in clear view
    "launch-east": ((2419.4, 65.7, 529.7), (2398.5, 76.0, 485.1), 60),
}


def _station(x, y, z, yaw=180.0, pitch=-5.0):
    return {"pos": (x, y, z), "yaw": yaw, "pitch": pitch}


TARGET_STATION = _station(-1119.5, 70.0, 640.5)  # between the cameras near the target: each within reach
EAST_STATION = _station(-1040.5, 70.0, 640.5)  # the same for shows with the eastern approach camera


def launch_point(show):
    return show.get("launch_at", LAUNCH)


def launch_station(show):
    """30 m behind the launcher, facing the target."""
    lx, lz = launch_point(show)
    x, _, z = LAUNCHERS.get(show["weapon"], (lx, 66, lz))
    tx, _, tz = target(show)
    n = math.hypot(tx - x, tz - z)
    return _station(round(x - 30 * (tx - x) / n, 1), 80.0, round(z - 30 * (tz - z) / n, 1), round(math.degrees(math.atan2(-(tx - x), tz - z)), 1), -5.0)


SHOWS = {
    # Shahed-136 from its catapult on the coast west of the town, along the shore at cruise height, a dive onto the beach.
    "show-shahed": {
        "weapon": "shahed", "launch_at": LAUNCH_SHAHED, "orders": [(0, "incoming salvo shahed 1 0 at {tx} {tz} from {lx} {lz} via {tx} {tz}")],
        # show_check: the dive comes down 17-30 m past the aim point (two runs: the sand at -1041 66 566 at 38.0 s from the
        # first launch point, a palm crown at -1035 80 552 at 35.8 s from this one); both in the impact camera's frame
        "hit_s": 35.8, "end_s": 191, "back_s": 12, "impacts": [(-1041, 66, 566), (-1035, 80, 552)],
        "shots": [("launch", "-2", "10", "launch"), ("approach", "hit-14", "hit-5", "approach"), ("impact", "hit-4", "hit+70", "impact"),
                  ("end", "end-40", "end+5", "impact")],
    },
    # Lancet from its catapult on the coast: along the shore, circles 45 m over the western beach, dives onto it.
    # Its own target: it circles 40 m around the aim point 45 m up (108); over the main target the towers north of it (113-133)
    # stand in that circle (show_check: it flew into one on its first turn); here nothing within 64 m rises above 90.
    # Arrival over the target about 43 s after launch, then loiter_time 25 s ±20 % (random per round) and the dive: the
    # impact falls at 65-75 s, so the impact shot runs from the arrival to the last dust of the latest dive.
    "show-lancet": {
        "weapon": "lancet", "target": (-1112, 64, 590), "orbit": 47, "cruise_y": 110,
        "orders": [(0, "incoming salvo lancet 1 0 at {tx} {tz} from {lx} {lz} via {tx} {tz}")],
        "hit_s": 71.5, "end_s": 49, "back_s": 10,  # show_check: over the target at 43 s, circling 47 m out, the dive 71.5 s
        # 110 m upwind on the wind axis, over the water: the impact, the column and the whole orbit in clear view
        "cams": {"impact": ((-1071.8, 65.7, 693.1), (-1112, 95, 590), 60),
                 # on the shore 80 m short of its target, 10 m off its path, eye 1.7 m: the shore's trees stay below its line
                 "approach": ((-1191.5, 76.7, 598.6), (-1492, 125, 590), 70)},
        "shots": [("launch", "-2", "8", "launch"), ("approach", "hit-40", "hit-29", "approach"), ("impact", "hit-28", "end+10", "impact")],
    },
    # A full BM-21 Grad salvo: 40 rockets in 20 s (LauncherRack.ROCKET), spread 30 m around the beach target, from the
    # land 3.5 km east: from the western launch area (1.29 km) the first rockets landed 20.7 s after the first launch, inside
    # the 20 s ripple, so the player could not film the whole ripple and be back at the target before the first impact.
    "show-grad": {
        "weapon": "grad", "launch_at": LAUNCH_EAST, "station": EAST_STATION, "orders": [(0, "incoming salvo grad 40 30 at {tx} {tz} from {lx} {lz}")],
        "config": {"max_salvo": 40},  # the BM-21's 40 tubes (world rule: largest salvo)
        # show_check: the first rockets land 33 s after the first launch, the last at 51 s (ground dust 69 s after that)
        "hit_s": 33, "end_s": 18 + 69, "back_s": 21,
        "cams": {"approach": ((-957.5, 65.7, 589.5), (-758, 230, 559), 70),  # the eastern approach eye looking 29° up
                 "launch": CAMS["launch-east"]},
        "shots": [("launch", "-3", "20.5", "launch"), ("approach", "hit-4", "hit+1", "approach"), ("impact", "hit-1", "end+6", "wide")],
    },
    # Cruise missile from its launcher on the land to the east: 12 m over the ground and the shore, pop-up and dive.
    "show-missile": {
        "weapon": "missile", "launch_at": LAUNCH_EAST, "station": EAST_STATION,
        "cams": {"approach": CAMS["approach-east"], "launch": CAMS["launch-east"]},
        "orders": [(0, "incoming salvo missile 1 0 at {tx} {tz} from {lx} {lz} via {tx} {tz}")],
        "hit_s": 47.3, "end_s": 941, "back_s": 9,  # show_check: impact 47.3 s after launch
        "shots": [("launch", "-2", "8", "launch"), ("approach", "hit-9", "hit-2", "approach"), ("impact", "hit-3", "hit+90", "impact"),
                  ("burn", "hit+300", "hit+330", "impact"), ("end", "end-40", "end+5", "impact")],
    },
    # B-2 from the west (`from` gives only its heading): 170 m over the target at 240 m/s, the bomb released about 190 m short
    # (show_check: the B-2 at x -1251 at 39.8 s); the bomb enters the ground at the target at 235 m/s, 89° down, 41.2 s
    # after the order, and comes to rest 9.5 m deep: CloudModel at that depth (BlastSource.buried) in this air gives
    # ground dust 746 s, crushed dust 337 s, a cloud visible for an hour (drifted kilometres away by then).
    "show-b2": {
        "weapon": "bunker", "launch": False, "orders": [(0, "incoming salvo bunker 1 0 at {tx} {tz} from {lx} {lz}")],
        "hit_s": 41.2, "end_s": 746, "back_s": 0,
        # the approach eye looking 37° up to the west: the B-2 crosses its last 300 m in 1.3 s, 170 m up
        "cams": {"approach": ((-1157.5, 65.7, 589.6), (-1457, 290, 559), 70)},
        "shots": [("approach", "hit-8", "hit-0.5", "approach"), ("impact", "hit-3", "hit+90", "wide"), ("end", "end-40", "end+5", "wide")],
    },
    # Air defense: the Shahed-136 of show-shahed, a SAM on the beach armed when the drone is about 500 m out; the interceptor
    # leaves the tube upward, turns and bursts at the drone over the shore; the wreck falls. The SAM stands unloaded until
    # then (it would fire at once, 1.3 km out, at the launch): `data merge` puts two missiles on its rails.
    "show-sam": {
        "weapon": "shahed", "launch_at": LAUNCH_SHAHED, "orders": [(0, "incoming salvo shahed 1 0 at {tx} {tz} from {lx} {lz} via {tx} {tz}")],
        "commands": [(-LEAD_S * 20, "setblock {sx} {sy} {sz} incoming:sam"), ("arm", "data merge block {sx} {sy} {sz} {{ready:2}}")],
        "sam": (-1037, 64, 575), "arm_s": 26,  # open sand at the water's edge, open sky (under a roof it would not fire)
        # show_check: interceptor off the rail 27.3 s, the drone shot down at 30 s, 230 m west of the SAM, 116 m up; the
        # wreck falls onto the beach (end_s: its fall and the burst cloud's first half minute)
        "hit_s": 30, "end_s": 30, "back_s": 10, "intercept": (-1264, 116, 557),
        # 40 m east of the SAM over the water, eye 1.7 m, looking west 9° up: the rack in the left foreground, the drone's
        # path 250-600 m out and the intercept (230 m out, 116 m up) mid-frame (rays checked)
        "cams": {"sam": ((-1000.5, 65.7, 590.5), (-1400, 130, 560), 60)},
        "shots": [("launch", "-2", "8", "launch"), ("intercept", "hit-10", "end+5", "sam")],
    },
}


def resolve(expr, show):
    """Seconds after the first launch for a shot bound such as "hit-4" or "end+5" (end: seconds after the impact)."""
    m = re.fullmatch(r"(hit|end)?([+-]?\d+(?:\.\d+)?)?", expr.replace(" ", ""))
    if not m or not (m.group(1) or m.group(2)):
        raise ValueError(f"shot time {expr!r}")
    base = {"hit": show["hit_s"], "end": show["hit_s"] + show["end_s"], None: 0}[m.group(1)]
    return base + float(m.group(2) or 0)


def shot_list(show):
    """[(name, start s, seconds, camera)] in time order."""
    out = []
    for name, a, b, cam in show["shots"]:
        sa, sb = resolve(a, show), resolve(b, show)
        out.append((name, round(sa, 2), round(sb - sa, 2), cam))
    return out


def stations(show):
    """[(from s, station)]: where the recording player stands, by seconds after the first launch."""
    home = show.get("station", TARGET_STATION)
    out = [(-1e9, home)]
    if show.get("launch", True):
        out += [(-LEAD_S, launch_station(show)), (show["back_s"], home)]
    return out


def station_at(show, s):
    cur = None
    for t, st in stations(show):
        if s >= t:
            cur = st
    return cur


def cameras(show):
    cams = dict(CAMS)
    cams.update(show.get("cams", {}))
    return cams


def problems(show):
    """Rule violations of a show's plan (empty: fine): shots in time order with a positive length, and each shot's camera
    within STATION_REACH of the player for the whole shot (the replay has no world farther out)."""
    out = []
    shots = shot_list(show)
    cams = cameras(show)
    last = -1e9
    for name, a, secs, cam in shots:
        if secs <= 0:
            out.append(f"{name}: no length")
        if a < last:
            out.append(f"{name}: starts before the previous shot (the film runs shots in time order)")
        last = a
        if cam not in cams:
            out.append(f"{name}: no camera {cam}")
            continue
        eye = cams[cam][0]
        bounds = [a, a + secs - 1e-6] + [t for t, _ in stations(show) if a < t < a + secs]
        for t in bounds:
            st = station_at(show, t)
            d = math.hypot(eye[0] - st["pos"][0], eye[2] - st["pos"][2])
            if d > STATION_REACH:
                out.append(f"{name}: camera {cam} {d:.0f} blocks from the player at {t:+.0f} s")
        if any(a < t < a + secs for t, _ in stations(show)):
            out.append(f"{name}: the player moves during the shot")
    if shots and shots[-1][1] + shots[-1][2] < show["hit_s"] + show["end_s"]:
        out.append("the last shot ends before the last dust")
    return out


def target(show):
    return show.get("target", TARGET)


def orders(show):
    """[(tick after the first launch, command)] with the target and launch points filled in."""
    tx, ty, tz = target(show)
    lx, lz = launch_point(show)
    return [(t, c.format(tx=tx, ty=ty, tz=tz, lx=lx, lz=lz)) for t, c in show["orders"]]


def functions(show):
    """Datapack functions {name: lines}: `start` schedules the player's moves, the orders and the scene's own commands,
    from LEAD_S before the first launch; `start` logs its game time (RAIDRIG start), the plan's reference."""
    lead = LEAD_S * 20
    events = {}
    for t, st in stations(show)[1:]:
        x, y, z = st["pos"]
        events.setdefault(lead + round(t * 20), []).append(f"tp @a {x} {y} {z} {st['yaw']} {st['pitch']}")
    for t, c in orders(show):
        events.setdefault(lead + t, []).append(c)
    for t, c in show.get("commands", []):
        t = round(show["arm_s"] * 20) if t == "arm" else t
        sx, sy, sz = show.get("sam", (0, 0, 0))
        events.setdefault(lead + t, []).append(c.format(sx=sx, sy=sy, sz=sz))
    fns = {}
    start = ["scoreboard objectives add raidrig dummy",
             "execute store result score #start raidrig run time query gametime",
             'tellraw @a ["RAIDRIG start ",{"score":{"name":"#start","objective":"raidrig"}}]']
    for t, cmds in sorted(events.items()):
        if t < 0:
            raise ValueError(f"event before start: {t}")
        name = f"t{t:05d}"
        fns[name] = cmds
        start.append(f"function raidrig:{name}" if t == 0 else f"schedule function raidrig:{name} {t}t append")
    fns["start"] = start
    return fns


def take_ticks(show):
    """Ticks from `function raidrig:start` to leaving: the last shot's end and a margin."""
    end = max(a + secs for _, a, secs, _ in shot_list(show))
    return LEAD_S * 20 + round(end * 20) + 200


def sight_targets(show, cam):
    """Points a camera must see (name, (x, y, z)). The launch camera: the launcher and the first 200 m of the climb toward
    the target; the SAM camera: the SAM's rack and the drone's path from 600 to 250 m out; the others: the impact, the
    column over it, and the last 150 m of the incoming path."""
    tx, ty, tz = target(show)
    lx, lz = launch_point(show)
    n = math.hypot(tx - lx, tz - lz)
    ux, uz = (tx - lx) / n, (tz - lz) / n
    if cam == "launch":
        x, y, z = LAUNCHERS.get(show["weapon"], (lx, 66, lz))
        return [("launcher", (x, y + 2, z))] + [(f"climb{s}", (x + ux * s, y + 5 + 0.3 * s, z + uz * s)) for s in (20, 50, 100, 200)]
    if cam == "approach":  # the incoming one at its cruise height (show_check tracks) 300-500 m out and over the camera
        y = show.get("cruise_y", 116)
        return [(f"incoming{d}", (tx - ux * d, y, tz - uz * d)) for d in (160, 250, 350)]  # an approach shot: 8-10 s
    if cam == "sam":
        sx, sy, sz = show["sam"]
        pts = [("sam", (sx + 0.5, sy + 3, sz + 0.5)), ("intercept", show["intercept"])]
        for d in (250, 400, 600):  # the drone at its cruise height (show_check: 117) on the line to the target
            pts.append((f"drone{d}", (sx - ux * d, show.get("cruise_y", 116), sz - uz * d)))
        return pts
    # the blast's core 1.5 m over the surface (a beach fence post 12 m short of the target hides the bare sand line from 185 m)
    pts = [("impact", (tx + 0.5, ty + 1.5, tz + 0.5))] + [(f"up{h}", (tx + 0.5, ty + h, tz + 0.5)) for h in (5, 10, 20, 40, 80)]
    pts += [(f"impact{i}", (x + 0.5, y + 1.5, z + 0.5)) for i, (x, y, z) in enumerate(show.get("impacts", []))]
    if cam == "wide":  # a salvo's spread around the target; Grad and the B-2's bomb fall steeply, no low path to see
        return pts + [(f"spread{dx},{dz}", (tx + dx + 0.5, ty + 3, tz + dz + 0.5)) for dx, dz in ((-15, 0), (15, 0), (0, -15), (0, 15))]
    if show.get("orbit"):  # a loitering munition circles over the target and dives from there: its circle, no low path
        r = show["orbit"]
        return pts + [(f"orbit{a}", (tx + r * math.cos(math.radians(a)), ty + 45, tz + r * math.sin(math.radians(a))))
                      for a in range(0, 360, 45)]
    for s in (30, 60, 100, 150):
        pts.append((f"path{s}", (tx - ux * s, ty + min(45.0, 0.3 * s) + 0.5, tz - uz * s)))
    return pts
