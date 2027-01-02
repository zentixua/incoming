import numpy as np
from PIL import Image
L=lambda f: np.asarray(Image.open(f).convert("RGB"),float)
for a,b,M,s in (("c/15-0-%s-close.png","../final2/F/15-0-s1-%s-close.png",(2,3,4,6,8,9,10),"fire"),("c/15-0-%s.png","../stem/z/15-0-%s.png",(30,60,100),"stem")):
    for m in M:
        try: x,y=L(a%m),L(b%m); print(s,m,"mean diff %.2f of 255, over 20: %.1f %%"%(np.abs(x-y).mean(),100*(np.abs(x-y).max(2)>20).mean()))
        except Exception as e: print(s,m,e)
I=[Image.open(f"c/15-0-{m}-close.png").resize((330,330)) for m in (3,5,7,9)]; J=[Image.open(f"../final2/F/15-0-s1-{m}-close.png").resize((330,330)) for m in (3,4,6,9)]
K=[Image.open(f"c/15-0-{m}.png").resize((330,380)) for m in (30,60,100)]; Q=[Image.open(f"../stem/z/15-0-{m}.png").resize((330,380)) for m in (30,60,100)]
P=[Image.open(f"c/50-400-{m}-close.png").resize((330,330)) for m in (3,5,7,9)]+[Image.open(f"c/50-400-{m}.png").resize((330,380)) for m in (30,60,100)]
o=Image.new("RGB",(330*7,380*3))
for y,r in enumerate((I+K,J+Q,P)):
    for x,i in enumerate(r): o.paste(i.convert("RGB"),(x*330,y*380))
o.save("check.png")
