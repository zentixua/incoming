"""smoke_raid.py run… : the engine's line of every second of raid: matter over given, divergence, speed"""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import sys,re,csv,json,datetime
for n in sys.argv[1:]:
    d=B/n; st=[int(r[3]) for r in csv.reader((d/'cost/log.csv').open()) if len(r)==5 and r[0]=='start' and r[2]=='raid'][0]
    ev=next(json.loads(l) for l in open(next((d/'stand-observe').glob('run-*'))/'events.jsonl') if 'observe-start' in l)
    x=datetime.datetime.fromtimestamp(ev['wall_ms']/1e3+(st-ev['mono_ns'])/1e9); z=x.hour*3600+x.minute*60+x.second+x.microsecond/1e6; print('==',n,'raid at',x.time())
    for l in open(d/'log.txt',errors='replace'):
        q=re.search(r'^\[([\d:]+)\].*?\bt=([\d.]+) bricks=(\d+).*?matter=(\d+)/.*?given=(\d+).*?divergence=(\S+) speed=(\S+)().*?tight=([\d.]+)',l)
        if q:
            h=[int(v) for v in q[1].split(':')]; k=h[0]*3600+h[1]*60+h[2]-z
            if -1.5<k<41: print(f"  {k:+5.1f} t={q[2]} m/g {int(q[4])/max(int(q[5]),1):7.2f} div {q[6]} speed {q[7]} tight {q[9]} bricks {q[3]}")
