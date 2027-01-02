import re
from stemfoot import stemfoot
s = stemfoot(open('j.py').read())
# what every run so far set from outside is now what stands inside
for k, v in dict(RES=264, TIGHT=.95, APART=.95, SLOPE=.45, SOFT=.4, FURROW=2, CRISP=0).items():
    a = len(re.findall(r'environ.get\("%s", [-.0-9]+\)' % k, s)); s = re.sub(r'environ.get\("%s", [-.0-9]+\)' % k, 'environ.get("%s", %s)' % (k, v), s)
    b = len(re.findall(r'\b%s=[-.0-9]+(?=[,)])' % k, s)); s = re.sub(r'\b%s=[-.0-9]+(?=[,)])' % k, '%s=%s' % (k, v), s); print(k, a + b, end='; ')
    assert a + b == 1, k
open('j.py', 'w').write(s)
# tool only: the lens's glow of a large picture is blurred on a small copy, the blur being tens of pixels wide
s = open('j.py').read()
a = 'b = sum(w * np.stack([gaussian_filter(em[..., q], s.a * k / px) for q in range(3)], -1) for w, k in '
assert s.count(a) == 1
s = s.replace(a, 'b = sum(w * glowed(em, s.a * k / px, size) for w, k in ')
s = s.replace('class Cloud:', '''def glowed(em, sg, size):
    from scipy.ndimage import gaussian_filter, zoom
    f = int(min(16, max(1, sg / 4))) if size >= 960 else 1
    while em.shape[0] % f or em.shape[1] % f: f -= 1
    e = em if f == 1 else em.reshape(em.shape[0] // f, f, em.shape[1] // f, f, 3).mean((1, 3))
    e = np.stack([gaussian_filter(e[..., q], sg / f) for q in range(3)], -1)
    return e if f == 1 else zoom(e, (f, f, 1), order=1, mode="nearest", grid_mode=True)

class Cloud:''', 1)
open('j.py', 'w').write(s)
