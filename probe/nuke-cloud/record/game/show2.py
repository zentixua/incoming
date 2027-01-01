"""The show (SHOW.md) of the recorded way: keys carried to the moment from both sides by the recorded motion, wind as a carried field of shifts."""
import sys,os,glob,time,json,argparse,numpy as np,warp as wp,cupy as cp
from PIL import Image
from look import shade,tap
from measure import outline
P=argparse.ArgumentParser(); P.add_argument('src'); P.add_argument('out'); P.add_argument('--times',default='clip'); P.add_argument('--w0',type=float,default=2); P.add_argument('--w1',type=float,default=5); P.add_argument('--px',type=float,default=7); P.add_argument('--part',default='ab')
A=P.parse_args(); wp.config.quiet=True; wp.init(); os.makedirs(A.out,exist_ok=True)
files={float(f[-10:-4]):f for f in glob.glob(A.src+'/r*.npz')}; ts=sorted(files); VF=.5*(A.w0+A.w1)
@wp.func
def tv(f: wp.array3d(dtype=wp.vec3),h: float,p: wp.vec3):
    n=f.shape[0]; x=wp.clamp(p[0]/h+.5*float(n)-.5,0.0,float(n)-1.001); y=wp.clamp(p[1]/h+.5*float(n)-.5,0.0,float(n)-1.001); z=wp.clamp(p[2]/h-.5,0.0,float(f.shape[2])-1.001)
    i=int(x); j=int(y); k=int(z); a=x-float(i); b=y-float(j); c=z-float(k)
    return ((f[i,j,k]*(1.0-c)+f[i,j,k+1]*c)*(1.0-b)+(f[i,j+1,k]*(1.0-c)+f[i,j+1,k+1]*c)*b)*(1.0-a)+((f[i+1,j,k]*(1.0-c)+f[i+1,j,k+1]*c)*(1.0-b)+(f[i+1,j+1,k]*(1.0-c)+f[i+1,j+1,k+1]*c)*b)*a
@wp.func
def one(f: wp.array3d(dtype=wp.vec3ub),i: int,j: int,k: int):
    q=f[i,j,k]; a=float(q[0])/255.0; b=float(q[1])/255.0; c=float(q[2])/255.0
    return wp.vec3(a*a,b*b,c*c)
@wp.func
def td(f: wp.array3d(dtype=wp.vec3ub),h: float,m: wp.vec3,p: wp.vec3):
    n=f.shape[0]; x=p[0]/h+.5*float(n)-.5; y=p[1]/h+.5*float(n)-.5; z=wp.max(p[2]/h-.5,0.0)
    if x<0.0 or y<0.0 or x>=float(n-1) or y>=float(n-1) or z>=float(f.shape[2]-1): return wp.vec3(0.0,0.0,0.0)
    i=int(x); j=int(y); k=int(z); a=x-float(i); b=y-float(j); c=z-float(k)
    r=((one(f,i,j,k)*(1.0-c)+one(f,i,j,k+1)*c)*(1.0-b)+(one(f,i,j+1,k)*(1.0-c)+one(f,i,j+1,k+1)*c)*b)*(1.0-a)+((one(f,i+1,j,k)*(1.0-c)+one(f,i+1,j,k+1)*c)*(1.0-b)+(one(f,i+1,j+1,k)*(1.0-c)+one(f,i+1,j+1,k+1)*c)*b)*a
    return wp.cw_mul(r,m)
@wp.kernel
def frame(a: wp.array3d(dtype=wp.vec3ub),ha: float,ma: wp.vec3,b: wp.array3d(dtype=wp.vec3ub),hb: float,mb: wp.vec3,va: wp.array3d(dtype=wp.vec3),hva: float,vb: wp.array3d(dtype=wp.vec3),hvb: float,disp: wp.array3d(dtype=wp.vec3),hd: float,dt: float,s: float,off: float,h: float,G: wp.array3d(dtype=float),D: wp.array3d(dtype=float),B: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); n=float(G.shape[0]); p=wp.vec3((float(i)+.5-.5*n)*h-off,(float(j)+.5-.5*n)*h,(float(k)+.5)*h)
    # p is in the frame that goes with the middle wind; q: where this air would stand without wind
    q=p-tv(disp,hd,p)
    v=tv(va,hva,q)*(1.0-s)+tv(vb,hvb,q)*s
    x=q-tv(va,hva,q-.5*s*dt*v)*(s*dt); y=q+tv(vb,hvb,q+.5*(1.0-s)*dt*v)*((1.0-s)*dt)
    r=td(a,ha,ma,x)*(1.0-s)+td(b,hb,mb,y)*s
    G[i,j,k]=r[0]; D[i,j,k]=r[1]; B[i,j,k]=r[2]
@wp.kernel
def carry(d: wp.array3d(dtype=wp.vec3),h: float,v: wp.array3d(dtype=wp.vec3),hv: float,w0: float,w1: float,vf: float,dt: float,o: wp.array3d(dtype=wp.vec3)):
    i,j,k=wp.tid(); n=float(d.shape[0]); q=wp.vec3((float(i)+.5-.5*n)*h,(float(j)+.5-.5*n)*h,(float(k)+.5)*h)
    wi=wp.vec3(w0+(w1-w0)*wp.min(q[2]/5000.0,1.0)-vf,0.0,0.0); V=tv(v,hv,q-d[i,j,k])+wi; o[i,j,k]=tv(d,h,q-dt*V)+dt*wi
@wp.kernel
def brown(g: wp.array3d(dtype=float),b: wp.array3d(dtype=float),h: float,share: float):
    i,j,k=wp.tid(); K=(288.0-.0065*(float(k)+.5)*h)/(1.0-wp.clamp(b[i,j,k],0.0,.95)); hot=wp.clamp((K-1000.0)/500.0,0.0,1.0); g[i,j,k]=g[i,j,k]*(share+(1.0-share)*hot)
def made(t): x=.05*t; return x/(1+x)   # 2NO+O2: 2 k [NO]^2[O2], k 2e-38 cm6/s (cold), 1 % NO in the air of the ground: .05 a second
@wp.kernel
def depth(g: wp.array3d(dtype=float),d: wp.array3d(dtype=float),h: float,o: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); o[i,j,k]=h*(g[i,j,k]+113.0*d[i,j,k])
@wp.func
def planck(T: float,um: float):
    # a black body's light at this wave over that of a sunlit white wall (sun 5778 K, 2.16e-5 of its disc's brightness)
    return wp.exp(-14388.0/um*(1.0/T-1.0/5778.0))/2.16e-5
@wp.kernel
def view(v: wp.array3d(dtype=float),dust: wp.array3d(dtype=float),hot: wp.array3d(dtype=float),sun: wp.array3d(dtype=float),sky: wp.array3d(dtype=float),h: float,px: float,ground: int,img: wp.array2d(dtype=wp.vec3)):
    r,c=wp.tid(); x=float(v.shape[0])*.5-.5+(float(c)+.5-.5*float(img.shape[1]))*px/h; z=(float(ground-r)-.5)*px/h-.5
    T=float(1.0); col=wp.vec3(0.0,0.0,0.0); g=wp.clamp(float(ground-r)/float(ground),0.0,1.0)
    back=wp.vec3(0.80,0.86,0.88)*(1.0-g)+wp.vec3(0.50,0.66,0.84)*g
    if r>=ground: back=wp.vec3(.60,.55,.47)
    else:
        for y in range(2*v.shape[1]):
            p=wp.vec3(x,0.5*float(y),wp.max(z,0.0)); e=0.5*tap(v,p)
            if e>1.0e-5:
                a=1.0-wp.exp(-e); m=wp.clamp(0.5*h*113.0*tap(dust,p)/e,0.0,1.0); body=wp.vec3(0.95,0.93,0.90)*(1.0-m)+wp.vec3(0.74,0.66,0.57)*m
                s=tap(sun,p); k=tap(sky,p)
                l=wp.vec3(1.0,0.95,0.85)*(0.85*wp.exp(-s)+0.25*wp.exp(-0.12*s))+wp.vec3(0.40,0.47,0.66)*(0.35+0.65*wp.exp(-0.25*k))
                K=(288.0-.0065*z*h)/(1.0-wp.min(tap(hot,p),.95)); gl=wp.vec3(0.0,0.0,0.0)
                if K>900.0: gl=wp.vec3(planck(K,.61),planck(K,.55),planck(K,.465))
                col+=T*a*(wp.cw_mul(l,body)+gl); T*=1.0-a
                if T<0.004: break
    img[r,c]=col+T*back
cache={}
def key(t):
    if t not in cache:
        for q in [q for q in cache if q<t-6]: del cache[q]
        z=np.load(files[t]); cache[t]=(wp.array(z['v'],dtype=wp.vec3ub),float(z['h']),wp.vec3(*[float(x) for x in z['m']]),wp.array(np.moveaxis(z['vel'].astype(np.float32),0,-1).copy(),dtype=wp.vec3),float(z['hv']))
    return cache[t]
ND=(64,64,80); DI=[wp.zeros(ND,dtype=wp.vec3) for _ in range(2)]; HD=120.; tw=ts[0]
pair=lambda t:(max(k for k in ts if k<=t+1e-6),min([k for k in ts if k>t+1e-6],default=ts[-1]))
if A.times=='clip': todo=([(1+i/12,f'a-{i+1:04d}') for i in range(348)] if 'a' in A.part else [])+([(30+.5*i,f'b-{i+1:04d}') for i in range(240)] if 'b' in A.part else [])
else: todo=[(float(t),f's-{float(t):06.1f}') for t in A.times.split(',')]
ms=[]
for t,name in todo:
    px=12. if name[0]=='b' or (name[0]=='s' and t>30) else A.px
    while tw<t-1e-6:
        d=min(.25,t-tw); k=key(pair(tw)[0]); wp.launch(carry,ND,[DI[0],HD,k[3],k[4],A.w0,A.w1,VF,d,DI[1]]); DI.reverse(); tw+=d
    a,b=pair(t); ka,kb=key(a),key(b); s=0. if a==b else min(1.,max(0.,(t-a)/(b-a))); h=max(kb[1] if b>3.2 else 7.,px); wide,tall=480*px,min(700*px,(kb[0].shape[2]+2)*kb[1])
    n=int(wide/h)//2*2+2; SH=(n,n,int(tall/h)+1); g,d_,hot,v,sun,sky=(wp.zeros(SH,dtype=float) for _ in range(6))
    wp.synchronize_device(); c=time.perf_counter(); wp.launch(frame,SH,[ka[0],ka[1],ka[2],kb[0],kb[1],kb[2],ka[3],ka[4],kb[3],kb[4],DI[0],HD,b-a,s,VF*t,h,g,d_,hot]); wp.synchronize_device(); ms.append(1e3*(time.perf_counter()-c))
    wp.launch(brown,SH,[g,hot,h,made(t)]); wp.launch(depth,SH,[g,d_,h,v]); q=np.array([.72,-.35,.60]); wp.launch(shade,SH,[v,wp.vec3(*(q/np.linalg.norm(q))),80,sun]); wp.launch(shade,SH,[v,wp.vec3(0.,0.,1.),40,sky])
    img=wp.zeros((720,480),dtype=wp.vec3); wp.launch(view,(720,480),[v,d_,hot,sun,sky,h,px,700,img]); Image.fromarray((np.clip(img.numpy(),0,1)**(1/1.25)*255).astype(np.uint8)).save(f'{A.out}/{name}.png')
    if A.times!='clip' :
        cg,cd=cp.asarray(g),cp.asarray(d_); o=[outline((cg.sum(x)*h).get(),(cd.sum(x)*h).get(),h) for x in (1,0)]
        if None not in o: o={k:(o[0][k]+o[1][k])/2 for k in o[0]}; print(f"{t:5.1f}s top {o['top']:5.0f} cap {o['cap']:5.0f} stem {o['stem']:4.0f} | stem/cap {o['stem']/o['cap']:.2f} top/cap {o['top']/o['cap']:.2f} tall/wide {o['tall']/o['cap']:.2f} hottest {float((288-.0065*200)/(1-min(.95,float(cp.asarray(hot).max())))):.0f} K",flush=True)
print('resample ms median',np.median(ms),'frames',len(ms),flush=True)
