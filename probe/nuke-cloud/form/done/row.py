import sys
from PIL import Image, ImageDraw
# row.py OUT tags cases marks
o,T,C,M=sys.argv[1],*[v.split() for v in sys.argv[2:5]]; S=int(sys.argv[5]) if len(sys.argv)>5 else 360; H=int(S*1.15); im=Image.new("RGB",(S*len(C)*len(M),H*len(T)))
for r,t in enumerate(T):
    for c,k in enumerate(C):
        for n,m in enumerate(M):
            i=Image.open(f"{t}/{k}-{m}.png").convert("RGB").resize((S,H)); ImageDraw.Draw(i).text((4,3),f"{t} {k} {m}",fill=(255,0,0)); im.paste(i,(S*(c*len(M)+n),r*H))
im.save(o)
