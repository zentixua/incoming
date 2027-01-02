import sys
from PIL import Image, ImageDraw
# sh.py OUT S M row row.. ; row = path-prefix ; or F:name = frames of done's film
o,S,M=sys.argv[1],int(sys.argv[2]),[float(v) for v in sys.argv[3].split(",")]; R=sys.argv[4:]; H=int(S*1.15); im=Image.new("RGB",(S*len(M),H*len(R)))
for y,p in enumerate(R):
    for x,m in enumerate(M):
        try:
            if p[:2]=="F:":
                k=round((m-1)*24) if m<30 else 696+round((m-30)*4); i=Image.open(f"../done/films/{p[2:]}/f-{k:04d}.png").convert("RGB").resize((S,S)); i2=Image.new("RGB",(S,H)); i2.paste(i,(0,H-S)); i=i2
            else: i=Image.open(f"{p}-{m:g}.png").convert("RGB").resize((S,H))
        except Exception: continue
        ImageDraw.Draw(i).text((4,4),f"{p} {m:g}",fill=(255,0,0)); im.paste(i,(x*S,y*H))
im.save(o)
