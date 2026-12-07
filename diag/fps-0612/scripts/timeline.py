# Per-minute timeline (Warsaw): server launches by weapon, nuclear detonations with distance to the player, client fps, mod ms.
import re, csv, sys, math, datetime as dt, collections
srv, frames, minute_csv = sys.argv[1:4]
pos = {}  # minute -> (x, z) last in-world position
for r in csv.DictReader(open(frames)):
    if r['in_world'] != '1' or not r['x']: continue
    t = dt.datetime.fromtimestamp(int(r["utc_ms"])/1000, dt.UTC).replace(tzinfo=None) + dt.timedelta(hours=1)
    pos[t.strftime('%H:%M')] = (float(r['x']), float(r['z']))
launch = collections.defaultdict(collections.Counter); det = collections.defaultdict(list); intercept = collections.Counter()
for line in open(srv, errors='replace'):
    m = re.match(r'\[06Dec2026 (\d\d:\d\d):\d\d\.\d+\]', line)
    if not m: continue
    k = m.group(1)
    s = re.search(r'Strike: (\S+) ×(\d+) spread \S+ at (-?\d+) -?\d+ (-?\d+)', line)
    if s: launch[k][s.group(1)] += int(s.group(2))
    d = re.search(r'Nuclear detonation #(\d+): ([\d.]+) kt, ([a-z ]+), (-?\d+) (-?\d+) (-?\d+)', line)
    if d: det[k].append((int(d.group(1)), float(d.group(2)), int(d.group(4)), int(d.group(6))))
    if 'removed externally' in line: intercept[k] += int(re.search(r'Projectiles: (\d+)', line).group(1)) if re.search(r'Projectiles: (\d+)', line) else 1
ms = {r['min']: r for r in csv.DictReader(open(minute_csv))}
mins = sorted(set(ms) | {k for k in launch if '21:20' <= k <= '22:27'} | {k for k in det if '21:20' <= k <= '22:27'})
print('| min | fps | frame ms | Incoming view ms | Incoming TV-feed ms | layer ms | collect ms | trails ms | client tick ms | launches (weapon ×n) | removed by air defence | nuclear detonations (kt, distance km) | cumulative detonations |')
print('|---|---|---|---|---|---|---|---|---|---|---|---|---|')
cum = sum(len(v) for k, v in det.items() if k < '21:20')
for k in mins:
    r = ms.get(k, {}); p = pos.get(k)
    cum += len(det.get(k, []))
    ds = ', '.join(f"{kt:g} kt {math.hypot(x-p[0], z-p[1])/1000:.1f}" if p else f"{kt:g} kt ?" for _, kt, x, z in det.get(k, []))
    la = ', '.join(f"{w} ×{n}" for w, n in launch.get(k, collections.Counter()).most_common())
    g = lambda c: r.get(c, '')
    print(f"| {k} | {g('fps')} | {g('frame_ms')} | {g('incoming_view_ms')} | {g('incoming_feeds_ms')} | {g('FxLayer.draw_ms')} | {g('FarRenderer.collect_ms')} | {g('FarFlightView.collectTrails_ms')} | {g('IncomingClient.tick_ms')} | {la} | {intercept.get(k, '')} | {ds} | {cum} |")
print()
tot = collections.Counter()
for k, c in launch.items():
    if '21:24' <= k <= '22:27': tot.update(c)
print('Launches 21:24-22:27:', dict(tot), ' detonations:', sum(len(v) for k, v in det.items() if '21:24' <= k <= '22:27'), ' first detonation of the evening at', min(det) if det else None)
