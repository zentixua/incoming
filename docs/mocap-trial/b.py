import sys,numpy as np
import matplotlib;matplotlib.use('Agg');import matplotlib.pyplot as plt
def load(f):
    L=open(f).read().split('\n');names=[];par=[];off=[];ch=[];st=[];i=0
    while not L[i].startswith('MOTION'):
        t=L[i].split()
        if t and t[0] in('ROOT','JOINT','End'):
            names.append(t[1] if t[0]!='End' else names[st[-1]]+'_e');par.append(st[-1] if st else -1);ch.append([]);off.append(None);cur=len(names)-1
        elif t and t[0]=='{':st.append(cur)
        elif t and t[0]=='}':st.pop()
        elif t and t[0]=='OFFSET':off[cur]=[float(x) for x in t[1:]]
        elif t and t[0]=='CHANNELS':ch[cur]=t[2:]
        i+=1
    dt=float(L[i+2].split()[-1]);M=np.array([[float(x) for x in l.split()] for l in L[i+3:] if l.strip()]);return names,par,np.array(off),ch,dt,M
def fk(d):
    names,par,off,ch,dt,M=d;n=len(M);P=[];G=[];k=0
    for j in range(len(names)):
        R=np.tile(np.eye(3),(n,1,1));T=np.tile(off[j],(n,1))
        for c in ch[j]:
            v=M[:,k];k+=1;a='XYZ'.index(c[0])
            if c.endswith('position'):
                if par[j]<0:T[:,a]=v
                else:T[:,a]=v
                continue
            v=np.radians(v);A=np.tile(np.eye(3),(n,1,1));b,e=(a+1)%3,(a+2)%3
            A[:,b,b]=A[:,e,e]=np.cos(v);A[:,b,e]=-np.sin(v);A[:,e,b]=np.sin(v);R=R@A
        if par[j]<0:G.append(R);P.append(T)
        else:G.append(G[par[j]]@R);P.append(P[par[j]]+(G[par[j]]@T[:,:,None])[:,:,0])
    return names,par,np.stack(P,1),np.stack(G,1),dt
if __name__=='__main__':
    for f in sys.argv[1:]:
        N,par,P,G,dt=fk(load(f));print(f,len(P),dt,N if f==sys.argv[1] else '')
        h=P[:,N.index('Head')];
        for s in('RightWrist','LeftWrist'):
            q=P[:,N.index(s)];dd=np.linalg.norm(q-h,axis=1);print(s,np.round(dd[::max(1,int(1/dt))],0)[:60])
        fig=plt.figure(figsize=(16,8))
        for r in range(2):
          for k in range(8):
            t=int((k+.3)*len(P)/8);ax=fig.add_subplot(2,8,r*8+k+1);fw=G[t,0]@np.array([0,0,1.]);yaw=np.arctan2(fw[0],fw[2]);p=P[t]-P[t,0];x=p[:,0]*np.cos(yaw)-p[:,2]*np.sin(yaw);z=p[:,0]*np.sin(yaw)+p[:,2]*np.cos(yaw);u=x if r==0 else z
            for j,pp in enumerate(par):
              if pp>=0:ax.plot([u[pp],u[j]],[p[pp,1],p[j,1]],c='r' if 'Right' in N[j] else 'b' if 'Left' in N[j] else 'k')
            ax.set_aspect('equal');ax.axis('off');ax.set_title(f'{t*dt:.1f}s '+('front' if r==0 else 'side'))
        plt.savefig(f[:-4]+'.png',dpi=60);plt.close()
