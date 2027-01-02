# How the light and dark of a cap change from frame to frame: motion.py dir x,y@W. Change after the best small shift of each piece (what only moves is no change), in shares of the contrast; a spike is a jump, a slow swell is renewal
import sys,glob,numpy as np
from PIL import Image
from scipy.ndimage import gaussian_filter as G
d=sys.argv[1]; x,y=[float(v) for v in sys.argv[2].split('@')[0].split(',')]; W=float(sys.argv[2].split('@')[1]); fs=sorted(glob.glob(d+'/near-*.png')); t=[float(f[-10:-4]) for f in fs]
def im(f): i=np.asarray(Image.open(f).convert('L'),float)[int(y-.24*W):int(y+.24*W),int(x-.36*W):int(x+.36*W)]; i=G(i,1.5); return i-G(i,.12*W)
I=[im(f) for f in fs]; B=32; out=[]; mv=[]
for a,b in zip(I,I[1:]):
    e=0;v=0;n=0
    for j in range(8,a.shape[0]-B-8,B):
        for k in range(8,a.shape[1]-B-8,B):
            p=a[j:j+B,k:k+B]; best=1e9
            for dy in range(-6,7):
                for dx in range(-6,7):
                    q=((b[j+dy:j+dy+B,k+dx:k+dx+B]-p)**2).mean()
                    if q<best: best=q;s=np.hypot(dx,dy)
            e+=best;v+=s;n+=1
    out.append(np.sqrt(e/n)/a.std()); mv.append(v/n/W)
out=np.array(out);dt=np.diff(t); print(d,'change a second, shares of contrast: median %.2f, most %.2f at %.1f s (%.1f times)'%(np.median(out/dt),(out/dt).max(),t[int(np.argmax(out/dt))+1],(out/dt).max()/np.median(out/dt)),' moves %.3f widths a second'%np.median(np.array(mv)/dt)); print(' '.join(f'{a:.1f}:{o:.2f}' for a,o in zip(t[1:],out/dt)))
