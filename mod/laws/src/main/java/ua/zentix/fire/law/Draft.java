package ua.zentix.fire.law;

import java.util.Arrays;

/**
 * The air of rooms at the pace of a fire: the law <i>Flow</i> with the state the blast's air has, mass and energy of each piece and the pressure that follows from them, but solved for the pressure at the end of a step,
 * so that a step may be as long as the air needs to go through a piece and not as long as sound needs through a block. Pieces are a metre or less high, so a room has its warmth by height (a multi-layer zone model:
 * Suzuki, Harada and Tanaka 2003); openings let pass what the pressures at each height drive, both ways at once where the neutral height lies in them.
 *
 * <p>Every exchange is one number taken from one piece and given to the other. Pieces are worked in the order they were added; no piece, link or block is known by name here.
 */
public final class Draft {
    public static final double R = 287, P0 = 101325, GAMMA = 1.4, CP = GAMMA * R / (GAMMA - 1), GRAV = 9.81, OXYGEN = .232;
    /** What goes along with the air, kg: oxygen; what burns and has not burnt; soot; steam. */
    public static final int O2 = 0, FUEL = 1, SOOT = 2, STEAM = 3, KINDS = 4;
    /** Of an opening's face that a stream fills (Steckler: .68 in, .73 out). */
    private static final double FILLS = .7;
    /** Below so small a difference, Pa, a stream goes by it and not by its root: the solution has no corner at rest. */
    private static final double CALM = 2e-3;
    /** The same where no wall is between two pieces: nothing holds the air there, so how little it takes is no number of the world. */
    private static final double OPEN = .1;
    /** How many times its own air a piece may pass on in one part of a step. */
    private static final double TURNS = 1;
    private static final int ROUNDS = 40;
    /** What a step may leave owing, of the greatest heat given to a piece: it stands as pressure and is settled in the next step, for nothing is lost by it. */
    private static final double CLOSE = 1e-2;

    /** What the wind's gusts change of air by an opening to the yard, m³ a second and m² each way: a fortieth of its speed (one side open, Warren 1977). Cold smoke goes by nothing else. */
    public double gusts = .025;

    /** The world's warmth, K. */
    public double world = 293;

    int n;
    double[] volume = new double[16], low = volume.clone(), high = volume.clone(), mass = volume.clone(), energy = volume.clone();
    /** Pressure over the yard's that the last step found, Pa: where the next begins to look. What a piece holds is off from it by what was left owing, and that would be far from any pressure that drives a stream. */
    double[] press = new double[16];
    double[][] kg = new double[KINDS][16];
    /** J given to a piece in the step that comes: its own, at once. */
    double[] heat = new double[16];
    int links;
    int[] from = new int[16], to = new int[16];
    /** Of a side opening: width, lower and upper edge. Of one in a floor: its area, its height twice. */
    double[] wide = new double[16], bottom = wide.clone(), top = wide.clone(), fills = wide.clone();
    boolean[] flat = new boolean[16], free = new boolean[16];
    /** kg/s from {@link #from} to {@link #to} and back, as of the last step. */
    double[] there = new double[16], back = new double[16];

    // ---- streams that are driven by themselves: a flame's draught takes air from a piece and brings it to another
    int drives;
    private int[] of = new int[16], into = new int[16];
    private double[] much = new double[16];

    // ---- the account, by name
    /** J and kg of each kind: given; gone to the yard less come from it. */
    public double given, outJ, outKg;
    public final double[] put = new double[KINDS], out = new double[KINDS];
    public long steps, rounds, inner;

    public int piece(double volume, double low, double high) {
        if (n == mass.length) {
            int m = 2 * n;
            this.volume = Arrays.copyOf(this.volume, m); this.low = Arrays.copyOf(this.low, m); this.high = Arrays.copyOf(this.high, m); mass = Arrays.copyOf(mass, m); energy = Arrays.copyOf(energy, m); heat = Arrays.copyOf(heat, m); press = Arrays.copyOf(press, m);
            for (int k = 0; k < KINDS; k++) kg[k] = Arrays.copyOf(kg[k], m);
        }
        this.volume[n] = volume; this.low[n] = low; this.high[n] = high;
        rest(n);
        heat[n] = press[n] = 0;
        return n++;
    }

    /** As the yard's air is. */
    void rest(int i) {
        mass[i] = P0 * volume[i] / (R * world);
        energy[i] = P0 * volume[i] / (GAMMA - 1);
        for (int k = 0; k < KINDS; k++) kg[k][i] = k == O2 ? OXYGEN * mass[i] : 0;
    }

    /** An opening in a wall; {@code b} below 0: to the yard. */
    public int side(int a, int b, double width, double bottom, double top) { return link(a, b, width, bottom, top, FILLS, false); }

    /** An opening in a floor of so many m²; {@code whole}: no floor at all, only where one piece ends and the next begins. */
    public int floor(int below, int above, double area, double height, boolean whole) { return link(below, above, area, height, height, whole ? 1 : FILLS, true); }

    private int link(int a, int b, double w, double z0, double z1, double fill, boolean level) {
        if (links == from.length) {
            int m = 2 * links;
            from = Arrays.copyOf(from, m); to = Arrays.copyOf(to, m); wide = Arrays.copyOf(wide, m); bottom = Arrays.copyOf(bottom, m); top = Arrays.copyOf(top, m); fills = Arrays.copyOf(fills, m);
            flat = Arrays.copyOf(flat, m); free = Arrays.copyOf(free, m); there = Arrays.copyOf(there, m); back = Arrays.copyOf(back, m);
        }
        from[links] = a; to[links] = b; wide[links] = w; bottom[links] = z0; top[links] = z1; fills[links] = fill; flat[links] = level; free[links] = fill == 1;
        there[links] = back[links] = 0;
        return links++;
    }

    public double warmth(int i) { return i < 0 ? world : energy[i] * (GAMMA - 1) / (R * mass[i]); }
    private double dense(int i) { return i < 0 ? P0 / (R * world) : mass[i] / volume[i]; }
    /** Pressure over the yard's at the same height, at its floor, Pa. */
    public double over(int i) { return energy[i] * (GAMMA - 1) / volume[i] - P0; }
    public double share(int kind, int i) { return i < 0 ? kind == O2 ? OXYGEN : 0 : kg[kind][i] / mass[i]; }

    public void heat(int i, double joules) { heat[i] += joules; given += joules; }
    /**
     * J that come so quickly that the air has made room for itself before anything else happens: it is as much warmer, at the yard's pressure, and what has no room has gone out with that heat. Up to so many K.
     *
     * @return J that it took
     */
    double blow(int i, double joules, double hottest) {
        double k = warmth(i), full = CP * P0 * volume[i] / R;
        if (k >= hottest) return 0;
        double takes = Math.min(joules, full * StrictMath.log(hottest / k)), stays = StrictMath.exp(-takes / full);
        given += takes; outJ += takes; outKg += mass[i] * (1 - stays);
        mass[i] *= stays;
        for (int j = 0; j < KINDS; j++) { out[j] += kg[j][i] * (1 - stays); kg[j][i] *= stays; }
        return takes;
    }
    /** Kilograms that come from matter into the air, or go: as warm as the air there, so what they bring of heat comes with them and is named. */
    public void put(int i, int kind, double much) {
        double e = much * R / (GAMMA - 1) * warmth(i);
        kg[kind][i] += much; mass[i] += much; energy[i] += e; given += e; put[kind] += much;
    }

    /**
     * A flame of so many watts, whose foot is at a height in a piece, draws the air of the pieces it goes through up with it. {@code above[i]}: the piece over a piece, -1: none. What it brings goes to the highest piece it
     * can reach, which is where the air is as warm as it. Returns that piece; the flame's heat is the caller's to give there.
     */
    public int plume(int i, double foot, double across, double watts, int[] above, double dt) {
        double q = watts / 1000, before = 0, warm = 0, rises = watts, lacks = 0;
        // a broad flame draws as if it came from a point below (Heskestad)
        double start = Math.min(0, -1.02 * across + .083 * StrictMath.pow(q, .4)), tall = Math.max(.1, .235 * StrictMath.pow(q, .4) - 1.02 * across);
        int at = i;
        while (true) {
            double z = high[at] - foot;
            double carries = Math.max(before, drawn(q, z, start, tall) * LEANS);
            double part = Math.min(carries - before, .25 * mass[at] / dt);
            int next = above[at];
            double mixed = before + part > 0 ? (warm + part * warmth(at) + rises / CP) / (before + part) : 1e9;
            // it comes with speed: into warmer air over it, as high as that lifts it (McCaffrey's speeds in and over a flame)
            double v = z <= tall ? 1.9 * StrictMath.pow(q, .2) : 1.1 * StrictMath.cbrt(q / z), head = v * v / (2 * GRAV);
            if (next < 0) break;
            lacks = Math.max(0, lacks + (warmth(next) / mixed - 1) * (high[next] - low[next]));
            // it ends here: what it drew on the way comes to rest, the air of this piece goes round in it
            if (lacks > head) break;
            drive(at, part);
            warm += part * warmth(at); before += part;
            at = next;
        }
        for (int k = drives - 1; k >= 0 && into[k] == -2; k--) into[k] = at;
        return at;
    }
    /** What the draught of a room adds to what a flame draws in still air: 2 to 3 times in the middle of a room, little in a corner (Steckler). */
    static final double LEANS = 1.5;
    /** kg/s past a height over a flame's foot, by kW (Heskestad; in the flame itself it grows with the height). */
    private static double drawn(double q, double z, double start, double tall) {
        double c = Math.max(tall, z), m = .071 * StrictMath.cbrt(q) * StrictMath.pow(c - start, 5 / 3.) + .00192 * q;
        return z >= tall ? m : m * z / tall;
    }

    public void drive(int a, double kgs) { drive(a, -2, kgs); }
    public void drive(int a, int b, double kgs) {
        if (drives == of.length) { of = Arrays.copyOf(of, 2 * drives); into = Arrays.copyOf(into, 2 * drives); much = Arrays.copyOf(much, 2 * drives); }
        of[drives] = a; into[drives] = b; much[drives++] = kgs;
    }

    // ---- a step
    private double[] p = {}, dp, rhs, diag, e0;
    private double[] slope = {}, goes;
    private int[] first = {};
    private double[][] row = {};

    private double span, left, h;
    private double[] all = {};
    /** The round the search for the pressures of a part is at; below 0: none has begun. */
    private int round = -1;
    private boolean broad;
    private double was, part;

    /** Goes on by so many seconds, in as many parts as the quickest stream asks for: no piece is blown through more than some times in one. What was given in heat and drives is spread over them. */
    public void on(double dt) {
        begin(dt);
        while (!work()) {}
    }

    /** The same a little at a time, by {@link #work}; nothing may be given until that is done. */
    void begin(double dt) {
        span = left = h = dt;
        // nothing gives more than most of what it has, whoever asked for it
        for (int i = 0; i < n; i++) if (!(heat[i] > -.8 * energy[i])) { outJ += heat[i] + .8 * energy[i]; heat[i] = -.8 * energy[i]; }
        all = Arrays.copyOf(heat, n);
        round = -1;
    }

    /** One round of a search for pressures, and what follows from them when they are found. True: all of the time has gone by. */
    boolean work() {
        if (left <= 1e-9 * span) {
            Arrays.fill(heat, 0, n, 0);
            drives = 0;
            return true;
        }
        if (round < 0) {
            h = Math.min(h, left);
            if (left - h < .2 * h) h = left;
            for (int i = 0; i < n; i++) heat[i] = all[i] * h / span;
            look();
            round = 0;
        }
        if (!nears() && ++round < ROUNDS) return false;
        round = -1;
        double most = most();
        // also where no pressure was found: a shorter part is always an easier one
        if (!(most <= TURNS) && h > 1e-3 * span) {
            h *= most > 0 ? Math.max(.1, .7 * TURNS / most) : .1;
            return false;
        }
        System.arraycopy(p, 0, press, 0, n);
        go(h);
        left -= h;
        steps++;
        h = Math.min(left, most > 0 ? h * Math.min(3, .7 * TURNS / most) : h * 3);
        return false;
    }

    private void room() {
        if (p.length < n) { int m = mass.length; p = new double[m]; dp = new double[m]; rhs = new double[m]; diag = new double[m]; e0 = new double[m]; first = new int[m]; row = new double[m][]; }
        if (slope.length < links) { slope = new double[from.length]; goes = new double[from.length]; }
    }

    /** Looks for the pressures at the end of a part such that each piece's energy is what comes in less what goes out: from those the last one found. */
    private void look() {
        room();
        for (int i = 0; i < n; i++) { p[i] = press[i]; e0[i] = over(i); first[i] = i; }
        for (int l = 0; l < links; l++) if (to[l] >= 0) { int a = Math.max(from[l], to[l]), b = Math.min(from[l], to[l]); first[a] = Math.min(first[a], b); }
        double price = 0;
        for (int i = 0; i < n; i++) price += (double) (i - first[i]) * (i - first[i]);
        broad = price > DIRECT * (n + links);
        for (int i = 0; i < n && !broad; i++) if (row[i] == null || row[i].length < i - first[i] + 1) row[i] = new double[i - first[i] + 4];
        was = Double.MAX_VALUE;
        part = 1;
    }

    /** One step of Newton's; true: they are found. */
    private boolean nears() {
        rounds++;
        double big = 0, scale = 1;
        for (int i = 0; i < n; i++) { double c = volume[i] / ((GAMMA - 1) * h); diag[i] = c; rhs[i] = heat[i] / h - c * (p[i] - e0[i]); scale = Math.max(scale, Math.abs(heat[i] / h)); if (!broad) Arrays.fill(row[i], 0, i - first[i] + 1, 0); }
        for (int d = 0; d < drives; d++) { double w = much[d] * CP * warmth(of[d]); rhs[of[d]] -= w; if (into[d] >= 0) rhs[into[d]] += w; }
        for (int l = 0; l < links; l++) {
            int a = from[l], b = to[l];
            stream(l);
            double w = CP * (there[l] * warmth(a) - back[l] * warmth(b)), s = slope[l];
            rhs[a] -= w; diag[a] += s;
            if (b >= 0) { rhs[b] += w; diag[b] += s; if (!broad) { int i = Math.max(a, b), j = Math.min(a, b); row[i][j - first[i]] -= s; } }
        }
        for (int i = 0; i < n; i++) big = Math.max(big, Math.abs(rhs[i]));
        if (big < CLOSE * scale + 5) return true;
        // Newton's step may leap over the root of a root: half of it where the last one made it worse
        if (big > was) part = Math.max(.25, part * .5); else part = Math.min(1, part * 1.5);
        was = big;
        if (broad) together(); else factor();
        for (int i = 0; i < n; i++) p[i] += part * dp[i];
        return false;
    }

    /** The greatest share of its air a piece would lose. */
    private double most() {
        double most = 0;
        for (int i = 0; i < n; i++) dp[i] = 0;
        for (int l = 0; l < links; l++) { dp[from[l]] += there[l]; if (to[l] >= 0) dp[to[l]] += back[l]; }
        for (int d = 0; d < drives; d++) dp[of[d]] += much[d];
        for (int i = 0; i < n; i++) most = Math.max(most, dp[i] * h / mass[i]);
        return most;
    }

    /** What passes a link at the pressures as they are, and how much more of its heat would by a Pa. */
    private void stream(int l) {
        int a = from[l], b = to[l];
        double ra = dense(a), rb = dense(b), r0 = dense(-1);
        double qa = p[a] - (ra - r0) * GRAV * (bottom[l] - low[a]), qb = b < 0 ? 0 : p[b] - (rb - r0) * GRAV * (bottom[l] - low[b]);
        double d0 = qa - qb, w = fills[l] * wide[l], calm = free[l] ? OPEN : CALM;
        if (flat[l]) {
            double r = d0 > 0 ? ra : rb, m = w * root(Math.abs(d0), calm) * Math.sqrt(2 * r);
            there[l] = d0 > 0 ? m : 0; back[l] = d0 > 0 ? 0 : m;
            slope[l] = CP * warmth(d0 > 0 ? a : b) * w * Math.sqrt(2 * r) * steep(Math.abs(d0), calm);
            return;
        }
        double tall = top[l] - bottom[l], d1 = d0 - (ra - (b < 0 ? r0 : rb)) * GRAV * tall;
        double up = 0, down = 0, sa = 0, sb = 0;
        // four heights with the weights of Gauss are as near as the law of openings itself, and have no case for a neutral height
        for (int k = 0; k < AT.length; k++) {
            double d = d0 + (d1 - d0) * AT[k], area = w * tall * WEIGHT[k];
            if (d > 0) { up += area * root(d, calm); sa += area * steep(d, calm); } else { down += area * root(-d, calm); sb += area * steep(-d, calm); }
        }
        there[l] = up * Math.sqrt(2 * ra); back[l] = down * Math.sqrt(2 * rb);
        slope[l] = CP * (warmth(a) * sa * Math.sqrt(2 * ra) + warmth(b) * sb * Math.sqrt(2 * rb));
    }
    private static final double[] AT = {.2113248654, .7886751346}, WEIGHT = {.5, .5};
    private static double root(double d, double calm) { return d > calm ? Math.sqrt(d) : d / Math.sqrt(calm); }
    private static double steep(double d, double calm) { return d > calm ? .5 / Math.sqrt(d) : 1 / Math.sqrt(calm); }

    /** Work of the direct way, by that of one round of the other, from which a wide hall goes by rounds (measured on houses: 10 to 60 cost the same). */
    private static final double DIRECT = 30;
    private double[] res = {}, dir, got, pre, root, rest;
    /** Of each piece the links to others, each link twice: where a piece's begin, those to pieces before it first; the other piece; the link. Made anew when a link is added. */
    private int[] begins = {}, before, other, by;
    private double[] ties;
    private int known = -1;

    private void sides() {
        if (known == links && begins.length > n) return;
        known = links;
        begins = new int[n + 1];
        before = new int[n];
        for (int l = 0; l < links; l++) if (to[l] >= 0) { begins[from[l] + 1]++; begins[to[l] + 1]++; }
        for (int i = 0; i < n; i++) begins[i + 1] += begins[i];
        other = new int[begins[n]];
        by = new int[begins[n]];
        ties = new double[begins[n]];
        int[] at = Arrays.copyOf(begins, n);
        for (int later = 0; later < 2; later++) {
            for (int l = 0; l < links; l++) {
                int a = from[l], b = to[l];
                if (b < 0) continue;
                int i = later == 0 ? Math.max(a, b) : Math.min(a, b);
                other[at[i]] = a + b - i;
                by[at[i]++] = l;
            }
            if (later == 0) System.arraycopy(at, 0, before, 0, n);
        }
    }

    /**
     * The same by conjugate gradients, for halls so wide that a skyline fills: what each piece owes. Led by an incomplete factor of Cholesky's that keeps the sums of its rows (MIC(0), as pressures of flows are found: Bridson 2008),
     * so a push crosses the hall in a few rounds and not in one for each piece on the way. As near as a step of Newton's has use for.
     */
    private void together() {
        if (res.length < n) { res = new double[mass.length]; dir = new double[mass.length]; got = new double[mass.length]; pre = new double[mass.length]; root = new double[mass.length]; rest = new double[mass.length]; }
        sides();
        for (int k = 0; k < by.length; k++) ties[k] = slope[by[k]];
        for (int i = 0; i < n; i++) {
            double d = diag[i];
            // rest: what a piece is tied by to those after it
            double after = 0;
            for (int k = before[i]; k < begins[i + 1]; k++) after += ties[k];
            rest[i] = after;
            for (int k = begins[i]; k < before[i]; k++) { int j = other[k]; double a = ties[k]; d -= a * root[j] * root[j] * (a + KEEPS * (rest[j] - a)); }
            root[i] = 1 / Math.sqrt(d < .25 * diag[i] ? diag[i] : d);
        }
        // all is scaled by the factor's diagonal, and the matrix is that factor and its turned half but for the diagonal: so a round goes once over the links and not twice (Eisenstat 1981)
        for (int i = 0; i < n; i++) {
            for (int k = begins[i]; k < begins[i + 1]; k++) ties[k] *= root[i] * root[other[k]];
            rest[i] = diag[i] * root[i] * root[i] - 2;
            dp[i] = 0;
        }
        double s = 0;
        for (int i = 0; i < n; i++) {
            double v = rhs[i] * root[i];
            for (int k = begins[i]; k < before[i]; k++) v += ties[k] * res[other[k]];
            res[i] = dir[i] = v;
            s += v * v;
        }
        double end = s * NEAR;
        for (int r = 0; r < 400 && s > end && s > 0; r++) {
            inner++;
            for (int i = n - 1; i >= 0; i--) {
                double v = dir[i];
                for (int k = before[i]; k < begins[i + 1]; k++) v += ties[k] * pre[other[k]];
                pre[i] = v;
            }
            double d = 0;
            for (int i = 0; i < n; i++) {
                double v = dir[i] + rest[i] * pre[i];
                for (int k = begins[i]; k < before[i]; k++) v += ties[k] * got[other[k]];
                got[i] = v;
                d += dir[i] * (v + pre[i]);
            }
            double step = s / d, now = 0;
            for (int i = 0; i < n; i++) { dp[i] += step * pre[i]; res[i] -= step * (got[i] + pre[i]); now += res[i] * res[i]; }
            double keep = now / s;
            s = now;
            for (int i = 0; i < n; i++) dir[i] = res[i] + keep * dir[i];
        }
        for (int i = 0; i < n; i++) dp[i] *= root[i];
    }
    private static final double KEEPS = .9, NEAR = 1e-3;

    /** Symmetrical and positive: a skyline of Cholesky's, no tolerance. */
    private void factor() {
        for (int i = 0; i < n; i++) {
            double[] li = row[i];
            int fi = first[i];
            for (int j = fi; j < i; j++) {
                double[] lj = row[j];
                int fj = first[j], k = Math.max(fi, fj);
                double s = li[j - fi];
                for (; k < j; k++) s -= li[k - fi] * lj[k - fj];
                li[j - fi] = s / lj[j - fj];
            }
            double s = diag[i];
            for (int k = fi; k < i; k++) s -= li[k - fi] * li[k - fi];
            li[i - fi] = Math.sqrt(s);
        }
        for (int i = 0; i < n; i++) { double s = rhs[i]; for (int k = first[i]; k < i; k++) s -= row[i][k - first[i]] * dp[k]; dp[i] = s / row[i][i - first[i]]; }
        for (int i = n - 1; i >= 0; i--) { dp[i] /= row[i][i - first[i]]; for (int k = first[i]; k < i; k++) dp[k] -= row[i][k - first[i]] * dp[i]; }
    }

    /** Streams of the step: from, to, m³ of the air there. What goes is as thick with all it carries as that air is at the step's end, so a piece may be blown through many times in one step and never gives more than it has. */
    private int flows;
    private int[] out1 = new int[64], in1 = new int[64];
    private double[] v1 = new double[64], e1 = new double[64];
    private int[] head = {}, next = new int[64];
    private double[] leaves = {};
    private final double[][] thick = new double[KINDS + 1][];
    private final double[] yard = new double[KINDS + 1], sum = new double[KINDS + 1];

    private void flow(int a, int b, double v, double e) {
        if (v <= 0 || a == b) return;
        if (flows == v1.length) { int m = 2 * flows; out1 = Arrays.copyOf(out1, m); in1 = Arrays.copyOf(in1, m); v1 = Arrays.copyOf(v1, m); e1 = Arrays.copyOf(e1, m); next = Arrays.copyOf(next, m); }
        out1[flows] = a; in1[flows] = b; e1[flows] = e; v1[flows++] = v;
    }

    private void go(double h) {
        if (leaves.length < n) { leaves = new double[mass.length]; head = new int[mass.length]; for (int k = 0; k <= KINDS; k++) thick[k] = new double[mass.length]; }
        flows = 0;
        for (int l = 0; l < links; l++) {
            int a = from[l], b = to[l];
            double ra = dense(a), rb = dense(b);
            // the heat that goes is what the pressures were solved by
            double go = there[l] * h / ra, come = back[l] * h / rb, ea = there[l] * h * CP * warmth(a), eb = back[l] * h * CP * warmth(b);
            // warm air under cooler changes places with it: as much room one way as the other, so no pressure knows of it (Epstein 1988 for a hole in a floor)
            if (flat[l] && b >= 0 && rb > ra * 1.0001) {
                double v = .1 * StrictMath.pow(wide[l], 1.25) * Math.sqrt(2 * GRAV * (rb - ra) / (ra + rb)) * h;
                go += v; come += v; ea += v * P0 * CP / R; eb += v * P0 * CP / R;
            }
            if (b < 0 && !flat[l]) {
                // beside a stream that is stronger they are nothing
                double v = Math.max(0, gusts * wide[l] * (top[l] - bottom[l]) * h - Math.max(go, come));
                go += v; come += v; ea += v * P0 * CP / R; eb += v * P0 * CP / R;
            }
            flow(a, b, go, ea); flow(b, a, come, eb);
        }
        for (int d = 0; d < drives; d++) flow(of[d], into[d], much[d] * h / dense(of[d]), much[d] * h * CP * warmth(of[d]));
        for (int i = 0; i < n; i++) { energy[i] += heat[i]; leaves[i] = volume[i]; head[i] = -1; thick[KINDS][i] = mass[i] / volume[i]; for (int k = 0; k < KINDS; k++) thick[k][i] = kg[k][i] / volume[i]; }
        for (int f = 0; f < flows; f++) { if (out1[f] >= 0) leaves[out1[f]] += v1[f]; if (in1[f] >= 0) { next[f] = head[in1[f]]; head[in1[f]] = f; } }
        yard[KINDS] = dense(-1); yard[O2] = OXYGEN * yard[KINDS];
        // up and down in turn, for that is how most of it goes
        for (int r = 0; r < SWEEPS; r++) {
            double off = 0;
            for (int c = 0; c < n; c++) {
                int i = (r & 1) == 0 ? c : n - 1 - c;
                sum[KINDS] = mass[i];
                for (int k = 0; k < KINDS; k++) sum[k] = kg[k][i];
                for (int f = head[i]; f >= 0; f = next[f]) { int o = out1[f]; double v = v1[f]; if (o < 0) for (int k = 0; k <= KINDS; k++) sum[k] += v * yard[k]; else for (int k = 0; k <= KINDS; k++) sum[k] += v * thick[k][o]; }
                double was = thick[KINDS][i], by = 1 / leaves[i];
                for (int k = 0; k <= KINDS; k++) thick[k][i] = sum[k] * by;
                off = Math.max(off, Math.abs(thick[KINDS][i] / was - 1));
            }
            if (off < 1e-5) break;
        }
        for (int f = 0; f < flows; f++) {
            int a = out1[f], b = in1[f];
            double v = v1[f], e = e1[f], m = v * (a < 0 ? yard[KINDS] : thick[KINDS][a]);
            if (a >= 0) { mass[a] -= m; energy[a] -= e; } else { outKg -= m; outJ -= e; }
            if (b >= 0) { mass[b] += m; energy[b] += e; } else { outKg += m; outJ += e; }
            for (int k = 0; k < KINDS; k++) {
                double w = v * (a < 0 ? yard[k] : thick[k][a]);
                if (w == 0) continue;
                if (a >= 0) kg[k][a] -= w; else out[k] -= w;
                if (b >= 0) kg[k][b] += w; else out[k] += w;
            }
        }
    }
    private static final int SWEEPS = 60;

    /** kg/s that came back through a link in the last step. */
    public double in(int link) { return back[link]; }

    /** J in all pieces. */
    public double holds() { double s = 0; for (int i = 0; i < n; i++) s += energy[i]; return s; }
    /** kg of a kind, of all of it below 0. */
    public double holds(int kind) { double s = 0; for (int i = 0; i < n; i++) s += kind < 0 ? mass[i] : kg[kind][i]; return s; }
}
