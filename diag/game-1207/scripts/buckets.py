# Usage: python3 -I buckets.py ticks|frames FILE [minutes]  -> per-bucket stats in UTC
import csv, sys, datetime, statistics as st
kind, path = sys.argv[1], sys.argv[2]; mins = int(sys.argv[3]) if len(sys.argv) > 3 else 5
rows = list(csv.DictReader(open(path)))
B = {}
for r in rows:
    t = datetime.datetime.utcfromtimestamp(int(r['utc_ms']) / 1000)
    k = t.replace(minute=t.minute - t.minute % mins, second=0, microsecond=0).strftime('%H:%M')
    B.setdefault(k, []).append(r)
def q(v, p):
    v = sorted(v); return v[min(len(v) - 1, int(p * len(v)))] if v else float('nan')
if kind == 'ticks':
    print('UTC    secs  TPS(avg)  sec-p50-tick-p50  sec-p95ms(p95 over secs)  tick_max  start_int_max  players  chunks')
    for k, rs in B.items():
        tps = sum(int(r['ticks']) for r in rs) / len(rs)
        p50 = st.median(float(r['tick_p50_ms']) for r in rs)
        p95 = q([float(r['tick_p95_ms']) for r in rs], .95)
        mx = max(float(r['tick_max_ms']) for r in rs); si = max(float(r['start_interval_max_ms']) for r in rs)
        low = sum(1 for r in rs if int(r['ticks']) < 15)
        print(f"{k}  {len(rs):4d}  {tps:5.1f}  {p50:6.1f}  {p95:7.1f}  {mx:8.1f}  {si:8.1f}  {rs[-1]['players']:>3}  {rs[-1]['loaded_chunks']:>6}  secs<15tps={low}")
else:
    print('UTC    secs  fps_avg  frame_p50(med)  p95(med)  p99(p95 of secs)  max  in_world  heap_mb_max')
    for k, rs in B.items():
        w = [r for r in rs if r['in_world'] == '1'] or rs
        fps = sum(int(r['frames']) for r in w) / len(w)
        print(f"{k}  {len(rs):4d}  {fps:6.1f}  {st.median(float(r['frame_p50_ms']) for r in w):6.1f}  {st.median(float(r['frame_p95_ms']) for r in w):6.1f}  {q([float(r['frame_p99_ms']) for r in w], .95):7.1f}  {max(float(r['frame_max_ms']) for r in w):8.1f}  {len([r for r in rs if r['in_world']=='1']):4d}  {max(int(r['heap_used_mb']) for r in rs)}")
