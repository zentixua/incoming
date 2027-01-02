"""Joined: the known flow (ring, rise, draught, wind) and eddies of five sizes carry the smoke; no lumps in the cap or the stem. Made by mk.py from d3.py."""
import math, os, sys, time, argparse
import numpy as np, warp as wp
sys.path.insert(0, "/root/solve")
import look, form, measure
from form import tile, tilev, lumps, eddies
from PIL import Image
wp.set_module_options({"enable_backward": False})
os.environ.setdefault('LIFE', '1.45'); os.environ.setdefault('POLE', '4'); NZ = int(os.environ.get("RES", 264)) // 24 * 24; NX = NZ * 10 // 9 // 16 * 16; B = 8; TIGHT = float(os.environ.get("TIGHT", 0.95)); APART = float(os.environ.get("APART", 0.95)); FDEEP, FDRAW, GAMMA, TONE, RING, BORN, COOL, REACH, HOT, OPA, WAIT, VAR, RIDE, LOOSE, SKIN, CLEAR, SOFT, SLOPE, CRISP, FURROW, KG, FRESH, LIFE, DEAD, FLOOR, SWELL, SZ0, COLD, ALL, BELL, DIM, WARM, LC, WET, CUT = [float(os.environ.get(k, v)) for k, v in dict(FDEEP=55, FDRAW=.75, GAMMA=.5, TONE=.4, RING=1.25, BORN=4., COOL=.8, REACH=5., HOT=0., OPA=.8, WAIT=0., VAR=2., RIDE=1., LOOSE=.5, SKIN=.5, CLEAR=.15, SOFT=0.4, SLOPE=0.45, CRISP=0, FURROW=2, KG=1.4, FRESH=18., LIFE=1.5, DEAD=.06, FLOOR=3.83, SWELL=1.7, SZ0=.36, COLD=10., ALL=0.25, BELL=1.0, DIM=0.45, WARM=1.2, LC=1150.0, WET=1.96, CUT=.45).items()]
SPAN, FINE, COLDEST, CHI, CLO, HMIN, HV0, HV1, RATE, RED1, RED2, DULL, LUMP, WH0, WH1, LATE = [float(os.environ.get(k, v)) for k, v in dict(SPAN=.45, FINE=.7, COLDEST=.25, CHI=1.05, CLO=.05, HMIN=.8, HV0=.35, HV1=1., RATE=1., RED1=1.4, RED2=2.2, DULL=0., LUMP=1.2, WH0=.6, WH1=.97, LATE=1.7).items()]; BLIND, BLIND0, BLIND1, WB, EYE, LOBE, LMIX, LGAIN, FINE4, DRY0, DRY1, CROWN, CROWN0, CROWN1, UNE0, UNE1, SKY, FILL, SUNW, MANY, GLOW, SUNY, SIDE0, SIDE1, ACT, LEFT, SDEEP, TOPUP = [float(os.environ.get(k, v)) for k, v in dict(BLIND=1.2, BLIND0=.46, BLIND1=.67, WB=4., EYE=.6, LOBE=.9, LMIX=.6, LGAIN=3., FINE4=0., DRY0=1.3, DRY1=5.3, CROWN=1.6, CROWN0=5., CROWN1=10., UNE0=.2, UNE1=1.8, SKY=.75, FILL=.34, SUNW=1.45, MANY=.15, GLOW=2., SUNY=-.15, SIDE0=1.4, SIDE1=2.4, ACT=1.3, LEFT=.2, SDEEP=.25, TOPUP=1.6).items()]; LOB = [float(v) for v in os.environ.get('LOB', '1.3,4').split(',')]; DROPS = [float(v) for v in os.environ.get('DROPS', '7,13').split(',')]; OPEN = [float(v) for v in os.environ.get('OPEN', '.3,.7').split(',')]; OP0, OP1 = OPEN
FRL, FR0, FR1, FQ0, FQ1, COOLED, LUMPP = [float(os.environ.get(k, v)) for k, v in dict(FRL=.5, FR0=.75, FR1=.75, FQ0=2.2, FQ1=3.4, COOLED=.28, LUMPP=.3).items()]; SEEP, GAS, AIR, SEE0, SEE1, KEEPIN, LASTS, SOFTA, SOFTB, CALMH, LA0, LA1, DEEPR, EMB, EM0, EM1, EF0, EF1, EZ, PALE, FO0, FO1 = [float(os.environ.get(k, v)) for k, v in dict(SEEP=16., GAS=.5, AIR=.15, SEE0=.1, SEE1=2., KEEPIN=.03, LASTS=1.1, SOFTA=.7, SOFTB=2., CALMH=.5, LA0=3., LA1=4., DEEPR=.5, EMB=.75, EM0=.25, EM1=.5, EF0=1.8, EF1=2.8, EZ=.1, PALE=1., FO0=1., FO1=6.).items()]; PLUG, TILT, RAGH, ROPE, WMIX, NECK, LID0, LIDN, LIDK, WAISTL, BLUNT, KEEP, EAT, RIM, CALM = [float(os.environ.get(k, v)) for k, v in dict(PLUG=1., TILT=.35, RAGH=2., ROPE=.3, WMIX=1., NECK=.35, LID0=.7, LIDN=.5, LIDK=5., WAISTL=1., BLUNT=1., KEEP=.3, EAT=1., RIM=1., CALM=.7).items()]; FL20, UPTO, RAMP0, RAMP1, EARLYR, EARLYT, STRIP, CLEAN, WST, FL150, AIRH, FILLB, AIRUP, SPREAD, BOT, HOLL, SPIN, CHURN, PACK, ROOM, SHR, TIP, ROUGH, EARLYB, TAPER = [float(os.environ.get(k, v)) for k, v in {'FL20': 0.0, 'UPTO': 0.25, 'RAMP0': 12.0, 'RAMP1': 15.0, 'EARLYR': 0.0, 'EARLYT': 1.0, 'STRIP': 0.2, 'CLEAN': 6.0, 'WST': 1.0, 'FL150': 0.0, 'AIRH': 0.0, 'FILLB': 0.6, 'AIRUP': 1.0, 'SPREAD': 0.08, 'BOT': 0.92, 'HOLL': 0.6, 'SPIN': 1.0, 'CHURN': 1.0, 'PACK': 1.0, 'ROOM': 0.5, 'SHR': 1.0, 'TIP': 0.4, 'ROUGH': 1.0, 'EARLYB': 1.0, 'TAPER': 1.0}.items()]; STEM = .15; Y0 = 15.; SUCK, GUST, POLE, DIRTY, BULGE, EDGE, EARLY, EARLY0, EARLY1, C0, C1, DIM, DLO, DHI = [float(os.environ.get(k, v)) for k, v in dict(SUCK=.25, GUST=2.5, POLE=2., DIRTY=1., BULGE=1., EDGE=.12, EARLY=.1, EARLY0=.9, EARLY1=1.7, C0=.5, C1=.75, DIM=.3, DLO=.4, DHI=.85).items()]; R_ = 70 * Y0 ** .4; TR = math.sqrt(R_ / 9.81); AIRL = 1.   # AIRL: real metres in one of the program's, for the level where air's water condenses
B0, B1, WHITE, EDGE0, QUICK, SINK, RAGS, SOOT, BTOP, BLOW, BHOT, CREASE, HILL, BLOOM = [float(os.environ.get(k, v)) for k, v in dict(B0=.52, B1=.72, WHITE=.6, EDGE0=1.5, QUICK=1.2, SINK=0., RAGS=.8, SOOT=1.2, BTOP=.5, BLOW=1.3, BHOT=.78, CREASE=1.5, HILL=.65, BLOOM=1.).items()]
HX = (NX - 1) / 2
DG, DGT, DGF, DRY, SK, LM, UNL, CO, HG, HGT, HGR, NAR, LR, BASE, CV = [float(os.environ.get(k, v)) for k, v in dict(DG=20, DGT=1000, DGF=1., DRY=5, SK=2, LM=1, UNL=1, CO=1., HG=8, HGT=100, HGR=.35, NAR=0.7, LR=0.03, BASE=0.15, CV=25.).items()]
HEAT, STEM, STB, NN, HB, UP0, GROW, WP, HR = [float(os.environ.get(k, v)) for k, v in dict(HEAT=1., STEM=1., STB=0., NN=1., HB=.9, UP0=0., GROW=1., WP=1., HR=.2).items()]; TIMES = int(os.environ.get('TIMES', 0)); DUMP = os.environ.get('DUMP', ''); FAST, SKIP, RA, CYC, MEAS, MARG, PROF, REST, FAR, SW = [int(os.environ.get(k, v)) for k, v in dict(FAST=1, SKIP=1, RA=2, CYC=2, MEAS=0, MARG=1, PROF=0, REST=2, FAR=1, SW=1).items()]; DTK = float(os.environ.get('DTK', 1.5)); CF = float(os.environ.get('CF', .8)); RF = float(RA); RH = 0.5 * (RF - 1.0)
MODE = int(os.environ.get('MODE', 2)); SUB, GK, PULL, OFF0, OFF1, CG, STST, UNEV, RS, CONF, PW, KMAX = [float(os.environ.get(k, v)) for k, v in dict(SUB=1., GK=1., PULL=3., OFF0=7., OFF1=9., CG=0., STST=1., UNEV=1., RS=.3, CONF=2., PW=.4, KMAX=.3).items()]
SPLOW, AGE0, AGE1, GONE, FALL, LATEMIX, LATESOFT, HOLES = [float(os.environ.get(k, v)) for k, v in dict(SPLOW=.5, AGE0=.7, AGE1=1.5, GONE=5., FALL=.15, LATEMIX=60., LATESOFT=.8, HOLES=5.).items()]
LOOSEK = float(os.environ.get('LOOSEK', 3.))
LIMIT = float(os.environ.get('LIMIT', 4))
GMAX, MIX, SOFT0, SOFT1, KEEPS = [float(os.environ.get(k, v)) for k, v in dict(GMAX=.5, MIX=.003, SOFT0=.4, SOFT1=1.2, KEEPS=.1).items()]
WLAY, WCAP, WROUGH, WWAVE, WTHICK, WBROWN, WSMALL, WTHIN, WFAINT, WFADE, WTORN = [float(os.environ.get(k, v)) for k, v in dict(WLAY=3.5, WCAP=1.4, WROUGH=1.5, WWAVE=1., WTHICK=.5, WBROWN=1., WSMALL=.25, WTHIN=.3, WFAINT=.7, WFADE=.03, WTORN=.7).items()]
LONG, RIMC, FILLA = [float(os.environ.get(k, v)) for k, v in dict(LONG=0., RIMC=.3, FILLA=1.).items()]
ROLL = 2.5 * math.sqrt(70 * 15 ** .4 / 9.81)             # s, the ball's roll-up (the mod's law)
sm = lambda a, b, x: (lambda q: q * q * (3 - 2 * q))(min(1, max(0, (x - a) / (b - a))))

KK = dict(k=.957, al=.05, cd=.0252, nt=.0101, ns=.0225, sp=.524, u0=1.431, z0=1.773, wd=2.)
class Law:
    """Rise and spread of any yield at any height: an entraining warm body (Morton, Taylor, Turner 1956) in standard air, the tropopause at 11 km. Solved in real metres
    and seconds, given in 15 kt measures. The nine numbers were fitted once over 11 measured clouds, 1.2 to 1700 kt (rise.py); none depends on the yield."""
    K = dict(KK)
    def __init__(l, Y, h, zt=11000.):
        l.Y, l.h = Y, h; l.R = 70 * Y ** .4; l.L = (Y / 15) ** .4; l.T = l.L ** .5; l.hr = h / l.R; l.gale = max(0., l.L ** -.5 - 1)
        l.soil = math.exp(-3.18 * l.hr)                              # the mod's law of soil in the cloud
        l.lift = sm(.6, 1.8, l.hr)                                   # 0: the ball digs in the ground; 1: it hangs free
        l.late = max(0., l.hr - 1) * 207 / 520                       # the wave's way to the ground
        # x below: small clouds stay taller, by eye
        K, R, g = l.K, l.R, 9.81; u = K['u0'] * math.sqrt(g * R); c = 0.; gb = K['k'] * g; W = 2 * R; M = math.exp(-h / 8500) * R ** 3; o = []; dt = .02 * l.T; t = 0.
        while t < 2000 * l.T:
            z = c + R * K['z0']; x = math.exp(-R / 150); H = (((.78 + .25 * x) * W) ** -6 + ((.3 + .25 * x) * z + .8 * R) ** -6) ** (-1 / 6); o.append((t, z, W, H, gb)); zz = h + c; q = 1 / (1 + math.exp(-(zz - zt) / 600))
            N = math.sqrt(K['nt'] ** 2 + (K['ns'] ** 2 - K['nt'] ** 2) * q); r = (M / math.exp(-zz / 8500)) ** (1 / 3); e = 3 * K['al'] * abs(u) / r
            gb += dt * (-N * N * u - e * gb); u += dt * (gb / 1.5 - e * u - K['cd'] * u * abs(u) / r - K['wd'] * N * u); M *= 1 + dt * e; c += dt * u
            s = max(0., 1 - max(u, 0.) / (.5 * N * H)); W += dt * (.45 * max(u, 0.) + K['sp'] * (1 - (1 - SPLOW) * (1 - q) * sm(150, 260, t)) * N * H * s * s); t += dt
        o = np.array(o); l.t = o[:, 0] / l.T; l.z, l.W, l.H = o[:, 1:4].T / l.L; l.gb = o[:, 4]; l.z = np.maximum.accumulate(l.z)
        l.stop = float(l.t[np.argmax(l.z > .96 * l.z.max())]); l.life = 1620 * (Y / 15) ** .22 / l.T; l.old0 = max(AGE0 * l.stop, 150 / l.T); q0 = [float(np.interp(l.old0, l.t, v)) for v in (l.W, l.H)]
        l.thin = lambda t: q0[0] * q0[1] / float(np.interp(max(t, l.old0), l.t, l.W) * np.interp(max(t, l.old0), l.t, l.H)) * math.exp(-GONE * (max(0., t - l.old0) / max(1., l.life - l.old0)) ** 2)
        l.old = lambda t: sm(l.old0, AGE1 * l.stop, t)          # the draught: 1 while it lives by its rise, then none
        l.worn = lambda t: sm(l.old0, l.old0 + .35 * (l.life - l.old0), t)          # 1 when only the wind and the eddies have it
        # the cell: as fine as the young ball asks, later by what must fit in the box and by how many cells the smoke may fill
        k = l.t; top = l.h / l.L + l.z; a = l.W / 2; b = l.H / 2; cells = float(os.environ.get('CELLS', 1.25e6)) * (NZ / 288) ** 3
        h_ = np.maximum.reduce([np.full_like(k, FLOOR * R_ / NZ), top * (1.14 + .32 * (MODE > 1)) / NZ, 2.75 * a / NX, (4.19 * a * a * b / cells) ** (1 / 3)])
        n = 200; h_ = np.maximum.accumulate(h_); l.hh = np.convolve(np.r_[np.full(n, h_[0]), h_, np.full(n, h_[-1])], np.ones(n) / n, 'same')[n:-n]; l.hh = np.maximum(l.hh, h_ * .97)
        l.hh = np.maximum.accumulate(l.hh)
LAW = None; FCLK = float(os.environ.get('FCLK', 1 / 3)); PARH = int(os.environ.get('PARH', 1)); EZL = float(os.environ.get('EZL', .8)); fire_rate = lambda: (LAW.Y / 15) ** (.2 - FCLK)     # the fire's seconds in one of the cloud's

def given(t):
    """top, half width, half height, centre, stem radius, box height at t, all in 15 kt measures"""
    f = lambda v: float(np.interp(t, LAW.t, v)); top = LAW.h / LAW.L + f(LAW.z); a = f(LAW.W) / 2
    hw = f(LAW.H) / 2; hw *= 1 - (1 - (1 - FL20 * sm(8, 22, t)) * (1 - FL150 * sm(25, 130, t)) * (1 + AIRH * LAW.lift * sm(20, 34, t) * (1 - .9 * sm(.72, .84, hw / a))) * (1 + SPREAD * getattr(LAW, 'own', 0.) * sm(8, 22, t))) * sm(.33, .58, hw / a)
    b = a + (hw - a) * sm(3, 14, t)                         # a ball first
    k = 1 - WSMALL * LAW.gale * LAW.lift * sm(6, 25, t); rs = min(max(104., .18 * a), 207.) * (1 - .5 * sm(1.2, 3.4, LAW.hr)) * (1 + LAW.gale * (WTHICK * (1 - LAW.lift) * sm(8, 20, t) - WTHIN * LAW.lift)); a *= k; b *= k
    return np.array([top, a, b, top - 1.2 * b, rs, f(LAW.hh) * NZ])

def lean(c):
    """what the lobes' field has more of on one side of the ball than of the other, and its mean: taken off, so that no view finds only soot or only fire"""
    g = given(c.t); h = g[5] / NZ; x = c.far[0].numpy()[0]; d = c.lobe_d; p = np.column_stack([d[:, :2] * .85 * g[1] / h + NX / 2, (d[:, 2] * .85 * g[2] + g[3]) / h]); ok = p[:, 2] > 0
    u = np.clip((p - 3.5) / 8, 0, np.array(x.shape[:3]) - 1).round().astype(int); q = ((p + x[u[:, 0], u[:, 1], u[:, 2]]) * c.lobe_h + c.lobe_o) * c.lobe_n.shape[0]
    v = c.lobe_n[tuple((np.floor(q).astype(int) % c.lobe_n.shape[0]).T)]; A = np.column_stack([np.ones(len(d)), d])[ok]; return np.linalg.lstsq(A, v[ok] - c.lobe_n.mean(), rcond=None)[0]

def core_k(t):
    t = t * fire_rate()
    f = lambda q: 288 + 7412 * (q / .16) ** -.35
    return f(t) if t < ROLL else 288 + (f(ROLL) - 288) * (t / ROLL) ** -.27

def uneven(seed, n=150, M=96):
    from scipy.spatial import cKDTree
    p = np.random.default_rng(seed).random((n, 3))
    q = np.stack(np.meshgrid(*[(np.arange(M) + .5) / M] * 3, indexing="ij"), -1).reshape(-1, 3)
    d, _ = cKDTree(p, boxsize=1.0).query(q)
    return np.clip(1 - (d / (.9 * n ** (-1 / 3))) ** 2, 0, 1).reshape(M, M, M).astype(np.float32)

@wp.struct
class S:
    rough: float; turn: float; tear: float; lc: float; front: float; q: float; bare: float; plug: float; tx: float; ty: float; dim: float; blind: float; side: float; skirt: float; dry: float; young: float; e0: float; last: float; par: float; parh: float; white: float; fresh: float; wet: float; sec: float; bell: float; zbell: float; cold: float; age: float; tone: float; gone: float; edge0: float
    fade: float; gw: float; gr: float; gz: float; sw: float; lm: float; keep: float; own: float; kx: float; kz: float; kd: float; hm: float; zm: float; fall: float; worn: float; holes: float; soft: float; mixc: float; mixs: float; gro: float; lob: float; drops: float; cooling: float
    a: float; b: float; zc: float; rs: float; top: float
    da: float; db: float; U: float; grow: float; h: float; dt: float; om: float; W: float; late: float; mix: float; roll: float
    shed: float; wake: float
    wind: int; w0: float; w5: float; zw: float; V: float; flat: float; pull: float; free: float; head: float; zf: float; dirty: float; w1: wp.vec4; w2: wp.vec4; clean: wp.vec3; pale: float; vort: wp.vec3; vmax: float; rc: float; hv: float; wm: float; drift: float

def state(t, dt, o):
    p, q = given(t), given(t + .25); d = (q - p) / .25
    s = S()
    s.top, s.a, s.b, s.zc, s.rs = [float(v) for v in p[:5]]
    s.da, s.db, s.U = float(d[1]), float(d[2]), float(d[3])
    s.grow = float(max(0., (given(t + .05)[5] - p[5]) / .05) / p[5]); s.h = float(p[5] / NZ); s.dt = dt
    r = sm(.25 * ROLL, ROLL, t); s.roll = r
    up = max(s.U, 0.); s.V = math.hypot(up, 1.2 * max(s.da, 0.)); s.flat = min(1., 1.4 * s.b / s.a)     # what stirs: the rise, and when that ends the spreading
    s.om = (1 + (SPIN - 1) * sm(8, 13, t)) * o.ring * 1.5 * s.V / s.b * s.flat ** 2 * (.3 + .7 * sm(.9, 1.9, t)) * (RING + (1 - RING) * r); s.gro = 1.; s.lob = sm(*LOB, t); s.drops = sm(*DROPS, t); s.cooling = COOL * (1. if WAIT == 0 else sm(.5, WAIT, t))               # the ring's turning sets in as the ball rolls up
    s.W = max(up, 2. + 4. * sm(60, 120, t)) * (1.3 - .15 * sm(22, 60, t) + KEEP * sm(30, 80, t)) * (1 + SUCK * LAW.lift * (1 - sm(30, 80, t)))      # under a free ball the jet is narrow and quick, it overtakes the cap
    s.W = max(.3, s.W * (1 - LAW.old(t))); s.fall = LAW.old(t) / (FALL * (LAW.life - LAW.old0)); s.worn = LAW.worn(t); s.holes = HOLES * s.worn / (LAW.life - LAW.old0)
    s.dirty = DIRTY * LAW.soil; s.w1 = wp.vec4(0., 0., 0., 0.); s.w2 = wp.vec4(0., 0., 0., 0.); s.free = LAW.lift; s.head = 0.; s.zf = 0.
    s.late = sm(30, 80, t)          # the draught has weakened, the eddies it left have not: the stem loosens
    s.pull = 1 - LAW.lift * (1 - sm(.1 * ROLL, .9 * ROLL, t))          # the ground feels the draught of a high ball only when it has rolled up
    dirt = np.array([.90, .84, .77]) - min(1., WBROWN * LAW.gale) * np.array([.12, .17, .21]); s.clean = wp.vec3(*[float(v) for v in np.array([.95, .93, .90]) * (1 - LAW.soil) + dirt * LAW.soil]); s.pale = .5 * LAW.soil * sm(40, 130, t) * max(0., 1 - WBROWN * LAW.gale)
    s.shed = o.shed * (1 - r); s.wake = .5
    s.wind = 1 if o.wind else 0; s.w0, s.w5 = [w / LAW.L ** .5 for w in o.wind]; s.zw = 5000. / LAW.L
    s.vort = wp.vec3(*[float(v) for v in o.path(t)]) if o.tornado else wp.vec3(0., 0., 0.)
    s.vmax = o.vmax if o.tornado else 0.; s.rc = 60.; s.hv = 1300.
    s.wm = 0.; s.drift = 0.; s.soft = 0.; s.keep = 1 - (MODE > 0) * sm(OFF0, OFF1, t); s.own = (MODE > 1) * sm(OFF0, OFF1, t); s.kx = 0.; s.kz = 0.; s.kd = 0.; s.gw = HG * s.free * math.exp(-max(0., t - OFF0) / HGT); s.gr = HGR * LAW.h / LAW.L; s.gz = .22 * LAW.h / LAW.L; s.sw = 2 * s.da / s.a + s.db / s.b; s.lm = 0.; s.hm = 0.; s.zm = s.zc; s.W += s.own * (min(s.W, PW * up) - s.W) * (PW > 0); s.mixc = 0.; s.mixs = 0.; q = t / TR; fr = fire_rate(); qf = q * fr; s.q = qf; s.lc = LC / LAW.L; s.fade = WFADE * LAW.gale * LAW.lift; s.front = FR0 + FR1 * sm(FQ0, FQ1, q); s.turn = sm(RAMP0, RAMP1, t); late_ = LAW.lift * sm(22, 36, t) + (1 - LAW.lift) * sm(60, 100, t); s.tear = (EARLYT * s.roll + (1 - EARLYT) * s.turn) * (1 - (FILLB + (FILLA - FILLB) * LAW.lift) * late_); s.rough = ROUGH * (1 - LAW.lift) * sm(8, 12, t) * (1 - sm(24, 40, t)) + WROUGH * LAW.gale * sm(10, 25, t); s.blind = 1 - sm(BLIND0, BLIND1, q); s.side = sm(SIDE0, SIDE1, qf); s.plug = 0.; s.tx = 0.; s.ty = 0.; s.dim = 0. * (1 - sm(6., 9., t)); s.skirt = 1 - sm(.4, 1.1, LAW.hr); s.dry = sm(DRY0, DRY1, qf); s.young = EARLY * (1 - sm(EARLY0, EARLY1, q)); s.bell = BELL * (1 - sm(.4, 1.1, LAW.hr)) * sm(.2, .28, q) * (1 - sm(.9, 1.6, q)); s.bell *= s.keep; s.zbell = s.zc - BTOP * s.b; s.cold = COLD * fr / TR * sm(.15, .4, qf); s.age = max(0., qf - .44); s.gone = sm(1.3, 5., q); s.edge0 = EDGE0 * (1 - sm(.65, 1.3, q))
    s.par = sm(2.2, 3.6, q); s.parh = min(s.par, sm(2.2, 3.6, qf)) if PARH else s.par; s.last = 1 - sm(2.5, 3.5, q); s.white = WHITE * (1 - sm(.3, .62, q)); s.fresh = FRESH * fr / TR; s.wet = WET * TR; s.sec = 1 / TR
    s.tone = (1 + WB * s.blind) * TONE * (math.expm1(23587 / core_k(t)) / math.expm1(23587 / 2400)) ** (.35 + .45 * max(0., .65 - qf) / .435)
    return s

@wp.func
def outside(p: wp.vec3, s: S):
    """the air of the world at a place, m/s: wind by height, a tornado (Rankine, with its inflow and draught)"""
    v = wp.vec3(0.0, 0.0, 0.0)
    if s.wind == 1:
        v = wp.vec3(s.w0 + (s.w5 - s.w0) * wp.clamp(p[2] / s.zw, 0.0, 1.0), 0.0, 0.0)
    if s.vmax > 0.0:
        x = p[0] - s.vort[0]; y = p[1] - s.vort[1]
        r = wp.sqrt(x * x + y * y) + 1.0
        f = wp.min(r / s.rc, s.rc / r) * (1.0 - wp.smoothstep(0.7 * s.hv, s.hv, p[2]))
        low = 1.0 - wp.smoothstep(0.1 * s.hv, 0.4 * s.hv, p[2])
        v += s.vmax * f * wp.vec3(-y / r - 0.4 * low * x / r, x / r - 0.4 * low * y / r, 0.0)
        v += wp.vec3(0.0, 0.0, 0.4 * s.vmax * wp.exp(-r * r / (2.0 * s.rc * s.rc)) * (1.0 - wp.smoothstep(0.7 * s.hv, s.hv, p[2])))
    return v

@wp.func
def girth(z: float, s: S):
    """the stem's thickness along its way: two waves that climb, a waist under the cap"""
    q = (z - s.w1[3]) / s.rs; b = 1.0 + s.w1[0] * s.w2[0] * wp.sin(q / 2.6 + s.w1[1]) + s.w1[0] * wp.sin(q / 1.13 + s.w1[2]) * wp.sin(q / 4.1 + 2.0 * s.w1[1])
    w = (z - s.w2[2]) / (0.45 * s.b)
    g = wp.max(0.5, b - WST * s.w2[3] * wp.exp(-w * w))
    if s.plug > 0.0: g *= 1.0 - TIP * s.plug * wp.smoothstep(s.zf - 4.0 * s.rs, s.zf + 1.5 * s.rs, z)
    return g

@wp.func
def air(p: wp.vec3, s: S):
    """the known flow of the cloud itself"""
    x = p[0] / s.a; y = p[1] / s.a; z = (p[2] - s.zc) / s.b
    r2 = x * x + y * y; R2 = r2 + z * z
    u = wp.vec3(0.0, 0.0, 0.0)
    if R2 < 1.0:
        u = wp.vec3(s.om * z * x * s.a, s.om * z * y * s.a, s.U + s.om * s.b * (1.0 - 2.0 * r2 - z * z)) + wp.vec3(s.da * x, s.da * y, s.db * z)
    else:
        R = wp.sqrt(R2)
        q = 0.5 * s.U / (R2 * R)
        u = wp.vec3(3.0 * q * z * x / R2, 3.0 * q * z * y / R2, q * (3.0 * z * z / R2 - 1.0)) + wp.vec3(s.da * x, s.da * y, s.db * z) / (R2 * R)
    c = s.zc - (0.5 - UPTO * s.roll * wp.lerp(1.0, AIRUP, s.free)) * s.b
    e = 20.0
    g0 = wp.smoothstep(0.0, 300.0, p[2]) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2]))
    g1 = wp.smoothstep(0.0, 300.0, p[2] + e) * (1.0 - wp.smoothstep(c - 0.4 * s.b, c + 0.4 * s.b, p[2] + e))
    ph = p[2] - s.tx * p[0] - s.ty * p[1]; hl = 2.1 * s.rs
    h0 = 1.0 - s.plug * wp.smoothstep(s.zf - 0.5 * hl, s.zf + 0.9 * hl, ph); h1 = 1.0 - s.plug * wp.smoothstep(s.zf - 0.5 * hl, s.zf + 0.9 * hl, ph + e)
    # the stem's draught, and round it the wide wake that a risen body drags behind itself
    for q in range(2):
        ga = g0 * (h0 if q == 0 else 1.0); dh = (g1 * (h1 if q == 0 else 1.0) - ga) / e
        gi = girth(p[2], s) if q == 0 else 1.0; rr = s.rs * 1.5 * gi if q == 0 else 0.55 * s.a
        W = (s.W - s.wake * s.U if q == 0 else s.wake * s.U) * s.pull
        k = (p[0] * p[0] + p[1] * p[1]) / (rr * rr)
        e0 = wp.exp(-k); f = (1.0 - e0) / wp.max(k, 1.0e-4)
        bl = wp.max(s.free, BLUNT * s.late)
        if q == 0 and bl > 0.0:                          # a blunt head, not a needle
            e0 = wp.lerp(e0, 1.0 / (1.0 + k * k), bl); f = wp.lerp(f, wp.atan(k) / wp.max(k, 1.0e-4), bl)
        if q == 0:                                           # along the streamlines r / girth stays
            lean = (girth(p[2] + e, s) - gi) / (e * gi) * W * ga * e0; u += wp.vec3(p[0] * lean, p[1] * lean, 0.0)
        u += wp.vec3(-0.5 * p[0] * W * dh * f, -0.5 * p[1] * W * dh * f, W * ga * e0)
    if s.head > 0.0:                                         # the dust's own head, rolling over as it climbs: stream function r^2 exp(-R^2)
        l = 2.1 * s.rs; q2 = (p[0] * p[0] + p[1] * p[1]) / (l * l); dz = (ph - s.zf) / l; E = s.head * wp.exp(-q2 - dz * dz)
        u += wp.vec3(p[0] * dz / l * E, p[1] * dz / l * E, (1.0 - q2) * E)
    return u

@wp.func
def capr(p: wp.vec3, s: S):
    z = (p[2] - s.zc) / s.b
    return wp.sqrt((p[0] * p[0] + p[1] * p[1]) / (s.a * s.a) + z * z)

@wp.kernel
def heave(s: S, t: float, x: wp.array(dtype=wp.vec3), size: wp.array(dtype=float), D: wp.array(dtype=float), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float)):
    """dust that the wave lifted: grows as turbulent mounds do, with the root of time, and goes with the air along the ground"""
    i = wp.tid()
    c = x[i]
    r = wp.sqrt(c[0] * c[0] + c[1] * c[1])
    age = t - r / 380.0
    if age > 0.0:
        u = 0.15 * air(wp.vec3(c[0], c[1], 0.5 * size[i]), s) + outside(wp.vec3(c[0] + D[0], c[1], 20.0), s) - wp.vec3(s.drift, 0.0, 0.0)
        c += s.dt * wp.vec3(u[0], u[1], 0.0)
        x[i] = c
    g = size[i] * wp.sqrt(wp.clamp(age / 12.0, 0.0, 4.0))
    fade = wp.exp(-wp.max(0.0, t - 40.0) / 200.0)
    far = wp.pow(wp.max(1.0, t / 22.0), 0.2)
    at[i] = wp.vec3(c[0] * far, c[1] * far, 0.35 * g)
    rad[i] = g * fade if age > 0.0 else 0.0

@wp.kernel
def put(s: S, left: wp.array(dtype=float), side: int, give: wp.array(dtype=float), fresh: wp.array(dtype=float), first: int, K: int, x: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), lng: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), heat: wp.array(dtype=float),
        n: wp.array3d(dtype=float), own: float, o: wp.array3d(dtype=float), oq: wp.array3d(dtype=float)):
    q0, a, b, c = wp.tid()
    q = first + q0
    r = rad[q]
    if r < 0.5 * s.h:
        return
    if left.shape[0] > 1 and (left[q] > 0.0) != (side == 1):
        return
    at = x[q]
    i = int(wp.floor(at[0] / s.h + HX)) + a - K / 2
    j = int(wp.floor(at[1] / s.h + HX)) + b - K / 2
    k = int(wp.floor(at[2] / s.h - 0.5)) + c - K / 2
    if i < 0 or j < 0 or k < 0 or i >= o.shape[0] or j >= o.shape[1] or k >= o.shape[2]:
        return
    e = (wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h) - at) / r
    if wp.length(e) > 1.35 * wp.max(1.0, lng[q]):
        return
    l = wp.quat_rotate_inv(rot[q], e)
    l = wp.vec3(l[0], l[1], l[2] / lng[q])
    d = wp.length(l)
    if d > 1.35:
        return
    t = l * 0.24 + wp.vec3(0.137, 0.291, 0.533) * (float(q) + own)
    w = 0.6 * tile(n, t) + 0.4 * tile(n, t * 2.3)
    m = wp.clamp((1.0 + 0.6 * (w - 0.5) - d) * r / (1.5 * s.h), 0.0, 1.0)
    if side == 1:
        m *= give[q]
    if own == 5000.0:
        m = wp.clamp((TIGHT + 0.5 * (w - 0.5) - d) / SOFT, 0.0, 1.0)     # soft: the heart feeds, the rind belongs to the eddies
    elif own == 9000.0:
        m = 0.30 * wp.clamp((1.0 + 0.8 * (w - 0.5) - d) * 3.0, 0.0, 1.0)     # the wave's dust: thin, without an edge
    elif side == 0 and fresh.shape[0] > 1:
        m *= wp.smoothstep(0.15, 0.6, fresh[q])
    if m > 0.0:
        wp.atomic_max(o, i, j, k, m)
        if oq.shape[0] > 1:
            wp.atomic_max(oq, i, j, k, m * heat[q])

# ---------- carried smoke, only in the blocks of 8 cells where there is some ----------
L8 = wp.types.vector(length=10, dtype=wp.float32)
@wp.struct
class Ed:
    tile: wp.array3d(dtype=wp.vec3); x: wp.array4d(dtype=wp.vec3); off: wp.array(dtype=wp.vec3); w: L8; big: float; cap: float; stem: float; crisp: float; edge: float; feed: float; cool: float; zs: float; clock: float; l: L8; lumps: float; out: float

V3 = wp.array3d(dtype=wp.vec3); F3 = wp.array3d(dtype=float)
@wp.func
def tapq(U: V3, c: wp.vec3, q: int):
    """one component; it stands on the lower face of its cell"""
    a = wp.clamp(c[0] + (0.5 if q == 0 else 0.0), 0.0, float(U.shape[0]) - 1.001); b = wp.clamp(c[1] + (0.5 if q == 1 else 0.0), 0.0, float(U.shape[1]) - 1.001); d = wp.clamp(c[2] + (0.5 if q == 2 else 0.0), 0.0, float(U.shape[2]) - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((U[i, j, k][q] * (1.0 - d) + U[i, j, k + 1][q] * d) * (1.0 - b) + (U[i, j + 1, k][q] * (1.0 - d) + U[i, j + 1, k + 1][q] * d) * b) * (1.0 - a) + ((U[i + 1, j, k][q] * (1.0 - d) + U[i + 1, j, k + 1][q] * d) * (1.0 - b) + (U[i + 1, j + 1, k][q] * (1.0 - d) + U[i + 1, j + 1, k + 1][q] * d) * b) * a

@wp.func
def tapq_(A: F3, c: wp.vec3):
    a = wp.clamp(c[0], 0.0, float(A.shape[0]) - 1.001); b = wp.clamp(c[1], 0.0, float(A.shape[1]) - 1.001); d = wp.clamp(c[2], 0.0, float(A.shape[2]) - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((A[i, j, k] * (1.0 - d) + A[i, j, k + 1] * d) * (1.0 - b) + (A[i, j + 1, k] * (1.0 - d) + A[i, j + 1, k + 1] * d) * b) * (1.0 - a) + ((A[i + 1, j, k] * (1.0 - d) + A[i + 1, j, k + 1] * d) * (1.0 - b) + (A[i + 1, j + 1, k] * (1.0 - d) + A[i + 1, j + 1, k + 1] * d) * b) * a

@wp.func
def solved(U: V3, c: wp.vec3): return wp.vec3(tapq(U, c, 0), tapq(U, c, 1), tapq(U, c, 2))

@wp.func
def drawn(p: wp.vec3, s: S):
    f = s.own * (1.0 - wp.smoothstep(1.2, 1.8, capr(p, s))) * wp.smoothstep(-1.5, -0.7, (p[2] - s.zc) / s.b)
    return wp.vec3(f * s.kx * p[0], f * s.kx * p[1], f * s.kz * (p[2] - s.zm))

@wp.func
def drawn_(c: wp.vec3, hc: float, s: S):
    return drawn(wp.vec3((c[0] - hc) * RF * s.h, (c[1] - hc) * RF * s.h, (c[2] + 0.5) * RF * s.h), s)

@wp.func
def cloud_air(c: wp.vec3, p: wp.vec3, s: S, U: V3):
    """the law's air, and from the cap's foot up the solved one; kx, kz: the whole drawn to the law's width and height"""
    if REST > 0 and STEM > 0.0 and s.own >= 1.0: return solved(U, (c - wp.vec3(RH, RH, RH)) / RF) + drawn(p, s)
    u = air(p, s)
    if s.own > 0.0:
        m = s.own * (1.0 if STEM > 0.0 else wp.smoothstep(-1.7, -1.2, (p[2] - s.zc) / s.b))
        if m > 0.0:
            w = solved(U, (c - wp.vec3(RH, RH, RH)) / RF);
            u = wp.lerp(u, w + drawn(p, s), m)
    return u

@wp.func
def main_air(U: V3, c: wp.vec3, s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: wp.vec3):
    """all the air at a grid place with the eddies' e m/s, cells a second in the box that grows and leans with the cloud"""
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    v = cloud_air(c, p, s, U) + e
    k = wp.clamp(int(c[2]), 0, D.shape[0] - 1)
    v += outside(p + wp.vec3(D[k], 0.0, 0.0), s)
    v -= wp.vec3(Dt[k] + v[2] * Dz[k], 0.0, 0.0)
    return wp.vec3(v[0] / s.h - (c[0] - HX) * s.grow, v[1] / s.h - (c[1] - HX) * s.grow, v[2] / s.h - (c[2] + 0.5) * s.grow)

@wp.func
def at4(x: wp.array4d(dtype=wp.vec3), q: int, c: wp.vec3):
    """eddies' drift, kept on every eighth cell"""
    a = wp.clamp((c[0] - 3.5) / 8.0, 0.0, float(x.shape[1]) - 1.001); b = wp.clamp((c[1] - 3.5) / 8.0, 0.0, float(x.shape[2]) - 1.001); d = wp.clamp((c[2] - 3.5) / 8.0, 0.0, float(x.shape[3]) - 1.001)
    i = int(a); j = int(b); k = int(d); a -= float(i); b -= float(j); d -= float(k)
    return ((x[q, i, j, k] * (1.0 - d) + x[q, i, j, k + 1] * d) * (1.0 - b) + (x[q, i, j + 1, k] * (1.0 - d) + x[q, i, j + 1, k + 1] * d) * b) * (1.0 - a) + (
        (x[q, i + 1, j, k] * (1.0 - d) + x[q, i + 1, j, k + 1] * d) * (1.0 - b) + (x[q, i + 1, j + 1, k] * (1.0 - d) + x[q, i + 1, j + 1, k + 1] * d) * b) * a

@wp.kernel
def one(U: V3, s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), o: wp.array3d(dtype=wp.vec3)):
    i, j, k = wp.tid(); o[i, j, k] = main_air(U, wp.vec3(float(i), float(j), float(k)) * 8.0 + wp.vec3(3.5, 3.5, 3.5), s, D, Dz, Dt, wp.vec3(0.0, 0.0, 0.0)) * s.dt

@wp.kernel
def ridey(w: wp.array3d(dtype=wp.vec3), x: wp.array4d(dtype=wp.vec3), born: L8, o: wp.array4d(dtype=wp.vec3)):
    q, i, j, k = wp.tid(); v = w[i, j, k]
    if born[q] > 0.0: o[q, i, j, k] = wp.vec3(0.0, 0.0, 0.0)
    else: o[q, i, j, k] = at4(x, q, wp.vec3(float(i), float(j), float(k)) * 8.0 + wp.vec3(3.5, 3.5, 3.5) - v) - v

@wp.kernel
def ridex(U: V3, s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), x: wp.array4d(dtype=wp.vec3), born: L8, o: wp.array4d(dtype=wp.vec3)):
    """where each eddy pattern came from: it rides the known flow from its birth on"""
    q, i, j, k = wp.tid()
    if born[q] > 0.0:
        o[q, i, j, k] = wp.vec3(0.0, 0.0, 0.0)
        return
    c = wp.vec3(float(i), float(j), float(k)) * 8.0 + wp.vec3(3.5, 3.5, 3.5)
    v = main_air(U, c, s, D, Dz, Dt, wp.vec3(0.0, 0.0, 0.0)) * s.dt
    o[q, i, j, k] = at4(x, q, c - v) - v

@wp.func
def stir(c: wp.vec3, s: S, e: Ed):
    """eddies of five sizes, each half of the one before, as quick as Kolmogorov's l^(1/3); the largest belongs to what makes it: the cap's ring, the stem's draught"""
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    R = capr(p, s); z = (p[2] - s.zc) / s.b
    r2 = (p[0] * p[0] + p[1] * p[1]) / (s.rs * s.rs)
    # the wake under the cap is as restless as the cap
    wake = 1.0 - wp.smoothstep(-0.6, 0.2, z)
    ca = e.cap * wp.lerp(1.0, CHURN, s.par) * s.V * s.gro * wp.lerp(wp.smoothstep(0.45, 0.9, R), 1.0, s.gro) * (1.0 - wp.smoothstep(0.9 + 0.3 * wake, e.edge + 0.3 * wake, R))
    st = e.stem * (1.0 + 0.7 * s.late + 0.9 * s.free + s.rough) * s.W * wp.exp(-r2 / 9.0) * (1.0 - wp.smoothstep(-1.1, -0.7, z)) * wp.smoothstep(0.0, 200.0, p[2]) * (1.0 - CALM * s.late * wp.smoothstep(-2.6, -1.4, z))
    if s.plug > 0.0: hd = (p[2] - s.zf) / (3.0 * s.rs); st *= 1.0 + RAGH * s.plug * wp.exp(-hd * hd)
    u = wp.vec3(0.0, 0.0, 0.0)
    if ca + st < 0.2:
        return u
    act = float(0.0)
    if s.par > 0.0:
        for t in range(2): act += e.w[t] * e.w[t] * tilev(e.tile, (c + at4(e.x, t, c)) * (4.5 / (64.0 * e.l[t])) + e.off[t] + wp.vec3(0.3, 0.6, 0.1))[0]
    act = wp.lerp(1.0, wp.lerp(UNE0, UNE1, wp.clamp(0.5 + ACT * act, 0.0, 1.0)), s.par)
    wide = 2.5 * s.rs / s.h                                  # the stem has no eddies wider than itself
    top = s.par * wp.smoothstep(0.2, 0.7, z) * (1.0 - wp.smoothstep(0.35, 1.2, r2)); act = wp.lerp(act, wp.max(act, 1.0), top); ca *= 1.0 + (TOPUP - 1.0) * top
    for m in range(5):
        for t in range(2):
            q = 2 * m + t; l = e.l[q]
            if l < 4.0: continue                             # smaller the grid does not hold
            g = ca * wp.lerp(1.0, 0.0 if m < 2 else SUB, s.own) + st * (wp.lerp(1.0, 0.0 if m < 2 else SUB, s.own) if STEM > 0.0 else 1.0) * wp.pow(e.big / wide, 0.3333) * (1.0 - wp.smoothstep(wide, 1.6 * wide, l))
            g *= wp.pow(l / e.big, SLOPE)
            if m >= 2: g = g * wp.lerp(1.0, act, ca / (ca + st))
            if s.par < 1.0 and g * s.dt < 0.05 * s.h: continue
            u += tilev(e.tile, (c + at4(e.x, q, c)) * (7.5 / (64.0 * l)) + e.off[q]) * (g * e.w[q])
    return u

@wp.func
def torn(c: wp.vec3, roll: float):
    return 1.0 - HOLL * roll * (1.0 - wp.smoothstep(-0.4, -0.05, c[2])) * (1.0 - wp.smoothstep(0.4, 0.75, wp.sqrt(c[0] * c[0] + c[1] * c[1])))

@wp.kernel
def ride(s: S, e: Ed, x: wp.array(dtype=wp.vec3), rel: wp.array(dtype=float), deep: wp.array(dtype=float), rot: wp.array(dtype=wp.quat), q: wp.array(dtype=float), at: wp.array(dtype=wp.vec3), rad: wp.array(dtype=float), many: float):
    """the hot parcels: they go round with the ring and are pushed by its eddies"""
    i = wp.tid(); q0 = q[i]
    c = x[i]; here = s.flat * wp.clamp(many - float(i), 0.0, 1.0); thin = wp.min(1.0, 1.33 * s.b / s.a)
    r2 = c[0] * c[0] + c[1] * c[1]
    wx = wp.lerp(1.0, wp.max(0.3, 1.0 - rel[i] * s.flat * deep[i]), ROOM * wp.lerp(s.turn, s.roll, EARLYR)); wz = wp.lerp(1.0, wp.max(0.3, (1.0 - rel[i] * deep[i]) * (1.0 - (1.0 - BOT) * (1.0 - wp.smoothstep(-0.15, 0.05, c[2])))), ROOM * wp.lerp(s.turn, s.roll, EARLYR)); gx = c[0] / wx; gy = c[1] / wx; gz = c[2] / wz; gl = wp.max(1.0, wp.sqrt(gx * gx + gy * gy + gz * gz)); gx /= gl; gy /= gl; gz /= gl
    u = s.om * wp.vec3(wx * gz * gx, wx * gz * gy, wz * (1.0 - 2.0 * (gx * gx + gy * gy) - gz * gz))
    R0 = wp.max(wp.length(c), 1.0e-3); r0 = wp.sqrt(r2)
    face = RIDE * (1.0 - s.roll) * wp.smoothstep(0.7, 1.0, R0 + rel[i]) * wp.smoothstep(0.15, 0.4, R0) * (1.0 - wp.smoothstep(0.0, 0.5, -c[2] / R0) * (1.0 - wp.smoothstep(0.35, 0.7, r0 / R0)))
    if r0 > 1.0e-3: u = wp.lerp(u, s.om * r0 * wp.vec3(c[0] / r0 * c[2] / R0, c[1] / r0 * c[2] / R0, -r0 / R0), face)
    w = stir(wp.vec3(c[0] * s.a / s.h + HX, c[1] * s.a / s.h + HX, (s.zc + c[2] * s.b) / s.h - 0.5), s, e)
    if POLE > 0.0:                                           # the stagnation point on top holds nothing for long: what comes up the axis tips over to its own side
        f0 = float(i) * 2.39996; u += s.om * POLE * wp.smoothstep(0.1, 0.5, c[2]) * (1.0 - wp.smoothstep(0.25, 0.6, r0)) * wp.vec3(wp.cos(f0), wp.sin(f0), -0.3)
    # two parcels do not fill one place: each makes room at the ring's own rate
    for m in range(x.shape[0]):
        if m != i:
            d = c - x[m]; l = wp.length(wp.vec3(d[0], d[1], d[2] * thin)); need = APART * (LOOSE + (1.0 - LOOSE) * s.roll) * (rel[i] * here * wp.lerp(1.0, torn(c, s.tear), SHR) + rel[m] * wp.lerp(1.0, torn(x[m], s.tear), SHR) * s.flat * wp.clamp(many - float(m), 0.0, 1.0))
            if l < need and l > 1.0e-3: u += d / l * (need - l) * s.om * wp.lerp(1.0, PACK, s.roll)
    c = c + s.dt * (u + 0.6 * wp.vec3(w[0] / s.a, w[1] / s.a, w[2] / s.b))
    lz = 1.0 - rel[i] * deep[i]; lz *= wp.lerp(1.0, wp.lerp(1.0, BOT, 1.0 - wp.smoothstep(-0.15, 0.05, c[2])), s.tear); lx = 1.0 - rel[i] * s.flat * deep[i]; R = wp.length(wp.vec3(c[0] / lx, c[1] / lx, c[2] / lz))
    if R > 1.0: c -= c * (1.0 - 1.0 / R) * (1.0 - wp.exp(-s.dt * 5.0 * s.om))
    R = wp.length(c)
    x[i] = c
    r = wp.sqrt(r2)
    if r > 1.0e-3: rot[i] = wp.normalize(wp.mul(wp.quat_from_axis_angle(wp.vec3(-c[1] / r, c[0] / r, 0.0), 2.5 * s.om * r * s.dt), rot[i]))
    edge = wp.smoothstep(0.6, 0.95, R + 0.4 * rel[i])
    q[i] = q[i] + (1.0 - wp.exp(-s.dt * s.om * 2.0 * (1.0 - edge))) * (1.0 - q[i])
    q[i] = q[i] * wp.exp(-s.dt * s.om * e.cool * (1.0 + 0.6 * c[2]) * edge * (0.25 + s.roll))
    if VAR > 0.0: q[i] = q0
    at[i] = wp.vec3(c[0] * s.a, c[1] * s.a, s.zc + c[2] * s.b)
    # what comes in under the cap is thin there, torn by the inflow: the hem hangs about a hollow and nothing holds the lumps from going round
    rad[i] = rel[i] * s.a * here * torn(c, s.tear)

L6 = wp.types.vector(length=6, dtype=wp.float32)
@wp.struct
class Sk:
    nz: wp.array3d(dtype=float); x: wp.array4d(dtype=wp.vec3); off: wp.array(dtype=wp.vec3); far: wp.array4d(dtype=wp.vec3); hf: float; of: wp.vec3; lean: wp.vec4; w: L6; h0: L6; l: L6; amp: float

@wp.func
def at3(f: wp.array3d(dtype=wp.vec4), i: int, j: int, k: int):
    return f[wp.clamp(i, 0, NX - 1), wp.clamp(j, 0, NX - 1), wp.clamp(k, 0, NZ - 1)]

@wp.kernel
def stirs(on: wp.array(dtype=wp.vec3i), s: S, e: Ed, o: wp.array3d(dtype=wp.vec3)):
    b, a = wp.tid(); i = on[b][0] * 4 + a / 16; j = on[b][1] * 4 + (a / 4) % 4; k = on[b][2] * 4 + a % 4
    o[i, j, k] = stir(wp.vec3(float(2 * i) + 0.5, float(2 * j) + 0.5, float(2 * k) + 0.5), s, e)

@wp.kernel
def paths(U: V3, on: wp.array(dtype=wp.vec3i), s: S, D: wp.array(dtype=float), Dz: wp.array(dtype=float), Dt: wp.array(dtype=float), e: Ed, sk: Sk, m: wp.array3d(dtype=wp.vec4), cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), hgt: wp.array3d(dtype=wp.vec2), ue: wp.array3d(dtype=wp.vec3), o: wp.array3d(dtype=wp.vec3)):
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k))
    u = stir(c, s, e) if s.par >= 1.0 and not (REST > 1 and s.own >= 1.0) else form.sampv(ue, (c - wp.vec3(0.5, 0.5, 0.5)) * 0.5); cr = float(1.0); own = float(0.0); fi = float(0.0); hi = float(1.0); to = wp.vec3(0.0, 0.0, 0.0); ol = float(0.0); st = float(0.0); ow2 = float(0.0)
    if sk.amp > 0.0:
        gx = at3(m, i - 3, j, k)[0] - at3(m, i + 3, j, k)[0]; gy = at3(m, i, j - 3, k)[0] - at3(m, i, j + 3, k)[0]; gz = at3(m, i, j, k - 3)[0] - at3(m, i, j, k + 3)[0]
        n = wp.vec3(gx, gy, gz); q = wp.length(n)
        if q > 0.05:
            f = float(0.0); cr = 1.0
            for a1 in range(3):
                b1 = float(0.0)
                for t in range(2):
                    y = 2 * a1 + t; x = (c + at4(sk.x, y, c)) * (sk.h0[y] * 0.188 / sk.l[y]) + sk.off[y]
                    b1 += sk.w[y] * sk.w[y] * tile(sk.nz, x)
                    if a1 == 2: fi += sk.w[y] * sk.w[y] * (tile(sk.nz, x * 2.0 + wp.vec3(0.21, 0.63, 0.47)) + FINE4 * tile(sk.nz, x * 4.0 + wp.vec3(0.83, 0.29, 0.11)) - (1.0 + FINE4) * MEAN)
                    if a1 == 0: ow2 += sk.w[y] * sk.w[y] * tile(sk.nz, x * LUMP + wp.vec3(0.37, 0.11, 0.73))
                    if a1 == 0: own += sk.w[y] * sk.w[y] * tile(sk.nz, x * 0.5 + wp.vec3(0.37, 0.11, 0.73))
                ww = wp.max(0.2, sk.w[2 * a1] * sk.w[2 * a1] + sk.w[2 * a1 + 1] * sk.w[2 * a1 + 1]); hi = wp.min(hi, b1 / ww + 0.07 * float(a1)); lm = sk.l[2 * a1]
                if a1 == 0: ol = own / ww; to = wp.vec3((c[0] - HX) * s.h / s.a, (c[1] - HX) * s.h / s.a, ((c[2] + 0.5) * s.h - s.zc) / s.b); to /= wp.max(wp.length(to), 0.2)
                if a1 == 0: st = wp.lerp(ow2 / ww, tile(sk.nz, (c + at4(sk.far, 0, c)) * sk.hf + sk.of) - sk.lean[0] - sk.lean[1] * to[0] - sk.lean[2] * to[1] - sk.lean[3] * to[2], LMIX)
                if a1 == 2: hi += FINE * fi / ww
                f += wp.sqrt(9.81 * lm) * (b1 - MEAN); cr = wp.min(cr, b1 + 0.07 * float(a1))
            u += n / q * wp.smoothstep(0.05, 0.5, q) * sk.amp * wp.lerp(1.0, wp.lerp(UNE0, UNE1, wp.clamp(0.5 + 2.5 * (ol - MEAN), 0.0, 1.0)) * wp.smoothstep(-0.3, 0.4, ((c[2] + 0.5) * s.h - s.zc) / s.b), s.par) * (f if f > 0.0 else SINK * f)
    hgt[i, j, k] = wp.vec2(hi, wp.clamp(0.5 + LGAIN * (st - MEAN), 0.0, 1.0) if own > 0.0 else 0.5); cell[i, j, k] = cr; lab[i, j, k] = wp.clamp(0.5 + 2.5 * (own - MEAN), 0.0, 1.0) if own > 0.0 else 0.5
    o[i, j, k] = s.dt * main_air(U, c, s, D, Dz, Dt, u)

@wp.func
def tap4(f: wp.array3d(dtype=wp.vec4), c: wp.vec3):
    c = wp.vec3(c[0], c[1], wp.max(c[2], 0.0))
    a = int(wp.floor(c[0])); b = int(wp.floor(c[1])); d = int(wp.floor(c[2]))
    if a < 0 or b < 0 or a + 1 >= f.shape[0] or b + 1 >= f.shape[1] or d + 1 >= f.shape[2]:
        return wp.vec4(0.0, 0.0, 0.0, 0.0)
    x = c[0] - float(a); y = c[1] - float(b); z = c[2] - float(d)
    return ((f[a, b, d] * (1.0 - z) + f[a, b, d + 1] * z) * (1.0 - y) + (f[a, b + 1, d] * (1.0 - z) + f[a, b + 1, d + 1] * z) * y) * (1.0 - x) + (
        (f[a + 1, b, d] * (1.0 - z) + f[a + 1, b, d + 1] * z) * (1.0 - y) + (f[a + 1, b + 1, d] * (1.0 - z) + f[a + 1, b + 1, d + 1] * z) * y) * x

@wp.kernel
def carry(on: wp.array(dtype=wp.vec3i), v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=wp.vec4), sign: float, dst: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k))
    dst[i, j, k] = tap4(src, c - sign * form.sampv(v, c - 0.5 * sign * v[i, j, k]))

@wp.kernel
def settle(on: wp.array(dtype=wp.vec3i), s: S, e: Ed, P: wp.array3d(dtype=float), Q: wp.array3d(dtype=float), cell: wp.array3d(dtype=float), lab: wp.array3d(dtype=float), hgt: wp.array3d(dtype=wp.vec2), nz: wp.array3d(dtype=float), v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=wp.vec4), fwd: wp.array3d(dtype=wp.vec4), back: wp.array3d(dtype=wp.vec4), dst: wp.array3d(dtype=wp.vec4), top: wp.array3d(dtype=float)):
    """MacCormack held by what stood about the place it came from; then the sources and losses. Channels: gas, heat x gas, -, dust"""
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8
    c = wp.vec3(float(i), float(j), float(k)); f = fwd[i, j, k]; q = f
    o = c - form.sampv(v, c - 0.5 * v[i, j, k]); o = wp.vec3(o[0], o[1], wp.max(o[2], 0.0))
    x = int(wp.floor(o[0])); y = int(wp.floor(o[1])); z = int(wp.floor(o[2]))
    if x >= 0 and y >= 0 and x + 1 < src.shape[0] and y + 1 < src.shape[1] and z + 1 < src.shape[2]:
        lo = src[x, y, z]; hi = lo
        for m in range(1, 8):
            t = src[x + (m & 1), y + ((m >> 1) & 1), z + (m >> 2)]; lo = wp.min(lo, t); hi = wp.max(hi, t)
        q = wp.min(wp.max(f + 0.5 * (src[i, j, k] - back[i, j, k]), lo), hi)
        # thin smoke is mixed by what is smaller than a cell: there the soft first step stands, so it fades and does not crumble
        w = wp.smoothstep(0.0, 0.12, f[0]); q0 = f[0] + w * (q[0] - f[0]); ra = f[1] / wp.max(f[0], 1.0e-4); ra = wp.lerp(ra, wp.clamp(q[1] / wp.max(q[0], 0.05), 0.0, 1.0), wp.smoothstep(0.2, 0.6, f[0])); q = wp.vec4(q0, ra * q0, f[2] / wp.max(f[0], 1.0e-4) * q0, f[3] + wp.smoothstep(0.1, 0.6, f[3]) * (q[3] - f[3]))
    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    R = capr(p, s); zn = (p[2] - s.zc) / s.b
    if s.mixc + s.mixs > 0.0:
        mk = wp.lerp(s.mixs, s.mixc, wp.smoothstep(-1.2, -0.7, zn)); q += mk * (at3(src, i - 1, j, k) + at3(src, i + 1, j, k) + at3(src, i, j - 1, k) + at3(src, i, j + 1, k) + at3(src, i, j, wp.max(0, k - 1)) + at3(src, i, j, k + 1) - 6.0 * src[i, j, k]); q = wp.vec4(wp.max(0.0, q[0]), wp.max(0.0, q[1]), wp.max(0.0, q[2]), wp.max(0.0, q[3]))
    g = q[0]; ht = q[1]; du = q[3]; wet = wp.clamp(q[2] / wp.max(q[0], 1.0e-3), 0.0, 1.0)
    low0 = s.skirt * (1.0 - wp.smoothstep(-1.0, -0.8, zn)) * (1.0 - 0.25 * s.gone)
    # the ring's heart is fed by what the cloud has not mixed yet
    if e.lumps > 0.0:
        w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * wp.smoothstep(0.6, 1.0, P[i, j, k]); front = wp.max(1.0 - wp.smoothstep(0.0, 0.05, R - s.front - FRL * (Q[i, j, k] / wp.max(P[i, j, k], 0.01) - 0.5)), wp.smoothstep(0.9, 1.0, s.par)); w *= front * wp.smoothstep(0.0, 0.05, s.par)
        own = ht / wp.max(g, 1.0e-3); g += w * (1.0 - g); ht = wp.lerp(own, Q[i, j, k] / wp.max(P[i, j, k], 0.01), w * HOT * s.parh / wp.max(s.par, 1.0e-6)) * g
        g0 = wp.exp(-s.dt * e.lumps * s.om * s.par * (0.1 + 0.9 * s.lob) * FURROW * (1.0 - wp.smoothstep(0.0, 0.4, P[i, j, k])) * wp.smoothstep(0.5, 0.8, R) * (1.0 - low0)); g *= g0; ht *= g0
        if s.par < 1.0:
            # how far out the smoke stands: hills and hollows that ride with the gas, 1.5 and .36 of the ball's radius
            hill = HILL * (0.55 * lab[i, j, k] + 0.45 * wp.clamp(0.5 + 1.6 * (cell[i, j, k] - MEAN), 0.0, 1.0)); own = ht / wp.max(g, 1.0e-3); w = (1.0 - wp.exp(-s.dt * e.lumps * s.om)) * (1.0 - wp.smoothstep(0.3 + hill, 0.45 + hill, R)) * (1.0 - s.par); g += w * (1.0 - g)
            g *= wp.exp(-s.dt * s.keep * s.om * (1.0 - s.par) * (CREASE * (1.0 - wp.smoothstep(0.2, 0.4, cell[i, j, k])) * wp.smoothstep(0.75, 0.95, R) + 10.0 * wp.smoothstep(0.72 + hill, 0.86 + hill, R) * (1.0 - front * wp.smoothstep(0.3, 0.8, P[i, j, k]))) * (1.0 - low0)); ht = own * g
    else:
        w = (1.0 - wp.exp(-s.dt * e.feed * s.om)) * (1.0 - wp.smoothstep(0.45, 0.7, R))
        g += w * (1.0 - g); ht += w * (1.0 - ht)
    low = s.skirt * (1.0 - wp.smoothstep(-0.7, -0.4, zn))
    g0 = wp.exp(-s.dt * s.om * e.out * wp.smoothstep(1.1, 1.5, R) * wp.lerp(1.0, LOOSEK * s.gone, low)); g *= g0; ht *= g0
    if s.gone > 0.0 and low > 0.0 and g > 0.0:
        rr = wp.sqrt(p[0] * p[0] + p[1] * p[1]); yb = wp.vec3(p[0], p[1], p[2] - s.zc) / R_
        g0 = wp.max(0.0, g - s.dt * s.keep * s.sec * 4.5 * RAGS * s.gone * low * wp.smoothstep(1.0, 1.25, R) * (0.4 + 0.6 * wp.smoothstep(0.8, 1.8, rr / s.rs)) * wp.max(0.0, 3.0 * (0.6 * tile(nz, yb / 2.0) + 0.4 * tile(nz, yb / 0.8) - 0.3))) / g; g *= g0; ht *= g0
    push = float(0.0)
    if s.bell > 0.0 and p[2] < s.zbell + 0.5 * s.b:
        rr = wp.sqrt(p[0] * p[0] + p[1] * p[1]); yb = wp.vec3(p[0], p[1], p[2] - s.zbell) / s.a
        rag = 0.9 * (tile(nz, yb / 2.2 + wp.vec3(0.3, 0.1, 0.7)) - 0.4) + 0.6 * (tile(nz, yb / 0.9 + wp.vec3(0.6, 0.2, 0.1)) - 0.4)
        uu = (s.zbell - p[2]) / (BLOW * s.b) - 0.35 * rag
        rb = s.a * (0.40 + 0.42 * wp.sin(3.1416 * wp.clamp(0.05 + 0.95 * uu, 0.0, 1.0)) + 0.35 * rag) * wp.sqrt(wp.clamp((1.12 - uu) / 0.3, 0.0, 1.0))
        inn = wp.clamp((rb - rr) / (0.06 * s.a), 0.0, 1.0) * wp.smoothstep(0.0, 0.08, uu)
        w = (1.0 - wp.exp(-s.dt * 18.0 * s.sec * s.bell)) * inn
        push = s.bell * wp.smoothstep(1.0, 1.5, rr / s.rs) * (1.0 - wp.smoothstep(1.2, 1.5, rr / s.a)) * wp.smoothstep(0.0, 0.1, uu); du *= wp.exp(-s.dt * 6.0 * push)
        g += w * (1.0 - g); ht += w * (wp.max(ht, BHOT * g) - ht)
        g0 = wp.exp(-s.dt * 9.0 * s.sec * push * (1.0 - inn) * wp.smoothstep(1.02, 1.1, R)); g *= g0; ht *= g0
    if s.own * s.free > 0.0 and DRY > 0.0 and zn < 0.0:
        yb = p / (0.8 * s.b); g0 = wp.exp(-s.dt * s.own * s.free / wp.max(DRY, 0.01) * (1.0 - wp.smoothstep(-1.15 + BASE, -0.75 + BASE, zn + 1.2 * (tile(nz, yb) - 0.4)))); g *= g0; ht *= g0
    if s.own > 0.0 and SK > 0.0: g0 = wp.exp(-s.dt * s.own * SK * s.sw * (1.0 - wp.smoothstep(1.2, 1.8, capr(p, s))) * wp.smoothstep(-1.5, -0.7, zn) * (1.0 - wp.smoothstep(-1.1, -0.5, zn))); g *= g0; ht *= g0
    if s.own > 0.0: q0 = wp.exp(-s.dt * s.kd * s.own * (1.0 - wp.smoothstep(1.2, 1.8, capr(p, s))) * wp.smoothstep(-1.5, -0.7, zn)); ht *= wp.min(q0, 1.0 / wp.max(g, 0.01)); g = wp.min(1.0, g * q0); du = wp.min(wp.max(du, 1.0), du * q0)
    du *= wp.exp(-s.dt * (s.keep if STEM > 0.0 else 1.0) * RIM * s.W / (6.0 * s.rs) * wp.smoothstep(1.2, 3.0, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))
    if s.free > 0.0: du *= wp.exp(-s.dt * RIMC * s.free * s.roll * wp.smoothstep(-2.4, -1.5, zn) * (1.0 - wp.smoothstep(0.2, 0.6, g)) * wp.smoothstep(1.2, 2.2, wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))
    du *= wp.exp(-s.dt * s.fade * wp.smoothstep(100.0, 500.0, p[2]))
    hot0 = ht / wp.max(g, 1.0e-3)
    # fresh air cools it from the top and the outside; drops dry up where little is left of them
    ht *= wp.exp(-s.dt * s.om * e.cool * wp.smoothstep(0.5, 0.95, R) * (1.0 + 0.6 * zn) * s.roll * s.parh)
    ht *= wp.exp(-s.dt * s.om * 5.714286 * e.cool * s.parh * s.roll * s.roll * wp.smoothstep(1.0, 1.2, R))
    if ht > 0.01:
        bare = (9.0 - at3(src, i, j, k + (8 if zn > 0.0 else -8))[0] - at3(src, i, j + (8 if p[1] > 0.0 else -8), k)[0] - at3(src, i + (8 if p[0] > 0.0 else -8), j, k)[0] - at3(src, i - 4, j, k)[0] - at3(src, i + 4, j, k)[0] - at3(src, i, j - 4, k)[0] - at3(src, i, j + 4, k)[0] - at3(src, i, j, k - 4)[0] - at3(src, i, j, k + 4)[0]) / 6.0
        own = wp.lerp(hgt[i, j, k][1], Q[i, j, k] / wp.max(P[i, j, k], 0.01), s.parh * wp.smoothstep(0.0, LUMPP, P[i, j, k])); lump = wp.max(1.0 - s.parh, wp.smoothstep(0.1, 0.5, P[i, j, k])); bell = (1.0 - wp.smoothstep(-1.1, -0.9, zn)) * (1.0 - wp.smoothstep(0.4, 1.0, s.age))
        late = LASTS * (wp.clamp(own, 0.0, 1.0) - 0.5) + DEEPR * (1.0 - wp.smoothstep(-0.6, 0.3, zn)); have = (1.0 - wp.smoothstep(LA0 + late, LA1 + late, s.q)) * wp.exp(-wp.pow(s.age / (LIFE * wp.exp(VAR * (own - 0.5))), LATE)); out = 1.0 - wp.smoothstep(0.2, 0.4, have)   # a lump whose store is spent goes out whole and soon
        # the skin is as hot as its billow stands high: what has just come up glows pale, what slides down the flank has shone its heat away, the crease is soot. No step between them.
        # the level under which it is soot rises as the lump's store is spent, so the last light is the highest crests of the fullest lumps
        cut = wp.lerp(CHI, CLO, wp.smoothstep(HV0, HV1, have)) - BLIND * s.blind; q1 = ht / wp.max(g, 1.0e-3)
        big = s.parh * (1.0 - wp.smoothstep(0.1, 0.6, P[i, j, k])) * wp.smoothstep(0.6, 0.8, R) * (1.0 - wp.smoothstep(1.0, 1.1, R))
        open = wp.smoothstep(0.0, 0.15, bare); hh = wp.lerp(hgt[i, j, k][0], 0.5 + CALMH * (hgt[i, j, k][0] - 0.5), 1.0 - wp.smoothstep(0.75, 1.15, s.q)); sp = SPAN * wp.lerp(SOFTA, SOFTB, wp.clamp(own, 0.0, 1.0)); due = wp.lerp(COLDEST, 1.0, wp.clamp((hh + 0.15 * bell - cut) / sp + 0.5 * (1.0 - SPAN / sp), 0.0, 1.0)) * (HMIN + (1.0 - HMIN) * have) * wp.lerp(1.0, BHOT, bell) * (1.0 - out) * (1.0 - big)
        if due < q1: q1 += (1.0 - wp.exp(-s.dt * RATE * s.cold * open)) * (due - q1)
        else: q1 += (1.0 - wp.exp(-s.dt * RATE * s.fresh * lump * (1.0 - DULL * s.roll))) * (due - q1)
        q1 *= wp.exp(-s.dt * s.cold * (DEAD * open + (out + big) * (wp.lerp(KEEPIN, 0.3, wp.smoothstep(LA0 + late, LA1 + late, s.q)) + 0.7 * open)))
        q1 = wp.max(q1, wp.min(hot0, EMB * (1.0 - COOLED * wp.smoothstep(2.1, 3.5, s.q)) * wp.smoothstep(EM0, EM1, own) * (1.0 - wp.smoothstep(LA0 + late, LA1 + late, s.q)) * (1.0 - wp.smoothstep(EZ - 0.5 + EZL * (s.par - s.parh), EZ + EZL * (s.par - s.parh), zn)) * (1.0 - wp.smoothstep(EF0, EF1, bare))))
        ht = q1 * g
    # water condenses where the cold gas has climbed above its level, a patch here and a patch there
    lev = float(1.0e9)
    if p[2] > s.lc - 1.7 * R_: lev = s.lc + R_ * (2.18 * (0.5 - tile(nz, p / (6.8 * R_))) + 1.21 * (0.5 - tile(nz, p / (2.4 * R_))))
    wet = 1.0 - (1.0 - wet) * wp.exp(-s.dt / s.wet * wp.smoothstep(0.0, 1.21 * R_, p[2] - lev) * (1.0 - wp.smoothstep(0.1, 0.35, ht / wp.max(g, 1.0e-3))))
    if s.free > 0.0 and s.par > 0.0:
        ow = Q[i, j, k] / wp.max(P[i, j, k], 0.01)
        wet = 1.0 - (1.0 - wet) * wp.exp(-s.dt * WMIX * s.free * s.parh * s.om * (0.15 + 1.85 * ow * ow) * wp.smoothstep(0.5, 0.95, R) * (0.4 + 0.6 * wp.smoothstep(-0.7, 0.7, zn)) * (1.0 - wp.smoothstep(0.1, 0.35, ht / wp.max(g, 1.0e-3))))
    # a cloud of drops ends sharply: what is thinner than half dries, what is thicker is full; only in the cap
    g1 = g + s.dt * (s.om * CRISP * s.roll + s.edge0 + EDGE * (1.0 - s.flat) * s.roll) * s.keep * (1.0 - s.soft / (1.0 - KEEPS)) * 4.0 * g * (1.0 - g) * (g - 0.4 - 0.04 * s.edge0) * (1.0 - wp.smoothstep(1.2, 1.5, R)); g1 = wp.clamp(g1, 0.0, 1.0); ht *= g1 / wp.max(g, 1.0e-4); g = g1
    dry = wp.exp(-s.dt * e.crisp * (1.0 - wp.smoothstep(0.0, 0.2, g)))
    g *= dry; ht *= dry
    # dust: the air that the draught takes from near the ground is full of it; in the cap it is mixed away
    du *= wp.exp(-s.dt * (e.crisp * (1.0 - wp.smoothstep(0.0, 0.2, du)) + s.om * (1.5 * (1.0 - wp.smoothstep(0.65, 0.95, R)) * (1.0 - (0.97 - 0.12 * wp.smoothstep(-0.5, 0.8, zn) * s.late) * s.dirty) + 3.0 * (1.0 - s.roll) * (1.0 - wp.smoothstep(0.9, 1.05, R)))))
    if s.dirty > 0.0 and e.lumps > 0.0:
        own = wp.smoothstep(0.35, 0.8, Q[i, j, k] / wp.max(P[i, j, k], 0.01)) * (0.55 + 0.45 * (1.0 - wp.smoothstep(-0.5, 0.7, zn)))      # low ones carry more
        w = (1.0 - wp.exp(-s.dt * s.keep * 1.5 * s.om * (1.0 - 0.7 * s.late))) * wp.smoothstep(0.5, 1.0, P[i, j, k]) * wp.smoothstep(0.5, 1.0, s.roll) * (1.0 - EAT * s.late * (1.0 - wp.smoothstep(0.1, 0.5, g)))
        du += w * (s.dirty * own * g - du)
        # round the cap only what rides in its vapour stays; the stem goes on beneath
        du *= wp.exp(-s.dt * s.keep * 6.0 * CLEAN * s.om * s.roll * (1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(0.1, 0.5, zn))
        du *= wp.exp(-s.dt * s.keep * 6.0 * STRIP * s.om * s.roll * (1.0 - wp.smoothstep(0.35, 0.85, g)) * wp.smoothstep(-1.25 + NECK * s.late, -0.95 + NECK * s.late, zn) * (1.0 - wp.exp(-(p[0] * p[0] + p[1] * p[1]) / ((3.0 + 4.0 * s.late) * s.rs * s.rs))))
    u = p / (5.0 * s.rs) + wp.vec3(0.0, 0.0, -e.clock)
    deep = float(0.0)
    if p[2] < 2.2 * e.zs + 2.0 * s.h:
            deep = e.zs * 2.2 * (0.6 * tile(nz, u) + 0.4 * tile(nz, u * 2.3)) * (1.0 - wp.smoothstep(1.5 * wp.lerp(1.0, NAR, s.free), 3.0 * wp.lerp(1.0, NAR, s.free), wp.sqrt(p[0] * p[0] + p[1] * p[1]) / s.rs))
    du = wp.max(du, (1.0 - push) * wp.smoothstep(0.0, s.h, deep) * wp.clamp((deep - p[2]) / (2.0 * s.h) + 0.5, 0.0, 1.0))
    if s.fall > 0.0: du *= wp.exp(-s.dt * s.fall * (1.0 - wp.smoothstep(-1.1, -0.7, zn)) * wp.max(0.1, 1.0 + 5.0 * (0.65 * tile(nz, p / (7.0 * s.rs)) + 0.35 * tile(nz, p / (2.3 * s.rs)) - 0.4)))
    if s.holes > 0.0:
        yb = wp.vec3(p[0] / s.a, p[1] / s.a, (p[2] - s.zc) / s.a); g0 = wp.exp(-s.dt * s.holes * wp.max(0.0, 1.0 + 9.0 * (0.4 - 0.6 * tile(nz, yb / 1.9 + wp.vec3(0.2, 0.7, 0.4)) - 0.4 * tile(nz, yb / 0.7 + wp.vec3(0.5, 0.1, 0.8))))); g *= g0; ht *= g0
    if g < 0.003: g = 0.0
    if du < 0.003: du = 0.0
    dst[i, j, k] = wp.vec4(g, wp.min(ht, g), wet * g, du)
    if g + du > 0.0:
        for m in range(8):
            top[wp.clamp(i - 5 + 10 * (m & 1), 0, NX - 1) / 8, wp.clamp(j - 5 + 10 * ((m >> 1) & 1), 0, NX - 1) / 8, wp.clamp(k - 5 + 10 * (m >> 2), 0, NZ - 1) / 8] = 1.0
        top[on[b][0], on[b][1], on[b][2]] = 1.0

@wp.kernel
def between(on: wp.array(dtype=wp.vec3i), v: wp.array3d(dtype=wp.vec3), A: wp.array3d(dtype=wp.vec4), C: wp.array3d(dtype=wp.vec4), f: float, o: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid(); i = on[b][0] * B + a / 64; j = on[b][1] * B + (a / 8) % 8; k = on[b][2] * B + a % 8; c = wp.vec3(float(i), float(j), float(k)); u = v[i, j, k]
    o[i, j, k] = tap4(A, c - f * form.sampv(v, c - 0.5 * f * u)) * (1.0 - f) + tap4(C, c + (1.0 - f) * form.sampv(v, c + 0.5 * (1.0 - f) * u)) * f

@wp.kernel
def wipe(on: wp.array(dtype=wp.vec3i), f: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid()
    f[on[b][0] * B + a / 64, on[b][1] * B + (a / 8) % 8, on[b][2] * B + a % 8] = wp.vec4(0.0, 0.0, 0.0, 0.0)

@wp.kernel
def find(t: wp.array3d(dtype=float), src: wp.array(dtype=wp.vec3i), zs: int, rs: float, n: wp.array(dtype=int)):
    """blocks with smoke and their neighbours"""
    i, j, k = wp.tid()
    y = float(0.0)
    y = t[i, j, k]
    if k <= zs:
        x = float(i) * 8.0 + 3.5 - HX; z = float(j) * 8.0 + 3.5 - HX
        if x * x + z * z < rs * rs: y = 1.0
    if y > 0.0:
        src[wp.atomic_add(n, 0, 1)] = wp.vec3i(i, j, k)

@wp.kernel
def first(s: S, nz: wp.array3d(dtype=float), dst: wp.array3d(dtype=wp.vec4), t: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    u = p / (1.4 * s.a)
    R = capr(p, s) * (1.0 + 0.12 * (0.6 * tile(nz, u) + 0.4 * tile(nz, u * 2.3) - 0.4))
    g = wp.clamp((1.0 - R) * s.a / (2.0 * s.h), 0.0, 1.0)
    dst[i, j, k] = wp.vec4(g, g, 0.0, 0.0)
    if g > 0.0:
        for m in range(8): t[wp.clamp(i - 5 + 10 * (m & 1), 0, NX - 1) / 8, wp.clamp(j - 5 + 10 * ((m >> 1) & 1), 0, NX - 1) / 8, wp.clamp(k - 5 + 10 * (m >> 2), 0, NZ - 1) / 8] = 1.0

@wp.func
def burn(q: float):
    return q

@wp.func
def shut(m: wp.array3d(dtype=wp.vec4), i: int, j: int, k: int, dim: float):
    if dim <= 0.0 or m[i, j, k][1] < 0.02: return 1.0
    o = float(0.0)
    for n in range(2):
        d = 4 + 5 * n
        o += wp.min(1.0, at3(m, i - d, j, k)[0]) + wp.min(1.0, at3(m, i + d, j, k)[0]) + wp.min(1.0, at3(m, i, j - d, k)[0]) + wp.min(1.0, at3(m, i, j + d, k)[0]) + wp.min(1.0, at3(m, i, j, k - d)[0]) + wp.min(1.0, at3(m, i, j, k + d)[0])
    return 1.0 - dim * wp.smoothstep(DLO, DHI, o / 12.0)

@wp.kernel
def fields(s: S, m: wp.array3d(dtype=wp.vec4), E: wp.array3d(dtype=float), kg: float, kd: float, og: wp.array3d(dtype=float), od: wp.array3d(dtype=float), v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), inc: wp.array3d(dtype=float), T0: float, wt: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = m[i, j, k]; d = q[3]; inc[i, j, k] = wp.min(1.0, q[0]); wt[i, j, k] = wp.clamp(q[2] / wp.max(q[0], 0.02), 0.0, 1.0)
    og[i, j, k] = kg * q[0] * wp.lerp(wp.lerp(SOOT, 1.0, s.roll), 0.7, wp.smoothstep(1300.0, 2000.0, 288.0 + (T0 - 288.0) * burn(wp.min(1.0, q[1] / wp.max(q[0], 0.02)))))
    od[i, j, k] = kd * d * (1.0 - 0.7 * q[0] * (1.0 - 0.8 * s.dirty))
    v[i, j, k] = s.h * (og[i, j, k] + 113.0 * od[i, j, k])
    sg = 2.0 * q; sg += at3(m, i - 1, j, k); sg += at3(m, i + 1, j, k); sg += at3(m, i, j - 1, k); sg += at3(m, i, j + 1, k); sg += at3(m, i, j, k - 1); sg += at3(m, i, j, k + 1); th[i, j, k] = burn(wp.min(1.0, sg[1] / wp.max(sg[0], 0.02)) * shut(m, i, j, k, s.dim)) * wp.lerp(1.0, wp.smoothstep(0.0, 0.6, q[0]), s.roll)

@wp.func
def glow(T: float):
    """a black body's light over that of a white wall at noon (sun 5800 K, 46 000 times a white wall), at 610, 550, 465 nm"""
    T1 = wp.max(T, 300.0)
    a = 46000.0 * (wp.exp(23587.0 / 5800.0) - 1.0) / (wp.exp(23587.0 / T1) - 1.0)
    b = 46000.0 * (wp.exp(26160.0 / 5800.0) - 1.0) / (wp.exp(26160.0 / T1) - 1.0)
    c = 46000.0 * (wp.exp(30942.0 / 5800.0) - 1.0) / (wp.exp(30942.0 / T1) - 1.0)
    return wp.vec3(a, b, c)

@wp.func
def tone(g: wp.vec3, kt: float):
    Y = wp.max(g[0], wp.max(g[1], g[2]))
    if Y < 1.0e-5: return wp.vec3(0.0, 0.0, 0.0)
    k = kt * wp.pow(Y, GAMMA - 1.0)
    return wp.vec3(1.0 - wp.exp(-k * g[0]), 1.0 - wp.exp(-k * g[1]), 1.0 - wp.exp(-k * g[2]))

@wp.kernel
def lamps(m: wp.array3d(dtype=wp.vec4), T0: float, kt: float, o: wp.array3d(dtype=float), w: wp.array3d(dtype=float)):
    """a block of four cells: how bright its gas is (0 to 1 after the tone curve), and what part of light gets through it"""
    i, j, k = wp.tid(); y = float(0.0); t = float(0.0)
    for a in range(8):
        f = at3(m, 4 * i + 1 + 2 * (a & 1), 4 * j + 1 + 2 * ((a >> 1) & 1), 4 * k + 1 + 2 * (a >> 2))
        if f[1] > 0.02: y += tone(glow(288.0 + (T0 - 288.0) * burn(wp.min(1.0, f[1] / f[0]))), kt)[0] * f[0]
        t += f[0] + 0.5 * f[3]
    o[i, j, k] = y / 8.0; w[i, j, k] = wp.exp(-AIR - GAS * t / 8.0)

@wp.kernel
def seep(y: wp.array3d(dtype=float), w: wp.array3d(dtype=float), f: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    """light goes on from block to block: half of what the brightest neighbour has, half of their mean"""
    i, j, k = wp.tid(); I = f.shape[0] - 1; J = f.shape[1] - 1; K = f.shape[2] - 1
    a = f[wp.max(i - 1, 0), j, k]; b = f[wp.min(i + 1, I), j, k]; c = f[i, wp.max(j - 1, 0), k]; d = f[i, wp.min(j + 1, J), k]; e = f[i, j, wp.max(k - 1, 0)]; g = f[i, j, wp.min(k + 1, K)]
    o[i, j, k] = wp.max(y[i, j, k], w[i, j, k] * (0.5 * wp.max(wp.max(wp.max(a, b), wp.max(c, d)), wp.max(e, g)) + (a + b + c + d + e + g) / 12.0))

@wp.kernel
def spread(f: wp.array3d(dtype=float), n: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); y = float(0.0)
    for a in range(-1, 2):
        for b in range(-1, 2):
            for c in range(-1, 2):
                y += f[wp.clamp(i + a * n, 0, f.shape[0] - 1), wp.clamp(j + b * n, 0, f.shape[1] - 1), wp.clamp(k + c * n, 0, f.shape[2] - 1)]
    o[i, j, k] = y / 27.0

@wp.kernel
def view(wt: wp.array3d(dtype=float), fl: wp.array3d(dtype=float), s: S, v: wp.array3d(dtype=float), dust: wp.array3d(dtype=float), th: wp.array3d(dtype=float), soilg: wp.array3d(dtype=float), sun: wp.array3d(dtype=float), sky: wp.array3d(dtype=float), lit: wp.array3d(dtype=float), L: wp.vec3, T0: float, h: float, px: float, left: float, under: int,
         D: wp.array(dtype=float), F: wp.array3d(dtype=float), Fs: wp.array3d(dtype=float), Fk: wp.array3d(dtype=float), kf: float, img: wp.array2d(dtype=wp.vec3), hot: wp.array2d(dtype=wp.vec3)):
    """look.py's picture, with the gas's own glow, the cloud leaned by D, and the ground dust"""
    r, c = wp.tid()
    hi = img.shape[0]; X = left + (float(c) + 0.5) * px
    if r >= hi - under:
        d2 = (X - D[0]) * (X - D[0]) + s.zc * s.zc
        img[r, c] = wp.cw_mul(wp.vec3(0.42, 0.39, 0.33), wp.vec3(1.0, 1.0, 1.0) + L * (2.2 * s.a * s.a * s.zc / (d2 * wp.sqrt(d2))))
        return
    Z = (float(hi - under - r) - 0.5) * px
    z = Z / h - 0.5
    k0 = wp.clamp(int(z), 0, D.shape[0] - 2)
    f = wp.clamp(z - float(k0), 0.0, 1.0)
    x = (X - D[k0] * (1.0 - f) - D[k0 + 1] * f) / h + 0.5 * float(v.shape[0]) - 0.5
    T = float(1.0)
    col = wp.vec3(0.0, 0.0, 0.0); em = wp.vec3(0.0, 0.0, 0.0)
    low = Z < FTOP
    n = 2 * v.shape[1]
    if low: n = wp.max(n, int(2.0 * FW / h))
    for y in range(n):
        Y = (float(y) - 0.5 * float(n)) * 0.5 * h
        if low:
            w = wp.vec3(X / FH + FC, Y / FH + FC, wp.max(Z / FH - 0.5, 0.0))
            e = 0.5 * h * kf * look.tap(F, w)
            if e > 1.0e-5:
                a = 1.0 - wp.exp(-e)
                l = wp.vec3(1.0, 0.95, 0.85) * (0.85 * wp.exp(-look.tap(Fs, w)) + 0.25 * wp.exp(-0.12 * look.tap(Fs, w))) + wp.vec3(0.40, 0.47, 0.66) * (0.35 + 0.65 * wp.exp(-0.25 * look.tap(Fk, w)))
                qq = wp.vec3(X - D[0], Y, Z - s.zc)
                l = 0.72 * l + L * (s.a * s.a / wp.max(wp.dot(qq, qq), s.a * s.a) * (0.3 + 0.7 * wp.exp(-look.tap(Fk, w))))
                col += T * a * wp.cw_mul(l, wp.vec3(0.74, 0.66, 0.57))
                T *= 1.0 - a
        p = wp.vec3(x, Y / h + HX, wp.max(z, 0.0))
        e = 0.5 * look.tap(v, p)
        if e > 1.0e-5:
            a = 1.0 - wp.exp(-e)
            m = wp.clamp(0.5 * h * 113.0 * look.tap(dust, p) / e, 0.0, 1.0)
            mc = m * (1.0 - (1.0 - look.tap(soilg, p)) * (1.0 - wp.smoothstep(0.95, 1.2, capr(wp.vec3((p[0] - HX) * h, (p[1] - HX) * h, Z), s))) * wp.smoothstep(-0.9, -0.5, (Z - s.zc) / s.b))
            body = wp.lerp(wp.lerp(wp.vec3(0.20, 0.165, 0.15), wp.lerp(wp.vec3(0.62, 0.56, 0.50), wp.vec3(0.72, 0.69, 0.66), s.free), s.dry), wp.lerp(s.clean, wp.vec3(0.95, 0.93, 0.90), s.pale * wp.smoothstep(-0.6, 0.9, (Z - s.zc) / s.b)), wp.max(look.tap(wt, p), s.dry * wp.smoothstep(1.0, 4.0, (Z - s.lc) / R_) * (m - mc) / wp.max(m, 1.0e-3))) * (1.0 - mc) + wp.lerp(wp.vec3(0.74, 0.66, 0.57), wp.lerp(wp.vec3(0.34, 0.285, 0.24), wp.vec3(0.75, 0.625, 0.50), wp.max(s.dry, look.tap(wt, p))), s.dirty * look.tap(soilg, p)) * mc
            so = look.tap(sun, p); k = look.tap(sky, p)
            l = wp.vec3(1.0, 0.95, 0.85) * (0.85 * wp.lerp(1.0, SUNW, s.side) * wp.exp(-so) + wp.lerp(0.25, MANY, s.side) * (1.0 - 0.5 * m * s.dirty) * wp.exp(-0.12 * so)) + wp.vec3(0.40, 0.47, 0.66) * (wp.lerp(0.35 - 0.10 * s.dirty * s.drops, FILL, s.side) + 0.65 * wp.lerp(1.0, SKY, s.side) * wp.exp(-wp.lerp(0.25, SDEEP, s.side) * k))
            b = look.tap(th, p)
            g = tone(glow(288.0 + (T0 - 288.0) * b) * (1.0 - m * (1.0 - b)), s.tone)         # dust in hot gas is as hot as the gas
            full = wp.max(g[0], 0.0); fi = look.tap(fl, wp.vec3((p[0] - 1.5) / 4.0, (p[1] - 1.5) / 4.0, (p[2] - 1.5) / 4.0)); se = wp.pow(fi, SEE1) * wp.smoothstep(0.0, SEE0, fi); ember = wp.vec3(1.0, 0.16 + 0.42 * fi, 0.03 + 0.16 * fi * fi) * (SEEP * se * wp.lerp(1.0, PALE * wp.smoothstep(FO0, FO1, k), wp.smoothstep(1.7, 2.5, s.q)))
            col += T * a * (wp.cw_mul(0.72 * l + ember + L * ( look.tap(lit, p) + m * (1.0 - s.roll) * (1.0 - wp.smoothstep(0.9, 1.2, capr(wp.vec3((p[0] - HX) * h, (p[1] - HX) * h, Z), s)))), body) * (1.0 - full) * (1.0 - 0.9 * (1.0 - m) * wp.smoothstep(1200.0, 2000.0, 288.0 + (T0 - 288.0) * b)))   # hot gas holds no drops: it glows, daylight does not whiten it
            if full > 0.01: em += a * wp.smoothstep(0.05, 0.5, e / s.e0) * wp.cw_mul(glow(288.0 + (T0 - 288.0) * b) * (1.0 - m * (1.0 - b)), wp.vec3(T, wp.pow(T, RED1), wp.pow(T, RED2)))
            T *= 1.0 - a
        if T < 0.004:
            break
    q = wp.clamp(float(hi - r) / float(hi), 0.0, 1.0)
    Yw = wp.max(em[0], wp.max(em[1], em[2])); em = tone(wp.lerp(em, Yw * wp.lerp(wp.vec3(1.0, 0.96, 0.85), wp.vec3(1.0, 0.99, 0.96), s.blind), s.white * wp.smoothstep(WH0, WH1, tone(em, s.tone)[0])), s.tone)
    img[r, c] = em + col + (1.0 - s.bare) * T * (wp.vec3(0.80, 0.86, 0.88) * (1.0 - q) + wp.vec3(0.50, 0.66, 0.84) * q)
    hot[r, c] = em

@wp.kernel
def both(a: wp.array3d(dtype=float), part: float, o: wp.array3d(dtype=float)):
    # the sky lights from above and from the horizon: one depth that gives the mean of both
    i, j, k = wp.tid()
    o[i, j, k] = -4.0 * wp.log(wp.max(1.0e-6, (1.0 - part) * wp.exp(-0.25 * o[i, j, k]) + part * wp.exp(-0.25 * a[i, j, k])))

@wp.kernel
def skin(s: S, v: wp.array3d(dtype=float), th: wp.array3d(dtype=float), T0: float, o: wp.array(dtype=wp.vec4)):
    i, j, k = wp.tid()
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    # where a look from below and outside goes half deep into the gas
    R = capr(p, s)
    if R > 0.85 and R < 1.0 and p[2] < s.zc + 0.3 * s.b and v[i, j, k] > 0.2:
        g = glow(288.0 + (T0 - 288.0) * th[i, j, k])
        wp.atomic_add(o, 0, wp.vec4(g[0], g[1], g[2], 1.0))

@wp.kernel
def firelit(s: S, v: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    o[i, j, k] = 0.0
    if v[i, j, k] < 1.0e-4:
        return
    p = wp.vec3((float(i) - HX) * s.h, (float(j) - HX) * s.h, (float(k) + 0.5) * s.h)
    near = wp.smoothstep(1.0, 1.35, capr(p, s))     # the cap itself is the lamp, it is not lit by itself
    if near <= 0.0:
        return
    c = wp.vec3(0.0, 0.0, s.zc) - p
    d = wp.length(c)
    n = c / d
    t = float(0.0)
    q = p
    for m in range(24):
        q = q + n * s.h * 1.5
        if capr(q, s) < 1.0:
            break
        t += 1.5 * look.tap(v, wp.vec3(q[0] / s.h + HX, q[1] / s.h + HX, q[2] / s.h - 0.5))
    o[i, j, k] = near * s.a * s.a / (d * d) * (0.75 * wp.exp(-t) + 0.25 * wp.exp(-0.12 * t))

# ---------- dust that the wave lifts: carried in a low wide box of its own, metres from the burst ----------
FX = 256; FZ = 28; FH = 12.0; FC = (FX - 1) / 2; FTOP = FZ * FH; FW = FX * FH; FZ1 = FZ - 1.01; FR = FC * FH

def front(t):
    """how far the dust has run, how quick, how deep it is: chosen numbers; from a height the wave comes later and starts at the point below"""
    q = max(0., t - 1 - LAW.late); near = 380 * (1 - LAW.lift) + 120 * LAW.lift; far = 1020
    return near + (far - near) * (1 - math.exp(-q / 8)), (far - near) / 8 * math.exp(-q / 8) * (t > 1 + LAW.late or LAW.lift == 0), FDEEP * (.55 + .45 * (1 - math.exp(-t / 12))) * (1 - .55 * LAW.lift)

RIMF, RIMH = [float(os.environ.get(k, v)) for k, v in dict(RIMF=.04, RIMH=.04).items()]          # a second, at the rim; above the wedge
@wp.struct
class Ft:
    rf: float; uf: float; H: float; t: float; dt: float; wind: float; ph0: float; ph1: float; o0: wp.vec3; o1: wp.vec3; loss: float; bare: float; draw: float

@wp.func
def rim(x: float, y: float, r: float, f: Ft, nz: wp.array3d(dtype=float)):
    return f.rf * (0.80 + 0.45 * tile(nz, wp.vec3(0.31 * x / r + 0.4, 0.31 * y / r + 0.4, 0.37)))

@wp.kernel
def fpath(s: S, f: Ft, nz: wp.array3d(dtype=float), tl: wp.array3d(dtype=wp.vec3), D: wp.array(dtype=float), o: wp.array3d(dtype=wp.vec3)):
    i, j, k = wp.tid()
    p = wp.vec3((float(i) - FC) * FH, (float(j) - FC) * FH, (float(k) + 0.5) * FH)
    r = wp.max(wp.sqrt(p[0] * p[0] + p[1] * p[1]), 1.0); er = wp.vec3(p[0] / r, p[1] / r, 0.0)
    R = rim(p[0], p[1], r, f, nz); x = r / R
    ur = f.uf * (x if x < 1.0 else wp.exp(-6.0 * (x - 1.0))) * wp.exp(-p[2] * p[2] / (2.2 * f.H * f.H))
    # the head rolls over its own front like a wheel: a ring of swirl without sources
    Rv = 0.75 * f.H; rc = R - Rv; zc = 0.6 * f.H
    E = wp.exp(-((r - rc) * (r - rc) + (p[2] - zc) * (p[2] - zc)) / (Rv * Rv)); A = (0.9 * f.uf + 5.0 * wp.exp(-f.t / 40.0)) * Rv / 0.858
    ur += A * 2.0 * (p[2] - zc) / (Rv * Rv) * E
    uz = A * E * (1.0 / r - 2.0 * (r - rc) / (Rv * Rv)) + 9.0 * (tile(nz, wp.vec3(p[0], p[1], 0.0) / (260.0 * f.rf / 700.0) + wp.vec3(0.5, 0.2, 0.02 * f.t)) - 0.42) * wp.exp(-f.t / 30.0)
    u = er * ur + wp.vec3(f.wind, 0.0, uz)
    u += FDRAW * f.draw * air(wp.vec3(p[0] - D[0], p[1], p[2]), s)
    # eddies of three sizes, stretched as the dust spreads
    amp = 0.25 * f.uf + 9.0 * wp.exp(-f.t / 25.0) + 1.0
    q = p * (700.0 / f.rf)
    for m in range(3):
        l = 260.0 * wp.pow(0.5, float(m)); g = amp * wp.pow(0.5, float(m) / 3.0); c = 7.5 / (64.0 * l)
        u += tilev(tl, q * c + f.o0) * (g * f.ph0) + tilev(tl, q * c + f.o1) * (g * f.ph1)
    o[i, j, k] = wp.vec3(u[0], u[1], u[2] * wp.smoothstep(0.0, 30.0, p[2])) * (f.dt / FH)

@wp.kernel
def fcarry(v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=float), sign: float, dst: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    c = wp.vec3(float(i), float(j), float(k)); a = c - sign * form.sampv(v, c - 0.5 * sign * v[i, j, k])
    dst[i, j, k] = look.tap(src, wp.vec3(a[0], a[1], wp.clamp(a[2], 0.0, FZ1)))

@wp.kernel
def fsettle(s: S, f: Ft, nz: wp.array3d(dtype=float), v: wp.array3d(dtype=wp.vec3), src: wp.array3d(dtype=float), fwd: wp.array3d(dtype=float), back: wp.array3d(dtype=float), dst: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    c = wp.vec3(float(i), float(j), float(k)); a = c - v[i, j, k]; q = fwd[i, j, k]
    x = wp.clamp(int(wp.floor(a[0])), 0, FX - 2); y = wp.clamp(int(wp.floor(a[1])), 0, FX - 2); z = wp.clamp(int(wp.floor(a[2])), 0, FZ - 2)
    lo = src[x, y, z]; hi = lo
    for m in range(1, 8):
        e = src[x + (m & 1), y + ((m >> 1) & 1), z + (m >> 2)]; lo = wp.min(lo, e); hi = wp.max(hi, e)
    q = wp.lerp(q, wp.clamp(q + 0.5 * (src[i, j, k] - back[i, j, k]), lo, hi), wp.smoothstep(0.05, 0.4, q))
    p = wp.vec3((float(i) - FC) * FH, (float(j) - FC) * FH, (float(k) + 0.5) * FH)
    r = wp.max(wp.sqrt(p[0] * p[0] + p[1] * p[1]), 1.0); R = rim(p[0], p[1], r, f, nz)
    # the wind of the wave takes dust from the ground as long as it is strong, in patches
    w = 0.45 * tile(nz, wp.vec3(p[0], p[1], 0.0) / 420.0 + wp.vec3(0.0, 0.0, 0.05 * f.t)) + 0.55 * tile(nz, wp.vec3(p[0], p[1], 0.0) / 190.0 + wp.vec3(0.0, 0.0, 0.1 * f.t))
    lift = wp.smoothstep(12.0, 30.0, f.uf) * (1.0 - wp.smoothstep(0.92 * R, 1.02 * R, r)) * wp.smoothstep(0.28 + f.bare, 0.5 + f.bare, w)
    # only where the front runs: behind it the dust is left to the flow
    lift *= wp.smoothstep(0.5, 0.75, r / R) if f.t > 1.6 else 1.0
    deep = (2.5 * wp.smoothstep(0.42, 0.75, w) + 0.12) * f.H * wp.sqrt(wp.clamp((1.0 - r / R) / 0.45, 0.0, 1.0)) * (0.35 + 0.65 * wp.smoothstep(0.35, 0.8, r / R))
    q = wp.max(q, lift * wp.clamp((deep - p[2]) / (1.5 * FH) + 0.5, 0.0, 1.0))
    # it settles and mixes: thin places open first, so the sheet breaks into banks
    q = wp.max(0.0, q - f.dt * f.loss * (0.5 - 0.5 * tile(nz, p / 330.0 + wp.vec3(0.3, 0.1, 0.0))))
    q *= wp.exp(-f.dt * (f.loss * (0.35 + 0.9 * wp.smoothstep(0.55, 1.05, r / R)) + LIDK * wp.smoothstep(LID0, 0.95, p[2] / FTOP + LIDN * (0.65 * tile(nz, p / 420.0) + 0.35 * tile(nz, p / 150.0) - 0.5)) + 2.0 * wp.smoothstep(0.88, 0.98, r / FR)))
    far = r / R + 0.25 * (tile(nz, p / 240.0 + wp.vec3(0.7, 0.2, 0.0)) - 0.5)
    q *= wp.exp(-f.dt * wp.smoothstep(10.0, 30.0, f.t) * (RIMF * wp.smoothstep(0.45, 1.05, far) + RIMH * wp.smoothstep(0.7, 1.5, p[2] / (f.H * wp.max(0.08, 1.05 - far)))))
    dst[i, j, k] = q if q > 0.002 else 0.0

@wp.kernel
def fshade(F: wp.array3d(dtype=float), kf: float, v: wp.array3d(dtype=float), D: wp.array(dtype=float), h: float, d: wp.vec3, n: int, o: wp.array3d(dtype=float)):
    """shade on the ground dust: its own and that of the cloud above"""
    i, j, k = wp.tid()
    c = wp.vec3(float(i), float(j), float(k)); t = float(0.0)
    for m in range(1, n):
        c += d; z = (c[2] + 0.5) * FH; g = wp.clamp(int(z / h), 0, D.shape[0] - 1)
        t += kf * FH * look.tap(F, c) + FH / h * look.tap(v, wp.vec3(((c[0] - FC) * FH - D[g]) / h + HX, (c[1] - FC) * FH / h + HX, z / h - 0.5))
    o[i, j, k] = t

@wp.kernel
def begin(s: S, e: Ed, U: V3):
    i, j, k = wp.tid(); v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3):
        c = wp.vec3(RF * float(i) + (-0.5 if q == 0 else RH), RF * float(j) + (-0.5 if q == 1 else RH), RF * float(k) + (-0.5 if q == 2 else RH))
        v[q] = (air(wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h), s) + stir(c, s, e))[q]
    U[i, j, k] = v

@wp.kernel
def coarse(sd: F3, m: wp.array3d(dtype=wp.vec4), cell: F3, s: S, U: V3, g: F3, o: wp.array(dtype=float)):
    i, j, k = wp.tid(); x = float(0.0); dd = float(0.0)
    if 2 * k + 1 < NZ:
        for a in range(8): q = m[2 * i + (a & 1), 2 * j + ((a >> 1) & 1), 2 * k + (a >> 2)]; x += 0.125 * q[0]; dd += 0.125 * wp.max(0.0, q[3] - q[0])
    sd[i, j, k] = dd
    g[i, j, k] = x * wp.lerp(1.0, wp.clamp(1.0 + 3.0 * (cell[wp.min(2 * i + 1, NX - 1), wp.min(2 * j + 1, NX - 1), wp.min(2 * k + 1, NZ - 1)] - 0.35), 0.0, 2.0), UNEV)
    p = wp.vec3((2.0 * float(i) + 0.5 - HX) * s.h, (2.0 * float(j) + 0.5 - HX) * s.h, (2.0 * float(k) + 1.0) * s.h)
    if x > 0.02 and (p[2] - s.zc) / s.b > -1.1:
        z = p[2] - s.zc; wp.atomic_add(o, 0, x); wp.atomic_add(o, 1, x * z); wp.atomic_add(o, 2, x * tapq(U, wp.vec3(float(i), float(j), float(k)), 2)); wp.atomic_add(o, 3, x * (p[0] * p[0] + p[1] * p[1])); wp.atomic_add(o, 4, x * z * z)

@wp.kernel
def blow(s: S, U: V3, A: V3, sign: float, o: V3):
    """the air carried by itself, in the box that grows"""
    i, j, k = wp.tid(); v = wp.vec3(0.0, 0.0, 0.0); n = wp.vec3(float(i), float(j), float(k)); hc = 0.5 * float(U.shape[0] - 1)
    for q in range(3):
        c = n; c[q] -= 0.5; d = c
        for it in range(2):
            b = (c + d) * 0.5; u = solved(U, b) + drawn_(b, hc, s); d = c - sign * s.dt * wp.vec3(u[0] / (2.0 * s.h) - (b[0] - hc) * s.grow, u[1] / (2.0 * s.h) - (b[1] - hc) * s.grow, u[2] / (2.0 * s.h) - (b[2] + 0.5) * s.grow)
        v[q] = tapq(A, d, q)
    o[i, j, k] = v

@wp.kernel
def warm(s: S, g: F3, o: F3):
    """what the ball is: hot; its tails are not"""
    i, j, k = wp.tid(); o[i, j, k] = g[i, j, k] * wp.smoothstep(-HB - 0.25, -HB + 0.15, ((2.0 * float(k) + 1.0) * s.h - s.zc) / s.b)

@wp.kernel
def heatgo(s: S, U: V3, A: F3, L: F3, g: F3, o: F3, oL: F3, st: wp.array(dtype=float)):
    i, j, k = wp.tid(); hc = 0.5 * float(U.shape[0] - 1); c = wp.vec3(float(i), float(j), float(k)); d = c
    for it in range(2):
        b = (c + d) * 0.5; u = solved(U, b) + drawn_(b, hc, s); d = c - s.dt * wp.vec3(u[0] / (2.0 * s.h) - (b[0] - hc) * s.grow, u[1] / (2.0 * s.h) - (b[1] - hc) * s.grow, u[2] / (2.0 * s.h) - (b[2] + 0.5) * s.grow)
    zk = ((2.0 * float(k) + 1.0) * s.h - s.zc) / s.b; qh = s.dt * HR * wp.smoothstep(-1.0, -0.4, zk); gq = s.hm * wp.min(g[i, j, k], 1.0); o[i, j, k] = tapq_(A, d) * (1.0 - qh) + qh * gq; oL[i, j, k] = tapq_(L, d) + s.dt * U[i, j, k][2]
    x = o[i, j, k]; wx = wp.pow(wp.max(x, 0.0), WP); wp.atomic_add(st, 7, wx * U[i, j, k][2]); wp.atomic_add(st, 8, wx * ((float(i) - hc) * (float(i) - hc) + (float(j) - hc) * (float(j) - hc)) * 4.0 * s.h * s.h); wp.atomic_add(st, 9, wx * ((2.0 * float(k) + 1.0) * s.h - s.zc) * ((2.0 * float(k) + 1.0) * s.h - s.zc)); wp.atomic_add(st, 0, x); wp.atomic_add(st, 10, wx); z = (2.0 * float(k) + 1.0) * s.h; r = wp.sqrt((float(i) - hc) * (float(i) - hc) + (float(j) - hc) * (float(j) - hc)) * 2.0 * s.h
    wp.atomic_add(st, 1, wx * r); wp.atomic_add(st, 2, wx * z)
    if r < 0.15 * s.a: wp.atomic_add(st, 3, x); wp.atomic_add(st, 4, g[i, j, k]); wp.atomic_add(st, 5, U[i, j, k][2]); wp.atomic_add(st, 6, 1.0)

@wp.kernel
def drive(s: S, e: Ed, U: V3, f: V3, b: V3, g: F3, hb: F3, sd: F3, li: F3, G: float, Gd: float, NN2: float, o: V3):
    i, j, k = wp.tid(); v = f[i, j, k] + 0.5 * (U[i, j, k] - b[i, j, k]); hc = 0.5 * float(U.shape[0] - 1); lo = f[i, j, k]; hi = lo
    for a in range(6):                                       # held by what was carried round it
        d = wp.vec3i(0, 0, 0); d[a / 2] = 2 * (a % 2) - 1; x = f[wp.clamp(i + d[0], 0, U.shape[0] - 1), wp.clamp(j + d[1], 0, U.shape[1] - 1), wp.clamp(k + d[2], 0, U.shape[2] - 1)]; lo = wp.min(lo, x); hi = wp.max(hi, x)
    v = wp.min(wp.max(v, lo), hi)
    if k > 0:
        if HEAT > 0.0: v[2] += s.dt * 0.5 * (G * (hb[i, j, k] + hb[i, j, k - 1]) + Gd * (sd[i, j, k] + sd[i, j, k - 1]) - NN2 * (li[i, j, k] + li[i, j, k - 1]))
        else: v[2] += s.dt * G * 0.5 * (g[i, j, k] + g[i, j, k - 1])
    for q in range(3):                                       # the stem's air stays the law's
        c = wp.vec3(2.0 * float(i) + (-0.5 if q == 0 else 0.5), 2.0 * float(j) + (-0.5 if q == 1 else 0.5), 2.0 * float(k) + (-0.5 if q == 2 else 0.5)); p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
        w = (1.0 - wp.exp(-3.0 * s.dt)) * (1.0 - wp.smoothstep(-1.7, -1.2, (p[2] - s.zc) / s.b)) * (0.0 if STEM > 0.0 else 1.0)
        if w > 0.0: v[q] = wp.lerp(v[q], (air(p, s) + STST * stir(c, s, e))[q], w)
    if k == 0: v[2] = 0.0
    ed = wp.min(wp.min(i, U.shape[0] - 1 - i), wp.min(wp.min(j, U.shape[1] - 1 - j), U.shape[2] - 1 - k)); v *= wp.clamp(0.7 + 0.05 * float(ed), 0.0, 1.0)
    o[i, j, k] = v

@wp.func
def pr(p: F3, i: int, j: int, k: int, x: float):
    """open at the sides and the top, shut at the ground"""
    if k < 0: return x
    if i < 0 or j < 0 or i >= p.shape[0] or j >= p.shape[1] or k >= p.shape[2]: return -x
    return p[i, j, k]

@wp.func
def six(p: F3, i: int, j: int, k: int):
    x = p[i, j, k]; return pr(p, i - 1, j, k, x) + pr(p, i + 1, j, k, x) + pr(p, i, j - 1, k, x) + pr(p, i, j + 1, k, x) + pr(p, i, j, k - 1, x) + pr(p, i, j, k + 1, x)

@wp.kernel
def diverge(U: V3, o: F3):
    i, j, k = wp.tid(); n = U.shape[0]; a = U[i, j, k]; x = a[0]; y = a[1]; z = a[2]; d = -(x + y + z)
    d += U[wp.min(i + 1, n - 1), j, k][0] + U[i, wp.min(j + 1, n - 1), k][1] + U[i, j, wp.min(k + 1, U.shape[2] - 1)][2]; o[i, j, k] = d

@wp.kernel
def relax(p: F3, b: F3, red: int):
    i, j, k = wp.tid()
    if (i + j + k) % 2 == red: p[i, j, k] += 1.1 * (six(p, i, j, k) - 6.0 * p[i, j, k] - b[i, j, k]) / 6.0

@wp.kernel
def relaxh(p: F3, b: F3, red: int):
    i, j, k = wp.tid(); k = 2 * k + ((i + j + red) & 1)
    if k < p.shape[2]: p[i, j, k] += 1.1 * (six(p, i, j, k) - 6.0 * p[i, j, k] - b[i, j, k]) / 6.0

@wp.kernel
def rest(p: F3, b: F3, o: F3):
    i, j, k = wp.tid(); x = float(0.0)
    for a in range(8): l = 2 * i + (a & 1); m = 2 * j + ((a >> 1) & 1); n = 2 * k + (a >> 2); x += b[l, m, n] - (six(p, l, m, n) - 6.0 * p[l, m, n])
    o[i, j, k] = 0.5 * x

@wp.kernel
def up(e: F3, p: F3):
    i, j, k = wp.tid(); c = wp.vec3((float(i) - 0.5) * 0.5, (float(j) - 0.5) * 0.5, (float(k) - 0.5) * 0.5); n = wp.vec3i(int(wp.floor(c[0])), int(wp.floor(c[1])), int(wp.floor(c[2]))); x = float(0.0); q = e[i / 2, j / 2, k / 2]
    for a in range(8):
        d = wp.vec3i(a & 1, (a >> 1) & 1, a >> 2); w = float(1.0)
        for t in range(3): f = c[t] - float(n[t]); w *= f if d[t] == 1 else 1.0 - f
        x += w * pr(e, n[0] + d[0], n[1] + d[1], n[2] + d[2], q)
    p[i, j, k] += x

@wp.kernel
def press(p: F3, U: V3):
    i, j, k = wp.tid(); x = p[i, j, k]; v = U[i, j, k]
    U[i, j, k] = wp.vec3(v[0] - x + pr(p, i - 1, j, k, x), v[1] - x + pr(p, i, j - 1, k, x), 0.0 if k == 0 else v[2] - x + p[i, j, k - 1])

@wp.func
def at_(f: V3, i: int, j: int, k: int): return f[wp.clamp(i, 0, f.shape[0] - 1), wp.clamp(j, 0, f.shape[1] - 1), wp.clamp(k, 0, f.shape[2] - 1)]

@wp.func
def mid(f: V3, i: int, j: int, k: int): return 0.5 * wp.vec3(at_(f, i, j, k)[0] + at_(f, i + 1, j, k)[0], at_(f, i, j, k)[1] + at_(f, i, j + 1, k)[1], at_(f, i, j, k)[2] + at_(f, i, j, k + 1)[2])

@wp.kernel
def curl(U: V3, o: V3):
    i, j, k = wp.tid(); x = mid(U, i + 1, j, k) - mid(U, i - 1, j, k); y = mid(U, i, j + 1, k) - mid(U, i, j - 1, k); z = mid(U, i, j, k + 1) - mid(U, i, j, k - 1)
    o[i, j, k] = 0.5 * wp.vec3(y[2] - z[1], z[0] - x[2], x[1] - y[0])

@wp.kernel
def sharpen(w: V3, o: V3):
    i, j, k = wp.tid(); n = wp.vec3(wp.length(at_(w, i + 1, j, k)) - wp.length(at_(w, i - 1, j, k)), wp.length(at_(w, i, j + 1, k)) - wp.length(at_(w, i, j - 1, k)), wp.length(at_(w, i, j, k + 1)) - wp.length(at_(w, i, j, k - 1)))
    o[i, j, k] = wp.cross(n / (wp.length(n) + 1.0e-3), w[i, j, k])

@wp.kernel
def addf(F: V3, a: float, U: V3):
    i, j, k = wp.tid(); f = F[i, j, k]; U[i, j, k] += 0.5 * a * wp.vec3(f[0] + at_(F, i - 1, j, k)[0], f[1] + at_(F, i, j - 1, k)[1], (f[2] + at_(F, i, j, k - 1)[2]) if k > 0 else 0.0)

ON = wp.array(dtype=wp.vec3i)
@wp.func
def cell_(on: ON, b: int, a: int): return wp.vec3i(on[b][0] * 8 + a / 64, on[b][1] * 8 + (a / 8) % 8, on[b][2] * 8 + a % 8)

@wp.kernel
def mark(on: ON, f: wp.array3d(dtype=int)):
    b = wp.tid(); f[on[b][0] / RA, on[b][1] / RA, on[b][2] / RA] = 1

@wp.kernel
def near_(f: wp.array3d(dtype=int), o: ON, n: wp.array(dtype=int), act: wp.array3d(dtype=int)):
    i, j, k = wp.tid(); y = int(0)
    for a in range(-MARG, MARG + 1):
        for b in range(-MARG, MARG + 1):
            for c in range(-MARG, MARG + 1): y += f[wp.clamp(i + a, 0, f.shape[0] - 1), wp.clamp(j + b, 0, f.shape[1] - 1), wp.clamp(k + c, 0, f.shape[2] - 1)]
    act[i, j, k] = y
    if y > 0: o[wp.atomic_add(n, 0, 1)] = wp.vec3i(i, j, k)

@wp.kernel
def gather(on: ON, sd: F3, m: wp.array3d(dtype=wp.vec4), lab: F3, cell: F3, s: S, U: V3, g: F3, o: wp.array2d(dtype=float)):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; x = float(0.0); dd = float(0.0); ho = float(0.0)
    if RA * k + RA - 1 < NZ:
        for t in range(RA * RA * RA): q = m[RA * i + t % RA, RA * j + (t / RA) % RA, RA * k + t / (RA * RA)]; x += q[0]; ho = wp.max(ho, q[1]); dd += wp.max(0.0, q[3] - q[0])
    if ho > 0.008: o[b, 5] = 1.0
    x /= RF * RF * RF; sd[i, j, k] = dd / (RF * RF * RF)
    g[i, j, k] = x * wp.lerp(1.0, wp.clamp(1.0 + 3.0 * (cell[wp.min(RA * i + RA / 2, NX - 1), wp.min(RA * j + RA / 2, NX - 1), wp.min(RA * k + RA / 2, NZ - 1)] - 0.35), 0.0, 2.0), UNEV) * wp.lerp(1.0, 2.0 * lab[wp.min(RA * i + RA / 2, NX - 1), wp.min(RA * j + RA / 2, NX - 1), wp.min(RA * k + RA / 2, NZ - 1)], UNL)
    hc = 0.5 * float(U.shape[0] - 1); p = wp.vec3((float(i) - hc) * RF * s.h, (float(j) - hc) * RF * s.h, (float(k) + 0.5) * RF * s.h)
    if x > 0.02 and (p[2] - s.zc) / s.b > -1.1:
        z = p[2] - s.zc; wp.atomic_add(o, b, 0, x); wp.atomic_add(o, b, 1, x * z); wp.atomic_add(o, b, 2, x * 0.5 * (U[i, j, k][2] + U[i, j, wp.min(k + 1, U.shape[2] - 1)][2])); wp.atomic_add(o, b, 3, x * (p[0] * p[0] + p[1] * p[1])); wp.atomic_add(o, b, 4, x * z * z)

@wp.func
def go(u: wp.vec3, b: wp.vec3, hc: float, s: S):
    v = u + drawn_(b, hc, s); return s.dt * wp.vec3(v[0] / (RF * s.h) - (b[0] - hc) * s.grow, v[1] / (RF * s.h) - (b[1] - hc) * s.grow, v[2] / (RF * s.h) - (b[2] + 0.5) * s.grow)

@wp.kernel
def way(on: ON, s: S, U: V3, D: V3):
    """one way back for all that the air carries"""
    b, a = wp.tid(); w = cell_(on, b, a); c = wp.vec3(float(w[0]), float(w[1]), float(w[2])); hc = 0.5 * float(U.shape[0] - 1)
    p = c - 0.5 * go(mid(U, w[0], w[1], w[2]), c, hc, s); D[w[0], w[1], w[2]] = go(solved(U, p), p, hc, s)

@wp.kernel
def ahead(on: ON, D: V3, A: V3, sign: float, o: V3):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; c = wp.vec3(float(i), float(j), float(k)); d = D[i, j, k]; v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3):
        n = D[i - 1 if q == 0 and i > 0 else i, j - 1 if q == 1 and j > 0 else j, k - 1 if q == 2 and k > 0 else k]; p = c - sign * 0.5 * (d + n); p[q] -= 0.5; v[q] = tapq(A, p, q)
    o[i, j, k] = v

@wp.kernel
def heat_(on: ON, s: S, U: V3, D: V3, A: F3, L: F3, g: F3, o: F3, oL: F3, st: wp.array2d(dtype=float)):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; hc = 0.5 * float(U.shape[0] - 1); d = wp.vec3(float(i), float(j), float(k)) - D[i, j, k]; z = (float(k) + 0.5) * RF * s.h; zk = (z - s.zc) / s.b; uz = U[i, j, k][2]
    qh = s.dt * HR * wp.smoothstep(-1.0, -0.4, zk); x = tapq_(A, d) * (1.0 - qh) + qh * s.hm * wp.min(g[i, j, k], 1.0); o[i, j, k] = x; l = tapq_(L, d); l += qh * LM * wp.min(1.0, g[i, j, k] * 2.0) * (s.lm - l) + s.dt * uz - s.dt * LR * l * (1.0 - wp.smoothstep(-1.4, -0.9, zk)); oL[i, j, k] = l; wp.atomic_add(st, b, 10, x * l)
    r2 = ((float(i) - hc) * (float(i) - hc) + (float(j) - hc) * (float(j) - hc)) * RF * RF * s.h * s.h; r = wp.sqrt(r2); z -= s.zc
    if s.gw > 0.01: o[i, j, k] = wp.max(x, s.gw / HG * wp.exp(-r2 / (s.gr * s.gr)) * (1.0 - wp.smoothstep(0.6 * s.gz, s.gz, z + s.zc)))
    x *= wp.lerp(1.0, wp.smoothstep(-2.4, -1.8, zk), s.free)
    if x > 1.0e-5: wp.atomic_add(st, b, 0, x); wp.atomic_add(st, b, 1, x * r); wp.atomic_add(st, b, 2, x * z); wp.atomic_add(st, b, 7, x * uz); wp.atomic_add(st, b, 8, x * r2); wp.atomic_add(st, b, 9, x * z * z)
    if x > 1.0e-5 and zk > -1.1: wp.atomic_add(st, b, 3, x); wp.atomic_add(st, b, 4, x * z); wp.atomic_add(st, b, 5, x * z * z); wp.atomic_add(st, b, 6, x * r2)

@wp.kernel
def push_(on: ON, s: S, U: V3, f: V3, b_: V3, hb: F3, li: F3, G: float, NN2: float, Gd: float, sd: F3, o: V3):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; lo = f[i, j, k]; hi = lo; v = lo + 0.5 * (U[i, j, k] - b_[i, j, k])
    for t in range(6):
        d = wp.vec3i(0, 0, 0); d[t / 2] = 2 * (t % 2) - 1; x = f[wp.clamp(i + d[0], 0, U.shape[0] - 1), wp.clamp(j + d[1], 0, U.shape[1] - 1), wp.clamp(k + d[2], 0, U.shape[2] - 1)]; lo = wp.min(lo, x); hi = wp.max(hi, x)
    v = wp.min(wp.max(v, lo), hi)
    if k > 0: v[2] += s.dt * 0.5 * (wp.lerp(G, wp.lerp(HG, G, wp.smoothstep(-1.6, -1.1, (float(k) * RF * s.h - s.zc) / s.b)), s.free) * (hb[i, j, k] + hb[i, j, k - 1]) + Gd * (wp.min(sd[i, j, k], 1.0) + wp.min(sd[i, j, k - 1], 1.0)) - NN2 * (li[i, j, k] + li[i, j, k - 1]))
    else: v[2] = 0.0
    ed = wp.min(wp.min(i, U.shape[0] - 1 - i), wp.min(wp.min(j, U.shape[1] - 1 - j), U.shape[2] - 1 - k)); o[i, j, k] = v * wp.clamp(0.7 + 0.05 * float(ed), 0.0, 1.0)

@wp.kernel
def put3(on: ON, a_: V3, o: V3):
    b, a = wp.tid(); w = cell_(on, b, a); o[w[0], w[1], w[2]] = a_[w[0], w[1], w[2]]

@wp.kernel
def put2(on: ON, a_: F3, b_: F3, o: F3, q: F3):
    b, a = wp.tid(); w = cell_(on, b, a); o[w[0], w[1], w[2]] = a_[w[0], w[1], w[2]]; q[w[0], w[1], w[2]] = b_[w[0], w[1], w[2]]

@wp.kernel
def curl_(on: ON, U: V3, o: wp.array3d(dtype=wp.vec4)):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; x = mid(U, i + 1, j, k) - mid(U, i - 1, j, k); y = mid(U, i, j + 1, k) - mid(U, i, j - 1, k); z = mid(U, i, j, k + 1) - mid(U, i, j, k - 1)
    q = 0.5 * wp.vec3(y[2] - z[1], z[0] - x[2], x[1] - y[0]); o[i, j, k] = wp.vec4(q[0], q[1], q[2], wp.length(q))

@wp.func
def w4(f: wp.array3d(dtype=wp.vec4), i: int, j: int, k: int): return f[wp.clamp(i, 0, f.shape[0] - 1), wp.clamp(j, 0, f.shape[1] - 1), wp.clamp(k, 0, f.shape[2] - 1)][3]

@wp.kernel
def sharp_(on: ON, w: wp.array3d(dtype=wp.vec4), s: S, o: V3):
    b, a = wp.tid(); u = cell_(on, b, a); i = u[0]; j = u[1]; k = u[2]; n = wp.vec3(w4(w, i + 1, j, k) - w4(w, i - 1, j, k), w4(w, i, j + 1, k) - w4(w, i, j - 1, k), w4(w, i, j, k + 1) - w4(w, i, j, k - 1)); q = w[i, j, k]
    hc = 0.5 * float(w.shape[0] - 1); p = wp.vec3((float(i) - hc) * RF * s.h, (float(j) - hc) * RF * s.h, (float(k) + 0.5) * RF * s.h)
    o[i, j, k] = wp.cross(n / (wp.length(n) + 1.0e-3), wp.vec3(q[0], q[1], q[2])) * (1.0 - CO * wp.smoothstep(0.95, 1.2, capr(p, s)) * wp.smoothstep(-1.3, -0.9, (p[2] - s.zc) / s.b))

@wp.kernel
def add_(on: ON, F: V3, t: float, U: V3):
    b, a = wp.tid(); w = cell_(on, b, a); i = w[0]; j = w[1]; k = w[2]; f = F[i, j, k]; U[i, j, k] += 0.5 * t * wp.vec3(f[0] + at_(F, i - 1, j, k)[0], f[1] + at_(F, i, j - 1, k)[1], (f[2] + at_(F, i, j, k - 1)[2]) if k > 0 else 0.0)

@wp.kernel
def most(b: F3, o: wp.array(dtype=float)):
    i, j, k = wp.tid(); wp.atomic_add(o, 0, wp.abs(b[i, j, k])); wp.atomic_max(o, 1, wp.abs(b[i, j, k]))

def dt_(s): return s.dt

def tick(c, k):
    if TIMES:
        wp.synchronize(); q = time.perf_counter(); d = c.__dict__.setdefault('parts', {}); d[k] = d.get(k, 0.) + q - c.__dict__.get('q_', q); c.q_ = q; c.nt = getattr(c, 'nt', 0) + (k == 'end')

def solve(c, cyc=3):
    def v(l):
        p, b = c.ps[l], c.bs[l]; n = p.shape; end = l == len(c.ps) - 1
        K_ = relaxh if REST else relax; m = (n[0], n[1], (n[2] + 1) // 2) if REST else n
        for _ in range(20 if end else SW): wp.launch(K_, m, [p, b, 0]); wp.launch(K_, m, [p, b, 1])
        if end: return
        wp.launch(rest, c.ps[l + 1].shape, [p, b, c.bs[l + 1]]); c.ps[l + 1].zero_(); v(l + 1); wp.launch(up, n, [c.ps[l + 1], p])
        for _ in range(SW): wp.launch(K_, m, [p, b, 1]); wp.launch(K_, m, [p, b, 0])
    for _ in range(cyc): v(0)

def own_air(c, s, e):
    """one step of the cap's own air; sets what draws the whole to the law"""
    n = c.U.shape
    if n[0] < 9:
        N = NX // 2; K = (NZ // 2 + 15) // 16 * 16; n = (N, N, K); c.U, c.U1, c.Uf, c.Ub = [wp.zeros(n, dtype=wp.vec3) for _ in range(4)]; c.gc_ = wp.zeros(n, dtype=float); c.sd = wp.zeros(n, dtype=float); c.hb = wp.zeros(n, dtype=float); c.hb1 = wp.zeros(n, dtype=float); c.li = wp.zeros(n, dtype=float); c.li1 = wp.zeros(n, dtype=float); c.ps = []; c.bs = []; d = n
        while True:
            c.ps.append(wp.zeros(d, dtype=float)); c.bs.append(wp.zeros(d, dtype=float))
            if min(d) <= 9 or any(q % 2 for q in d): break
            d = tuple(q // 2 for q in d)
        e0 = s.own, s.om; s.own = 0.; s.om *= RS; wp.launch(begin, n, [s, e, c.U]); s.own, s.om = e0; c.cu, c.cf = [wp.zeros(n, dtype=wp.vec3) for _ in range(2)]; wp.launch(diverge, n, [c.U, c.bs[0]]); solve(c); wp.launch(press, n, [c.ps[0], c.U]); print("solver", n, "levels", [q.shape for q in c.ps], flush=True)
    a = wp.zeros(5, dtype=float); wp.launch(coarse, n, [c.sd, c.m, c.cell, s, c.U, c.gc_, a]); q = a.numpy(); M = max(q[0], 1e-6); zm, wm, rr = q[1] / M, q[2] / M, math.sqrt(q[3] / M); hh = math.sqrt(max(1., q[4] / M - zm * zm))
    zr = (s.zc + zm) * LAW.L; K = Law.K; qn = 1 / (1 + math.exp(-(zr - 11000.) / 600)); NN2 = NN * LAW.T ** 2 * (K['nt'] ** 2 + (K['ns'] ** 2 - K['nt'] ** 2) * qn)
    if HEAT > 0:
        if not hasattr(c, 'h0'): wp.launch(warm, n, [s, c.gc_, c.hb]); c.h0 = float(c.hb.numpy().sum()) * s.h ** 3
        st = wp.zeros(11, dtype=float); s.hm = float(getattr(c, 'hm', .4)); wp.launch(heatgo, n, [s, c.U, c.hb, c.li, c.gc_, c.hb1, c.li1, st]); c.hb, c.hb1 = c.hb1, c.hb; c.li, c.li1 = c.li1, c.li; st = st.numpy(); c.hm = float(np.clip(getattr(c, 'hm', .4) * (c.h0 / max(1., st[0] * s.h ** 3)) ** .1, .02, 1.)); H_ = max(st[10], 1e-9); zm, wm, rr = st[2] / H_ - s.zc, st[7] / H_, math.sqrt(st[8] / H_); hh = math.sqrt(max(1., st[9] / H_ - zm * zm))      # the same push on the whole, by what heat there is
        if c.n % 24 == 0: print(f"heat {c.t:.1f}: kept {st[0] * s.h ** 3 / c.h0:.2f}, mean radius {st[1] / st[10] / s.a:.2f} a, height {(st[2] / st[10] - s.zc) / s.b:+.2f} b; axis: heat {st[3] / st[6]:.3f} smoke {st[4] / st[6]:.3f}, turning {st[5] / st[6] * s.h * 2 * n[2] / 1e3:.0f}e3 m2/s; layers {NN2:.1e}", flush=True)
    if not hasattr(c, 'ref'): c.ref = (zm / s.b, rr / s.a, hh / s.b)
    dz = c.ref[0] * s.b - zm; gb = float(np.interp(c.t, LAW.t, LAW.gb)); G = max(0., GK * gb + (s.U - wm) / (PULL / 3) + dz / (PULL / 2) ** 2)
    s.kx = float(np.clip((c.ref[1] * s.a / rr - 1) / PULL, -KMAX, KMAX) + s.da / s.a * GROW); s.kz = float(np.clip((c.ref[2] * s.b / hh - 1) / PULL, -KMAX, KMAX) + s.db / s.b * GROW); s.kd = 2 * (s.kx - s.da / s.a * GROW) + s.kz - s.db / s.b * GROW; s.zm = s.zc + zm; c.vol = M * (2 * s.h) ** 3
    Gs = G
    wp.launch(blow, n, [s, c.U, c.U, 1., c.Uf]); wp.launch(blow, n, [s, c.U, c.Uf, -1., c.Ub]); wp.launch(drive, n, [s, e, c.U, c.Uf, c.Ub, c.gc_, c.hb, c.sd, c.li, Gs, STB * G, NN2, c.U1])
    if CONF > 0: wp.launch(curl, n, [c.U1, c.cu]); wp.launch(sharpen, n, [c.cu, c.cf]); wp.launch(addf, n, [c.cf, CONF * dt_(s) / (2 * s.h) * 10., c.U1])
    wp.launch(diverge, n, [c.U1, c.bs[0]])
    say = c.n % 24 == 0
    if say: a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.bs[0], a]); d0 = a.numpy()
    tick(c, 'air'); solve(c); tick(c, 'pressure'); wp.launch(press, n, [c.ps[0], c.U1]); c.U, c.U1 = c.U1, c.U
    if say:
        wp.launch(diverge, n, [c.U, c.gc_]); a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.gc_, a]); d1 = a.numpy(); print(f"own {c.t:.1f}: G {G:.2f} (law {gb:.2f}) rise {wm:.0f} of {s.U:.0f} m/s, off {dz:+.0f} m, width {rr / c.ref[1] / s.a:.2f} height {hh / c.ref[2] / s.b:.2f} of the law, draws {s.kx:+.3f} {s.kz:+.3f}, fastest {np.linalg.norm(c.U.numpy(), axis=-1).max():.0f}; div {d0[0]:.0f}/{d0[1]:.1f} -> {d1[0]:.0f}/{d1[1]:.2f}; smoke {M:.0f}", flush=True)

def quick_air(c, s, e):
    """own_air, its carrying done once for all and only by the smoke"""
    if c.U.shape[0] < 9:
        N = NX // RA; K = (NZ // RA + 15) // 16 * 16 if RA == 2 else (NZ // RA + 7) // 8 * 8; n = (N, N, K); z3 = lambda: wp.zeros(n, dtype=wp.vec3); z1 = lambda: wp.zeros(n, dtype=float)
        c.U, c.U1, c.Uf, c.Ub, c.Dw, c.cf = [z3() for _ in range(6)]; c.cu = wp.zeros(n, dtype=wp.vec4); c.gc_, c.sd, c.hb, c.hb1, c.li, c.li1 = [z1() for _ in range(6)]; c.ps = []; c.bs = []; d = n
        while True:
            c.ps.append(wp.zeros(d, dtype=float)); c.bs.append(wp.zeros(d, dtype=float))
            if min(d) <= 9 or any(q % 2 for q in d): break
            d = tuple(q // 2 for q in d)
        nb = tuple((q + 7) // 8 for q in n); c.fl = wp.zeros(nb, dtype=int); c.act = wp.zeros(nb, dtype=int); c.odt = 0.; c.na = 0; c.o2 = wp.zeros(nb[0] * nb[1] * nb[2], dtype=wp.vec3i); c.n2 = wp.zeros(1, dtype=int)
        e0 = s.own, s.om; s.own = 0.; s.om *= RS; wp.launch(begin, n, [s, e, c.U]); s.own, s.om = e0; wp.launch(diverge, n, [c.U, c.bs[0]]); solve(c, 3); wp.launch(press, n, [c.ps[0], c.U]); print("solver", n, "levels", [q.shape for q in c.ps], flush=True)
    n = c.U.shape; c.fl.zero_(); c.n2.zero_(); wp.launch(mark, c.nlive, [c.live, c.fl]); wp.launch(near_, c.fl.shape, [c.fl, c.o2, c.n2, c.act]); m = int(c.n2.numpy()[0]); on = c.o2; F = (m, 512); c.frac = m * 512 / (n[0] * n[1] * n[2])
    c.gc_.zero_(); c.sd.zero_(); a = wp.zeros((m, 6), dtype=float); wp.launch(gather, F, [on, c.sd, c.m, c.lab, c.cell, s, c.U, c.gc_, a])
    if not hasattr(c, 'h0'): wp.launch(warm_, n, [s, c.gc_, c.hb]); c.h0 = float(c.hb.numpy().sum()) * (RF * s.h) ** 3
    if hasattr(c, 'kept'): s.kx, s.kz, s.kd, s.zm, s.hm = c.kept
    s.lm = getattr(c, 'lift_', 0.); st = wp.zeros((m, 11), dtype=float); s.hm = float(getattr(c, 'hm', .4)); wp.launch(way, F, [on, s, c.U, c.Dw]); wp.launch(heat_, F, [on, s, c.U, c.Dw, c.hb, c.li, c.gc_, c.hb1, c.li1, st]); wp.launch(put2, F, [on, c.hb1, c.li1, c.hb, c.li])
    q = a.numpy().astype(float).sum(0); st = st.numpy().astype(float).sum(0); M = max(q[0], 1e-6); c.hot = q[5] > 0; H_ = max(st[0], 1e-6); c.lift_ = st[10] / H_; zm, wm, rr = st[2] / H_, st[7] / H_, math.sqrt(st[8] / H_); hh = math.sqrt(max(1., st[9] / H_ - zm * zm)); c.hm = float(np.clip(c.__dict__.get('hm', .4) * (c.h0 / max(1., H_ * (RF * s.h) ** 3)) ** .1, .02, 1.))
    hg = math.sqrt(max(1., q[4] / M - (q[1] / M) ** 2)); W_ = max(st[3], 1e-6); hw = math.sqrt(max(1., st[5] / W_ - (st[4] / W_) ** 2)); c.sz = dict(gas=hg / s.b, heat=hh / s.b, core=hw / s.b, rgas=math.sqrt(q[3] / M) / s.a, rheat=rr / s.a)
    hh = (hh, hg, hw)[MEAS]
    if not hasattr(c, 'ref'): c.ref = (zm / s.b, rr / s.a, hh / s.b); c.cref = hw / s.b
    zr = (s.zc + zm) * LAW.L; K = Law.K; qn = 1 / (1 + math.exp(-(zr - 11000.) / 600)); NN2 = NN * LAW.T ** 2 * (K['nt'] ** 2 + (K['ns'] ** 2 - K['nt'] ** 2) * qn)
    dz = c.ref[0] * s.b - zm; gb = float(np.interp(c.t, LAW.t, LAW.gb)); G = max(0., GK * gb + (s.U - wm) / (PULL / 3) + dz / (PULL / 2) ** 2)
    s.kx = float(np.clip((c.ref[1] * s.a / rr - 1) / PULL, -KMAX, KMAX) + s.da / s.a * GROW); s.kz = float(np.clip((c.ref[2] * s.b / hh - 1) / PULL, -KMAX, KMAX) + s.db / s.b * GROW); s.kz = max(s.kz, min(0., (CF * c.cref * s.b / hw - 1) / PULL) + s.db / s.b * GROW) if CF > 0 else s.kz; s.kd = 2 * (s.kx - s.da / s.a * GROW) + s.kz - s.db / s.b * GROW; s.zm = s.zc + zm; c.kept = (s.kx, s.kz, s.kd, s.zm, s.hm)
    c.na += 1; c.odt += s.dt; far = FAR and c.na % FAR == 0
    if far: d0 = s.dt; s.dt = c.odt; c.odt = 0.; wp.launch(outer, n, [c.act, s, NN2, c.U, c.li, c.U1, c.li1]); s.dt = d0
    wp.launch(ahead, F, [on, c.Dw, c.U, 1., c.Uf]); wp.launch(ahead, F, [on, c.Dw, c.Uf, -1., c.Ub]); wp.launch(push_, F, [on, s, c.U, c.Uf, c.Ub, c.hb, c.li, G, NN2, DG * (s.free if DGF else 1.) * math.exp(-max(0., c.t - 10) / DGT), c.sd, c.U1]); wp.launch(put3, F, [on, c.U1, c.U])
    if far: wp.launch(output, n, [c.act, c.U1, c.li1, c.U, c.li])
    if CONF > 0: wp.launch(curl_, F, [on, c.U, c.cu]); wp.launch(sharp_, F, [on, c.cu, s, c.cf]); wp.launch(add_, F, [on, c.cf, CONF * min(1., max(.1, s.V / CV)) * s.dt / (RF * s.h) * 10., c.U])
    wp.launch(diverge, n, [c.U, c.bs[0]]); tick(c, 'air'); solve(c, CYC); tick(c, 'pressure'); wp.launch(presse, n, [c.ps[0], c.U])
    if int(c.t / 2) != int((c.t - s.dt) / 2):
        a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.bs[0], a]); d0 = a.numpy(); wp.launch(diverge, n, [c.U, c.U1_() if 0 else c.gc_]); a = wp.zeros(2, dtype=float); wp.launch(most, n, [c.gc_, a]); d1 = a.numpy(); print(f"own {c.t:.1f}: G {G:.2f} rise {wm:.0f} of {s.U:.0f} m/s, off {dz:+.0f} m, width {rr / c.ref[1] / s.a:.2f} height {hh / c.ref[2] / s.b:.2f} of the law, draws {s.kx:+.3f} {s.kz:+.3f}; of b, a: " + ' '.join(f'{k} {v:.2f}' for k, v in c.sz.items()) + f"; div {d0[0]:.0f}/{d0[1]:.1f} -> {d1[0]:.0f}/{d1[1]:.2f}; blocks {c.frac:.2f} of the box; smoke {M * (RF * s.h / 1e3) ** 3:.3f} km3", flush=True)

@wp.kernel
def presse(p: F3, U: V3):
    i, j, k = wp.tid(); x = p[i, j, k]; v = U[i, j, k]; ed = wp.min(wp.min(i, U.shape[0] - 1 - i), wp.min(wp.min(j, U.shape[1] - 1 - j), U.shape[2] - 1 - k))
    U[i, j, k] = wp.vec3(v[0] - x + pr(p, i - 1, j, k, x), v[1] - x + pr(p, i, j - 1, k, x), 0.0 if k == 0 else v[2] - x + p[i, j, k - 1]) * wp.clamp(0.7 + 0.05 * float(ed), 0.0, 1.0)

@wp.kernel
def outer(act: wp.array3d(dtype=int), s: S, NN2: float, U: V3, L: F3, o: V3, oL: F3):
    i, j, k = wp.tid()
    if act[i / 8, j / 8, k / 8] > 0: return
    hc = 0.5 * float(U.shape[0] - 1); c = wp.vec3(float(i), float(j), float(k)); m = mid(U, i, j, k); d = go(m, c, hc, s); v = wp.vec3(0.0, 0.0, 0.0)
    for q in range(3): p = c - d; p[q] -= 0.5; v[q] = tapq(U, p, q)
    l = tapq_(L, c - d) + s.dt * m[2]; v[2] = v[2] - s.dt * NN2 * l if k > 0 else 0.0
    o[i, j, k] = v; oL[i, j, k] = l

@wp.kernel
def output(act: wp.array3d(dtype=int), a_: V3, b_: F3, o: V3, q: F3):
    i, j, k = wp.tid()
    if act[i / 8, j / 8, k / 8] == 0: o[i, j, k] = a_[i, j, k]; q[i, j, k] = b_[i, j, k]

@wp.kernel
def warm_(s: S, g: F3, o: F3):
    i, j, k = wp.tid(); o[i, j, k] = g[i, j, k] * wp.smoothstep(-HB - 0.25, -HB + 0.15, ((float(k) + 0.5) * RF * s.h - s.zc) / s.b)

@wp.kernel
def trace(s: S, e: Ed, x: wp.array(dtype=wp.vec3), o: wp.array(dtype=wp.vec3)):
    i = wp.tid(); c = x[i]; r2 = c[0] * c[0] + c[1] * c[1]
    u = s.om * wp.vec3(c[2] * c[0], c[2] * c[1], 1.0 - 2.0 * r2 - c[2] * c[2])
    w = stir(wp.vec3(c[0] * s.a / s.h + HX, c[1] * s.a / s.h + HX, (s.zc + c[2] * s.b) / s.h - 0.5), s, e); w = wp.vec3(w[0] / s.a, w[1] / s.a, w[2] / s.b)
    o[i] = wp.vec3(wp.length(u), wp.length(w), 0.0); c = c + s.dt * (u + w); R = wp.length(c)
    if R > 0.97: c = c * (0.97 / R)
    x[i] = c

def waves(seed, n=64):
    """swirls of 5 to 10 tile cells: one octave"""
    r = np.random.default_rng(seed); k = np.fft.fftfreq(n) * n; K = np.stack(np.meshgrid(k, k, k, indexing="ij")); m = np.sqrt((K ** 2).sum(0)); band = (m > n / 10.5) & (m < n / 5.25)
    a = np.stack([np.fft.fftn(r.standard_normal((n, n, n))) for _ in range(3)]) * band; w = np.cross(K, a, axis=0) * 1j; v = np.real(np.fft.ifftn(w, axes=(1, 2, 3)))
    return np.moveaxis(v / np.sqrt((v ** 2).sum(0).mean()), 0, -1).astype(np.float32)

def glowed(em, sg, size):
    from scipy.ndimage import gaussian_filter, zoom
    f = int(min(16, max(1, sg / 4))) if size >= 960 else 1
    while em.shape[0] % f or em.shape[1] % f: f -= 1
    e = em if f == 1 else em.reshape(em.shape[0] // f, f, em.shape[1] // f, f, 3).mean((1, 3))
    e = np.stack([gaussian_filter(e[..., q], sg / f) for q in range(3)], -1)
    return e if f == 1 else zoom(e, (f, f, 1), order=1, mode="nearest", grid_mode=True)

class Cloud:
    def __init__(c, seed, o, t0=1.0):
        c.o, c.t, c.n = o, t0, 0; LAW.own = 2 * float(np.random.default_rng(seed + 970).random()) - 1
        r = np.random.default_rng(seed); c.r = np.random.default_rng(seed + 100)
        f32 = lambda v, ty=float: wp.array(np.asarray(v, np.float32), dtype=ty)
        nz_ = uneven(seed); globals()['MEAN'] = float(nz_.mean()); c.noise = f32(nz_); c.tile = f32(waves(5), wp.vec3)
        z = lambda ty: wp.zeros((NX, NX, NZ), dtype=ty)
        c.m, c.m1, c.f, c.k = [z(wp.vec4) for _ in range(4)]; c.v = z(wp.vec3); c.E = wp.zeros((1, 1, 1), dtype=float)
        c.U = wp.zeros((2, 2, 2), dtype=wp.vec3)
        c.sx = [wp.zeros((6, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.cell = z(float); c.lab = z(float); c.hgt = wp.zeros((NX, NX, NZ), dtype=wp.vec2); c.ue = wp.zeros((NX // 2, NX // 2, NZ // 2), dtype=wp.vec3); c.wt = z(float); c.sp = np.array([0., .5] * 3); c.so = np.random.default_rng(seed + 90).random((6, 3)); c.sh = np.full(6, float(given(1.)[5] / NZ)); c.sl = np.array([v for m in range(3) for v in (SZ0 * R_ * .55 ** m,) * 2]); c.fld = [wp.zeros((NX // 4, NX // 4, NZ // 4), dtype=float) for _ in range(2)]
        c.T = wp.zeros((NX // 8, NX // 8, NZ // 8), dtype=float); c.cnt = wp.zeros(1, dtype=int); nb = NX * NX * NZ // 512
        c.on = [wp.zeros(nb, dtype=wp.vec3i) for _ in range(2)]; c.lm = c.lm1 = None; c.cells = []
        c.far = [wp.zeros((1, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.lobe_o = np.random.default_rng(seed + 950).random(3); c.lobe_n = nz_; c.lobe_d = np.random.default_rng(1).normal(size=(4000, 3)); c.lobe_d /= np.linalg.norm(c.lobe_d, axis=1)[:, None]; c.lobe_h = float(given(1.)[5] / NZ * .188 / (LOBE * R_)); c.lean = None; c.X = [wp.zeros((10, NX // 8, NX // 8, NZ // 8), dtype=wp.vec3) for _ in range(2)]; c.off = c.r.random((10, 3)); c.ph = np.array([0., .5] * 5)
        c.og, c.od, c.tau, c.th, c.inc = [z(float) for _ in range(5)]
        c.no1 = wp.zeros(1, dtype=float); c.none = wp.zeros((1, 1, 1), dtype=float); c.D = np.zeros(NZ)
        quat = lambda n: (lambda q: q / np.linalg.norm(q, axis=1)[:, None])(r.normal(size=(n, 4)))
        N = int(o.n); c.rel = np.sort(r.uniform(o.r0, o.r1, N))
        x = r.normal(size=(N, 3)); x *= ((1 - c.rel) * r.random(N) ** (1 / 3) / np.linalg.norm(x, axis=1))[:, None]
        c.air = np.random.default_rng(seed + 800).random(3)
        # more places for a flat cap: they wait with no size
        r2 = np.random.default_rng(seed + 700); M_ = 9 * N; x2 = r2.normal(size=(M_, 3)); x2 *= (.9 * r2.random(M_) ** (1 / 3) / np.linalg.norm(x2, axis=1))[:, None]; x2[:, 2] *= .6
        c.N0 = N; x = np.r_[x, x2]; c.rel = np.r_[c.rel, r2.uniform(o.r0, o.r1, M_)]; N += M_
        c.air = np.random.default_rng(seed + 800).random(3)
        c.cap = dict(x=f32(x, wp.vec3), rel=f32(c.rel), rot=f32(quat(N), wp.quat), q=f32(np.random.default_rng(o.seed + 50).permutation((np.arange(N) + .5) / N) if VAR else np.ones(N)), at=wp.zeros(N, dtype=wp.vec3), rad=wp.zeros(N, dtype=float), deep=f32(r.uniform(.85, 1.25, N)), lng=f32(np.ones(N)))
        c.P, c.Q = [z(float) if o.lumps else c.none for _ in range(2)]
        c.F = [wp.zeros((FX, FX, FZ), dtype=float) for _ in range(4)]; c.Fv = wp.zeros((FX, FX, FZ), dtype=wp.vec3); c.fo = c.r.random((2, 3)); c.fp = np.array([0., .5])
        c.r2 = np.random.default_rng(seed + 91); c.s = state(c.t, 1 / 12, o); wp.launch(first, c.m.shape, [c.s, c.noise, c.m, c.T])
    def ground(c, s, D):
        o = c.o; f = Ft(); f.rf, f.uf, f.H = front(c.t); f.t = c.t; f.dt = s.dt; f.wind = .5 * s.w0 if o.wind else 0.; f.loss = float(np.interp(c.t, [8, 30], [0, 1 / 160])) * (1 + 1.8 * LAW.lift); f.bare = .12 * LAW.lift; f.draw = 1 - .7 * sm(18, 45, c.t)
        c.fp += s.dt / (4 + c.t / 6)
        for q in (0, 1):
            if c.fp[q] >= 1: c.fp[q] %= 1; c.fo[q] = c.r.random(3)
        f.ph0, f.ph1 = [float(abs(math.sin(math.pi * v))) for v in c.fp]; f.o0, f.o1 = [wp.vec3(*[float(x) for x in v]) for v in c.fo]
        a, b, x, y = c.F; n = a.shape
        wp.launch(fpath, n, [s, f, c.noise, c.tile, D, c.Fv]); wp.launch(fcarry, n, [c.Fv, a, 1., x]); wp.launch(fcarry, n, [c.Fv, x, -1., y]); wp.launch(fsettle, n, [s, f, c.noise, c.Fv, a, x, y, b])
        c.F = [b, a, x, y]
    def give(c, s, L, hi, own, o, oq, side=0):
        """lumps by size, each size in a box of its own"""
        rel = L["rel"].numpy() if "np" not in L else L["np"]; L["np"] = rel
        reach = 1.35 * hi
        N = c.N0; edges = [0, N * 6 // 10, N * 9 // 10, N] + [N + (e_ + 1) * N for e_ in range(9)]
        for a, b in zip(edges[:-1], edges[1:]):
            if a >= c.many: break
            K = int(2 * reach * rel[a:b].max() / s.h) + 2
            wp.launch(put, (b - a, K, K, K), [s, L.get("left", c.no1), side, L.get("give", c.no1), L.get("fresh", c.no1), a, K, L["at"], L["rad"], L["lng"], L["rot"], L["q"], c.noise, own, o, oq])
    def source(c, s):
        o_ = c.o
        """how deep the layer is that the draught takes up whole: its flow is that through the stem's own circle higher up"""
        k = lambda R, rr: 1 - math.exp(-(R / rr) ** 2)
        A = [((s.W - s.wake * s.U), 1.5 * s.rs), (s.wake * s.U, .55 * s.a)]
        g = sum(W * rr ** 2 * k(o_.thin * s.rs, rr) for W, rr in A) / sum(W * rr ** 2 * k(3 * s.rs, rr) for W, rr in A)
        x = np.linspace(0, 1, 400); return 300 * (1 - LAW.old(c.t)) * float(np.interp(g, x * x * (3 - 2 * x), x)) * s.pull
    def step(c, dt):
        o = c.o; s = state(c.t, dt, o); c.n += 1; c.turn = getattr(c, 'turn', 0.) + s.om * dt; s.gro = 1 - math.exp(-(c.turn / BORN) ** 3)
        Dz = np.zeros(NZ); Dt = np.zeros(NZ)
        rg = np.random.default_rng(o.seed + 900).random(5); on_ = BULGE * sm(.9 * ROLL, 2.5 * ROLL, c.t) + EARLYB * (1 - s.free) * sm(.5 * ROLL, 1. * ROLL, c.t) * (1 - sm(.9 * ROLL, 2.5 * ROLL, c.t)); c.zg = getattr(c, 'zg', 0.) + .55 * s.W * dt       # the waves climb slower than the dust
        s.w1 = wp.vec4(.13 * on_ * (1 + ROPE * s.free) * (1 + WWAVE * LAW.gale * (1 - s.free)), 6.283 * rg[0], 6.283 * rg[1], c.zg); low_ = s.zc - 1.05 * s.b
        s.w2 = wp.vec4(1 - (1 - LONG) * s.free, 0., low_ + .1 * s.b, .3 * on_ * (1 - s.late * (s.free if WAISTL < .5 else 1)))
        if s.free > 0:                                       # where the head of the free stem stands
            base = s.zc - (.9 - .35 * TAPER) * s.b; c.zf = getattr(c, 'zf', 60.); c.zf = min(base, c.zf + dt * s.W * s.pull * max(.15, sm(0, 300, c.zf))); s.zf = c.zf - .5 * s.rs
            s.plug = PLUG * s.free * sm(0, (.7 + 1.3 * TAPER) * s.b, base - c.zf); az = 6.283 * rg[4] + c.t / 9; s.tx, s.ty = TILT * math.cos(az) * s.plug, TILT * math.sin(az) * s.plug
            s.head = 1. * s.free * s.W * s.pull * sm(60, 250, c.zf) * sm(0, 1.2 * s.b, base - c.zf)
        if o.wind:                                       # the axis: where the wind has taken what now stands at a height
            z = (np.arange(NZ) + .5) * s.h; w = s.w0 + (s.w5 - s.w0) * np.clip(z / s.zw, 0, 1)
            cap = (z > s.zc - s.b) & (z < s.top); above = z > s.zc - s.b; zr = z * LAW.L
            lay = GUST / LAW.L ** .5 * sum(k_ * math.exp(-(6 * s.rs * LAW.L / l_) ** 2) * np.sin(6.283 * (zr / l_ + f_)) for k_, l_, f_ in zip((1., .8, .6), (9000., 4300., 2000.), c.air)) * np.clip(zr / 500., 0, 1); add = WLAY * LAW.gale * GUST / LAW.L ** .5 * sum(k_ * math.exp(-(4 * s.rs * LAW.L / l_) ** 2) * np.sin(6.283 * (zr / l_ + f_)) for k_, l_, f_ in zip((1., .7), (1100., 480.), c.air[::-1])) * np.clip(zr / 250., 0, 1) * sm(8, 20, c.t)
            m_ = (lay[cap].mean(), add[cap].mean()); add = np.where(above, m_[1] + min(1., WCAP * LAW.gale) * np.where(z < s.top, lay + add - m_[0] - m_[1], 0), add); lay = np.where(above, m_[0], lay)
            s.wm = float(w[cap].mean()); w = np.where(above, s.wm, w)
            W = np.where(above, s.U, s.W * np.clip(.25 + .75 * z / 300, 0, 1))
            rel = (W - z * s.grow) / s.h
            new = c.D; n = max(1, math.ceil(float(np.abs(rel).max()) * dt / .8))       # less than a cell a step, or the axis blows up
            new = getattr(c, 'base', new)
            for _ in range(n): new = new + dt / n * (w + lay - np.where(rel > 0, rel * np.diff(new, prepend=0.), rel * np.diff(new, append=new[-1])))
            if LIMIT > 0:
                sm_ = lambda v: np.convolve(np.pad(v, 2, 'edge'), np.ones(5) / 5, 'valid'); ga = sm_(np.abs(np.gradient(new) / s.h)); ua = w + lay; on_z = (z < s.top) & (z > 2 * s.h)
                Kb = LIMIT * 2 * float(ua[on_z].std()) / GMAX * np.interp(z, [s.zc - 1.5 * s.b, s.zc - .5 * s.b], [min(2 * s.rs, .5 * s.b), .5 * s.b]) * np.minimum(4., (ga / GMAX) ** 2) / s.h ** 2; Kb = np.minimum(Kb[1:], Kb[:-1]) * .5 + np.maximum(Kb[1:], Kb[:-1]) * .5
                nb = max(1, math.ceil(float(Kb.max()) * dt / .2))
                for _ in range(nb): fl = Kb * np.diff(new); new = new + dt / nb * (np.append(fl, 0.) - np.insert(fl, 0, Kb[0] * new[0] * 0.))
                if c.n % 60 == 0: print(f"limit {c.t:.0f}: strain of the axis {float(ga[on_z].max()):.2f}, K {float(Kb.max()) * s.h ** 2:.0f}", flush=True)
            if LAW.gale > 0:                                 # what its own layers have shifted, apart: the eddies of that shear hold its strain
                da = getattr(c, 'Da', np.zeros(NZ)); sh = np.gradient(add) / s.h; in_ = cap & (z < s.top - 2 * s.h); st_ = ~above & (z > 2 * s.h)
                Sc, Ss = [float(np.sqrt((sh[q_] ** 2).mean())) if q_.any() else 0. for q_ in (in_, st_)]; c.gc = getattr(c, 'gc', 0.) + Sc * dt; c.gs = getattr(c, 'gs', 0.) + Ss * dt
                Kc, Ks = Sc * (.5 * s.b) ** 2 / GMAX, Ss * min((2 * s.rs) ** 2, (.5 * s.b) ** 2) / GMAX; K = np.where(above, Kc, Ks) / s.h ** 2
                n = max(1, math.ceil(max(float(np.abs(rel).max()) * dt / .8, float(K.max()) * dt / .2)))
                for _ in range(n): up_ = np.diff(da, prepend=0.); dn_ = np.diff(da, append=da[-1]); da = da + dt / n * (add - np.where(rel > 0, rel * up_, rel * dn_) + K * (dn_ - up_))
                c.Da = da; c.base = new; new = new + da; s.soft = (1 - KEEPS) * (1 - math.exp(-max(0., c.gc - SOFT0) / SOFT1)); ss_ = 1 - math.exp(-max(0., c.gs - SOFT0) / SOFT1)
                s.mixc, s.mixs = min(.15, MIX * s.soft * Kc * dt / s.h ** 2), min(.15, MIX * ss_ * Ks * dt / s.h ** 2)
                if c.n % 60 == 0: print(f"strain {c.t:.0f}: worked cap {c.gc:.2f} stem {c.gs:.2f}; stands cap {np.abs(np.gradient(da) / s.h)[in_].max():.2f} stem {np.abs(np.gradient(da) / s.h)[st_].max():.2f}; soft {s.soft:.2f} mix {s.mixc:.3f} {s.mixs:.3f} K {Kc:.0f} {Ks:.0f} h {s.h:.1f} b {s.b:.0f} dt {dt:.3f}", flush=True)
            Dz = np.gradient(c.D) / s.h; Dt = np.where(above, s.wm - s.U * Dz, w - W * Dz)
            c.D = new; s.drift = float(Dt[0])
        s.soft = max(s.soft, LATESOFT * s.worn); k_ = min(.15, LATEMIX * s.worn * dt * LAW.T / (s.h * LAW.L) ** 2); s.mixc = max(s.mixc, k_); s.mixs = max(s.mixs, k_)
        D, Dz, Dt = [wp.array(v.astype(np.float32), dtype=float) for v in (c.D, Dz, Dt)]
        big = o.big * 1.05 * max(s.b, 333.) / s.h; born = np.zeros(10)
        if not hasattr(c, 'el'): c.el = np.array([big * .5 ** (q // 2) for q in range(10)])
        for q in range(10):                                  # an eddy lives while it turns once: its size over its speed
            l = c.el[q]; c.ph[q] += dt * o.cap * s.V / s.h * (l / big) ** (1 / 3) / l * o.life
            if c.ph[q] >= 1: c.ph[q] %= 1; born[q] = 1; c.off[q] = c.r.random(3); c.el[q] = big * .5 ** (q // 2)
        if REST:
            if hasattr(c, 'kept'): s.kx, s.kz, s.kd, s.zm, s.hm = c.kept
            if not hasattr(c, 'w1'): c.w1 = wp.zeros(c.X[0].shape[1:], dtype=wp.vec3)
            wp.launch(one, c.w1.shape, [c.U, s, D, Dz, Dt, c.w1])
        rid = lambda X, bn: (wp.launch(ridey, X[0].shape, [c.w1, X[0], bn, X[1]]) if REST else wp.launch(ridex, X[0].shape, [c.U, s, D, Dz, Dt, X[0], bn, X[1]]), X.reverse())
        rid(c.X, L8(*born))
        sb = np.zeros(10)
        for q in range(6):                                # a billow lives as long as it takes to rise by its own size
            l = c.sl[q]; c.sp[q] += dt * SWELL * math.sqrt(9.81 * l) / l * QUICK
            if c.sp[q] >= 1: c.sp[q] %= 1; sb[q] = 1; c.so[q] = c.r2.random(3); c.sl[q] = SZ0 * s.a * .55 ** (q // 2); c.sh[q] = s.h
        rid(c.sx, L8(*sb))
        if c.t < 4.5 * TR: rid(c.far, L8(*[0.] * 10))
        sk = Sk(); sk.far = c.far[0]; sk.hf = c.lobe_h; c.lean = lean(c) if c.lean is None or (c.n % 4 == 0 and c.t < 4.5 * TR) else c.lean; sk.lean = wp.vec4(*[float(v) for v in c.lean]); sk.of = wp.vec3(*[float(v) for v in c.lobe_o]); sk.nz = c.noise; sk.x = c.sx[0]; sk.off = wp.array(c.so.astype(np.float32), dtype=wp.vec3); sk.w = L6(*np.abs(np.sin(np.pi * c.sp))); sk.h0 = L6(*c.sh); sk.l = L6(*c.sl); sk.amp = SWELL * (1 - s.par + s.par * CROWN * (1 - sm(CROWN0, CROWN1, c.t / TR))) * max(1e-3, 1 - s.own)
        e = Ed(); e.tile = c.tile; e.x = c.X[0]; e.off = wp.array(c.off.astype(np.float32), dtype=wp.vec3); e.w = L8(*np.abs(np.sin(np.pi * c.ph))); e.big = big; e.l = L8(*c.el); e.cap = o.cap * (1 + WTORN * LAW.gale * sm(16, 35, c.t)); e.stem = o.stem
        e.crisp = o.crisp; e.edge = o.edge; e.lumps = max(1e-6, o.lumps * (1 - s.soft) * s.keep); e.out = o.fade * s.keep; e.feed = o.feed; e.cool = o.cool * fire_rate(); e.zs = c.source(s); c.up = getattr(c, 'up', 0.) + s.W * dt / (5 * s.rs); e.clock = c.up % 1000
        c.cnt.zero_(); wp.launch(find, c.T.shape, [c.T, c.on[1], int(1.6 * e.zs / s.h / 8), 3 * s.rs / s.h + 8, c.cnt]); n = int(c.cnt.numpy()[0]); on = c.on[1]; c.cells.append(n * 512)
        # the buffer to write in holds the step before the last: its blocks are emptied first
        if c.lm1 is not None: wp.launch(wipe, (c.lm1.shape[0], 512), [c.lm1, c.m1])
        full = (n, 512); c.T.zero_()
        C = c.cap; c.many = min(10. * c.N0, c.N0 * s.flat ** -1.6); wp.launch(ride, C['x'].shape, [s, e, C['x'], C['rel'], C['deep'], C['rot'], C['q'], C['at'], C['rad'], c.many])
        if c.t < 13:
            if not hasattr(c, 'tr'):
                q = np.random.default_rng(1); f = q.random(600) * 6.283; z = q.uniform(.75, .95, 600); n_ = np.sqrt(1 - z * z); c.tr = wp.array((np.stack([n_ * np.cos(f), n_ * np.sin(f), z], 1) * .9).astype(np.float32), dtype=wp.vec3); c.tv = wp.zeros(600, dtype=wp.vec3)
            wp.launch(trace, 600, [s, e, c.tr, c.tv])
            if int(c.t + dt) > int(c.t):
                y_ = c.cap['x'].numpy(); print('parcels move', f"{np.linalg.norm(y_ - getattr(c, 'y_', y_), axis=1).mean() / max(1e-3, c.t + dt - getattr(c, 'ty', 0)) * s.a:.0f} m/s"); c.y_ = y_; c.ty = c.t + dt
                x = c.tr.numpy(); v = c.tv.numpy(); print(f"path {c.t + dt:4.1f} s: ring {v[:, 0].mean() * s.a:4.0f} m/s, eddies {v[:, 1].mean() * s.a:4.0f} m/s; height in the cap {x[:, 2].mean():+.2f} +-{x[:, 2].std():.2f}, out {np.hypot(x[:, 0], x[:, 1]).mean():.2f}; turned {math.degrees(c.turn):.0f} deg", flush=True)
        if int(c.t / 4) != int((c.t - dt) / 4) and c.t > 7: c.y9 = (C['x'].numpy()[:c.N0], c.t, s.om)
        if getattr(c, 'y9', None) and c.t - c.y9[1] >= .5:
                y0 = C['x'].numpy()[:c.N0]
                yy, tt, om_ = c.y9; v = (y0 - yy) / (c.t - tt); rr = np.maximum(np.hypot(yy[:, 0], yy[:, 1]), .05); vr = (v[:, 0] * yy[:, 0] + v[:, 1] * yy[:, 1]) / rr; hr, hz = om_ * yy[:, 2] * rr, om_ * (1 - 2 * rr ** 2 - yy[:, 2] ** 2)
                rc = rr.mean(); zc_ = yy[:, 2].mean(); qr = rr - rc; qz = yy[:, 2] - zc_; w_ = (qz * vr - qr * v[:, 2]).sum() / (qr ** 2 + qz ** 2).sum(); print(f"roll {c.t:5.1f}: the lumps go round the ring {w_ * 57.3:+.1f} degrees/s, {w_ / om_:+.2f} of its rate; ring {om_ * s.b:.0f} m/s, eddies {o.cap * CHURN * s.V:.0f}, rr {rc:.2f} z {zc_:+.2f}", flush=True)
                c.y9 = None
        tick(c, 'else'); 
        c.live = on; c.nlive = n
        if MODE > 1 and c.t > OFF0 - .5:
            if not FAST: own_air(c, s, e)
            else:
                c.acc = getattr(c, 'acc', 0.) + dt
                if c.n % SKIP == 0 or not hasattr(c, 'kept'): s.dt = c.acc; c.acc = 0.; quick_air(c, s, e); s.dt = dt
                else: s.kx, s.kz, s.kd, s.zm, s.hm = c.kept
        tick(c, 'air')
        if s.par < 1 or (REST > 1 and s.own >= 1): wp.launch(stirs, (n, 64), [on, s, e, c.ue])
        wp.launch(paths, full, [c.U, on, s, D, Dz, Dt, e, sk, c.m, c.cell, c.lab, c.hgt, c.ue, c.v]); wp.launch(carry, full, [on, c.v, c.m, 1., c.f]); wp.launch(carry, full, [on, c.v, c.f, -1., c.k])
        if o.lumps and s.par > 0 and (not REST or s.own < 1 or (c.n % 2 == 0 and (REST < 2 or s.free > 0 or getattr(c, 'hot', True)))): c.P.zero_(); c.Q.zero_(); c.give(s, c.cap, s.a * s.flat, 5000., c.P, c.Q)
        wp.launch(settle, full, [on, s, e, c.P, c.Q, c.cell, c.lab, c.hgt, c.noise, c.v, c.m, c.f, c.k, c.m1, c.T])
        # blocks left behind are emptied in the scratch arrays too, or old smoke would be read at the edge
        wp.launch(wipe, full, [on, c.f])
        if not REST or s.own < 1: c.ground(s, D)
        else:
            c.gdt = getattr(c, 'gdt', 0.) + dt
            if c.n % 2: s.dt = c.gdt; c.gdt = 0.; c.ground(s, D); s.dt = dt
        if c.lm is None: c.m.zero_()
        c.lm, c.lm1 = wp.clone(on[:n]), c.lm; c.m, c.m1 = c.m1, c.m
        tick(c, 'smoke'); c.t += dt; c.ldt = dt; c.s = s
        if TIMES and c.t < 30: c.parts = {}; c.nt = 0
        tick(c, 'end')
        if DUMP and MODE > 1 and hasattr(c, 'hb') and any(c.t - dt < float(q) <= c.t + 1e-6 for q in DUMP.split(',')): y = c.U.shape[1] // 2; np.savez_compressed(f'{OUT}-{c.t:.0f}.npz', u=c.U.numpy()[:, y], g=c.gc_.numpy()[:, y], b=c.hb.numpy()[:, y], d=c.sd.numpy()[:, y], h=s.h, zc=s.zc, a=s.a, bb=s.b)
    def glowfield(c, s):
        """light out of the depth on every fourth cell, 0 to 1: ten passes"""
        y, w = wp.zeros_like(c.fld[0]), wp.zeros_like(c.fld[0]); N = y.shape
        wp.launch(lamps, N, [c.m, core_k(c.t), s.tone, y, w]); wp.copy(c.fld[0], y)
        for _ in range(8): wp.launch(seep, N, [y, w, c.fld[0], c.fld[1]]); c.fld.reverse()
        wp.launch(spread, N, [c.fld[0], 1, c.fld[1]]); c.fld.reverse()
    def back(c):
        if getattr(c, 'kept_', None): c.m, c.t = c.kept_; c.kept_ = None
        return True
    def show(c, t):
        f = 1 - (c.t - t) / max(1e-6, getattr(c, 'ldt', 1.))
        if f > .99 or c.lm is None: return
        if not hasattr(c, 'mb'): c.mb = wp.zeros_like(c.m)
        c.mb.zero_(); wp.launch(between, (c.lm.shape[0], 512), [c.lm, c.v, c.m1, c.m, max(0., f), c.mb]); c.kept_ = (c.m, c.t); c.m, c.t = c.mb, t
    def light(c, s):
        kg = min(KG * .075 * 519 / s.a, .8 / s.h); kg = min(kg, (OPA + (.8 - OPA) * s.roll) / s.h); kd = 40 / (2 * s.rs) / 113 * (1 - WFAINT * LAW.gale * LAW.lift); kg *= LAW.thin(c.t); kd *= LAW.thin(c.t); s.e0 = .5 * kg * s.h; s.bare = getattr(c, 'bare', 0.)
        wp.launch(fields, c.m.shape, [s, c.m, c.E, kg, kd, c.og, c.od, c.tau, c.th, c.inc, core_k(c.t), c.wt])
        c.glowfield(s)
        sun, sky = wp.zeros_like(c.tau), wp.zeros_like(c.tau)
        d = np.array([.72, SUNY, .60]); d /= np.linalg.norm(d)
        wp.launch(look.shade, sun.shape, [c.tau, wp.vec3(*d), 110, sun]); wp.launch(look.shade, sky.shape, [c.tau, wp.vec3(0., 0., 1.), 40, sky])
        side = wp.zeros_like(c.tau); b = np.array([-.55, -.75, .10]); b /= np.linalg.norm(b); wp.launch(look.shade, side.shape, [c.tau, wp.vec3(*b), 40, side]); wp.launch(both, sky.shape, [side, .4 + (LEFT - .4) * s.side, sky])
        acc = wp.zeros(1, dtype=wp.vec4); wp.launch(skin, c.tau.shape, [s, c.tau, c.th, core_k(c.t), acc]); q = acc.numpy()[0]; L = q[:3] / max(1., q[3]); Y = max(1e-6, float(L.max())); L = 1.8 * (1 - np.exp(-.3 * Y ** (GAMMA - 1) * L))
        lit = wp.zeros_like(c.tau); wp.launch(firelit, c.tau.shape, [s, c.tau, lit])
        return s, sun, sky, L, lit, d
    def feet(c, s, d):
        DD = wp.array(c.D.astype(np.float32), dtype=float); kf = .05; F = c.F[0]; Fs, Fk = wp.zeros_like(F), wp.zeros_like(F)
        wp.launch(fshade, F.shape, [F, kf, c.tau, DD, s.h, wp.vec3(*d), 60, Fs]); wp.launch(fshade, F.shape, [F, kf, c.tau, DD, s.h, wp.vec3(0., 0., 1.), 20, Fk])
        return DD, kf, F, Fs, Fk
    def picture(c, left, wide, tall, size, under=0):
        ck = (c.n, c.t, getattr(c, 'bare', 0.)); s = state(c.t, .1, c.o) if getattr(c, 'ck', None) != ck else c.lt[0]
        if getattr(c, 'ck', None) != ck: c.lt = c.light(s); c.ck = ck
        s, sun, sky, L, lit, d = c.lt
        px = wide / size; img = wp.zeros((int(round(tall / px)) // 2 * 2, size), dtype=wp.vec3)
        if getattr(c, 'fk', None) != ck: c.ft = c.feet(s, d); c.fk = ck
        DD, kf, F, Fs, Fk = c.ft
        hot = wp.zeros_like(img)
        wp.launch(view, img.shape, [c.wt, c.fld[0], s, c.tau, c.od, c.th, c.inc, sun, sky, lit, wp.vec3(*[float(v) for v in L]), core_k(c.t), s.h, px, left, under, DD, F, Fs, Fk, kf, img, hot])
        im = img.numpy(); em = hot.numpy(); now = min(1., float(np.minimum(1, em[..., 0] / .7).sum()) * px * px / (math.pi * s.a * s.b) * 1.2); c.seen = now + (getattr(c, 'seen', now) - now) * math.exp(-(c.t - getattr(c, 'ts', c.t)) / (.25 * TR)); c.ts = c.t; c.dim = (DIM + (EYE - DIM) * s.blind) * c.seen; c.cold = im - em; c.glow = em; c.halo = np.zeros_like(im); im = (im - em) * (1 - (DIM + (EYE - DIM) * s.blind) * c.seen) + em
        if em.max() > .02:                               # light scattered in the lens and the air: three widths, in metres of the ball
            from scipy.ndimage import gaussian_filter
            b = sum(w * glowed(em, s.a * k / px, size) for w, k in ((.14, .06), (.14 * BLOOM * (.2 + .8 * c.seen), .22), (.16 * BLOOM * (.2 + .8 * c.seen), .7)))
            b = b * (1 + GLOW * s.blind); c.halo = b; im = 1 - (1 - np.clip(im, 0, 1)) * (1 - np.clip(b, 0, 1))
        return (np.clip(im, 0, 1) ** (1 / 1.25) * 255).astype(np.uint8)

if __name__ == "__main__":
    a = argparse.ArgumentParser()
    a.add_argument("out"); a.add_argument("--kt", type=float, default=15, help="yield, kt"); a.add_argument("--hob", type=float, default=0, help="burst height, m"); a.add_argument("--seed", type=int, default=1)
    a.add_argument("--wind", type=lambda v: [float(q) for q in v.split(",")], default=[2., 5.]); a.add_argument("--shed", type=float, default=.45)
    a.add_argument("--marks", default="6,10,22,60,120,260", help="in 15 kt seconds: real ones are (kt/15)^.2 times as long"); a.add_argument("--one", type=float, default=0, help="metres a pixel of the picture to one scale")
    a.add_argument("--size", type=int, default=420); [a.add_argument("--" + k, type=float, default=v) for k, v in dict(cap=.95, stem=.13, big=1., life=1., crisp=0., thin=.55, edge=1.4, lumps=20., fade=1.5, ring=1., n=20, r0=.35, r1=.55, feed=2., cool=.35).items()]
    a.add_argument("--show", default=""); a.add_argument("--skip", type=int, default=1); a.add_argument("--same", type=float, default=0, help="metres a pixel: the film in true time and to one scale, 480 x 540"); a.add_argument("--film", default=""); a.add_argument("--till", type=float, default=150); a.add_argument("--near", default="")
    o = a.parse_args(); o.tornado = 0; o.vmax = 0
    LAW = Law(o.kt, o.hob); l = LAW; OUT = o.out
    print(f"{o.kt:g} kt at {o.hob:.0f} m: R {l.R:.0f} m, {l.hr:.2f} R high, soil {l.soil:.3f}, free {l.lift:.2f}")
    c = Cloud(o.seed, o); c.step(1e-3); c.t = 1.; c.n = 0; marks = [float(v) for v in o.marks.split(",") if v]; end = marks[-1]; cost = []; real = []; film = []
    if o.show:                                               # a: 1..30 at 12 a second, b: then one a half second, in 15 kt time; each film to its own scale, fixed through each half
        os.makedirs(o.show, exist_ok=True); A, B = [max(q, given(t_)[0] * 1.06 / 690, given(t_)[1] * 2.5 / 480) for q, t_ in ((7., 30.), (12., o.till))]
        C2 = given(min(150., o.till))[0] * 1.15 / 690; A = lambda t: max(2 * given(30. / LAW.T)[1] / 328 if o.kt < 100 else 0., C2 if o.kt > 100 else 0.); film = [((7 + k / 24) / LAW.T, f"f-{k:04d}", A(0)) for k in range(0, 24 * (23 if o.kt < 100 else 53) + 1)] + [((30 + k / 4) / LAW.T, f"f-{552 + k:04d}", A(0) * (C2 / A(0)) ** sm(30, 110, 30 + k / 4)) for k in range(1, (int(4 * (o.till * LAW.T - 30)) if o.kt < 100 else 0) + 1)]; film = [f_ for f_ in film if f_[0] >= 1.]; B = A(0); A = A(0)
        print(f"film: a {A * LAW.L:.1f} m a pixel, b {B * LAW.L:.1f}; real seconds = t x {LAW.T:.3f}", flush=True)
    if o.film:                                               # one picture a 1/24 s to 30 s, then one a 1/4 s: six times as quick. One camera, it draws back by the law's own height and width, smoothed, never forward
        os.makedirs(o.film, exist_ok=True); g_ = np.geomspace(.5, 200, 400); w_ = np.log([max(1.16 * q[0], 1.3 * 2 * q[1]) for q in map(given, g_)])
        w_ = np.maximum.accumulate(np.convolve(np.pad(w_, 30, "edge"), np.hanning(61) / np.hanning(61).sum(), "valid")); wide = lambda t: 1.03 * float(np.exp(np.interp(math.log(t), np.log(g_), w_)))
        film = [(1 + k / 24, f"f-{k:04d}", 0) for k in range(696)] + [(30 + k / 4, f"f-{696 + k:04d}", 0) for k in range(481)]
        if o.same: film = [((1 + k / 24) / LAW.T, f"f-{k:04d}", 0) for k in range(696)] + [((30 + k / 4) / LAW.T, f"f-{696 + k:04d}", 0) for k in range(481)]; c.t = min(c.t, film[0][0])
        print(f"film: one clock, real seconds = t x {LAW.T:.3f}; the picture {wide(1) * LAW.L / 1e3:.2f} km wide at 1 s, {wide(30) * LAW.L / 1e3:.2f} at 30, {wide(150) * LAW.L / 1e3:.2f} at 150", flush=True)
    near = [((float(t) + .25 * i) / LAW.T, float(t), i) for t in o.near.split(",") if t for i in range(9)]; marks += [near[-1][0] + .01] if near else []
    while marks or film:
        while near and c.t >= near[0][0] - 1e-3:
            t_, t0, i = near.pop(0); g0, g1 = given(t0 / LAW.T), given((t0 + 2) / LAW.T); hi = g1[0] + .15 * g1[2]; lo = max(0., g0[0] - 3.1 * g0[2]); w = 1.12 * max(hi - lo, 2.5 * g1[1]); px = w / 800
            Image.fromarray(c.picture(-w / 2, w, w, 800, int(round(-(hi + .02 * w - w) / px)))).resize((400, 400), Image.BOX).save(f"{o.out}-near{t0:g}-{i}.png")
        while c.back() and film and c.t >= film[0][0] - 1e-3:
            t_, n_, px = film.pop(0); c.show(t_)
            if o.same:
                for d_, tw in (("young", 30.), ("whole", 150.)):
                    if tw < 40 and t_ * LAW.T > 30: continue
                    os.makedirs(o.film + "-" + d_, exist_ok=True); w = 1.05 * max(max(1.16 * q[0], 1.3 * 2 * q[1]) for q in map(given, np.linspace(1. / LAW.T, tw / LAW.T, 60))); x = .5 * tw * 2.5 / LAW.L if tw > 40 else 0.
                    Image.fromarray(c.picture(x - w / 2, w, w, 1080, 36)).resize((720, 720), Image.LANCZOS).save(f"{o.film}-{d_}/{n_}.png", compress_level=3)
                w = 480 * o.same / LAW.L; x = .5 * 75 * 2.5 / LAW.L
                c.picture(x - w / 2, w, w * 1.125, 960, 40); pair = []
                for q in (c.cold, c.glow, c.halo): q = np.clip(q, 0, 1); pair.append(np.sqrt(q.reshape(540, 2, 480, 2, 3).mean((1, 3))) * 255)
                Image.fromarray(np.concatenate(pair).round().astype(np.uint8)).save(f"{o.film}/{n_}.png", compress_level=3); open(f"{o.film}/dim.txt", "a").write(f"{n_} {c.dim:.4f}\n")
                if not film:                                 # the last one, 150 s true: once with its sky and once without, 17.5 m a pixel, twice as fine
                    px = 17.5 / 2 / LAW.L; n = 1600; raw = []
                    for c.bare in (0., 1.): c.picture(x - n * px / 2, n * px, 2200 * px, n, 60); raw.append(c.cold + c.glow)
                    c.bare = 0.; np.savez_compressed(f"{o.film}/wide.npz", sky=raw[0].astype(np.float16), bare=raw[1].astype(np.float16))
                continue
            if o.film:
                w = wide(t_); x = .5 * float(np.interp(.6 * given(t_)[0], (np.arange(NZ) + .5) * given(t_)[5] / NZ, c.D))
                Image.fromarray(c.picture(x - w / 2, w, w, 1440, 48)).resize((720, 720), Image.BOX).save(f"{o.film}/{n_}.png", compress_level=3); continue
            big = 2 if t_ < 17 else 1; im = Image.fromarray(c.picture(-240 * px, 480 * px, 720 * px, 480 * big, 20 * big))
            (im.resize((480, 720), Image.BOX) if big == 2 else im).save(f"{o.show}/{n_}.png", compress_level=1)
        if marks and c.t >= marks[0] - 1e-3:
            t = marks.pop(0); p = given(t); w = max(.95 * p[0], 1.25 * 2 * p[1], 1900.); x = float(np.interp(.6 * p[0], (np.arange(NZ) + .5) * p[5] / NZ, c.D))
            Image.fromarray(c.picture(x - w / 2, w, w * 1.15, o.size, 6)).save(f"{o.out}-{t:g}.png")
            if t <= 30:                                      # close: the ball and what is under it
                top = p[0]
                if LAW.hr < 1: W_ = 1.12 * top; im = c.picture(x - W_ / 2, W_, W_, 560, 8)
                else:
                    W_ = 4.4 * p[1]; px = W_ / 560; wf = max(1.1 * top + .3 * W_, W_); im = c.picture(x - wf / 2, wf, wf, int(wf / px), 8); n_ = im.shape[0]; zc = n_ - 8 - int((p[3] - .25 * p[2]) / px); y0 = min(max(0, zc - 280), n_ - 560); x0 = im.shape[1] // 2 - 280; im = im[y0:y0 + 560, x0:x0 + 560]
                Image.fromarray(im).save(f"{o.out}-{t:g}-close.png")
            if o.one:
                w1 = max(2.4 * p[1], .5 * p[0]) ; n = int(w1 * l.L / o.one) // 2 * 2; Image.fromarray(c.picture(x - w1 / 2, w1, 1.06 * p[0], n, 2)).save(f"{o.out}-{t:g}-one.png")
            G, Q = c.og.numpy(), c.od.numpy(); h = p[5] / NZ
            zz = (G * h > .15); hm = np.where(zz.any(2), NZ - np.argmax(zz[:, :, ::-1], 2), 0) * h; xy = (np.arange(NX) - HX) * h; rr_ = np.hypot(*np.meshgrid(xy, xy, indexing='ij')) / p[1]
            x_ = c.cap['x'].numpy()[:c.N0]; print(f"crown {t:g}: {(np.median(hm[rr_ < .15]) - np.median(hm[(rr_ > .45) & (rr_ < .55)])) / p[2]:+.2f} top over law {(hm.max() - p[0]) / p[2]:+.2f}; parcels at the pole {int(((np.hypot(x_[:, 0], x_[:, 1]) < .25) & (x_[:, 2] > .3)).sum())}", flush=True)
            h = p[5] / NZ; m = [measure.outline(G.sum(x) * h, Q.sum(x) * h, h) for x in (0, 1)]
            # how high the dust stands under the cap, on the axis
            d = Q[NX // 2 - 3:NX // 2 + 4].max((0, 1)) * 113 * h; z = (np.arange(NZ) + .5) * h; lo = np.nonzero(d < .05)[0]; gap = (p[0] - 2.2 * p[2] - (z[lo[0]] if len(lo) else 1e9)) * l.L
            if None not in m: print(f"{t:4.0f} -> {t * l.T:4.0f} s real: " + " ".join(f"{k} {np.mean([q[k] for q in m]) * l.L / 1000:.2f}" for k in ("top", "cap", "tall", "stem")) + f" km | law top {p[0] * l.L / 1e3:.2f} W {2 * p[1] * l.L / 1e3:.2f} H {2 * p[2] * l.L / 1e3:.2f} | gap {gap / 1e3:.2f} km | cell {h * l.L:.0f} m, live {c.cells[-1] / 1e6:.2f} M, U {p[0] and state(t, .1, o).U:.0f}", flush=True)
        s = c.s; dt = DTK / 12 if c.t < 30 and c.t > 9 else 1 / 12 if c.t < 30 else min(.6, max(1 / 12, 1.3 * s.h / (2.3 * s.V + 5)))      # a step carries the quickest smoke by a cell or so
        dt = min(dt, DTK / 12 if c.t < 30 else DTK * max(1 / 12, 2 * s.h / (3.5 * max(s.V, 8.)))) if MODE > 1 else dt
        dt = min([dt] + [max(1e-3, q - c.t) for q in marks[:1] + [f[0] for f in near[:1]]])
        wp.synchronize(); q = time.perf_counter(); prof = PROF and any(a_ <= c.t < a_ + 2 for a_ in (14, 22, 40)); prof and wp.timing_begin(cuda_filter=wp.TIMING_KERNEL | wp.TIMING_MEMSET | wp.TIMING_MEMCPY); t_ = c.t; c.step(dt); wp.synchronize(); cost.append(time.perf_counter() - q)
        if prof:
            d_ = globals().setdefault('KT', {}).setdefault(int(t_) // 2 * 2, [0, {}]); d_[0] += 1
            for r_ in wp.timing_end(): nm = r_.name.split(' ')[-1].split('_cuda')[0]; nm = nm.split('_')[0] if not nm.startswith('mem') else 'mem'; x_ = d_[1].setdefault(nm, [0, 0.]); x_[0] += 1; x_[1] += r_.elapsed; real.append(dt * l.T)
    k = np.array(c.cells[1:]) / 1e6; rt = np.cumsum(real)
    for lo, hi in ((0, 29), (29, 1e9)):
        q = [i for i in range(30, len(cost)) if lo <= rt[i] / l.T < hi]
        if q: print(f"{'young' if lo == 0 else 'grown'}: {1000 * np.median(np.array(cost)[q]):.1f} ms a step, {1 / np.mean(np.array(real)[q]):.1f} steps a real second, live cells {np.median(k[q]):.2f} M, most {k[q].max():.2f}")
    for a_, (n_, d_) in globals().get('KT', {}).items(): print(f"kernels at {a_} s, ms a step:", f"all {(sum(v[1] for v in d_.values()) - d_.get('most', (0, 0.))[1]) / n_:.1f};", ', '.join(f"{k} {v[1] / n_:.2f} x{v[0] / n_:.0f}" for k, v in sorted(d_.items(), key=lambda q: -q[1][1])[:24]))
    if TIMES and getattr(c, 'nt', 0): print('parts, ms a step:', {k: round(1000 * v / c.nt, 1) for k, v in c.parts.items()})
    print(f"MB on the card {(wp.get_device().total_memory - wp.get_device().free_memory) / 1e6:.0f}; {NX}x{NX}x{NZ}")
