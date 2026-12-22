"""Arithmetic of the cell budget in a spread raid: 300 clouds over 3 km, each a sphere-topped column 60 m wide and 100 m high
(the lab's missile at 6-9 s), bricks touched at each cell size, with and without the air ring the solver needs."""
import numpy as np
r = np.random.RandomState(2); c = r.rand(300, 2) * 3000
def bricks(h, side, ring):
    B = h * side; keep = set()
    for x, z in c:
        for y0, y1, w in ((0, 50, 12), (50, 100, 30)):
            for i in range(int((x-w)//B) - ring, int((x+w)//B) + 1 + ring):
                for k in range(int((z-w)//B) - ring, int((z+w)//B) + 1 + ring):
                    for j in range(max(0, int(y0//B) - ring), int((y1-1e-6)//B) + 1 + ring): keep.add((i, j, k))
    return len(keep)
print('cell  | 16^3 bricks: matter, +1 ring | 8^3 bricks: matter, +1 ring   (million cells; the ancestors add 1/7 or more)')
for h in (1, 2, 4, 8, 16):
    print(f'{h:3d} m | ' + ' | '.join(f'{bricks(h, s, 0)*s**3/1e6:7.2f} {bricks(h, s, 1)*s**3/1e6:7.2f}' for s in (16, 8)))
px = 1600 / 2 / np.tan(np.radians(35)); print(f'2560x1600, 70 deg up-down: half a pixel is a {500/px/2:.2f} m cell at 500 m, {2000/px/2:.2f} m at 2 km, {5000/px/2:.2f} m at 5 km; 1 m at 25 m is {px/25:.0f} pixels')
