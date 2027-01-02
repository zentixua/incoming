package ua.zentix.destruction.law;

import swift.Sweep;
import ua.zentix.base.api.Shock;

import java.util.Arrays;

/**
 * What one house answers to a front of any length with no charge near. The front (#1668) says what of the wave comes to each face; walls are asked by {@link Break} with the push they have had so far and the building by {@link Stand}, as
 * {@code Blown} does it. What a push of seconds asks beside that, and a push of milliseconds does not feel (Glasstone 1977, 4.41 to 4.49; UFC 3-340-02, 2-15.3):
 * <ol>
 * <li>the reflected excess on a face clears in 3 S / U;</li>
 * <li>a wall is pressed by the difference of its two sides, and rooms fill through doors, broken panes and broken walls: the air's own law of openings, with a room as one piece of air (foundation, section 4: cut at narrow places);</li>
 * <li>the far side is pressed too once the wave is round, and then the wind blows on what still stands for the rest of the phase.</li>
 * </ol>
 */
final class Blow {
    private static final double DRAG = 1.3, BACK = .3, FACE = 10, P0 = 101_325, RHO = 1.2, NARROW = .6;
    private static final int[] DX = {1, -1, 0, 0, 0, 0}, DY = {0, 0, 1, -1, 0, 0}, DZ = {0, 0, 0, 0, 1, -1};
    /** For trials: rooms that never fill, as the front alone has it. */
    static boolean SHUT = Boolean.getBoolean("shut");
    /** For trials: the front goes on indoors, past what it takes, and a wall there has the greater of it and the gas. It changes no verdict of Damage (results/damage-indoors.txt), so it is off. */
    static boolean INDOORS = Boolean.getBoolean("indoors");
    static double FINE = Double.parseDouble(System.getProperty("fine", "1"));
    int[] lost = {};
    int knocked, fell, rooms, steps, asks;
    /** ns: the box of the front, the walls in time, the rest state, the fall. */
    long box, walls, rest, fall;
    /** When the front touches it, m from the burst. */
    double first;

    private final City.House h;
    private final int w, tall, d, sx, sy;
    private final Stuff[] what;
    /** Of a cell of air: 0 outside, else its room. */
    private final int[] room;
    private double[] over, volume;

    private Blow(City.House h, Cells t) {
        this.h = h;
        w = h.wide() + 2; tall = h.high() + 2; d = h.deep() + 2;
        sy = d; sx = d * tall;
        what = new Stuff[w * tall * d];
        room = new int[what.length];
        for (int x = 0, i = 0; x < w; x++) for (int y = 0; y < tall; y++) for (int z = 0; z < d; z++) what[i++] = y > 0 && (x == 0 || z == 0 || x == w - 1 || z == d - 1 || y == tall - 1) ? Stuff.AIR : t.at(x - 1, y - 1, z - 1);
    }
    private int high() { return h.high(); }
    private int step(int k) { return DX[k] * sx + DY[k] * sy + DZ[k]; }
    private boolean in(int i) { int z = i % d, y = i / d % tall, x = i / sx; return x > 0 && z > 0 && y > 0 && x < w - 1 && z < d - 1 && y < tall - 1; }

    /** Ways between rooms, and out, a square metre each: from, to, by which cell outside, and the way in from there. */
    private int[] a = new int[64], b = new int[64], by = new int[64], in = new int[64];
    private int ways;
    private void way(int p, int q, int cell, int inward) {
        if (p == q && p != 0 || p == 0 && q == 0) return;
        if (ways == a.length) { a = Arrays.copyOf(a, 2 * ways); b = Arrays.copyOf(b, 2 * ways); by = Arrays.copyOf(by, 2 * ways); in = Arrays.copyOf(in, 2 * ways); }
        a[ways] = p; b[ways] = q; in[ways] = inward; by[ways++] = cell;
    }

    /** Air under a roof, cut where it is one block wide. */
    private void rooms() {
        int[] air = new int[what.length];
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) {
            boolean under = false;
            for (int y = tall - 2; y > 0; y--) { int i = x * sx + y * sy + z; if (what[i].solid()) under = true; else if (under && what[i].form() == Stuff.Form.VOID) air[i] = 1; }
        }
        int[] narrow = new int[what.length];
        boolean[] door = new boolean[what.length];
        for (int i = 0; i < air.length; i++) if (air[i] == 1) {
            int best = 0, most = 2;
            for (int k : new int[]{0, 4, 2}) {
                int shut = 0;
                if (what[i + step(k)].solid() || what[i - step(k)].solid()) continue;
                for (int j = 0; j < 6; j++) if (j >> 1 != k >> 1 && solid(i + step(j))) shut++;
                if (shut > most) { most = shut; best = k + 1; }
            }
            narrow[i] = best;
        }
        int[] q = new int[air.length];
        double[] v = new double[16];
        for (int i = 0; i < air.length; i++) if (air[i] == 1 && narrow[i] == 0 && room[i] == 0) {
            int n = 0, r = ++rooms;
            q[n++] = i; room[i] = r;
            for (int k = 0; k < n; k++) for (int j = 0; j < 6; j++) { int o = q[k] + step(j); if (air[o] == 1 && narrow[o] == 0 && room[o] == 0) { room[o] = r; q[n++] = o; } }
            if (r >= v.length) v = Arrays.copyOf(v, 2 * r);
            v[r] = n;
        }
        // a run of narrow air, a passage, is a room of its own; a single one is a way
        for (int i = 0; i < air.length; i++) if (narrow[i] > 0 && room[i] == 0) {
            int s = step(narrow[i] - 1);
            if (narrow[i + s] == 0 && narrow[i - s] == 0) continue;
            int n = 0, r = ++rooms;
            q[n++] = i; room[i] = r;
            for (int k = 0; k < n; k++) for (int j = 0; j < 6; j++) { int o = q[k] + step(j); if (narrow[o] > 0 && room[o] == 0 && (narrow[o + step(narrow[o] - 1)] > 0 || narrow[o - step(narrow[o] - 1)] > 0)) { room[o] = r; q[n++] = o; } }
            if (r >= v.length) v = Arrays.copyOf(v, 2 * r);
            v[r] = n;
        }
        for (int i = 0; i < air.length; i++) if (air[i] == 1) {
            if (narrow[i] > 0 && room[i] == 0) { int s = step(narrow[i] - 1), p = room[i - s], r = room[i + s]; door[i] = true; way(p, r, p == 0 ? i - s : i + s, p == 0 ? narrow[i] - 1 : narrow[i] - 1 ^ 1); room[i] = p != 0 ? p : r; v[room[i]]++; }
        }
        for (int i = 0; i < air.length; i++) if (air[i] == 1 && room[i] > 0 && !door[i]) for (int j = 0; j < 6; j++) { int o = i + step(j); if (air[o] == 1 ? j % 2 == 0 && room[o] != room[i] && room[o] > 0 && narrow[i] == 0 && narrow[o] == 0 : what[o].form() == Stuff.Form.VOID) way(room[i], room[o], o, j ^ 1); }
        volume = v;
        over = new double[rooms + 1];
    }
    private boolean solid(int i) { return what[i].solid() || what[i].form() == Stuff.Form.PANE; }

    static Blow of(City.Front f, Sweep.Wave wave, int ox, int oy, int oz, City.House h, Cells t) {
        long t0 = System.nanoTime();
        Sweep.Box box = f.sweep.box(h.x(), h.z(), h.x() + h.wide() - 1, h.z() + h.deep() - 1, (x, y, z, r) -> {});
        Blow r = new Blow(h, t);
        r.first = h.near(ox, oz);
        long t1 = System.nanoTime();
        r.box = t1 - t0;
        if (box == null) return r;
        r.go(wave, box, ox, oy, oz, t);
        return r;
    }

    private void go(Sweep.Wave wave, Sweep.Box box, int ox, int oy, int oz, Cells t) {
        long t0 = System.nanoTime();
        rooms();
        int n = 0, cells = what.length;
        // plates: a block and a way through it, from air to air
        // what stands deeper than a plate along x or z, a floor by its edge, a wall end on: no push breaks it that way, and all of it goes on to the building. A block, and the way the push on its open face goes
        int thick = 0;
        int[] mass = new int[1024], on = new int[1024];
        int[] at = new int[1024], from = new int[1024], to = new int[1024], dir = new int[1024];
        for (int i = 0; i < cells; i++) {
            if (!in(i) || what[i].form() == Stuff.Form.VOID) continue;
            for (int k = 0; k < 6; k += 2) {
                int s = step(k), p = i, q = i, deep = 1;
                while (deep <= Break.DEEP && in(p + s) && what[p + s].form() != Stuff.Form.VOID) { p += s; deep++; }
                while (deep <= Break.DEEP && in(q - s) && what[q - s].form() != Stuff.Form.VOID) { q -= s; deep++; }
                if (deep > Break.DEEP || what[p + s].solid() || what[q - s].solid()) {
                    if (k != 2) for (int e = 0; e < 2; e++) if (what[e == 0 ? i - s : i + s].form() == Stuff.Form.VOID) {
                        if (thick == mass.length) { mass = Arrays.copyOf(mass, 2 * thick); on = Arrays.copyOf(on, 2 * thick); }
                        mass[thick] = i; on[thick++] = k + e;
                    }
                    continue;
                }
                if (n == at.length) { at = Arrays.copyOf(at, 2 * n); from = Arrays.copyOf(from, 2 * n); to = Arrays.copyOf(to, 2 * n); dir = Arrays.copyOf(dir, 2 * n); }
                at[n] = i; from[n] = q - s; to[n] = p + s; dir[n++] = k;
            }
        }
        // what comes to a cell outside, by time
        float[] peak = new float[cells], lasts = new float[cells], comes = new float[cells];
        boolean[] known = new boolean[cells];
        double nearest = Math.max(1, Math.hypot(first, Math.max(0, oy - high()))), u0 = Shock.front(wave.peak(nearest)), cx = h.x() + (w - 2) / 2. - ox, cz = h.z() + (d - 2) / 2. - oz, high = h.high(), longest = 0, most = 0;
        double wideX = Math.min(FACE, Math.max(.5, Math.min((d - 2) / 2., high))), wideZ = Math.min(FACE, Math.max(.5, Math.min((w - 2) / 2., high)));
        for (int k = 0; k < n + ways + thick; k++) for (int e = 0; e < 2; e++) {
            int c = k < n ? e == 0 ? from[k] : to[k] : k < n + ways ? by[k - n] : mass[k - n - ways] - step(on[k - n - ways]);
            if (known[c] || room[c] != 0 && !INDOORS) continue;
            known[c] = true;
            double x = h.x() + c / sx - 1 - ox, y = c / d % tall - 1 - oy, z = h.z() + c % d - 1 - oz, r = Math.max(1, Math.sqrt(x * x + y * y + z * z)), p = wave.peak(r) * box.share((int) x + ox, (int) y + oy, (int) z + oz, false), im = wave.impulse(r) * box.share((int) x + ox, (int) y + oy, (int) z + oz, true);
            if (p < 50) continue;
            peak[c] = (float) p; lasts[c] = (float) (2 * im / p); comes[c] = (float) Math.max(0, (r - nearest) / u0);
            longest = Math.max(longest, comes[c] + lasts[c]);
            most = Math.max(most, p);
        }
        Faces f = new Faces(2 * n), g = new Faces(2 * Math.max(8, ways));
        for (int k = 0; k < n; k++) { face(f, 2 * k, from[k], dir[k], peak, lasts, comes, ox, oz, wideX, wideZ, u0); face(f, 2 * k + 1, to[k], dir[k] ^ 1, peak, lasts, comes, ox, oz, wideX, wideZ, u0); }
        Faces m = new Faces(Math.max(1, thick));
        for (int k = 0; k < thick; k++) face(m, k, mass[k] - step(on[k]), on[k], peak, lasts, comes, ox, oz, wideX, wideZ, u0);
        int set = 0;
        // what no push of this wave can take is not asked again until a wall beside it has gone: the greatest peak there is, for the whole phase
        boolean[] never = new boolean[2 * n], near = new boolean[2 * n], looked = new boolean[2 * n];
        double least = Break.onFace(most, 1) + Shock.dynamic(most);
        float[] had = new float[2 * n], top = new float[2 * n], ask = new float[2 * n], pace = new float[cells], gap = new float[cells], fx = new float[cells], fz = new float[cells], bx = new float[cells], bz = new float[cells];
        byte[] gone = new byte[cells];
        double now = 0, round = (Math.max(w, d) + 4 * Math.max(wideX, wideZ)) / u0, side = Math.sqrt(2 / RHO);
        Cells mine = (x, y, z) -> { if (x < -1 || z < -1 || x > w - 2 || z > d - 2 || y > tall - 2 || y < -1) return t.at(x, y, z); return what[(x + 1) * sx + (y + 1) * sy + z + 1]; };
        int[] went = new int[cells];
        // what presses falls with the phase: once the rooms are full and the wave is round, the wind alone is left, and that is asked of the building below
        double end = most == 0 ? 0 : Math.min(longest, Math.max(round, .05) + 1);
        for (int o = 0; end > 0 && o < 2 * n; o++) never[o] = look(mine, f, o, at[o / 2], dir[o / 2], least, longest);
        Arrays.fill(looked, true);
        while (now < end) {
            double dt = Math.min(now > round ? .02 : .004, Math.max(.0005, now * .02)) * FINE, mid = now + dt / 2, strong = 0;
            steps++;
            for (int k = 0; k < n; k++) {
                int i = at[k];
                if (gone[i] == 2) continue;
                int way = dir[k];
                // nothing of this wave can take it, and what it hands on to the building is over
                if (never[2 * k] && never[2 * k + 1] && gone[i] == 0 && (now >= round || way == 2 || from[k] != i - step(way))) continue;
                double p = f.at(2 * k, mid, over), q = f.at(2 * k + 1, mid, over), net = p - q;
                if (Math.abs(net) > strong) strong = Math.abs(net);
                // on the building: the whole difference, on one block of each plate only
                int x = i / sx;
                if (way == 0 && from[k] == i - sx && now < round) { bx[i] += net * dt; if (Math.abs(net) > Math.abs(fx[i])) fx[i] = (float) net; }
                if (way == 4 && from[k] == i - 1 && now < round) { bz[i] += net * dt; if (Math.abs(net) > Math.abs(fz[i])) fz[i] = (float) net; }
                if (gone[i] == 1) { pace[i] += Math.abs(net) / what[i].mass() * dt; continue; }
                int o = 2 * k + (net > 0 ? 0 : 1);
                if (never[2 * k] && never[2 * k + 1]) continue;
                // what presses back takes back what had pressed
                had[o ^ 1] = (float) Math.max(0, had[o ^ 1] - Math.abs(net) * dt);
                had[o] += Math.abs(net) * dt;
                if (Math.abs(net) > top[o] * (near[o] ? 1.01f : 1.05f)) { top[o] = (float) Math.abs(net); ask[o] = Math.min(ask[o], had[o]); }
                if (top[o] < 300 || had[o] < ask[o] || never[o]) continue;
                if (!looked[o]) { looked[o] = true; if (never[o] = look(mine, f, o, i, way, least, longest)) continue; }
                asks++;
                int y = i / d % tall - 1, z = i % d - 1;
                long ans = Break.press(mine, x - 1, y, z, top[o], had[o], net > 0 ? way : way ^ 1);
                if (Break.breaks(ans)) { gone[i] = 1; pace[i] = (float) Break.speed(ans); continue; }
                double s = Break.strain(ans);
                near[o] = s > .4;
                // how far it has come grows with the square of the push
                ask[o] = (float) (had[o] * (s <= 0 ? 3 : Math.min(3, Math.max(1.03, .9 / Math.sqrt(s)))));
            }
            if (now < round) for (int k = 0; k < thick; k++) {
                int i = mass[k];
                if (gone[i] != 0) continue;
                double p = m.at(k, mid, over) * ((on[k] & 1) == 0 ? 1 : -1);
                if (on[k] < 2) { bx[i] += p * dt; if (Math.abs(p) > Math.abs(fx[i])) fx[i] = (float) p; } else { bz[i] += p * dt; if (Math.abs(p) > Math.abs(fz[i])) fz[i] = (float) p; }
            }
            int c = 0;
            for (int i = 0; i < cells; i++) if (gone[i] == 1) { gap[i] += pace[i] * dt; if (gap[i] >= (what[i].form() == Stuff.Form.PANE ? .02 : .25)) went[c++] = i; }
            boolean walls = false;
            for (int k = 0; k < c; k++) { gone[went[k]] = 2; walls |= what[went[k]].form() != Stuff.Form.PANE; what[went[k]] = Stuff.AIR; }
            if (walls) {
                // Break looks along the two lines of a plate through the block, and as deep as a plate may be
                boolean[] alongX = new boolean[tall * d], alongY = new boolean[w * d], alongZ = new boolean[w * tall];
                for (int k = 0; k < c; k++) {
                    int x = went[k] / sx, y = went[k] / d % tall, z = went[k] % d;
                    for (int e = -Break.DEEP - 1; e <= Break.DEEP + 1; e++) {
                        if (y + e >= 0 && y + e < tall) { alongX[(y + e) * d + z] = true; alongZ[x * tall + y + e] = true; }
                        if (z + e >= 0 && z + e < d) { alongX[y * d + z + e] = true; alongY[x * d + z + e] = true; }
                        if (x + e >= 0 && x + e < w) { alongY[(x + e) * d + z] = true; alongZ[(x + e) * tall + y] = true; }
                    }
                }
                for (int k = 0; k < n; k++) { int i = at[k], x = i / sx, y = i / d % tall, z = i % d; if (alongX[y * d + z] || alongY[x * d + z] || alongZ[x * tall + y]) never[2 * k] = never[2 * k + 1] = looked[2 * k] = looked[2 * k + 1] = false; }
            }
            for (int k = 0; k < c; k++) open(went[k]);
            if (c > 0) for (int k = 0; k < n; k++) if (gone[at[k]] < 2) {
                int s = step(dir[k]), x = from[k], y = to[k], i = at[k];
                while (x != i - s && gone[x + s] == 2) x += s;
                while (y != i + s && gone[y - s] == 2) y -= s;
                if (x != from[k]) { from[k] = x; near(peak, lasts, comes, x, s); face(f, 2 * k, x, dir[k], peak, lasts, comes, ox, oz, wideX, wideZ, u0); }
                if (y != to[k]) { to[k] = y; near(peak, lasts, comes, y, -s); face(f, 2 * k + 1, y, dir[k] ^ 1, peak, lasts, comes, ox, oz, wideX, wideZ, u0); }
            }
            if (c > 0) {
                int left = 0;
                for (int k = 0; k < n; k++) if (gone[at[k]] < 2) {
                    if (left != k) { at[left] = at[k]; from[left] = from[k]; to[left] = to[k]; dir[left] = dir[k]; for (int e = 0; e < 2; e++) { int x = 2 * k + e, y = 2 * left + e; f.copy(x, y); had[y] = had[x]; top[y] = top[x]; ask[y] = ask[x]; never[y] = never[x]; near[y] = near[x]; looked[y] = looked[x]; } }
                    left++;
                }
                n = left;
            }
            while (2 * ways > g.room.length) g.more();
            for (; set < ways; set++) { if (room[by[set]] == 0) near(peak, lasts, comes, by[set], -step(in[set])); face(g, set, by[set], in[set], peak, lasts, comes, ox, oz, wideX, wideZ, u0); }
            if (!SHUT) for (int part = 0; part < 4; part++) for (int k = 0; k < ways; k++) {
                double p = a[k] == 0 ? g.at(k, mid, over) : over[a[k]], q = b[k] == 0 ? g.at(k, mid, over) : over[b[k]], diff = p - q;
                if (Math.abs(diff) < 1) continue;
                double moved = NARROW * side * Math.sqrt(Math.abs(diff)) * dt / 4 * 1.4 * P0, v1 = a[k] == 0 ? 1e9 : volume[a[k]], v2 = b[k] == 0 ? 1e9 : volume[b[k]], all = Math.abs(diff) / (1 / v1 + 1 / v2) / 2;
                moved = Math.signum(diff) * Math.min(moved, all);
                if (a[k] != 0) over[a[k]] -= moved / v1;
                if (b[k] != 0) over[b[k]] += moved / v2;
            }
            now += dt;
            if (now > round && now > .05 && strong < 1000) break;
        }
        for (int i = 0; i < cells; i++) if (gone[i] > 0) knocked++;
        long t1 = System.nanoTime();
        walls = t1 - t0;
        if (knocked == 0) return;
        Stand s = new Stand(t, h.at()[0], h.at()[1], h.at()[2]);
        long t2 = System.nanoTime();
        rest = t2 - t1;
        boolean[] out = new boolean[s.n];
        Stand.Push px = new Stand.Push(s.n, true, true), pz = new Stand.Push(s.n, false, true);
        for (int i = 0; i < s.n; i++) {
            int c = (s.x[i] + 1) * sx + (s.y[i] + 1) * sy + s.z[i] + 1;
            out[i] = gone[c] > 0;
            px.force[i] = Math.round(fx[c]); px.blow[i] = Math.round(bx[c]);
            pz.force[i] = Math.round(fz[c]); pz.blow[i] = Math.round(bz[c]);
        }
        s.blow(out, px, pz);
        for (int was = -1; was != s.lost(); ) {
            was = s.lost();
            Stand.Push wx = new Stand.Push(s.n, true, true), wz = new Stand.Push(s.n, false, true);
            if (wind(s, peak, lasts, round, cx, cz, wx, true) | wind(s, peak, lasts, round, cx, cz, wz, false)) s.blow(new boolean[s.n], wx, wz);
        }
        int c = 0;
        int[] l = new int[s.lost()];
        for (int i = 0; i < s.n; i++) if (!s.here[i]) { l[c++] = s.x[i] << 16 | s.y[i] << 8 | s.z[i]; if (!out[i]) fell++; }
        Arrays.sort(l);
        lost = l;
        fall = System.nanoTime() - t2;
    }

    /** Where a wall stood outside there is what stood before it. */
    private void near(float[] peak, float[] lasts, float[] comes, int c, int back) {
        if (peak[c] > 0 || room[c] != 0) return;
        for (int k = 0; k < 6; k++) { int o = c + step(k); if (o >= 0 && o < peak.length && room[o] == 0 && peak[o] > peak[c]) { peak[c] = peak[o]; lasts[c] = lasts[o]; comes[c] = comes[o]; } }
    }

    /** A wall is gone: a way where it stood. */
    private void open(int i) {
        int best = -1;
        for (int k = 0; k < 6; k++) { int o = i + step(k); if (what[o].form() == Stuff.Form.VOID && room[o] != 0) best = room[o]; }
        room[i] = Math.max(0, best);
        for (int k = 0; k < 6; k++) { int o = i + step(k); if (what[o].form() == Stuff.Form.VOID) way(room[i], room[o], room[o] == 0 ? o : i, room[o] == 0 ? k ^ 1 : k); }
    }

    /** Of a face, from the cell before it: which room, or what the wave brings to it. All that does not change while it presses. */
    private static final class Faces {
        int[] room; float[] peak, lasts, comes, excess, clears, turned, fills;
        int n;
        Faces(int m) { room = new int[m]; peak = new float[m]; lasts = new float[m]; comes = new float[m]; excess = new float[m]; clears = new float[m]; turned = new float[m]; fills = new float[m]; }
        void more() { int m = 2 * room.length; room = Arrays.copyOf(room, m); peak = Arrays.copyOf(peak, m); lasts = Arrays.copyOf(lasts, m); comes = Arrays.copyOf(comes, m); excess = Arrays.copyOf(excess, m); clears = Arrays.copyOf(clears, m); turned = Arrays.copyOf(turned, m); fills = Arrays.copyOf(fills, m); }
        void copy(int x, int y) { room[y] = room[x]; peak[y] = peak[x]; lasts[y] = lasts[x]; comes[y] = comes[x]; excess[y] = excess[x]; clears[y] = clears[x]; turned[y] = turned[x]; fills[y] = fills[x]; }
        double at(int f, double t, double[] over) {
            double since = t - comes[f], of = lasts[f];
            if (room[f] != 0) {
                // the front is the gas's advance: while it presses a wall has the greater of the two
                double g = over[room[f]];
                return since < 0 || since >= clears[f] || peak[f] == 0 ? g : Math.max(g, (peak[f] + excess[f]) * (1 - since / clears[f]));
            }
            if (since < 0 || since >= of) return 0;
            double p = peak[f] * (1 - since / of), cos = turned[f];
            if (cos > 0) return p + Shock.dynamic(p) * cos + (since < clears[f] ? excess[f] * (1 - since / clears[f]) : 0);
            // round the corner it comes to the far side, and fills it over four widths; a side the wave runs along has it at once, one on the slant in between
            return cos < 0 ? p * (1 + cos * (1 - Math.min(1, since / fills[f]))) + BACK * Shock.dynamic(p) * cos : p;
        }
    }

    /** Whether the greatest peak there is, for the whole phase, could not take it. */
    private boolean look(Cells mine, Faces f, int o, int i, int way, double least, double longest) {
        double bound = least + (f.room[o] == 0 ? f.excess[o] : 0);
        asks++;
        return !Break.breaks(Break.press(mine, i / sx - 1, i / d % tall - 1, i % d - 1, bound, bound * longest, (o & 1) == 0 ? way : way ^ 1));
    }

    /** Sets face {@code f}: from cell {@code c}, which the push goes away from along {@code way}. */
    private void face(Faces to, int f, int c, int way, float[] peak, float[] lasts, float[] comes, int ox, int oz, double wideX, double wideZ, double u0) {
        to.room[f] = room[c];
        to.peak[f] = peak[c]; to.lasts[f] = lasts[c]; to.comes[f] = comes[c];
        double x = h.x() + c / sx - 1 - ox, z = h.z() + c % d - 1 - oz, r = Math.sqrt(x * x + z * z), cos = way < 2 ? DX[way] * x / r : way > 3 ? DZ[way] * z / r : 0, wide = way < 2 ? wideX : wideZ;
        to.turned[f] = (float) cos;
        to.excess[f] = cos > 0 && peak[c] > 0 ? (float) (Break.onFace(peak[c], cos) - peak[c]) : 0;
        to.clears[f] = (float) (3 * wide / u0);
        to.fills[f] = (float) (4 * wide / u0);
    }

    private boolean wind(Stand s, float[] peak, float[] lasts, double from, double cx, double cz, Stand.Push to, boolean alongX) {
        boolean any = false;
        int side = (alongX ? cx : cz) > 0 ? 1 : -1, deep = (alongX ? w : d) - 2;
        double cos = Math.abs(alongX ? cx : cz) / Math.hypot(cx, cz);
        for (int i = 0; i < s.n; i++) {
            if (!s.here[i] || s.ground[i]) continue;
            int x = s.x[i], y = s.y[i], z = s.z[i];
            boolean first = true;
            for (int k = 1; first && k < deep; k++) { int j = alongX ? s.at(x - side * k, y, z) : s.at(x, y, z - side * k); first = j < 0 || !s.here[j]; }
            if (!first) continue;
            // what blows here is what came to the first face of this row
            int c = alongX ? (side > 0 ? 0 : w - 1) * sx + (y + 1) * sy + z + 1 : (x + 1) * sx + (y + 1) * sy + (side > 0 ? 0 : d - 1);
            for (int k = 0; k < deep && peak[c] == 0; k++) c += side * (alongX ? sx : 1);
            double left = lasts[c] - from;
            if (left <= 0) continue;
            double force = DRAG * Shock.dynamic(peak[c]) * cos * left / lasts[c];
            to.force[i] = side * Math.round(force);
            to.blow[i] = side * Math.round(force * left / 2);
            any = true;
        }
        return any;
    }
}
