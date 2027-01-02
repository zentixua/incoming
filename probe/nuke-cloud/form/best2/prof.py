"""prof.py TAGS CASE : dust's rms radius over the stem's radius, by height"""
import sys,numpy as np
for c in sys.argv[2:]:
  for tag in sys.argv[1].split(','):
    print('==',tag,c)
    for t in (14,18,22,26,30,38,46,55,65,80,100,150):
        try: q=np.load(f'{tag}/{c}-{t}-prof.npz')
        except OSError: continue
        z=q['z']; lo=q['zc']-q['b']; n=12; e=np.linspace(0.04,1,n+1)*lo; r=[]; g=[]; m=[]
        for a,b in zip(e[:-1],e[1:]):
            k=(z>=a)&(z<b); M=q['m'][k]; r.append(np.sqrt((M*q['r'][k]**2).sum()/max(M.sum(),1e-9)) if M.sum()>1 else 0); g.append(q['g'][k].mean() if k.any() else 0); m.append(M.mean() if k.any() else 0)
        print(f"{t:4d} rs {q['rs']:4.0f} W {q['W']:4.0f} U {q['U']:4.0f} under {lo:5.0f} | r/rs "+' '.join(f'{v/q["rs"]:4.1f}' for v in r)+' | wave '+' '.join(f'{v:3.1f}' for v in g)+' | mass '+' '.join(f'{v/max(m):3.1f}' for v in m))
