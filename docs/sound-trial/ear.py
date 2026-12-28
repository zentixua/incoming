"""How alike two moments of sound are to the ear, loudness taken out. python ear.py REF.wav@FLASH TAKE.wav@FLASH [SEGMENTS.json]
Per moment: timbre (third octaves, dB), texture (how each band flickers, McDermott & Simoncelli's statistics), tone, and CLAP, a network that knows sounds.
Scale: `itself` = the reference's own halves (best reachable), `noise` = pink noise of the same envelope (what a dead hiss gets)."""
import sys,json,warnings,numpy as np,soundfile as sf; warnings.filterwarnings('ignore')
from scipy.signal import resample_poly,butter,sosfiltfilt,stft
R=48000
SEG={'swirl':[(-.25,.3),(-.05,.45)],'blow':[(.2,2.2),(.1,2.1)],'deaf':[(5,15),(1.8,3.2)],'return':[(20,27),(3.2,4.2)],'roar':[(28,36),(4.2,6.5)],'stream':[(72.5,76.3),(10,12.9)],'wave':[(76.3,78.3),(12.95,14.95)],'after':[(78.3,82),(15,19)]}
def load(a):
    p,z=a.rsplit('@',1); x,r=sf.read(p,always_2d=True); m=x.mean(1); m=resample_poly(m,R,r) if r!=R else m; return m,float(z)
def cut(m,z,s): return m[max(0,int((z+s[0])*R)):int((z+s[1])*R)]
def norm(x): return x*(.05/(np.sqrt((x*x).mean())+1e-9))
C=1000*2.**(np.arange(-15,13)/3.)            # 31 Hz .. 16 kHz
def timbre(x):
    n=min(8192,len(x)); f,t,Z=stft(x,R,nperseg=n,noverlap=n//2); P=(abs(Z)**2).mean(1)
    e=[P[(f>=c/2**(1/6))&(f<c*2**(1/6))].sum() if ((f>=c/2**(1/6))&(f<c*2**(1/6))).any() else P[abs(f-c).argmin()] for c in C]; e=10*np.log10(np.array(e)+1e-12); return e-e.max()
def tdist(a,b): w=np.clip((np.maximum(a,b)+50)/50,0,1); return (w*abs(a-b)).sum()/w.sum()
BD=[(30,80),(80,200),(200,500),(500,1200),(1200,3000),(3000,7000),(7000,14000)]; MD=[(1,2),(2,4),(4,8),(8,16),(16,32),(32,64)]
def texture(x):
    o=[]; E=[]
    for lo,hi in BD:
        y=sosfiltfilt(butter(3,[lo,hi],'band',fs=R,output='sos'),x); e=np.sqrt(np.maximum(resample_poly(y*y,1,240),0)+1e-14)  # 200 Hz envelope
        t=np.arange(len(e)); k=max(1,min(3,len(e)//100)); e=e/np.maximum(np.polyval(np.polyfit(t,e,k),t),e.mean()*.2); E.append(e)
        S=abs(np.fft.rfft((e-e.mean())*np.hanning(len(e))))**2/len(e)**2*8/3*2; f=np.fft.rfftfreq(len(e),1/200)
        o+=[10*np.log10(S[(f>=a)&(f<b)].sum()+1e-4) if ((f>=a)&(f<b)).any() else np.nan for a,b in MD]
    c=np.corrcoef(E)[np.triu_indices(len(BD),1)]; return np.array(o),c
def xdist(a,b): d=abs(a[0]-b[0]); return np.nanmean(d),abs(a[1]-b[1]).mean()
def pink(n,x):
    r=np.random.default_rng(1).normal(size=n); F=np.fft.rfft(r); F/=np.sqrt(np.arange(len(F))+1.); y=np.fft.irfft(F,n); k=R//4; e=np.sqrt(np.convolve(x*x,np.ones(k)/k,'same')); return y*e
_m=None
def clap(xs):
    global _m; import torch
    from transformers import ClapModel,ClapProcessor
    if _m is None: n='laion/clap-htsat-unfused'; _m=(ClapModel.from_pretrained(n).eval(),ClapProcessor.from_pretrained(n))
    out=[]
    for x in xs:
        y=norm(x); y=np.tile(y,int(np.ceil(10*R/len(y))))[:10*R] if len(y)<10*R else y[:10*R]
        with torch.no_grad():
            i=_m[1](audio=[y.astype(np.float32)],sampling_rate=R,return_tensors='pt'); v=_m[0].audio_projection(_m[0].audio_model(**i).pooler_output)[0].numpy()
        out.append(v/np.linalg.norm(v))
    return out
def main():
    A,za=load(sys.argv[1]); B,zb=load(sys.argv[2]); seg=json.load(open(sys.argv[3])) if len(sys.argv)>3 else SEG
    print('%-8s| timbre dB: ours itself noise | texture dB: ours itself noise | clap: ours itself noise'%'moment')
    for k,(s,o) in seg.items():
        a=norm(cut(A,za,s)); b=norm(cut(B,zb,o)); h=len(a)//2; n=norm(pink(len(a),a)); T=[timbre(q) for q in (a,b,a[:h],a[h:],n)]; X=[texture(q) for q in (a,b,a[:h],a[h:],n)]; V=clap([a,b,a[:h],a[h:],n])
        print('%-8s|      %5.1f %5.1f %5.1f         |      %5.1f %5.1f %5.1f          |  %5.2f %5.2f %5.2f'%(k,tdist(T[0],T[1]),tdist(T[2],T[3]),tdist(T[0],T[4]),xdist(X[0],X[1])[0],xdist(X[2],X[3])[0],xdist(X[0],X[4])[0],V[0]@V[1],V[2]@V[3],V[0]@V[4]))
if __name__=='__main__': main()
