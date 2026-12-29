"""A take of a wave: numbered frames and the camera they were seen by.

A folder holds 000.png, 001.png ... and camera.json:
  fps, distance (eye to burst, m), speed (of the front, m/s), passes (when the front meets the eye, s after frame 0), crest (m), throw (s, a crest over the speed the dust is thrown up with),
  focal (pixels at a width of 1920), centre [x, y], turn: per frame a 3x3 matrix, world to right, down, ahead; eye: per frame x, y, z.
The world: x from the eye to the burst, y up, z to the right, metres, the ground at 0. Frames are taken 1920 wide.
"""
import json
import pathlib

import cv2
import numpy as np

cv2.setNumThreads(1)


class Take:
    def __init__(self, folder):
        self.path = pathlib.Path(folder)
        c = json.loads((self.path / "camera.json").read_text())
        self.fps, self.distance, self.speed, self.passes = c["fps"], c["distance"], c["speed"], c["passes"]
        self.crest, self.throw, self.f, self.centre = c["crest"], c["throw"], c["focal"], np.array(c["centre"], float)
        self.turn, self.at = np.array(c["turn"]), np.array(c["eye"])
        self.count = len(self.turn)
        self.kept = {}

    def frame(self, j):
        if j not in self.kept:
            image = cv2.imread(str(self.path / f"{j:03d}.png"))
            self.kept[j] = cv2.resize(image, (1920, round(image.shape[0] * 1920 / image.shape[1])), interpolation=cv2.INTER_CUBIC)
        return self.kept[j]

    @property
    def height(self):
        return self.frame(0).shape[0]

    def grey(self, j):
        return cv2.cvtColor(self.frame(j), cv2.COLOR_BGR2GRAY)

    def time(self, j):
        return j / self.fps

    def eye(self, j):
        return float(np.interp(j, np.arange(self.count), self.at[:, 1]))

    def turned(self, j):
        i = int(np.clip(np.floor(j), 0, self.count - 1))
        k = min(i + 1, self.count - 1)
        return self.turn[i] * (1 - j + i) + self.turn[k] * (j - i)

    def pixel(self, j, azimuth, down):
        """Where a direction is seen: azimuth right of the burst, tangent under the horizon."""
        a, v = np.broadcast_arrays(azimuth, down)
        c = np.stack([np.cos(a), -v, np.sin(a)], -1) @ self.turned(j).T
        return self.centre[0] + self.f * c[..., 0] / c[..., 2], self.centre[1] + self.f * c[..., 1] / c[..., 2]

    def ray(self, j, xy):
        """Directions of pixels in the world, 1 m ahead of the lens."""
        return np.c_[(np.asarray(xy) - self.centre) / self.f, np.ones(len(xy))] @ self.turned(j)

    def front(self, j, azimuth):
        """How far the front stands from the eye in a direction, m."""
        r = self.distance - self.speed * (self.passes - self.time(j))
        b = self.distance * np.cos(azimuth)
        return b - np.sqrt(np.maximum(b * b - self.distance**2 + r * r, 0))

    def age(self, j, points):
        """Seconds since the front came to places."""
        return self.time(j) - self.passes + (self.distance - np.hypot(self.distance - points[..., 0], points[..., 2])) / self.speed

    def frames(self, far, near):
        """The frames in which the front runs from so many crests before the eye to so many."""
        t = self.passes - np.array([far, near]) * self.crest / self.speed
        return range(max(int(np.ceil(t[0] * self.fps)), 0), min(int(t[1] * self.fps) + 1, self.count))
