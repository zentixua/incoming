# /// script
# requires-python = ">=3.11"
# dependencies = ["moderngl", "numpy", "pillow"]
# ///
"""Strikes from the mod's own sources (sources.json, written by SourceFixtureTest) in the solver: frames and measures by age.

  uv run tools/matter_lab/sources.py check                       the file read here against the numbers Java gave
  uv run tools/matter_lab/sources.py run "missile turf" ...      frames at 0.5 … 30 s (UNTIL=4 stops sooner) and measures, into MATTER_LAB_OUT
  uv run tools/matter_lab/sources.py house                       the wave's dust over an open field, inside a closed house, in a pit
  uv run tools/matter_lab/sources.py sheet missile               the runs of one weapon as one contact sheet
"""
import json, os, sys, time
import numpy as np
HERE=os.path.dirname(os.path.abspath(__file__)); OUT=os.environ.get("MATTER_LAB_OUT",".")
CASES=json.load(open(HERE+'/sources.json'))
SOOT,FINE,COARSE,MIST,GRAINS,HEAT,GAS,PX,PY,PZ,OUTWARD=range(11)
AGES=[.5,1,2,4,8,15,30]; COARSE_SETTLE=.95; WIND=2.
# cells, cell size m, burst's place on the grid (shares of x and z)
GRIDS=dict(grad=((112,80,64),.7,.25),shahed=((96,96,72),1.6,.28),missile=((96,112,72),2.2,.28),buster=((96,96,80),2.5,.3))
M=0xffffffff
def hsh(seed,x,y,z):
    h=(np.uint64(seed*0x27d4eb2d&M)^(x*0x9E3779B1&M).astype('u8')^(y*0x85EBCA77&M).astype('u8')^(z*0xC2B2AE3D&M).astype('u8'))&np.uint64(M)
    m=lambda a,k:a*np.uint64(k)&np.uint64(M); s=np.uint64
    h=m(h^h>>s(15),0x2C1B3C6D); h=m(h^h>>s(12),0x297A2D39); h^=h>>s(15); return (h>>s(8)).astype('f8')*2.**-24
def noise(seed,p):
    i=np.floor(p).astype('i8'); f=p-i; w=f*f*(3-2*f); r=0.
    for k in range(8):
        o=np.array([k&1,k>>1&1,k>>2]); q=np.where(o==1,w,1-w).prod(-1); r=r+q*hsh(seed,*np.moveaxis(i+o,-1,0))
    return r
def weight(uneven,seed,d):
    if uneven<=0: return 1.
    s=np.clip((.65*noise(seed,d*1.6)+.35*noise(seed+1,d*3.7)-.2)/.6,0,1); return 1+uneven*(3*s*s-1)
def ground(uneven,seed,x,z):
    r=np.maximum(np.hypot(x,z),1e-6); p=lambda a,b:np.stack([a,np.full_like(a,.5),b],-1); return 1+uneven*2*(noise(seed,p(x/9,z/9))+noise(seed+1,p(x/r*7,z/r*7))-1)
class Emitter:
    def __init__(s,e): s.total=np.array(e['total']); s.keys=np.array(e['keys']); s.kind=e['kind']; s.uneven=e['uneven']; s.seed=e['seed']
    def share(s,t): return np.interp(t,s.keys[:,0],s.keys[:,1])
    def shape(s,t): return np.array([np.interp(t,s.keys[:,0],s.keys[:,k]) for k in range(2,11)])
    def released(s,a,b): return s.total*(s.share(b)-s.share(a))
def lifted(x): x=np.clip(x,0,1); y=1-x; return (.25-np.exp(-2*x)*(y*y/2-y/2+.25))/((1-np.exp(-2))/4)
class Wave:
    def __init__(s,w): s.__dict__.update({k:np.array(v) for k,v in w.items()})
    def lifted(s,r,a,b):
        at=lambda v:np.interp(r,s.r,v); t,d=at(s.arrival),at(s.duration); f=(lifted((b-t)/d)-lifted((a-t)/d))*((r>=s.r[0])&(r<s.r[-1])); return at(s.fine)*f,at(s.coarse)*f
    def total(s):
        r=np.geomspace(s.r[0],s.r[-1]*(1-1e-9),40001); m=(r[1:]+r[:-1])/2; a=np.pi*(r[1:]**2-r[:-1]**2); f,c=s.lifted(m,-1,1e4); return (f*a).sum(),(c*a).sum()
class Case:
    def __init__(s,name): c=CASES[name]; s.em=[Emitter(e) for e in c['emitters']]; s.wave=Wave(c['wave']); s.dust=c['dust']; s.check=c['check']
def soil_top(sim):
    """First cell over the highest solid one: the surface under open sky, by (z, x)."""
    n=sim.solid.shape[1]; return np.where(sim.solid.any(1),n-np.argmax(sim.solid[:,::-1],1),0)
def deposit(case,at,emitters=True):
    """Puts the matter, heat, push and gas of a step into the grid; each amount goes in whole, whatever cells its shape meets."""
    def put(sim,dt):
        h=sim.h; t=sim.time; n=np.array(sim.nn); S=sim.rd(sim.S).copy(); U=None; gas=np.zeros(S.shape[:3]); V=h**3
        for e in case.em if emitters else ():
            a=e.released(t,t+dt)
            if not a.any(): continue
            p=e.shape(t+dt/2); c=np.array(at)+p[:3]; ax=p[3:6]; R,inner,H=p[6:]
            R=max(R,.8*h); lo=np.minimum(c,c+(ax if e.kind=='COLUMN' else 0))-R-h; hi=np.maximum(c,c+(ax if e.kind=='COLUMN' else 0))+max(R,H)+h
            i0=np.clip((lo/h).astype(int),0,n-1); i1=np.clip((hi/h).astype(int)+1,1,n)
            g=np.stack(np.meshgrid(*[(np.arange(i0[k],i1[k])+.5)*h for k in range(3)],indexing='ij'),-1).transpose(2,1,0,3); d=g-c
            if e.kind in('BALL','JET'): w=np.clip((R-np.linalg.norm(d,axis=-1))/h+.5,0,1)
            elif e.kind=='COLUMN':
                f=np.clip((d@ax)/max(ax@ax,1e-9),0,1); d=d-f[...,None]*ax; w=np.clip((R-np.linalg.norm(d,axis=-1))/h+.5,0,1)
            else:
                r=np.hypot(d[...,0],d[...,2]); w=np.clip((R-r)/h+.5,0,1)*np.clip((r-inner)/h+.5,0,1)*np.clip((max(H,h)-d[...,1])/h+.5,0,1)*(d[...,1]>-h/2)
            sl=(slice(i0[2],i1[2]),slice(i0[1],i1[1]),slice(i0[0],i1[0])); w=w*~sim.solid[sl]
            if w.sum()<=0: continue
            u=d.copy()
            if e.kind in('DISC','RING','COLUMN'): u[...,1]=0
            u/=np.linalg.norm(u,axis=-1,keepdims=True)+1e-6; w=w*weight(e.uneven,e.seed,u); w/=w.sum()*V
            S[sl][...,0]+=w*a[SOOT]; S[sl][...,1]+=w*(a[FINE]+a[MIST]); S[sl][...,2]+=w*a[COARSE]; S[sl][...,3]+=w*a[HEAT]; gas[sl]+=w*a[GAS]/dt
            if a[PX:].any():
                if U is None: U=sim.rd(sim.U).copy()
                for k in range(3):
                    q=w*(a[PX+k]+(a[OUTWARD]*u[...,k] if k!=1 else 0)); U[sl][...,k]+=q/2; b=list(sl); b[2-k]=slice(sl[2-k].start+1,sl[2-k].stop+1); U[tuple(b)][...,k]+=q/2
        if t<case.wave.arrival[-1]+case.wave.duration[-1]:
            x,z=np.meshgrid((np.arange(n[0])+.5)*h-at[0],(np.arange(n[2])+.5)*h-at[2]); r=np.hypot(x,z); f,co=(v*ground(.6,11,x,z) for v in case.wave.lifted(r,t,t+dt))
            if f.any():
                top=np.interp(r,case.wave.r,case.wave.top); j=soil_top(sim); y=np.arange(n[1])[None,:,None]-j[:,None,:]
                w=np.clip(np.maximum(top,h)[:,None,:]/h-y,0,1)*(y>=0); w/=np.maximum(w.sum(1,keepdims=True),1e-9)*h; S[...,1]+=w*f[:,None,:]; S[...,2]+=w*co[:,None,:]
        sim.S.write(S.astype('f2').tobytes()); sim.gas=gas
        if U is not None: sim.U.write((U*(np.concatenate([sim.rd(sim.F)[...,:3]>0,np.ones(U.shape[:3]+(1,),bool)],-1))).astype('f2').tobytes())
    return put
def measure(sim):
    """Side-on (looking along z), where the dust hides half the light behind it: cloud's top, its greatest width above the low dust, width of the
    column at a tenth of the height, median height and width of the low dust beside it, single-scattering albedo of the cloud's dense middle."""
    h=sim.h; a=sim.rd(sim.S); tau=a[...,:3].sum(-1).sum(0)*h; y=(np.arange(tau.shape[0])+.5)*h; seen=tau>.7; o=dict(t=round(sim.time,2),tau=round(float(tau.max()),1))
    if not seen.any(): return o
    top=float(y[seen.any(1)].max()+h/2); w=seen.sum(1)*h; j=lambda f:min(int(f*top/h),len(y)-1)
    stands=np.where(seen.all(0),len(y),np.argmin(seen,0))*h; low=(stands>0)&(stands<.3*top) # height each upright stands to from the ground
    up=tau*(y[:,None]>.4*top); m=up>up.max()/3; soot=(a[...,0].sum(0)*h)[m].sum(); al=tau[m].sum()
    o.update(top=top,width=float(w[j(.3):].max()),foot=float(w[j(.12)]),low=float(np.median(stands[low])) if low.any() else 0.,reach=float(low.sum()*h),albedo=float((.375*soot+.93*(al-soot))/al))
    return {k:round(v,2) for k,v in o.items()}
def run(name):
    from lab import Sim,view,sheet
    weapon,ground=name.split(); n,h,fx=GRIDS[weapon]; case=Case(name); sim=Sim(n,h,wind=(WIND,0,.5),conf=.25); at=(n[0]*h*fx,0.,n[2]*h/2); ims=[];log=[];t0=time.time()
    size=n[1]*h; put=deposit(case,at); gnd=dict(turf=(.30,.36,.16),sand=(.72,.62,.42),stone=(.45,.45,.45))[ground]
    for age in [x for x in AGES if x<=float(os.environ.get('UNTIL',99))]:
        while sim.time<age-1e-6:
            t=sim.time; dt=.025 if t<.5 else .05 if t<4 else .125; sim.step(min(dt,age-t),deposit=put,vc=COARSE_SETTLE)
        m=measure(sim); log.append(m); print(name,round(time.time()-t0),'s',m,flush=True)
        v=size*(.42 if age<=4 else 1.) # near while small, then the whole grid
        ims.append(view(sim,None,(at[0]+.18*v,2+.05*v,at[2]-1.05*v),(at[0]+.18*v,.36*v,at[2]),res=(320,300),fov=58,dust=tuple(case.dust)))
        sheet(ims,7,f'{OUT}/{weapon}_{ground}.jpg')
    json.dump(log,open(f'{OUT}/{weapon}_{ground}.json','w'))
def combine(weapon):
    from PIL import Image,ImageDraw
    rows=[g for g in('turf','sand','stone') if os.path.exists(f'{OUT}/{weapon}_{g}.jpg')]; ims=[Image.open(f'{OUT}/{weapon}_{g}.jpg') for g in rows]; w,h=ims[0].size; o=Image.new('RGB',(w,h*len(ims))); d=ImageDraw.Draw(o)
    for i,(g,im) in enumerate(zip(rows,ims)):
        o.paste(im,(0,i*h)); log=json.load(open(f'{OUT}/{weapon}_{g}.json'))
        for k,m in enumerate(log): d.text((k*w/7+5,i*h+4),f"{weapon} {g} {AGES[k]} s  top {m.get('top',0):.0f} m",fill=(0,0,0))
    o.resize((w*5//7,h*len(ims)*5//7)).save(f'{OUT}/{weapon}.jpg',quality=80)
def check():
    bad=0
    def same(a,b,what,tol=2e-4):
        nonlocal bad
        a,b=np.atleast_1d(np.array(a,float)),np.atleast_1d(np.array(b,float)); k=np.abs(a-b)>tol*np.abs(b).max()+1e-6
        if k.any(): bad+=1; print('differs:',what,a[k],b[k])
    for name in CASES:
        c=Case(name); q=c.check['cuts']; big=sum(np.abs(e.total) for e in c.em)
        for i in range(1,len(q)): same(sum(e.released(q[i-1],q[i]) for e in c.em)/np.maximum(big,1),np.array(c.check['released'][i-1])/np.maximum(big,1),f'{name} {q[i-1]}…{q[i]} s')
        same(c.wave.total(),c.check['wave'],name+' wave',1e-3); same([weight(.5,12,np.array([.6,.48,.64])),weight(.5,13,np.array([-.6,0,.8])),ground(.6,11,np.array(31.3),np.array(-12.7))],c.check['weights'],name+' weights')
    print(len(CASES),'sources read;',bad,'differences'); return bad
def house():
    """Only the wave: what it lifts lies on ground under open sky; a closed house stays clear."""
    from lab import Sim
    n=(64,32,64);h=1.;g=6;o=np.ones(n[::-1],bool);o[:,:g,:]=False
    o[24:33,g:g+6,44:55]=False;o[25:32,g:g+5,45:54]=True;o[44:51,1:g,44:51]=True
    s=Sim(n,h,wind=(0,0,0),conf=.25,open_cells=o); at=(24.,float(g),32.); put=deposit(Case('missile sand'),at,emitters=False)
    for age in (.25,1.,4.):
        while s.time<age-1e-6: s.step(.05,deposit=put,vc=COARSE_SETTLE)
        a=s.rd(s.S)[...,:3].sum(-1); r=lambda z,y,x:f'{a[z,y,x].mean():.4f}'
        print(f'{age} s: field {r(slice(4,14),slice(g,g+3),slice(40,56))}, closed room {r(slice(25,32),slice(g,g+5),slice(45,54))}, pit {r(slice(44,51),slice(1,4),slice(44,51))}, roof {r(slice(24,33),slice(g+6,g+9),slice(44,55))} 1/m')
if __name__=='__main__':
    k,rest=(sys.argv[1] if len(sys.argv)>1 else 'check'),sys.argv[2:]
    if k=='run': [run(x) for x in rest]
    elif k=='house': house()
    elif k=='sheet': [combine(x) for x in rest]
    else: sys.exit(1 if check() else 0)
