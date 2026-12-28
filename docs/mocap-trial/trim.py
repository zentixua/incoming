import sys,json,os;from b import *
f=sys.argv[1];side='Right' if 'Right' in f else 'Left'
N,par,P,G,dt=fk(load(f));q=np.linalg.norm(P[:,N.index(side+'Wrist')]-P[:,N.index('Head')],axis=1)
c=q<np.median(q)*1.35
up=int(np.argmax(c));dn=len(c)-1-int(np.argmax(c[::-1]))
L=open(f).read().split('\n');m=next(i for i,l in enumerate(L) if l.startswith('MOTION'));rows=[l for l in L[m+3:] if l.strip()]
n=f[:-4];res={}
for tag,a,b in(('raise',up-60,up+360),('lower',dn-120,dn+75)):
    a=max(a,0);b=min(b,len(rows));open(f'out/{n}_{tag}.bvh','w').write('\n'.join(L[:m+1]+[f'Frames: {b-a}',L[m+2]]+rows[a:b])+'\n')
    # head space: eyes about the middle of Head..Head_e, x to the person's LEFT, y up, z ahead
    e=N.index('Head_e');h=N.index('Head');o=(P[a:b,h]+P[a:b,e])/2;Gh=G[a:b,h]
    x=lambda j:np.einsum('nji,nj->ni',Gh,P[a:b,N.index(side+j)]-o)
    res[tag]={'first_frame':a,'elbow':np.round(x('Elbow'),1).tolist(),'wrist':np.round(x('Wrist'),1).tolist(),'tip':np.round(x('Wrist_e'),1).tolist()}
    print(n,tag,a*dt,b*dt,'wrist in head space',np.round(x('Wrist')[-1 if tag=='raise' else 0],0),'elbow',np.round(x('Elbow')[-1 if tag=='raise' else 0],0))
json.dump(res,open(f'out/{n}_headspace.json','w'),separators=(',',':'))
