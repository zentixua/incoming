"""early.py's air at 1 to 3 s into the same records as fine.py's."""
import sys,glob,numpy as np
D=.22
for f in sorted(glob.glob(sys.argv[1]+'/air-*.npz')):
    z=np.load(f); r0=z['rho0']; h=float(z['h']); rho=z['rho'].astype(np.float32)+r0; t=float(f[-10:-4])
    g=z['gas'].astype(np.float32)*rho; d=z['dust'].astype(np.float32)*rho*D; b=np.clip(1-rho/r0,0,1)*(z['gas']>.02)
    n=rho.shape[0]; k=rho.shape[2]; q=2; c=np.stack([z[x].astype(np.float32).reshape(n//q,q,n//q,q,k//q,q).mean((1,3,5)) for x in 'uvw']).astype(np.float16)
    s=slice(n//2-140,n//2+140); k=100; m=np.array([g.max(),d.max()+1e-9,1],np.float32)
    v=np.stack([np.round(255*np.sqrt(np.clip(x[s,s,:k]/y,0,1))).astype(np.uint8) for x,y in zip((g,d,b),m)],-1)
    np.savez_compressed(f'{sys.argv[2]}/r{t:06.2f}.npz',h=h,hv=q*h,t=t,vel=c,v=v,m=m); print(t,'hottest K',288/(1-min(.95,b.max())),flush=True)
