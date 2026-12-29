# steady tones over the noise, per second after the flash: how many and how strong (dB over the neighbourhood)
import numpy as np,soundfile as sf,sys
from scipy.signal import stft
from scipy.ndimage import median_filter
for p,z in [a.split('@') for a in sys.argv[1:]]:
    x,r=sf.read(p,always_2d=True);x=x.mean(1);o=[]
    for s in range(3,23):
        y=x[int((float(z)+s-.5)*r):int((float(z)+s+1.5)*r)];f,t,Z=stft(y,r,nperseg=16384,noverlap=12288);L=10*np.log10((abs(Z)**2).mean(1)+1e-13);P=L-median_filter(L,41);q=(f>100)&(f<7000);k=[i for i in np.where(q)[0] if P[i]>8 and L[i]==L[i-4:i+5].max() and L[i]>-80];o.append('%d:%s'%(s,','.join('%d+%d'%(f[i],P[i]) for i in sorted(k,key=lambda i:-P[i])[:4])))
    print(p,'\n  ','  '.join(o))
