"""flames.py run… : medians of the "[flames] card ms a frame" lines (-Dzentix.flames.cost=true) for raid +3 to +17 s and the whole of house"""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import csv,datetime,json,re
med=lambda v:sorted(v)[len(v)//2]
for n in sys.argv[1:]:
    d=B/n; ev=next(json.loads(l) for l in open(next((d/'stand-observe').glob('run-*'))/'events.jsonl') if 'observe-start' in l); M={}; L=[]
    for r in csv.reader((d/'cost/log.csv').open()):
        if len(r)==5 and r[0] in('start','end'): M.setdefault(r[2],{})[r[0]]=int(r[3])
    for l in open(d/'log.txt',errors='replace'):
        q=re.search(r'^\[([\d:]+)\].*\[flames\] card ms a frame: flow ([\d.]+), picture ([\d.]+); (\d+) boxes, (\d+) tiles',l)
        if q: h=[int(v) for v in q[1].split(':')]; L.append((h[0]*3600+h[1]*60+h[2],)+tuple(float(v) for v in q.groups()[1:]))
    for s,a,b in(('raid',3,17),('house',0,60)):
        if s not in M: continue
        x=datetime.datetime.fromtimestamp(ev['wall_ms']/1e3+(M[s]['start']-ev['mono_ns'])/1e9); z=x.hour*3600+x.minute*60+x.second+x.microsecond/1e6; e=(M[s]['end']-M[s]['start'])/1e9
        v=[y for y in L if a<=y[0]-z<min(b,e)]
        print(n,s,'no lines' if not v else '%d lines; medians flow %.2f picture %.2f boxes %d tiles %d'%((len(v),)+tuple(med([y[i] for y in v]) for i in(1,2,3,4))))
