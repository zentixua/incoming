"""window.py <scene> <from s> <to s> run… : one row per run, plus the window's long frames and the smoke's own numbers; of a scene played twice, the last"""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import csv,sys,re,datetime,json
import parts_cost as pc
scene,lo,hi=sys.argv[1],float(sys.argv[2]),float(sys.argv[3])
med=lambda v:sorted(v)[len(v)//2] if v else 0
for name in sys.argv[4:]:
    d=B/name; log=[r for r in csv.reader((d/'cost/log.csv').open()) if len(r)==5]
    fr=pc.frames_of(d); shots=[(int(r[3]),float(r[4])) for r in log if r[0]=='shot']; m={r[0]:int(r[3]) for r in log if r[2]==scene and r[0] in('rest','start','end')}
    clear=[f for f in fr if f['frame'] and not any(-3e8<f['t']-s<(ms+300)*1e6 for s,ms in shots)]
    st=m['start']; w=[f for f in clear if st+lo*1e9<=f['t']<min(st+hi*1e9,m['end'])]; e=[f for f in clear if m['rest']<=f['t']<st]
    def who(v):
        q={n:pc.mean([f['stages'].get(s,0) for f in v]) for s,n in pc.WHO.items()}; q['game']=pc.mean([f['gpu'] or 0 for f in v])-sum(q.values()); return q
    a,b=who(w),who(e)
    ev=next(json.loads(l) for l in open(next((d/'stand-observe').glob('run-*'))/'events.jsonl') if 'observe-start' in l)
    t0=ev['wall_ms']/1e3+(st-ev['mono_ns'])/1e9; day=datetime.datetime.fromtimestamp(t0); z=day.hour*3600+day.minute*60+day.second+day.microsecond/1e6
    S=[]
    for l in open(d/'log.txt',errors='replace'):
        q=re.search(r'^\[([\d:]+)\].*?\bt=([\d.]+) bricks=(\d+).*?matter=(\d+)/.*?given=(\d+).*?divergence=(\S+) speed=(\S+) .*?cells=(\S+) tight=([\d.]+)',l)
        if q:
            h=[int(x) for x in q[1].split(':')]; k=h[0]*3600+h[1]*60+h[2]+.5-z
            if 0<=k<=60: S.append((k,int(q[3]),int(q[4])/max(int(q[5]),1),float(q[6]),float(q[7]),float(q[8]),float(q[9]),int(q[5])))
    s=[x for x in S if lo<=x[0]<hi and x[0]<=(m['end']-st)/1e9]
    F=[f['frame'] for f in w]
    print(f"{name:7} FPS {1000*len(w)/sum(F):5.1f} | med frame {med(F):5.1f} thr {med([f['thread'] or 0 for f in w]):4.1f} mean thr {pc.mean([f['thread'] or 0 for f in w]):4.1f} card {med([f['gpu'] or 0 for f in w]):5.1f} mean card {pc.mean([f['gpu'] or 0 for f in w]):5.1f} | smoke {a['smoke and fireball']-b['smoke and fireball']:+.2f} flames {a['flames']-b['flames']:+.2f} pieces {a['falling pieces']-b['falling pieces']:+.2f} game {a['game']-b['game']:+.2f} | worst {max(F):4.0f} >33 {sum(x>33 for x in F)} >50 {sum(x>50 for x in F)} of {len(F)} | bricks med {med([x[1] for x in s])} max {max([x[1] for x in s],default=0)} given {max([x[7] for x in s],default=0)}")
    end=(m['end']-st)/1e9; T=[x for x in S if x[0]<=end]
    on=next((x for x in T if x[0]>6 and (x[4]>150 or x[2]>3)),None)
    print('        smoke diverged:',f"yes, from +{on[0]:.0f} s (speed {on[4]:.0f}, matter/given {on[2]:.1f})" if on else 'no',f"| after +6 s: top speed {max((x[4] for x in T if x[0]>6),default=0):.0f}, matter/given max {max((x[2] for x in T if x[0]>6),default=0):.1f}, divergence max {max((x[3] for x in T if x[0]>6),default=0):.0f} | first 6 s: speed {max((x[4] for x in T if x[0]<=6),default=0):.0f}, m/g {max((x[2] for x in T if x[0]<=6),default=0):.0f}")
