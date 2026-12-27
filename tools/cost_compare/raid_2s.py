"""per 2 s of the raid: mean frame ms / smoke card ms / flames card ms"""
import os,sys
from pathlib import Path
ROOT=Path(__file__).resolve().parents[2]; sys.path.insert(0,str(ROOT/'tools')); sys.dont_write_bytecode=True
B=Path(os.environ.get('COST_OUT',ROOT/'mod/run/partscost-out'))
import csv,sys
import parts_cost as pc
print('s       '+' '.join(f'{i:>13}' for i in range(0,20,2)))
for n in sys.argv[1:]:
    log=[r for r in csv.reader((B/n/'cost/log.csv').open()) if len(r)==5]; st=next(int(r[3]) for r in log if r[0]=='start' and r[2]=='raid'); sh=[(int(r[3]),float(r[4])) for r in log if r[0]=='shot']
    fr=[f for f in pc.frames_of(B/n) if f['frame'] and st<=f['t']<st+20e9 and not any(-3e8<f['t']-s<(m+300)*1e6 for s,m in sh)]; o=[]
    for i in range(0,20,2):
        w=[f for f in fr if st+i*1e9<=f['t']<st+(i+2)*1e9]; g=lambda k:pc.mean([f['stages'].get(k,0) for f in w])
        o.append(f"{pc.mean([f['frame'] for f in w]):4.1f}/{g('after_level+'):4.1f}/{g('after_block_entities+'):3.1f}")
    print(f'{n:8}'+' '.join(o))
