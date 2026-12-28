# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy", "pillow", "opencv-python-headless"]
# ///
"""fingerprint.py on synthetic takes whose answer is known. Run: uv run tools/test_fingerprint.py"""

from __future__ import annotations

import contextlib
import io
import json
import sys
import tempfile
import unittest
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent))
import fingerprint  # noqa: E402

W, H, FPS, SECONDS = 480, 256, 24, 2
SPOT = np.s_[64:192, 320:448]


def lumps(seed: int, h: int, w: int) -> np.ndarray:
    noise = np.random.default_rng(seed).normal(size=(h, w)).astype("f4")
    out = sum(cv2.GaussianBlur(noise, (0, 0), s) * s for s in (2, 5, 12))
    return np.clip(128 + 45 * out / out.std(), 0, 255)


DRIFT = lumps(3, H, W + 2 * FPS * SECONDS)
CLOUD = lumps(5, H, W)


def drift(k: float) -> np.ndarray:
    """Lumps of several sizes over the whole picture, drifting to the right 2 px a frame of 24."""
    f = cv2.warpAffine(DRIFT, np.array([[1, 0, 2.0 * (k - FPS * SECONDS)], [0, 1, 0]]), (W, H))
    return np.dstack([f * 0.8, f * 0.9, f]).astype("u1")


def spot(value):
    def spoil(f, k):
        if k >= 24:
            f[SPOT] = value
        return f

    return spoil


def cloud(mark=None):
    """An even sky; from the 12th frame on a round lumpy cloud stands in it."""

    def frame(k: float) -> np.ndarray:
        f = np.full((H, W, 3), (200, 160, 130), "u1")
        if k < 12:
            return f
        y, x = np.mgrid[:H, :W]
        body = CLOUD * 0.4 + 30
        inside = np.hypot(x - 240, y - 128) < 112
        if mark == "repeat":
            body = np.tile(body[:32, :32], (H // 32, W // 32))
        if mark == "cut":
            inside &= y < 150
        if mark == "hole":
            inside &= np.hypot(x - 240, y - 128) > 14
        soft = cv2.GaussianBlur(inside.astype("f4"), (0, 0), 0.7 if mark == "cut" else 3)[..., None]
        return np.uint8(f * (1 - soft) + body[..., None] * soft)

    return frame


def standing(foot, scale=1.0, at=0):
    """A lumpy round cap on a foot `foot` px wide at the bottom, before an even sky."""

    def frame(k: float) -> np.ndarray:
        y, x = np.mgrid[:H, :W]
        x, y = (x - 240 - at) / scale, (y - H) / scale + H
        inside = (np.hypot(x - 0, y - 100) < 60) | ((y > 100) & (abs(x) < foot / 2))
        f = np.full((H, W, 3), (200, 160, 130), "u1")
        soft = cv2.GaussianBlur(inside.astype("f4"), (0, 0), 1.5)[..., None]
        return np.uint8(f * (1 - soft) + (CLOUD * 0.4 + 30)[..., None] * soft)

    return frame


class FingerprintTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        self.addCleanup(self.tmp.cleanup)

    def write(self, name, scene=drift, spoil=lambda f, k: f, lead=0, fps=FPS):
        path = str(self.dir / f"{name}.avi")
        v = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"MJPG"), fps, (W, H))
        for k in np.arange(-lead, SECONDS * fps) * FPS / fps:
            v.write(spoil(scene(max(k, 0)), k))
        v.release()
        return path

    def run_tool(self, our, *more, at=1.0):
        out = self.dir / "out"
        with contextlib.redirect_stdout(io.StringIO()):
            code = fingerprint.main([our, "--at", str(at), "--window=-0.7,0.7", "--width", str(W), "--out", str(out), *more])
        self.assertEqual(0, code)
        self.assertTrue(list(out.glob("at_*.jpg")))
        return json.loads((out / "found.json").read_text())

    def assertAtSpot(self, w):
        x0, y0, x1, y1 = w["box"]
        self.assertTrue(x0 < 448 and x1 > 320 and y0 < 192 and y1 > 64, w)
        self.assertGreaterEqual(w["t"][0], -0.15)

    def test_a_take_against_itself_is_clean(self):
        ref = self.write("ref")
        late = self.write("late", lead=12)
        found = self.run_tool(ref, "--ref", ref, "--ref-at", "1", "--before", ref)
        self.assertEqual({"by itself": [], "ref": [], "before": []}, found)
        self.assertEqual([], self.run_tool(late, "--ref", ref, "--ref-at", "1", at=1.5)["ref"])

    def test_frame_rate_is_no_difference(self):
        ref = self.write("ref")
        for fps in (30, 60):
            for found in self.run_tool(self.write("rate", fps=fps), "--ref", ref, "--ref-at", "1").values():
                self.assertLess(sum(w["weight"] for w in found), 20, (fps, found[:3]))

    def test_too_much_and_too_little_are_both_found(self):
        ref, bright = self.write("ref"), self.write("bright", spoil=spot(210))
        for our, other in ((bright, ref), (ref, bright)):
            for name, more in (("ref", ("--ref", other, "--ref-at", "1")), ("before", ("--before", other))):
                w = self.run_tool(our, *more)[name][0]
                self.assertAtSpot(w)
                self.assertGreater(w["weight"], 100)

    def test_blur_is_told_as_texture(self):
        ref = self.write("ref")
        soft = self.write("soft", spoil=lambda f, k: cv2.GaussianBlur(f, (0, 0), 4))
        self.assertIn("texture", {w["what"] for w in self.run_tool(soft, "--ref", ref, "--ref-at", "1")["ref"]})

    def test_flicker_jump_and_vanish_need_no_reference(self):
        def blink(f, k):
            f[SPOT] = f[SPOT] * (0.9 if k % 2 else 1)
            return f

        found = self.run_tool(self.write("blink", spoil=blink))["by itself"]
        w = next(w for w in found if w["what"] == "flicker")
        self.assertTrue(w["box"][0] < 448 and w["box"][2] > 320, w)
        found = self.run_tool(self.write("pop", spoil=spot(210)))["by itself"]
        self.assertLessEqual({"jump", "vanish"}, {w["what"] for w in found})

    def test_one_frame_off_is_a_jump(self):
        def black(f, k):
            return f * 0 if k == 24.4 else f

        for scene in (drift, lambda k: drift(0)):
            found = self.run_tool(self.write("glitch", scene=scene, spoil=black, fps=60))["by itself"]
            self.assertIn("jump", {w["what"] for w in found})

    def test_fast_motion_is_no_fault(self):
        wide = lumps(9, H, 1400)
        for step, fps in ((4, 30), (8, 60)):  # px a frame: 240 and 960 px a second at the usual width
            take = self.write("fast", fps=fps, scene=lambda k: np.dstack([wide[:, int(k * fps / FPS + 0.5) * step :][:, :W]] * 3).astype("u1"))
            found = [w for w in self.run_tool(take)["by itself"] if w["what"] != "vanish"]
            self.assertLess(sum(w["weight"] for w in found), 5, (step, fps, found[:3]))

    def test_shape_faults_in_the_effect_alone(self):
        for mark, told in ((None, set()), ("cut", {"line"}), ("repeat", {"repeat"}), ("hole", {"hole"})):
            found = self.run_tool(self.write("cloud", scene=cloud(mark)), "--empty", "0.1")["by itself"]
            self.assertEqual(told, {w["what"] for w in found} & {"line", "repeat", "hole"}, mark)

    def test_a_wide_foot_is_told_as_form(self):
        ref = self.write("ref", scene=standing(40))
        body = ("--body", "0,0,1,1", "--ref", ref, "--ref-at", "1", "--ref-body", "0,0,1,1")
        w = self.run_tool(self.write("pear", scene=standing(100)), *body)["form ref"][0]
        self.assertEqual(("wider", [70, 100]), (w["what"], w["box"]))
        found = self.run_tool(self.write("moved", scene=standing(40, 0.8, 50)), *body)["form ref"]
        self.assertLess(sum(w["weight"] for w in found), 2, found)
        self.assertTrue((self.dir / "out" / "form.jpg").exists())
        even = self.write("even", scene=lambda k: np.full((H, W, 3), (200, 160, 130), "u1"))
        self.assertEqual("no body", self.run_tool(even, *body)["form ref"][0]["what"])

    def test_the_whole_life_beside_a_slower_reference(self):
        def growing(pace):
            return lambda k: standing(100 if k / pace > 24 else 40)(k)

        def widths(*args):
            told = io.StringIO()
            with contextlib.redirect_stdout(told):
                fingerprint.main([ours, "--life", "0.4,1.6,9", "--body", "0,0,1,1", "--out", str(self.dir / "out"), *args])
            return {tuple(r.split()[:3:2]): r.split("|")[2].split() for r in told.getvalue().splitlines() if r[:1] == " "}

        ours = self.write("fast", scene=growing(1))
        ref = self.write("slow", scene=growing(1.2))
        w = widths("--ref", ref, "--ref-at", "0", "--ref-pace", "1.2", "--ref-body", "0,0,1,1")
        self.assertEqual({(t, n) for t in ("0.40", "1.60") for n in ("ours", "ref")}, set(w))  # none has a ninth second
        self.assertGreater(int(w["1.60", "ours"][-1]), int(w["0.40", "ours"][-1]) + 20)
        for t in ("0.40", "1.60"):
            self.assertAlmostEqual(int(w[t, "ours"][-1]), int(w[t, "ref"][-1]), delta=5)
        self.assertEqual((960, 960), cv2.imread(str(self.dir / "out" / "life.jpg")).shape[:2])
        tall = self.write("tall", scene=lambda k: np.roll(standing(40)(k), -60, 0))
        self.assertNotIn(("1.60", "ref"), widths("--ref", tall, "--ref-at", "0", "--ref-body", "0,0,1,1"))  # out of the picture's top

    def test_frames_in_a_directory_and_a_short_clip(self):
        d = self.dir / "take"
        d.mkdir()
        for k in range(FPS * SECONDS):
            cv2.imwrite(str(d / f"take_{k / FPS - 0.5:.3f}s.png"), spot(210)(drift(k), k))
        w = next(w for w in self.run_tool(str(d), at=0.5)["by itself"] if w["what"] == "jump")
        self.assertAlmostEqual(0, w["t"][0], delta=0.02)  # the 24th frame is 0.5 s by its name
        with self.assertRaises(SystemExit):
            self.run_tool(str(d), at=1.4)
        (d / f"take_{0.5:.3f}s.png").unlink()
        (d / f"take_{0.5 + 1 / FPS:.3f}s.png").unlink()
        with self.assertRaises(SystemExit):
            self.run_tool(str(d), at=0.5)


if __name__ == "__main__":
    unittest.main()
