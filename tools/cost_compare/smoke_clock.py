"""engine time against the clock in raid: t at the start and end, the longest stretch where t stood, share of the clock it made"""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import sys,re,csv,json,datetime
for n in sys.argv[1:]:
    try:
        d=B/n; m={r[0]:int(r[3]) for r in csv.reader((d/'cost/log.csv').open()) if len(r)==5 and r[2]=='raid' and r[0] in('start','end')}
        ev=next(json.loads(l) for l in open(next((d/'stand-observe').glob('run-*'))/'events.jsonl') if 'observe-start' in l)
        x=datetime.datetime.fromtimestamp(ev['wall_ms']/1e3+(m['start']-ev['mono_ns'])/1e9); z=x.hour*3600+x.minute*60+x.second+x.microsecond/1e6
        L=[]
        for l in open(d/'log.txt',errors='replace'):
            q=re.search(r'^\[([\d:]+)\].*?\[matter\] t=([\d.]+) ',l)
            if q: h=[int(v) for v in q[1].split(':')]; L.append((h[0]*3600+h[1]*60+h[2]-z,float(q[2])))
        end=(m['end']-m['start'])/1e9 if 'end' in m else 40
        R=[v for v in L if 0<=v[0]<=end+1]
        stand=max((b[0]-a[0] for a,b in zip(R,R[1:]) if b[1]-a[1]<.2),default=0)
        gap=max((b[0]-a[0] for a,b in zip(R,R[1:])),default=0)
        print(f"{n:9} raid {end:.0f} s, lines {len(R)}, first +{R[0][0]:.0f} s t={R[0][1]}, last +{R[-1][0]:.0f} s t={R[-1][1]}; t made {(R[-1][1]-R[0][1])/(R[-1][0]-R[0][0]):.2f} of the clock; longest stand {stand:.1f} s, longest silence {gap:.1f} s")
    except Exception as e: print(n,'?',repr(e))
