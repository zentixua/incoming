# /// script
# dependencies = ["pillow"]
# ///
"""Before and after of the gallery, drawn from a corner. usage: picture.py out.png dump.txt ..."""
import sys
from PIL import Image, ImageDraw
C = dict(brick=(170, 90, 70), masonry=(140, 140, 140), concrete=(195, 195, 190), boards=(190, 150, 95), log=(110, 80, 50), glass=(170, 215, 235), soil=(120, 150, 80), rock=(120, 120, 125), leaves=(80, 140, 60),
         goods=(150, 110, 160), metal=(215, 215, 225), door=(140, 100, 60), fence=(150, 120, 80), trifle=(240, 200, 80), plant=(100, 170, 70), firm=(40, 30, 60), roof=(150, 60, 50))
def draw(bl, S=5):
    if not bl: return Image.new('RGB', (10, 10))
    full = {b[:3] for b in bl}
    # seen from -z, +x above
    pts = []
    for x, y, z, m in bl:
        if (x + 1, y, z) in full and (x, y + 1, z) in full and (x, y, z - 1) in full: continue
        pts.append((x - z + 0, x, y, z, m))
    sx = lambda x, z: (x + z) * S * .87
    sy = lambda x, y, z: (x - z) * S * .5 - y * S
    X = [sx(x, z) for _, x, y, z, _ in pts]; Y = [sy(x, y, z) for _, x, y, z, _ in pts]
    ox, oy = min(X) - 2 * S, min(Y) - 3 * S
    im = Image.new('RGB', (int(max(X) - ox + 4 * S), int(max(Y) - oy + 4 * S)), (225, 232, 240)); d = ImageDraw.Draw(im)
    for _, x, y, z, m in sorted(pts, key=lambda p: (p[1] - p[3], p[2])):
        P = lambda a, b, c: (sx(x + a, z + c) - ox, sy(x + a, y + b, z + c) - oy); c = C.get(m, (255, 0, 255))
        sh = lambda k: tuple(int(v * k) for v in c)
        d.polygon([P(0, 1, 0), P(1, 1, 0), P(1, 1, 1), P(0, 1, 1)], sh(1.0)); d.polygon([P(0, 0, 0), P(1, 0, 0), P(1, 1, 0), P(0, 1, 0)], sh(.8)); d.polygon([P(1, 0, 0), P(1, 0, 1), P(1, 1, 1), P(1, 1, 0)], sh(.62))
    return im
ims = []
for f in sys.argv[2:]:
    r = [(int(a), int(b), int(c), m, k) for a, b, c, m, k in (l.split() for l in open(f))]
    if not ims or f.rsplit('@')[0] != last: ims.append((f.rsplit('/')[-1].split('@')[0], draw([q[:4] for q in r if q[4] != '2'])))
    last = f.rsplit('@')[0]
    ims.append((f.rsplit('@')[1][:-4] + ' kg', draw([q[:4] for q in r if q[4] != '1'])))
rows = [ims[i:i + 5] for i in range(0, len(ims), 5)]
W = max(sum(i.width + 10 for _, i in r) for r in rows); H = sum(max(i.height for _, i in r) + 22 for r in rows)
o = Image.new('RGB', (W, H), 'white'); d = ImageDraw.Draw(o); y = 0
for r in rows:
    x = 0; h = max(i.height for _, i in r)
    for t, i in r: o.paste(i, (x, y + 18 + h - i.height)); d.text((x + 4, y + 3), t, 'black'); x += i.width + 10
    y += h + 22
o.save(sys.argv[1])
