"""Two levels in 2D with exact pressure on each: coarse first, then the fine patch with the coarse level's pressure on its edge
(design section 4). What goes through the edge on each side, and what the coarse cells beside it gain or lose.
Fix shown: a correction solve for the mismatch (Almgren et al. 1998)."""
import numpy as np, scipy.sparse as sp, scipy.sparse.linalg as sl
def solve(fx, fy, ux, uy, h, ghost=None):
    """fx,fy face openness [ny,nx+1],[ny+1,nx]; ghost: pressure outside, dict side->array at half a cell beyond, else 0"""
    ny, nx = fx.shape[0], fy.shape[1]; I = np.arange(ny * nx).reshape(ny, nx); A = sp.lil_matrix((ny * nx, ny * nx))
    b = ((ux*fx)[:, 1:] - (ux*fx)[:, :-1] + (uy*fy)[1:] - (uy*fy)[:-1]).ravel() * h; D = np.zeros(ny * nx); r, c, v = [], [], []
    g = ghost or {}; z = dict(l=np.zeros(ny), r=np.zeros(ny), b=np.zeros(nx), t=np.zeros(nx)); z.update(g)
    for a, i, j in ((fx[:, 1:-1], I[:, :-1], I[:, 1:]), (fy[1:-1], I[:-1], I[1:])):
        a, i, j = a.ravel(), i.ravel(), j.ravel(); r += [i, j]; c += [j, i]; v += [a, a]; np.add.at(D, i, a); np.add.at(D, j, a)
    for a, i, p in ((fx[:, 0], I[:, 0], z['l']), (fx[:, -1], I[:, -1], z['r']), (fy[0], I[0], z['b']), (fy[-1], I[-1], z['t'])):
        np.add.at(D, i, 2 * a); np.add.at(b, i, -2 * a * p)
    D0 = D < 1e-9; D[D0] = 1; b[D0] = 0
    P = sl.spsolve(sp.csr_matrix((np.concatenate(v), (np.concatenate(r), np.concatenate(c))), (nx*ny,)*2) - sp.diags(D), b).reshape(ny, nx)
    X = np.concatenate([2*z['l'][:, None]-P[:, :1], P, 2*z['r'][:, None]-P[:, -1:]], 1); Y = np.concatenate([2*z['b'][None]-P[:1], P, 2*z['t'][None]-P[-1:]], 0)
    return P, (ux - np.diff(X, axis=1) / h) * (fx > 0), (uy - np.diff(Y, axis=0) / h) * (fy > 0)
def faces(o):
    p = np.pad(o, 1, constant_values=True); p[0] = False; return (p[1:-1, 1:] & p[1:-1, :-1]).astype(float), (p[1:, 1:-1] & p[:-1, 1:-1]).astype(float)
def lines(o, nx, ny): # design section 5: share of block lines between two cell centres that pass
    p = np.pad(o, 1, constant_values=True); p[0] = False; q = p[1:-1]; fx = np.zeros((ny, nx+1)); fy = np.zeros((ny+1, nx))
    for i in range(nx+1): fx[:, i] = (q[:, 2*i] & q[:, 2*i+1]).reshape(ny, 2).mean(1)
    q = p[:, 1:-1]
    for j in range(ny+1): fy[j] = (q[2*j] & q[2*j+1]).reshape(nx, 2).mean(1)
    return fx, fy
N = 128; a, b = 32, 64 # fine cells are 1 m, coarse 2 m; the patch is x 32..96, y 0..64
def push(h, n, m, blasts, wind):
    y, x = np.meshgrid((np.arange(m) + .5) * h, np.arange(n+1) * h, indexing='ij'); Y, X = np.meshgrid(np.arange(m+1) * h, (np.arange(n) + .5) * h, indexing='ij')
    u = np.full(x.shape, float(wind)); v = np.zeros(X.shape)
    for cx, cy, R, V in blasts:
        for A, x_, y_, k in ((u, x, y, 0), (v, X, Y, 1)):
            r = np.hypot(x_-cx, y_-cy) + 1e-6; A += V * np.exp(-(r/R)**2) * ((x_-cx) if k == 0 else (y_-cy)) / r
        v += 12 * np.exp(-((X-cx)**2 + (Y-cy-6)**2) / R**2)
    return u, v
def house(o, x, w=11, h=8, door=True):
    o[:h, x:x+w] = False; o[:h-1, x+1:x+w-1] = True
    if door: o[:3, x] = True
cases = dict(wind=([], []), blast_mid_patch=([(64, 2, 10, 40)], []), blast_12m_from_edge=([(84, 2, 10, 40)], []), two_blasts_across_edge=([(88, 2, 10, 40), (108, 2, 10, 40)], []), house_across_edge=([(76, 2, 10, 40)], [91]), wind_house_across_edge=([], [91]))
for name, (bl, hs) in cases.items():
    o = np.ones((N, N), bool)
    for x in hs: house(o, x)
    Fx, Fy = faces(o); u, v = push(1., N, N, bl, 5.); M = N // 2; cx, cy = lines(o, M, M)
    U, V = u[:, ::2].reshape(M, 2, M+1).mean(1), v[::2].reshape(M+1, M, 2).mean(2) # the averages of the same air
    P, U, V = solve(cx, cy, U, V, 2.)
    pad = np.pad(P, 1, mode='edge'); xs = lambda i: (np.interp((np.arange(b) + .5) / 2 + .5, np.arange(M+2), .5*(pad[:, i//2] + pad[:, i//2+1])))
    top = np.interp((np.arange(a, 96) + .5) / 2 + .5, np.arange(M+2), .5*(pad[b//2] + pad[b//2+1]))
    fp, fu, fv = solve(Fx[:b, a:97], Fy[:b+1, a:96], u[:b, a:97], v[:b+1, a:96], 1., dict(l=xs(a), r=xs(96), t=top, b=np.zeros(64)))
    fl = lambda q: q.reshape(-1, 2).mean(1)
    mis = []; J = slice(0, b//2)
    for i, k in ((0, a//2), (-1, 48)): mis.append(fl((fu*Fx[:b, a:97])[:, i]) - (U*cx)[J, k])
    mt = fl((fv*Fy[:b+1, a:96])[-1]) - (V*cy)[b//2, a//2:48]
    m = np.concatenate(mis + [mt]); net = (mis[1].sum() - mis[0].sum() + mt.sum()) * 2
    thru = (np.abs(fu[:, 0]).sum() + np.abs(fu[:, -1]).sum() + np.abs(fv[-1]).sum())
    print(f'{name:24s} edge speed up to {max(np.abs(fu[:, [0,-1]]).max(), np.abs(fv[-1]).max()):5.1f} m/s; mismatch max {np.abs(m).max():5.2f} rms {np.sqrt((m**2).mean()):4.2f} m/s; sum |mismatch| {np.abs(m).sum()*2/thru*100:4.1f} % of the edge flux; coarse cell beside it: {np.abs(m).max()/2:4.2f} 1/s = {np.abs(m).max()/2*.1*100:3.0f} % of its matter in one 0.1 s step', end='')
    # correction: mismatch goes into the coarse faces, one more coarse solve
    U2, V2 = U.copy(), V.copy(); 
    for i, k, s in ((0, a//2, 0), (-1, 48, 1)): U2[J, k] += np.where(cx[J, k] > 0, mis[s] / np.maximum(cx[J, k], 1e-9), 0)
    V2[b//2, a//2:48] += np.where(cy[b//2, a//2:48] > 0, mt / np.maximum(cy[b//2, a//2:48], 1e-9), 0)
    _, U3, V3 = solve(cx, cy, U2, V2, 2.); q = (U3*cx)[:, 1:]-(U3*cx)[:, :-1]+(V3*cy)[1:]-(V3*cy)[:-1]
    print(f'; after the correction {np.abs(q).max()/2:.4f} 1/s')
