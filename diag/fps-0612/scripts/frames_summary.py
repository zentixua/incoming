# Per-minute summary of osdiag frames.csv (local Warsaw time = UTC+1).
import csv, sys, datetime as dt
rows=list(csv.DictReader(open(sys.argv[1])))
def t(r): return dt.datetime.utcfromtimestamp(int(r['utc_ms'])/1000)+dt.timedelta(hours=1)
by={}
for r in rows:
    if r['in_world']!='1': continue
    k=t(r).strftime('%H:%M'); by.setdefault(k,[]).append(r)
print("min fps_avg fps_min p50 p95 p99 max ent particles x y z")
for k,v in sorted(by.items()):
    f=[int(r['frames']) for r in v]
    p=lambda c: max(float(r[c]) for r in v)
    med=lambda c: sorted(float(r[c]) for r in v)[len(v)//2]
    ents=max(int(r['entities'] or 0) for r in v)
    print(k, round(sum(f)/len(f)), min(f), med('frame_p50_ms'), med('frame_p95_ms'), med('frame_p99_ms'), p('frame_max_ms'), ents, v[-1]['particles'][:30], v[-1]['x'][:7], v[-1]['y'][:5], v[-1]['z'][:7])
