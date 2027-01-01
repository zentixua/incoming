# sizes of light and dark on a cap. patch.py name=file:x,y@W ... : middle of the cap and its width, px. All in shares of the cap's width W
import sys,numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as G, maximum_filter as M
def of(f,x,y,w,hx=.34,hy=.22):
    i=Image.open(f).convert('RGB'); k=240/w; i=i.resize((round(i.width*k),round(i.height*k)),3); i=np.asarray(i,float)@[.3,.59,.11]; i=G(i,2.); x*=k;y*=k
    s=(slice(max(0,int(y-hy*240)),int(y+hy*240)),slice(max(0,int(x-hx*240)),int(x+hx*240))); m=i[s].mean(); d=i-G(i,.12*240); d=d[s]; gy,gx=np.gradient(d)
    size=np.pi*np.sqrt(d.var()/((gx**2).mean()+(gy**2).mean())*2)/240/1.; c=d.std()/m; q=G(d,2.); pk=(q==M(q,7))&(q>.6*d.std()); n=pk.sum()/(d.size/240**2)
    e=i[s]; bands=[(.015,.03),(.03,.06),(.06,.12),(.12,.25)]; b=[(G(i,lo*120)-G(i,hi*120))[s].std()/m for lo,hi in bands]
    return size,n,c,b
if __name__=='__main__':
    for a in sys.argv[1:]:
        n,r=a.split('=',1); f,p=r.rsplit(':',1); p,w=p.split('@'); x,y=map(float,p.split(',')); s,k,c,b=of(f,x,y,float(w)); print(f'{n:14s} size {s:.3f}  lumps {k:5.1f}  contrast {c:.3f}  bands',*[f'{v:.3f}' for v in b])
