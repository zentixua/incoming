"""Slow air after the shock has left: anelastic (Ogura, Phillips), started from early.py's air. Staggered grid, MacCormack, exact pressure. Nothing is given to it."""
import sys, time, argparse, os, numpy as np, warp as wp, cupy as cp
from look import draw
from PIL import Image
P=argparse.ArgumentParser()
P.add_argument('src'); P.add_argument('out'); P.add_argument('--till',type=float,default=150); P.add_argument('--n',type=int,default=320); P.add_argument('--nz',type=int,default=384)
P.add_argument('--cells',default='6,9,12,16,20'); P.add_argument('--wind',type=float,default=0); P.add_argument('--rec',type=int,default=1); P.add_argument('--inertia',type=int,default=1)
P.add_argument('--k',type=float,default=1); P.add_argument('--stir',type=float,default=0.1); P.add_argument('--seed',type=int,default=1); P.add_argument('--fixer',type=int,default=1); P.add_argument('--dust',type=float,default=1); P.add_argument('--lead',default=''); P.add_argument('--tau',type=float,default=1.0); P.add_argument('--key',type=float,default=2); P.add_argument('--film',type=int,default=0); P.add_argument('--h0',type=float,default=0); P.add_argument('--start',type=float,default=0); P.add_argument('--cold',type=int,default=0); A=P.parse_args()
wp.config.quiet=True; wp.init(); G=9.81; os.makedirs(A.out,exist_ok=True)
N,M=A.n,A.nz
class V3: pass
@wp.func
def tap(f: wp.array3d(dtype=float), x: float, y: float, z: float):
    a=f.shape[0]; b=f.shape[1]; c=f.shape[2]
    zz=wp.clamp(z,0.0,float(c)-1.001)
    i=int(wp.floor(x)); j=int(wp.floor(y)); k=int(zz)
    p=x-float(i); q=y-float(j); r=zz-float(k)
    i0=((i%a)+a)%a; i1=(i0+1)%a; j0=((j%b)+b)%b; j1=(j0+1)%b
    v0=f[i0,j0,k];v1=f[i0,j0,k+1];v2=f[i0,j1,k];v3=f[i0,j1,k+1];v4=f[i1,j0,k];v5=f[i1,j0,k+1];v6=f[i1,j1,k];v7=f[i1,j1,k+1]
    v=(1.0-p)*((1.0-q)*((1.0-r)*v0+r*v1)+q*((1.0-r)*v2+r*v3))+p*((1.0-q)*((1.0-r)*v4+r*v5)+q*((1.0-r)*v6+r*v7))
    return wp.vec3(v,wp.min(wp.min(wp.min(v0,v1),wp.min(v2,v3)),wp.min(wp.min(v4,v5),wp.min(v6,v7))),wp.max(wp.max(wp.max(v0,v1),wp.max(v2,v3)),wp.max(wp.max(v4,v5),wp.max(v6,v7))))
@wp.func
def vel(u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),x: float,y: float,z: float):
    return wp.vec3(tap(u,x+.5,y,z)[0],tap(v,x,y+.5,z)[0],tap(w,x,y,z+.5)[0])
@wp.kernel
def back(f: wp.array3d(dtype=float),u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),d: float,o: wp.vec3,out: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); x=float(i)-.5*o[0]; y=float(j)-.5*o[1]; z=float(k)-.5*o[2]
    a=vel(u,v,w,x,y,z); a=vel(u,v,w,x-.5*d*a[0],y-.5*d*a[1],z-.5*d*a[2])
    out[i,j,k]=tap(f,float(i)-d*a[0],float(j)-d*a[1],float(k)-d*a[2])[0]
@wp.kernel
def mend(f: wp.array3d(dtype=float),t: wp.array3d(dtype=float),r: wp.array3d(dtype=float),u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),d: float,o: wp.vec3,out: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); x=float(i)-.5*o[0]; y=float(j)-.5*o[1]; z=float(k)-.5*o[2]
    a=vel(u,v,w,x,y,z); a=vel(u,v,w,x-.5*d*a[0],y-.5*d*a[1],z-.5*d*a[2])
    b=tap(f,float(i)-d*a[0],float(j)-d*a[1],float(k)-d*a[2])
    out[i,j,k]=wp.clamp(t[i,j,k]+.5*(f[i,j,k]-r[i,j,k]),b[1],b[2])
@wp.kernel
def push(u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),b: wp.array3d(dtype=float),dust: wp.array3d(dtype=float),n2: wp.array(dtype=float),rho: wp.array(dtype=float),h: float,dt: float,iner: int,u0: float):
    i,j,k=wp.tid()
    wc=w[i,j,k]
    if k+1<w.shape[2]: wc=.5*(w[i,j,k]+w[i,j,k+1])
    b[i,j,k]=b[i,j,k]-n2[k]*wc*dt
    if k==0:
        a=.5*(u[i,j,0]+u[(i+1)%u.shape[0],j,0])-u0; c=.5*(v[i,j,0]+v[i,(j+1)%u.shape[1],0]); m=wp.sqrt(a*a+c*c)
        cd=.4/wp.log(.5*h/.01); us=cd*m; q=.4/wp.max(us,1.0e-3)
        if q<1.0: dust[i,j,0]+=dt/h*2.2e-3*2.61/9.81*us*us*us*(1.0+q)*(1.0-q*q)
        f=wp.exp(-dt/h*cd*cd*m); u[i,j,0]=(u[i,j,0]-u0)*f+u0; v[i,j,0]*=f
@wp.kernel
def lift(w: wp.array3d(dtype=float),b: wp.array3d(dtype=float),dust: wp.array3d(dtype=float),dt: float,iner: int):
    i,j,k=wp.tid()
    if k>0:
        a=.5*(b[i,j,k]+b[i,j,k-1]); s=.5*(dust[i,j,k]+dust[i,j,k-1])
        # light air is also easier to push: the sphere's own law, (rho+.5)/1.5 of inertia, where the full one has 1
        if iner==1 and a>0.0: a=a*1.5/(1.5-wp.min(a/9.81,.95))
        w[i,j,k]+=dt*(a-9.81*s)
@wp.kernel
def div(u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),rho: wp.array(dtype=float),rw: wp.array(dtype=float),h: float,o: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); a=u.shape[0]; t=0.0
    if k+1<w.shape[2]: t=w[i,j,k+1]*rw[k+1]
    s=0.0
    if k>0: s=w[i,j,k]*rw[k]
    o[i,j,k]=(rho[k]*(u[(i+1)%a,j,k]-u[i,j,k]+v[i,(j+1)%a,k]-v[i,j,k])+t-s)/h
@wp.kernel
def thomas(D: wp.array3d(dtype=wp.vec2),c: wp.array3d(dtype=float),lx: wp.array(dtype=float),rho: wp.array(dtype=float),rw: wp.array(dtype=float),h: float):
    i,j=wp.tid(); n=D.shape[2]; l=lx[i]+lx[j]+1.0e-10; h2=h*h; pc=float(0.0); pd=wp.vec2(0.0,0.0)
    for k in range(n):
        lo=0.0; up=0.0
        if k>0: lo=rw[k]/h2
        if k<n-1: up=rw[k+1]/h2
        m=-rho[k]*l-lo-up-lo*pc
        pc=up/m; pd=(D[i,j,k]-lo*pd)/m; c[i,j,k]=pc; D[i,j,k]=pd
    for q in range(1,n):
        k=n-1-q; D[i,j,k]=D[i,j,k]-c[i,j,k]*D[i,j,k+1]
@wp.kernel
def grad(p: wp.array3d(dtype=float),h: float,u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); a=p.shape[0]; q=p[i,j,k]
    u[i,j,k]-=(q-p[(i-1+a)%a,j,k])/h; v[i,j,k]-=(q-p[i,(j-1+a)%a,k])/h
    if k>0: w[i,j,k]-=(q-p[i,j,k-1])/h
    else: w[i,j,k]=0.0
@wp.kernel
def again(f: wp.array3d(dtype=float),s: float,o: wp.vec3,out: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); n=float(f.shape[0])
    x=(float(i)+.5-.5*o[0]-.5*n)*s+.5*n-.5+.5*o[0]; y=(float(j)+.5-.5*o[1]-.5*n)*s+.5*n-.5+.5*o[1]; z=(float(k)+.5-.5*o[2])*s-.5+.5*o[2]
    r=float(0.0)
    if x>=0.0 and y>=0.0 and x<=n-1.0 and y<=n-1.0 and z<=float(f.shape[2])-1.0:
        e=.25*s
        for q in range(8): r+=.125*tap(f,x+e*(2.0*float(q&1)-1.0),y+e*(2.0*float((q>>1)&1)-1.0),z+e*(2.0*float(q>>2)-1.0))[0]
    out[i,j,k]=r
VF=2*A.wind   # the grid goes with the middle wind
def windy(z): return A.wind*(1+2*np.minimum(np.asarray(z)/5000,1))-VF
from concurrent.futures import ThreadPoolExecutor
pool=ThreadPoolExecutor(6)
SH=(N,N,M); new=lambda: wp.zeros(SH,dtype=float)
O={'u':wp.vec3(1.,0.,0.),'v':wp.vec3(0.,1.,0.),'w':wp.vec3(0.,0.,1.),'b':wp.vec3(0.,0.,0.),'gas':wp.vec3(0.,0.,0.),'dust':wp.vec3(0.,0.,0.)}
F={k:new() for k in O}; T=[new() for _ in range(3)]; C=wp.zeros((N,N//2+1,M),dtype=float)
def cell(h):
    global H,rho,rw,lam,n2,R0
    H=h; z=(np.arange(M)+.5)*h
    def R(z): # standard air over 940 m
        t=288-.0065*np.minimum(z,10060); p=90500*(t/288)**(9.81/287.05/.0065); return p/287.05/t
    R0=R(z); rho=wp.array(R0/R0[0],dtype=float); rw=wp.array(R(np.arange(M+1)*h)/R0[0],dtype=float); n2=wp.array(9.81/(288-.0065*z)*(.00976-.0065),dtype=float)
    q=np.minimum(np.arange(N),N-np.arange(N)); lam=wp.array((2-2*np.cos(2*np.pi*q/N))/h**2,dtype=float)
def project():
    wp.synchronize_device(); cw=cp.asarray(F['w']); cw-=cw.mean((0,1),keepdims=True)   # closed lid: no plane moves as a whole
    wp.launch(div,SH,[F['u'],F['v'],F['w'],rho,rw,H,T[0]])
    wp.synchronize_device(); D=cp.ascontiguousarray(cp.fft.rfft2(cp.asarray(T[0]),axes=(0,1)).astype(cp.complex64))
    D[0,0]=0   # the mean has no way out of a closed lid; taken away below
    d=wp.array(ptr=D.data.ptr,shape=D.shape,dtype=wp.vec2,device='cuda:0'); wp.launch(thomas,(N,N//2+1),[d,C,lam,rho,rw,H]); wp.synchronize_device(); D[0,0]=0
    cp.asarray(T[0])[...]=cp.fft.irfft2(D,s=(N,N),axes=(0,1)); wp.launch(grad,SH,[T[0],H,F['u'],F['v'],F['w']])
# ---- the lead: the recorded coarse motion
@wp.func
def tv(f: wp.array3d(dtype=wp.vec3),h: float,p: wp.vec3):
    n=f.shape[0]; x=wp.clamp(p[0]/h+.5*float(n)-.5,0.0,float(n)-1.001); y=wp.clamp(p[1]/h+.5*float(n)-.5,0.0,float(n)-1.001); z=wp.clamp(p[2]/h-.5,0.0,float(f.shape[2])-1.001)
    i=int(x); j=int(y); k=int(z); a=x-float(i); b=y-float(j); c=z-float(k)
    return ((f[i,j,k]*(1.0-c)+f[i,j,k+1]*c)*(1.0-b)+(f[i,j+1,k]*(1.0-c)+f[i,j+1,k+1]*c)*b)*(1.0-a)+((f[i+1,j,k]*(1.0-c)+f[i+1,j,k+1]*c)*(1.0-b)+(f[i+1,j+1,k]*(1.0-c)+f[i+1,j+1,k+1]*c)*b)*a
@wp.kernel
def less(u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float),h: float,ra: wp.array3d(dtype=wp.vec3),ha: float,rb: wp.array3d(dtype=wp.vec3),hb: float,s: float,disp: wp.array3d(dtype=wp.vec3),hd: float,w0: float,vf: float,e: float,o: wp.array3d(dtype=wp.vec3)):
    I,J,K=wp.tid(); q=4; m=wp.vec3(0.0,0.0,0.0); n=u.shape[0]
    for a in range(q):
        for b in range(q):
            for c in range(q):
                i=I*q+a; j=J*q+b; k=K*q+c
                up=0.0
                if k+1<w.shape[2]: up=w[i,j,k+1]
                m+=wp.vec3(.5*(u[i,j,k]+u[(i+1)%n,j,k]),.5*(v[i,j,k]+v[i,(j+1)%n,k]),.5*(w[i,j,k]+up))
    m=m/float(q*q*q); H=h*float(q); N=float(o.shape[0]); p=wp.vec3((float(I)+.5-.5*N)*H,(float(J)+.5-.5*N)*H,(float(K)+.5)*H)
    g=p-tv(disp,hd,p); r=tv(ra,ha,g)*(1.0-s)+tv(rb,hb,g)*s
    o[I,J,K]=(r+wp.vec3(w0*(1.0+2.0*wp.min(p[2]/5000.0,1.0))-vf,0.0,0.0)-m)*e
@wp.kernel
def add(d: wp.array3d(dtype=wp.vec3),h: float,u: wp.array3d(dtype=float),v: wp.array3d(dtype=float),w: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); N=float(u.shape[0]); p=wp.vec3((float(i)+.5-.5*N)*h,(float(j)+.5-.5*N)*h,(float(k)+.5)*h); H=4.0*h
    u[i,j,k]+=tv(d,H,p-wp.vec3(.5*h,0.0,0.0))[0]; v[i,j,k]+=tv(d,H,p-wp.vec3(0.0,.5*h,0.0))[1]; w[i,j,k]+=tv(d,H,p-wp.vec3(0.0,0.0,.5*h))[2]
@wp.kernel
def carry(d: wp.array3d(dtype=wp.vec3),h: float,v: wp.array3d(dtype=wp.vec3),hv: float,w0: float,vf: float,dt: float,o: wp.array3d(dtype=wp.vec3)):
    i,j,k=wp.tid(); n=float(d.shape[0]); q=wp.vec3((float(i)+.5-.5*n)*h,(float(j)+.5-.5*n)*h,(float(k)+.5)*h)
    wi=wp.vec3(w0*(1.0+2.0*wp.min(q[2]/5000.0,1.0))-vf,0.0,0.0); V=tv(v,hv,q-d[i,j,k])+wi; o[i,j,k]=tv(d,h,q-dt*V)+dt*wi
ND=(64,64,80); DI=[wp.zeros(ND,dtype=wp.vec3) for _ in range(2)]; HD=120.; LD=wp.zeros((N//4,N//4,M//4),dtype=wp.vec3); MO={}
if A.lead:
    import glob
    lf={round(float(f[-9:-4]),1):f for f in glob.glob(A.lead+'/r*.npz')}; LT=sorted(lf); LK=sorted({min(LT,key=lambda x:abs(x-q)) for q in np.arange(LT[0],150.1,A.key)}|{LT[-1]})
def mot(t):
    if t not in MO:
        for q in [q for q in MO if q<t-20]: del MO[q]
        y=np.load(lf[t]); MO[t]=(wp.array(np.moveaxis(y['vel'].astype(np.float32),0,-1).copy(),dtype=wp.vec3),float(y['h'])*4)
    return MO[t]
def led(dt):
    a=max([k for k in LK if k<=t+1e-6],default=LK[0]); b=min([k for k in LK if k>a],default=a); s=0. if b==a else min(max((t-a)/(b-a),0.),1.); ra,ha=mot(a); rb,hb=mot(b)
    if A.wind: wp.launch(carry,ND,[DI[0],HD,ra,ha,A.wind,VF,dt,DI[1]]); DI.reverse()
    wp.launch(less,LD.shape,[F['u'],F['v'],F['w'],H,ra,ha,rb,hb,s,DI[0],HD,A.wind,VF,1-float(np.exp(-dt/A.tau)),LD]); wp.launch(add,SH,[LD,H,F['u'],F['v'],F['w']])
def total(n): wp.synchronize_device(); return (cp.asarray(F[n]).sum((0,1))*cp.asarray(rho)).astype(cp.float64).sum()
def keep(n,was):   # what the back-tracing invents or loses is given back in proportion (the usual mass fixer of weather models)
    a=cp.asarray(F[n])
    if n=='b':
        m=cp.maximum(a,0); up=(m.sum((0,1))*cp.asarray(rho)).astype(cp.float64).sum(); a+=m*((was-total(n))/up).astype(cp.float32)
    else: a*=(was/total(n)).astype(cp.float32)
def step(dt):
    d=dt/H; out={}
    for n in ('b','gas','dust','u','v','w'):
        a=[F['u'],F['v'],F['w']]; o=wp.vec3(0.,0.,0.)
        wp.launch(back,SH,[F[n],*a,d,O[n],T[0]]); wp.launch(back,SH,[T[0],*a,-d,O[n],T[1]]); r=S[n]
        wp.launch(mend,SH,[F[n],T[0],T[1],*a,d,O[n],r])
    if A.fixer: was={n:total(n) for n in ('b','gas','dust')}
    for n in O: F[n],S[n]=S[n],F[n]
    if A.fixer: [keep(n,x) for n,x in was.items()]
    wp.launch(push,SH,[F['u'],F['v'],F['w'],F['b'],F['dust'],n2,rho,H,dt,A.inertia,float(windy(.5*H))]); wp.launch(lift,SH,[F['w'],F['b'],F['dust'],dt,A.inertia])
    if A.lead: led(dt)
    project()
S={k:new() for k in O}
z=np.load(A.src); h0=float(z['h']); t=float(z['t']); cells=[float(c) for c in A.cells.split(',')]; cell(h0)
def put(a):
    o=np.zeros(SH,np.float32); n=min(a.shape[0],N); m=min(a.shape[2],M); i=(N-n)//2; j=(a.shape[0]-n)//2; o[i:i+n,i:i+n,:m]=a[j:j+n,j:j+n,:m]; return o
r0=z['rho0']; rr=z['rho'].astype(np.float32); tot=rr+r0
print('least density share at start',float((tot/r0).min()),'mean in cloud',float((rr/r0*(z['gas']>.3)).sum()/(z['gas']>.3).sum()),flush=True)
zz=(np.arange(len(r0))+.5)*h0; p0=90500*((288-.0065*np.minimum(zz,10060))/288)**(9.81/287.05/.0065)
if 'p' in z.files: # the thin air behind the shock is not warm: every parcel is brought to the pressure of the air at rest first
    fac=np.clip(1+z['p'].astype(np.float32)/p0,.3,3)**(-1/1.4); print('pressure share, least and most',float(fac.min()),float(fac.max())); rr=tot*fac-r0; del fac
b=-G*rr/r0; b[np.abs(b)<.02]=0
if A.cold: b[z["gas"]<.02]=0
F['b'].assign(put(b)); F['gas'].assign(put(z['gas'].astype(np.float32)*tot/r0)); F['dust'].assign(put(z['dust'].astype(np.float32)*tot/r0))
for n,ax in (('u',0),('v',1),('w',2)):
    a=put(z[n].astype(np.float32)); q=np.zeros_like(a); s=[slice(None)]*3; e=[slice(None)]*3; s[ax]=slice(1,None); e[ax]=slice(None,-1); q[tuple(s)]=.5*(a[tuple(s)]+a[tuple(e)]); F[n].assign(q)
if A.wind: c=cp.asarray(F['u']); c+=cp.asarray(windy((np.arange(M)+.5)*H).astype(np.float32))
del z,rr,tot,b; project()
def regrid(h):
    s=h/H; H_=H
    for n in O: wp.launch(again,SH,[F[n],s,O[n],S[n]]); F[n],S[n]=S[n],F[n]
    if A.wind:   # outside the old box: the wind at rest
        c=cp.asarray(F['u']); x=cp.abs(cp.arange(N)+.5-N/2)*h>N*H_/2-H_; zz=(cp.arange(M)+.5)*h; out=x[:,None,None]|x[None,:,None]|(zz>M*H_-H_)[None,None,:]; wn=cp.asarray(windy((np.arange(M)+.5)*h).astype(np.float32)); c[...]=cp.where(out,wn[None,None,:],c)
    cell(h); project(); print('cell',h,flush=True)
regrid(cells.pop(0))
if A.stir:   # the unevenness the coarse early solve could not hold: the heat differs by a share from place to place, lumps of 2 to 6 cells
    cp.random.seed(A.seed); import cupyx.scipy.ndimage as nd
    e=0
    for q in (1,2,3.5):
        a=nd.gaussian_filter(cp.random.standard_normal(SH,dtype=cp.float32),q); e=e+a/a.std()
    e/=e.std(); B=cp.asarray(F['b']); was=total('b'); most=B.max()
    # the excess of temperature differs by A.stir of itself; none gets hotter than the hottest was, the heat as a whole stays
    x=cp.maximum(B,0)/G; x=x/(1-x)*cp.clip(1+A.stir*e,.5,1.5); B[...]=cp.where(B>0,cp.minimum(G*x/(1+x),most),B); del x; keep('b',was); cp.minimum(B,most,out=B); del e,a; cp.get_default_memory_pool().free_all_blocks()
@wp.kernel
def kgm(f: wp.array3d(dtype=float),r: wp.array(dtype=float),o: wp.array3d(dtype=float)):
    i,j,k=wp.tid(); o[i,j,k]=f[i,j,k]*r[k]
from measure import outline,GAS,DUST,rise
def shot(pic):
    r=wp.array(R0,dtype=float); g,d=S['u'],S['v']; wp.launch(kgm,SH,[F['gas'],r,g]); wp.launch(kgm,SH,[F['dust'],r,d]); wp.synchronize_device(); cg,cd=cp.asarray(g),cp.asarray(d); aloft=float(cd[:,:,int(100/H):].sum())*H**3/1e3; cd*=A.dust
    s=[outline((cg.sum(a)*H).get(),(cd.sum(a)*H).get(),H) for a in (1,0)]; m={k:(s[0][k]+s[1][k])/2 for k in s[0]}
    global top; top=m['top']
    print(f"{t:5.1f}s h{H:g} top {m['top']:5.0f} ({100*(m['top']/rise(t)-1):+.0f}%) cap {m['cap']:5.0f} stem {m['stem']:4.0f} | stem/cap {m['stem']/m['cap']:.2f} top/cap {m['top']/m['cap']:.2f} tall/wide {m['tall']/m['cap']:.2f} up {float(cp.asarray(F['w']).max()):.0f} dust over 100 m {aloft:.0f} t {time.time()-t0:.0f}s",flush=True)
    if pic: Image.fromarray(draw(g,d,H,pic,1.3*pic,600)).save(f'{A.out}/p{int(round(t)):03d}.png')
    if A.film and 14<=t<=40.01: Image.fromarray(draw(g,d,H,4800.,6240.,600)).save(f'{A.out}/f{int(round((t-14)*2)):03d}.png')
    if A.rec:
        q=4; cu=[cp.asarray(F[n]) for n in 'uvw']
        c=[.5*(a+cp.roll(a,-1,x)) for x,a in enumerate(cu)]; co=[a.reshape(N//q,q,N//q,q,M//q,q).mean((1,3,5)).get().astype(np.float16) for a in c]
        k=min(M,int(top/H)+12); cb=0; hid=(cg*GAS+cd*DUST)*H>.002; x=int(cp.nonzero(hid.any((1,2)))[0].max()); x0=int(cp.nonzero(hid.any((1,2)))[0].min()); y=cp.nonzero(hid.any((0,2)))[0]
        e=min(N//2,int(max(x-N//2+2,N//2-x0+1,int(y.max())-N//2+2,N//2-int(y.min())+1,16))); s=slice(N//2-e,N//2+e)
        cb=cp.clip(cp.asarray(F['b'])[s,s,:k]/G,0,1); q8=lambda x,m: cp.round(255*cp.sqrt(cp.clip(x/m,0,1))).astype(cp.uint8).get(); mg,md=float(cg.max()),float(cd.max())+1e-9
        pool.submit(np.savez_compressed,f'{A.out}/r{t:06.2f}.npz',h=H,hv=4*H,t=t,vel=np.stack(co),v=np.stack([q8(cg[s,s,:k],mg),q8(cd[s,s,:k],md),q8(cb,1.)],-1),m=np.array([mg,md,1.],np.float32))
v=H**3*R0[0]; print('totals at start: heat',float(total('b')*v/G/R0[0]/1e9),'km3, gas kt',float(total('gas')*v/1e6),'dust t',float(total('dust')*v/1e3))
t0=time.time(); pics={12:2400,14:2400,18:3000,22:3000,30:4200,40:4800,60:6000,90:7000,120:8000,150:9000}
if A.wind: pics[150]=13000
cost=[]; dts=[]; due=np.ceil(t*2)/2; top=0; steps=0
while t<A.till+.01:
    if t>=due-1e-4:
        shot(pics.get(round(due,1),0)); due+= .5 if due<40 else 2
        if top>.8*M*H and cells:
            regrid(cells.pop(0))
    wp.synchronize_device(); m=max(float(cp.abs(cp.asarray(F[n])).max()) for n in 'uvw'); dt=min(.25,1.5*H/m,due-t+1e-5); c=time.perf_counter(); step(dt); wp.synchronize_device(); cost.append(time.perf_counter()-c); t+=dt; steps+=1; dts.append(dt)
    if steps<4:
        wp.launch(div,SH,[F['u'],F['v'],F['w'],rho,rw,H,T[0]]); print('left divergence',float(cp.abs(cp.asarray(T[0])).max()),'of',m/H,flush=True)
v=H**3*R0[0]; print('totals in the end: heat',float(total('b')*v/G/R0[0]/1e9),'km3, gas kt',float(total('gas')*v/1e6),'dust t',float(total('dust')*v/1e3))
print(steps,'steps',time.time()-t0,'s')

print(f'step {1e3*np.median(cost[5:]):.2f} ms median at {np.median(dts[5:]):.3f} s of time; cells {N*N*M/1e6:.1f} M, fields {N*N*M*4*16/1e6:.0f} MB')

pool.shutdown()
