import sys,numpy as np
from PIL import Image,ImageDraw
def jump(d,lo=0,hi=1177):
    a=[np.asarray(Image.open(f"{d}/f-{k:04d}.png").convert("L").resize((240,240)),float) for k in range(lo,hi)]
    D=np.array([np.abs(y-x).mean() for x,y in zip(a,a[1:])]); m=np.array([np.median(D[max(0,i-4):i+5]) for i in range(len(D))]); r=D/np.maximum(m,.05); r[max(0,695-lo-5):695-lo+5]=0; k=np.argsort(-r)[:3]
    return " ".join(f"{i+1+lo} x{r[i]:.2f}" for i in k)
N=[("15kt-ground","u15g/15-0"),("1kt-ground","u1g/1-0"),("100kt-ground","u100g/100-0"),("1Mt-ground","u1000g/1000-0"),("15kt-air","u15a/15-592"),("1kt-air","u1a/1-240"),("100kt-air","u100a/100-1114"),("1Mt-air","u1000a/1000-2400")]
T=[2,4,6,9,12,16,20,24,30,45,60,90,120,150]; S=200; o=Image.new("RGB",(S*len(T),(2*S+8)*8))
for y,(n,d) in enumerate(N):
    print(n,jump(d+"-film"),"| before",jump("../last-stem/"+d+"-film") if 1 else "",flush=True)
    for x,t in enumerate(T):
        k=round((t-1)*24) if t<30 else 696+round((t-30)*4)
        for z,p in enumerate(("../last-stem/"+d+"-film",d+"-film")):
            i=Image.open(f"{p}/f-{k:04d}.png").convert("RGB").resize((S,S),Image.LANCZOS)
            if x==0: ImageDraw.Draw(i).text((4,4),n+(" before" if z==0 else " after"),fill=(160,0,0))
            if y==0 and z==0: ImageDraw.Draw(i).text((S-34,4),f"{t} s",fill=(0,0,0))
            o.paste(i,(x*S,y*(2*S+8)+z*S))
o.save("sheet.png")
