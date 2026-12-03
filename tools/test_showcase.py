"""tools/showcase.py without a game: the take, the film plan, the clip's cut, stills and legend (CI, rig job)."""
import json
import os
import re
import sys
import tempfile
import unittest
from argparse import Namespace

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import raid_rig  # noqa: E402
import showcase as sc  # noqa: E402

# weapons the mod's command parses (WeaponType.parse) and those that fly operator waypoints (strikes.md notes)
WEAPONS = {"drone", "shahed", "missile", "bunker", "rocket", "grad", "loiter", "lancet"}
NO_VIA = {"rocket", "grad"}


def read(path):
    with open(path, encoding="utf-8") as f:
        return f.read()


def facts(s, launch=4000):
    return {"launch": launch, "hit": launch + round(s.est_flight_s * 20), "ground": {"target": 71, "launcher": 66}}


class Take(unittest.TestCase):
    def test_orders_parse_and_ballistic_weapons_take_no_waypoints(self):
        for s in sc.SHOWCASES.values():
            for cmd in s.strike:
                m = re.fullmatch(r"incoming salvo (\w+) (\d+) (\d+) at (-?\d+) (-?\d+) from (-?\d+) (-?\d+)((?: via -?\d+ -?\d+)*)", cmd)
                self.assertIsNotNone(m, cmd)
                self.assertIn(m.group(1), WEAPONS, cmd)
                if m.group(1) in NO_VIA:
                    self.assertEqual(m.group(8), "", cmd)
                self.assertLessEqual(m.group(8).count("via"), 5, cmd)

    def test_steps_launch_once_then_wait_for_the_blast_and_leave_after_the_tail(self):
        for s in sc.SHOWCASES.values():
            steps = sc.take_commands(s)
            self.assertEqual(steps.count("function showcase:start"), 1, s.name)
            i, j, k = steps.index("function showcase:start"), steps.index("wait:blast"), steps.index("function showcase:hit")
            self.assertLess(i, j)
            self.assertEqual(k, j + 1)
            self.assertEqual(steps[-1], "leave")
            self.assertGreaterEqual(int(steps[-2].split(":")[1]), s.tail_s * 20, s.name)
            self.assertLess(steps.index("function showcase:probe_target"), i)
            if s.launcher:
                self.assertLess(steps.index("function showcase:probe_launcher"), i)

    def test_the_recorder_holds_the_launcher_and_the_target(self):
        """Render distance 12 (192 blocks): near sites from the midpoint, far ones in turn, back at the target before the hit."""
        for s in sc.SHOWCASES.values():
            steps = sc.take_commands(s)
            tps = [(i, tuple(map(int, st.split()[2:5:2]))) for i, st in enumerate(steps) if st.startswith("tp @s")]
            self.assertTrue(tps, s.name)
            last_before_blast = [p for i, p in tps if i < steps.index("wait:blast")][-1]
            self.assertLess(sc.dist(last_before_blast, s.target), 150, s.name)
            if s.launcher:
                at_launch = [p for i, p in tps if i < steps.index("function showcase:start")][-1]
                self.assertLess(sc.dist(at_launch, s.launcher), 150, s.name)
        self.assertTrue(sc.far_apart(sc.SHOWCASES["grad"]))
        self.assertFalse(sc.far_apart(sc.SHOWCASES["shahed"]))

    def test_datapack_writes_every_function_the_steps_call(self):
        for s in sc.SHOWCASES.values():
            with tempfile.TemporaryDirectory() as w:
                sc.datapack(w, s)
                fn = os.path.join(w, "datapacks", "showcase", "data", "showcase", "function")
                called = {st.split(":")[1] for st in sc.take_commands(s) if st.startswith("function showcase:")}
                for name in called:
                    self.assertTrue(os.path.exists(os.path.join(fn, name + ".mcfunction")), (s.name, name))
                self.assertIn(s.strike[0], read(os.path.join(fn, "start.mcfunction")))
                self.assertEqual(json.loads(read(os.path.join(w, "datapacks", "showcase", "pack.mcmeta")))["pack"]["pack_format"], 48)

    def test_take_facts_read_replay_ticks_and_ground(self):
        text = ("[12:00:01] [Render thread/INFO] [minecraft/ChatComponent]: [System] [CHAT] SHOWCASE ground target 71\n"
                "… SHOWCASE ground launcher 66\n… SHOWCASE start 128400\n… SHOWCASE hit 129310\n")
        f = sc.take_facts(text, 124000)
        self.assertEqual(f, {"launch": 4400, "hit": 5310, "ground": {"target": 71, "launcher": 66}})
        self.assertIsNone(sc.take_facts("SHOWCASE start 5", 0)["hit"])


class Film(unittest.TestCase):
    def test_shots_cover_launch_and_the_dust_and_do_not_overlap(self):
        for s in sc.SHOWCASES.values():
            f = facts(s)
            ps = sc.parts(s, f)
            hit = ps[-1]
            self.assertEqual(hit[0], "hit")
            self.assertLessEqual(hit[1] + sc.TRIM_S * 20, f["hit"] - s.approach_s * 20 + 1)
            self.assertEqual(hit[2], f["hit"] + s.tail_s * 20)
            if s.launcher:
                launch = ps[0]
                self.assertEqual(launch[0], "launch", s.name)
                self.assertEqual(launch[1] + sc.TRIM_S * 20, f["launch"] - sc.PRE_S * 20)
                self.assertLessEqual(launch[2], hit[1] + sc.TRIM_S * 20)
            else:
                self.assertEqual(len(ps), 1)

    def test_a_short_flight_drops_the_launch_shot_rather_than_overlap(self):
        s = sc.SHOWCASES["missile"]
        f = {"launch": 4000, "hit": 4000 + 20 * 4, "ground": {}}
        self.assertEqual([p[0] for p in sc.parts(s, f)], ["hit"])

    def test_plan_reads_as_replayscan_expects(self):
        for s in sc.SHOWCASES.values():
            plan = sc.film_plan(s, "/r.zip", "/film", facts(s), (sc.DAY, sc.DUSK))
            self.assertEqual((plan["width"], plan["height"], plan["fps"]), (1280, 720, 30))
            names = [sh["name"] for sh in plan["shots"]]
            self.assertEqual(len(names), len(set(names)))
            for sh in plan["shots"]:
                self.assertIn(sh["time"], (sc.DAY, sc.DUSK))
                self.assertLess(sh["a"], sh["b"])
                for c in sh["cameras"]:
                    self.assertIn(c["kind"], ("fixed", "tripod"))
                    if c["kind"] == "fixed":
                        self.assertEqual(len(c["eye"]), 3)
                        self.assertEqual(len(c["aim"]), 3)
                        self.assertIsInstance(c["rise"], list)
                    else:
                        self.assertEqual(len(c["around"]), 3)
                        self.assertAlmostEqual(c["heading"][0] ** 2 + c["heading"][1] ** 2, 1, places=3)
                for k in sh["subject"]["keys"]:
                    self.assertTrue(sh["a"] <= k["t"] <= sh["b"], sh["name"])
                    self.assertEqual(len(k["pos"]), 3)
                self.assertEqual(sh["need"]["keys"], 1 if sh["subject"]["keys"] else 0)

    def test_the_proven_cameras_come_first_and_heights_follow_the_ground(self):
        s = sc.SHOWCASES["shahed"]
        plan = sc.film_plan(s, "/r.zip", "/film", facts(s))
        launch, hit = plan["shots"]
        self.assertEqual(launch["cameras"][0]["aim"], list(sc.BEACH_CAM["aim"]))
        self.assertEqual(hit["cameras"][0]["aim"], list(sc.BLOCK_CAM["aim"]))
        self.assertEqual(hit["subject"]["keys"][0]["pos"][1], 72)
        self.assertEqual(launch["subject"]["keys"][0]["pos"][1], 67)

    def test_stills_fall_at_their_seconds_inside_the_clip(self):
        for s in sc.SHOWCASES.values():
            f = facts(s)
            ps = sc.parts(s, f)
            length = sum((b - a) / 20 - sc.TRIM_S for _, a, b, _, _ in ps)
            shots = sc.stills(s, f)
            self.assertTrue(shots, s.name)
            for stem, at in shots:
                self.assertTrue(0 <= at < length, (stem, at))
            hit_at = dict(shots)[f"{s.name}-hit+1s"]
            # the hit's second in the clip: the launch part, then the approach
            launch_len = (ps[0][2] - ps[0][1]) / 20 - sc.TRIM_S if len(ps) > 1 else 0
            self.assertAlmostEqual(hit_at, launch_len + s.approach_s + 1, places=2)
            if s.launcher:
                self.assertAlmostEqual(dict(shots)[f"{s.name}-launch+0.5s"], sc.PRE_S + 0.5, places=2)


class Clip(unittest.TestCase):
    def test_compose_trims_each_export_and_limits_the_sound(self):
        cmd = sc.compose(["a.mkv", "b.mkv"], "out.mp4")
        graph = cmd[cmd.index("-filter_complex") + 1]
        self.assertIn(f"[0:v]trim=start={sc.TRIM_S}", graph)
        self.assertIn(f"[1:a]atrim=start={sc.TRIM_S}", graph)
        self.assertIn("concat=n=2:v=1:a=1", graph)
        self.assertIn("alimiter=limit=0.84", graph)
        self.assertEqual(cmd[-1], "out.mp4")
        self.assertIn("30", cmd[cmd.index("-r") + 1])

    def test_legend_is_one_russian_line_per_clip_and_reruns_replace_their_own(self):
        for s in sc.SHOWCASES.values():
            for day in (sc.DAY, sc.DUSK):
                line = sc.legend_line(s, day)
                self.assertNotIn("\n", line)
                self.assertRegex(line, "[а-яА-Я]")
                self.assertNotIn("Shahed", line)
        with tempfile.TemporaryDirectory() as out:
            sc.write_legend(out, {"shahed.mp4": "один", "grad.mp4": "два"})
            sc.write_legend(out, {"shahed.mp4": "три"})
            lines = read(os.path.join(out, "legend.txt")).splitlines()
            self.assertEqual(lines, ["grad.mp4 — два", "shahed.mp4 — три"])

    def test_jobs_wait_for_the_gpu_and_pass_the_variant(self):
        a = Namespace(root="/r", out="/o", jar="ci:abc", shaders=True, shaderpack="Photon", dusk=True, look=False, reuse=False)
        cmd = sc.job_cmd(a, "grad")
        self.assertEqual(cmd[1:6], ["--gpu", "--wait", "--full", "--acceptance", "showcase-grad"])
        tail = cmd[cmd.index("--") + 1:]
        for x in ("inside-run", "grad", "--shaders", "Photon", "--dusk", "ci:abc"):
            self.assertIn(x, tail)

    def test_raid_clips_name_raid_rig_shots(self):
        names = [s[0] for s in raid_rig.shots(sc.RAID_VIEW, False)]
        self.assertEqual(sorted(names), sorted(c[0] for c in sc.RAID_CLIPS))
        self.assertTrue(any(c[1].endswith("dusk") for c in sc.RAID_CLIPS))
        self.assertEqual(raid_rig.SHAHEDS + raid_rig.GRADS + raid_rig.MISSILES, 150)


class ShaderPack(unittest.TestCase):
    def test_the_named_pack_is_chosen_and_vanilla_turns_shaders_off(self):
        with tempfile.TemporaryDirectory() as d:
            os.makedirs(os.path.join(d, "shaderpacks"))
            os.makedirs(os.path.join(d, "config"))
            for f in ("ComplementaryReimagined_r5.zip", "photon_v1.2a.zip"):
                open(os.path.join(d, "shaderpacks", f), "w").close()
            open(os.path.join(d, "options.txt"), "w").write("fullscreen:true\nrenderDistance:32\n")
            props = os.path.join(d, "config", "iris.properties")
            open(props, "w").write("enableShaders=false\nshaderPack=ComplementaryReimagined_r5.zip\n")
            raid_rig.options(d, True, "Photon")
            text = read(props)
            self.assertIn("enableShaders=true", text)
            self.assertIn("shaderPack=photon_v1.2a.zip", text)
            self.assertIn("fullscreen:false", read(os.path.join(d, "options.txt")))
            raid_rig.options(d, False, None)
            self.assertIn("enableShaders=false", read(props))
            with self.assertRaises(SystemExit):
                raid_rig.options(d, True, "zip")


if __name__ == "__main__":
    unittest.main()
