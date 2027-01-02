import numpy as np
for t in ('2','4','10','16'):
    a,b=[np.load(f't/{k}-{t}.npy').astype('f4') for k in 'ow']; x,y=[np.load(f't/{k}-{t}-p.npy') for k in 'ow']
    for q,n in ((0,'gas'),(1,'heat'),(3,'dust')): d=a[...,q]-b[...,q]; print(t,n,'mean|d| where smoke %.4f bias %.4f corr %.4f'%(abs(d)[(a+b)[...,q]>0].mean(),d[(a+b)[...,q]>0].mean(),np.corrcoef(a[...,q].ravel(),b[...,q].ravel())[0,1]))
    print('  parcels apart, first 20 of', len(x), np.round(np.linalg.norm(x-y,axis=1)[:20],3))
