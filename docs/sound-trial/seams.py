"""The joins of the nuclear scene's sound in numbers: what the ear takes for a cut, a second start or a fresh event.
python3 seams.py NAME=file.wav@FLASH[:WAVE] ...   FLASH, WAVE: seconds in the file (WAVE counted from the flash). Needs numpy scipy soundfile."""
import sys,numpy as np,soundfile as sf
from scipy.signal import stft
B=[(20,80),(80,250),(250,1000),(1000,3000),(3000,8000),(8000,14000)]
def load(p,z,n=2048,hop=.01):
    x,r=sf.read(p,always_2d=True); m=x.mean(1); h=int(r*hop); f,t,Z=stft(m,r,nperseg=n,noverlap=n-h); return f,t-z,abs(Z)**2
def lv(P,sel,w):  # smoothed level in dB
    e=P[sel].sum(0); return 10*np.log10(np.convolve(e,np.ones(w)/w,'same')+1e-13)
def cross(t,e,a,b,part=.5):  # when a rise inside [a,b] has done `part` of its way in dB
    q=(t>=a)&(t<b); T,E=t[q],e[q]; k=E.argmax(); lo=E[:max(k,1)].min(); i=np.argmax(E>=lo+part*(E[k]-lo)); return T[i],lo,E[k],T[k]
def report(name,p,z,wave):
    f,t,P=load(p,z); L=[lv(P,(f>=a)&(f<b),10) for a,b in B]; A=(12194**2*f**4)/((f*f+20.6**2)*np.sqrt((f*f+107.7**2)*(f*f+737.9**2))*(f*f+12194**2)+1e-9)*1.2589
    la=lv(P*(A**2)[:,None],slice(None),12)
    print('==',name)
    def lead(what,a,b):
        air=np.mean([cross(t,L[i],a,b)[0] for i in (2,3)]); s=cross(t,L[0],a,b); print(' %-6s air is half up %.2f s before the bass; bass top %.2f s'%(what,s[0]-air,s[3]))
    lead('flash',-1.2,1.); 
    if wave: lead('wave',wave-4,wave+1.)
    print(' steepest rise and fall over .5 s, dB(A), outside the two bangs:')
    k=50; d=la[k:]-la[:-k]; T=t[:-k]; ok=(T>1.)&(T<(wave or 28)-.7)&(la[k:]>-75); i=np.where(ok,d,-99).argmax(); j=np.where(ok,d,99).argmin(); print('   up %.1f at %.1f s, down %.1f at %.1f s'%(d[i],T[i],d[j],T[j]))
    print(' per band the same, 1.0 s:',end='')
    for (a,b),e in zip(B,L):
        k=100; d=e[k:]-e[:-k]; T=t[:-k]; ok=(T>1.)&(T<(wave or 28)-1.2)&(np.maximum(e[k:],e[:-k])>-72); D=np.where(ok,d,0); print(' %d: +%.0f@%.1f/%.0f@%.1f'%(a,D.max(),T[D.argmax()],D.min(),T[D.argmin()]),end='')
    print()
    # tones over their neighbourhood: when a ring is heard
    f2,t2,P2=load(p,z,8192,.1); q=(f2>3000)&(f2<9000); D=10*np.log10(P2[q]+1e-14); r=D.max(0)-np.median(D,0); on=(r>25)&(D.max(0)>-72); s=[]; 
    for i in range(1,len(on)):
        if on[i] and not on[i-1]: s.append([t2[i],t2[i]])
        if on[i]and s: s[-1][1]=t2[i]
    print(' a ring is heard:',' '.join('%.1f-%.1f'%(a,b) for a,b in s if b-a>.4 and a<(wave or 28)))
    if wave:
        for (a,b),e in list(zip(B,L))[2:]:
            q=(t>=wave-.05)&(t<wave+.3); w=(t>=wave+.3)&(t<wave+2.5); print('   after the wave %5d Hz: %.1f dB against the bang itself, top at +%.2f s'%(a,e[w].max()-e[q].max(),t[w][e[w].argmax()]-wave))
if __name__=='__main__':
    for it in sys.argv[1:]:
        n,r=it.split('=',1); p,z=r.rsplit('@',1); z,_,w=z.partition(':'); report(n,p,float(z),float(w or 0))
