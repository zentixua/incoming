"""Does the passing wave read as a blow to a person? judge.py OUT.json FILE@FRONT@NAME ...   FRONT = second of the front ("auto" = the most prominent onset). The first 60 s are read;
swell and jump need 4 s of sound before the front, else nan.
Heard blind: two networks taught by people's labels (AST on AudioSet, CLAP). By standards: onset prominence P (Nordtest NT ACOU 112), loudness in sone (ISO 532-1),
sharpness in acum (DIN 45692), prominence of the strongest tone in any .75 s, short ones too (dB over the neighbourhood, after ECMA-418-1). Liking: Audiobox Aesthetics (Meta), ratings of listeners, 1-10."""
import sys,json,warnings,numpy as np,soundfile as sf,torch;warnings.filterwarnings('ignore');torch.set_num_threads(2)
from scipy import signal as S
R=48000
T=['a huge explosion','the shock wave of a distant explosion hits','thunder strikes','a propeller airplane flies by','a jet aircraft passes overhead','a motorcycle or car passes by','a train passes','strong wind','ocean waves and a waterfall','an earthquake rumble','electronic synthesizer drone','music']
BLOW,ENGINE=[0,1,2],[3,4,5,6]
AS_B={'Explosion','Burst, pop','Boom','Thunder','Eruption','Artillery fire','Gunshot, gunfire','Thunderstorm','Fireworks','Bang','Thump, thud'};AS_E={'Vehicle','Aircraft','Fixed-wing aircraft, airplane','Propeller, airscrew','Motorcycle','Car','Engine','Jet engine','Aircraft engine','Motor vehicle (road)','Train','Car passing by','Race car, auto racing','Accelerating, revving, vroom','Boat, Water vehicle','Motorboat, speedboat','Helicopter'}
def aw(x):
    F=np.fft.rfftfreq(len(x),1/R);f=F**2+1e-9;A=12194**2*f*f/((f+20.6**2)*np.sqrt((f+107.7**2)*(f+737.9**2))*(f+12194**2))*1.2589;return np.fft.irfft(np.fft.rfft(x)*A,len(x))
def fast(x,tc=.125):
    a=np.exp(-1/(R*tc));return 10*np.log10(S.lfilter([1-a],[1,-a],x*x)[::R//200]+1e-12)       # Fast, 200 Hz
def onset(L,i0,i1):
    d=np.diff(L)*200;best=(0,0,0,0);i=i0
    while i<min(i1,len(d)):
        if d[i]>10:
            j=i
            while j<len(d) and d[j]>10:j+=1
            LD=L[j]-L[i];OR=max((L[j]-L[i])/((j-i)/200),1);P=3*np.log10(OR)+2*np.log10(max(LD,1));best=max(best,(P,OR,LD,i/200));i=j
        i+=1
    return best
def tones(x):
    m=(0,0)
    for i in range(0,max(1,len(x)-R//2),R//4):
        F,P=S.welch(x[i:i+R//2+R//4],R,nperseg=16384 if len(x)-i>16384 else len(x)-i);p=10*np.log10(P+1e-16);k=(F>60)&(F<4000);b=S.medfilt(p,41);d=(p-b)[k]
        if d.max()>m[0]:m=(float(d.max()),float(F[k][d.argmax()]))
    return m
def main():
    from transformers import ASTForAudioClassification,ASTFeatureExtractor,ClapModel,ClapProcessor
    from audiobox_aesthetics.infer import initialize_predictor
    from mosqito.sq_metrics import loudness_zwtv,sharpness_din_from_loudness
    n='MIT/ast-finetuned-audioset-10-10-0.4593';A=ASTForAudioClassification.from_pretrained(n).eval();AF=ASTFeatureExtractor.from_pretrained(n)
    c='laion/clap-htsat-unfused';C=ClapModel.from_pretrained(c).eval();CP=ClapProcessor.from_pretrained(c);X=initialize_predictor();out=[]
    for s in sys.argv[2:]:
        p,z,name=s.split('@');x,r=sf.read(p,always_2d=True);x=x.mean(1);x=S.resample_poly(x,R,r) if r!=R else x;x=x[:60*R]
        L=fast(aw(x))
        if z=='auto':z=onset(L,0,len(L))[3]
        z=float(z);i=lambda t:int(np.clip(z+t,0,len(x)/R)*R);w=x[i(-4):i(5)];g=w/(abs(w).max()+1e-9)*.7
        P=onset(L,int(max(0,z-.4)*200),int((z+.6)*200))
        e=lambda a,b:10*np.log10((aw(x)[i(a):i(b)]**2).mean()+1e-12) if i(b)>i(a)+R//10 else float('nan')
        with torch.no_grad():
            l=torch.sigmoid(A(**AF(S.resample_poly(g,1,3),sampling_rate=16000,return_tensors='pt')).logits)[0].numpy();lab=A.config.id2label
            o=C(**CP(text=T,audio=[g.astype(np.float32)],sampling_rate=R,return_tensors='pt',padding=True)).logits_per_audio.softmax(-1)[0].numpy()
        q=X.forward([{'path':torch.tensor(g,dtype=torch.float32)[None],'sample_rate':R}])[0]
        v=x[i(-1):i(3)];v=v/np.sqrt((v**2).mean())*2e-5*10**(85/20)      # the ear at 85 dB
        N,Ns,bark,t=loudness_zwtv(v,R,field_type='free');sh=sharpness_din_from_loudness(N,Ns);t=np.asarray(t);pk=N.max();k=N>.1*pk
        d=dict(name=name,front=round(z,2),blow=float(o[BLOW].sum()),engine=float(o[ENGINE].sum()),clap=T[int(o.argmax())],
          as_blow=float(max(l[a] for a in lab if lab[a] in AS_B)),as_engine=float(max(l[a] for a in lab if lab[a] in AS_E)),ast=[lab[int(a)] for a in l.argsort()[::-1][:3]],
          P=P[0],rate=P[1],step=P[2],swell=e(-.6,-.1)-e(-4,-3),jump=e(0,.3)-e(-.6,-.1),tone=tones(x[i(-4):i(5)]),sone=float(pk),sharp=float(np.average(np.asarray(sh)[k],weights=N[k])),enjoy=q['CE'],quality=q['PQ'])
        out.append(d);print('%-26s blow %.2f engine %.2f | AS %.2f/%.2f %-34s| P %4.1f (%4.0f dB/s, %2.0f dB) swell %5.1f jump %5.1f | tone %2.0f @%4.0f | sone %3.0f sharp %.2f | enjoy %.1f quality %.1f'%(name[:26],d['blow'],d['engine'],d['as_blow'],d['as_engine'],','.join(d['ast'])[:34],P[0],P[1],P[2],d['swell'],d['jump'],*d['tone'],pk,d['sharp'],d['enjoy'],d['quality']),flush=True)
    json.dump(out,open(sys.argv[1],'w'),indent=1,default=float)
main()
