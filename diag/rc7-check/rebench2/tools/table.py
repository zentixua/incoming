import json,re,sys
def rd(path):
    w=json.load(open(path))['packs']['none']['windows']; out={}
    for k,v in w.items():
        t=v['probes'].get('FxLayer.describeTiming',''); s=v['probes'].get('FarRenderer.describeSmoke','')
        g=lambda p,x: (re.search(p,x) or [None,None])[1]
        out[k]=dict(gpu=v['gpu']['p50'],thr=v['thread']['p95'],quads=g(r'^quads (\d+)',t),rib=g(r'ribbon pieces (\d+)',s),
          layer=g(r'quads \d+, ([\d.]+) ms',t),lgpu=g(r'GPU ([\d.]+) ms',t),pall=g(r' pall ([\d.]+)',t),qpass=g(r' quads ([\d.]+) bloom',t),
          half=g(r'half-resolution smoke (\d+) quads',t),full=g(r'full (\d+)',t))
    return out
runs=sys.argv[2:]
data={r:rd(f'{sys.argv[1]}/{r}/results.json') for r in runs}
for win in ['100/outside','100/edge','100/inside','100-hit']:
    print(win)
    for r in runs: print('  ',r.ljust(5),data[r][win])
