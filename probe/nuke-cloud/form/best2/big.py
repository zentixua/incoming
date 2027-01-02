"""big.py OUT [DIR] : eight clouds under one sky at 150 s true, 17.5 m a pixel; below each fills its own tile"""
import sys, numpy as np
from PIL import Image, ImageDraw
from compare import C, F, K
one=sys.argv[2] if len(sys.argv)>2 else None; W=2400; px=17.5; H=1100
def load(p): z=np.load(p+"-film/wide.npz"); return z["sky"].astype(np.float32), z["bare"].astype(np.float32)
Z=[load(one+"/"+p.split("/")[1] if one and __import__("os").path.exists(one+"/"+p.split("/")[1]+"-film/wide.npz") else (None if one else p)) if (not one or __import__("os").path.exists(one+"/"+p.split("/")[1]+"-film/wide.npz")) else None for p,_ in C]
sk=next(z for z in Z if z); q=(np.arange(2200,0,-1)/2200)[:,None]; A=np.array([.80,.86,.88]); B=np.array([.50,.66,.84]); base=(A*(1-q)+B*q)[:,None,:]
base=np.repeat(base,W*2,1).astype(np.float32); base[2200-60:]=np.array([.42,.39,.33])
# the widths as they came out, air between them equal; the skirts may lie over each other
ext=[]
for z in Z:
    if z is None: ext.append((700,900)); continue
    T=np.clip(((z[0]-z[1])/base[:,:1]).mean(2),0,1); up=(T[:2200-160]<.5).any(0).nonzero()[0]; ext.append((up.min(),up.max()))
w=[b-a for a,b in ext]; gap=(2*W-sum(w))/8.; print("widths",w,"gap",gap); x=gap/2; im=base.copy(); mid=[]
for i in range(8):
    a,b=ext[i]; x0=int(x)-a; mid.append((x+w[i]/2)/2); x+=w[i]+gap
    if Z[i] is None: continue
    sky,bare=Z[i]; T=np.clip((sky-bare)[:2140]/base[:2140,:1],0,1); l=max(0,x0); r=min(2*W,x0+1600); im[:2140,l:r]=im[:2140,l:r]*T[:,l-x0:r-x0]+bare[:2140,l-x0:r-x0]
im=im.reshape(1100,2,W,2,3).mean((1,3)); im=Image.fromarray((np.clip(im,0,1)**.8*255).round().astype(np.uint8))
TS=300; G=46; o=Image.new("RGB",(W,H+G+4*TS+4),(238,240,242)); o.paste(im,(0,0)); d=ImageDraw.Draw(o)
d.text((24,18),"150 с после взрыва, все в одном масштабе",font=F(30),fill=K)
for i,(_,l) in enumerate(C):
    a=l.split(", "); z=Z[i]; top=0
    if z is not None: T=((z[0]-z[1])/base[:,:1]).mean(2); top=((T[:2040]<.5).any(1).nonzero()[0].min())//2
    for j,s in enumerate(a): d.text((mid[i],top-12-24*(len(a)-1-j)),s,font=F(20),fill=K,anchor="ms")
x=1200-2000/px/2; d.line((x,H-12,x+2000/px,H-12),fill=(255,255,255),width=4); d.text((x+2000/px+10,H-12),"2 км",font=F(20),fill=(255,255,255),anchor="lm")
N=["u1g","u15g","u100g","u1000g","u1a","u15a","u100a","u1000a"]
for i,(p,l) in enumerate(C):
    a=l.split(", "); d.text((i*TS+TS/2,H+G/2),l,font=F(18),fill=K,anchor="mm")
    for j,t in enumerate((5,12,30,150)):
        k=round((t-1)*24) if t<30 else 696+(t-30)*4; y=H+G+j*TS
        try: o.paste(Image.open(f"{N[i]}/{p.split('/')[1]}-film/f-{k:04d}.png").convert("RGB").resize((TS,TS),Image.LANCZOS),(i*TS,y))
        except OSError: continue
        T=(float(p.split("/")[1].split("-")[0])/15)**.2; d.text((i*TS+10,y+8),f"{t*T:.0f} с",font=F(22),fill=(235,240,245) if t==5 else K)
d.text((24,54),"ниже: каждый во весь кадр, одни и те же ступени жизни; секунды настоящие, у большого они идут дольше",font=F(20),fill=K)
o.save(sys.argv[1])
