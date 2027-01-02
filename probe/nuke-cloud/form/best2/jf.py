import sys,glob,numpy as np; from PIL import Image
for d in sys.argv[1:]:
    f=sorted(glob.glob(d+"/f-*.png")); a=[np.asarray(Image.open(x).convert("L").resize((210,242)),float) for x in f]; D=np.array([np.abs(y-x).mean() for x,y in zip(a,a[1:])]); m=np.array([np.median(D[max(0,i-4):i+5]) for i in range(len(D))]); r=D/np.maximum(m,.05); r[695:697]=0; k=np.argsort(-r)[:3]; print(d,len(f),"mean %.2f"%D.mean()," ".join(f"{f[i+1][-8:-4]} x{r[i]:.2f} ({D[i]:.2f})" for i in k))
