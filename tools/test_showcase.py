"""Showcase plan rules (tools/showcase.py, tools/raid_rig.py --scene show-*) and the sight-line march (tools/map_sight.py):
python3 -m unittest discover -s tools -p 'test_showcase.py'."""
import io
import os
import struct
import sys
import tempfile
import unittest
import zlib

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import map_sight  # noqa: E402
import showcase  # noqa: E402


def show(**kw):
    s = {"weapon": "shahed", "orders": [(0, "incoming salvo shahed 1 0 at {tx} {tz} from {lx} {lz}")], "hit_s": 40, "end_s": 100,
         "back_s": 12, "shots": [("launch", "-2", "10", "impact"), ("impact", "hit-4", "end+5", "impact")]}
    s.update(kw)
    return s


class Rules(unittest.TestCase):
    def test_every_show_is_consistent(self):
        """The shipped shows break no rule: shots in time order, cameras within the player's reach, last dust covered."""
        for name, s in showcase.SHOWS.items():
            self.assertEqual([], [p for p in showcase.problems(s) if "no camera launch" not in p], name)

    def test_shot_times_resolve_against_the_impact_and_the_last_dust(self):
        s = show()
        self.assertEqual(36, showcase.resolve("hit-4", s))
        self.assertEqual(145, showcase.resolve("end+5", s))
        self.assertEqual(-2, showcase.resolve("-2", s))
        with self.assertRaises(ValueError):
            showcase.resolve("later", s)

    def test_a_camera_far_from_the_player_is_refused(self):
        """The launch site is 1.26 km from the target: the impact camera cannot film while the player stands there."""
        s = show(shots=[("launch", "-2", "10", "impact")], end_s=0, hit_s=5)
        self.assertTrue(any("blocks from the player" in p for p in showcase.problems(s)), showcase.problems(s))

    def test_the_player_never_moves_inside_a_shot(self):
        s = show(back_s=50)  # moves back to the target 10 s into the impact shot
        self.assertTrue(any("moves during the shot" in p for p in showcase.problems(s)), showcase.problems(s))

    def test_shots_run_in_time_order(self):
        s = show(shots=[("impact", "hit-4", "end+5", "impact"), ("early", "hit-10", "hit-5", "impact")])
        self.assertTrue(any("before the previous shot" in p for p in showcase.problems(s)))

    def test_the_last_shot_reaches_the_last_dust(self):
        s = show(shots=[("impact", "hit-4", "hit+30", "impact")])
        self.assertIn("the last shot ends before the last dust", showcase.problems(s))

    def test_functions_schedule_moves_orders_and_commands_from_the_lead(self):
        s = show(commands=[(-showcase.LEAD_S * 20, "say first"), ("arm", "say armed")], arm_s=3)
        fns = showcase.functions(s)
        lead = showcase.LEAD_S * 20
        self.assertIn("say first", fns["t00000"])
        self.assertTrue(fns["t00000"][0].startswith("tp @a "), "the player goes to the launch site at start")
        self.assertTrue(any(c.startswith("incoming salvo shahed") for c in fns[f"t{lead:05d}"]))
        self.assertIn("say armed", fns[f"t{lead + 60:05d}"])
        self.assertTrue(any(c.startswith("tp @a ") for c in fns[f"t{lead + 240:05d}"]), "back to the target at back_s")
        self.assertIn(f"schedule function raidrig:t{lead:05d} {lead}t append", fns["start"])

    def test_a_show_without_launch_keeps_the_player_at_the_target(self):
        s = show(launch=False, shots=[("impact", "hit-4", "end+5", "impact")])
        self.assertEqual(1, len(showcase.stations(s)))
        self.assertFalse(any(c.startswith("tp ") for lines in showcase.functions(s).values() for c in lines))

    def test_take_ticks_cover_the_last_shot(self):
        s = show()
        self.assertGreaterEqual(showcase.take_ticks(s), (showcase.LEAD_S + 145) * 20)


def nbt_string(s):
    b = s.encode()
    return struct.pack(">H", len(b)) + b


def chunk_nbt(cx, cz, blocks):
    """A minimal 1.21 chunk: one section at y 4 (blocks 64-79) holding `blocks` {(x, y, z) local: name}, the rest air."""
    pal = ["minecraft:air"] + sorted(set(blocks.values()))
    bits = 4
    longs = [0] * (4096 // 16)
    for (x, y, z), name in blocks.items():
        i = ((y - 64) * 16 + z) * 16 + x
        longs[i // 16] |= pal.index(name) << ((i % 16) * bits)
    out = io.BytesIO()
    out.write(b"\x0a" + nbt_string(""))
    out.write(b"\x08" + nbt_string("Status") + nbt_string("minecraft:full"))
    out.write(b"\x09" + nbt_string("sections") + b"\x0a" + struct.pack(">i", 1))
    out.write(b"\x01" + nbt_string("Y") + b"\x04")
    out.write(b"\x0a" + nbt_string("block_states"))
    out.write(b"\x09" + nbt_string("palette") + b"\x0a" + struct.pack(">i", len(pal)))
    for p in pal:
        out.write(b"\x08" + nbt_string("Name") + nbt_string(p) + b"\x00")
    signed = [v - (1 << 64) if v >= 1 << 63 else v for v in longs]
    out.write(b"\x0c" + nbt_string("data") + struct.pack(">i", len(signed)) + struct.pack(f">{len(signed)}q", *signed))
    out.write(b"\x00")  # block_states
    out.write(b"\x00")  # section
    out.write(b"\x0a" + nbt_string("Heightmaps") + b"\x00")
    out.write(b"\x00")
    return out.getvalue()


def write_region(path, chunks):
    """r.0.0.mca with the given {(cx, cz): nbt bytes}."""
    header = bytearray(8192)
    body = bytearray()
    sector = 2
    for (cx, cz), raw in chunks.items():
        data = zlib.compress(raw)
        payload = struct.pack(">i", len(data) + 1) + b"\x02" + data
        payload += b"\0" * (-len(payload) % 4096)
        k = ((cx & 31) + (cz & 31) * 32) * 4
        header[k:k + 4] = (sector << 8 | len(payload) // 4096).to_bytes(4, "big")
        body += payload
        sector += len(payload) // 4096
    with open(path, "wb") as f:
        f.write(header + body)


class Sight(unittest.TestCase):
    def world(self, blocks):
        d = tempfile.mkdtemp()
        os.makedirs(os.path.join(d, "region"))
        write_region(os.path.join(d, "region", "r.0.0.mca"), {(0, 0): chunk_nbt(0, 0, blocks), (1, 0): chunk_nbt(1, 0, {})})
        return map_sight.World(d)

    def test_a_wall_between_hides_and_open_air_does_not(self):
        w = self.world({(8, 66, z): "minecraft:stone" for z in range(16)})
        self.assertEqual("minecraft:stone", w.block(8, 66, 3))
        self.assertIsNone(map_sight.ray(w, (2.5, 66.5, 3.5), (14.5, 70.5, 3.5)), "over the wall")
        hit = map_sight.ray(w, (2.5, 66.5, 3.5), (14.5, 66.5, 3.5))
        self.assertEqual((8, 66, 3, "minecraft:stone"), hit)

    def test_leaves_hide_but_glass_grass_and_water_do_not(self):
        for name, hides in (("minecraft:oak_leaves", True), ("minecraft:glass_pane", False), ("minecraft:short_grass", False),
                            ("minecraft:water", False), ("minecraft:grass_block", True)):
            w = self.world({(8, 66, 3): name})
            hit = map_sight.ray(w, (2.5, 66.5, 3.5), (14.5, 66.5, 3.5))
            self.assertEqual(hides, hit is not None, name)

    def test_a_chunk_the_save_lacks_is_unknown_not_clear(self):
        w = self.world({})
        hit = map_sight.ray(w, (2.5, 66.5, 3.5), (40.5, 66.5, 3.5))
        self.assertEqual("unknown", hit[0])

    def test_the_target_surface_itself_does_not_hide_it(self):
        """A point on a roof: the roof block under it is the target, not a block in the way."""
        w = self.world({(8, 66, 3): "minecraft:stone"})
        rep = map_sight.sight_report(w, (2.5, 70.5, 3.5), [("roof", (8.5, 67.2, 3.5))])
        self.assertIsNone(rep["roof"])


if __name__ == "__main__":
    unittest.main()
