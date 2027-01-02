import json,sys,numpy as np
for f in sys.argv[1:]:
    d=json.load(open(f)); w=np.array(d['wall']); print(f,'mem MB',round(d['mem']/1e6))
    for a,b in ((1,4),(4,10),(10,22),(22,30),(30,61),(61,999)):
        q=(w[:,0]>a)&(w[:,0]<=b)
        if not q.any(): continue
        s=f"{a}-{b} s: wall {np.median(w[q,2]):.1f} max {w[q,2].max():.1f} ms, {1/w[q,1].mean():.1f} steps/s"
        if d['cost']:
            c=d['cost'][1:]; n=list(c[-1][4]); t=[sum(x[4].values()) for x,y in zip(c,q) if y]; m=np.median(t)
            s+=f"; card {m:.2f} worst {max(t):.2f} ms, a frame at 60: {m/w[q,1].mean()/60:.2f}; cpu {np.median([x[3] for x,y in zip(c,q) if y]):.1f}; live {np.median([x[2] for x,y in zip(c,q) if y])*512/1e6:.2f} M\n   "+' '.join(f"{k} {np.median([x[4].get(k,0) for x,y in zip(c,q) if y]):.2f}" for k in c[0][4])
        print(s)
