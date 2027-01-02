KK = dict(k=.957, al=.05, cd=.0252, nt=.0101, ns=.0225, sp=.524, u0=1.431, z0=1.773, wd=2.)
class Law:
    """Rise and spread of any yield at any height: an entraining warm body (Morton, Taylor, Turner 1956) in standard air, the tropopause at 11 km. Solved in real metres
    and seconds, given in 15 kt measures. The nine numbers were fitted once over 11 measured clouds, 1.2 to 1700 kt (rise.py); none depends on the yield."""
    K = dict(KK)
    def __init__(l, Y, h, zt=11000.):
        l.Y, l.h = Y, h; l.R = 70 * Y ** .4; l.L = (Y / 15) ** .4; l.T = l.L ** .5; l.hr = h / l.R
        l.soil = math.exp(-3.18 * l.hr)                              # the mod's law of soil in the cloud
        l.lift = sm(.6, 1.8, l.hr)                                   # 0: the ball digs in the ground; 1: it hangs free
        l.late = max(0., l.hr - 1) * 207 / 520                       # the wave's way to the ground
        # x below: small clouds stay taller, by eye
        K, R, g = l.K, l.R, 9.81; u = K['u0'] * math.sqrt(g * R); c = 0.; gb = K['k'] * g; W = 2 * R; M = math.exp(-h / 8500) * R ** 3; o = []; dt = .02 * l.T; t = 0.
        while t < 700 * l.T:
            z = c + R * K['z0']; x = math.exp(-R / 150); H = (((.78 + .25 * x) * W) ** -6 + ((.3 + .25 * x) * z + .8 * R) ** -6) ** (-1 / 6); o.append((t, z, W, H)); zz = h + c; q = 1 / (1 + math.exp(-(zz - zt) / 600))
            N = math.sqrt(K['nt'] ** 2 + (K['ns'] ** 2 - K['nt'] ** 2) * q); r = (M / math.exp(-zz / 8500)) ** (1 / 3); e = 3 * K['al'] * abs(u) / r
            gb += dt * (-N * N * u - e * gb); u += dt * (gb / 1.5 - e * u - K['cd'] * u * abs(u) / r - K['wd'] * N * u); M *= 1 + dt * e; c += dt * u
            s = max(0., 1 - max(u, 0.) / (.5 * N * H)); W += dt * (.45 * max(u, 0.) + K['sp'] * N * H * s * s); t += dt
        o = np.array(o); l.t = o[:, 0] / l.T; l.z, l.W, l.H = o[:, 1:].T / l.L; l.z = np.maximum.accumulate(l.z)
        # the cell: as fine as the young ball asks, later by what must fit in the box and by how many cells the smoke may fill
        k = l.t; top = l.h / l.L + l.z; a = l.W / 2; b = l.H / 2; cells = float(os.environ.get('CELLS', 1.25e6)) * (NZ / 288) ** 3
        h_ = np.maximum.reduce([np.full_like(k, FLOOR * R_ / NZ), top * 1.14 / NZ, 2.75 * a / NX, (4.19 * a * a * b / cells) ** (1 / 3)])
        n = 200; h_ = np.maximum.accumulate(h_); l.hh = np.convolve(np.r_[np.full(n, h_[0]), h_, np.full(n, h_[-1])], np.ones(n) / n, 'same')[n:-n]; l.hh = np.maximum(l.hh, h_ * .97)
        l.hh = np.maximum.accumulate(l.hh)
LAW = None

def given(t):
    """top, half width, half height, centre, stem radius, box height at t, all in 15 kt measures"""
    f = lambda v: float(np.interp(t, LAW.t, v)); top = LAW.h / LAW.L + f(LAW.z); a = f(LAW.W) / 2
    b = a + (f(LAW.H) / 2 - a) * sm(3, 14, t)                         # a ball first
    rs = min(max(104., .18 * a), 207.) * (1 - .5 * sm(1.2, 3.4, LAW.hr))
    return np.array([top, a, b, top - 1.2 * b, rs, f(LAW.hh) * NZ])
