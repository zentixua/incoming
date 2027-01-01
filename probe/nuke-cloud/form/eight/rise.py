"""One law of rise and spread: an entraining warm body in the standard air (Morton, Taylor, Turner 1956; Woodward's drag), everything from R, g and N(z)."""
import math, numpy as np
P = dict(k=.55, al=.22, cd=.3, nt=.0095, ns=.0205, sp=.45, u0=.8, z0=1.3, wd=.3)
def run(Y, h, end, p=P, zt=11000., site=0., dt=.05):
    """real metres and seconds: t, z (top over the burst), W, H"""
    R = 70 * Y ** .4; g = 9.81; T = []
    N2 = lambda z: p['nt'] ** 2 + (p['ns'] ** 2 - p['nt'] ** 2) / (1 + math.exp(-(z - zt) / 600.))
    rho = lambda z: math.exp(-z / 8500.)
    r = R; c = 0.; u = p['u0'] * math.sqrt(g * R); gb = p['k'] * g; W = 2 * R; t = 0.; w0 = W     # c: the centre's rise; gb: lift per mass
    M = rho(h + site) * r ** 3
    dt = min(dt, math.sqrt(R / g) / 60)
    while t <= end + dt:
        z = c + R * p['z0']
        H = (( .8 * W) ** -6 + (.3 * max(z, 0.) + .8 * R) ** -6) ** (-1 / 6)
        T.append((t, z, W, H))
        zz = h + site + c
        Mr = (M / rho(zz)) ** (1 / 3)
        e = 3 * p['al'] * abs(u) / Mr                      # share of new air a second
        N = math.sqrt(N2(zz))
        gb += dt * (-N * N * u - e * gb)
        u += dt * (gb / 1.5 - e * u - p['cd'] * u * abs(u) / Mr - p['wd'] * N * u)
        M *= 1 + dt * e; c += dt * u
        q = max(0., 1 - max(u, 0.) / (N * .5 * H)) 
        W += dt * (.45 * max(u, 0.) + 2 * p['sp'] * N * .5 * H * q * q)
        t += dt
    return np.array(T)
if __name__ == "__main__":
    import sys; sys.path.insert(0, '/tmp/claude-0/s/171588590666/scratchpad/crowd/bin'); from measured import D, K
    from scipy.optimize import least_squares
    obs = []
    for n, (y, hob, el, s, d, stop) in D.items():
        obs.append((n, y, hob, el * K * 1000, [(m * 60, (T - el) * K * 1000 - hob, W * K * 1000 if W else None) for m, (T_, B, W) in d.items() for T in [T_]]))
    import form_rise as fr
    tab = {1: [(5,240),(10,350),(20,580),(60,1400),(120,2400),(240,3300)], 15: [(t, fr.rise(t) - 160) for t in (3,6,10,14,22,40,60)], 100: [(5,1300),(10,1800),(20,2700),(60,5500),(120,8200),(240,11800)], 1000: [(5,2500),(10,3100),(20,4400),(40,6600),(60,8700),(120,14000),(240,20500),(600,20500)]}
    wid = {15: [(14,855),(22,1038),(60,1900),(120,2800),(240,4000)], 1000: [(60,5000),(120,8800),(240,17000),(600,39000)]}
    def res(x, show=False):
        p = dict(zip(P, x)); o = []
        for n, y, hob, site, d in obs:
            q = run(y, hob, max(a[0] for a in d), p, 16500. if y > 300 or n=='x' else 12000., site, .1)
            for t, z, W in d:
                if y > 5000: continue
                zz = np.interp(t, q[:, 0], q[:, 1]); ww = np.interp(t, q[:, 0], q[:, 2]); o.append(math.log(zz / z)); 
                if W: o.append(.6 * math.log(ww / W))
                if show: print(n, y, t, 'z %.1f / %.1f' % (zz / 1e3, z / 1e3), 'W %.1f / %.1f' % (ww / 1e3, W / 1e3) if W else '')
        for y, d in tab.items():
            q = run(y, 0., d[-1][0], p, 11000., 0., .1)
            for t, w in wid.get(y, []): o.append(.8 * math.log(np.interp(t, q[:, 0], q[:, 2]) / w))
            for t, z in d:
                zz = np.interp(t, q[:, 0], q[:, 1]); o.append((2. if y == 15 else 1.2 if y == 1000 else .7) * math.log(zz / z))
                if show: print('table', y, t, 'z %.2f / %.2f W %.2f H %.2f' % (zz / 1e3, z / 1e3, np.interp(t, q[:, 0], q[:, 2]) / 1e3, np.interp(t, q[:, 0], q[:, 3]) / 1e3))
        return np.array(o)
    b = least_squares(res, list(P.values()), bounds=([.1, .05, 0, .005, .012, .1, 0., .9, 0.], [3, .4, 1.5, .0125, .0225, 1.2, 2., 2.2, 2.]), diff_step=.02, x_scale=list(P.values()))
    res(b.x, True); print(dict(zip(P, b.x.round(4))), 'rms', np.sqrt((b.fun ** 2).mean()))
