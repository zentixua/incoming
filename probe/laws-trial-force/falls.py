"""Rows of `run.sh falls` as the table of the report: falls.py build/f*.txt"""
import sys, re, statistics as st
R = []
for p in sys.argv[1:]:
    for l in open(p):
        if not l.startswith('ROW'): continue
        w = l.split(); d = {'name': w[1]}
        for t in w[2:]:
            k, v = t.split('='); d[k] = v
        R.append(d)
def group(d):
    n = d['name']
    return 'village houses' if n.startswith('village') else 'mansion rooms (cut out of a house)' if 'mansion' in n else 'ours' if n[0] == '~' else 'others (ruins, ships, city parts)'
num = lambda v: int(v.strip('?'))
for g in ['village houses', 'mansion rooms (cut out of a house)', 'others (ruins, ships, city parts)', 'ours']:
    S = [d for d in R if group(d) == g]
    blocks = sum(int(d['n']) for d in S); joints = sum(int(d['joints']) for d in S)
    print(f"{g}: {len(S)} buildings, {blocks} blocks, {joints} joints; {sum(int(d['hung']) > 0 for d in S)} with parts in the air; joints past their material's strength {sum(int(d['over']) for d in S)} ({100*sum(int(d['over']) for d in S)/joints:.2f} %) in {sum(int(d['over']) > 0 for d in S)} buildings")
    for s in ('0.5', '1.0', '2.0', '4.0'):
        print('   strength x' + s, *(f"{c}: {sum(num(d['s'+s+c]) > 0 for d in S)} lose blocks, {100*sum(num(d['s'+s+c]) for d in S)/blocks:.2f} % of all, unsettled {sum('?' in d['s'+s+c] for d in S)};" for c in 'BC'))
    for c in ('A1', 'B1', 'C1'):
        v = [(int(x), int(d['n']), d['name']) for d in S for x in d.get(c, '').split(',') if x]
        big = sorted((x / n, x, n, m) for x, n, m in v if x > 8)
        print(f"   one block mined, {c[0]}: {len(v)} times; nothing falls {100*sum(x == 0 for x, _, _ in v)/len(v):.1f} %, 1-8 fall {100*sum(0 < x <= 8 for x, _, _ in v)/len(v):.1f} %, more {100*len(big)/len(v):.1f} %, half the house and more {sum(b[0] >= .5 for b in big)}; worst", ', '.join(f'{b[1]}/{b[2]} {b[3]}' for b in big[::-1][:3]))
