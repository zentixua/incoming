# /// script
# requires-python = ">=3.10"
# dependencies = ["numpy", "warp-lang", "cantera", "pillow", "scipy"]
# ///
"""A great burst by causes alone, outside the game: compressible air on the card (NVIDIA Warp).

  tools/laptop_job.sh --gpu --wait <name> -- uv run tools/nuke_solve/solve.py --out <folder> [--cell 12] [--seed 1] [--till 150]
  uv run tools/nuke_solve/solve.py --test sod|still|thermal      checks with a known answer

Given: the yield, the height, the air of the place, the ground. Nothing else: no vortex, no form, no starting motion.
The flash is a still ball of hot air; the shock, its way back from the ground, the ring and the rise come out of the equations.

Equations: Euler with gravity, kept as departures from the air at rest. Finite volumes, WENO5 (Jiang and Shu 1996), HLLC (Toro 1994),
velocities at the face drawn together at low Mach number (Thornber 2008), low-storage RK3 (Williamson 1980); what is finer than the cell
is left to the scheme (implicit LES). Hot air: equilibrium of N2, O2, NO, N, O and ions (Cantera, NASA9).
Light: a share of the yield leaves as the thermal pulse (Glasstone and Dolan 1977, 7.85 ff.).
Dust: the wind's drag on the ground lifts it (Marticorena and Bergametti 1995).
Three boxes, each of twice the cell of the one before: the cloud keeps some 20 to 60 cells across its radius.
"""
import argparse
import json
import math
import os
import time

import numpy as np
import warp as wp

G = 9.81
RGAS = 287.05
KT = 4.184e12
NV = 7  # rho', mx, my, mz, E', rho*gas, dust
CFL = float(os.environ.get("CFL", "0.45"))
NW = 8  # rho', u, v, w, p', gas, dust/rho, p/(rho e)
E_LO, E_HI, E_N = 4.6, 8.6, 401
R_LO, R_HI, R_N = -5.0, 1.5, 27


# ---------------------------------------------------------------- the air
def hot_air(path):
    """Tables over log10 e, log10 rho: p/(rho e) and T. e is counted from 0 K with the cold air's heat capacity."""
    if os.path.exists(path):
        z = np.load(path)
        return z["g"], z["T"]
    import cantera as ct
    gas = ct.Solution("airNASA9.yaml")
    temps = np.concatenate([np.linspace(298.15, 3000, 120), np.linspace(3050, 20000, 240)])
    base = None
    g = np.zeros((E_N, R_N), np.float32)
    T = np.zeros_like(g)
    le = np.linspace(E_LO, E_HI, E_N)
    for j, lr in enumerate(np.linspace(R_LO, R_HI, R_N)):
        rho = 10 ** lr
        es, ps = [], []
        for t in temps:
            gas.TDX = t, rho, "N2:0.79,O2:0.21"
            gas.equilibrate("TV")
            es.append(gas.int_energy_mass)
            ps.append(gas.P)
        es = np.array(es)
        if base is None:
            base = es[0] - 298.15 * RGAS / 0.4
        es, ratio = es - base, np.array(ps) / (rho * (es - base))
        g[:, j] = np.interp(le, np.log10(es), ratio, left=0.4)
        T[:, j] = np.interp(le, np.log10(es), temps)
        cold = 10 ** le < es[0]
        T[cold, j] = 10 ** le[cold] * 0.4 / RGAS
        g[cold, j] = 0.4
    np.savez(path, g=g, T=T)
    return g, T


HEAT = 0.85
LAPSE, MIXED = 0.0065, 0.0   # K/m, and up to what height the lowest air is as good as mixed (9 K/km)


def still_air(nz, h, neutral):
    """Pressure at faces, density and pressure in cells: the site at 940 m, standard lapse to 11 km over the sea, then even."""
    p_ground, t_ground = 90500.0, 288.0
    z = np.arange(nz * 8 + 1) * h / 8
    if neutral:
        t = t_ground * np.ones_like(z) - z * G / (3.5 * RGAS)
    else:
        t = t_ground - LAPSE * np.minimum(z, 10060.0) - (0.009 - LAPSE) * np.minimum(z, MIXED)
    lnp = np.concatenate([[0], -np.cumsum(G / RGAS * 0.5 * (1 / t[1:] + 1 / t[:-1]) * h / 8)])
    p = p_ground * np.exp(lnp)
    pf = p[::8]
    rho = (pf[:-1] - pf[1:]) / (G * h)
    return pf, rho, 0.5 * (pf[:-1] + pf[1:])


@wp.struct
class Box:
    n: wp.vec3i
    h: float
    rho0: wp.array(dtype=float)
    p0: wp.array(dtype=float)
    pf: wp.array(dtype=float)
    g: wp.array2d(dtype=float)
    T: wp.array2d(dtype=float)
    drag: float
    walls: int
    round: int   # 1: the slice round the axis, x is the distance from it, one cell deep in y


@wp.func
def table(t: wp.array2d(dtype=float), e: float, rho: float):
    x = wp.clamp((wp.log10(wp.max(e, 1.0e3)) - 4.6) * 100.0, 0.0, 399.999)
    y = wp.clamp((wp.log10(wp.max(rho, 1.0e-6)) + 5.0) * 4.0, 0.0, 25.999)
    i = int(x)
    j = int(y)
    fx = x - float(i)
    fy = y - float(j)
    return (1.0 - fx) * ((1.0 - fy) * t[i, j] + fy * t[i, j + 1]) + fx * ((1.0 - fy) * t[i + 1, j] + fy * t[i + 1, j + 1])


@wp.kernel
def primitives(b: Box, q: wp.array4d(dtype=float), w: wp.array4d(dtype=float)):
    i, j, k = wp.tid()
    rho = wp.max(q[0, i, j, k] + b.rho0[k], 1.0e-4)
    q[0, i, j, k] = rho - b.rho0[k]
    u = q[1, i, j, k] / rho
    v = q[2, i, j, k] / rho
    s = q[3, i, j, k] / rho
    e0 = b.p0[k] / 0.4
    kin = 0.5 * rho * (u * u + v * v + s * s)
    ei = q[4, i, j, k] + e0 - kin
    low = rho * 5.0e4   # 70 K: a floor for the first moments of the shock
    if ei < low:
        ei = low
        q[4, i, j, k] = ei + kin - e0
    g = table(b.g, ei / rho, rho)
    w[0, i, j, k] = rho - b.rho0[k]
    w[1, i, j, k] = u
    w[2, i, j, k] = v
    w[3, i, j, k] = s
    # the cold air's departure straight from the kept departure: nothing is lost in rounding
    w[4, i, j, k] = g * (q[4, i, j, k] - kin) + (g - 0.4) * e0
    w[5, i, j, k] = q[5, i, j, k] / rho
    w[6, i, j, k] = q[6, i, j, k] / rho
    w[7, i, j, k] = g


@wp.func
def weno(a: float, b: float, c: float, d: float, e: float, eps: float):
    b0 = 13.0 / 12.0 * (a - 2.0 * b + c) * (a - 2.0 * b + c) + 0.25 * (a - 4.0 * b + 3.0 * c) * (a - 4.0 * b + 3.0 * c)
    b1 = 13.0 / 12.0 * (b - 2.0 * c + d) * (b - 2.0 * c + d) + 0.25 * (b - d) * (b - d)
    b2 = 13.0 / 12.0 * (c - 2.0 * d + e) * (c - 2.0 * d + e) + 0.25 * (3.0 * c - 4.0 * d + e) * (3.0 * c - 4.0 * d + e)
    # WENO-Z (Borges 2008)
    t = wp.abs(b0 - b2)
    w0 = 0.1 * (1.0 + (t / (b0 + eps)) * (t / (b0 + eps)))
    w1 = 0.6 * (1.0 + (t / (b1 + eps)) * (t / (b1 + eps)))
    w2 = 0.3 * (1.0 + (t / (b2 + eps)) * (t / (b2 + eps)))
    s = w0 + w1 + w2
    return (w0 * (2.0 * a - 7.0 * b + 11.0 * c) + w1 * (-b + 5.0 * c + 2.0 * d) + w2 * (2.0 * c + 5.0 * d - e)) / (6.0 * s)


@wp.func
def at(b: Box, w: wp.array4d(dtype=float), m: int, c: wp.vec3i, axis: int, s: int):
    """Value s cells along the axis: open sides, a mirror at the ground."""
    x = c
    x[axis] = c[axis] + s
    f = 1.0
    if x[axis] >= b.n[axis]:
        x[axis] = b.n[axis] - 1
    if x[axis] < 0:
        if axis == 2 or b.walls == 1:
            x[axis] = -1 - x[axis]
            if m == axis + 1:
                f = -1.0
        else:
            x[axis] = 0
    return f * w[m, x[0], x[1], x[2]]


@wp.func
def side(b: Box, w: wp.array4d(dtype=float), m: int, c: wp.vec3i, axis: int, eps: float):
    """Values at the face between c-1 and c from the left and from the right."""
    a0 = at(b, w, m, c, axis, -3)
    a1 = at(b, w, m, c, axis, -2)
    a2 = at(b, w, m, c, axis, -1)
    a3 = at(b, w, m, c, axis, 0)
    a4 = at(b, w, m, c, axis, 1)
    a5 = at(b, w, m, c, axis, 2)
    return wp.vec4(weno(a0, a1, a2, a3, a4, eps), weno(a5, a4, a3, a2, a1, eps), a2, a3)


@wp.kernel
def fluxes(b: Box, w: wp.array4d(dtype=float), axis: int, f: wp.array4d(dtype=float)):
    i, j, k = wp.tid()
    c = wp.vec3i(i, j, k)
    # the air at rest at this face
    if axis == 2:
        pb = b.pf[k]
        if k == 0:
            rb = b.rho0[0]
        elif k >= b.n[2]:
            rb = b.rho0[b.n[2] - 1]
        else:
            rb = 0.5 * (b.rho0[k] + b.rho0[k - 1])
    else:
        pb = b.p0[k]
        rb = b.rho0[k]
    r = side(b, w, 0, c, axis, 1.0e-10)
    un = side(b, w, 1 + axis, c, axis, 1.0e-3)
    ta = 1 + (axis + 1) % 3
    tb = 1 + (axis + 2) % 3
    ut = side(b, w, ta, c, axis, 1.0e-3)
    us = side(b, w, tb, c, axis, 1.0e-3)
    p = side(b, w, 4, c, axis, 1.0)
    gg = side(b, w, 7, c, axis, 1.0e-8)
    ga = side(b, w, 5, c, axis, 1.0e-10)
    du = side(b, w, 6, c, axis, 1.0e-10)
    rl = r[0] + rb
    rr = r[1] + rb
    pl = p[0]
    pr = p[1]
    gl = gg[0]
    gr = gg[1]
    # an impossible value at the face: the cells' own
    if rl < 0.3 * wp.min(r[2], r[3]) + 0.3 * rb or pl + pb < 0.3 * (wp.min(p[2], p[3]) + pb) or gl < 0.05 or gl > 0.7:
        rl = r[2] + rb
        pl = p[2]
        gl = gg[2]
        un[0] = un[2]
        ut[0] = ut[2]
        us[0] = us[2]
    if rr < 0.3 * wp.min(r[2], r[3]) + 0.3 * rb or pr + pb < 0.3 * (wp.min(p[2], p[3]) + pb) or gr < 0.05 or gr > 0.7:
        rr = r[3] + rb
        pr = p[3]
        gr = gg[3]
        un[1] = un[3]
        ut[1] = ut[3]
        us[1] = us[3]
    Pl = pl + pb
    Pr = pr + pb
    cl = wp.sqrt((1.0 + gl) * Pl / rl)
    cr = wp.sqrt((1.0 + gr) * Pr / rr)
    ml = wp.sqrt(un[0] * un[0] + ut[0] * ut[0] + us[0] * us[0]) / cl
    mr = wp.sqrt(un[1] * un[1] + ut[1] * ut[1] + us[1] * us[1]) / cr
    z = wp.min(1.0, wp.max(ml, mr))
    ul = 0.5 * ((1.0 + z) * un[0] + (1.0 - z) * un[1])
    ur = 0.5 * ((1.0 + z) * un[1] + (1.0 - z) * un[0])
    vl = 0.5 * ((1.0 + z) * ut[0] + (1.0 - z) * ut[1])
    vr = 0.5 * ((1.0 + z) * ut[1] + (1.0 - z) * ut[0])
    wl = 0.5 * ((1.0 + z) * us[0] + (1.0 - z) * us[1])
    wr = 0.5 * ((1.0 + z) * us[1] + (1.0 - z) * us[0])
    El = Pl / gl + 0.5 * rl * (ul * ul + vl * vl + wl * wl)
    Er = Pr / gr + 0.5 * rr * (ur * ur + vr * vr + wr * wr)
    sl = wp.min(ul - cl, ur - cr)
    sr = wp.max(ul + cl, ur + cr)
    sm = (pr - pl + rl * ul * (sl - ul) - rr * ur * (sr - ur)) / (rl * (sl - ul) - rr * (sr - ur))
    # fluxes with the pressure counted from the air at rest
    if sm >= 0.0:
        fm = rl * ul
        fn = rl * ul * ul + pl
        ft = rl * ul * vl
        fs = rl * ul * wl
        fe = ul * (El + Pl)
        if sl < 0.0:
            q = rl * (sl - ul) / (sl - sm)
            fm += sl * (q - rl)
            fn += sl * (q * sm - rl * ul)
            ft += sl * (q * vl - rl * vl)
            fs += sl * (q * wl - rl * wl)
            fe += sl * (q * (El / rl + (sm - ul) * (sm + Pl / (rl * (sl - ul)))) - El)
        elif sl >= 0.0:
            fm = rl * ul
    else:
        fm = rr * ur
        fn = rr * ur * ur + pr
        ft = rr * ur * vr
        fs = rr * ur * wr
        fe = ur * (Er + Pr)
        if sr > 0.0:
            q = rr * (sr - ur) / (sr - sm)
            fm += sr * (q - rr)
            fn += sr * (q * sm - rr * ur)
            ft += sr * (q * vr - rr * vr)
            fs += sr * (q * wr - rr * wr)
            fe += sr * (q * (Er / rr + (sm - ur) * (sm + Pr / (rr * (sr - ur)))) - Er)
    # beside a strong shock the contact-keeping flux grows a spike along the grid (carbuncle, Quirk 1994): plain HLL there
    hi = wp.max(Pl, Pr)
    lo = wp.min(Pl, Pr)
    for m in range(1, 3):
        o = (axis + m) % 3
        for s in range(-1, 2, 2):
            d = c
            d[o] = d[o] + s
            if d[o] < 0 or d[o] >= b.n[o]:
                continue
            bp = pb
            if o == 2:
                bp = b.p0[d[2]]
            p1 = at(b, w, 4, d, axis, 0) + bp
            p2 = at(b, w, 4, d, axis, -1) + bp
            hi = wp.max(hi, wp.max(p1, p2))
            lo = wp.min(lo, wp.min(p1, p2))
    if hi > 1.2 * lo and sl < 0.0 and sr > 0.0:
        t = 1.0 / (sr - sl)
        fm = t * (sr * rl * ul - sl * rr * ur + sl * sr * (rr - rl))
        fn = t * (sr * (rl * ul * ul + pl) - sl * (rr * ur * ur + pr) + sl * sr * (rr * ur - rl * ul))
        ft = t * (sr * rl * ul * vl - sl * rr * ur * vr + sl * sr * (rr * vr - rl * vl))
        fs = t * (sr * rl * ul * wl - sl * rr * ur * wr + sl * sr * (rr * wr - rl * wl))
        fe = t * (sr * ul * (El + Pl) - sl * ur * (Er + Pr) + sl * sr * (Er - El))
    f[0, i, j, k] = fm
    f[1 + axis, i, j, k] = fn
    f[ta, i, j, k] = ft
    f[tb, i, j, k] = fs
    f[4, i, j, k] = fe
    if fm > 0.0:
        f[5, i, j, k] = fm * wp.clamp(ga[0], wp.min(ga[2], ga[3]), wp.max(ga[2], ga[3]))
        f[6, i, j, k] = fm * wp.clamp(du[0], wp.min(du[2], du[3]), wp.max(du[2], du[3]))
    else:
        f[5, i, j, k] = fm * wp.clamp(ga[1], wp.min(ga[2], ga[3]), wp.max(ga[2], ga[3]))
        f[6, i, j, k] = fm * wp.clamp(du[1], wp.min(du[2], du[3]), wp.max(du[2], du[3]))


@wp.func
def away(b: Box, i: int, n: int):
    """Metres from the axis of the burst along x or y."""
    if b.round == 1:
        return wp.where(n == 1, 0.0, (float(i) + 0.5) * b.h)
    return (float(i) + 0.5 - 0.5 * float(n)) * b.h


@wp.func
def size(b: Box, i: int):
    """Volume of a cell: a cube, or the ring that the slice's cell stands for."""
    if b.round == 1:
        return 6.2831853 * (float(i) + 0.5) * b.h * b.h * b.h
    return b.h * b.h * b.h


@wp.kernel
def gather(b: Box, f: wp.array4d(dtype=float), axis: int, a: float, dt: float, s: wp.array4d(dtype=float)):
    m, i, j, k = wp.tid()
    o = s[m, i, j, k]
    if axis == 0:
        if b.round == 1:
            d = (float(i + 1) * f[m, i + 1, j, k] - float(i) * f[m, i, j, k]) / (float(i) + 0.5)
        else:
            d = f[m, i + 1, j, k] - f[m, i, j, k]
        o = a * o
    elif axis == 1:
        d = f[m, i, j + 1, k] - f[m, i, j, k]
    else:
        d = f[m, i, j, k + 1] - f[m, i, j, k]
    s[m, i, j, k] = o - dt / b.h * d


@wp.func
def slope(b: Box, w: wp.array4d(dtype=float), m: int, c: wp.vec3i, axis: int):
    return 0.5 * (at(b, w, m, c, axis, 1) - at(b, w, m, c, axis, -1)) / b.h


@wp.kernel
def eddies(b: Box, w: wp.array4d(dtype=float), length: float, most: float, nu: wp.array3d(dtype=float)):
    """The slice has no lumps of its own, so their mixing is a law: nu = l^2 |S| (Smagorinsky 1963), l a share of the cloud's radius."""
    i, j, k = wp.tid()
    c = wp.vec3i(i, j, k)
    ur = slope(b, w, 1, c, 0)
    uz = slope(b, w, 1, c, 2)
    wr = slope(b, w, 3, c, 0)
    wz = slope(b, w, 3, c, 2)
    h = w[1, i, j, k] / ((float(i) + 0.5) * b.h)
    # no longer than the way to the ground lets it (von Karman .4)
    l = wp.min(length, 0.4 * (float(k) + 0.5) * b.h)
    nu[i, j, k] = wp.min(most, l * l * wp.sqrt(2.0 * (ur * ur + wz * wz + h * h) + (uz + wr) * (uz + wr)))


@wp.kernel
def mixing(b: Box, w: wp.array4d(dtype=float), nu: wp.array3d(dtype=float), axis: int, f: wp.array4d(dtype=float)):
    i, j, k = wp.tid()
    n = i
    if axis == 2:
        n = k
    if n == 0 or n >= b.n[axis]:
        return
    a = wp.vec3i(i, j, k)
    a[axis] = n - 1
    ra = w[0, a[0], a[1], a[2]] + b.rho0[a[2]]
    rc = w[0, i, j, k] + b.rho0[k]
    q = 0.25 * (ra + rc) * (nu[a[0], a[1], a[2]] + nu[i, j, k]) / b.h
    for m in range(1, 4):
        f[m, i, j, k] = f[m, i, j, k] - q * (w[m, i, j, k] - w[m, a[0], a[1], a[2]])
    for m in range(5, 7):
        f[m, i, j, k] = f[m, i, j, k] - q * (w[m, i, j, k] - w[m, a[0], a[1], a[2]])
    ha = (w[4, a[0], a[1], a[2]] + b.p0[a[2]]) / ra * (1.0 + 1.0 / w[7, a[0], a[1], a[2]])
    hc = (w[4, i, j, k] + b.p0[k]) / rc * (1.0 + 1.0 / w[7, i, j, k])
    # heat goes down the slope of what an air keeps as it rises (enthalpy and height together), less that of the air at rest
    d = hc - ha
    if axis == 2:
        d -= 3.5 * (b.p0[k] / b.rho0[k] - b.p0[a[2]] / b.rho0[a[2]])
    f[4, i, j, k] = f[4, i, j, k] - q * d


@wp.kernel
def sources(b: Box, w: wp.array4d(dtype=float), dt: float, s: wp.array4d(dtype=float)):
    i, j, k = wp.tid()
    rho = w[0, i, j, k] + b.rho0[k]
    dust = w[6, i, j, k] * rho
    s[3, i, j, k] = s[3, i, j, k] - dt * 9.81 * (w[0, i, j, k] + dust)
    s[4, i, j, k] = s[4, i, j, k] - dt * 9.81 * (rho + dust) * w[3, i, j, k]
    if b.round == 1:
        s[1, i, j, k] = s[1, i, j, k] + dt * w[4, i, j, k] / ((float(i) + 0.5) * b.h)
    if k == 0 and b.drag > 0.0:
        u = w[1, i, j, 0]
        v = w[2, i, j, 0]
        m = wp.sqrt(u * u + v * v)
        us = wp.sqrt(b.drag) * m
        s[1, i, j, 0] = s[1, i, j, 0] - dt / b.h * rho * b.drag * m * u
        s[2, i, j, 0] = s[2, i, j, 0] - dt / b.h * rho * b.drag * m * v
        # the wind's lost motion stays as heat: the total energy is untouched
        # Marticorena and Bergametti 1995: saltation over the threshold .4 m/s, upward share for 10 % of clay, 2.2e-3 1/m
        q = 0.4 / wp.max(us, 1.0e-3)
        if q < 1.0:
            s[6, i, j, 0] = s[6, i, j, 0] + dt / b.h * 2.2e-3 * 2.61 * rho / 9.81 * us * us * us * (1.0 + q) * (1.0 - q * q)


@wp.kernel
def step(s: wp.array4d(dtype=float), c: float, q: wp.array4d(dtype=float)):
    m, i, j, k = wp.tid()
    q[m, i, j, k] = q[m, i, j, k] + c * s[m, i, j, k]


@wp.kernel
def rim(b: Box, dt: float, q: wp.array4d(dtype=float)):
    """Waves die in the outer cells instead of coming back (the top and the sides)."""
    m, i, j, k = wp.tid()
    n = b.n
    d = wp.min(n[0] - 1 - i, n[2] - 1 - k)
    if b.round == 0:
        d = wp.min(d, wp.min(i, wp.min(j, n[1] - 1 - j)))
    if d < 12 and m < 5:
        x = 1.0 - float(d) / 12.0
        q[m, i, j, k] = q[m, i, j, k] * (1.0 - wp.min(1.0, x * x * dt * 340.0 / (12.0 * b.h)))


@wp.kernel
def fastest(b: Box, w: wp.array4d(dtype=float), out: wp.array(dtype=float)):
    i, j, k = wp.tid()
    c = wp.sqrt((1.0 + w[7, i, j, k]) * (w[4, i, j, k] + b.p0[k]) / (w[0, i, j, k] + b.rho0[k]))
    wp.atomic_max(out, 0, c + wp.max(wp.max(wp.abs(w[1, i, j, k]), wp.abs(w[2, i, j, k])), wp.abs(w[3, i, j, k])))


@wp.func
def glow(b: Box, q: wp.array4d(dtype=float), w: wp.array4d(dtype=float), i: int, j: int, k: int):
    """Heat over 2000 K, J/m3: what can shine."""
    rho = w[0, i, j, k] + b.rho0[k]
    e = (w[4, i, j, k] + b.p0[k]) / (w[7, i, j, k] * rho)
    return wp.max(0.0, rho * (e - 1.85e6))


@wp.kernel
def glows(b: Box, q: wp.array4d(dtype=float), w: wp.array4d(dtype=float), out: wp.array(dtype=wp.float64)):
    i, j, k = wp.tid()
    g = glow(b, q, w, i, j, k)
    if g > 0.0:
        wp.atomic_add(out, 0, wp.float64(g * size(b, i)))


@wp.kernel
def shine(b: Box, q: wp.array4d(dtype=float), w: wp.array4d(dtype=float), share: float):
    i, j, k = wp.tid()
    g = glow(b, q, w, i, j, k)
    if g > 0.0:
        q[4, i, j, k] = q[4, i, j, k] - share * g
        # air that has been over some 2500 K carries nitric oxide, brown smoke once cold (Glasstone and Dolan 2.08): the cloud's own matter
        rho = w[0, i, j, k] + b.rho0[k]
        if table(b.T, (w[4, i, j, k] + b.p0[k]) / (w[7, i, j, k] * rho), rho) > 2500.0:
            q[5, i, j, k] = rho


@wp.kernel
def warm_ground(b: Box, height: float, light: float, kept: float, kept_before: float, before: float, q: wp.array4d(dtype=float)):
    """The flash on the ground: what the soil cannot carry down in that time goes into the air over it (the hot layer of Glasstone and Dolan 3.79).
    light and before: J of the whole pulse sent by now and a step ago; kept: J/m2 a soil at its melting heat has drunk by then."""
    i, j = wp.tid()
    x = away(b, i, b.n[0])
    y = away(b, j, b.n[1])
    d = wp.sqrt(x * x + y * y + height * height)
    c = 0.7 * height / (4.0 * 3.14159265 * d * d * d)
    e = wp.max(0.0, light * c - kept) - wp.max(0.0, before * c - kept_before)
    if e > 0.0:
        q[4, i, j, 0] = q[4, i, j, 0] + e / b.h


@wp.kernel
def project(b: Box, q: wp.array4d(dtype=float), axis: int, gas: wp.array2d(dtype=float), dust: wp.array2d(dtype=float)):
    i, j, k = wp.tid()
    a = i
    if axis == 0:
        a = j
    wp.atomic_add(gas, a, k, wp.max(0.0, q[5, i, j, k]) * b.h)
    wp.atomic_add(dust, a, k, wp.max(0.0, q[6, i, j, k]) * b.h)


@wp.kernel
def halve(a: wp.array4d(dtype=float), at_: wp.vec3i, o: wp.array4d(dtype=float)):
    """The same content in cells of twice the size, in the middle of a wider box."""
    m, i, j, k = wp.tid()
    x = 2 * (i - at_[0])
    y = 2 * (j - at_[1])
    z = 2 * k
    r = 0.0
    if x >= 0 and y >= 0 and x + 1 < a.shape[1] and y + 1 < a.shape[2] and z + 1 < a.shape[3]:
        for d in range(8):
            r += 0.125 * a[m, x + (d & 1), y + ((d >> 1) & 1), z + (d >> 2)]
    o[m, i, j, k] = r


@wp.kernel
def halve_round(a: wp.array4d(dtype=float), o: wp.array4d(dtype=float)):
    m, i, j, k = wp.tid()
    r = 0.0
    x = 2 * i
    z = 2 * k
    if x + 1 < a.shape[1] and z + 1 < a.shape[3]:
        p = (float(x) + 0.5) / (4.0 * float(i) + 2.0)
        r = 0.5 * (p * (a[m, x, 0, z] + a[m, x, 0, z + 1]) + (1.0 - p) * (a[m, x + 1, 0, z] + a[m, x + 1, 0, z + 1]))
    o[m, i, j, k] = r


class Air:
    def __init__(self, n, h, tables, neutral=False, ground=True, walls=False, round=False):
        self.n, self.h = n, h
        b = Box()
        b.n, b.h = wp.vec3i(*n), h
        self.pf, self.rho0, self.p0 = still_air(n[2], h, neutral)
        b.pf, b.rho0, b.p0 = (wp.array(a, dtype=float) for a in (self.pf, self.rho0, self.p0))
        b.g, b.T = (wp.array(t, dtype=float) for t in tables)
        # the log law in the lowest cell, rough by 1 cm (a dry lake bed with desert about it, est.)
        b.drag = (0.4 / math.log(0.5 * h / 0.01)) ** 2 if ground else 0.0
        b.walls = int(walls or round)
        b.round = int(round)
        self.axes = (0, 2) if round else (0, 1, 2)
        self.b = b
        self.q = wp.zeros((NV, *n), dtype=float)
        self.s = wp.zeros((NV, *n), dtype=float)
        self.w = wp.zeros((NW, *n), dtype=float)
        self.f = wp.zeros((NV, n[0] + 1, n[1] + 1, n[2] + 1), dtype=float)
        self.top = wp.zeros(1, dtype=float)
        self.nu = wp.zeros(n, dtype=float)
        self.mix, self.count, self.radius = 0.0, 0, 0.0

    def prims(self):
        wp.launch(primitives, self.n, [self.b, self.q, self.w])

    def dt(self, cfl=CFL):
        self.prims()
        self.top.zero_()
        wp.launch(fastest, self.n, [self.b, self.w, self.top])
        v = float(self.top.numpy()[0])
        if not math.isfinite(v) or v > 1e6 or v <= 0:
            raise SystemExit(f"the solve broke: speed {v}")
        return cfl * self.h / v

    def advance(self, dt, sponge=True):
        if self.b.round and self.mix:
            if self.count % 20 == 0:
                g = self.w.numpy()[5, :, 0]
                vol = 2 * math.pi * (np.arange(self.n[0]) + 0.5) * self.h ** 3
                self.radius = (((g > 0.05 * g.max()) * vol[:, None]).sum() * 0.75 / math.pi) ** (1 / 3)
            self.count += 1
            wp.launch(eddies, self.n, [self.b, self.w, self.mix * self.radius, 0.1 * self.h ** 2 / dt, self.nu])
        for n, (a, c) in enumerate(((0.0, 1 / 3), (-5 / 9, 15 / 16), (-153 / 128, 8 / 15))):
            if n:
                self.prims()
            for axis in self.axes:
                d = list(self.n)
                d[axis] += 1
                wp.launch(fluxes, d, [self.b, self.w, axis, self.f])
                if self.b.round and self.mix:
                    wp.launch(mixing, d, [self.b, self.w, self.nu, axis, self.f])
                wp.launch(gather, (NV, *self.n), [self.b, self.f, axis, a, dt, self.s])
            wp.launch(sources, self.n, [self.b, self.w, dt, self.s])
            wp.launch(step, (NV, *self.n), [self.s, c, self.q])
        if sponge:
            wp.launch(rim, (NV, *self.n), [self.b, dt, self.q])

    def radiate(self, joules):
        """Takes light out of what is hotter than 2000 K; returns what it could not give."""
        s = wp.zeros(1, dtype=wp.float64)
        wp.launch(glows, self.n, [self.b, self.q, self.w, s])
        have = float(s.numpy()[0])
        if have <= 0:
            return joules
        part = min(0.3, joules / have)
        wp.launch(shine, self.n, [self.b, self.q, self.w, part])
        return joules - part * have

    def sides(self):
        if self.b.round:
            # the slice turned round its axis and looked through from the side
            q = np.maximum(self.q.numpy()[5:7, :, 0], 0)
            n = self.n[0]
            x = np.arange(n) + 0.5
            out = []
            for f in q:
                o = np.zeros((n, self.n[2]), np.float32)
                for i in range(n):
                    rr = np.minimum(np.sqrt(x[i] ** 2 + x ** 2), n + 1)
                    lo = np.clip((rr - 0.5).astype(int), 0, n - 2)
                    p = np.clip(rr - 0.5 - lo, 0, 1)[:, None]
                    o[i] = (2 * self.h * (f[lo] * (1 - p) + f[lo + 1] * p) * (rr < n - 0.5)[:, None]).sum(0)
                out.append(np.concatenate([o[::-1], o]))
            return out * 2
        out = []
        for axis in (1, 0):
            a, d = (wp.zeros((self.n[1 - axis], self.n[2]), dtype=float) for _ in range(2))
            wp.launch(project, self.n, [self.b, self.q, axis, a, d])
            out += [a.numpy(), d.numpy()]
        return out


# ---------------------------------------------------------------- the burst
def ball(air, kt, hob, seed, rough, tables, ready=False):
    """The flash as it is once the light no longer outruns the shock: a still ball of air at 20 000 K, as dense as the air about it."""
    from scipy.ndimage import gaussian_filter
    n, h = air.n, air.h
    k0 = int(hob / h)
    rho = air.rho0[k0]
    le = np.linspace(E_LO, E_HI, E_N)
    j = (math.log10(rho) - R_LO) * 4
    col = (1 - j % 1) * tables[1][:, int(j)] + j % 1 * tables[1][:, int(j) + 1]
    e = 10 ** np.interp(19900, col, le)
    # a tenth of a fission yield is the later radioactivity, a twentieth the first radiation that leaves (Glasstone and Dolan 1.22)
    heat = HEAT * kt * KT
    r = (heat / (rho * (e - 2.07e5)) * 3 / (4 * math.pi)) ** (1 / 3)
    if air.b.round:
        x, z = np.meshgrid((np.arange(n[0]) + 0.5) * h, (np.arange(n[2]) + 0.5) * h, indexing="ij")
        part = np.clip((r - np.hypot(x, z - hob)) / h + 0.5, 0, 1)
        if ready:
            # the state ORNL starts from (Moresco 2022): a still ball of 120 Y^(1/3) m, a tenth as dense as the air, at the air's pressure
            r = 120 * kt ** (1 / 3)
            part = np.clip((r - np.hypot(x, z - hob)) / (3 * h) + 0.5, 0, 1)
            q = np.zeros((NV, *n), np.float32)
            q[0, :, 0] = -0.9 * part * air.rho0
            g = np.interp(np.log10(air.p0[0] / 0.4 / (0.1 * rho)), le, tables[0][:, int((math.log10(0.1 * rho) - R_LO) * 4)])
            q[4, :, 0] = part * (air.p0 / g - air.p0 / 0.4)
            q[5, :, 0] = part * rho * 0.1
            air.q = wp.array(q, dtype=float)
            return r
        part *= heat / (rho * (e - 2.07e5) * (part * 2 * math.pi * x).sum() * h ** 2)
        q = np.zeros((NV, *n), np.float32)
        q[4, :, 0] = part * rho * (e - 2.07e5)
        q[5, :, 0] = np.minimum(part, 1) * rho
        air.q = wp.array(q, dtype=float)
        return r
    m = min(n[0] // 2, int(1.6 * r / h) + 3)
    c = n[0] // 2
    x = (np.arange(-m, m) + 0.5) * h
    z = (np.arange(n[2]) + 0.5) * h
    X, Y, Z = np.meshgrid(x, x, z[z < hob + 1.6 * r + 3 * h], indexing="ij")
    rng = np.random.default_rng(seed)
    # the same unevenness in metres for every cell size
    cell = 8.0
    base = rng.standard_normal((48, 48, 48))
    noise = gaussian_filter(base, 1.3)
    noise /= noise.std()
    from scipy.ndimage import map_coordinates
    noise = map_coordinates(noise, [(X / cell + 24), (Y / cell + 24), ((Z - hob) / cell + 24)], order=1, mode="wrap")
    d = np.sqrt(X * X + Y * Y + (Z - hob) ** 2)
    part = np.clip((r * (1 + rough * noise) - d) / h + 0.5, 0, 1)
    part *= heat / (rho * (e - 2.07e5) * part.sum() * h ** 3)
    q = np.zeros((NV, *n), np.float32)
    s = (slice(c - m, c + m), slice(c - m, c + m), slice(0, X.shape[2]))
    q[4][s] = part * rho * (e - 2.07e5)
    q[5][s] = np.minimum(part, 1) * rho
    air.q = wp.array(q, dtype=float)
    return r


def thermal_pulse(t, kt):
    """Share of the light gone by t: P ~ x^2/(1+x^4), the second maximum at .0417 W^.44 s (Glasstone and Dolan 7.85)."""
    x = t / (0.0417 * kt ** 0.44)
    s = math.sqrt(2)
    i = (math.log((x * x - s * x + 1) / (x * x + s * x + 1)) + 2 * math.atan(s * x + 1) + 2 * math.atan(s * x - 1)) / (4 * s)
    return i / (math.pi / (2 * s))


def burst(a):
    os.makedirs(a.out, exist_ok=True)
    tables = hot_air(os.path.join(os.path.dirname(os.path.abspath(a.out)), "air.npz"))
    h = a.cell
    f = 12.0 / h
    even = lambda v: int(round(v * f / 16)) * 16
    boxes = [(0.0, (even(128), even(128), even(112)), h), (2.5, (even(176), even(176), even(176)), 2 * h),
             (30.0, (even(192), even(192), even(240)), 4 * h)]
    if a.round:
        boxes = [(t, (n[0] // 2, 1, n[2]), c) for t, n, c in boxes]
    air = Air(boxes[0][1], h, tables, round=a.round)
    air.mix = a.mix
    r = ball(air, a.kt, a.hob, a.seed, a.rough, tables, a.ready)
    print(f"ball {r:.0f} m, {r / h:.1f} cells; boxes {[(b[1], b[2]) for b in boxes]}", flush=True)
    json.dump(vars(a) | {"ball": r}, open(f"{a.out}/run.json", "w"))
    t, n, stage, owed, began = 0.0, 0, 0, 0.0, time.time()
    shots = sorted({round(0.5 * i, 2) for i in range(int(2 * a.till) + 1)})
    fields = {12, 14, 18, 22, 30, 40, 60, 90, 120, 150, 240, 25}
    while shots:
        if stage < 2 and t >= boxes[stage + 1][0]:
            stage += 1
            big = Air(boxes[stage][1], boxes[stage][2], tables, round=a.round)
            o = [(big.n[i] - air.n[i] // 2) // 2 for i in (0, 1)]
            if a.round:
                wp.launch(halve_round, (NV, *big.n), [air.q, big.q])
            else:
                wp.launch(halve, (NV, *big.n), [air.q, wp.vec3i(o[0], o[1], 0), big.q])
            big.mix = air.mix
            air = big
            print(f"{t:.1f} s: cell {air.h:g} m", flush=True)
        dt = air.dt()
        if t >= shots[0] - 1e-4:
            s = air.sides()
            np.savez_compressed(f"{a.out}/side-{shots[0]:05.1f}.npz", *[x.astype(np.float32) for x in s], h=air.h, t=t)
            if a.round:
                np.savez_compressed(f"{a.out}/slice-{shots[0]:05.1f}.npz", q=air.q.numpy()[5:7, :, 0].astype(np.float32), h=air.h)
            if a.film and not a.round:
                # the clip's frame: 4.8 by 7.2 km, one scale all along
                from PIL import Image
                from look import draw
                one = [wp.array(ptr=air.q.ptr + m * 4 * int(np.prod(air.n)), shape=air.n, dtype=float, device=air.q.device) for m in (5, 6)]
                Image.fromarray(draw(*one, air.h, 4800.0, 7200.0, 640)).save(f"{a.out}/film-{int(round(2 * shots[0])):04d}.png")
            if shots[0] in fields or (a.volumes and shots[0] % a.volumes == 0):
                keep = air.w.numpy()
                np.savez(f"{a.out}/air-{shots[0]:05.1f}.npz", h=air.h, t=t, rho0=air.rho0.astype(np.float32), **{
                    k: keep[i][::1].astype(np.float16) for k, i in (("rho", 0), ("u", 1), ("v", 2), ("w", 3), ("gas", 5), ("dust", 6))})
                del keep
            if shots[0] % 2 == 0:
                w = air.w
                print(f"t {t:6.1f} step {n} {time.time() - began:.0f} s, up {float(wp.utils.array_max(w[3].flatten()) if False else np.max(w[3].numpy())):.0f} m/s", flush=True)
            shots.pop(0)
            continue
        dt = min(dt, shots[0] - t + 1e-5)
        if t < 12 and not a.ready:
            owed += a.light * a.kt * KT * (thermal_pulse(t + dt, a.kt) - thermal_pulse(t, a.kt))
            owed = air.radiate(owed)
            if a.layer:
                # dry soil: sqrt(k rho c) 620 J/m2/K/s^.5, held at some 2000 K while the light lasts; it takes in .7 of the light
                sent = lambda s: a.light * a.kt * KT * thermal_pulse(s, a.kt)
                kept = lambda s: 1.13 * 620 * 1700 * math.sqrt(s)
                wp.launch(warm_ground, air.n[:2], [air.b, a.hob, sent(t + dt), kept(t + dt), kept(t), sent(t), air.q])
        air.advance(dt)
        t += dt
        n += 1
    print(f"done {n} steps {time.time() - began:.0f} s, light not given {owed / (a.kt * KT):.3f} of the yield", flush=True)


# ---------------------------------------------------------------- checks
def check(a):
    tables = hot_air(a.out + "-air.npz" if a.out else "air.npz")
    if a.test == "still":
        air = Air((48, 48, 96), 48.0, tables)
        t = 0.0
        while t < 60:
            d = air.dt()
            air.advance(d, False)
            t += d
        air.prims()
        print("air at rest after 60 s: fastest", float(np.abs(air.w.numpy()[1:4]).max()), "m/s")
    if a.test == "sod":
        n = 400
        air = Air((n, 4, 4), 1.0, tables, ground=False, walls=False)
        q = np.zeros((NV, n, 4, 4), np.float32)
        rho, p = float(air.rho0[0]), float(air.p0[0])
        q[0, : n // 2] = 7 * rho   # 8 to 1 in density, 10 to 1 in pressure, as Sod 1978
        q[4, : n // 2] = 9 * p / 0.4
        air.q = wp.array(q, dtype=float)
        t, end = 0.0, 0.2 * n / math.sqrt(p / rho) * 1.0
        while t < end:
            d = min(air.dt(), end - t + 1e-7)
            air.advance(d, False)
            t += d
        air.prims()
        w = air.w.numpy()[:, :, 1, 1]
        pr, un = (w[4] + p) / p, w[1] / math.sqrt(p / rho)
        x = (np.arange(n) + 0.5) / n
        # the exact answer in units of the right side (Toro 2009, 4.3.3: p* .30313, u* .92745, rho .26557, shock 1.7522)
        mid = (x > 0.72) & (x < 0.80)
        print("Sod: p*", pr[mid].mean(), "(exact 3.031) rho", ((w[0] + rho) / rho)[mid].mean(), "(exact 2.125) u", un[mid].mean(), "(exact 1.037)")
        print("shock at", x[np.nonzero(pr > 2)[0].max()], "(exact .892)")
    if a.test == "thermal":
        # a light ball in even air: Turner 1973 ch. 6, Scorer 1957: r = alpha z, alpha about .25; w = C sqrt(g' r), C about 1.2
        h = a.cell
        air = Air((72, 1, 240) if a.round else (144, 144, 240), h, tables, neutral=True, ground=False, round=a.round)
        air.mix = a.mix
        n = air.n
        x = (np.arange(n[0]) + 0.5 - (0 if a.round else n[0] / 2)) * h
        z = (np.arange(n[2]) + 0.5) * h
        X, Y, Z = np.meshgrid(x, np.zeros(1) if a.round else x, z, indexing="ij")
        V = 2 * math.pi * X / h if a.round else 1.0
        R = 12 * h
        rng = np.random.default_rng(a.seed)
        from scipy.ndimage import gaussian_filter
        u = gaussian_filter(rng.standard_normal(n), 2)
        u *= 0 if a.round else 1 / u.std()
        part = np.clip((R * (1 + 0.1 * u) - np.sqrt(X * X + Y * Y + (Z - 2 * R) ** 2)) / h + 0.5, 0, 1)
        q = np.zeros((NV, *n), np.float32)
        light = 0.2
        q[0] = -light * part * air.rho0
        q[5] = part * air.rho0 * (1 - light)
        air.q = wp.array(q, dtype=float)
        t, out, due = 0.0, [], 0.0
        while t < 400:
            d = air.dt()
            if t >= due:
                w = air.w.numpy()
                m = np.maximum(w[5], 0) * (w[0] + air.rho0) * V
                zc = (m * Z).sum() / m.sum()
                rr = np.sqrt((m * (X * X + Y * Y)).sum() / m.sum())
                seen = air.sides()[0]
                wide = (seen > 0.02 * seen.max()).sum(0).max() * h / 2
                top = z[np.nonzero(m.max((0, 1)) > 0.01 * m.max())[0].max()]
                b = (-w[0] * G * V).sum() / air.rho0[0] * h ** 3
                out.append((t, zc, rr, wide, top, b))
                print("t %.0f centre %.0f r_rms %.0f half-width %.0f top %.0f buoyancy %.3g" % out[-1], flush=True)
                due += 20 * math.sqrt(h / 10)
                if top > z[-1] - 20 * h:
                    break
            air.advance(d)
            t += d
        o = np.array(out)
        s = o[:, 1] > o[0, 1] + 3 * R
        al = np.polyfit(o[s, 4], o[s, 3], 1)[0]
        zt = np.gradient(o[:, 4], o[:, 0])[s]
        gp = o[s, 5] / (4 / 3 * math.pi * o[s, 3] ** 3 * 0.6)
        print(f"alpha = d(half-width)/d(top) {al:.2f} (laboratory .2 to .3); w / sqrt(g' r) {np.median(zt / np.sqrt(gp * o[s, 3])):.2f} (about 1.2)")


if __name__ == "__main__":
    p = argparse.ArgumentParser()
    p.add_argument("--out", default="")
    p.add_argument("--kt", type=float, default=15)
    p.add_argument("--hob", type=float, default=160)
    p.add_argument("--cell", type=float, default=12)
    p.add_argument("--seed", type=int, default=1)
    p.add_argument("--till", type=float, default=150)
    p.add_argument("--light", type=float, default=0.35)
    p.add_argument("--rough", type=float, default=0.03)
    p.add_argument("--layer", type=int, default=1, help="0: the flash does not heat the air over the ground")
    p.add_argument("--round", action="store_true", help="the slice round the axis: a quick search for causes")
    p.add_argument("--mix", type=float, default=0.0, help="--round: the eddies' length as a share of the cloud's radius")
    p.add_argument("--ready", action="store_true", help="--round: ORNL's ready ball instead of the flash")
    p.add_argument("--lapse", type=float, default=0.0065)
    p.add_argument("--mixed", type=float, default=0.0, help="m of well mixed air over the ground")
    p.add_argument("--heat", type=float, default=0.85, help="share of the yield in the ball at the start")
    p.add_argument("--device", default="cuda:0", help="cpu also works, slowly")
    p.add_argument("--film", type=int, default=1, help="a picture every half second")
    p.add_argument("--volumes", type=float, default=0, help="keep the whole air every so many seconds")
    p.add_argument("--test", choices=["sod", "still", "thermal"])
    a = p.parse_args()
    LAPSE, MIXED, HEAT = a.lapse, a.mixed, a.heat
    wp.config.quiet = True
    wp.init()
    with wp.ScopedDevice(a.device):
        check(a) if a.test else burst(a)
