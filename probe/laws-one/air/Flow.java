import java.util.Arrays;

/**
 * One air on a {@link Mesh}: mass, energy and smoke in the nodes, speed in the links. Pressure is found at the end of the step, so a step may be 1 ms, and then the
 * same state carries the wave, or 50 ms, and then it carries only what flows. Mass, energy (with that of motion) and smoke leave one node and come into the next by one number, so
 * they are kept to rounding. After Harlow and Amsden 1971 and Kwatra et al. 2009; the links as in network models (CONTAM, CFAST).
 */
final class Flow {
    static final double G = 1.4, G1 = G - 1, P0 = 101325, T0 = 288.15, R = 287, RHO0 = P0 / (R * T0), GRAV = 9.81;
    final Mesh m;
    final int n, k;
    final double[] mass, energy, smoke, p, u;
    /** Given by a fire, W, by node; and kg of smoke a second. */
    double[] heat, soot;
    /** Air of the world blown into a node, kg/s, warm as the world's. */
    double[] feed;
    /** What the sky has got. */
    double outMass, outEnergy, outSmoke;
    /** Net mass by link since the start, kg. */
    final double[] went;
    /** Energy of motion in the links after the last step. */
    private final double[] motion;
    static final double EMPTIES = Double.parseDouble(System.getProperty("empties", ".15"));
    /** Pressure above the world's times time, by node, summed over every step: what walls are to be given. */
    final double[] push;
    static int TWICE = Integer.getInteger("twice", 2);
    private final double[] rhs, diag, coef, x, r, z, d, q, flux, now, face, take, un, give, part;
    /** Energy of the small whirls in a node, J: a sudden gift leaves this share of itself in them; they carry air both ways through every opening and die into warmth. */
    final double[] stir;
    static double SHARE = Double.parseDouble(System.getProperty("stir", "0")), SIZE = Double.parseDouble(System.getProperty("whirl", "2"));
    /** Named gases beside the smoke, kg by node: they go with the air as smoke does; {@link #around}: kg of each in a cubic metre of the world's air; {@link #outOf}: what the sky has got of each. */
    final java.util.TreeMap<String, double[]> gases = new java.util.TreeMap<>();
    final java.util.TreeMap<String, Double> around = new java.util.TreeMap<>(), outOf = new java.util.TreeMap<>();
    private double still;
    int iterations, steps, floors;
    double worst;
    /** Blocks of air that came in where rock was, m3. */
    double newAir;

    Flow(Mesh m) {
        this.m = m;
        n = m.nodes;
        k = m.links;
        mass = new double[n];
        stir = new double[n];
        push = new double[n];
        energy = new double[n];
        smoke = new double[n];
        p = new double[n];
        x = new double[n];
        r = new double[n];
        z = new double[n];
        d = new double[n];
        q = new double[n];
        rhs = new double[n];
        diag = new double[n];
        now = new double[n];
        take = new double[n];
        u = new double[k];
        un = new double[k];
        give = new double[k];
        part = new double[k];
        went = new double[k];
        coef = new double[k];
        flux = new double[k];
        face = new double[k];
        motion = new double[k];
        for (int i = 0; i < n; i++) {
            mass[i] = RHO0 * m.vol[i];
            energy[i] = P0 / G1 * m.vol[i];
        }
        pressures();
    }

    /** The same air on a mesh made anew after blocks have changed: each block's air goes to the node the block is in now, that of a block filled in to the nearest open one beside it, else out. Air
     * that was rock comes in as the world's own; the motion of the old links becomes heat (est.: a mesh is remade where something broke). */
    Flow on(Mesh to) {
        Flow f = new Flow(to);
        Arrays.fill(f.mass, 0);
        Arrays.fill(f.energy, 0);
        f.outMass = outMass;
        f.outEnergy = outEnergy;
        f.outSmoke = outSmoke;
        f.newAir = newAir;
        f.outOf.putAll(outOf);
        f.around.putAll(around);
        for (String g : gases.keySet()) f.gases.put(g, new double[f.n]);
        for (int l = 0; l < k; l++) for (int e = 0; e < 2; e++) {
            int i = e == 0 ? m.a[l] : m.b[l];
            if (i >= 0) energy[i] += motion[l] * (m.a[l] < 0 || m.b[l] < 0 ? 1 : .5);
        }
        for (int x = m.x0; x < m.x0 + m.nx; x++) for (int y = m.y0; y < m.y0 + m.ny; y++) for (int z = m.z0; z < m.z0 + m.nz; z++) {
            int was = m.at(x, y, z), now = to.at(x, y, z);
            if (was < 0) {
                if (now < 0) continue;
                f.mass[now] += RHO0;
                f.energy[now] += P0 / G1;
                f.newAir += 1;
                for (String g : gases.keySet()) f.gases.get(g)[now] += around.getOrDefault(g, 0.);
                continue;
            }
            for (int s = 0; s < 6 && now < 0; s++) {
                int d = (s & 1) * 2 - 1;
                now = to.at(x + (s < 2 ? d : 0), y + (s >> 1 == 1 ? d : 0), z + (s >> 1 == 2 ? d : 0));
            }
            double s = 1. / m.vol[was];
            if (now < 0) {
                f.outMass += mass[was] * s;
                f.outEnergy += energy[was] * s;
                f.outSmoke += smoke[was] * s;
                f.outEnergy += stir[was] * s;
                for (var g : gases.entrySet()) f.outOf.merge(g.getKey(), g.getValue()[was] * s, Double::sum);
                continue;
            }
            f.mass[now] += mass[was] * s;
            f.energy[now] += energy[was] * s;
            f.smoke[now] += smoke[was] * s;
            f.stir[now] += stir[was] * s;
            for (var g : gases.entrySet()) f.gases.get(g.getKey())[now] += g.getValue()[was] * s;
        }
        f.pressures();
        return f;
    }

    long bytes() {
        return 8L * (13 * n + 9 * k);
    }

    private void pressures() {
        for (int i = 0; i < n; i++) p[i] = G1 * energy[i] / m.vol[i];
    }

    /** Energy, J, and mass and smoke, kg, put into the air within {@code reach} m of a place, evenly by volume; at least into the nearest node. */
    void give(double gx, double gy, double gz, double reach, double joules, double kg, double dark) {
        double v = 0;
        int near = 0;
        double least = Double.MAX_VALUE;
        for (int i = 0; i < n; i++) {
            double o = off(i, gx, gy, gz);
            if (o < least) {
                least = o;
                near = i;
            }
            if (o <= reach * reach) v += m.vol[i];
        }
        for (int i = 0; i < n; i++) {
            if (v > 0 ? off(i, gx, gy, gz) > reach * reach : i != near) continue;
            double s = v > 0 ? m.vol[i] / v : 1;
            energy[i] += joules * s * (1 - SHARE);
            stir[i] += joules * s * SHARE;
            mass[i] += kg * s;
            smoke[i] += dark * s;
        }
        pressures();
    }

    private double off(int i, double x, double y, double z) {
        double a = m.cx[i] - x, b = m.cy[i] - y, c = m.cz[i] - z;
        return a * a + b * b + c * c;
    }

    double rho(int i) {
        return i < 0 ? RHO0 : mass[i] / m.vol[i];
    }

    double press(int i) {
        return i < 0 ? P0 : p[i];
    }

    private double given(int i) {
        return (heat == null ? 0 : heat[i]) + (feed == null ? 0 : feed[i] * R * G / G1 * T0);
    }

    /** How long a step may be for a wave to be followed, s. */
    double sound(double cfl) {
        double most = 1e-9;
        for (int l = 0; l < k; l++) {
            int i = m.a[l], j = m.b[l];
            double c = Math.sqrt(G * Math.max(press(i) / rho(i), press(j) / rho(j)));
            most = Math.max(most, (Math.abs(u[l]) + c) / m.len[l]);
        }
        return cfl / most;
    }

    /** By how fast the air itself goes: at most {@code turns} times a node's air may leave it in a step. */
    double flows(double turns) {
        double most = 1e-9;
        for (int i = 0; i < n; i++) {
            double o = 0;
            for (int e = m.first[i]; e < m.first[i + 1]; e++) {
                int l = m.of[e];
                double v = m.a[l] == i ? u[l] : -u[l];
                if (v > 0) o += v * m.area[l];
            }
            most = Math.max(most, o / m.vol[i]);
        }
        return turns / most;
    }

    /** So short that no piece loses more than a share of its air by pressure alone: speeds of the step before know nothing of a charge that has just gone off. */
    double empties(double share) {
        double most = 1e-9;
        for (int i = 0; i < n; i++) {
            double o = 0, c = Math.sqrt(G * p[i] / rho(i));
            for (int e = m.first[i]; e < m.first[i + 1]; e++) {
                int l = m.of[e];
                double less = p[i] - press(m.a[l] == i ? m.b[l] : m.a[l]);
                if (less > 100) o += m.area[l] * Math.min(.46 * c, .8 * Math.sqrt(2 * less / rho(i)));
            }
            most = Math.max(most, o / m.vol[i]);
        }
        return share / most;
    }

    /** Goes on by {@code dt} s in as many steps as {@code turns} asks for, at most {@code most} of them. */
    int tick(double dt, double turns, int most) {
        double left = dt;
        int s = 0;
        while (left > 1e-9) {
            double h = s >= most - 1 ? left : Math.min(left, Math.max(dt / most, Math.min(flows(turns), empties(EMPTIES))));
            step(h);
            left -= h;
            s++;
        }
        return s;
    }

    /** What the whirls do in a step: equal masses change places through each opening, at half the speed of the whirls on its two sides. */
    private void stirred(double dt) {
        for (int l = 0; l < k; l++) {
            int i = m.a[l], j = m.b[l];
            if (i < 0 || j < 0) continue;
            double e = stir[i] + stir[j], w = Math.sqrt(2 * e / (mass[i] + mass[j]));
            if (w < .01) continue;
            double least = Math.min(mass[i], mass[j]), x = .5 * w * dt * m.area[l] * Math.min(rho(i), rho(j)), kg = least * .15 * (1 - Math.exp(-x / (.15 * least)));
            swap(smoke, i, j, kg);
            swap(energy, i, j, kg);
            swap(stir, i, j, kg);
            for (double[] g : gases.values()) swap(g, i, j, kg);
        }
        for (int i = 0; i < n; i++) if (stir[i] > 0) {
            // d(w)/dt = -w2 / 2L
            double w = Math.sqrt(2 * stir[i] / mass[i]), by = 1 / (1 + w * dt / (2 * SIZE)), left = stir[i] * by * by;
            energy[i] += stir[i] - left;
            stir[i] = left;
        }
        pressures();
    }

    private void swap(double[] of, int i, int j, double kg) {
        double d = kg * (of[i] / mass[i] - of[j] / mass[j]);
        of[i] -= d;
        of[j] += d;
    }

    /** Where heavier air lies on lighter, equal room of both changes places, as fast as a bubble as wide as the face, or a block, rises. {@code gas}: what each named gas weighs is in the mass already. */
    static boolean turns;
    /** How near the pressures are found: a number that buys only accuracy. At 1e-5 the last rounds hang on the order of the pieces, and a house turned lost up to 8 other blocks. */
    static final double SURE = Double.parseDouble(System.getProperty("sure", "1e-9"));
    private void turned(double dt) {
        for (int l = 0; l < k; l++) {
            int i = m.a[l], j = m.b[l];
            if (m.axis[l] != 1 || i < 0 || j < 0) continue;
            double low = rho(i), up = rho(j), more = (up - low) / (.5 * (up + low));
            if (more < 1e-5) continue;
            double w = .35 * Math.sqrt(GRAV * more * Math.min(1, Math.sqrt(m.area[l]))), room = Math.min(.25 * Math.min(m.vol[i], m.vol[j]), .5 * w * m.area[l] * dt);
            for (double[] of : new double[][]{mass, energy, smoke}) turn(of, i, j, room);
            for (double[] g : gases.values()) turn(g, i, j, room);
        }
        pressures();
    }

    private void turn(double[] of, int i, int j, double room) {
        double d = room * (of[i] / m.vol[i] - of[j] / m.vol[j]);
        of[i] -= d;
        of[j] += d;
    }

    /** Where the air of an opening comes from; where it stands still, from where it is pressed harder, not from the piece with the lower number: that one choice, in the first step of all, turned a house's ruin by some blocks. */
    private int from(int l) { return u[l] > 0 || u[l] == 0 && press(m.a[l]) >= press(m.b[l]) ? m.a[l] : m.b[l]; }

    void step(double dt) {
        if (turns) turned(dt);
        if (SHARE > 0) stirred(dt);
        steps++;
        // speed: what the air behind brings along, weight, loss; with the whole step's friction, so no step is too long
        for (int a = 0; a < 3; a++) {
            Arrays.fill(now, 0);
            for (int l = 0; l < k; l++) {
                if (m.axis[l] != a) continue;
                double f = .5 * m.area[l] * u[l];
                if (m.a[l] >= 0) now[m.a[l]] += f;
                if (m.b[l] >= 0) now[m.b[l]] += f;
            }
            for (int l = 0; l < k; l++) {
                if (m.axis[l] != a) continue;
                int i = m.a[l], j = m.b[l], up = from(l);
                double behind = up < 0 ? 0 : now[up] / m.cross[a][up], rho = .5 * (rho(i) + rho(j)), v = Math.abs(u[l]);
                // the weight of the air between a node's middle and the hole, against that of the world's air
                double head = (i < 0 ? 0 : (rho(i) - RHO0) * (m.cy[i] - m.cyl[l])) - (j < 0 ? 0 : (rho(j) - RHO0) * (m.cy[j] - m.cyl[l])), pull = GRAV * head / (rho * m.len[l]);
                double drop = Math.min(.47, Math.abs(press(i) - press(j)) / Math.max(press(i), press(j)));
                double lost = !m.hole[l] ? m.loss[l] : (m.loss[l] + 2) / ((1 - .6 * drop) * (1 - .6 * drop)) - 2;
                double all = 1 + dt * v * (1 + .5 * lost) / m.len[l];
                un[l] = (u[l] + dt * (pull + v * behind / m.len[l])) / all;
                coef[l] = dt / (rho * m.len[l] * all);
                // what comes with the air: its heat and the work it does
                face[l] = G / G1 * (up < 0 ? P0 : p[up]);
            }
        }
        // the pressure air leaves with is that at the end of the step too: asked twice
        for (int l = 0; l < k; l++) give[l] = coef[l];
        for (int again = 0; again < TWICE; again++) {
            if (again > 0) for (int l = 0; l < k; l++) {
                int up = from(l);
                face[l] = G / G1 * (up < 0 ? P0 : Math.max(.05 * p[up], x[up] + P0));
            }
            // V p' / (g-1) + dt sum(face A u') = energy, u' = un - coef (pj' - pi')
            for (int i = 0; i < n; i++) {
                rhs[i] = energy[i] + given(i) * dt - P0 / G1 * m.vol[i];
                diag[i] = m.vol[i] / G1;
            }
            for (int l = 0; l < k; l++) {
                double f = dt * face[l] * m.area[l];
                int i = m.a[l], j = m.b[l];
                coef[l] = give[l] * f;
                if (i >= 0) {
                    rhs[i] -= f * un[l];
                    diag[i] += coef[l];
                }
                if (j >= 0) {
                    rhs[j] += f * un[l];
                    diag[j] += coef[l];
                }
            }
            solve();
            for (int l = 0; l < k; l++) {
                int i = m.a[l], j = m.b[l];
                double f = dt * face[l] * m.area[l];
                double v = un[l] - coef[l] / f * ((j < 0 ? 0 : x[j]) - (i < 0 ? 0 : x[i]));
                // nothing between two nodes goes faster than sound, and a hole lets by no more than a throat does
                if (m.hole[l]) {
                    double c = .5787 * Math.sqrt(G * press(v > 0 ? i : j) / rho(v > 0 ? i : j)) * Math.min(1, 1 / Math.sqrt(Math.max(.1, m.loss[l] + 2)));
                    v = Math.clamp(v, -c, c);
                }
                else {
                    double c = Math.sqrt(G * press(v > 0 ? i : j) / rho(v > 0 ? i : j));
                    v = Math.clamp(v, -c, c);
                }
                u[l] = v;
            }
        }
        // a node gives at most what it has and what comes in; asked again, for less comes in when others give less
        for (int l = 0; l < k; l++) flux[l] = dt * face[l] * m.area[l] * u[l];
        for (int turn = 0; turn < 4; turn++) {
            Arrays.fill(take, 0);
            Arrays.fill(now, 0);
            for (int l = 0; l < k; l++) {
                int from = u[l] >= 0 ? m.a[l] : m.b[l], to = u[l] >= 0 ? m.b[l] : m.a[l];
                if (from >= 0) take[from] += Math.abs(flux[l]);
                if (to >= 0 && turn < 3) now[to] += Math.abs(flux[l]);
            }
            boolean all = true;
            for (int l = 0; l < k; l++) {
                int up = u[l] >= 0 ? m.a[l] : m.b[l];
                if (up < 0 || take[up] <= .9 * (energy[up] + now[up])) continue;
                double by = .9 * (energy[up] + now[up]) / take[up];
                flux[l] *= by;
                u[l] *= by;
                all = false;
                floors++;
            }
            if (all) break;
        }
        // the share of what a node has and gets that goes by each link: of energy with the work it does, so of the air itself 1/g of that
        Arrays.fill(now, 0);
        for (int l = 0; l < k; l++) {
            int to = u[l] >= 0 ? m.b[l] : m.a[l];
            if (to >= 0) now[to] += Math.abs(flux[l]);
        }
        for (int l = 0; l < k; l++) {
            int up = u[l] >= 0 ? m.a[l] : m.b[l];
            part[l] = up < 0 ? 0 : Math.abs(flux[l]) / (G * (energy[up] + now[up]));
        }
        for (int l = 0; l < k; l++) move(energy, m.a[l], m.b[l], flux[l], 0);
        for (int i = 0; i < n; i++) energy[i] += given(i) * dt;
        if (feed != null) for (int i = 0; i < n; i++) mass[i] += feed[i] * dt;
        carry(mass, dt, 1);
        if (soot != null) for (int i = 0; i < n; i++) smoke[i] += soot[i] * dt;
        carry(smoke, dt, 2);
        for (var g : gases.entrySet()) {
            still = around.getOrDefault(g.getKey(), 0.);
            gone = 0;
            carry(g.getValue(), dt, 3);
            outOf.merge(g.getKey(), gone, Double::sum);
        }
        // what motion has gained the air at its two ends has lost, and the other way round; air that cannot pay for it goes slower
        Arrays.fill(take, 0);
        for (int l = 0; l < k; l++) {
            face[l] = .5 * .5 * (rho(m.a[l]) + rho(m.b[l])) * m.area[l] * m.len[l] * u[l] * u[l];
            pay(l, Math.max(0, face[l] - motion[l]), take, 1);
        }
        for (int l = 0; l < k; l++) {
            double more = face[l] - motion[l];
            if (more > 0) {
                double s = Math.min(able(m.a[l]), able(m.b[l]));
                if (s < 1) {
                    u[l] *= Math.sqrt((motion[l] + more * s) / face[l]);
                    more *= s;
                    floors++;
                }
            }
            motion[l] += more;
            flux[l] = more;
        }
        System.arraycopy(energy, 0, now, 0, n);
        for (int l = 0; l < k; l++) pay(l, flux[l], now, -1);
        System.arraycopy(now, 0, energy, 0, n);
        for (int i = 0; i < n; i++) if (!(energy[i] > 0) || !(mass[i] > 0)) throw new IllegalStateException("no air left in node " + i + " step " + steps + " mass " + mass[i] + " energy " + energy[i]);
        pressures();
        for (int j = 0; j < n; j++) push[j] += Math.max(0, p[j] - P0) * dt;
    }

    /** Splits an amount between the two ends of a link by what they have. */
    private void pay(int l, double e, double[] to, int sign) {
        int i = m.a[l], j = m.b[l];
        double wi = i < 0 ? 0 : energy[i], wj = j < 0 ? 0 : energy[j], s = wi + wj;
        if (i >= 0) to[i] += sign * e * wi / s;
        if (j >= 0) to[j] += sign * e * wj / s;
    }

    private double able(int i) {
        return i < 0 || take[i] <= .5 * energy[i] ? 1 : .5 * energy[i] / take[i];
    }

    /** Mass and smoke go with the energy: a node's air as it is with what comes in in the step, of which each link takes its share. Shares are under one in all, so it holds for any step. */
    private void carry(double[] of, double dt, int what) {
        double still = what == 1 ? RHO0 : what == 3 ? this.still : 0;
        System.arraycopy(of, 0, now, 0, n);
        for (int turn = 0; turn < 400; turn++) {
            double off = 0;
            for (int c = 0; c < n; c++) {
                int i = turn % 2 == 0 ? c : n - 1 - c;
                double all = of[i];
                for (int e = m.first[i]; e < m.first[i + 1]; e++) {
                    int l = m.of[e];
                    boolean low = m.a[l] == i;
                    if (low ? u[l] >= 0 : u[l] < 0) continue;
                    int o = low ? m.b[l] : m.a[l];
                    all += o < 0 ? still * dt * Math.abs(u[l]) * m.area[l] : part[l] * now[o];
                }
                off = Math.max(off, Math.abs(all - now[i]) / (all + 1e-3 * m.vol[i]));
                now[i] = all;
            }
            if (off < SURE) break;
        }
        for (int l = 0; l < k; l++) {
            int up = u[l] >= 0 ? m.a[l] : m.b[l];
            flux[l] = Math.signum(u[l]) * (up < 0 ? still * dt * Math.abs(u[l]) * m.area[l] : part[l] * now[up]);
            if (what == 1) went[l] += flux[l];
        }
        for (int l = 0; l < k; l++) move(of, m.a[l], m.b[l], flux[l], what);
    }

    private double gone;

    private void move(double[] of, int i, int j, double f, int what) {
        if (i >= 0) of[i] -= f;
        if (j >= 0) of[j] += f;
        double out = (j < 0 ? f : 0) - (i < 0 ? f : 0);
        if (out == 0) return;
        if (what == 0) outEnergy += out;
        else if (what == 1) outMass += out;
        else if (what == 2) outSmoke += out;
        else gone += out;
    }

    /** Conjugate gradients with the diagonal, over pressure above the world's. */
    private void solve() {
        double rz = 0, all = 0;
        for (int i = 0; i < n; i++) x[i] = p[i] - P0;
        times(x, q);
        for (int i = 0; i < n; i++) {
            r[i] = rhs[i] - q[i];
            z[i] = r[i] / diag[i];
            d[i] = z[i];
            rz += r[i] * z[i];
            all = Math.max(all, Math.abs(z[i]));
        }
        // to a hundredth of a pascal, or a hundred-thousandth of the push
        double enough = Math.max(1e3 * SURE, SURE * all);
        for (int t = 0; t < 400 && all > enough; t++) {
            times(d, q);
            double dq = 0;
            for (int i = 0; i < n; i++) dq += d[i] * q[i];
            if (dq <= 0) break;
            double a = rz / dq, was = rz;
            rz = 0;
            all = 0;
            for (int i = 0; i < n; i++) {
                x[i] += a * d[i];
                r[i] -= a * q[i];
                z[i] = r[i] / diag[i];
                rz += r[i] * z[i];
                all = Math.max(all, Math.abs(z[i]));
            }
            double b = rz / was;
            for (int i = 0; i < n; i++) d[i] = z[i] + b * d[i];
            iterations++;
        }
    }

    private void times(double[] v, double[] to) {
        for (int i = 0; i < n; i++) to[i] = diag[i] * v[i];
        for (int l = 0; l < k; l++) {
            int i = m.a[l], j = m.b[l];
            if (i >= 0 && j >= 0) {
                to[i] -= coef[l] * v[j];
                to[j] -= coef[l] * v[i];
            }
        }
    }

    double motion() {
        double e = 0;
        for (double v : motion) e += v;
        return e;
    }

    double total(double[] of) {
        double s = 0;
        for (double v : of) s += v;
        return s;
    }

    /** Mean over the nodes that {@code in} takes: pressure above the world's, Pa. */
    double over(java.util.function.IntPredicate in) {
        double s = 0, v = 0;
        for (int i = 0; i < n; i++) if (in.test(i)) {
            s += p[i] * m.vol[i];
            v += m.vol[i];
        }
        return s / v - P0;
    }

    double sum(double[] of, java.util.function.IntPredicate in) {
        double s = 0;
        for (int i = 0; i < n; i++) if (in.test(i)) s += of[i];
        return s;
    }
}
