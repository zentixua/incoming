import glob,json,warnings,numpy as np,soundfile as sf,torch;warnings.filterwarnings('ignore')
from scipy import signal as S
from transformers import ClapModel,ClapProcessor
R=48000;c='laion/clap-htsat-unfused';C=ClapModel.from_pretrained(c).eval();CP=ClapProcessor.from_pretrained(c)
T=['a single gunshot','a cannon firing','a firework or firecracker','a door slam','a grenade explosion','a huge bomb explosion with a long rumbling roar','the shock wave of a nuclear bomb arrives, enormous blast and roaring wind','thunder']
L=[(f,27.4 if 'far' in f else 5.84) for f in sorted(glob.glob('c/*.flac'))]+[(x['wav'].replace('ref/','../judge/ref/'),None) for x in json.load(open('../judge/ref.json')) if x['kind']=='liked']+[('../judge/film.wav',87),('../judge/film.wav',10.7),('../judge/far.wav',3.0)]
for f,z in L:
    x,r=sf.read(f,always_2d=True);x=x.mean(1);x=S.resample_poly(x,R,r) if r!=R else x
    e=np.sqrt(np.convolve(x*x,np.ones(4800)/4800,'same'))
    if z is None:z=max(0,e.argmax()/R-.1)
    w=x[int(max(0,z-.3)*R):int((z+4.5)*R)];w=w/(abs(w).max()+1e-9)*.7
    l=20*np.log10(e[int(z*R):int((z+9)*R)]+1e-9);p=l[:R//2].max()
    sm=np.array([10*np.log10((x[int((z+t)*R):int((z+t+.5)*R)]**2).mean()+1e-12) for t in (0,.5,1,1.5,2,3)]) if len(x)>(z+3.5)*R else np.full(6,np.nan)
    E=np.cumsum(x[int(z*R):int((z+8)*R)]**2);t90=np.searchsorted(E,.9*E[-1])/R
    F,P=S.welch(x[int(z*R):int((z+2)*R)],R,nperseg=8192);low=10*np.log10(P[(F>25)&(F<90)].sum()/P[(F>300)&(F<5000)].sum())
    with torch.no_grad():o=C(**CP(text=T,audio=[w.astype(np.float32)],sampling_rate=R,return_tensors='pt',padding=True)).logits_per_audio.softmax(-1)[0].numpy()
    print('%-28s@%5.1f after peak dB %s | 90%% energy %.2fs | low/mid %4.0f | small(gun,cannon,firework,door,grenade) %.2f BIG %.2f: %s'%(f.split('/')[-1][:28],z,' '.join('%4.0f'%(v-p) for v in sm),t90,low,o[:5].sum(),o[5]+o[6],T[o.argmax()][:30]))
