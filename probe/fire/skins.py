# /// script
# dependencies = ["pillow"]
# ///
"""Draws char and embers: src/main/resources/assets/together/textures/block/."""
import json, random
from pathlib import Path
from PIL import Image
out = Path(__file__).parent / "src/main/resources/assets/together/textures/block"
rnd = random.Random(3)
def smooth(cells):
    g = [[rnd.random() for _ in range(cells)] for _ in range(cells)]
    def at(x, y):
        u, v = x * cells / 16, y * cells / 16; i, j = int(u), int(v); a, b = u - i, v - j
        p = lambda q, w: g[w % cells][q % cells]
        return (p(i, j) * (1 - a) + p(i + 1, j) * a) * (1 - b) + (p(i, j + 1) * (1 - a) + p(i + 1, j + 1) * a) * b
    return at
big, small = smooth(4), smooth(8)
grain = [[rnd.random() for _ in range(16)] for _ in range(16)]
rank = sorted((.45 * big(x, y) + .25 * small(x, y) + .3 * grain[y][x], x, y) for x in range(16) for y in range(16))
for n, share in ((1, .18), (2, .42), (3, .68), (4, .90)):
    im = Image.new("RGBA", (16, 16)); px = im.load()
    for _, x, y in rank[:int(256 * share)]:
        k = 17 + int(15 * grain[x][y]) + (9 if (x + int(3 * big(x, y))) % 5 == 0 else 0); px[x, y] = (k + 3, k + 1, k, 255)   # cracks along the grain of the wood
    im.save(out / f"char_{n}.png")
# embers live in the cracks of the char; they breathe over eight frames
for n, share in ((1, .05), (2, .12)):
    im = Image.new("RGBA", (16, 16 * 8)); px = im.load(); hot = sorted((abs(small(x, y) - .5) + .07 * grain[y][x], x, y) for x in range(16) for y in range(16))[:int(256 * share)]
    import math
    for f in range(8):
        for i, (_, x, y) in enumerate(hot):
            k = .72 + .28 * math.sin(2 * math.pi * (f / 8 + grain[x][y])); k *= 1 - .45 * i / len(hot); px[x, y + 16 * f] = (int(255 * k), int(112 * k * k), int(24 * k * k), 255)
    im.save(out / f"ember_{n}.png"); (out / f"ember_{n}.png.mcmeta").write_text(json.dumps({"animation": {"frametime": 6, "interpolate": True}}) + "\n")
