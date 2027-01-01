import imageio_ffmpeg, sys, numpy as np, subprocess, math
from scipy.ndimage import map_coordinates, gaussian_filter
sys.path.insert(0,'/root/solve')
import importlib.util
# film marks again, without starting warp
T_=np.log([14,22,60,120,150,300]); W_=np.log([855,1038,1900,2900,3250,4850])
def rise(t):
    s=160+91*15**.4; return s+(10000-s)*(1-math.exp(-((t+1)**.9-1)/127**.9))
width=lambda t: math.exp(np.interp(math.log(t),T_,W_))
bh=lambda t: width(t)/2*float(np.interp(t,[14,22],[.72,.80]))
for m in sys.argv[1:]:
    f=np.load(m+'-clip.npy'); n,H,W,_=f.shape; px=1700/W
    # a film of its own: the cap as it is, seen in the cap's own measure (192 px a cap's width)
    g=f.mean(-1); cap=[]; stem=[]
    for i in range(n):
        t=14+i*.25; w=width(t); zc=rise(t)-bh(t); S=128
        x=(np.arange(S)-S/2)/S*.84*w; z=zc+(S/2-np.arange(S))/S*1.5*bh(t)
        cap.append(map_coordinates(g[i],np.meshgrid(H-z/px,W/2+x/px,indexing='ij'),order=1))
    c=np.stack(cap); c=np.stack([gaussian_filter(q,1)-gaussian_filter(q,9) for q in c])
    # patches of a quarter cap: best shift and its likeness after a lag
    def follow(a,b,P=24,R=20):
        out=[]
        for y in range(R,128-P-R+1,16):
            for x in range(R,128-P-R+1,16):
                p=a[y:y+P,x:x+P]; p=p-p.mean(); best=(-2,0,0)
                for dy in range(-R,R+1,1):
                    for dx in range(-R,R+1,1):
                        q=b[y+dy:y+dy+P,x+dx:x+dx+P]; q=q-q.mean()
                        r=(p*q).sum()/np.sqrt((p*p).sum()*(q*q).sum()+1e-9)
                        if r>best[0]: best=(r,dy,dx)
                out.append(best+(y,))
        return np.array(out)
    still=lambda lag: np.mean([np.corrcoef(c[i].ravel(),c[i+lag].ravel())[0,1] for i in range(0,n-lag,8)])
    s=f"{m}: likeness in place at 1,2,4,8 s: "+" ".join(f"{still(l):.2f}" for l in (4,8,16,32))
    for lag in (1,2,4,8):
        o=np.concatenate([follow(c[i],c[i+lag]) for i in (20,48,76)])
        s+=f" | {lag/4:.2f}s followed {np.median(o[:,0]):.2f} down {np.median(o[:,1]):+.1f}px spread {o[:,1:3].std(0).mean():.1f}"
    k=np.abs(np.diff(f.astype(float),axis=0)).mean((1,2,3)); s+=f" | frame jump max/median {k.max()/np.median(k):.2f}; contrast of lumps {c.std():.1f}"
    print(s,flush=True)
    subprocess.run([imageio_ffmpeg.get_ffmpeg_exe(),'-y','-loglevel','error','-f','rawvideo','-pix_fmt','rgb24','-s',f'{W}x{H}','-r','12','-i','-','-vf','crop=380:560:0:200','-pix_fmt','yuv420p','-crf','18',m+'.mp4'],input=f.tobytes())
    from PIL import Image
    Image.fromarray(np.concatenate([f[i][H-int(rise(14+i*.25)*1.06/px):][:330] for i in (32,34,36,38,40,42,44,46)],1)).save(m+'-frames.png')
