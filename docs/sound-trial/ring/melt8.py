"""The ring in the ears that bends, scrapes and lets the roar grow out of it. All synthesis. melt.py IN.flac OUT.flac [gain dB]"""
import numpy as np,soundfile as sf,sys
from scipy.ndimage import gaussian_filter1d
from scipy.signal import iirpeak,lfilter,butter,sosfilt
x,R=sf.read(sys.argv[1],always_2d=True);G=float(sys.argv[3]) if len(sys.argv)>3 else 0
n=len(x);t=np.arange(n)/R;F=3.0
db=lambda v:10**(np.asarray(v)/20)
def sm(a,b,q=t):
    u=np.clip((q-a)/(b-a),0,1);return u*u*(3-2*u)
def slow(seed,s,m=n):
    r=np.random.default_rng(seed);k=int(m/R*100)+4;q=gaussian_filter1d(r.standard_normal(k),100*s);return np.interp(np.arange(m)/R,np.arange(k)/100,q/q.std())
def env(a,b,c,d):return sm(F+a,F+b)*(1-sm(F+c,F+d))
out=np.zeros((n,2))
# 0 the roar holds back while the ring melts: it is there from the first sight, low and dull, and opens as the lower voices widen into it
from scipy.signal import sosfiltfilt
X=np.zeros_like(x);E=[24,250,700,2000,20000]
rest=x.copy()
for i,(hi,d0,a,b) in enumerate([(160,6,5.8,9.5),(600,12,6.4,10.3),(2200,17,7.0,11.2),(None,24,7.8,12)]):
    band=rest if hi is None else sosfiltfilt(butter(2,hi,fs=R,output='sos'),rest,axis=0)
    X+=band*(db(-d0*sm(F+3.2,F+4.6)*(1-sm(F+a,F+b)))[:,None]); rest=rest-band
k=sm(F+2.6,F+3.4)*(1-sm(F+8,F+9))
notch=sosfiltfilt(butter(2,[4600,5000],'bandstop',fs=R,output='sos'),X,axis=0);X=X*(1-k)[:,None]+notch*k[:,None]
# four faint steady notes of the recordings under the coming back of hearing
g=X.copy()
for f0 in (312,659,917,1512): g=sosfiltfilt(butter(2,[f0*.965,f0*1.035],'bandstop',fs=R,output='sos'),g,axis=0)
k=sm(F+3.4,F+4)*(1-sm(F+7.5,F+9)); X=X*(1-k)[:,None]+g*k[:,None]
ORIG=x;x=X
def tone(f,e,seed,width=0,rough=0,pan=0.):
    """f Hz over time, e amplitude; width: slow shiver of pitch, Hz; rough: how much it scrapes"""
    r=np.random.default_rng(seed);p=2*np.pi*np.cumsum(f+width*slow(seed+1,.09))/R+r.uniform(0,6.28)
    a=1.
    if rough:
        q=slow(seed+2,.012);a=(1-rough)+rough*np.clip(.5+.7*q,0,1.8)
    y=np.sin(p)*e*a
    out[:,0]+=y*np.cos(np.pi/4*(1+pan));out[:,1]+=y*np.sin(np.pi/4*(1+pan))
# 1-2 the ring sinks, and thin voices tear off it, each sliding down in steps; a long echo keeps every pitch they have passed, so the ring smears and scrapes
from scipy.signal import fftconvolve
from scipy.interpolate import PchipInterpolator
K=float(sys.argv[5]) if len(sys.argv)>5 else 1.   # how long it takes, 1 = 5 s
def line(p):
    q,v=zip(*p);q=F+4+(np.array(q)-4)*K;return PchipInterpolator(q,v)(np.clip(t,q[0],q[-1]))
def vol(p):
    q,v=zip(*p);q=F+4+(np.array(q)-4)*K;return db(np.interp(t,q,v))*((t>q[0])&(t<q[-1]))
main=[(2.4,4752),(3.6,4744),(4.4,4770),(5.4,4735),(6.6,4668),(7.6,4692),(9,4722),(11,4748),(14,4755)]
V=[ # pitch, level, scrape, side
 (main,[(2.4,-80),(3.4,-43),(4.4,-40.5),(9,-41.5),(11,-46),(14,-80)],0,0.),
 ([(5.0,3585),(5.7,3570),(6.3,3530),(6.7,3440),(6.95,3330),(7.3,3312),(9.2,3290)],[(5,-80),(5.5,-54),(6.0,-42),(6.5,-40),(7.2,-42),(8,-48),(9.2,-80)],.5,-.45),
 ([(5.9,3345),(6.6,3330),(7.2,3300),(9,3284)],[(5.9,-80),(6.4,-52),(7.0,-43),(7.6,-46),(9,-80)],.6,.35),
 ([(6.6,4085),(7.2,4100),(7.6,4030),(7.9,3900),(8.3,3860),(8.65,3700),(9.6,3680)],[(6.6,-80),(7.0,-48),(7.4,-41),(8,-44),(8.5,-45),(9,-52),(9.6,-80)],.55,.5),
 ([(6.2,4420),(6.9,4395),(7.3,4310),(8.4,4290)],[(6.2,-80),(6.8,-56),(7.2,-46),(7.6,-51),(8.4,-80)],.7,-.3),
 ([(6.8,5990),(7.3,5930),(7.7,5960),(8.4,5880)],[(6.8,-80),(7.1,-52),(7.4,-47.5),(7.8,-53),(8.4,-80)],1.,.15),
 ([(6.8,2925),(7.6,2895),(8.6,2880)],[(6.8,-80),(7.3,-56),(7.9,-58),(8.6,-80)],.7,-.6),
 # whispers before it, one here, one there
 ([(4.6,3680),(5.2,3665)],[(4.6,-80),(4.8,-57),(5.0,-59),(5.2,-80)],.6,.6),
 ([(4.8,4405),(5.4,4412)],[(4.8,-80),(5,-60),(5.2,-62),(5.4,-80)],.6,-.6),
 ([(4.9,5850),(5.6,5800)],[(4.9,-80),(5.1,-59),(5.4,-62),(5.6,-80)],.8,-.2),
 ([(5.5,5160),(6.3,5130)],[(5.5,-80),(5.8,-61),(6,-62),(6.3,-80)],.8,.4),
]
high=np.zeros((n,2))
for i,(pp,vv,ro,pan) in enumerate(V):
    f=line(pp)+(2 if i==0 else 13 if ro<.9 else 45)*slow(200+i,.10 if ro<.9 else .02)
    ph=2*np.pi*np.cumsum(f)/R+i
    a=1. if ro==0 else (1-ro*.6)+ro*.6*np.clip(.6+.7*slow(300+i,.03),0,2)
    y=np.sin(ph)*vol(vv)*a
    high+=y[:,None]*np.array([np.cos(np.pi/4*(1+pan)),np.sin(np.pi/4*(1+pan))])
m=int(4.5*R);u=np.arange(m)/R
echo=np.stack([fftconvolve(high[:,c]+.5*high[:,1-c],np.random.default_rng(60+c).standard_normal(m)*10**(-3*u/3.6)*np.clip(u/.05,0,1))[:n] for c in (0,1)],1)
echo*=1.05*high.std()/echo.std()
high+=echo
# the head they sound in: a short dark room, so that nothing begins or ends sharply
m=int(2.2*R);u=np.arange(m)/R
wet=np.stack([fftconvolve(out[:,c],sosfilt(butter(1,5200,fs=R,output='sos'),np.random.default_rng(60+c).standard_normal(m)*10**(-3*u/1.8)*np.clip(u/.03,0,1)))[:n] for c in (0,1)],1)
wet*=0;out=high*(1-sm(F+9,F+11.5))[:,None]
br=np.ones(n)
if len(sys.argv)>4: W=float(sys.argv[4]);br=db(-16*sm(W-.6,W-.12))*(t<W)
y=out*db(G)*br[:,None]
sf.write(sys.argv[2],np.clip(x+y,-.98,.98),R);sf.write(sys.argv[2].replace('.flac','_only.flac'),np.clip(y*4,-1,1),R)
print('peak',abs(x+y).max(),'melt rms',[round(20*np.log10(np.sqrt((y[int((F+s)*R):int((F+s+1)*R)]**2).mean())+1e-9)) for s in range(3,21)])
