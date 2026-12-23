"""table.py run… : one row per scene and part; long frames; clocks. Light: reads csv only."""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import csv,glob,json,sys
med=lambda v:sorted(v)[len(v)//2]
for name in sys.argv[1:]:
    g=glob.glob(str(B)+'/'+name+'/stand-observe/run-*')
    if not g: print(name,'no data'); continue
    ev=next(json.loads(l) for l in open(g[0]+'/events.jsonl') if 'observe-start' in l); z=ev['mono_ns']-ev['t_ms']*1e6
    rows=[r for r in list(csv.reader(open(g[0]+'/frames.csv')))[1:] if len(r)>=7]
    fr=[(z+float(a[1])*1e6,float(b[2]),float(a[3]),float(a[4]or 0),float(a[5]or 0)) for a,b in zip(rows,rows[1:]) if b[2]]
    m={};shots=[]
    for r in csv.reader(open(str(B)+'/'+name+'/cost/log.csv')):
        if len(r)!=5: continue
        if r[0]=='shot': shots.append((int(r[3]),float(r[4])))
        elif r[0]!='tick': m.setdefault((r[1],r[2]),{})[r[0]]=int(r[3])
    print(f"## {name} wall_ms {ev['wall_ms']} mono {ev['mono_ns']}")
    for (n,s),v in m.items():
        if 'end' not in v: print(n,s,'did not end',v); continue
        pic=lambda t:any(-3e8<t-a<(d+300)*1e6 for a,d in shots)
        for part,a,b in(('first3',v['start'],v['start']+3e9),('after',v['start']+3e9,v['end'])):
            f=[x for x in fr if a<=x[0]<b and not pic(x[0])]
            print(f"{n} {s:6}{part:7} FPS {1000*len(f)/sum(x[1] for x in f):5.0f} | frame {med([x[1] for x in f]):5.1f} thread {med([x[3] for x in f]):4.1f} card {med([x[4] for x in f]):5.1f} | worst {max(x[1] for x in f):5.0f} | >33: {sum(x[1]>33 for x in f)}/{len(f)}")
        # includes frames near pictures except the picture frame itself
        big=[x for x in fr if v['start']<=x[0]<v['end'] and x[1]>50 and not any(-2e7<x[0]-a<(d+20)*1e6 or x[0]<=a<=x[0]+x[1]*1e6 for a,d in shots)]
        print('   >50ms:',' '.join(f"{(x[0]-v['start'])/1e9:.2f}:{x[1]:.0f}/{x[2]:.0f}/{x[3]:.0f}/{x[4]:.0f}{'p' if pic(x[0]) else ''}@{int(x[0])}" for x in big))
