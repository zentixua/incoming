import subprocess,numpy as np
def fr(f,t0,n,w=640,h=360):
    b=subprocess.run(['ffmpeg','-v','error','-ss',str(t0),'-i',f,'-frames:v',str(n),'-vf','scale=%d:%d,format=gray'%(w,h),'-f','rawvideo','-'],capture_output=True).stdout
    return np.frombuffer(b,np.uint8).reshape(-1,h,w).astype(float)
def shift(a,b):
    W=np.outer(np.hanning(a.shape[0]),np.hanning(a.shape[1]));A=np.fft.fft2((a-a.mean())*W);B=np.fft.fft2((b-b.mean())*W);C=A*np.conj(B);c=np.fft.ifft2(C/(abs(C)+1e-3)).real
    y,x=np.unravel_index(c.argmax(),c.shape);return (x+320)%640-320,(y+180)%360-180,c.max()
for f,t0,z in (('scena-daleko-4.mp4',26.0,27.4),('scena-blizko-2.mp4',4.9,5.84)):
    F=fr(f,t0,84);print(f);r=F[0][:300]
    print(' '.join('%+.2f:(%d,%d|%.2f|%.0f)'%(t0+i/24-z,*shift(F[i-1][:300,:480] if 0 else F[i-1][:300],F[i][:300])[:3],abs(F[i]-F[i-1]).mean()) for i in range(1,len(F))))
