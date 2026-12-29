"""The ground's tremble, offline. tremor.py [variant] -> far/near/mine .wav, each also as the tremble alone. Flash at 2.0 s.
Times and strengths: #1365 (`GroundTremor`)."""
import sys,os,numpy as np,soundfile as sf
from scipy.signal import resample_poly,butter,sosfiltfilt,sosfilt,fftconvolve
R=48000; H=os.path.dirname(os.path.abspath(__file__))+'/'; OGG=H+'../cand/ogg/'; Z=2.0; C=2000.
db=lambda d:10**(np.asarray(d,float)/20)
_c={}
def rec(i,a=0,b=None):
    if i not in _c:
        x,r=sf.read(OGG+'%d.ogg'%i,always_2d=True); x=x[:,[0,-1]]; _c[i]=resample_poly(x,R,r,axis=0) if r!=R else x
    return _c[i][int(a*R):None if b is None else int(b*R)].copy()
def flt(x,lo=None,hi=None,o=2):
    if lo: x=sosfiltfilt(butter(o,lo,'hp',fs=R,output='sos'),x,axis=0)
    if hi: x=sosfiltfilt(butter(o,hi,'lp',fs=R,output='sos'),x,axis=0)
    return x
def rms(x): return np.sqrt((x**2).mean()+1e-15)
def fade(x,a=.01,b=.05):
    n=len(x); t=np.arange(n)/R; e=np.clip(t/a,0,1)*np.clip((n/R-t)/b,0,1); return x*np.sin(e*np.pi/2)[:,None]**2
def put(y,x,t,g=0.):
    i=int(t*R); 
    if i<0: x=x[-i:]; i=0
    n=min(len(x),len(y)-i)
    if n>0: y[i:i+n]+=x[:n]*db(g)
def life(n,lo,hi,sd,rng):
    """Uneven strength, dB: noise between two rates, never a beat."""
    k=200; m=int(n/R*k)+400; w=sosfiltfilt(butter(2,[lo,hi],'bp',fs=k,output='sos'),rng.standard_normal(m))[200:]; w=np.clip(w/w.std()*sd,-2.2*sd,1.6*sd); return np.interp(np.arange(n)/R,np.arange(len(w))/k,w)
def bed(n,rng,hi=170):
    """Rumble without an event of its own: an earthquake's and a far thunder's lows, the two sides from different seconds, their own strength levelled."""
    out=np.zeros((n,2))
    for i,a,b,g in ((222521,1.5,9.5,0),(203281,1,29,-3),(717845,3,58,-1),(855092,5,115,-6)):
        x=rec(i,a,b); x=flt(x,18,hi,3)
        for s in (0,1):
            v=x[:,s]; e=np.sqrt(np.maximum(sosfiltfilt(butter(1,1.2,'lp',fs=R,output='sos'),v*v),1e-12)); v=v/np.maximum(e,e.mean()*.2)
            y=np.zeros(n); L=min(len(v),int(6*R)); X=int(.8*R); p=-int(rng.uniform(0,2)*R)
            while p<n:                                                # pieces laid with equal-power joins
                q=int(rng.uniform(0,max(1,len(v)-L))); w=v[q:q+L].copy(); f=np.sin(np.linspace(0,np.pi/2,X)); w[:X]*=f; w[-X:]*=f[::-1]
                k0=max(0,-p); m=min(L-k0,n-max(0,p)); 
                if m>0: y[max(0,p):max(0,p)+m]+=w[k0:k0+m]
                p+=L-X
            out[:,s]+=y*db(g)
    mono=out.mean(1,keepdims=True); low=flt(np.repeat(mono,2,1),None,60); out=out-flt(out,None,60)*.6+low*.6*1.3    # the lowest nearly from everywhere, no side
    return out/rms(out)
def thud(hi=150,soft=.05,which=149966):
    """One dull push: a muffled far burst, its edge taken off."""
    x=rec(which,0,5) if which==149966 else rec(320788,42.0,50); x=flt(x,17,hi,3); t=np.arange(len(x))/R; k=np.argmax(np.abs(x).max(1)>.05*np.abs(x).max()); x=x[max(0,k-int(.02*R)):]; t=t[:len(x)]
    x=x*(1-np.exp(-(t/soft)**1.5))[:,None]; return fade(x,.005,.4)/np.sqrt((x[:R]**2).mean())
def tremble(n,at,rng,rise,push,train,length,seed_hi=170):
    """Level curve (dB) of the bed after the arrival: up over `rise`, the train sags over `length` seconds, trembling faintly and unevenly (a slow deep flutter reads as a heartbeat)."""
    t=np.arange(n)/R-at; e=np.where(t>0,1-np.exp(-(np.maximum(t,0)/rise)**2),0)*np.exp(-np.maximum(t-length*.35,0)/(length*.3))
    return bed(n,rng,seed_hi)*(e*db(life(n,.25,1.1,2.5,rng)+life(n,3,14,1.5,rng)+train))[:,None]
def hum(n,front,grow,rng,top,hi=150):
    """What outruns the air: it grows toward the front and is gone under it. Strength follows the nearing (no rise in pitch: the filter stands still)."""
    t=np.arange(n)/R-front; g=np.where(t<0,np.clip(1+t/grow,0,1)**2.2,np.exp(-np.maximum(t,0)/.25)); return bed(n,rng,hi)*(g*db(life(n,.3,1.2,1.5,rng)+life(n,3,14,1.2,rng)+top))[:,None]
def pan(x,p):
    x=x.mean(1) if x.ndim>1 else x; a=(p+1)*np.pi/4; return np.stack([x*np.cos(a),x*np.sin(a)],1)*1.2
def rattle(n,env,rng,g):
    """Loose things of the houses round: panes and shelves, driven by the ground's own strength over a threshold."""
    y=np.zeros((n,2))
    a=flt(rec(232244,3,10.5),350,None); b=flt(rec(329555,13,21),350,None); w=flt(rec(616614,17,29),200,6000)
    for x,p,q,lp in ((a,-.7,0,3800),(b,.65,-2.5,3000),(w,.1,-3,2500)):
        x=flt(x,None,lp); z=pan(x,p); z/=rms(z); s=int(rng.uniform(0,.5)*R); z=np.concatenate([z]*(1+n//len(z)))[s:s+n] if len(z)-s<n else z[s:s+n]; z=np.pad(z,((0,n-len(z)),(0,0))); y+=z*db(q)
    return y*(np.clip(env,0,1.3)*db(life(n,.8,4,4,rng)+g))[:,None]
CR=[(521956,.0,.45),(521956,.55,1.6),(391919,.3,1.2),(391919,1.2,2.25),(426174,1.1,2.0),(426174,2.9,3.8),(426174,4.5,5.5),(426174,6.0,6.9),(426174,7.6,8.6)]
def grit(n,rate,rng,g,fall=.6,lp=9000,quiet=None):
    """Crumbs from the ceiling: each trickle lands a fall's time after the shake that loosened it; `rate(t)` trickles a second."""
    y=np.zeros((n,2)); t=0.; ts=[]
    while t<n/R:
        t+=.02
        if rng.random()<rate(t)*.02:
            i,a,b=CR[rng.integers(len(CR))]; x=flt(rec(i,a,b),700,lp); x=fade(x,.03,.35); x=pan(x[:,rng.integers(2)],rng.uniform(-.95,.95)); x/=np.sqrt((x**2).mean(1).max()+1e-12)*.25+rms(x); d=rng.uniform(0,1)**.7*14
            put(y,x,t+fall*rng.uniform(.8,1.15),g-d-(quiet(t) if quiet else 0)); ts.append(t)
    return y,ts
def pebbles(n,rate,rng,g):
    y=np.zeros((n,2)); src=flt(rec(575449,20.5,60),900,8000); e=np.abs(src).max(1); k=int(.09*R); pk=[i for i in range(k,len(e)-k,k//2) if e[i:i+k//2].max()==e[i-k:i+k].max() and e[i:i+k//2].max()>.12*e.max()]
    for j in range(int(n/R*50)):
        t=j/50
        if rng.random()<rate(t)/50:
            i=pk[rng.integers(len(pk))]; i+=int(np.argmax(e[i:i+k//2])); w=src[i-int(.004*R):i+int(.07*R)]; w=fade(w,.002,.05); p=rng.uniform(-.8,.8); w=pan(w[:,0],p)/np.abs(w).max()
            u=t; h=rng.uniform(.05,.12); q=g-rng.uniform(0,10)
            for _ in range(rng.integers(1,5)): put(y,w,u,q); u+=h; h*=.7; q-=4      # a hop, then smaller ones
    return y
def room(x,rng,s=.45,hp=60,lp=2600,wet=-9):
    """A drift: close walls, short and dull."""
    n=int(s*R); t=np.arange(n)/R; h=rng.standard_normal((n,2))*np.exp(-t/(s/5))[:,None]; F=np.fft.rfft(h,2*n,axis=0); h=np.fft.irfft(F/np.abs(F)**.85,2*n,axis=0)[:n]*np.minimum(1,(n-np.arange(n))/(.1*n))[:,None]; h=flt(h,hp,lp,1); h/=np.sqrt((h**2).sum(0)); return x+np.stack([fftconvolve(x[:,i],h[:,i])[:len(x)] for i in (0,1)],1)*db(wet)
def base(p):
    x,r=sf.read(p,always_2d=True); assert r==R; return x
class Law:
    """#1365's GroundTremor: two pushes, cm/s of the ground."""
    def __init__(o,fa,f,wa,w,hz,half): o.fa,o.f,o.wa,o.w,o.hz=fa,f,wa,w,hz; o.lead=1.2*half/(w-half)          # half: its speed 1.2 s before the front
    def first(o,t): u=t-o.fa; return np.where(u<0,0,o.f*np.minimum(1,4*o.hz*np.maximum(u,0))*np.exp(-np.maximum(u,0)*o.hz))
    def wave(o,t):
        b=o.w*np.minimum(1,4*o.hz*np.maximum(t-o.fa,0))/(1+np.maximum(o.wa-t,0)/o.lead); return np.where(t<o.fa,0,np.where(t<o.wa,b,o.w*np.exp(-np.maximum(t-o.wa,0)*o.hz)))
FARL=Law(2.75,.49,24.39,.61,2.3,.32); NEARL=Law(.75,.94,5.27,1.42,4.3,.53); MINEL=Law(.75,.47,5.27,.64,4.3,.24)
def loud(v,top): return 20*np.log10(np.maximum(v,1e-9))+top           # the sound goes with the ground's speed: 1 cm/s = `top` dB
def laid(n,law,rng,top,hi,ring,after=True):
    """The bed led by the law. The swing itself (2-4 Hz) is under hearing: heard is the rumble it carries, and what the ground still gives back for `ring` s after a push."""
    t=np.arange(n)/R-Z; v=np.hypot(law.first(t),law.wave(t)); k=R//100; e=v[::k]; o=np.zeros(len(e)); a=0.; d=np.exp(-.01/ring)
    for i,x in enumerate(e): a=max(x,a*d); o[i]=a
    v=np.interp(np.arange(n),np.arange(len(o))*k,o)
    if not after: v=v*np.where(t<law.wa,1,np.exp(-np.maximum(t-law.wa,0)/.3))        # in the open the blow of the air is over it
    return bed(n,rng,hi)*(db(np.maximum(loud(v,top),-110)+life(n,.25,1.1,2.,rng)+life(n,3,14,1.5,rng)))[:,None],v
V=dict(b=dict(top=-19.5,thud=-16.5,rat=-45),c=dict(top=-16.5,thud=-14,rat=-43))
def far(v):
    x=base(H+'../g/ringfar.wav'); n=len(x); rng=np.random.default_rng(71); L=FARL
    y,_=laid(n,L,rng,v['top'],150,1.6,False); put(y,thud(110,.16),Z+L.fa-.05,loud(L.f,v['thud']))
    return x,y
def near(v):
    x=base(H+'../g/tnear.wav'); n=len(x); rng=np.random.default_rng(72); L=NEARL
    y,g=laid(n,L,rng,v['top'],170,1.0,False); put(y,thud(150,.05),Z+L.fa-.02,loud(L.f,v['thud']))
    t=np.arange(n)/R-Z; e=np.clip((g-.15)/1.2,0,1)*np.where(t<L.wa,1,np.exp(-np.maximum(t-L.wa,0)/.12)); ears=np.interp(t,[0,2.2,4.2],[-9,-7,0]); y+=rattle(n,e,rng,v['rat']+3)*db(ears)[:,None]
    return x,y
def mine(v):
    """20 blocks down: no blow of the air. The first push from the side, the second overhead, half as strong again and longer."""
    n=int(24*R); rng=np.random.default_rng(73); L=MINEL; T=v['top']+2
    y,g=laid(n,L,rng,T,200,1.7); put(y,thud(170,.04),Z+L.fa-.02,loud(L.f,v['thud']+1)); put(y,thud(180,.03),Z+L.wa-.02,loud(L.w,v['thud']+4)); put(y,thud(200,.03,1),Z+L.wa,loud(L.w,v['thud']-1))
    s=lambda t: float(np.interp(t*R,np.arange(0,n,480),g[::480]))/L.w; fr=Z+L.wa
    q,ts=grit(n,lambda t:30*max(0,s(t)-.06)+(1.1 if fr+4<t<fr+11 else 0),rng,-19,quiet=lambda t:np.interp(t,[fr+2.5,fr+5,fr+11],[0,8,14])); p=pebbles(n,lambda t:45*max(0,s(t)-.15)**1.3,rng,-16)
    y=room(y,rng,.5,30,500,-10)+room(q+p,rng,.4,200,3500,-11); y*=.85/np.abs(y).max(); y*=np.interp(np.arange(n)/R,[0,n/R-1.5,n/R],[1,1,0])[:,None]
    return np.zeros((n,2)),y
FAR,NEAR=Z+24.39,Z+5.27
def main(names):
    for k in names:
        v=V[k]
        for nm,f in (('far',far),('near',near),('mine',mine)):
            if nm=='mine' and k!=names[0]: continue
            x,y=f(v); m=x+y; print(k,nm,'peak base %.2f mix %.2f tremble alone %.2f rms max'%(abs(x).max(),abs(m).max(),abs(y).max()))
            sf.write(H+'%s_%s.wav'%(k,nm),m,R,subtype='FLOAT'); sf.write(H+'%s_%s_alone.wav'%(k,nm),y,R,subtype='FLOAT')
if __name__=='__main__': main(sys.argv[1:] or ['b','a','c'])
