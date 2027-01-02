import numpy as np
for t in ('2','4','10','16'):
    x,y,z=[np.load(f't/{k}-{t}-p.npy')[:20] for k in ('o','w','before')]
    f=lambda a,b: (round(float(np.median(np.linalg.norm(a-b,axis=1))),4),round(float(np.linalg.norm(a-b,axis=1).max()),4)); print(t,'kept order - warp',f(x,y),' two orders in GL',f(x,z),' before - warp',f(z,y))
