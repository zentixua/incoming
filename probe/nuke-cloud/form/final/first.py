import sys
from PIL import Image, ImageDraw
import glob
M=[2,3,4,6,9]; rows=[]
def lab(i,t): ImageDraw.Draw(i).text((4,3),t,fill=(255,255,255)); return i
for n,d in (("joined4","../joined4/show1"),("joined5","../joined5/fh1")):
    r=[]
    for m in M:
        k=round((m-1)*12)
        try: r.append(lab(Image.open(f"{d}/c-{k:04d}.jpg").resize((380,380)),f"{n} {m} s"))
        except Exception: r.append(Image.new("RGB",(380,380)))
    rows.append(r)
for t in sys.argv[2:]: rows.append([lab(Image.open(f"{t}/15-0-{m}-close.png").convert("RGB").resize((380,380)),f"{t} {m} s") for m in M])
o=Image.new("RGB",(380*5,380*len(rows)))
for q,r in enumerate(rows):
    for k,i in enumerate(r): o.paste(i,(k*380,q*380))
o.save(sys.argv[1])
