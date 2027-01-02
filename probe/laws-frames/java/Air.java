package ua.zentix.destruction.law;

import java.util.Arrays;

/**
 * The air of ../../laws-lead/joined/Gas.java, equation by equation, on pieces joined by openings that may lie any way: a piece has its room, and its motion in the axes of its own land; an opening has its area and its way in the axes of the land
 * on either side. The room of a piece may change in a step (a hull that comes or goes): it is pressed or let out by that, and the work is named.
 */
final class Air {
    static final double G = 1.4, G1 = .4, LATE = .55, EMPTIES = .15, SOUND = 340.3;
    final double P0, RHO0, E0;
    int n, k;
    /** Of a piece: room now and at the tick's end, m³; energy with that of the open air, J; mass, smoke, kg. */
    double[] room, will, energy, mass, smoke;
    /** Of an opening: from, to (-1: the sky), m², m between the middles; speed through it against its own frame, m/s, and energy of motion. */
    int[] a, b;
    double[] area, len, u, motion;
    /** Its way in the axes of both lands; how fast its frame goes along it against each of them; how much of it is upward. */
    double[][] wa = new double[3][], wb = new double[3][];
    double[] da, db, up;
    /** For the sky's: how far and at what angle the charge lies, and what the air past it has taken up. */
    double[] away, cos, moved;
    double outEnergy, outMass, outSmoke, work, newMass, newEnergy;
    long steps, rounds, rounds2;
    double fine = 1;
    /** Less where a block stands for a part of one. */
    double weight = 9.81;
    double[] now, rhs, diag, x, r, d, q, z, out, in, snd, un, old, coef, cf, face, flux, go, part;
    double[][] v = new double[3][];

    Air(double p0, double rho0) { P0 = p0; RHO0 = rho0; E0 = p0 / G1; }

    void shape(int n, int k) {
        this.n = n; this.k = k;
        c0 = new double[n];
        now = new double[n]; rhs = new double[n]; diag = new double[n]; x = new double[n]; r = new double[n]; d = new double[n]; q = new double[n]; z = new double[n]; out = new double[n]; in = new double[n]; snd = new double[n];
        un = new double[k]; old = new double[k]; coef = new double[k]; cf = new double[k]; face = new double[k]; flux = new double[k]; go = new double[k]; part = new double[k];
        for (int i = 0; i < 3; i++) v[i] = new double[n];
    }

    /** What is added up at a piece is added with its rounding kept (Neumaier 1974), so the order of its openings is no part of the answer: a rounding of 1e-16 grew threefold every dozen steps, and a scene turned by a quarter lost up to 5 other blocks. */
    private double[] c0;
    private void add(double[] s, int i, double v) { double a = s[i], t = a + v; c0[i] += Math.abs(a) >= Math.abs(v) ? a - t + v : v - t + a; s[i] = t; }
    private void sum(double[] s) { for (int i = 0; i < n; i++) { s[i] += c0[i]; c0[i] = 0; } }
    private double dot(double[] a, double[] b) { double s = 0, c = 0; for (int i = 0; i < n; i++) { double v = a[i] * b[i], t = s + v; c += Math.abs(s) >= Math.abs(v) ? s - t + v : v - t + s; s = t; } return s + c; }

    double over(int i) { return i < 0 ? 0 : G1 * energy[i] / room[i] - P0; }
    private double e(int i) { return i < 0 ? E0 : energy[i] / room[i]; }
    private double rho(int i) { return i < 0 ? RHO0 : mass[i] / room[i]; }
    private double snd(int i) { return i < 0 ? Math.sqrt(G * P0 / RHO0) : snd[i]; }
    double total(double[] of) { double s = 0, c = 0; for (double v : of) { double t = s + v; c += Math.abs(s) >= Math.abs(v) ? s - t + v : v - t + s; s = t; } return s + c; }

    void burn(double joules) { double all = total(smoke) + outSmoke; if (all > 0) for (int i = 0; i < n; i++) energy[i] += joules * smoke[i] / all; burnt += all > 0 ? joules * (1 - outSmoke / all) : 0; }
    double burnt;

    /** Goes on by dt; {@code left}: what of the tick is still to come, over which the rooms go to what they will be. */
    void on(double dt, double left) {
        double todo = dt;
        int s = 0, many = (int) Math.ceil(10 / fine);
        while (todo > 1e-9) {
            double h = s >= many - 1 ? todo : Math.min(todo, Math.max(dt / many, longest()));
            step(h, left);
            todo -= h;
            left -= h;
            s++;
        }
    }

    private double longest() {
        Arrays.fill(out, 0); Arrays.fill(in, 0);
        for (int i = 0; i < n; i++) snd[i] = Math.sqrt(G * G1 * energy[i] / mass[i]);
        for (int l = 0; l < k; l++) {
            int i = a[l], j = b[l];
            double w = Math.abs(u[l]) * area[l], dp = G1 * (e(i) - e(j));
            if (u[l] > 0 && i >= 0) out[i] += w; else if (u[l] < 0 && j >= 0) out[j] += w;
            if (dp > 100 && i >= 0) in[i] += area[l] * Math.min(.46 * snd[i], .8 * Math.sqrt(2 * (dp - 100) / rho(i)));
            if (dp < -100 && j >= 0) in[j] += area[l] * Math.min(.46 * snd[j], .8 * Math.sqrt(2 * (-dp - 100) / rho(j)));
        }
        double fast = 0, hard = 0;
        for (int i = 0; i < n; i++) { fast = Math.max(fast, out[i] / room[i]); hard = Math.max(hard, in[i] / room[i]); }
        return fine * Math.min(1 / Math.max(1e-9, fast), EMPTIES / Math.max(1e-9, hard));
    }

    private void step(double dt, double left) {
        steps++;
        // motion of a piece in its own axes: half of what goes by each of its openings
        for (int c = 0; c < 3; c++) {
            double[] to = v[c], ca = wa[c], cb = wb[c];
            Arrays.fill(to, 0);
            for (int l = 0; l < k; l++) {
                if (a[l] >= 0 && ca[l] != 0) add(to, a[l], .5 * area[l] * (u[l] + da[l]) * ca[l]);
                if (b[l] >= 0 && cb[l] != 0) add(to, b[l], .5 * area[l] * (u[l] + db[l]) * cb[l]);
            }
            sum(to);
        }
        for (int i = 0; i < n; i++) { for (int c = 0; c < 3; c++) v[c][i] /= cross[c] == null ? side * side : cross[c][i]; snd[i] = Math.sqrt(G * G1 * energy[i] / mass[i]); }
        for (int l = 0; l < k; l++) {
            int i = a[l], j = b[l];
            double w = u[l], at = Math.abs(w), rho = .5 * (rho(i) + rho(j)), behind = 0;
            if (w > 0 && i >= 0) behind = v[0][i] * wa[0][l] + v[1][i] * wa[1][l] + v[2][i] * wa[2][l] - da[l];
            if (w < 0 && j >= 0) behind = v[0][j] * wb[0][l] + v[1][j] * wb[1][l] + v[2][j] * wb[2][l] - db[l];
            if (w > 0 && i < 0) behind = -da[l];
            if (w < 0 && j < 0) behind = -db[l];
            // the sky's air stands still; to a hull that moves it comes
            if ((i < 0 || j < 0) && da[l] == 0 && db[l] == 0 && (w > 0 ? i : j) < 0) behind = 0;
            un[l] = w + dt * at * behind / len[l];
            if (i >= 0 && j >= 0) un[l] -= dt * weight * up[l] * (rho - RHO0) / rho;
            double s = 1 / (1 + dt * at / len[l]);
            un[l] *= s;
            coef[l] = s * dt / (rho * len[l]);
            face[l] = G * dt * area[l] * (w > 0 ? e(i) : w < 0 ? e(j) : .5 * (e(i) + e(j)));
            if (moved != null && (i < 0 || j < 0)) {
                double y = 1 / (1 / (RHO0 * SOUND) + dt / (RHO0 * away[l])), f = 1 / (1 + coef[l] * y / cos[l]);
                // the rim itself may go: it is the air's own speed that the open air answers
                double goes = i < 0 ? da[l] : db[l];
                un[l] = (un[l] + (i < 0 ? -1 : 1) * coef[l] * y * moved[l] - coef[l] * y / cos[l] * goes) * f;
                coef[l] *= f;
            }
            old[l] = w;
            un[l] -= (1 - LATE) * G1 * coef[l] * (e(j) - e(i));
        }
        for (int i = 0; i < n; i++) in[i] = (will[i] - room[i]) * Math.min(1, dt / left);
        for (int again = 0; again < 2; again++) {
            if (again > 0) for (int l = 0; l < k; l++) {
                int i = a[l], j = b[l];
                double ei = e(i), ej = e(j), xi = i < 0 ? 0 : x[i], xj = j < 0 ? 0 : x[j];
                face[l] = area[l] * G / G1 * dt * (u[l] > 0 ? Math.max(.05 * G1 * ei, xi + P0) : u[l] < 0 ? Math.max(.05 * G1 * ej, xj + P0) : .5 * (Math.max(.05 * G1 * ei, xi + P0) + Math.max(.05 * G1 * ej, xj + P0)));
            }
            for (int i = 0; i < n; i++) { double w = room[i] + in[i]; rhs[i] = energy[i] - E0 * w - P0 * in[i]; diag[i] = w / G1 + in[i]; }
            for (int l = 0; l < k; l++) {
                double f = face[l] * (LATE * un[l] + (1 - LATE) * old[l]);
                cf[l] = coef[l] * face[l] * LATE * LATE;
                int i = a[l], j = b[l];
                if (i >= 0) add(rhs, i, -f);
                if (j >= 0) add(rhs, j, f);
            }
            sum(rhs);
            for (int l = 0; l < k; l++) { if (a[l] >= 0) add(diag, a[l], cf[l]); if (b[l] >= 0) add(diag, b[l], cf[l]); }
            sum(diag);
            solve(again > 0);
            for (int l = 0; l < k; l++) {
                int i = a[l], j = b[l];
                u[l] = Math.max(Math.min(un[l] - LATE * coef[l] * ((j < 0 ? 0 : x[j]) - (i < 0 ? 0 : x[i])), snd(i)), -snd(j));
            }
        }
        if (moved != null) for (int l = 0; l < k; l++) if (a[l] < 0 || b[l] < 0) {
            double y = 1 / (1 / (RHO0 * SOUND) + dt / (RHO0 * away[l])), o = (a[l] < 0 ? -1 : 1) * (u[l] + (a[l] < 0 ? da[l] : db[l]));
            moved[l] += dt * y * (o / cos[l] - moved[l]) / (RHO0 * away[l]);
        }
        for (int l = 0; l < k; l++) { go[l] = LATE * u[l] + (1 - LATE) * old[l]; flux[l] = face[l] * go[l]; }
        for (int turn = 0; turn < 4; turn++) {
            passes();
            boolean all = true;
            for (int i = 0; i < n; i++) { double has = .9 * (energy[i] + this.now[i]); z[i] = out[i] > has ? has / out[i] : 1; all &= z[i] == 1; }
            if (all) break;
            for (int l = 0; l < k; l++) { int s = flux[l] > 0 ? a[l] : b[l]; if (s >= 0 && z[s] < 1) { flux[l] *= z[s]; u[l] *= z[s]; go[l] *= z[s]; } }
            if (turn == 3) passes();
        }
        for (int i = 0; i < n; i++) q[i] = 1 / (G * (energy[i] + now[i]));
        for (int l = 0; l < k; l++) { int s = flux[l] > 0 ? a[l] : b[l]; part[l] = s < 0 ? 0 : flux[l] * q[s]; }
        for (int l = 0; l < k; l++) { if (a[l] >= 0) add(energy, a[l], -flux[l]); else outEnergy -= flux[l]; if (b[l] >= 0) add(energy, b[l], flux[l]); else outEnergy += flux[l]; }
        sum(energy);
        for (int i = 0; i < n; i++) if (in[i] != 0) { double w = (x[i] + P0) * in[i]; energy[i] -= w; work += w; room[i] += in[i]; }
        outMass += carry(mass, true, dt);
        outSmoke += carry(smoke, false, dt);
        Arrays.fill(z, 0);
        for (int l = 0; l < k; l++) {
            double m = .25 * (rho(a[l]) + rho(b[l])) * area[l] * len[l] * u[l] * u[l], more = m - motion[l], ei = a[l] < 0 ? 0 : energy[a[l]], ej = b[l] < 0 ? 0 : energy[b[l]], s = ei / Math.max(1, ei + ej);
            motion[l] = m;
            if (a[l] >= 0) add(z, a[l], more * s); else outEnergy -= more * s;
            if (b[l] >= 0) add(z, b[l], more * (ej / Math.max(1, ei + ej))); else outEnergy -= more - more * s;
        }
        sum(z);
        for (int i = 0; i < n; i++) { double was = energy[i]; energy[i] = Math.max(.05 * E0 * room[i], was - z[i]); made += energy[i] - was + z[i]; }
    }
    /** J made up where a piece could not pay for its motion: must stay nothing. */
    double made;
    /** Across each axis of its land, how wide a piece is, m²: a block's whole face, less what another land covers of it. Null: whole, {@code side} wide. */
    double side = 1;
    double[][] cross = new double[3][];

    private void passes() {
        Arrays.fill(out, 0); Arrays.fill(now, 0);
        for (int l = 0; l < k; l++) {
            double f = Math.abs(flux[l]);
            int s = flux[l] > 0 ? a[l] : b[l];
            if (s >= 0) add(out, s, f);
        }
        sum(out);
        for (int l = 0; l < k; l++) { int t = flux[l] > 0 ? b[l] : a[l]; if (t >= 0) add(now, t, Math.abs(flux[l])); }
        sum(now);
    }

    private double carry(double[] of, boolean still, double dt) {
        System.arraycopy(of, 0, rhs, 0, n);
        double gone = 0;
        if (still) for (int l = 0; l < k; l++) {
            int s = go[l] > 0 ? a[l] : b[l], t = go[l] > 0 ? b[l] : a[l];
            if (s < 0 && t >= 0) { double m = RHO0 * dt * area[l] * Math.abs(go[l]); add(rhs, t, m); gone -= m; }
        }
        sum(rhs);
        double[] is = now, to = z;
        System.arraycopy(rhs, 0, is, 0, n);
        for (int turn = 0; turn < 200; turn++) {
            System.arraycopy(rhs, 0, to, 0, n);
            for (int l = 0; l < k; l++) { double p = part[l]; if (p > 0) { if (b[l] >= 0) add(to, b[l], p * is[a[l]]); } else if (p < 0 && a[l] >= 0) add(to, a[l], -p * is[b[l]]); }
            sum(to);
            boolean off = false;
            for (int i = 0; i < n; i++) off |= Math.abs(to[i] - is[i]) > 1e-7 * (to[i] + 1e-4 * room[i]);
            double[] w = is; is = to; to = w;
            rounds2++;
            if (!off) break;
        }
        // what goes by each opening leaves one and comes to the other by one number
        System.arraycopy(rhs, 0, of, 0, n);
        for (int l = 0; l < k; l++) {
            double p = part[l];
            if (p == 0) continue;
            int s = p > 0 ? a[l] : b[l], t = p > 0 ? b[l] : a[l];
            double m = Math.abs(p) * is[s];
            add(of, s, -m);
            if (t >= 0) add(of, t, m); else gone += m;
        }
        sum(of);
        return gone;
    }

    private void solve(boolean on) {
        if (!on) for (int i = 0; i < n; i++) x[i] = G1 * energy[i] / room[i] - P0;
        times(x, q);
        double rz = 0, all = 0;
        for (int i = 0; i < n; i++) { r[i] = rhs[i] - q[i]; d[i] = r[i] / diag[i]; all = Math.max(all, Math.abs(d[i])); }
        rz = dot(r, d);
        double enough = Math.max(1e-4, 1e-8 * all);
        for (int t = 0; t < 400 && all > enough; t++) {
            times(d, q);
            double dq = dot(d, q);
            if (dq <= 0) break;
            double by = rz / dq, was = rz;
            all = 0;
            for (int i = 0; i < n; i++) { x[i] += by * d[i]; r[i] -= by * q[i]; z[i] = r[i] / diag[i]; all = Math.max(all, Math.abs(z[i])); }
            rz = dot(r, z);
            by = rz / was;
            for (int i = 0; i < n; i++) d[i] = z[i] + by * d[i];
            rounds++;
        }
    }
    private void times(double[] of, double[] to) {
        for (int i = 0; i < n; i++) to[i] = diag[i] * of[i];
        for (int l = 0; l < k; l++) { int i = a[l], j = b[l]; if (i >= 0 && j >= 0) { add(to, i, -cf[l] * of[j]); add(to, j, -cf[l] * of[i]); } }
        sum(to);
    }
}
