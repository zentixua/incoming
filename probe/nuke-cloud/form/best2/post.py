import numpy as np
from PIL import Image
N=["u15g/15-0","u1g/1-0","u100g/100-0","u1000g/1000-0","u15a/15-592","u1a/1-240","u100a/100-1114","u1000a/1000-2400"]
for n,T in (("young",np.arange(1,13,1.)),("grown",(13,15,17,19,21,23,26,35,50,75,105,135))):
    o=Image.new("RGB",(240*12,240*8))
    for y,p in enumerate(N):
        for x,t in enumerate(T):
            k=round((t-1)*24) if t<30 else 696+round((t-30)*4); o.paste(Image.open(f"{p}-film/f-{k:04d}.png").convert("RGB").resize((240,240),3),(240*x,240*y))
    o.save(f"strip-{n}.png")
