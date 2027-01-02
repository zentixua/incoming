# frame to frame change against its neighbours: a jump or flicker stands out
import sys,glob,numpy as np
from PIL import Image
for d in sys.argv[1:]:
    for p in "ab":
        f=sorted(glob.glob(f"{d}/{p}-*.png")); a=[np.asarray(Image.open(x).convert("L").resize((240,360)),float) for x in f]
        D=np.array([np.abs(y-x).mean() for x,y in zip(a,a[1:])]); m=np.array([np.median(D[max(0,i-4):i+5]) for i in range(len(D))]); r=D/np.maximum(m,.05); k=np.argsort(-r)[:3]
        print(d,p,len(f),"mean %.2f"%D.mean(),"worst:"," ".join(f"{f[i+1][-8:-4]} x{r[i]:.2f}" for i in k))
