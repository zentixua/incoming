# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "warp-lang", "pillow"]
# ///
"""A plain picture of the solved cloud from the side: sun, its shade in the cloud, the sky's light; nothing is added to the form.

  uv run tools/nuke_solve/look.py <air-*.npz> <out.png>        solve.py draws the same by itself every half second
"""
import numpy as np
import warp as wp


@wp.func
def tap(v: wp.array3d(dtype=float), p: wp.vec3):
    i = int(wp.floor(p[0]))
    j = int(wp.floor(p[1]))
    k = int(wp.floor(p[2]))
    if i < 0 or j < 0 or k < 0 or i + 1 >= v.shape[0] or j + 1 >= v.shape[1] or k + 1 >= v.shape[2]:
        return 0.0
    x = p[0] - float(i)
    y = p[1] - float(j)
    z = p[2] - float(k)
    return ((v[i, j, k] * (1.0 - z) + v[i, j, k + 1] * z) * (1.0 - y) + (v[i, j + 1, k] * (1.0 - z) + v[i, j + 1, k + 1] * z) * y) * (1.0 - x) + (
        (v[i + 1, j, k] * (1.0 - z) + v[i + 1, j, k + 1] * z) * (1.0 - y) + (v[i + 1, j + 1, k] * (1.0 - z) + v[i + 1, j + 1, k + 1] * z) * y) * x


@wp.kernel
def mix(gas: wp.array3d(dtype=float), dust: wp.array3d(dtype=float), h: float, kg: float, kd: float, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    o[i, j, k] = h * (kg * wp.max(0.0, gas[i, j, k]) + kd * wp.max(0.0, dust[i, j, k]))


@wp.kernel
def shade(v: wp.array3d(dtype=float), d: wp.vec3, n: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = wp.vec3(float(i), float(j), float(k))
    s = float(0.0)
    for q in range(1, n):
        p = p + d
        s += tap(v, p)
        if s > 40.0:
            break
    o[i, j, k] = s


@wp.kernel
def view(v: wp.array3d(dtype=float), dust: wp.array3d(dtype=float), sun: wp.array3d(dtype=float), sky: wp.array3d(dtype=float), kd: float, h: float,
         px: float, hi: int, img: wp.array2d(dtype=wp.vec3)):
    r, c = wp.tid()
    x = float(v.shape[0]) * 0.5 - 0.5 + (float(c) + 0.5 - 0.5 * float(img.shape[1])) * px / h
    z = (float(hi - r) - 0.5) * px / h - 0.5
    T = float(1.0)
    col = wp.vec3(0.0, 0.0, 0.0)
    for y in range(2 * v.shape[1]):
        p = wp.vec3(x, 0.5 * float(y), wp.max(z, 0.0))
        e = 0.5 * tap(v, p)
        if e > 1.0e-5:
            a = 1.0 - wp.exp(-e)
            m = wp.clamp(0.5 * h * kd * tap(dust, p) / e, 0.0, 1.0)
            body = wp.vec3(0.95, 0.93, 0.90) * (1.0 - m) + wp.vec3(0.74, 0.66, 0.57) * m
            s = tap(sun, p)
            k = tap(sky, p)
            # once and many times scattered light (two terms, as is usual for clouds)
            l = wp.vec3(1.0, 0.95, 0.85) * (0.85 * wp.exp(-s) + 0.25 * wp.exp(-0.12 * s)) + wp.vec3(0.40, 0.47, 0.66) * (0.35 + 0.65 * wp.exp(-0.25 * k))
            col += T * a * wp.cw_mul(l, body)
            T *= 1.0 - a
            if T < 0.004:
                break
    g = wp.clamp(float(hi - r) / float(hi), 0.0, 1.0)
    back = wp.vec3(0.80, 0.86, 0.88) * (1.0 - g) + wp.vec3(0.50, 0.66, 0.84) * g
    img[r, c] = col + T * back


def draw(gas, dust, h, wide, tall, size, kg=1.0, kd=113.0):
    """gas and dust in kg/m3 as Warp arrays; a picture of wide by tall metres, size pixels wide."""
    px = wide / size
    rows = int(round(tall / px))
    n = gas.shape
    v, sun, sky = (wp.zeros(n, dtype=float) for _ in range(3))
    wp.launch(mix, n, [gas, dust, h, kg, kd, v])
    d = np.array([0.72, -0.35, 0.60])   # the sun right, a little to the viewer, 37 degrees up, as on the film
    wp.launch(shade, n, [v, wp.vec3(*(d / np.linalg.norm(d))), 80, sun])
    wp.launch(shade, n, [v, wp.vec3(0.0, 0.0, 1.0), 40, sky])
    img = wp.zeros((rows, size), dtype=wp.vec3)
    wp.launch(view, (rows, size), [v, dust, sun, sky, kd, h, px, rows, img])
    return (np.clip(img.numpy(), 0, 1) ** (1 / 1.25) * 255).astype(np.uint8)


if __name__ == "__main__":
    import sys
    from PIL import Image
    wp.config.quiet = True
    z = np.load(sys.argv[1])
    w = float(sys.argv[3]) if len(sys.argv) > 3 else 3000.0
    rho = z["rho"].astype(np.float32) + z["rho0"]
    a = [wp.array(z[k].astype(np.float32) * rho, dtype=float) for k in ("gas", "dust")]
    Image.fromarray(draw(*a, float(z["h"]), w, 1.3 * w, 600)).save(sys.argv[2])
