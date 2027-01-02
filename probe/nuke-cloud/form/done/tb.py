import re,time,numpy as np
src=open('j.py').read(); i=src.index("def glowed"); ns={"np":np}; exec(src[i:src.index("class Cloud:",i)],ns)
r=np.random.default_rng(0); em=np.zeros((1440,1440,3),np.float32); y,x=np.mgrid[:1440,:1440]; em[((x-720)**2+(y-900)**2<500**2)&(np.kron(r.random((90,90)),np.ones((16,16)))>.4)]=1
for sg in (20,60,200):
    t=time.time(); a=ns["glowed"](em,sg,500); t1=time.time(); b=ns["glowed"](em,sg,1440); t2=time.time(); print(sg,"worst diff",abs(a-b).max().round(4),"%.1f s -> %.2f s"%(t1-t,t2-t1))
