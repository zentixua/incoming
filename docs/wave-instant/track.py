# whole-view path: shift of frame i against the last frame before the front (cumulative steps), px and degrees (70 deg high, 480 px)
import sys; sys.argv=[sys.argv[0]]+sys.argv[1:]
import numpy as np,subprocess
def fr(f,t0,n,w=854,h=480):
    b=subprocess.run(['ffmpeg','-v','error','-ss',str(t0),'-i',f,'-frames:v',str(n),'-vf','format=gray','-f','rawvideo','-'],capture_output=True).stdout
    return np.frombuffer(b,np.uint8).reshape(-1,h,w).astype(float)
def shift(a,b):
    h,w=a.shape;W=np.outer(np.hanning(h),np.hanning(w));A=np.fft.fft2((a-a.mean())*W);B=np.fft.fft2((b-b.mean())*W);C=A*np.conj(B);c=np.fft.ifft2(C/(abs(C)+1e-3)).real
    y,x=np.unravel_index(c.argmax(),c.shape);return -((x+w//2)%w-w//2),-((y+h//2)%h-h//2)
f,z=sys.argv[1],float(sys.argv[2]);F=fr(f,z-3/24+.002,20)
deg=70/480*0.82
for n,b in (('view',(slice(40,400),slice(60,600))),('hand',(slice(200,480),slice(650,854)))):
    x=y=0;o=[]
    for i in range(1,len(F)):
        dx,dy=shift(F[i-1][b],F[i][b]);x+=dx;y+=dy;o.append('%+.2f:%+d,%+d'%((i-3)/24,x,y))
    print(n,' '.join(o))
