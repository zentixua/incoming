"""Way A: the whole recorded density, keyframes every KEY s carried to the moment by the recorded coarse motion from both sides and mixed;
wind: a live coarse field of 'how far has the wind carried this air' (itself carried by the recorded motion); height and width: a change of coordinates."""
import sys,time,argparse,os,glob,numpy as np,warp as wp,cupy as cp
from PIL import Image
from look import draw
from measure import outline,GAS,DUST
P=argparse.ArgumentParser(); P.add_argument('src'); P.add_argument('out'); P.add_argument('--key',type=float,default=2); P.add_argument('--wind',type=float,default=0)
P.add_argument('--times',default='14,22,60,150'); P.add_argument('--film',type=int,default=0); P.add_argument('--fix',default='',help='t:height:width,... factors'); P.add_argument('--plain',type=int,default=0); P.add_argument('--check',type=int,default=0); P.add_argument('--turn',type=float,default=0); P.add_argument('--n',type=int,default=256)
A=P.parse_args(); wp.config.quiet=True; wp.init(); os.makedirs(A.out,exist_ok=True)
files={round(float(f[-9:-4]),1):f for f in glob.glob(A.src+'/r*.npz')}; ts=sorted(files)
wp.config.quiet=True
def code(a,top): return np.round(255*np.sqrt(np.clip(a/top,0,1))).astype(np.uint8)
class Key:
    def __init__(s,t):
        z=np.load(files[t]); s.h=float(z['h']); s.t=t; g=z['gas'].astype(np.float32); d=z['dust'].astype(np.float32)/100; s.mg,s.md=float(g.max()),float(d.max())+1e-9
        v=np.zeros((*g.shape,2),np.uint8); v[...,0]=code(g,s.mg); v[...,1]=code(d,s.md)
        s.a=wp.array(v,dtype=wp.vec2ub); s.bytes=v.nbytes; s.full=int((v.max(-1)>1).sum())*2
class Mot:
    def __init__(s,t):
        z=np.load(files[t]); s.h=float(z['h'])*4; v=z['vel'].astype(np.float32); s.v=wp.array(np.moveaxis(v,0,-1).copy(),dtype=wp.vec3); s.t=t; s.bytes=v.nbytes//4
@wp.func
def tv(f: wp.array3d(dtype=wp.vec3),h: float,p: wp.vec3):
    n=f.shape[0]; x=p[0]/h+.5*float(n)-.5; y=p[1]/h+.5*float(n)-.5; z=wp.clamp(p[2]/h-.5,0.0,float(f.shape[2])-1.001)
    x=wp.clamp(x,0.0,float(n)-1.001); y=wp.clamp(y,0.0,float(n)-1.001); i=int(x); j=int(y); k=int(z); a=x-float(i); b=y-float(j); c=z-float(k)
    return ((f[i,j,k]*(1.0-c)+f[i,j,k+1]*c)*(1.0-b)+(f[i,j+1,k]*(1.0-c)+f[i,j+1,k+1]*c)*b)*(1.0-a)+((f[i+1,j,k]*(1.0-c)+f[i+1,j,k+1]*c)*(1.0-b)+(f[i+1,j+1,k]*(1.0-c)+f[i+1,j+1,k+1]*c)*b)*a
@wp.func
def one(f: wp.array3d(dtype=wp.vec2ub),i: int,j: int,k: int,m: wp.vec2):
    q=f[i,j,k]; a=float(q[0])/255.0; b=float(q[1])/255.0
    return wp.vec2(a*a*m[0],b*b*m[1])
@wp.func
def td(f: wp.array3d(dtype=wp.vec2ub),h: float,m: wp.vec2,p: wp.vec3):
    n=f.shape[0]; x=p[0]/h+.5*float(n)-.5; y=p[1]/h+.5*float(n)-.5; z=wp.max(p[2]/h-.5,0.0)
    if x<0.0 or y<0.0 or x>=float(n-1) or y>=float(n-1) or z>=float(f.shape[2]-1): return wp.vec2(0.0,0.0)
    i=int(x); j=int(y); k=int(z); a=x-float(i); b=y-float(j); c=z-float(k)
    return ((one(f,i,j,k,m)*(1.0-c)+one(f,i,j,k+1,m)*c)*(1.0-b)+(one(f,i,j+1,k,m)*(1.0-c)+one(f,i,j+1,k+1,m)*c)*b)*(1.0-a)+((one(f,i+1,j,k,m)*(1.0-c)+one(f,i+1,j,k+1,m)*c)*(1.0-b)+(one(f,i+1,j+1,k,m)*(1.0-c)+one(f,i+1,j+1,k+1,m)*c)*b)*a
@wp.kernel
def frame(a: wp.array3d(dtype=wp.vec2ub),ha: float,ma: wp.vec2,b: wp.array3d(dtype=wp.vec2ub),hb: float,mb: wp.vec2,va: wp.array3d(dtype=wp.vec3),hva: float,vb: wp.array3d(dtype=wp.vec3),hvb: float,
          disp: wp.array3d(dtype=wp.vec3),hd: float,dt: float,s: float,plain: int,fz: float,fx: float,cs: float,sn: float,off: wp.vec3,h: float,G: wp.array3d(dtype=float),D: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); n=float(G.shape[0]); p=wp.vec3((float(i)+.5-.5*n)*h,(float(j)+.5-.5*n)*h,(float(k)+.5)*h)+off
    # where this air would stand without the wind (the carried way is kept where the air is now: two steps of a fixed point)
    q=p
    q=p-tv(disp,hd,q); q=p-tv(disp,hd,q)
    q=wp.vec3(q[0]/fx,q[1]/fx,q[2]/fz); q=wp.vec3(cs*q[0]-sn*q[1],sn*q[0]+cs*q[1],q[2])
    x=q; y=q
    if plain==0:
        v=tv(va,hva,q)*(1.0-s)+tv(vb,hvb,q)*s
        x=q-tv(va,hva,q-.5*s*dt*v)*(s*dt); y=q+tv(vb,hvb,q+.5*(1.0-s)*dt*v)*((1.0-s)*dt)
    r=td(a,ha,ma,x)*(1.0-s)+td(b,hb,mb,y)*s
    G[i,j,k]=r[0]; D[i,j,k]=r[1]
@wp.kernel
def carry(d: wp.array3d(dtype=wp.vec3),h: float,v: wp.array3d(dtype=wp.vec3),hv: float,w0: float,w1: float,fz: float,fx: float,dt: float,o: wp.array3d(dtype=wp.vec3)):
    i,j,k=wp.tid(); n=float(d.shape[0]); q=wp.vec3((float(i)+.5-.5*n)*h,(float(j)+.5-.5*n)*h,(float(k)+.5)*h)
    z=q[2]*fz; wi=wp.vec3(w0+(w1-w0)*wp.min(z/5000.0,1.0)-2.0*w0,0.0,0.0); V=tv(v,hv,q-d[i,j,k])+wi; o[i,j,k]=tv(d,h,q-dt*V)+dt*wi
@wp.kernel
def pad(x: wp.array3d(dtype=wp.vec3)):
    pass
FIX=[tuple(map(float,f.split(':'))) for f in A.fix.split(',')] if A.fix else [(0,1,1)]
def fix(t): a=np.array(FIX); return float(np.interp(t,a[:,0],a[:,1])),float(np.interp(t,a[:,0],a[:,2]))
keys=sorted({min(ts,key=lambda x:abs(x-q)) for q in np.concatenate([np.arange(ts[0],40,A.key),np.arange(40,150.1,max(A.key,2)*2)])}|{ts[-1]})
if A.film: times=list(np.arange(14,40.01,.5)); wide=[4800]*len(times)
else: times=[float(x) for x in A.times.split(',')]; wide=[{14:2400,22:3000,60:6000,150:9000}.get(int(t),4800) for t in times]
if A.wind: wide=[13000 if t>100 else w for t,w in zip(times,wide)]
ND=(64,64,80); disp=wp.zeros(ND,dtype=wp.vec3); disp2=wp.zeros(ND,dtype=wp.vec3); HD=120.
ca,sa=np.cos(np.radians(A.turn)),np.sin(np.radians(A.turn)); tw=ts[0]; cache={}; tot=0; memk=0
def key(t):
    if t not in cache:
        for q in [q for q in cache if q<t-60]: del cache[q]
        cache[t]=(Key(t),Mot(t))
    return cache[t]
cost=[]; wcost=[]
for ti,(t,w) in enumerate(zip(times,wide)):
    while A.wind and tw<t-1e-6:
        d=min(.5,t-tw); m=key(min(keys,key=lambda x:abs(x-tw)))[1]; fz,fx=fix(tw); wp.synchronize_device(); c=time.perf_counter()
        wp.launch(carry,ND,[disp,HD,m.v,m.h,A.wind,3*A.wind,fz,fx,d,disp2]); wp.synchronize_device(); wcost.append(time.perf_counter()-c); disp,disp2=disp2,disp; tw+=d
    a=max([k for k in keys if k<=t+1e-6]); b=min([k for k in keys if k>a],default=a); ka,va=key(a); kb,vb=key(b); s=0. if b==a else (t-a)/(b-a); fz,fx=fix(t)
    near=min(ts,key=lambda x:abs(x-t)); h=ka.h if A.check else max(w/A.n/1.0,ka.h); tall=1.3*w; off=0.
    n=A.n; SH=(n,n,int(min(tall/h,1.35*n))); h=max(h,tall/SH[2] if A.wind else h); g,d_=wp.zeros(SH,dtype=float),wp.zeros(SH,dtype=float)
    arg=[ka.a,ka.h,wp.vec2(ka.mg,ka.md),kb.a,kb.h,wp.vec2(kb.mg,kb.md),va.v,va.h,vb.v,vb.h,disp,HD,b-a,s,A.plain,fz,fx,float(ca),float(sa),wp.vec3(off,0.,0.),h,g,d_]
    for q in range(3):
        wp.synchronize_device(); c=time.perf_counter(); wp.launch(frame,SH,arg); wp.synchronize_device(); c=time.perf_counter()-c
    cost.append(c); cg,cd=cp.asarray(g),cp.asarray(d_); o=outline((cg.sum(1)*h).get(),(cd.sum(1)*h).get(),h)
    if not A.film: print(f"{t:5.1f}s top {o['top']:5.0f} cap {o['cap']:5.0f} stem {o['stem']:4.0f} | stem/cap {o['stem']/o['cap']:.2f} top/cap {o['top']/o['cap']:.2f} tall/wide {o['tall']/o['cap']:.2f} | {SH} {1e3*c:.2f} ms, key {ka.bytes/1e6:.1f} MB box, {ka.full/1e6:.1f} MB filled, motion {va.bytes/1e6:.1f} MB",flush=True)
    if A.check:
        z=np.load(files[near]); gt=Key(near); tr=wp.zeros(SH,dtype=float); td_=wp.zeros(SH,dtype=float); e=wp.zeros(ND,dtype=wp.vec3)
        wp.launch(frame,SH,[gt.a,gt.h,wp.vec2(gt.mg,gt.md),gt.a,gt.h,wp.vec2(gt.mg,gt.md),va.v,va.h,vb.v,vb.h,e,HD,0.,0.,1,1.,1.,1.,0.,wp.vec3(0.,0.,0.),h,tr,td_])
        x=cp.clip(cg*GAS*h,0,1); y=cp.clip(cp.asarray(tr)*GAS*h,0,1); m=(y>.02)|(x>.02); gr=lambda f: float(sum(cp.abs(cp.diff(f,axis=q)).sum() for q in range(3)))
        print(f'   check {t}: err {float(cp.sqrt(((x-y)[m]**2).mean())/cp.sqrt((y[m]**2).mean())):.3f}, sharpness kept {gr(x)/gr(y):.2f}',flush=True)
    Image.fromarray(draw(g,d_,h,float(w),1.3*w,600)).save(f'{A.out}/'+(f'f{ti:03d}.png' if A.film else f'p{int(t):03d}.png'))
print('ms a frame, median',1e3*np.median(cost),'wind ms',1e3*np.median(wcost) if wcost else 0,'keys',len(keys))
