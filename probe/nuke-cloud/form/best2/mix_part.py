"""mix_part.py IN OUT : after wind_part.py. What the small burst's own layers of wind (LAW.gale) shift is mixed by the eddies that the same shear feeds: eddy viscosity K = (size)^2 x shear / GMAX, so the strain settles at about GMAX and does not grow without end.
The same eddies spread the smoke (MIX of K) and, as the strain they have worked through (s.soft) grows, the cap is no longer fed full or cut sharp: softer, wider, thinner. 15 kt and above: gale 0, nothing changes."""
import sys; s=open(sys.argv[1]).read()
def r(a,b,n=1):
    global s; assert s.count(a)==n,(s.count(a),a[:90]); s=s.replace(a,b)
r("HX = (NX - 1) / 2\n","HX = (NX - 1) / 2\nGMAX, MIX, SOFT0, SOFT1, KEEPS = [float(os.environ.get(k, v)) for k, v in dict(GMAX=.5, MIX=.003, SOFT0=.4, SOFT1=1.2, KEEPS=.1).items()]\n")
r("    fade: float; gro: float; lob: float;","    fade: float; soft: float; mixc: float; mixs: float; gro: float; lob: float;")
i=s.index("lay = lay + WLAY * LAW.gale"); j=s.index("\n",i)
s=s[:i]+"""add = WLAY * LAW.gale * GUST / LAW.L ** .5 * sum(k_ * math.exp(-(4 * s.rs * LAW.L / l_) ** 2) * np.sin(6.283 * (zr / l_ + f_)) for k_, l_, f_ in zip((1., .7), (1100., 480.), c.air[::-1])) * np.clip(zr / 250., 0, 1) * sm(8, 20, c.t)
            m_ = (lay[cap].mean(), add[cap].mean()); add = np.where(above, m_[1] + min(1., WCAP * LAW.gale) * np.where(z < s.top, lay + add - m_[0] - m_[1], 0), add); lay = np.where(above, m_[0], lay)"""+s[j:]
i=s.index("            Dz = np.gradient(c.D) / s.h; Dt ="); 
s=s[:i]+"""            if LAW.gale > 0:                                 # what its own layers have shifted, apart: the eddies of that shear hold its strain
                da = getattr(c, 'Da', np.zeros(NZ)); sh = np.gradient(add) / s.h; in_ = cap & (z < s.top - 2 * s.h); st_ = ~above & (z > 2 * s.h)
                Sc, Ss = [float(np.sqrt((sh[q_] ** 2).mean())) if q_.any() else 0. for q_ in (in_, st_)]; c.gc = getattr(c, 'gc', 0.) + Sc * dt; c.gs = getattr(c, 'gs', 0.) + Ss * dt
                Kc, Ks = Sc * (.5 * s.b) ** 2 / GMAX, Ss * min((2 * s.rs) ** 2, (.5 * s.b) ** 2) / GMAX; K = np.where(above, Kc, Ks) / s.h ** 2
                n = max(1, math.ceil(max(float(np.abs(rel).max()) * dt / .8, float(K.max()) * dt / .2)))
                for _ in range(n): up_ = np.diff(da, prepend=0.); dn_ = np.diff(da, append=da[-1]); da = da + dt / n * (add - np.where(rel > 0, rel * up_, rel * dn_) + K * (dn_ - up_))
                c.Da = da; c.base = new; new = new + da; s.soft = (1 - KEEPS) * (1 - math.exp(-max(0., c.gc - SOFT0) / SOFT1)); ss_ = 1 - math.exp(-max(0., c.gs - SOFT0) / SOFT1)
                s.mixc, s.mixs = min(.15, MIX * s.soft * Kc * dt / s.h ** 2), min(.15, MIX * ss_ * Ks * dt / s.h ** 2)
                if c.n % 60 == 0: print(f"strain {c.t:.0f}: worked cap {c.gc:.2f} stem {c.gs:.2f}; stands cap {np.abs(np.gradient(da) / s.h)[in_].max():.2f} stem {np.abs(np.gradient(da) / s.h)[st_].max():.2f}; soft {s.soft:.2f} mix {s.mixc:.3f} {s.mixs:.3f} K {Kc:.0f} {Ks:.0f} h {s.h:.1f} b {s.b:.0f} dt {dt:.3f}", flush=True)
"""+s[i:]
r("            for _ in range(n): new = new + dt / n * (w + lay","            new = getattr(c, 'base', new)\n            for _ in range(n): new = new + dt / n * (w + lay")
r("    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)\n    R = capr(p, s); zn = (p[2] - s.zc) / s.b\n    g = q[0]","""    p = wp.vec3((c[0] - HX) * s.h, (c[1] - HX) * s.h, (c[2] + 0.5) * s.h)
    R = capr(p, s); zn = (p[2] - s.zc) / s.b
    if s.mixc + s.mixs > 0.0:
        mk = wp.lerp(s.mixs, s.mixc, wp.smoothstep(-1.2, -0.7, zn)); q += mk * (at3(src, i - 1, j, k) + at3(src, i + 1, j, k) + at3(src, i, j - 1, k) + at3(src, i, j + 1, k) + at3(src, i, j, wp.max(0, k - 1)) + at3(src, i, j, k + 1) - 6.0 * src[i, j, k]); q = wp.vec4(wp.max(0.0, q[0]), wp.max(0.0, q[1]), wp.max(0.0, q[2]), wp.max(0.0, q[3]))
    g = q[0]""")
r("(s.om * CRISP * s.roll + s.edge0 + EDGE * (1.0 - s.flat) * s.roll) * 4.0","(s.om * CRISP * s.roll + s.edge0 + EDGE * (1.0 - s.flat) * s.roll) * (1.0 - s.soft / (1.0 - KEEPS)) * 4.0")
r("    s.wm = 0.; s.drift = 0.;","    s.wm = 0.; s.drift = 0.; s.soft = 0.; s.mixc = 0.; s.mixs = 0.;")
r("e.lumps = o.lumps;","e.lumps = o.lumps * (1 - s.soft);")
open(sys.argv[2],"w").write(s)
