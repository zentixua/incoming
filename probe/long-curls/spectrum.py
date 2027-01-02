# What motion and what relief of the smoke a saved state holds in its cap, by size. spectrum.py state...
import sys,gzip,struct,numpy as np
from scipy.ndimage import gaussian_filter as G, map_coordinates
AC=[.5*2**i for i in range(11)]; UP=[.5,1,2,4,8,8,8,16,32,64,128]; WORDS=48
def load(f):
    b=gzip.open(f).read(); p=0
    def rd(s):
        nonlocal p; r=struct.unpack_from('>'+s,b,p); p+=struct.calcsize('>'+s); return r
    n,=rd('H'); p+=n; sl,=rd('i'); deep=11 if sl<0 else 8; sl=abs(sl); t,tot=rd('fi'); rd(f'{3*deep}i'); br={}
    for s in range(sl):
        if rd('?')[0]: v=rd('7i'); br[tuple(v[:4])]=s
    words=(len(b) and None)
    return b,p,sl,deep,t,br
def vols(f):
    b,p,sl,deep,t,br=load(f); W=WORDS*4*sl; p+=W+4*sl; X=Y=8*18; Z=(sl+63)//64*18; N=X*Y*Z
    u=np.frombuffer(b,'<f2',N*4,p).reshape(Z,Y,X,4).astype(np.float32); p+=N*8; m=np.frombuffer(b,'<f2',N*4,p).reshape(Z,Y,X,4).astype(np.float32); return u,m,br,t
def grid(u,m,br,box,h):
    x0,x1,y0,y1,z0,z1=box; xs=np.arange(x0,x1,h)+h/2; ys=np.arange(y0,y1,h)+h/2; zs=np.arange(z0,z1,h)+h/2; sh=(len(zs),len(ys),len(xs)); out=np.zeros(sh+(4,),np.float32); soot=np.zeros(sh,np.float32); lev=np.full(sh,-1)
    for L in range(10,-1,-1):
        for (l,bx,by,bz),s in br.items():
            if l!=L: continue
            a,c=AC[L],UP[L]; i=np.where((xs>=bx*16*a)&(xs<(bx+1)*16*a))[0]; j=np.where((ys>=by*16*c)&(ys<(by+1)*16*c))[0]; k=np.where((zs>=bz*16*a)&(zs<(bz+1)*16*a))[0]
            if not(len(i) and len(j) and len(k)): continue
            ox,oy,oz=s%8*18,s//8%8*18,s//64*18; fx=xs[i]/a-16*bx;fy=ys[j]/c-16*by;fz=zs[k]/a-16*bz
            K,J,I=np.meshgrid(fz,fy,fx,indexing='ij'); q=np.stack([K,J,I]).reshape(3,-1); blk=(slice(oz,oz+18),slice(oy,oy+18),slice(ox,ox+18)); r=np.zeros((q.shape[1],4),np.float32)
            for a_ in range(3): d=q+.5; d[2-a_]=q[2-a_]+1; r[:,a_]=map_coordinates(u[blk][...,a_],d,order=1,mode='nearest')
            r=r.reshape(len(k),len(j),len(i),4); S=m[blk][...,:3].sum(-1); ss=map_coordinates(S,q+.5,order=1,mode='nearest').reshape(r.shape[:3]); ix=np.ix_(k,j,i); out[ix]=r; soot[ix]=ss; lev[ix]=L
    return xs,ys,zs,out,soot,lev
if __name__=='__main__':
  for f in sys.argv[1:]:
    u,m,br,t=vols(f); X=1024; Zc=4096.; h=32.
    # the cap: the widest smoke above its stem
    xs,ys,zs,v,s,lev=grid(u,m,br,(X-1600,X+1600,65,4200,Zc-1600,Zc+1600),h); thick=s*h
    hid=(thick>.3); wide=hid.sum((0,2)); j=np.argmax(np.where(ys>500,wide,0)); R=np.sqrt(wide[j]/np.pi)*h; cx=xs[np.where(hid[:,j])[1]].mean(); cz=zs[np.where(hid[:,j])[0]].mean(); cy=ys[j]
    K,J,I=np.meshgrid(zs,ys,xs,indexing='ij'); r=np.hypot(I-cx,K-cz); body=(np.sqrt(r**2+((J-cy)*1.3)**2)<1.05*R)&(thick>.05)
    # less the ring's own motion: the mean round the axis of what goes up, out and round
    er=np.stack([(I-cx)/np.maximum(r,1),(K-cz)/np.maximum(r,1)]); c=[v[...,1],v[...,0]*er[0]+v[...,2]*er[1],-v[...,0]*er[1]+v[...,2]*er[0]]; f_=r/h; i0=f_.astype(int); w1=f_-i0; w0=1-w1; yy=np.broadcast_to(np.arange(len(ys))[None,:,None],r.shape); w=[]
    for q in c:
        a=np.zeros((len(ys),i0.max()+2)); n=a.copy()
        for _ in range(2): pass
        np.add.at(a,(yy,i0),q*w0); np.add.at(n,(yy,i0),w0); np.add.at(a,(yy,i0+1),q*w1); np.add.at(n,(yy,i0+1),w1); a/=np.maximum(n,1e-6); w.append(q-(a[yy,i0]*w0+a[yy,i0+1]*w1))
    cell=AC[int(np.median(lev[body]))]; lam=np.array([96,192,384,768,1536.]); e=[]
    for l in lam: sg=l/6.5/h; e.append(np.sqrt(sum(((G(q,sg)-G(q,2*sg))[body]**2).mean() for q in w)))
    e=np.array(e); due=e[3]*(lam/lam[3])**(1/3)
    print(f'{f.split("/")[-2]} {t:.0f}s R {R:.0f} m at {cy:.0f}, cell {cell:.0f} m ({2*R/cell:.0f} across); up {v[...,1][body].mean():.0f} m/s'); print('  size  '+' '.join(f'{l:6.0f}' for l in lam)+'  m (wave)'); print('  cells '+' '.join(f'{l/cell:6.1f}' for l in lam)); print('  m/s   '+' '.join(f'{x:6.2f}' for x in e)); print('  due   '+' '.join(f'{x:6.2f}' for x in due)+'  by l^1/3 from 768 m'); print('  share '+' '.join(f'{(x/y):6.2f}' for x,y in zip(e,due)))
