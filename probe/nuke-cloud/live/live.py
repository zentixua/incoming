# The cloud solved while it plays: low-Mach air (light gas has its true small inertia), thinning with height, on a grid that widens with the cloud.
import argparse, json, math, os, sys, time
import numpy as np, warp as wp
wp.config.quiet = True
p = argparse.ArgumentParser()
A = lambda n, d, t=float: p.add_argument("--" + n, type=t, default=d)
A("out", "a", str); A("nz", 192, int); A("nx", 144, int); A("seed", 1, int); A("till", 150); A("cfl", 2.5); A("cycles", 3, int)
A("heat", .45); A("s0", .9); A("hob", 160); A("stir", 8); A("rough", .04); A("warm", .04); A("dust", 435); A("wind", 0, int); A("fine", 0, int)
A("turb", .4); A("n2", 1e-4); A("clip", 0, int); A("tall", 1.3); A("times", "14,22,60,150", str); A("conf", 0.); A("start", 1.0); A("w0", 0.); A("mix", 0.); A("dr", 650.); A("dh", 40.); A("still", 0, int); A("ballkind", 1, int); A("tcore", 10.); A("grow", 1.); A("cut", 0, int); A("blastshare", .5); A("mixed", 0.); A("momentum", 1, int); A("cs", .17); A("back", 0.); A("axis", 0, int); A("lump", 16.); A("dustkind", 1, int)
a = p.parse_args(); os.makedirs(a.out, exist_ok=True)
G, SC, NX, NZ, KT = 9.81, 8500., a.nx, a.nz, 15.
RHO0 = 1.05
DV = a.heat * KT * 4.184e12 / (1005 * 290 * RHO0); R = (DV / a.s0 * 3 / 4 / math.pi) ** (1 / 3); C = max(a.hob, R)

ri = np.linspace(.5, 1500, 30000); zz = ri/(KT*1e6*a.blastshare)**(1/3)
over = np.where(6.7/zz**3+1 > 10, 6.7/zz**3+1, .975/zz+1.455/zz**2+5.85/zz**3-.019).clip(0); pr_ = 1+over      # Brode
th = np.minimum(pr_*(6+pr_)/(1+6*pr_)*pr_**(-2/7), a.tcore); rf = np.cumsum(3*ri**2*th*(ri[1]-ri[0]))**(1/3); Sr = 1-1/th
def wind_of(d):                                                                        # the blast's wind behind the front, m/s
    o = np.interp(d, ri, over); return 340*5/7*o/np.sqrt(1+6/7*o)
if a.ballkind:
    DV = float((4*np.pi*ri**2*(th-1)*(ri[1]-ri[0]))[over > .05].sum()); R = float(np.interp(-.5, -Sr, rf)); C = max(a.hob, R)
    print(f"ball from the blast: half-light radius {R:.0f}, light volume {DV:.3g} m3 = {DV*1005*290*RHO0/(KT*4.184e12):.2f} of the yield, .25 at {np.interp(-.25,-Sr,rf):.0f} m")
@wp.struct
class Gd:
    h: float; x0: float; y0: float      # cell, metres; the grid's corner
@wp.func
def gh(f: wp.array3d(dtype=float), i: int, j: int, k: int, out: float):
    if i < 0 or j < 0 or i >= f.shape[0] or j >= f.shape[1]: return out
    return f[i, j, wp.clamp(k, 0, f.shape[2] - 1)]
@wp.func
def at(f: wp.array3d(dtype=float), i: int, j: int, k: int):
    return f[wp.clamp(i, 0, f.shape[0] - 1), wp.clamp(j, 0, f.shape[1] - 1), wp.clamp(k, 0, f.shape[2] - 1)]
@wp.func
def tri(f: wp.array3d(dtype=float), x: float, y: float, z: float):
    x = wp.clamp(x, 0.0, float(f.shape[0]) - 1.001); y = wp.clamp(y, 0.0, float(f.shape[1]) - 1.001); z = wp.clamp(z, 0.0, float(f.shape[2]) - 1.001)
    i = int(x); j = int(y); k = int(z); x -= float(i); y -= float(j); z -= float(k)
    return (1.0-x)*((1.0-y)*((1.0-z)*f[i,j,k]+z*f[i,j,k+1])+y*((1.0-z)*f[i,j+1,k]+z*f[i,j+1,k+1]))+x*((1.0-y)*((1.0-z)*f[i+1,j,k]+z*f[i+1,j,k+1])+y*((1.0-z)*f[i+1,j+1,k]+z*f[i+1,j+1,k+1]))
@wp.func
def cr(t: float):
    return wp.vec4(t*(-0.5+t*(1.0-0.5*t)), 1.0+t*t*(-2.5+1.5*t), t*(0.5+t*(2.0-1.5*t)), t*t*(-0.5+0.5*t))
@wp.func
def cub(f: wp.array3d(dtype=float), x: float, y: float, z: float, out: float):
    # third-order, held between the eight nearest values
    if x < -1.0 or y < -1.0 or x > float(f.shape[0]) or y > float(f.shape[1]) or z > float(f.shape[2]): return out
    z = wp.clamp(z, 0.0, float(f.shape[2]) - 1.001)
    i = int(wp.floor(x)); j = int(wp.floor(y)); k = int(z); wx = cr(x-float(i)); wy = cr(y-float(j)); wz = cr(z-float(k))
    s = float(0.0); lo = float(1.0e9); hi = float(-1.0e9)
    for q in range(4):
        for r in range(4):
            w = wx[q]*wy[r]
            for t in range(4):
                v = gh(f, i+q-1, j+r-1, k+t-1, out); s += w*wz[t]*v
                if (q==1 or q==2) and (r==1 or r==2) and (t==1 or t==2): lo = wp.min(lo, v); hi = wp.max(hi, v)
    return wp.clamp(s, lo, hi)
@wp.func
def cubm(f: wp.array3d(dtype=float), d: wp.array3d(dtype=float), x: float, y: float, z: float, out: float):
    # speed carried as momentum: a light gas that mixes with heavy air must not hand it its speed as if it weighed the same
    if x < -1.0 or y < -1.0 or x > float(f.shape[0]) or y > float(f.shape[1]) or z > float(f.shape[2]): return out
    z = wp.clamp(z, 0.0, float(f.shape[2]) - 1.001)
    i = int(wp.floor(x)); j = int(wp.floor(y)); k = int(z); wx = cr(x-float(i)); wy = cr(y-float(j)); wz = cr(z-float(k))
    s = float(0.0); m = float(0.0); lo = float(1.0e9); hi = float(-1.0e9)
    for q in range(4):
        for r in range(4):
            w = wx[q]*wy[r]
            for t in range(4):
                v = gh(f, i+q-1, j+r-1, k+t-1, out); e = w*wz[t]*gh(d, i+q-1, j+r-1, k+t-1, 1.0); s += e*v; m += e
                if (q==1 or q==2) and (r==1 or r==2) and (t==1 or t==2): lo = wp.min(lo, v); hi = wp.max(hi, v)
    return wp.clamp(s/wp.max(m, .02), lo, hi)
@wp.kernel
def heavy(s: wp.array3d(dtype=float), o: wp.vec3, d: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); d[i,j,k] = 1.0 - .5*(at(s,i,j,k)+at(s,i-int(1.0-2.0*o[0]+.1),j-int(1.0-2.0*o[1]+.1),k-int(1.0-2.0*o[2]+.1)))
@wp.func
def windx(on: int, z: float): return 0.0 if on == 0 else 10.0 + 20.0*wp.min(z/5000.0, 1.3)
@wp.func
def vel(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, P: wp.vec3):
    x = (P[0]-g.x0)/g.h; y = (P[1]-g.y0)/g.h; z = P[2]/g.h
    return wp.vec3(tri(u, x, y-.5, z-.5), tri(v, x-.5, y, z-.5), tri(w, x-.5, y-.5, z))
@wp.func
def back(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, P: wp.vec3, dt: float):
    m = P - .5*dt*vel(u, v, w, g, P); q = P - dt*vel(u, v, w, g, m)
    return wp.vec3(q[0], q[1], wp.max(q[2], 0.0))
@wp.kernel
def advect(f: wp.array3d(dtype=float), d: wp.array3d(dtype=float), u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, n: Gd, o: wp.vec3, dt: float, wind: int, out: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = back(u, v, w, g, wp.vec3(n.x0+(float(i)+o[0])*n.h, n.y0+(float(j)+o[1])*n.h, (float(k)+o[2])*n.h), dt)
    e = windx(wind, q[2]) if o[0] == 0.0 else 0.0
    out[i,j,k] = cubm(f, d, (q[0]-g.x0)/g.h-o[0], (q[1]-g.y0)/g.h-o[1], q[2]/g.h-o[2], e)
@wp.kernel
def advect3(f0: wp.array3d(dtype=float), f1: wp.array3d(dtype=float), f2: wp.array3d(dtype=float), u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, n: Gd, dt: float, o0: wp.array3d(dtype=float), o1: wp.array3d(dtype=float), o2: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    q = back(u, v, w, g, wp.vec3(n.x0+(float(i)+.5)*n.h, n.y0+(float(j)+.5)*n.h, (float(k)+.5)*n.h), dt)
    x = (q[0]-g.x0)/g.h-.5; y = (q[1]-g.y0)/g.h-.5; z = q[2]/g.h-.5
    o0[i,j,k] = cub(f0,x,y,z,0.0); o1[i,j,k] = cub(f1,x,y,z,0.0); o2[i,j,k] = cub(f2,x,y,z,0.0)
@wp.kernel
def sources(s: wp.array3d(dtype=float), d: wp.array3d(dtype=float), u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, n2: float, mixed: float, dt: float):
    i, j, k = wp.tid()
    s[i,j,k] = wp.clamp(s[i,j,k] - dt*(n2 if (float(k)+.5)*g.h > mixed else .1*n2)/9.81*.5*(w[i,j,k]+w[i,j,k+1])*(1.0-s[i,j,k]), -.3, .93)
    if k == 0:
        a = .5*(u[i,j,0]+u[i+1,j,0]); b = .5*(v[i,j,0]+v[i,j+1,0]); us = wp.sqrt(.003*(a*a+b*b)); q = .4/wp.max(us, 1.0e-3)
        if q < 1.0: d[i,j,0] = d[i,j,0] + dt/g.h*2.2e-3*2.61*1.05/9.81*us*us*us*(1.0+q)*(1.0-q*q)
@wp.kernel
def lift(s: wp.array3d(dtype=float), dt: float, w: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    if k == 0 or k == w.shape[2]-1: w[i,j,k] = 0.0 if k == 0 else w[i,j,k]
    else:
        q = .5*(s[i,j,k]+s[i,j,k-1]); w[i,j,k] = w[i,j,k] + dt*9.81*q/(1.0-q)
@wp.func
def rh(z: float): return wp.exp(-z/8500.0)
@wp.kernel
def coefs(s: wp.array3d(dtype=float), h: float, ax: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); z = (float(k)+.5)*h; m = 1.0
    if ax == 0:
        q = .5*(at(s,i-1,j,k)+at(s,i,j,k)); m = 2.0 if i == 0 or i == s.shape[0] else 1.0
    elif ax == 1:
        q = .5*(at(s,i,j-1,k)+at(s,i,j,k)); m = 2.0 if j == 0 or j == s.shape[1] else 1.0
    else:
        q = .5*(at(s,i,j,k-1)+at(s,i,j,k)); z = float(k)*h; m = 0.0 if k == 0 else (2.0 if k == s.shape[2] else 1.0)
    o[i,j,k] = m*rh(z)/(1.0-q)
@wp.kernel
def coarse(f: wp.array3d(dtype=float), ax: int, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); s = float(0.0)
    for a in range(2):
        for b in range(2):
            if ax == 0: s += f[2*i, 2*j+a, 2*k+b]
            elif ax == 1: s += f[2*i+a, 2*j, 2*k+b]
            else: s += f[2*i+a, 2*j+b, 2*k]
    o[i,j,k] = .25*s
@wp.kernel
def diverge(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), h: float, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid()
    o[i,j,k] = h*(rh((float(k)+.5)*h)*(u[i+1,j,k]-u[i,j,k]+v[i,j+1,k]-v[i,j,k]) + rh(float(k+1)*h)*w[i,j,k+1]-rh(float(k)*h)*w[i,j,k])
@wp.func
def nb(p: wp.array3d(dtype=float), i: int, j: int, k: int):
    if i < 0 or j < 0 or k < 0 or i >= p.shape[0] or j >= p.shape[1] or k >= p.shape[2]: return 0.0
    return p[i,j,k]
@wp.func
def sumn(p: wp.array3d(dtype=float), x: wp.array3d(dtype=float), y: wp.array3d(dtype=float), z: wp.array3d(dtype=float), i: int, j: int, k: int):
    return x[i,j,k]*nb(p,i-1,j,k)+x[i+1,j,k]*nb(p,i+1,j,k)+y[i,j,k]*nb(p,i,j-1,k)+y[i,j+1,k]*nb(p,i,j+1,k)+z[i,j,k]*nb(p,i,j,k-1)+z[i,j,k+1]*nb(p,i,j,k+1)
@wp.func
def dia(x: wp.array3d(dtype=float), y: wp.array3d(dtype=float), z: wp.array3d(dtype=float), i: int, j: int, k: int):
    return x[i,j,k]+x[i+1,j,k]+y[i,j,k]+y[i,j+1,k]+z[i,j,k]+z[i,j,k+1]
@wp.kernel
def smooth(p: wp.array3d(dtype=float), b: wp.array3d(dtype=float), x: wp.array3d(dtype=float), y: wp.array3d(dtype=float), z: wp.array3d(dtype=float), c: int):
    i, j, kk = wp.tid(); k = 2*kk + ((i+j+c) & 1)
    p[i,j,k] = (sumn(p,x,y,z,i,j,k)-b[i,j,k])/dia(x,y,z,i,j,k)
@wp.kernel
def restrict(p: wp.array3d(dtype=float), b: wp.array3d(dtype=float), x: wp.array3d(dtype=float), y: wp.array3d(dtype=float), z: wp.array3d(dtype=float), o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); s = float(0.0)
    for q in range(8):
        a = 2*i+(q&1); c = 2*j+((q>>1)&1); d = 2*k+(q>>2)
        s += b[a,c,d]-sumn(p,x,y,z,a,c,d)+dia(x,y,z,a,c,d)*p[a,c,d]
    o[i,j,k] = .5*s      # the matrix is unscaled: a coarse cell's sum over 8 cells against coefficients of h*h/h
@wp.kernel
def prolong(c: wp.array3d(dtype=float), p: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); p[i,j,k] = p[i,j,k] + tri(c, .5*float(i)-.25, .5*float(j)-.25, .5*float(k)-.25)
@wp.kernel
def correct(p: wp.array3d(dtype=float), x: wp.array3d(dtype=float), h: float, ax: int, u: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); z = (float(k)+.5)*h; l = 0.0
    if ax == 0: l = nb(p,i-1,j,k)
    elif ax == 1: l = nb(p,i,j-1,k)
    else: l = nb(p,i,j,k-1); z = float(k)*h
    u[i,j,k] = u[i,j,k] - x[i,j,k]*(nb(p,i,j,k)-l)/(h*rh(z))
@wp.kernel
def fastest(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), gas: wp.array3d(dtype=float), o: wp.array(dtype=float), prof: wp.array(dtype=float)):
    i, j, k = wp.tid(); wp.atomic_max(o, 0, wp.max(wp.abs(u[i,j,k]), wp.max(wp.abs(v[i,j,k]), wp.abs(w[i,j,k]))))
    wp.atomic_max(prof, k, gas[i,j,k])
# finer smoke: the solved wind, and below its cells eddies grown by the strain the grid could not carry on
@wp.func
def noise(n: wp.array3d(dtype=wp.vec3), p: wp.vec3):
    m = n.shape[0]; a = wp.floor(p[0]); b = wp.floor(p[1]); c = wp.floor(p[2]); x = p[0]-a; y = p[1]-b; z = p[2]-c; i = int(a); j = int(b); k = int(c); s = wp.vec3(0.0,0.0,0.0)
    x = x*x*(3.0-2.0*x); y = y*y*(3.0-2.0*y); z = z*z*(3.0-2.0*z)
    for q in range(8):
        X = q&1; Y = (q>>1)&1; Z = q>>2
        s += (x if X==1 else 1.0-x)*(y if Y==1 else 1.0-y)*(z if Z==1 else 1.0-z)*n[((i+X)%m+m)%m, ((j+Y)%m+m)%m, ((k+Z)%m+m)%m]
    return s
@wp.kernel
def strain(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), h: float, o: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); i0 = wp.clamp(i,1,o.shape[0]-2); j0 = wp.clamp(j,1,o.shape[1]-2); k0 = wp.clamp(k,1,o.shape[2]-2)
    wy = (w[i0,j0+1,k0]-w[i0,j0-1,k0])*.5; wx = (w[i0+1,j0,k0]-w[i0-1,j0,k0])*.5; uz = (u[i0,j0,k0+1]-u[i0,j0,k0-1])*.5; vz = (v[i0,j0,k0+1]-v[i0,j0,k0-1])*.5; uy = (u[i0,j0+1,k0]-u[i0,j0-1,k0])*.5; vx = (v[i0+1,j0,k0]-v[i0-1,j0,k0])*.5
    o[i,j,k] = wp.length(wp.vec3(wy-vz, uz-wx, vx-uy))      # curl times cell, m/s
@wp.kernel
def advfine(f0: wp.array3d(dtype=float), f1: wp.array3d(dtype=float), cx: wp.array3d(dtype=wp.vec3), e: wp.array3d(dtype=float), n: wp.array3d(dtype=wp.vec3), u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), g: Gd, m: Gd, r: float, dt: float, t: float, amp: float, ls: wp.vec2, life: float, o0: wp.array3d(dtype=float), o1: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); hn = m.h/r; hg = g.h/r
    P = wp.vec3(m.x0+(float(i)+.5)*hn, m.y0+(float(j)+.5)*hn, (float(k)+.5)*hn)
    q = back(u, v, w, g, P, dt); a = amp*tri(e, (P[0]-g.x0)/g.h-.5, (P[1]-g.y0)/g.h-.5, P[2]/g.h-.5)
    if a > .05:
        # two octaves of curl noise, 2 and 1 solver cells long, falling as the 5/3 law; each lives for its own turn and is carried by the wind
        for o in range(2):
            b = a*wp.pow(.5, float(o)*.333)
            # the size of a pattern is fixed at its birth, else it would crawl as the grid widens
            # a pattern fixed in the air for one life, two of them crossfaded
            for s in range(2):
                ph = t/life + .5*float(s); c = wp.floor(ph); fr = ph-c; we = 1.0-wp.abs(2.0*fr-1.0)
                l = 2.0*ls[s]/float(1+o)
                q = q - dt*b*we*noise(n, q/l + wp.vec3(7.3*c+3.1*float(s), 5.7*c, 1.9*c+11.0*float(o)))
    x = (q[0]-g.x0)/hg-.5; y = (q[1]-g.y0)/hg-.5; z = wp.max(q[2],0.0)/hg-.5
    o0[i,j,k] = cub(f0,x,y,z,0.0); o1[i,j,k] = cub(f1,x,y,z,0.0)
@wp.kernel
def liftfine(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), h: float, r: int, dt: float, d: wp.array3d(dtype=float)):
    i, j = wp.tid(); a = u[i//r,j//r,0]; b = v[i//r,j//r,0]; us = wp.sqrt(.003*(a*a+b*b)); q = .4/wp.max(us,1.0e-3)
    if q < 1.0: d[i,j,0] = d[i,j,0] + dt*float(r)/h*2.2e-3*2.61*1.05/9.81*us*us*us*(1.0+q)*(1.0-q*q)

@wp.kernel
def eddy(f: wp.array3d(dtype=float), e: wp.array3d(dtype=float), o: wp.vec3, c: float, out: wp.array3d(dtype=float)):
    # Smagorinsky: what the cells cannot turn is mixed between neighbours; c = Cs^2 dt/h, e = h |curl|
    i, j, k = wp.tid(); v = f[i,j,k]
    a = wp.min(c*tri(e, float(i)+o[0]-.5, float(j)+o[1]-.5, float(k)+o[2]-.5), .15)
    out[i,j,k] = v + a*(at(f,i-1,j,k)+at(f,i+1,j,k)+at(f,i,j-1,k)+at(f,i,j+1,k)+at(f,i,j,k-1)+at(f,i,j,k+1)-6.0*v)
@wp.kernel
def scatter(e: wp.array3d(dtype=float), t: wp.array3d(dtype=wp.vec3), o: wp.vec3, ax: int, c: float, h: float, dt: float, sh: wp.vec3, u: wp.array3d(dtype=float)):
    # backscatter (Mason and Thomson 1992): eddies under a cell hand part of their motion back, renewed once a turn; a curl, so no air is made
    i, j, k = wp.tid(); x = float(i)+o[0]; y = float(j)+o[1]; z = float(k)+o[2]
    a = tri(e, x-.5, y-.5, z-.5)
    if a > .2 and z > .1: u[i,j,k] = u[i,j,k] + c*a*wp.sqrt(wp.min(1.0, a/h*dt))*noise(t, wp.vec3(x/1.5, y/1.5, z/1.5)+sh)[ax]
@wp.kernel
def rings(u: wp.array3d(dtype=float), v: wp.array3d(dtype=float), w: wp.array3d(dtype=float), s: wp.array3d(dtype=float), a: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); x = float(i)+.5-.5*float(s.shape[0]); y = float(j)+.5-.5*float(s.shape[1]); r = wp.sqrt(x*x+y*y)
    U = .5*(u[i,j,k]+u[i+1,j,k]); W = .5*(v[i,j,k]+v[i,j+1,k]); b = int(r); f = r-float(b)
    for q in range(2):
        e = f if q == 1 else 1.0-f
        if b+q < a.shape[1]:
            wp.atomic_add(a, 0, b+q, k, e*(U*x+W*y)/wp.max(r,.5)); wp.atomic_add(a, 1, b+q, k, e*w[i,j,k]); wp.atomic_add(a, 2, b+q, k, e*s[i,j,k]); wp.atomic_add(a, 3, b+q, k, e)
@wp.kernel
def turn(a: wp.array3d(dtype=float), m: int, o: wp.vec3, n: int, f: wp.array3d(dtype=float)):
    i, j, k = wp.tid(); x = float(i)+o[0]-.5*float(n); y = float(j)+o[1]-.5*float(n); r = wp.sqrt(x*x+y*y); b = int(r); e = r-float(b); k1 = wp.min(k, a.shape[2]-1)
    if b+1 < a.shape[1]:
        v = (1.0-e)*a[m,b,k1]/wp.max(a[3,b,k1],1.0e-6)+e*a[m,b+1,k1]/wp.max(a[3,b+1,k1],1.0e-6)
        if m == 0: v = v*(x if o[0] == 0.0 else y)/wp.max(r,.5)
        f[i,j,k] = v
def Z(*n): return wp.zeros(n, dtype=float)
NL = 1
while (NX >> NL) % 2 == 0 and (NZ >> NL) % 2 == 0 and (NX >> NL) > 9: NL += 1
NL += 1
class L: pass
lv = []
for l in range(NL):
    q = L(); q.n = (NX >> l, NX >> l, NZ >> l); q.p = Z(*q.n); q.b = Z(*q.n); q.x = Z(q.n[0]+1, q.n[1], q.n[2]); q.y = Z(q.n[0], q.n[1]+1, q.n[2]); q.z = Z(q.n[0], q.n[1], q.n[2]+1); lv.append(q)
def relax(q, k):
    n = (q.n[0], q.n[1], q.n[2]//2)
    for _ in range(k):
        wp.launch(smooth, n, [q.p, q.b, q.x, q.y, q.z, 0]); wp.launch(smooth, n, [q.p, q.b, q.x, q.y, q.z, 1])
def vcycle(l=0):
    q = lv[l]
    if l == NL-1: relax(q, 20); return
    relax(q, 2); c = lv[l+1]; wp.launch(restrict, c.n, [q.p, q.b, q.x, q.y, q.z, c.b]); c.p.zero_(); vcycle(l+1); wp.launch(prolong, q.n, [c.p, q.p]); relax(q, 2)
def project(s, V, h, cyc):
    q = lv[0]
    for ax, f in enumerate((q.x, q.y, q.z)): wp.launch(coefs, f.shape, [s, h, ax, f])
    for l in range(1, NL):
        for ax, m in enumerate("xyz"): o = getattr(lv[l], m); wp.launch(coarse, o.shape, [getattr(lv[l-1], m), ax, o])
    wp.launch(diverge, q.n, [*V, h, q.b])
    for _ in range(cyc): vcycle()
    for ax in range(3): wp.launch(correct, V[ax].shape, [q.p, (q.x, q.y, q.z)[ax], h, ax, V[ax]])

# start
def grid(h, x=0., y=0.): g = Gd(); g.h = h; g.x0 = x-NX*h/2; g.y0 = y-NX*h/2; return g
g = grid(a.tall*(C+R)/NZ); rng = np.random.default_rng(a.seed)
from scipy.ndimage import map_coordinates, gaussian_filter
base = [gaussian_filter(rng.standard_normal((64,)*3), 1.2, mode="wrap").astype("f4") for _ in range(8)]; base = [b-gaussian_filter(b, 2.5, mode="wrap") for b in base]; base = [b/b.std() for b in base]   # lumps only: no lean of the whole
def noi(b, X, Y, Z_, l): return map_coordinates(b, np.broadcast_arrays(X/l, Y/l, Z_/l), order=1, mode="grid-wrap").astype("f4")
def start(h, n, want):
    x = (np.arange(n[0])+.5-n[0]/2)*h; X, Y, K = np.meshgrid(x, x, (np.arange(n[2])+.5)*h, indexing="ij", sparse=True)
    r = np.sqrt(X*X+Y*Y+(K-C)**2); rr = R*(1+a.rough*(noi(base[0], X, Y, K, a.lump*2)*.7+noi(base[1], X, Y, K, a.lump)*.5)); ball = np.clip((rr-r)/(1.5*g.h)+.5, 0, 1).astype("f4")
    if a.ballkind and want == "ball": return np.interp(r*R/rr, rf, Sr*np.clip((over-.05)/.1, 0, 1)).astype("f4")
    if want == "ball": return ball
    q = np.hypot(X, Y); dd_ = np.hypot(q, a.hob); d = np.exp(-K/a.dh)*(np.clip((a.dr-q)/60+.5, 0, 1) if not a.dustkind else (wind_of(dd_)*q/dd_/300)**3)*(1+.5*np.tanh(noi(base[2], X, Y, K, 40.))); return np.broadcast_to(d, r.shape).astype("f4")
n = (NX, NX, NZ); ball = start(g.h, n, "ball"); du = start(g.h, n, "dust"); scale = a.dust*1e3/(du.sum()*g.h**3); x = (np.arange(NX)+.5-NX/2)*g.h; zc = (np.arange(NZ)+.5)*g.h
E0 = a.warm*KT*4.184e12/(1005*290*RHO0); hot = np.exp(-zc/40.)[None, None]*np.exp(-(np.hypot(x[:, None], x[None])/500)**2)[..., None]; hot = hot if not a.dustkind else np.exp(-zc/40.)[None,None]*((1+np.hypot(x[:, None], x[None])**2/a.hob**2)**-1.5)[...,None]; hot *= E0/(hot.sum()*g.h**3); print("hot ground", hot.max(), "ball", R, "centre", C, "h", g.h, "levels", NL)
gas0 = (lambda b: np.clip((b-.3)/.3, 0, 1)*.1 if a.ballkind else b*RHO0*(1-a.s0))     # seen gas: what was heated to glowing and made brown oxides
S = wp.array(np.clip((1 if a.ballkind else a.s0)*ball+np.minimum(hot, .7)*(1-ball), 0, .93).astype("f4")); gas = wp.array(gas0(ball).astype("f4")); dust = wp.array(du*scale)
V = [Z(NX+1, NX, NZ), Z(NX, NX+1, NZ), Z(NX, NX, NZ+1)]
for m in range(3):
    f = np.zeros(V[m].shape, "f4"); sl = tuple(slice(0, q) for q in n); X, Y, K = np.meshgrid(x, x, zc, indexing="ij", sparse=True)
    f[sl] = a.stir*ball*(noi(base[3+m], X, Y, K, a.lump*3)+.7*noi(base[5+m], X, Y, K, a.lump*1.5)) + (a.w0*ball if m == 2 else 0)
    if m == 0 and a.wind: f += (10+20*np.minimum(zc/5000, 1.3))[None, None]
    V[m] = wp.array(f)
project(S, V, g.h, 6)
V2 = [wp.zeros_like(v) for v in V]; D = [wp.zeros_like(v) for v in V]; zero = wp.zeros_like(S); eg = wp.zeros_like(S); F2 = [wp.zeros_like(S) for _ in range(3)]; mx = Z(1); prof = Z(NZ)
r = a.fine
if r:
    nf = (NX*r, NX*r, NZ*r); fg = wp.array(gas0(start(g.h/r, nf, "ball")).astype("f4")); fd = wp.array(start(g.h/r, nf, "dust")*scale); fg2, fd2, en = Z(*nf), Z(*nf), Z(*n)
m = 32; v = [gaussian_filter(rng.standard_normal((m,)*3), .7, mode="wrap") for _ in range(3)]; dd = lambda f, ax: (np.roll(f, -1, ax)-np.roll(f, 1, ax))/2
c = np.stack([dd(v[2], 1)-dd(v[1], 2), dd(v[0], 2)-dd(v[2], 0), dd(v[1], 0)-dd(v[0], 1)], -1); tab = wp.array((c/np.sqrt((c**2).sum(-1).mean())).astype("f4"), dtype=wp.vec3)
off = [wp.vec3(0., .5, .5), wp.vec3(.5, 0., .5), wp.vec3(.5, .5, 0.)]
born = {}; LIFE = 4.
def lens(t):
    return wp.vec2(*(born.setdefault((s, math.floor(t/LIFE+.5*s)), g.h) for s in (0, 1)))
def outline(gs, ds, h, axis):
    tau = (gs.numpy().sum(axis)+113*ds.numpy().sum(axis))*h; wide = (1-np.exp(-tau) > .5).sum(0)*h; rows = np.nonzero(wide >= 2*h)[0]
    if not len(rows): return None
    top = (rows.max()+1)*h; z = (np.arange(len(wide))+.5)*h; up = np.nonzero(z > .45*top)[0]; c = up[np.argmax(wide[up])]; cap = wide[c]; low = c
    while low > 0 and wide[low] > .6*cap: low -= 1
    return np.array([top, cap, np.median(wide[(z > .15*top) & (z < .3*top)]), top-z[low]])
from look import draw
from PIL import Image
t = a.start; want = [float(s) for s in a.times.split(",")]; clip = list(np.linspace(14, 40, a.clip)) if a.clip else []; steps = 0; spent = 0.; log = []; stepped = []
def shot(t, wide, name, px):
    f, d, h = (fg, fd, g.h/r) if r else (gas, dust, g.h)
    Image.fromarray(draw(f, d, h, wide, 1.3*wide, px)).save(f"{a.out}/{name}.png")
while want or clip:
    nxt = min(want[:1]+clip[:1])
    wp.launch(fastest, n, [*V, gas, mx.zero_() or mx, prof.zero_() or prof]); um = float(mx.numpy()[0]); pr = prof.numpy(); top = (np.nonzero(pr > 1e-3)[0].max()+1)*g.h
    if a.still: um = max(um, 1)
    dt = min(a.cfl*g.h/max(um, 20), .6); stepped.append((t, dt, g.h, um)); dt = min(dt, nxt-t+1e-4)
    wp.synchronize(); s0 = time.perf_counter()
    hn = max(g.h, min(a.tall*top/NZ, g.h*(1+.08*dt))); gn = grid(hn, g.x0+NX*g.h/2+(dt*(10+20*min(.6*top/5000, 1)) *.8 if a.wind else 0), 0)
    if r:
        wp.launch(strain, n, [*V, g.h, en]); wp.launch(advfine, nf, [fg, fd, None, en, tab, *V, g, gn, float(r), dt, t, a.turb, lens(t), LIFE, fg2, fd2]); fg, fg2, fd, fd2 = fg2, fg, fd2, fd; wp.launch(liftfine, nf[:2], [V[0], V[1], g.h, r, dt, fd])
    for m in range(3): wp.launch(heavy, V[m].shape, [S if a.momentum else zero, off[m], D[m]]); wp.launch(advect, V[m].shape, [V[m], D[m], *V, g, gn, off[m], dt, a.wind, V2[m]])
    wp.launch(advect3, n, [S, gas, dust, *V, g, gn, dt, *F2])
    V, V2 = V2, V; (S, gas, dust), F2 = F2, [S, gas, dust]; g = gn
    if a.cs:
        wp.launch(strain, n, [*V, g.h, eg]); c = a.cs**2*dt/g.h
        for m in range(3): wp.launch(eddy, V[m].shape, [V[m], eg, off[m], c, V2[m]])
        wp.launch(eddy, n, [S, eg, wp.vec3(.5,.5,.5), c*3, F2[0]]); V, V2 = V2, V; S, F2[0] = F2[0], S
    if a.back:
        sh = wp.vec3(*rng.uniform(0, 32, 3))
        for m in range(3): wp.launch(scatter, V[m].shape, [eg, tab, off[m], m, a.back, g.h, dt, sh, V[m]])
    wp.launch(sources, n, [S, dust, *V, g, a.n2, a.mixed, dt]); wp.launch(lift, V[2].shape, [S, dt, V[2]]); 
    if a.axis:
        ring = Z(4, NX, NZ); wp.launch(rings, n, [*V, S, ring])
        for m in range(3): wp.launch(turn, V[m].shape, [ring, 1 if m == 2 else 0, off[m], NX, V[m]])
        wp.launch(turn, n, [ring, 2, wp.vec3(.5,.5,.5), NX, S])
    project(S, V, g.h, a.cycles); wp.synchronize(); spent += time.perf_counter()-s0
    t += dt; steps += 1
    if clip and t >= clip[0]-1e-3: shot(t, 3000, f"clip-{a.clip-len(clip):03d}", 480); clip.pop(0)
    if want and t >= want[0]-1e-3:
        o = [outline(*((fg, fd, g.h/r) if r else (gas, dust, g.h)), q) for q in (0, 1)]; T, cw, st, tl = (o[0]+o[1])/2
        wp.launch(diverge, n, [*V, g.h, lv[0].b]); res = float(np.abs(lv[0].b.numpy()).mean()/g.h/max(um, 1))
        rz = np.exp(-(np.arange(NZ)+.5)*g.h/SC); kept = float((gas.numpy().sum((0,1))*rz).sum()*g.h**3); first = globals().get('first') or kept; print(f'    gas kept {kept/first:.2f}', end='')
        log.append(dict(t=round(t), top=T, cap=cw, stem=st, stemcap=st/cw, topcap=T/cw, tall=tl/cw)); print(f"{t:5.0f}s step {steps} {1e3*spent/steps:.1f} ms/step h {g.h:.1f} top {T:.0f} cap {cw:.0f} stem {st:.0f} | stem/cap {st/cw:.2f} top/cap {T/cw:.2f} tall/wide {tl/cw:.2f} | u {um:.0f} S {float(S.numpy().max()):.3f} div {res:.1e} views {o[0][1]:.0f} {o[1][1]:.0f}", flush=True)
        shot(t, 2.2*max(T, 1400)/1.3*.62 if not a.wind else 9000, f"s{round(t):03d}", 480); want.pop(0)
json.dump(dict(marks=log, steps=stepped), open(a.out+"/log.json", "w"))
ims = [Image.open(f"{a.out}/s{int(float(q)):03d}.png") for q in a.times.split(",")]; W = Image.new("RGB", (sum(i.width for i in ims), ims[0].height)); x = 0
for i in ims: W.paste(i, (x, 0)); x += i.width
W.save(a.out+"/sheet.png"); print("memory MB", wp.get_device().total_memory/1e6-wp.get_device().free_memory/1e6)
