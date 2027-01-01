import sys,numpy as np
from PIL import Image
for a in sys.argv[1:]:
    n,r=a.split('=',1); f,p=r.rsplit(':',1); p,w=p.split('@'); x,y=map(float,p.split(',')); w=float(w); i=np.asarray(Image.open(f).convert('L').resize((720,480)) if 0 else Image.open(f).convert('L'),float); s=i[int(y-.22*w):int(y+.22*w),int(x-.34*w):int(x+.34*w)]; q=np.percentile(s,[2,10,50,90,98]); sky=i[int(max(y-.4*w,2)):int(y),int(x+.7*w):int(x+.9*w)].mean(); print(n,q.round(),'sky',round(sky),'lit/shade %.1f'%((q[3]/q[1])**2.2))
