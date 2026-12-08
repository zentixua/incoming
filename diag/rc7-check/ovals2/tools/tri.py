# /// script
# dependencies = ["pillow"]
# ///
"""tri.py out.png x0 y0 x1 y1 label=a.png ...: crops of the same box side by side, ×2, labelled."""
import sys
from PIL import Image, ImageDraw
out = sys.argv[1]; x0, y0, x1, y1 = map(int, sys.argv[2:6])
items = [a.split("=", 1) for a in sys.argv[6:]]
crops = [(l, Image.open(p).convert("RGB").crop((x0, y0, x1, y1))) for l, p in items]
w, h = crops[0][1].size
im = Image.new("RGB", (len(crops) * (w + 6) - 6, h), "black")
for i, (l, c) in enumerate(crops):
    im.paste(c, (i * (w + 6), 0))
im = im.resize((im.width * 2, im.height * 2), Image.NEAREST)
d = ImageDraw.Draw(im)
for i, (l, c) in enumerate(crops):
    d.rectangle((i * (w + 6) * 2, 0, i * (w + 6) * 2 + 7 * len(l) + 10, 16), fill="black"); d.text((i * (w + 6) * 2 + 5, 3), l, fill="white")
im.save(out)
