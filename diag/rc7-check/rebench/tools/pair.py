# /// script
# dependencies = ["pillow"]
# ///
"""pair.py out.png left.png right.png [label_left label_right]: two frames side by side with a small caption."""
import sys
from PIL import Image, ImageDraw
out, l, r = sys.argv[1:4]
labels = sys.argv[4:6] if len(sys.argv) > 5 else ['vanilla', 'shaders']
a, b = Image.open(l).convert('RGB'), Image.open(r).convert('RGB').resize(Image.open(l).size)
w = Image.new('RGB', (a.width * 2 + 8, a.height), 'black'); w.paste(a, (0, 0)); w.paste(b, (a.width + 8, 0))
d = ImageDraw.Draw(w)
for i, t in enumerate(labels): d.rectangle((i * (a.width + 8), 0, i * (a.width + 8) + 8 * len(t) + 10, 18), fill='black'); d.text((i * (a.width + 8) + 5, 3), t, fill='white')
w.save(out)
