"""pack_plan.py <out>: the full pack's scenes for tools/stand's director: brick houses in a flat world, one ground strike, a cruise missile and a
Shahed at a house each, then a raid of 40 Shaheds on nine houses. The same points, distances and times for every version."""
import json, math, sys
G = 65; steps = []
def tp(eye, look, s=6): steps.append({"do": "tp", "eye": eye, "look": look, "settle_s": s})
def cmd(c): steps.append({"do": "cmd", "cmd": c})
def house(x, z):  # 14 x 10, two storeys of brick, plank floors and roof, windows, wool and shelves inside
    a, b, c, d = x - 7, z - 5, x + 6, z + 4
    cmd(f"fill {a} {G} {b} {c} {G+8} {d} minecraft:bricks hollow")
    cmd(f"fill {a+1} {G} {b+1} {c-1} {G} {d-1} minecraft:oak_planks"); cmd(f"fill {a+1} {G+4} {b+1} {c-1} {G+4} {d-1} minecraft:oak_planks")
    cmd(f"fill {a-1} {G+9} {b-1} {c+1} {G+9} {d+1} minecraft:spruce_planks"); cmd(f"fill {a+1} {G+8} {b+1} {c-1} {G+8} {d-1} minecraft:air")
    for y in (G + 2, G + 6):
        for wx in (a + 2, a + 6, a + 10):
            for wz in (b, d): cmd(f"fill {wx} {y} {wz} {wx+1} {y+1} {wz} minecraft:glass")
        for wx in (a, c): cmd(f"fill {wx} {y} {z-2} {wx} {y+1} {z+1} minecraft:glass")
    cmd(f"fill {a+2} {G+1} {b+2} {a+3} {G+1} {b+4} minecraft:red_wool"); cmd(f"fill {c-2} {G+5} {b+1} {c-1} {G+6} {b+1} minecraft:bookshelf")
def shot_at(id, weapon, x, z, dist, eye, look, shots, win):
    tp(eye, look); 
    steps.append({"do": "salvo", "id": id, "x": x, "z": z, "radius": 40, "expect": 1, "delays": [0],
                  "cmds": [f"incoming salvo {weapon} 1 0 at {x} {z} from {x} {z+dist} via {x} {z}"]})
    steps.append({"do": "window", "name": id + "/before", "s": 5})
    steps.append({"do": "impact_window", "name": id, "salvo": id, "n": 1, "s": win, "shots": shots, "prefix": id, "timeout_s": 180})
def at(x, z, west, h, lh): return [x - west, G + h, z + west * .35], [x, G + lh, z]
S1 = [0.5, 2, 5, 10, 20, 29.5]
e, l = at(1000, 0, 60, 10, 5); shot_at("first", "drone", 1000, 0, 400, e, l, [0.5, 2, 5, 9.5], 10)
for id, w, x, dist in (("missile", "missile", 2000, 1200), ("shahed", "drone", 3000, 400)):
    e, l = at(x, 0, 60, 10, 5); tp(e, l); house(x, 0); steps.append({"do": "wait", "s": 3}); shot_at(id, w, x, 0, dist, e, l, S1, 30)
x0 = 4200; e, l = at(x0, 0, 130, 28, 8); tp(e, l, 8)
for i in range(3):
    for j in range(3): house(x0 + (i - 1) * 30, (j - 1) * 28)
steps.append({"do": "wait", "s": 4}); golden = math.pi * (3 - 5 ** .5); cmds, delays = [], []
for k in range(40):  # ten launch points 400 m off, each again after 1.5 s; aims on a sunflower of 55 m
    r, a = 55 * math.sqrt((k + .5) / 40), k * golden; px, pz = round(x0 + r * math.cos(a), 1), round(r * math.sin(a), 1)
    b = math.radians(-45 + 10 * (k % 10)); fx, fz = round(x0 + 400 * math.sin(b), 1), round(400 * math.cos(b), 1)
    cmds.append(f"incoming salvo drone 1 0 at {px:g} {pz:g} from {fx:g} {fz:g} via {px:g} {pz:g}"); delays.append(k // 10 * 1.5)
steps.append({"do": "salvo", "id": "raid", "x": x0, "z": 0, "radius": 110, "expect": 40, "cmds": cmds, "delays": delays})
steps.append({"do": "window", "name": "raid/before", "s": 5})
steps.append({"do": "impact_window", "name": "raid", "salvo": "raid", "n": 1, "s": 45, "shots": [1, 3, 6, 10, 18, 30, 44.5], "prefix": "raid", "timeout_s": 180})
steps.append({"do": "await", "salvo": "raid", "timeout_s": 60, "quiet_s": 10}); steps.append({"do": "wait", "s": 3})
json.dump({"seed": 20261025, "day_time": 6000, "settle_s": 25, "limit_s": 900, "projectiles": ["incoming:drone", "incoming:cruise_missile"],
           "warheads": ["incoming:strike"], "probes": [], "once": ["net.irisshaders.iris.Iris#getCurrentPackName", "net.irisshaders.iris.Iris#isPackInUseQuick"],
           "steps": steps}, open(sys.argv[1], "w"), indent=0)
