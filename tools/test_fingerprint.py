# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "scipy", "opencv-python-headless"]
# ///
"""fingerprint.py on synthetic takes whose answer is known. Run: uv run tools/test_fingerprint.py"""

from __future__ import annotations

import json
import sys
import tempfile
import unittest
from pathlib import Path

import cv2
import numpy as np

sys.path.insert(0, str(Path(__file__).resolve().parent / "fingerprint"))
import fingerprint  # noqa: E402

W, H, FPS, N = 480, 256, 24, 48


def scene(k: int, spoil=None) -> np.ndarray:
    """Lumps of several sizes drifting to the right, 2 px a frame."""
    rng = np.random.default_rng(3)
    noise = rng.normal(size=(H, W + 2 * N)).astype("f4")
    lumps = sum(cv2.GaussianBlur(noise, (0, 0), s) * s for s in (2, 5, 12))
    f = np.clip(128 + 45 * lumps / lumps.std(), 0, 255)[:, 2 * (N - k) : 2 * (N - k) + W]
    f = np.dstack([f * 0.8, f * 0.9, f]).astype("u1")
    return spoil(f, k) if spoil else f


def fade(f, k):
    f = f.copy()
    if k >= 24:
        f[64:192, 320:448] = 210  # a region goes flat and bright from the first second on
    return f


class FingerprintTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.dir = Path(self.tmp.name)
        self.ref = self.write("ref", None)

    def tearDown(self):
        self.tmp.cleanup()

    def write(self, name, spoil, lead=0):
        path = str(self.dir / f"{name}.avi")
        v = cv2.VideoWriter(path, cv2.VideoWriter_fourcc(*"MJPG"), FPS, (W, H))
        for k in range(-lead, N):
            v.write(scene(max(k, 0), spoil))
        v.release()
        return path

    def run_map(self, our, at=1.0):
        out = self.dir / "out"
        self.assertEqual(0, fingerprint.main([self.ref, our, "--ref-at", "1", "--our-at", str(at), "--window=-0.7,0.7",
                                              "--width", str(W), "--out", str(out)]))
        self.assertTrue(list(out.glob("map_*.jpg")))
        return json.loads((out / "worst.json").read_text())

    def test_same_take_has_no_difference(self):
        self.assertEqual([], self.run_map(self.ref))

    def test_same_take_on_another_clock_has_no_difference(self):
        self.assertEqual([], self.run_map(self.write("late", None, lead=12), at=1.5))

    def test_spoiled_region_is_found_where_and_when_it_is(self):
        w = self.run_map(self.write("fade", fade))[0]
        x0, y0, x1, y1 = w["box"]
        self.assertTrue(x0 < 448 and x1 > 320 and y0 < 192 and y1 > 64, w)
        self.assertGreaterEqual(w["t"][0], -0.15)

    def test_blur_is_told_as_texture(self):
        worst = self.run_map(self.write("blur", lambda f, k: cv2.GaussianBlur(f, (0, 0), 4)))
        self.assertIn("texture", {w["group"] for w in worst})

    def test_clip_too_short_is_refused(self):
        with self.assertRaises(SystemExit):
            self.run_map(self.ref, at=1.9)


if __name__ == "__main__":
    unittest.main()
