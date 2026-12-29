"""What the tremble reads as: hear.py FILE@from@to@name ... (CLAP over windows, AST labels, steady tones; ISO loudness is in sone.py)"""
import sys,os,warnings; warnings.filterwarnings('ignore'); os.environ['HF_HUB_OFFLINE']='1'
import numpy as np,soundfile as sf,torch; A=sys.argv[1:]; sys.argv=['x']; S=os.path.dirname(os.path.abspath(__file__))+'/../'; sys.path[:0]=[S+'cand']
import lib; from scipy import signal as G; from transformers import ASTForAudioClassification,ASTFeatureExtractor
n='MIT/ast-finetuned-audioset-10-10-0.4593'; M=ASTForAudioClassification.from_pretrained(n).eval(); F=ASTFeatureExtractor.from_pretrained(n)
T=['an earthquake rumble','distant rolling thunder','a deep underground rumble','a muffled distant explosion','rocks and dirt falling in a cave','dishes and windows rattling','an engine idling','a truck or a bus driving by','an airplane','a train passing','music','an electronic synthesizer drone','wind','a heartbeat']
V=lib.text(T); g=[0,1,2,3,4,5]; e=[6,7,8,9]; m=[10,11]
for a in A:
    p,t0,t1,name=a.split('@'); x,r=sf.read(p,always_2d=True); x=x[int(float(t0)*r):int(float(t1)*r)].mean(1); x=G.resample_poly(x,48000,r) if r!=48000 else x
    q=100*lib.emb([x])[0]@V.T; q=np.exp(q-q.max()); q/=q.sum()
    y=G.resample_poly(x,1,3); y=y/np.abs(y).max()*.7
    with torch.no_grad(): l=torch.sigmoid(M(**F(y,sampling_rate=16000,return_tensors='pt')).logits)[0].numpy()
    f,P=G.welch(x,48000,nperseg=min(len(x),24000)); d=10*np.log10(P+1e-16); d=d-G.medfilt(d,15); k=(f>22)&(f<2000)
    # a beat of an engine: the strongest line in the envelope's spectrum 2-30 Hz against its neighbours
    v=G.sosfiltfilt(G.butter(2,[25,200],'bp',fs=48000,output='sos'),x); v=np.sqrt(G.resample_poly(v*v,1,480).clip(1e-14)); v=np.log(v+1e-6); f2,Q=G.welch(v-v.mean(),100,nperseg=min(len(v),300)); b=10*np.log10(Q+1e-12); b=b-G.medfilt(b,9); w=(f2>2)&(f2<30)
    o=l.argsort()[::-1][:4]
    print('%-22s ground %.2f engine %.2f music %.2f | %-30s| tone %4.1f@%3.0f beat %4.1f@%4.1f | %s'%(name,q[g].sum(),q[e].sum(),q[m].sum(),T[int(q.argmax())],d[k].max(),f[k][d[k].argmax()],b[w].max(),f2[w][b[w].argmax()],', '.join('%s %.2f'%(M.config.id2label[int(i)],l[i]) for i in o)),flush=True)
