"""Structure files (.nbt) to 'x y z name' lines. usage: nbt2txt.py client.jar out_dir path[@turn] ... (paths under data/minecraft/structure, or whole ones: data/<mod>/structure/...)"""
import gzip, io, struct, sys, zipfile, os

def read(f):
    def s(): return f.read(struct.unpack('>H', f.read(2))[0]).decode('utf8', 'replace')
    def v(t):
        if t in (1, 2, 3, 4, 5, 6): return struct.unpack('>' + ' bhiqfd'[t], f.read((0, 1, 2, 4, 8, 4, 8)[t]))[0]
        if t in (7, 11, 12):
            n = struct.unpack('>i', f.read(4))[0]; f.read(n * {7: 1, 11: 4, 12: 8}[t]); return None
        if t == 8: return s()
        if t == 9:
            k = f.read(1)[0]; n = struct.unpack('>i', f.read(4))[0]; return [v(k) for _ in range(n)]
        o = {}
        while True:
            k = f.read(1)[0]
            if k == 0: return o
            name = s(); o[name] = v(k)
    f.read(1); s(); return v(10)

jar, out = zipfile.ZipFile(sys.argv[1]), sys.argv[2]
os.makedirs(out, exist_ok=True)
for p in sys.argv[3:]:
    raw = jar.read((p if p.startswith('data/') else 'data/minecraft/structure/' + p) + '.nbt')
    d = read(io.BytesIO(gzip.decompress(raw) if raw[:2] == b'\x1f\x8b' else raw)); pal = d.get('palette') or d['palettes'][0]
    with open(os.path.join(out, p.replace('data/', '').replace('/', '-') + '.txt'), 'w') as o:
        for b in d['blocks']:
            q = pal[b['state']]; n = q['Name'].split(':')[1]
            if n in ('air', 'cave_air', 'structure_void', 'jigsaw', 'structure_block'): continue
            x, y, z = b['pos']; o.write(f'{x} {y} {z} {n}\n')
