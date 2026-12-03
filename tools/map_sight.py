#!/usr/bin/env python3
"""Sight lines over a saved world, from its region files: what blocks a fixed camera's view of a strike.

  tools/map_sight.py <world> heights X0 Z0 X1 Z1 [STEP]     ← surface map (MOTION_BLOCKING with leaves; `~` water)
  tools/map_sight.py <world> ray EX EY EZ TX TY TZ           ← the first block on the line, or "clear"
  tools/map_sight.py <world> column X Z                      ← the blocks of one column, top down to the ground

A filming camera must see its subject: the raid rig checks every showcase camera with `sight_report` (rays from the eye
to the impact, the cloud above it and the flight path) before a GPU take (tools/raid_rig.py check). Rays march block by
block (Amanatides-Woo); what lets the eye through: air, water (a camera over the sea sees an impact on it), glass and
panes, and plants without a collision box (grass, flowers, ferns, snow layers, torches). Leaves block: a crown in the
foreground hides the impact as well as a wall does. A chunk the save does not hold is reported as unknown, never clear.
Pure standard library (no numpy): reads Anvil `.mca` (zlib chunks, 1.18+ section palettes).
"""
import math
import os
import struct
import sys
import zlib

SEE_THROUGH_EXACT = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air", "minecraft:water", "minecraft:bubble_column",
                     "minecraft:light", "minecraft:structure_void", "minecraft:barrier", "minecraft:snow", "minecraft:vine",
                     "minecraft:glow_lichen", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:kelp",
                     "minecraft:kelp_plant", "minecraft:sugar_cane", "minecraft:ladder", "minecraft:tripwire",
                     "minecraft:redstone_wire", "minecraft:rail", "minecraft:lever", "minecraft:scaffolding"}
SEE_THROUGH_PARTS = ("glass", "grass", "fern", "flower", "torch", "sapling", "button", "pressure_plate", "carpet", "sign",
                     "banner", "dandelion", "poppy", "orchid", "allium", "azure_bluet", "tulip", "daisy", "cornflower",
                     "lily_of_the_valley", "rose_bush", "peony", "lilac", "sunflower", "dead_bush", "mushroom", "vine",
                     "coral_fan", "_rail", "string", "pickle", "lily_pad", "bush", "petals", "roots")
# blocks named like see-through ones that are solid ("grass_block", "glass" stays see-through on purpose)
SOLID_EXACT = {"minecraft:grass_block", "minecraft:mushroom_stem", "minecraft:red_mushroom_block", "minecraft:brown_mushroom_block",
               "minecraft:dirt_path", "minecraft:tinted_glass"}
WATER = {"minecraft:water", "minecraft:bubble_column", "minecraft:seagrass", "minecraft:tall_seagrass", "minecraft:kelp", "minecraft:kelp_plant"}


def see_through(name):
    if name in SOLID_EXACT:
        return False
    if name in SEE_THROUGH_EXACT:
        return True
    local = name.split(":", 1)[-1]
    return any(p in local for p in SEE_THROUGH_PARTS)


# ------------------------------------------------------------------ NBT (only what chunks need)

def _nbt(buf, i, t):
    if t == 1:
        return buf[i], i + 1
    if t == 2:
        return struct.unpack_from(">h", buf, i)[0], i + 2
    if t == 3:
        return struct.unpack_from(">i", buf, i)[0], i + 4
    if t == 4:
        return struct.unpack_from(">q", buf, i)[0], i + 8
    if t == 5:
        return struct.unpack_from(">f", buf, i)[0], i + 4
    if t == 6:
        return struct.unpack_from(">d", buf, i)[0], i + 8
    if t == 7:
        n = struct.unpack_from(">i", buf, i)[0]
        return None, i + 4 + n
    if t == 8:
        n = struct.unpack_from(">H", buf, i)[0]
        return buf[i + 2:i + 2 + n].decode("utf-8", "replace"), i + 2 + n
    if t == 9:
        et = buf[i]
        n = struct.unpack_from(">i", buf, i + 1)[0]
        i += 5
        out = []
        for _ in range(n):
            v, i = _nbt(buf, i, et)
            out.append(v)
        return out, i
    if t == 10:
        d = {}
        while True:
            tt = buf[i]
            i += 1
            if tt == 0:
                return d, i
            n = struct.unpack_from(">H", buf, i)[0]
            name = buf[i + 2:i + 2 + n].decode("utf-8", "replace")
            v, i = _nbt(buf, i + 2 + n, tt)
            d[name] = v
    if t == 11:
        n = struct.unpack_from(">i", buf, i)[0]
        return None, i + 4 + 4 * n
    if t == 12:
        n = struct.unpack_from(">i", buf, i)[0]
        return list(struct.unpack_from(f">{n}q", buf, i + 4)), i + 4 + 8 * n
    raise ValueError(f"NBT tag {t}")


def read_root(raw):
    """The root compound of one uncompressed NBT document."""
    assert raw[0] == 10, "root is not a compound"
    n = struct.unpack_from(">H", raw, 1)[0]
    return _nbt(raw, 3 + n, 10)[0]


class World:
    """Blocks of one dimension's region files, chunk by chunk on demand (cached)."""

    def __init__(self, world):
        self.dir = os.path.join(world, "region")
        self.regions = {}
        self.chunks = {}

    def _region(self, rx, rz):
        key = (rx, rz)
        if key not in self.regions:
            p = os.path.join(self.dir, f"r.{rx}.{rz}.mca")
            data = None
            if os.path.exists(p):
                with open(p, "rb") as f:
                    data = f.read()
            self.regions[key] = data
        return self.regions[key]

    def chunk(self, cx, cz):
        """{section y: (palette, data, bits)} plus heightmaps, or None where the save has no chunk."""
        key = (cx, cz)
        if key in self.chunks:
            return self.chunks[key]
        data = self._region(cx >> 5, cz >> 5)
        out = None
        if data:
            k = ((cx & 31) + (cz & 31) * 32) * 4
            off = int.from_bytes(data[k:k + 3], "big")
            if off:
                o = off * 4096
                ln = struct.unpack_from(">i", data, o)[0]
                kind = data[o + 4]
                body = data[o + 5:o + 4 + ln]
                raw = zlib.decompress(body) if kind in (1, 2) else body
                root = read_root(raw)
                status = root.get("Status", "")
                if status in ("minecraft:full", "full"):
                    secs = {}
                    for s in root.get("sections", []):
                        bs = s.get("block_states")
                        if not bs:
                            continue
                        pal = [p["Name"] for p in bs["palette"]]
                        bits = max(4, (len(pal) - 1).bit_length())
                        secs[s["Y"]] = (pal, bs.get("data"), bits)
                    out = {"sections": secs, "heightmaps": root.get("Heightmaps", {})}
        self.chunks[key] = out
        return out

    def block(self, x, y, z):
        """Block id at (x, y, z); None where the save holds no finished chunk."""
        c = self.chunk(x >> 4, z >> 4)
        if c is None:
            return None
        s = c["sections"].get(y >> 4)
        if s is None:
            return "minecraft:air"
        pal, data, bits = s
        if len(pal) == 1 or data is None:
            return pal[0]
        per = 64 // bits
        i = ((y & 15) * 16 + (z & 15)) * 16 + (x & 15)
        v = (data[i // per] >> ((i % per) * bits)) & ((1 << bits) - 1)
        return pal[v] if v < len(pal) else "?"

    def height(self, x, z, kind="MOTION_BLOCKING"):
        """First air y above the column's top block of that heightmap (vanilla's value); None without the chunk."""
        c = self.chunk(x >> 4, z >> 4)
        if c is None or kind not in c["heightmaps"]:
            return None
        i = (x & 15) + (z & 15) * 16
        longs = c["heightmaps"][kind]
        v = (longs[i // 7] >> ((i % 7) * 9)) & 511
        return v - 64

    def ground(self, x, z):
        """Top of the solid ground at a column (no leaves, no water): the first air above it."""
        return self.height(x, z, "MOTION_BLOCKING_NO_LEAVES")

    def water_at(self, x, z):
        """Whether the column's top non-air block is water."""
        h = self.height(x, z)
        return h is not None and self.block(x, h - 1, z) in WATER


def ray(world, a, b):
    """First block that hides b from a: (x, y, z, id); None when clear; ('unknown', x, y, z) at a chunk the save lacks.
    The end block itself and the start block do not count (the eye stands in air, the target sits on a surface)."""
    ax, ay, az = a
    bx, by, bz = b
    dx, dy, dz = bx - ax, by - ay, bz - az
    length = math.sqrt(dx * dx + dy * dy + dz * dz)
    if length < 1e-9:
        return None
    x, y, z = math.floor(ax), math.floor(ay), math.floor(az)
    ex, ey, ez = math.floor(bx), math.floor(by), math.floor(bz)
    step = [1 if d > 0 else -1 if d < 0 else 0 for d in (dx, dy, dz)]
    t_max, t_delta = [], []
    for p, d, s, cell in ((ax, dx, step[0], x), (ay, dy, step[1], y), (az, dz, step[2], z)):
        if s == 0:
            t_max.append(math.inf)
            t_delta.append(math.inf)
        else:
            edge = cell + (1 if s > 0 else 0)
            t_max.append((edge - p) / d)
            t_delta.append(abs(1 / d))
    first = True
    while True:
        if (x, y, z) == (ex, ey, ez):
            return None
        if not first:
            name = world.block(x, y, z)
            if name is None:
                return ("unknown", x, y, z)
            if not see_through(name):
                return (x, y, z, name)
        first = False
        axis = min(range(3), key=lambda i: t_max[i])
        if t_max[axis] > 1:
            return None
        if axis == 0:
            x += step[0]
        elif axis == 1:
            y += step[1]
        else:
            z += step[2]
        t_max[axis] += t_delta[axis]


def sight_report(world, eye, targets, near_ok=1.5):
    """Rays from `eye` to each named target point: {name: None (clear) or the hiding block}. A block within `near_ok`
    blocks of the target is the target's own surface (the ground the impact sits on), not a hiding block."""
    out = {}
    for name, p in targets:
        hit = ray(world, eye, p)
        if hit is not None and hit[0] != "unknown":
            if math.dist((hit[0] + 0.5, hit[1] + 0.5, hit[2] + 0.5), p) <= near_ok:
                hit = None
        out[name] = hit
    return out


def main():
    if len(sys.argv) < 3:
        sys.exit(__doc__)
    w = World(sys.argv[1])
    cmd, args = sys.argv[2], [float(v) for v in sys.argv[3:]]
    if cmd == "heights":
        x0, z0, x1, z1 = map(int, args[:4])
        st = int(args[4]) if len(args) > 4 else 16
        print("      " + "".join(f"{x:>5}" for x in range(x0, x1 + 1, st)))
        for z in range(z0, z1 + 1, st):
            row = []
            for x in range(x0, x1 + 1, st):
                h = w.height(x, z)
                row.append("    ?" if h is None else f"{h:>4}" + ("~" if w.water_at(x, z) else " "))
            print(f"{z:>6}" + "".join(row))
    elif cmd == "ray":
        print(ray(w, tuple(args[:3]), tuple(args[3:6])) or "clear")
    elif cmd == "column":
        x, z = int(args[0]), int(args[1])
        top = w.height(x, z)
        for y in range(top + 2, top - 12, -1):
            print(y, w.block(x, y, z))
    else:
        sys.exit(__doc__)


if __name__ == "__main__":
    main()
