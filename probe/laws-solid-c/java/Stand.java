package ua.zentix.destruction.law;

import java.util.Arrays;

/**
 * What of a building stands once blocks are lost, and under wind, a shake or a blow that its plates have borne. No forces are worked out and nothing is stepped in time: three questions are asked of what
 * is left, again and again, until nothing more goes.
 * <ol>
 * <li><b>Reach.</b> How far is a block from what goes straight down to the ground? Up and down is free, sideways costs by material and by the height of the run it is in (today's {@link Frame}). Too far, and
 * clearly farther than it stood: it falls. What was held from two opposite sides and is now held from one gets its load at once: a reach over the root of two.</li>
 * <li><b>Rubble.</b> What falls lands on what stands under it in its column. A floor breaks if the blow is more than its plate takes ({@link Break}, by its spans as it was built).</li>
 * <li><b>Foot.</b> At every height, what hangs together above it stands on its foot as a beam's end: its weight holds it down, its material holds it together. If its weight lies too far out, or a push from
 * the side tips it or folds its posts, all above goes.</li>
 * </ol>
 * Everything that is added up is a whole number and everything that goes at once goes together, so neither the order of blocks nor turn, mirror or shift can matter. Reach and rubble only ever take more when
 * more is lost, so their end is one and the same however it is come to (least fixed point); the foot is the one question for which that is not so.
 */
final class Stand {
    /** {@link Frame} has 3.45, set while a span was asked as if it were a block longer ({@link #spans}); with that mended a span of ten bears what it did. */
    private static final double REACH = 3.15, BORNE = 1;
    /** One whole reach, and the least more than it stood that counts, a half. */
    /** What breaks before it bends holds together by what lies on it, pulled by a tenth of its strength (est.): one number for reach, joints and foot. */
    private static final double BRITTLE = .1;
    /** A wall of planks is nailed and has not grown together: on edge it bears a tenth of what one sheet of that wood would (est.). A floor of them lies over its beams in one piece. */
    private static final double NAILS = .1;
    static final int WHOLE = 1000, MORE = 500;
    /** What loses one of two holds gets its load at once, which counts twice (the alternate path's factor, GSA 2003); bending grows with the length squared: a reach over the root of two. */
    private static final int SUDDEN = 707;
    private static final double WORSE = 1.15;
    /** A foot fails only under so many times what it bore as found (Frame.STANDING). */
    private static final double MARGIN = 2.4;
    /** Everything that stands has stood in a wind of 20 m/s (est.). */
    static final double USUAL = .6 * 20 * 20;
    /** Wind on the near side and its pull on the far one together (est.). */
    private static final double BOTH = 1.3;
    private static final double G = 9.81;
    /** Prints what each foot bears of a push from the side. */
    private double lacks;
    private static final boolean LIMITS = Boolean.getBoolean("limits");
    private static final int FAR = Integer.MAX_VALUE / 4;

    final int n;
    final int[] x, y, z;
    final Stuff[] stuff;
    Cells cells;
    final int x0, y0, z0, w, h, d;
    final int[] grid;
    private final int dx = 1;
    final int dz, dy;
    final int[] cell;
    boolean[] here;
    /** Fell by itself, not by the event: it is rubble. */
    boolean[] fell;
    private final boolean[] based, held, slight, loose, crown;
    /** Ways (bits by {@link #SX}) to soil and rock beside it that is not listed. Land beside a thing bears it as far as the joint goes, and stands in the way of what leans or is pushed into it; it pulls nothing back. */
    private final byte[] beside;
    /** Stands on soil or rock that it is not itself of: that bears it and does not pull it back, and is no part of its depth, whether the ground was listed with the building or not. So the height of the land has no say. */
    private final boolean[] rests;
    /** The land as it was found ({@link #land}): no wall, no brace and no run of a building goes on in it. */
    private boolean[] earth;
    /** Of that, what goes down to ground that is not listed: no push breaks it as a wall; what a charge digs by touch is another law. */
    boolean[] ground;
    /** kg, cm of material, kPa it bears pulled and pressed. */
    private final int[] kg, cm, pull, crush;
    private int[] cost;
    private final double[] load;
    private final short[] edges;
    /** Which floating thing a block is of, 0 for none; whether it holds that up. */
    private final int[] hung;
    private final boolean[] anchor;
    private int floats;
    private final int[] first;
    private final int[][] stood = new int[5][];
    private final boolean[] spanned;
    private final float[] leant, pressed;

    /** The same building as it was found, whole again: all that was worked out about it then is taken over, for it hangs on nothing that came later. */
    Stand(Stand o) {
        cells = o.cells; n = o.n; x = o.x; y = o.y; z = o.z; stuff = o.stuff; x0 = o.x0; y0 = o.y0; z0 = o.z0; w = o.w; h = o.h; d = o.d; dz = o.dz; dy = o.dy; grid = o.grid; cell = o.cell;
        placed = o.placed; beside = o.beside; based = o.based; held = o.held; slight = o.slight; loose = o.loose; crown = o.crown; rests = o.rests; earth = o.earth; ground = o.ground; kg = o.kg; cm = o.cm; pull = o.pull; crush = o.crush; cost = o.cost; load = o.load;
        edges = o.edges; paths = o.paths; known = o.known; joints = o.joints; hung = o.hung; anchor = o.anchor; floats = o.floats; first = o.first; order = o.order; spanned = o.spanned; leant = o.leant; pressed = o.pressed; spare = o.spare; bore = o.bore; judged = o.judged; proven = o.proven;
        System.arraycopy(o.stood, 0, stood, 0, stood.length);
        here = new boolean[n]; Arrays.fill(here, true);
        fell = new boolean[n];
        if (floats > 0) floating = afloat();
    }

    /** The blocks of a building, any order; what is not among them and solid is ground. */
    Stand(Cells cells, int[] x, int[] y, int[] z) {
        this.cells = cells;
        this.x = x;
        this.y = y;
        this.z = z;
        n = x.length;
        int ax = Integer.MAX_VALUE, ay = ax, az = ax, bx = Integer.MIN_VALUE, by = bx, bz = bx;
        for (int i = 0; i < n; i++) {
            ax = Math.min(ax, x[i]); bx = Math.max(bx, x[i]);
            ay = Math.min(ay, y[i]); by = Math.max(by, y[i]);
            az = Math.min(az, z[i]); bz = Math.max(bz, z[i]);
        }
        x0 = ax - 1; y0 = ay - 1; z0 = az - 1;
        w = bx - ax + 3; h = by - ay + 3; d = bz - az + 3;
        dz = w;
        dy = w * d;
        grid = new int[w * d * h];
        Arrays.fill(grid, -1);
        cell = new int[n];
        stuff = new Stuff[n];
        here = new boolean[n];
        fell = new boolean[n];
        placed = new boolean[n]; beside = new byte[n]; based = new boolean[n]; rests = new boolean[n]; held = new boolean[n]; slight = new boolean[n]; loose = new boolean[n]; crown = new boolean[n]; anchor = new boolean[n];
        kg = new int[n]; cm = new int[n]; pull = new int[n]; crush = new int[n]; load = new double[n]; hung = new int[n];
        edges = new short[n];
        for (int i = 0; i < n; i++) {
            cell[i] = x[i] - x0 + w * (z[i] - z0) + dy * (y[i] - y0);
            grid[cell[i]] = i;
        }
        for (int i = 0; i < n; i++) {
            Stuff s = stuff[i] = cells.at(x[i], y[i], z[i]);
            here[i] = true;
            loose[i] = s.form() == Stuff.Form.LOOSE;
            crown[i] = s.form() == Stuff.Form.CROWN;
            slight[i] = s.form() != Stuff.Form.PLATE && s.form() != Stuff.Form.FIRM;
            numbers(i, s);
            based[i] = grid[cell[i] - dy] < 0 && cells.at(x[i], y[i] - 1, z[i]).solid();
            Stuff below = cells.at(x[i], y[i] - 1, z[i]);
            rests[i] = (based[i] || below.natural()) && !below.name().equals(s.name());
            // what hangs from rock; soil over a cellar lies on it and holds nothing (est.)
            Stuff over = cells.at(x[i], y[i] + 1, z[i]);
            held[i] = grid[cell[i] + dy] < 0 && over.solid() && over.hold().pull() >= 2;
            for (int k = 0; k < 4; k++) {
                int o = side(k);
                if (grid[cell[i] + o] >= 0) continue;
                Stuff next = cells.at(x[i] + SX[k], y[i], z[i] + SZ[k]);
                if (next.solid()) { if (next.natural()) beside[i] |= (byte) (1 << k); else held[i] = true; }
            }
        }
        for (int i = 0; i < n; i++) if (!slight[i] || crown[i]) for (int k = 0; k < 12; k++) {
            int j = grid[cell[i] + edge(k)];
            if (j < 0 || loose[j] || crown[i] != crown[j]) continue;
            // blocks that share a neighbour hold by it, and do not begin to hold each other when it goes
            if (EX[k] != 0 && body(cell[i] + EX[k]) || EY[k] != 0 && body(cell[i] + EY[k] * dy) || EZ[k] != 0 && body(cell[i] + EZ[k] * dz)) continue;
            // known from both of its ends, whoever is asked first
            edges[i] |= (short) (1 << k);
            edges[j] |= (short) (1 << BACK[6 + k] - 6);
        }
        costs();
        int[] q = new int[n];
        for (int i = 0; i < n; i++) if (hung[i] == 0) flood(q, i);
        first = levels();
        ground = land();
        earth = ground.clone();
        // soil over a cellar is the same layer of land, though it can fall
        int[] line = new int[n];
        int many = 0;
        for (int i = 0; i < n; i++) if (earth[i]) line[many++] = i;
        for (int k = 0; k < many; k++) for (int o = 0; o < 4; o++) { int j = grid[cell[line[k]] + side(o)]; if (j >= 0 && !earth[j] && stuff[j].natural() && stuff[j].name().equals(stuff[line[k]].name())) { earth[j] = true; line[many++] = j; } }
        stood[4] = ways(4);
        // what stands and no way leads to, a roof that touches a door along one edge, is held by its place
        for (int i = 0; i < n; i++) placed[i] = stood[4][i] >= FAR;
        boolean plain = floats == 0;
        for (int i = 0; i < n && plain; i++) plain = !stuff[i].natural();
        writes = plain;
        if (plain) known = new Known[5];
        for (int k = 0; k < 5; k++) stood[k] = ways(k);
        writes = false;
        spanned = new boolean[n];
        for (int i = 0; i < n; i++) spanned[i] = spans(stood, i);
        leant = new float[n];
        pressed = new float[n];
        spare = new double[n];
        Arrays.fill(spare, 1);
        prove();
        bore = loads();
        foot(true, null, null, 0, false);
    }

    /** What a block weighs and bears by its stuff. */
    private void numbers(int i, Stuff s) {
        kg[i] = (int) Math.max(1, Math.round(s.mass()));
        // a fence or a torch is as much wood as it weighs (600 kg/m³), not a metre of it
        cm[i] = (int) Math.max(1, Math.round(loose[i] ? s.mass() / 6 : s.thickness() * 100));
        // what bends before it is lost is pulled as well as pressed; brick and stone hold together by what lies on them (est.: a tenth)
        pull[i] = (int) Math.round(s.bend() / 1000 * (s.turn() > 0 ? 1 : BRITTLE));
        // est.: brick 5 MPa, the others by the support law's own table; what has no strength there bears a trace, for what stands as found must have something that can be proven
        crush[i] = (int) Math.max(1, Math.round(5000 * s.hold().crush() / 30));
        // what never breaks has no bending strength in the table: it holds together all the same
        if (pull[i] == 0) pull[i] = Math.max(1, crush[i] / 10);
    }

    /**
     * What stands has other numbers now: its wood has rotted, its iron is cold, its roof is wet. {@code now} says for each block that still stands what it is made of, the same kind of block with other strength or weight. How it was found stays as it was noted, so what
     * bore well before and bears little now is seen to; {@link #settle} then says what comes down.
     */
    void becomes(Cells now) {
        if (proven == null && !judged) proven = new float[][]{usual(0), usual(1), null, null, usual(4), usual(5)};
        cells = now;
        for (int i = 0; i < n; i++) if (here[i]) {
            Stuff s = now.at(x[i], y[i], z[i]);
            if (s.form() != stuff[i].form()) throw new IllegalArgumentException("another kind of block at " + x[i] + " " + y[i] + " " + z[i] + ": " + s.name() + " for " + stuff[i].name());
            numbers(i, stuff[i] = s);
        }
        costs();
        paths = new Paths[5];
        known = null;
        joints = null;
    }
    /** How each foot bore the usual wind as it was found, by way. */
    private float[][] proven;

    private static final int[] SX = {1, -1, 0, 0}, SZ = {0, 0, 1, -1};
    private static final int[] EX = {1, 1, -1, -1, 1, 1, -1, -1, 0, 0, 0, 0}, EY = {0, 0, 0, 0, 1, -1, 1, -1, 1, 1, -1, -1}, EZ = {1, -1, 1, -1, 0, 0, 0, 0, 1, -1, 1, -1};

    private int side(int k) { return SX[k] + SZ[k] * dz; }

    private int edge(int k) { return EX[k] + EY[k] * dy + EZ[k] * dz; }

    int at(int px, int py, int pz) {
        int a = px - x0, b = py - y0, c = pz - z0;
        return a < 0 || b < 0 || c < 0 || a >= w || b >= h || c >= d ? -1 : grid[a + w * c + dy * b];
    }

    private int there(int c) {
        int i = grid[c];
        return i >= 0 && here[i] ? i : -1;
    }

    /**
     * What a step sideways into a block takes of the reach: what stands on that block over all its height loads it, and what bears that is the height to which both stand side by side, for only there does a cut between them hold. So a
     * wall that runs on over a gap is a deep beam, and one that only stands on a floor is a load on it. In an even wall both are its height, and it is {@link Frame}'s rule.
     */
    private void costs() {
        cost = new int[18 * n];
        for (int i = 0; i < n; i++) if (!slight[i]) {
            double q = 0;
            int a = cell[i];
            while (grown(a - dy)) a -= dy;
            do q += stuff[grid[a]].hold().weight() + BORNE; while (grown(a) && plate(grid[a += dy]));
            load[i] = q;
        }
        for (int i = 0; i < n; i++) for (int o = 0; o < 18; o++) {
            if (o == 4 || o == 5) continue;
            int j = grid[cell[i] + over(o)];
            if (j < 0) continue;
            if (slight[j]) { cost[18 * i + o] = 300; continue; }
            int deep = 1, by = over(o);
            if (!slight[i]) {
                for (int a = cell[i] + dy; grown(a - dy) && grown(a - dy + by); a += dy) deep++;
                for (int a = cell[i] - dy; grown(a) && grown(a + by); a -= dy) deep++;
            }
            // the sum of what is in the cut, each row by its own stuff: one row of concrete does not make concrete of a brick wall
            double bears = across(j, deep);
            if (deep > 1) {
                for (int a = cell[i] + dy; grown(a - dy) && grown(a - dy + by); a += dy) bears += across(grid[a + by], deep);
                for (int a = cell[i] - dy; grown(a) && grown(a + by); a -= dy) bears += across(grid[a + by], deep);
            }
            cost[18 * i + o] = (int) Math.min(50 * WHOLE, Math.round(WHOLE * Math.sqrt(load[j] / Math.max(.01, bears * deep)) / REACH));
        }
    }

    /** What a step out of land that is not listed into this block takes: {@link #costs} for a neighbour of soil, as high as soil and wall stand side by side. */
    private int step(int i, int k) {
        if (slight[i]) return 300;
        int deep = 1;
        for (int a = cell[i] + dy, u = y[i] + 1; grown(a - dy) && grid[a + side(k)] < 0 && cells.at(x[i] + SX[k], u, z[i] + SZ[k]).natural(); a += dy, u++) deep++;
        for (int a = cell[i] - dy, u = y[i] - 1; grown(a) && grid[a + side(k)] < 0 && cells.at(x[i] + SX[k], u, z[i] + SZ[k]).natural(); a -= dy, u--) deep++;
        double bears = across(i, deep);
        if (deep > 1) {
            for (int a = cell[i] + dy, u = y[i] + 1; grown(a - dy) && grid[a + side(k)] < 0 && cells.at(x[i] + SX[k], u, z[i] + SZ[k]).natural(); a += dy, u++) bears += across(grid[a], deep);
            for (int a = cell[i] - dy, u = y[i] - 1; grown(a) && grid[a + side(k)] < 0 && cells.at(x[i] + SX[k], u, z[i] + SZ[k]).natural(); a -= dy, u--) bears += across(grid[a], deep);
        }
        return (int) Math.min(50 * WHOLE, Math.round(WHOLE * Math.sqrt(load[i] / Math.max(.01, bears * deep)) / REACH));
    }

    /** What the land beside it bears of it, by the joint of wall and soil. */
    private long leans(int i, long own) { long b = 0; for (int k = 0; k < 4; k++) if ((beside[i] >> k & 1) != 0) b += joint(i, k, own); return b; }
    private long joint(int i, int k, long own) { Stuff s = cells.at(x[i] + SX[k], y[i], z[i] + SZ[k]); return 100 * Math.min(own, Math.max(1, Math.round(s.thickness() * 100)) * Math.round(5000 * s.hold().crush() / 30)); }

    /** What a block bears pulled across a cut so many rows deep. */
    private double across(int i, int deep) {
        Stuff s = stuff[i];
        return s.hold().pull() * (s.natural() ? 1 : s.turn() == 0 ? BRITTLE : deep > 1 && s.thickness() < .1 && s.cut() == Cut.POOR ? NAILS : 1);
    }

    private boolean body(int c) { return grid[c] >= 0 && !loose[grid[c]]; }

    /** This block and the one on it are one piece of a wall, and not a wall on its ground. */
    private boolean grown(int c) { return c >= 0 && plate(grid[c]) && plate(grid[c + dy]) && !rests[grid[c + dy]]; }

    /**
     * What stands on land is held by it with what a footing weighs, or what its own joint bears if that is less: 6 kN a metre, a strip of concrete 0.4 by 0.6 m under each wall (est.; anything from 4 to 9 gives the same ruins of a cottage). In cm of stuff times kPa.
     * For a house of boards it is as much as its weight, for one of stone nothing beside it. The same whether the land was listed or not.
     */
    private static final long FOOTING = 600;

    /** What stands at a place of the grid and was not listed. */
    boolean outside(int c, int gx, int gy, int gz) { return cells.at(gx + x0, gy + y0, gz + z0).solid(); }

    private boolean plate(int i) { return i >= 0 && !slight[i]; }

    /** What hangs in the air as it was found is held by its soil and rock, or else by every block of it. */
    private void flood(int[] q, int s) {
        int t = 1;
        boolean ground = false, soil = false;
        q[0] = s;
        hung[s] = -1;
        for (int k = 0; k < t; k++) {
            int i = q[k];
            ground |= based[i] || held[i] || beside[i] != 0;
            soil |= stuff[i].natural();
            for (int o = 0; o < 18; o++) {
                int j = o < 4 ? grid[cell[i] + side(o)] : o < 6 ? grid[cell[i] + (o == 4 ? dy : -dy)] : (edges[i] >> o - 6 & 1) != 0 ? grid[cell[i] + edge(o - 6)] : -1;
                if (j >= 0 && hung[j] == 0) {
                    hung[j] = -1;
                    q[t++] = j;
                }
            }
        }
        if (ground) return;
        floats++;
        for (int k = 0; k < t; k++) {
            hung[q[k]] = floats;
            anchor[q[k]] = !soil || stuff[q[k]].natural();
        }
    }

    private int[] order;

    /** Blocks by height, and where each height begins. */
    private int[] levels() {
        int[] f = new int[h + 1];
        for (int i = 0; i < n; i++) f[y[i] - y0 + 1]++;
        for (int k = 0; k < h; k++) f[k + 1] += f[k];
        order = new int[n];
        int[] to = f.clone();
        for (int i = 0; i < n; i++) order[to[y[i] - y0]++] = i;
        return f;
    }

    // ---- reach ----

    /** Buckets by length of the way; no step is longer. */
    private static final int ROUND = 4096;
    private final int[] head = new int[ROUND];
    private int[] link = new int[1024], who = new int[1024], len = new int[1024];
    private int entries;
    private boolean[] floating;

    /**
     * How far each block is from what goes down to the ground. {@code from} 4: any way; 0 to 3: by steps that go on to that side, straight or aslant, and one across it for each that goes straight on, so that only what
     * lies in that quarter counts.
     */
    private int[] ways(int from) {
        if (known != null && known[from] != null) return again(from, here == goes && latest[from] != null ? latest[from] : known[from]);
        boolean all = from == 4;
        // for the quarters twice: for who may still step across, and for who has
        int[] way = new int[all ? n : 2 * n];
        Arrays.fill(way, FAR);
        Arrays.fill(head, -1);
        entries = 0;
        if (floats > 0 && all || floating == null) floating = afloat();
        // no way goes through the land: all of it is where a way begins
        boolean[] land = ground == null ? null : land();
        for (int i = 0; i < n; i++) if (here[i] && (based[i] || held[i] || floating[i] || placed[i] || land != null && land[i])) put(way, all ? i : n + i, 0);
        int no = all ? 0 : SX[from], nz = all ? 0 : SZ[from];
        for (int i = 0; i < n; i++) if (here[i] && beside[i] != 0) for (int k = 0; k < 4; k++) if ((beside[i] >> k & 1) != 0 && (all || SX[k] * no + SZ[k] * nz < 0)) { int l = step(i, k); if (l < way[i]) put(way, i, l); }
        Paths p = paths[from] == null ? paths[from] = new Paths(from) : paths[from];
        int[] begin = p.begin, to = p.to, costs = p.cost, by = p.by, or = p.or;
        byte[] how = p.how;
        // as it was found: who has its way from whom, and in what order
        Known was = writes ? new Known(way.length) : null;
        int empty = 0;
        for (int at = 0; empty < ROUND; at++) {
            int b = at & ROUND - 1;
            if (head[b] < 0) {
                empty++;
                continue;
            }
            empty = 0;
            while (head[b] >= 0) {
                int e = head[b], label = who[e], i = label >= n ? label - n : label, across = label - i, l = len[e];
                head[b] = link[e];
                if (l != way[label]) continue;
                if (was != null) was.comes(label);
                boolean inland = land != null && land[i];
                for (int k = begin[i], end = begin[i + 1]; k < end; k++) {
                    int h = how[k], j = to[k];
                    if (!here[j] || across > 0 && (h & STRAIGHT) != 0) continue;
                    if (h > STRAIGHT && ((h & BESIDE) != 0 && !(by[k] >= 0 && here[by[k]] || or[k] >= 0 && here[or[k]]) || (h & SOIL) != 0 && inland && land[j])) continue;
                    int q = (h & 3) == 0 ? j : (h & 3) == 1 ? j + n : j + across, m = l + costs[k];
                    if (m < way[q]) { put(way, q, m); if (was != null) { was.by[q] = label; was.step[q] = k; } }
                }
            }
        }
        if (was != null) { was.way = way.clone(); was.sorts(); known[from] = was; }
        return nearer(way, all);
    }
    private int[] nearer(int[] way, boolean all) {
        if (all) return way;
        for (int i = 0; i < n; i++) way[i] = Math.min(way[i], way[i + n]);
        return Arrays.copyOf(way, n);
    }

    /** The ways of a building as it was found, each with the one before it. Null where land is listed or things float: there what holds can change with what goes. */
    private static final class Known {
        int[] by, step, order;
        int many;
        int[] way;
        Known(int n) { by = new int[n]; step = new int[n]; order = new int[n]; Arrays.fill(by, -1); }
        Known() {}
        void comes(int q) { if (many == order.length) order = Arrays.copyOf(order, 2 * many); order[many++] = q; }
        /** Every one once and by its way, whoever has it from another after that one. A step longer than the buckets go round is looked at too early, and who was reached by it comes again. */
        void sorts() {
            int[] last = new int[by.length];
            boolean even = true;
            for (int a = 0; a < many; a++) { even &= last[order[a]] == 0 && (a == 0 || way[order[a]] >= way[order[a - 1]]); last[order[a]] = a + 1; }
            if (even) return;
            long[] l = new long[many];
            int m = 0;
            for (int a = 0; a < many; a++) if (last[order[a]] == a + 1) l[m++] = (long) way[order[a]] << 32 | a;
            Arrays.sort(l, 0, m);
            int[] to = new int[by.length];
            for (int a = 0; a < m; a++) to[a] = order[(int) l[a]];
            order = to; many = m;
        }
    }
    /** The same as last asked, while only more has gone since ({@link #goes}: of whom). */
    private final Known[] latest = new Known[5];
    private boolean[] goes;
    private Known[] known;
    private boolean writes;
    /** The same numbers as from the beginning: what goes only makes ways longer, so whoever's own way stands as it was found has it still, and only the others are asked, from those round them. */
    private int[] again(int from, Known was) {
        boolean all = from == 4;
        Paths p = paths[from];
        int[] begin = p.begin, to = p.to, costs = p.cost, by = p.by, or = p.or;
        byte[] how = p.how;
        int[] way = new int[was.by.length], lost = new int[way.length];
        int many = 0, gone = 0;
        Arrays.fill(way, FAR);
        for (int a = 0; a < was.many; a++) {
            int q = was.order[a], i = q >= n ? q - n : q, b = was.by[q];
            if (!here[i]) { gone++; continue; }
            if (b >= 0) {
                int k = was.step[q];
                if (way[b] >= FAR || (how[k] & BESIDE) != 0 && !(by[k] >= 0 && here[by[k]] || or[k] >= 0 && here[or[k]])) { lost[many++] = q; continue; }
            }
            way[q] = was.way[q];
        }
        if (here != goes) { goes = here; Arrays.fill(latest, null); }
        if (many == 0 && gone == 0) { latest[from] = was; return nearer(way, all); }
        Known is = latest[from] = new Known();
        is.by = was.by.clone(); is.step = was.step.clone(); is.order = new int[way.length]; is.way = way;
        if (many == 0) {
            for (int a = 0; a < was.many; a++) { int q = was.order[a]; if (way[q] < FAR) is.comes(q); }
            return nearer(way.clone(), all);
        }
        for (int a = 0; a < many; a++) is.by[lost[a]] = -1;
        int kept = 0;
        boolean[] near = new boolean[way.length], lostNow = new boolean[way.length];
        for (int a = 0; a < many; a++) lostNow[lost[a]] = true;
        int no = all ? 0 : SX[from], nz = all ? 0 : SZ[from];
        Arrays.fill(head, -1);
        entries = 0;
        int taken = 0, next = 0;
        int[][] back = p.back();
        for (int a = 0; a < many; a++) {
            int q = lost[a], j = q >= n ? q - n : q;
            for (int k = back[0][j]; k < back[0][j + 1]; k++) { int i = back[1][k]; near[i] = true; if (!all) near[i + n] = true; }
        }
        // those beside land have that way left, all in one window of the buckets
        for (int a = 0; a < many; a++) { int i = lost[a]; if (i < n && beside[i] != 0) for (int k = 0; k < 4; k++) if ((beside[i] >> k & 1) != 0 && (all || SX[k] * no + SZ[k] * nz < 0)) { int l = step(i, k); if (l < way[i]) put(way, i, l); } }
        for (int at = 0; ; at++) {
            while (next < was.many && !seeds(was.order[next], near, lostNow, way)) next++;
            if (taken == entries) { if (next == was.many) break; at = was.way[was.order[next]]; }
            for (; next < was.many && was.way[was.order[next]] <= at; next++) { int q = was.order[next]; if (seeds(q, near, lostNow, way)) put(way, q, way[q]); }
            int b = at & ROUND - 1;
            while (head[b] >= 0) {
                int e = head[b], label = who[e], i = label >= n ? label - n : label, across = label - i, l = len[e];
                head[b] = link[e];
                taken++;
                if (l != way[label]) continue;
                // in the order they are come to: those that kept their way, and among them the others
                if (lostNow[label]) {
                    for (; kept < was.many && was.way[was.order[kept]] <= l; kept++) { int q = was.order[kept]; if (way[q] < FAR && !lostNow[q]) is.comes(q); }
                    is.comes(label);
                }
                for (int k = begin[i], end = begin[i + 1]; k < end; k++) {
                    int h = how[k], j = to[k];
                    if (!here[j] || across > 0 && (h & STRAIGHT) != 0) continue;
                    if ((h & BESIDE) != 0 && !(by[k] >= 0 && here[by[k]] || or[k] >= 0 && here[or[k]])) continue;
                    int q = (h & 3) == 0 ? j : (h & 3) == 1 ? j + n : j + across, m = l + costs[k];
                    if (m < way[q]) { put(way, q, m); is.by[q] = label; is.step[q] = k; }
                }
            }
        }
        for (; kept < was.many; kept++) { int q = was.order[kept]; if (way[q] < FAR && !lostNow[q]) is.comes(q); }
        is.sorts();
        return nearer(way.clone(), all);
    }

    /** Who stands round a lost one and has its own way still. */
    private static boolean seeds(int q, boolean[] near, boolean[] lost, int[] way) { return near[q] && !lost[q] && way[q] < FAR; }

    /** Of a step: where it leads, to who may still step across (0), to who has (1), or as it was (2); only for who may still; only beside a block that is there; not from land to land. */
    private static final int STRAIGHT = 4, BESIDE = 8, SOIL = 16;
    /**
     * All the steps from each block as the building was found, for one of the five ways of {@link #ways}: written down once, for only who is still there changes, and shared by all copies.
     */
    private final class Paths {
        final int[] begin = new int[n + 1];
        int[] to = new int[12 * n + 16], cost = new int[12 * n + 16], by = new int[12 * n + 16], or = new int[12 * n + 16];
        byte[] how = new byte[12 * n + 16];
        private int many;
        Paths(int from) {
            boolean all = from == 4;
            int no = all ? 0 : SX[from], nz = all ? 0 : SZ[from];
            for (int i = 0; i < n; i++) {
                begin[i] = many;
                int c = cell[i];
                // a pane or a crown passes on, dearly, what nothing else holds
                int toll = slight[i] && !crown[i] ? WHOLE : 0, same = loose[i] ? 0 : toll;
                for (int s = -1; s <= 1; s += 2) { int j = grid[c + s * dy]; if (j >= 0) goes(i, j, loose[j] ? same + 300 : toll, 2, -1, -1); }
                for (int k = 0; k < 4; k++) {
                    int on = SX[k] * no + SZ[k] * nz, j = grid[c + side(k)];
                    if (!all && on < 0 || j < 0) continue;
                    goes(i, j, (loose[j] ? same : toll) + Stand.this.cost[18 * i + k], (all || on > 0 && !(earth != null && earth[i] && earth[j]) ? 0 : 1) | (!all && on == 0 ? STRAIGHT : 0) | SOIL, -1, -1);
                }
                if (slight[i]) continue;
                for (int k = 0; k < 4; k++) {
                    int ex = EX[k], ez = EZ[k], j = grid[c + ex + ez * dz];
                    if (!all && ex * no + ez * nz < 0 || j < 0 || slight[j]) continue;
                    int p = grid[c + ex], q = grid[c + ez * dz], l = (int) Math.round(Stand.this.cost[18 * i + 6 + k] * 1.4142);
                    if (p >= 0 && slight[p]) p = -1;
                    if (q >= 0 && slight[q]) q = -1;
                    if ((edges[i] >> k & 1) != 0) goes(i, j, l, 2, -1, -1); else if (p >= 0 || q >= 0) goes(i, j, l, 2 | BESIDE, p, q);
                }
                for (int k = 4; k < 12 && edges[i] != 0; k++) {
                    if ((edges[i] >> k & 1) == 0) continue;
                    int on = EX[k] * no + EZ[k] * nz, j = grid[c + edge(k)];
                    if (!all && on < 0 || j < 0) continue;
                    goes(i, j, Stand.this.cost[18 * i + 6 + k], (all || on > 0 ? 0 : 1) | (!all && on == 0 ? STRAIGHT : 0), -1, -1);
                }
            }
            begin[n] = many;
        }
        private int[][] back;
        /** Who has a step to each block. */
        int[][] back() {
            if (back != null) return back;
            int[] first = new int[n + 2], of = new int[many];
            for (int k = 0; k < many; k++) first[to[k] + 2]++;
            for (int j = 2; j < n + 2; j++) first[j] += first[j - 1];
            for (int i = 0; i < n; i++) for (int k = begin[i]; k < begin[i + 1]; k++) of[first[to[k] + 1]++] = i;
            return back = new int[][]{first, of};
        }
        private void goes(int i, int j, int l, int kind, int p, int q) {
            // leaves hold no wall, but a lamp; a fence holds another, and dearly what nothing else does
            if (crown[i] && !crown[j] && !loose[j]) return;
            if (many == to.length) { int m = 2 * many; to = Arrays.copyOf(to, m); cost = Arrays.copyOf(cost, m); by = Arrays.copyOf(by, m); or = Arrays.copyOf(or, m); how = Arrays.copyOf(how, m); }
            to[many] = j; cost[many] = l; by[many] = p; or[many] = q; how[many++] = (byte) kind;
        }
    }
    private Paths[] paths = new Paths[5];

    private void put(int[] way, int i, int l) {
        way[i] = l;
        if (entries == link.length) {
            link = Arrays.copyOf(link, 2 * entries);
            who = Arrays.copyOf(who, 2 * entries);
            len = Arrays.copyOf(len, 2 * entries);
        }
        who[entries] = i;
        len[entries] = l;
        link[entries] = head[l & ROUND - 1];
        head[l & ROUND - 1] = entries++;
    }

    /** Of each thing that hung in the air as found every part hangs on that still has a tenth of it, for nobody knows what held it, and in any case the largest one. So no single block decides between two halves. */
    private int[] whole;
    private boolean[] afloat() {
        boolean[] is = new boolean[n];
        if (floats == 0) return is;
        int[] most = new int[floats + 1], part = new int[n], size = new int[n + 1], q = new int[n];
        if (whole == null) { whole = new int[floats + 1]; for (int i = 0; i < n; i++) if (anchor[i]) whole[hung[i]]++; }
        int parts = 0;
        for (int s = 0; s < n; s++) if (here[s] && hung[s] > 0 && anchor[s] && part[s] == 0) {
            int t = 1;
            part[s] = ++parts;
            q[0] = s;
            for (int k = 0; k < t; k++) for (int o = 0; o < 6; o++) {
                int j = there(cell[q[k]] + (o < 4 ? side(o) : o == 4 ? dy : -dy));
                if (j >= 0 && anchor[j] && part[j] == 0) {
                    part[j] = parts;
                    q[t++] = j;
                }
            }
            size[parts] = t;
            most[hung[s]] = Math.max(most[hung[s]], t);
        }
        for (int i = 0; i < n; i++) is[i] = part[i] > 0 && (size[part[i]] == most[hung[i]] || 10 * size[part[i]] >= whole[hung[i]]);
        return is;
    }

    /**
     * Held from two opposite sides, near enough: a beam on two holds bears in its middle what one that sticks out half as far bears at its hold (qL²/8 = q(L/2)²/2), so the two ways together may be two reaches, or
     * what they were and a little. Both ways count the block they meet at, so a span would be asked as if it were a block longer: one step into it is taken off.
     */
    private boolean spans(int[][] ways, int i) {
        long was = Math.min((long) stood[0][i] + stood[1][i], (long) stood[2][i] + stood[3][i]), now = Math.min((long) ways[0][i] + ways[1][i], (long) ways[2][i] + ways[3][i]);
        return now < FAR && (Math.min((long) ways[0][i] + ways[1][i] - into(i, 0), (long) ways[2][i] + ways[3][i] - into(i, 2)) <= 2 * WHOLE || now <= (was < FAR ? was * WORSE + MORE : 0));
    }

    /** What a step into it costs from beside it, along x (0) or z (2): the mean of both sides, and nothing where one of them is not there. */
    private int into(int i, int k) {
        int a = there(cell[i] + side(k)), b = there(cell[i] + side(k + 1));
        return a < 0 || b < 0 ? 0 : (cost[18 * a + k + 1] + cost[18 * b + k]) / 2;
    }

    /** Takes what reaches too far. How many. */
    private int sag() {
        int[][] now = new int[5][];
        for (int k = 4; k >= 0; k--) now[k] = ways(k);
        int c = 0;
        int[] go = new int[n];
        for (int i = 0; i < n; i++) if (here[i]) {
            int way = now[4][i], was = stood[4][i];
            // a span is asked by both its ways together and by neither alone
            double may = !spanned[i] ? Math.max(WHOLE, was * WORSE + MORE) : spans(now, i) ? FAR : SUDDEN;
            if (way >= FAR || way > may) go[c++] = i;
        }
        return take(go, c);
    }

    /** For the trial of {@link Order}: takes only some of what must go, by chance. */
    java.util.Random chance;

    private int take(int[] go, int c) {
        int sure = chance == null ? 0 : chance.nextInt(Math.max(1, c));
        for (int k = 0; k < c; k++) if (chance == null || k == sure || chance.nextInt(4) == 0) fall(go[k]);
        return c;
    }

    private void fall(int i) {
        here[i] = false;
        fell[i] = true;
    }

    // ---- rubble ----

    /** The building as built without what was under a floor and is gone: the wall is no part of the floor's thickness any more. */
    final Cells hollow = new Cells() {
        @Override
        public Stuff at(int px, int py, int pz) {
            int i = Stand.this.at(px, py, pz);
            return i >= 0 && !here[i] ? Stuff.AIR : cells.at(px, py, pz);
        }
    };

    /** Floors what fell has broken. How many. */
    private int rubble() {
        int c = 0;
        int[] go = new int[n];
        for (int cz = 1; cz < d - 1; cz++) for (int cx = 1; cx < w - 1; cx++) {
            int base = cx + w * cz, top = -1;
            for (int l = h - 2; l > 0; l--) {
                int i = grid[base + l * dy];
                if (i < 0) continue;
                if (!here[i]) {
                    if (top < 0 && fell[i]) top = l;
                    continue;
                }
                // only a floor with room under it is broken from above; what stands on something bears it
                if (top >= 0 && !based[i] && !held[i] && there(base + (l - 1) * dy) < 0) {
                    double push = 0, mass = 0;
                    for (int k = l + 1; k <= top; k++) {
                        int j = grid[base + k * dy];
                        if (j < 0 || here[j] || !fell[j]) continue;
                        push += kg[j] * Math.sqrt(2 * G * Math.max(0, k - l - 1));
                        mass += kg[j];
                    }
                    push *= Math.sqrt(kg[i] / (kg[i] + mass));
                    if (push > 0 && Break.breaks(Break.press(grid[base + (l - 1) * dy] < 0 ? cells : hollow, x[i], y[i], z[i], 1e9, push, 3))) go[c++] = i;
                }
                top = -1;
            }
        }
        return take(go, c);
    }

    // ---- joints ----

    /** How many times its material a block's faces have been seen to bear, and {@link #MARGIN} times over. */
    private final double[] spare;
    private static final int[] BACK = new int[18];
    static {
        for (int o = 0; o < 6; o++) BACK[o] = o ^ 1;
        for (int k = 0; k < 12; k++) for (int q = 0; q < 12; q++) if (EX[q] == -EX[k] && EY[q] == -EY[k] && EZ[q] == -EZ[k]) BACK[6 + k] = 6 + q;
    }
    private int over(int o) { return o < 4 ? side(o) : o == 4 ? dy : o == 5 ? -dy : edge(o - 6); }

    /**
     * Every block's weight goes to the ground, to the rock or to what holds a floating thing, from face to face, through none more than it bears: pressed from above, pulled from below by what hangs, shorn at the sides and along
     * edges by a tenth of what the weaker one bears pressed (est.). Whether that can be done for all is a flow in a net (Ford and Fulkerson 1956): where it cannot, there is one smallest part that bears least against its weight,
     * the same whoever looks and in whatever order, and that part falls. A strong hold far off helps only as much as the way to it bears. Whole numbers throughout (a hundredth of a newton).
     *
     * @return the blocks whose weight does not get down, and those that share their fate; null: none
     */
    private boolean[] stuck(double times) {
        if (joints == null) joints = new Joints();
        return new Flow(times).stuck();
    }

    /** What each joint and each foot may bear, with the {@link #spare} it has been proven to have: written down once, for only what is still there changes, and shared by all copies. */
    private final class Joints {
        final int[] to = new int[18 * n];
        final long[] cap = new long[18 * n], out = new long[n];
        Joints() {
            Arrays.fill(to, -1);
            for (int i = 0; i < n; i++) {
                out[i] = foot(i);
                for (int o = 0; o < 18; o++) {
                    int j = grid[cell[i] + over(o)];
                    if (j < 0 || o > 5 && (edges[i] >> o - 6 & 1) == 0 && (edges[j] >> BACK[o] - 6 & 1) == 0) continue;
                    to[18 * i + o] = j;
                    cap[18 * i + o] = bears(i, o, j);
                }
            }
        }
        private long foot(int i) { long own = (long) cm[i] * crush[i]; return Math.round(((based[i] ? 1000 * own : 0) + (held[i] ? 100 * own : 0) + leans(i, own)) * spare[i]); }
        private long bears(int i, int o, int j) {
            // on a torch or a pane nothing stands that is not one itself: it is a joint like others, by what it bears
            long own = (long) cm[i] * crush[i], face = Math.min(own, (long) cm[j] * crush[j]), pulls = Math.min((long) cm[i] * pull[i], (long) cm[j] * pull[j]);
            if (o == 5 && rests[i]) face = own;
            if (o == 4 && rests[j]) pulls = 0;
            return Math.round((o == 5 ? 1000 * face : o == 4 ? 1000 * pulls : 100 * face) * Math.min(spare[i], spare[j]));
        }
    }
    private Joints joints;

    /** One such flow, as far as it has come: where joints are then found to bear more it goes on from there, and its smallest part is the same as if it had been begun anew. */
    private final class Flow {
        private final long[] cap = joints.cap.clone(), out = new long[n], more = new long[n];

        Flow(double times) {
            for (int i = 0; i < n; i++) if (here[i]) { more[i] = Math.round(kg[i] * 981L * times); out[i] = firm(i) ? Long.MAX_VALUE / 4 : joints.out[i]; }
            // straight down first: that is where nearly all of it goes
            for (int q = n - 1; q >= 0; q--) {
                int i = order[q];
                if (!here[i]) continue;
                long g = Math.min(more[i], out[i]);
                out[i] -= g;
                more[i] -= g;
                int j = joints.to[18 * i + 5];
                if (j < 0 || !here[j]) continue;
                g = Math.min(more[i], cap[18 * i + 5]);
                cap[18 * i + 5] -= g;
                cap[18 * j + 4] += g;
                more[i] -= g;
                more[j] += g;
            }
        }
        private boolean firm(int i) { return placed[i] || floating != null && floating[i]; }

        /** The joints are written down anew with what they have been found to bear, and what they bear more is there for the flow. */
        void raise() {
            for (int i = 0; i < n; i++) {
                long f = joints.foot(i);
                if (firm(i)) out[i] = Long.MAX_VALUE / 4; else out[i] += f - joints.out[i];
                joints.out[i] = f;
                for (int o = 0; o < 18; o++) { int k = 18 * i + o, j = joints.to[k]; if (j < 0) continue; long c = joints.bears(i, o, j); cap[k] += c - joints.cap[k]; joints.cap[k] = c; }
            }
        }
        boolean[] stuck() { return rest(cap, joints.to, more, out); }
    }

    /** The greatest flow from {@code more} to {@code out}, by the shortest ways there are left (Dinic 1970). What cannot get there, with all it is stuck with; null: nothing. */
    private boolean[] rest(long[] cap, int[] to, long[] more, long[] out) {
        int[] far = new int[n], q = new int[n], at = new int[n], path = new int[n + 1];
        while (true) {
            int t = 0, wait = 0;
            for (int i = 0; i < n; i++) { far[i] = -1; if (!here[i]) continue; if (more[i] > 0) wait++; if (out[i] > 0) { far[i] = 0; q[t++] = i; } }
            int all = wait;
            // no farther than to the last that waits
            for (int k = 0; k < t && wait > 0; k++) {
                int i = q[k];
                if (more[i] > 0) wait--;
                for (int o = 0; o < 18; o++) { int j = to[18 * i + o]; if (j >= 0 && far[j] < 0 && here[j] && cap[18 * j + BACK[o]] > 0) { far[j] = far[i] + 1; q[t++] = j; } }
            }
            if (wait == all) break;
            Arrays.fill(at, 0);
            for (int s = 0; s < n; s++) while (here[s] && more[s] > 0 && far[s] >= 0) {
                int deep = 0, i = s;
                while (far[i] > 0 || out[i] == 0) {
                    boolean on = false;
                    for (; at[i] < 18 && !on; ) { int o = at[i], j = to[18 * i + o]; if (j >= 0 && far[j] == far[i] - 1 && far[i] > 0 && cap[18 * i + o] > 0) { path[deep++] = 18 * i + o; i = j; on = true; } else at[i]++; }
                    if (on) continue;
                    far[i] = -1;
                    if (deep == 0) break;
                    i = path[--deep] / 18;
                    at[i]++;
                }
                if (far[s] < 0) break;
                long g = Math.min(more[s], out[i]);
                for (int k = 0; k < deep; k++) g = Math.min(g, cap[path[k]]);
                more[s] -= g;
                out[i] -= g;
                for (int k = 0; k < deep; k++) { int e = path[k]; cap[e] -= g; cap[18 * to[e] + BACK[e % 18]] += g; }
            }
        }
        boolean[] in = new boolean[n];
        int t = 0;
        for (int i = 0; i < n; i++) if (here[i] && more[i] > 0) { in[i] = true; q[t++] = i; }
        if (t == 0) return null;
        for (int k = 0; k < t; k++) for (int o = 0; o < 18; o++) { int j = to[18 * q[k] + o]; if (j >= 0 && !in[j] && here[j] && cap[18 * q[k] + o] > 0) { in[j] = true; q[t++] = j; } }
        return in;
    }

    /** As found held by its place alone ({@link #prove}). */
    private final boolean[] placed;

    /** What stands is seen to stand: where its weight, {@link #MARGIN} times over, finds no way, the faces out of that part bear what it takes. */
    private void prove() {
        if (floats > 0) floating = afloat();
        joints = new Joints();
        Flow flow = new Flow(MARGIN);
        for (int round = 0; ; round++) {
            boolean[] in = flow.stuck();
            if (in == null) return;
            // by part, for two that are stuck apart have nothing to do with each other
            boolean[] seen = new boolean[n];
            double[] now = spare.clone();
            int[] q = new int[n];
            for (int s = 0; s < n; s++) if (in[s] && !seen[s]) {
                int t = 1;
                double load = 0, bears = 0;
                q[0] = s;
                seen[s] = true;
                for (int k = 0; k < t; k++) {
                    int i = q[k];
                    load += kg[i] * 981. * MARGIN;
                    long own = (long) cm[i] * crush[i];
                    bears += Math.rint(((based[i] ? 1000 * own : 0) + (held[i] ? 100 * own : 0) + leans(i, own)) * spare[i]);
                    for (int o = 0; o < 18; o++) {
                        int j = there(cell[i] + over(o));
                        if (j < 0 || o > 5 && (edges[i] >> o - 6 & 1) == 0 && (edges[j] >> BACK[o] - 6 & 1) == 0) continue;
                        if (in[j]) { if (!seen[j]) { seen[j] = true; q[t++] = j; } continue; }
                        long face = Math.min(own, (long) cm[j] * crush[j]), pulls = Math.min((long) cm[i] * pull[i], (long) cm[j] * pull[j]);
                        if (o == 5 && rests[i]) face = own;
                        if (o == 4 && rests[j]) pulls = 0;
                        bears += Math.rint((o == 5 ? 1000 * face : o == 4 ? 1000 * pulls : 100 * face) * Math.min(spare[i], spare[j]));
                    }
                }
                // no face of it bears anything, so no reserve makes it bear: soil under a floor with air round it. Its place holds it as it was found, as what hangs in the air
                if (bears < 1) { for (int k = 0; k < t; k++) placed[q[k]] = true; known = null; continue; }
                double more = Math.min(1e6, Math.max(1.02, 1.001 * load / Math.max(1, bears)));
                for (int k = 0; k < t; k++) {
                    int i = q[k];
                    // a long thin thing would need a round for each of its joints: after sixty the whole part is raised
                    boolean rim = round > 60 || based[i] || held[i] || beside[i] != 0;
                    for (int o = 0; o < 18; o++) { int j = there(cell[i] + over(o)); if (j >= 0 && !in[j] && (o < 6 || (edges[i] >> o - 6 & 1) != 0 || (edges[j] >> BACK[o] - 6 & 1) != 0)) { rim = true; now[j] = Math.max(now[j], spare[j] * more); } }
                    if (rim) now[i] = Math.max(now[i], spare[i] * more);
                }
            }
            System.arraycopy(now, 0, spare, 0, n);
            flow.raise();
        }
    }

    /** Takes what its joints do not bring down. How many. */
    private int joints() {
        if (floats > 0) floating = afloat();
        boolean[] in = stuck(1);
        if (in == null) return 0;
        int c = 0;
        for (int i = 0; i < n; i++) if (in[i]) { fall(i); c++; }
        return c;
    }

    /**
     * Which of the listed blocks are the land itself: soil and rock in columns down to ground that is not listed, in layers three wide or more, or it is a pillar or a wall of stone. Land moves with the ground and is no foot to be asked;
     * once it is dug under it is none any more. What is not listed is land all the same: where the list ends is no part of the answer.
     */
    private boolean[] land() {
        boolean[] is = new boolean[n], core = new boolean[n];
        for (int l = 1; l < h - 1; l++) {
            int from = first[l], to = first[l + 1];
            boolean any = false;
            for (int q = from; q < to; q++) { int i = order[q]; is[i] = here[i] && stuff[i].natural() && (based[i] || there(cell[i] - dy) >= 0 && is[grid[cell[i] - dy]]); any |= is[i]; }
            if (!any) break;
            for (int q = from; q < to; q++) { int i = order[q]; boolean all = is[i]; for (int a = -1; a <= 1 && all; a++) for (int b = -1; b <= 1 && all; b++) { int j = grid[cell[i] + a + b * dz]; all = j >= 0 ? here[j] && is[j] : cells.at(x[i] + a, y[i], z[i] + b).natural(); } core[i] = all; }
            for (int q = from; q < to; q++) { int i = order[q]; if (!is[i]) continue; boolean by = false; for (int a = -1; a <= 1 && !by; a++) for (int b = -1; b <= 1 && !by; b++) { int j = grid[cell[i] + a + b * dz]; by = j >= 0 ? here[j] && core[j] : cells.at(x[i] + a, y[i], z[i] + b).natural(); } is[i] = by; }
        }
        return is;
    }

    // ---- posts ----

    /** What each block had to pass on as the building was found, kg. */
    private long[] bore;

    /**
     * What goes down through each block, kg: every block's weight goes the nearest way to what bears it, as the reach has it, shared alike where several ways are as near. What stands together in a column with one way is one thing: it gives to the
     * ground under it, or to all the sides its way comes from. Whole kilograms; what does not share evenly is left out, a few grams in the ton, the same turned.
     */
    private long[] loads() {
        int[] way = ways(4);
        boolean[] land = land();
        long[] through = new long[n];
        // columns of one way: their lowest block speaks for them
        int[] low = new int[n];
        for (int q = 0; q < n; q++) { int i = order[q]; if (!here[i]) continue; int j = there(cell[i] - dy); low[i] = j >= 0 && way[j] == way[i] && !land[j] ? low[j] : i; }
        long[] sum = new long[n];
        for (int i = 0; i < n; i++) if (here[i] && !land[i]) sum[low[i]] += kg[i];
        long[] by = new long[n];
        int many = 0;
        for (int i = 0; i < n; i++) if (here[i] && !land[i] && low[i] == i && way[i] < FAR) by[many++] = (long) (FAR - way[i]) << 32 | i;
        // the farthest first: what it gives is there before the nearer one gives on
        Arrays.sort(by, 0, many);
        int[] from = new int[18 * 64];
        long[] come = new long[n];
        for (int k = 0; k < many; k++) {
            int i = (int) by[k], c = 0;
            if (way[i] > 0) for (int u = i; u >= 0 && low[u] == i; u = there(cell[u] + dy)) {
                for (int o = 0; o < 18 && c < from.length; o++) {
                    if (o == 4 || o == 5) continue;
                    int j = there(cell[u] + over(o));
                    if (j < 0 || loose[j] || way[j] >= way[u]) continue;
                    int step = o < 4 ? cost[18 * j + BACK[o]] : o < 10 ? (int) Math.round(cost[18 * j + BACK[o]] * 1.4142) : cost[18 * j + BACK[o]];
                    if (way[j] + step == way[u]) from[c++] = j;
                }
                if (there(cell[u] + dy) < 0) break;
            }
            long g = c == 0 ? 0 : sum[i] / c;
            for (int q = 0; q < c; q++) { sum[low[from[q]]] += g; come[from[q]] += g; }
        }
        // down through each column: what stands on a block and what has come to it from the sides
        for (int q = n - 1; q >= 0; q--) {
            int i = order[q];
            if (!here[i] || land[i]) continue;
            through[i] += kg[i] + come[i];
            int j = there(cell[i] - dy);
            if (j >= 0 && low[j] == low[i]) through[j] += through[i];
        }
        return through;
    }

    /** Lone posts that get more than they bear, tall as they are; what has come anew comes at once and counts twice, as in the reach. How many. */
    private int posts() {
        long[] now = loads();
        int c = 0;
        int[] go = new int[n];
        for (int i = 0; i < n; i++) if (here[i] && !slight[i] && !earth[i] && post(cell[i]) != 0 && now[i] > MARGIN * bore[i]) {
            double load = now[i] * G * (now[i] > WORSE * bore[i] ? 2 : 1);
            if (load > cm[i] * 10. * crush[i] * slender(i)) go[c++] = i;
        }
        return take(go, c);
    }

    // ---- foot ----

    private int[] up;

    private int find(int i) {
        while (up[i] != i) i = up[i] = up[up[i]];
        return i;
    }

    /** What pushes each block from the side, N along x or z, and for a blow N·s: signed. */
    static final class Push {
        final boolean alongX;
        final long[] force, blow;
        /** What the same cause lifts each block with, in the same units; null: nothing. */
        long[] lift;
        /** One swing's length, s, and how many there are; 0: it stays. */
        double swing, swings;

        Push(int n, boolean alongX, boolean isBlow) {
            this.alongX = alongX;
            force = new long[n];
            blow = isBlow ? new long[n] : null;
        }
    }

    /**
     * Goes down through the heights and asks of all that hangs together from there up whether its foot bears it. {@code note}: writes down how it stands, as found. Else finds what stands on those that do not.
     *
     * @param usual how each foot bears the usual wind, for one that stood in it by more than its material says
     */
    private int foot(boolean note, Push push, float[] usual, double scale, boolean noteUsual) {
        up = new int[n];
        long[] m = new long[n], mx = new long[n], mz = new long[n], f = push == null ? null : new long[n], fy = push == null ? null : new long[n], b = push == null || push.blow == null ? null : new long[n];
        long[] v = push == null || push.lift == null ? null : new long[n], vx = v == null ? null : new long[n], vz = v == null ? null : new long[n];
        boolean[] firm = new boolean[n];
        long[] a = new long[n], ax = new long[n], az = new long[n], axx = new long[n], azz = new long[n], axz = new long[n], af = new long[n], ac = new long[n], own = new long[n];
        int[] many = new int[n], lx = new int[n], hx = new int[n], lz = new int[n], hz = new int[n], ls = new int[n], hs = new int[n], ld = new int[n], hd = new int[n], solid = new int[n];
        float[] was = new float[n], wasP = new float[n], wasU = new float[n];
        double[] rack = push == null ? null : new double[n], yields = rack == null ? null : new double[n];
        // what its foot does not bear, and from which height
        int c = 0;
        int[] bad = new int[16], floor = new int[16], rim = new int[16], edge = new int[16], rim2 = new int[16], edge2 = new int[16];
        int[][] runs = push == null ? null : runs(push.alongX);
        boolean[] land = land();
        // what the land beside it bears of its weight, as the joints have it, hundredths of a newton; the same by the side it is on, and times twice the height over the ground: so much it gives to what leans or is pushed that way
        long[] hangs = new long[n];
        long[][] gives = new long[4][n], high2 = new long[4][n];
        for (int l = h - 2; l > 0; l--) {
            int from = first[l], to = first[l + 1];
            for (int q = from; q < to; q++) {
                int i = order[q];
                if (!here[i] || land[i]) continue;
                long face = (long) cm[i] * crush[i];
                hangs[i] = 0;
                for (int k = 0; k < 4; k++) {
                    int j = there(cell[i] + side(k));
                    long w = (beside[i] >> k & 1) != 0 ? joint(i, k, face) : j >= 0 && land[j] ? 100 * Math.min(face, (long) cm[j] * crush[j]) : 0;
                    hangs[i] += w; gives[k][i] = w; high2[k][i] = w * (2L * l + 1);
                }
                up[i] = i;
                m[i] = kg[i];
                mx[i] = (long) kg[i] * (x[i] - x0);
                mz[i] = (long) kg[i] * (z[i] - z0);
                firm[i] = held[i] || placed[i] || floating != null && floating[i];
                if (push != null) {
                    f[i] = push.force[i];
                    // twice the height, so that it is whole
                    fy[i] = push.force[i] * (2L * l + 1);
                    if (b != null) b[i] = push.blow[i];
                    if (v != null) { v[i] = push.lift[i]; vx[i] = v[i] * (x[i] - x0); vz[i] = v[i] * (z[i] - z0); }
                }
            }
            for (int q = from; q < to; q++) {
                int i = order[q];
                if (!here[i] || land[i]) continue;
                for (int k = 0; k < 15; k++) {
                    int j = k < 2 ? there(cell[i] + side(2 * k)) : k == 2 ? there(cell[i] + dy) : (edges[i] >> k - 3 & 1) != 0 && EY[k - 3] >= 0 ? there(cell[i] + edge(k - 3)) : -1;
                    // soil that has lost its ground hangs beside a wall and is no load on its foot
                    if (j < 0 || land[j] || k != 2 && earth[i] != earth[j]) continue;
                    int r = find(i), s = find(j);
                    if (r == s) continue;
                    up[s] = r;
                    m[r] += m[s];
                    mx[r] += mx[s];
                    mz[r] += mz[s];
                    firm[r] |= firm[s];
                    hangs[r] += hangs[s];
                    for (int w = 0; w < 4; w++) { gives[w][r] += gives[w][s]; high2[w][r] += high2[w][s]; }
                    if (push != null) {
                        f[r] += f[s];
                        fy[r] += fy[s];
                        if (b != null) b[r] += b[s];
                        if (v != null) { v[r] += v[s]; vx[r] += vx[s]; vz[r] += vz[s]; }
                    }
                }
            }
            for (int q = from; q < to; q++) {
                int i = order[q];
                if (here[i] && !land[i] && find(i) == i) {
                    a[i] = ax[i] = az[i] = axx[i] = azz[i] = axz[i] = af[i] = ac[i] = own[i] = 0;
                    many[i] = solid[i] = 0;
                    lx[i] = lz[i] = ls[i] = ld[i] = Integer.MAX_VALUE;
                    hx[i] = hz[i] = hs[i] = hd[i] = Integer.MIN_VALUE;
                    was[i] = wasP[i] = wasU[i] = 0;
                    if (rack != null) { rack[i] = 0; yields[i] = 1e9; }
                }
            }
            for (int q = from; q < to; q++) if (here[order[q]] && !land[order[q]] && !slight[order[q]] && stands(order[q])) solid[find(order[q])]++;
            for (int q = from; q < to; q++) {
                int i = order[q];
                if (!here[i] || land[i] || !stands(i)) continue;
                int r = find(i);
                // glass is no foot beside a wall
                if (slight[i] && solid[r] > 0) continue;
                long t = cm[i], px = x[i] - x0, pz = z[i] - z0;
                many[r]++;
                a[r] += t;
                ax[r] += t * px;
                az[r] += t * pz;
                axx[r] += t * px * px;
                azz[r] += t * pz * pz;
                axz[r] += t * px * pz;
                own[r] += t * t * t;
                // the ground pulls back as much as it bears pulled itself, which is little
                if (!rests[i]) af[r] += t * pull[i]; else af[r] += Math.min(t * pull[i], FOOTING);
                ac[r] += t * crush[i];
                lx[r] = Math.min(lx[r], (int) px); hx[r] = Math.max(hx[r], (int) px);
                lz[r] = Math.min(lz[r], (int) pz); hz[r] = Math.max(hz[r], (int) pz);
                ls[r] = Math.min(ls[r], (int) (px + pz)); hs[r] = Math.max(hs[r], (int) (px + pz));
                ld[r] = Math.min(ld[r], (int) (px - pz)); hd[r] = Math.max(hd[r], (int) (px - pz));
                was[r] = Math.max(was[r], leant[i]);
                wasP[r] = Math.max(wasP[r], pressed[i]);
                if (usual != null) wasU[r] = Math.max(wasU[r], usual[i]);
            }
            if (rack != null) for (int q = from; q < to; q++) {
                int i = order[q];
                // once for a run: at its first block
                if (!here[i] || land[i] || !stands(i) || slight[i]) continue;
                int o = push.alongX ? 1 : dz, p = there(cell[i] - o);
                // soil before it is no wall: the run begins here
                if (solidAt(cell[i] - o) && stands(p)) continue;
                int r = find(i);
                // added up in whole newtons, in any order
                rack[r] += Math.rint(bears(i, o, runs, (double) m[r] * G / a[r], push.alongX));
                // how far a storey goes over before it is lost: a wall that cracks a sixtieth of its height (EN 1998-3 has some 0.5 to 1.1 % for near collapse, and this is the fall), one that bends by its turn; the least of them (est.)
                for (int c1 = cell[i]; solidAt(c1) && stands(grid[c1]); c1 += o) yields[r] = Math.min(yields[r], 3 * (stuff[grid[c1]].turn() > 0 ? stuff[grid[c1]].turn() : DRIFT));
            }
            for (int q = from; q < to; q++) {
                int i = order[q];
                if (!here[i] || land[i] || find(i) != i || firm[i] || many[i] == 0) continue;
                double load = m[i] * G, rests = Math.max(0, load - hangs[i] / 100.), area = a[i] / 100., raw = rests / (ac[i] * 10.), strong = ac[i] * 10. * Math.max(1, MARGIN * (note ? raw : wasP[i]));
                double tight = rests / strong, lean = 0, side = 0;
                double leansX = 0, leansZ = 0;
                double grain = a[i] / 100. / many[i];
                for (int k = 0; k < 4; k++) {
                    // along x, z and the two slants: twice the sums there, whole numbers
                    long mk = k == 0 ? mx[i] : k == 1 ? mz[i] : k == 2 ? mx[i] + mz[i] : mx[i] - mz[i], ak = k == 0 ? ax[i] : k == 1 ? az[i] : k == 2 ? ax[i] + az[i] : ax[i] - az[i];
                    long akk = k == 0 ? axx[i] : k == 1 ? azz[i] : k == 2 ? axx[i] + 2 * axz[i] + azz[i] : axx[i] - 2 * axz[i] + azz[i];
                    int lo = k == 0 ? lx[i] : k == 1 ? lz[i] : k == 2 ? ls[i] : ld[i], hi = k == 0 ? hx[i] : k == 1 ? hz[i] : k == 2 ? hs[i] : hd[i];
                    double unit = k < 2 ? 1 : Math.sqrt(.5);
                    double off = (double) Math.subtractExact(Math.multiplyExact(mk, a[i]), Math.multiplyExact(m[i], ak)) / a[i] / m[i] * unit;
                    double inert = ((double) Math.subtractExact(Math.multiplyExact(akk, a[i]), Math.multiplyExact(ak, ak)) / a[i] * unit * unit + own[i] / 120_000.) / 100;
                    double low = ((double) (ak - lo * a[i]) / a[i]) * unit + grain / 2, high = ((double) (hi * a[i] - ak) / a[i]) * unit + grain / 2;
                    double wide = Math.max(low, high), glue = af[i] / (double) a[i] * 1000 * inert / wide, down = load * Math.max(0, 1 - tight);
                    double by = load * off, can = down * (by > 0 ? high : low) + glue + props(gives, high2, i, k, by, l);
                    lean = Math.max(lean, Math.abs(by) / can);
                    if (k == 0) leansX = by; else if (k == 1) leansZ = by;
                    if (push == null || (k == 0) != push.alongX || k > 1) continue;
                    if (v != null) {
                        // the air that presses on roofs or lifts them is weight more or less, at its own place
                        long vk = k == 0 ? vx[i] : vz[i];
                        double up = v[i] * scale;
                        by -= scale * (vk - (double) v[i] * ak / a[i]);
                        down = (load - up) * Math.max(0, 1 - (load - up) / strong);
                    }
                    double force = f[i] * scale, arm = f[i] == 0 ? 0 : fy[i] / 2. / f[i] - l, turns = (fy[i] / 2. - (double) f[i] * l) * scale, both = by + turns, may = down * (both > 0 ? high : low) + glue + props(gives, high2, i, k, both, l);
                    // the hill stands in the way, as far as it bears
                    double stiff = rack[i] + gives[2 * k + (force > 0 ? 0 : 1)][i] / 100.;
                    if (b == null) {
                        if (push.swings > 0) {
                            double edge1 = turns > 0 ? high : low, held = glue + props(gives, high2, i, k, turns, l), tips = arm == 0 ? 1e12 : Math.max(0, (down * edge1 + held - (by * turns > 0 ? Math.abs(by) : 0)) / Math.abs(arm));
                            double still = arm == 0 ? 1e12 : (load * Math.max(0, 1 - tight) * edge1 + held) / Math.abs(arm);
                            double over = swung(Math.abs(force), tips, still, push, m[i]) / (edge1 / 2), fold = swung(Math.abs(force), stiff, stiff, push, m[i]) / yields[i];
                            // it stood in the usual wind, and bears that much always
                            side = Math.max(may <= 0 ? 1e6 : Math.abs(both) / may, Math.abs(force) / stiff) <= MARGIN * wasU[i] ? 0 : Math.max(over, fold);
                            continue;
                        }
                        side = Math.max(may <= 0 ? 1e6 : Math.abs(both) / may, Math.abs(force) / stiff);
                        if (LIMITS && !note && !noteUsual) System.out.printf(java.util.Locale.ROOT, "  height %d: tips %.2f, folds %.2f, as found in the usual wind %.3f, feet %d, %.0f kN of %.0f%n", l + y0, Math.abs(both) / may, Math.abs(force) / stiff, wasU[i], many[i], force / 1e3, stiff / 1e3);
                        continue;
                    }
                    // a blow is over before the building has moved far: how far it does, against half the way to its foot's edge: what its weight holds it back with is less the farther it leans, and none there
                    double bears = Math.min(stiff, arm > 0 ? Math.max(0, (down * (force > 0 ? high : low) + glue + props(gives, high2, i, k, force, l) - (by * force > 0 ? Math.abs(by) : 0)) / arm) : stiff);
                    double pulse = Math.abs(b[i] * scale), moved = pulse * pulse * Break.pulse(Math.abs(force) / Math.max(1, bears)) / (2 * m[i] * Math.max(1, bears));
                    side = moved / ((force > 0 ? high : low) / 2);
                }
                if (note) {
                    for (int e = from; e < to; e++) if (here[order[e]] && !land[order[e]] && find(order[e]) == i) {
                        leant[order[e]] = (float) lean;
                        pressed[order[e]] = (float) raw;
                    }
                } else if (noteUsual) {
                    for (int e = from; e < to; e++) if (here[order[e]] && !land[order[e]] && find(order[e]) == i) usualOut[order[e]] = (float) side;
                } else {
                    if (!(lean > Math.max(1, MARGIN * was[i]) || tight > 1 || side > Math.max(1, MARGIN * wasU[i]))) continue;
                    bad = mark(bad, ++c, i);
                    floor = mark(floor, c, l);
                    // only what leans by its own weight may be righted by what sticks out breaking off
                    boolean x = Math.abs(leansX) >= Math.abs(leansZ), own1 = tight <= 1 && side <= Math.max(1, MARGIN * wasU[i]);
                    rim = mark(rim, c, !own1 ? 0 : x ? leansX > 0 ? 1 : -1 : leansZ > 0 ? 2 : -2);
                    edge = mark(edge, c, x ? leansX > 0 ? hx[i] : lx[i] : leansZ > 0 ? hz[i] : lz[i]);
                    // leaning alike both ways it is asked both ways: a building has no north
                    rim2 = mark(rim2, c, own1 && Math.abs(leansX) == Math.abs(leansZ) ? leansZ > 0 ? 2 : -2 : 0);
                    edge2 = mark(edge2, c, leansZ > 0 ? hz[i] : lz[i]);
                }
            }
        }
        if (c == 0) return 0;
        // all from there up that hangs together with it; the lowest first, for they have the higher ones in them
        // what an arm has just left is asked anew and not taken for a higher cut of the same
        boolean[] goes = new boolean[n], eased = new boolean[n];
        int[] q = new int[n], all = new int[n], seen = new int[n];
        int t = 0;
        for (int f0 = c - 1; f0 >= 0; f0--) {
            if (goes[bad[f0]] || eased[bad[f0]]) continue;
            int many1 = 1;
            all[0] = bad[f0];
            seen[bad[f0]] = f0 + 1;
            for (int k = 0; k < many1; k++) for (int o = 0; o < 18; o++) {
                int j = o < 4 ? there(cell[all[k]] + side(o)) : o < 6 ? there(cell[all[k]] + (o == 4 ? dy : -dy)) : (edges[all[k]] >> o - 6 & 1) != 0 ? there(cell[all[k]] + edge(o - 6)) : -1;
                // the same joints as its foot was asked with: soil beside a wall goes without the wall
                if (j < 0 || land[j] || o != 4 && o != 5 && earth[all[k]] != earth[j] || seen[j] == f0 + 1 || goes[j] || y[j] - y0 < floor[f0]) continue;
                seen[j] = f0 + 1;
                all[many1++] = j;
            }
            boolean one = breaks(all, many1, rim[f0], edge[f0]), two = breaks(all, many1, rim2[f0], edge2[f0]);
            for (int k = 0; k < many1; k++) if (!one && !two || one && beyond(all[k], rim[f0], edge[f0]) || two && beyond(all[k], rim2[f0], edge2[f0])) { goes[all[k]] = true; q[t++] = all[k]; } else eased[all[k]] = true;
        }
        pick = q;
        return t;
    }

    /** The moment about its foot, N m, with which the land on that side keeps it from leaning or being pushed over: what each touching face bears, times its height. Along x, z, and the two slants between. */
    private static double props(long[][] gives, long[][] high2, int i, int k, double by, int l) {
        int a = by > 0 ? 0 : 1, c = k == 3 ? 3 - a : 2 + a;
        double x = (high2[a][i] - 2. * l * gives[a][i]) / 200, z = (high2[c][i] - 2. * l * gives[c][i]) / 200;
        return k == 0 ? x : k == 1 ? z : (x + z) * Math.sqrt(.5);
    }

    private static final double DRIFT = 1 / 60.;

    /** How far so many swings of a push bring what bears no more than so much: none of it if it bears the push. */
    private static double swung(double force, double bears, double after, Push p, double kg) {
        // a gust pushes as hard until it is over; then what has begun to move is braked by what bears without it, lift and all
        if (p.swings == 1) { double more = force - bears; return more <= 0 ? 0 : (more * p.swing * p.swing + more * p.swing * more * p.swing / Math.max(1, after)) / (2 * kg); }
        double i = force * p.swing / 2;
        return p.swings * i * i * Break.pulse(force / Math.max(1, bears)) / (2 * kg * Math.max(1, bears));
    }

    private boolean beyond(int i, int rim, int edge) { int a = Math.abs(rim) == 1 ? x[i] - x0 : z[i] - z0; return rim > 0 ? a > edge : a < edge; }

    /** Whether what sticks out beyond the foot bends more at its root than the joints there bear: then it breaks off there, and what it leaned on is asked anew without it. By the foot's own numbers, turned on its side. */
    private boolean breaks(int[] part, int many, int rim, int edge) {
        if (rim == 0) return false;
        long moment = 0;
        double bears = 0;
        int on = (Math.abs(rim) == 1 ? 1 : dz) * (rim > 0 ? 1 : -1);
        for (int k = 0; k < many; k++) {
            int i = part[k];
            int a = Math.abs(rim) == 1 ? x[i] - x0 : z[i] - z0;
            if (beyond(i, rim, edge)) moment += (long) kg[i] * (2 * Math.abs(a - edge) - 1);
            else if (a == edge && !slight[i] && solidAt(cell[i] + on) && !(solidAt(cell[i] - dy) && solidAt(cell[i] - dy + on))) {
                int deep = 0;
                double thick = 0, pulls = 1e9;
                for (int b = cell[i]; solidAt(b) && solidAt(b + on); b += dy) { deep++; int u = grid[b], v = grid[b + on]; thick += Math.min(cm[u], cm[v]) / 100.; pulls = Math.min(pulls, Math.min(pull[u], pull[v]) * 1000.); }
                // a floor one block high is as thick as its stuff; a wall that stands on edge is as deep as it is high
                bears += Math.rint(deep == 1 ? pulls * thick * thick / 6 : pulls * thick / deep * deep * deep / 6);
            }
        }
        return moment > 0 && moment * G / 2 > bears;
    }

    /** What {@link #foot} has found to go. */
    private int[] pick;

    /** Takes what stands on every foot that any of these is too much for. How many. */
    private int tip(float[] usual, double scale, Push... by) {
        int[][] picks = new int[by.length][];
        int[] many = new int[by.length];
        for (int k = 0; k < by.length; k++) {
            many[k] = foot(false, by[k], usual, scale, false);
            picks[k] = pick;
        }
        int c = 0;
        for (int k = 0; k < by.length; k++) for (int q = 0; q < many[k]; q++) if (here[picks[k][q]]) {
            fall(picks[k][q]);
            byFoot++;
            c++;
        }
        return c;
    }

    private static int[] mark(int[] to, int size, int i) {
        if (size > to.length) to = Arrays.copyOf(to, 2 * size);
        to[size - 1] = i;
        return to;
    }

    /**
     * A lone post, with nothing beside it that stands on the same floor, is no wall: the taller it is for its thickness the less it bears before it bends out (1 / (1 + (h / 16 t)^2), the shape of Rankine's rule and near the reductions of Eurocode 6 for a load a
     * little off its middle; est.). In the building as found it bears what it bore.
     */
    private double slender(int i) {
        if (slight[i] || post(cell[i]) == 0) return 1;
        int high = 1;
        for (int c = cell[i] + dy; post(c) != 0; c += dy) high++;
        for (int c = cell[i] - dy; post(c) != 0 && !rests[grid[c + dy]]; c -= dy) high++;
        double by = high / (16. * Math.max(.1, cm[i] / 100.));
        return 1 / (1 + by * by);
    }
    private int post(int c) { int i = there(c); return i < 0 || slight[i] || earth[i] || solidAt(c + 1) || solidAt(c - 1) || solidAt(c + dz) || solidAt(c - dz) ? 0 : 1; }

    /** Something bears it from below. */
    private boolean stands(int i) {
        if (based[i] || there(cell[i] - dy) >= 0) return true;
        for (int k = 4; k < 12 && edges[i] != 0; k++) if (EY[k] < 0 && (edges[i] >> k & 1) != 0 && there(cell[i] + edge(k)) >= 0) return true;
        return false;
    }

    /** How long the run along the push is that each block stands in, blocks. */
    private int[][] runs(boolean alongX) {
        int[] run = new int[n];
        int o = alongX ? 1 : dz;
        for (int i = 0; i < n; i++) if (here[i] && !slight[i] && !solidAt(cell[i] - o)) {
            int c = cell[i], l = 0;
            for (; solidAt(c); c += o) l++;
            for (int k = 0; k < l; k++) run[grid[cell[i] + k * o]] = l;
        }
        return new int[][]{run};
    }

    private boolean solidAt(int c) {
        int i = there(c);
        return i >= 0 && !slight[i] && !earth[i];
    }

    /**
     * What a run of blocks along the push bears of it at this height, N: bent between the floors, held down by what lies on it, or shorn; and a slant in it from floor to floor bears by its length.
     *
     * @param each weight on a centimetre of its stuff, N: each block of it bears by its own thickness
     */
    private double bears(int i, int o, int[][] runs, double each, boolean alongX) {
        int l = 0;
        double t = 0, bend = 0, crushes = 0, shears = 0;
        int high = 1;
        for (int c = cell[i]; solidAt(c) && stands(grid[c]); c += o) {
            int j = grid[c];
            l++;
            t += cm[j];
            bend += (double) cm[j] * pull[j];
            crushes += (double) cm[j] * crush[j];
            shears += stuff[j].turn() == 0 && !stuff[j].natural() ? Math.min(.1 * cm[j] * crush[j] * 10, 10. * cm[j] * pull[j] + .4 * each * cm[j]) : .1 * cm[j] * crush[j] * 10;
            // mortar is shorn by what it holds and by what lies on it (EN 1996-1-1, 3.6.2: 0.4 of that)
        }
        for (int c = cell[i], k = 0; k < l; k++, c += o) high = Math.max(high, clear(c, o, l, runs[0]));
        double thick = t / l / 100, pulls = bend / t * 1000, presses = crushes / t * 1000, deep = l == 1 ? thick : l;
        double moment = pulls * (l == 1 ? thick * thick / 6 : thick * l * l / 6.) + each * t * deep / 2;
        // where a slant meets its post the block of it there hangs on the post: all that is joined in this row counts
        boolean slants = braced(cell[i], o, runs[0]);
        return Math.max(Math.min(2 * moment / high, shears), slants ? .7 * thick * presses : 0);
    }

    /** Blocks up and down from here until the run is joined to something much longer, a floor or the ground, or is held by a slant. */
    private int clear(int c, int o, int l, int[] run) {
        int k = 1;
        // a post where a floor lies on it is held there
        if (run[grid[c]] > 2 * l) return k;
        for (int a = c + dy; solidAt(a) && run[grid[a]] <= 2 * l && !braced(a, o, run); a += dy) k++;
        for (int a = c - dy; solidAt(a) && !rests[grid[a + dy]] && run[grid[a]] <= 2 * l && !braced(a, o, run); a -= dy) k++;
        if (k > 1) return k;
        // a slant, whichever way it goes: as high as it runs
        for (int d = 0; d < 4; d++) {
            int o1 = side(d) + dy, high = 1;
            for (int a = c + o1; solidAt(a) && run[grid[a]] <= 2 * l; a += o1) high++;
            for (int a = c - o1; solidAt(a) && run[grid[a]] <= 2 * l; a -= o1) high++;
            k = Math.max(k, high);
        }
        return k;
    }

    /** Whether a slant goes through this row: of what is joined in it one or two at most, or it is a wall. */
    private boolean braced(int c, int o, int[] run) {
        if (run[grid[c]] > 3) return false;
        int c0 = c;
        while (solidAt(c0 - o)) c0 -= o;
        for (int a = c0; solidAt(a); a += o) if (slant(a, o, run) || slant(a, -o, run)) return true;
        return false;
    }

    /** Three blocks or more one over another aslant, with no more than one straight up between, joined at both ends to a post, a floor or the ground. */
    private boolean slant(int c, int o, int[] run) {
        int[] up = follow(c, o, dy), down = follow(c, -o, -dy);
        return up[1] + down[1] >= 2 && joined(up[0], o, dy, run) && joined(down[0], o, -dy, run);
    }

    private boolean joined(int c, int o, int on, int[] run) {
        return based[grid[c]] || rests[grid[c]] || held[grid[c]] || firm(c + o, run) || firm(c - o, run) || firm(c + on, run);
    }

    /** No block of the slant itself: of a floor, or of a post that goes on up or down. */
    private boolean firm(int c, int[] run) {
        return solidAt(c) && (run[grid[c]] > 3 || based[grid[c]] || rests[grid[c]] || solidAt(c + dy) && solidAt(c - dy));
    }

    /** The end of the slant that way, and how many steps aslant it has. */
    private int[] follow(int c, int side, int straight) {
        int aslant = side + straight;
        int k = 0;
        for (boolean may = true; ; ) {
            // in a full pier every way aslant has blocks on both its sides: that is no slant
            if (solidAt(c + aslant) && !(solidAt(c + side) && solidAt(c + straight))) {
                c += aslant;
                k++;
                may = true;
            } else if (may && solidAt(c + straight) && solidAt(c + straight + aslant)) {
                c += straight;
                may = false;
            } else return new int[]{c, k};
        }
    }

    // ---- what happens ----

    boolean lose(int px, int py, int pz) {
        int i = at(px, py, pz);
        if (i < 0 || !here[i]) return false;
        here[i] = false;
        return true;
    }

    /** Gone by the foot, for the log. */
    int byFoot;
    /** Times round, for the log. */
    int rounds;

    /** Until nothing more goes. */
    void settle() { settle(true); }

    /** Without the foot: for who asks whether the other two have one end. */
    void settle(boolean foot) {
        while (true) {
            boolean again;
            do {
                rounds++;
                // what gives hands on no more than its own hold bore, and that is what the stub it leaves weighs: so the posts are asked once all that reaches too far is off them, else they break under floors that never came to
                // them, and under more the less a push has taken. Rubble at the same look, or a floor that it broke would not land on the next one
                again = sag() > 0 | posts() > 0 | rubble() > 0;
            } while (again);
            if (!foot || joints() == 0 && tip(null, 0, (Push) null) == 0) return;
        }
    }

    private float[] usualOut;

    /** Nothing as found counts as proven: each thing bears what its stuff and shape bear, from the first look on. For a world whose mod wants building judged; {@link #settle} then says what cannot stand at all. */
    void judge() {
        Arrays.fill(placed, false);
        known = null;
        judged = true;
        for (int[] k : stood) Arrays.fill(k, 0);
        Arrays.fill(spanned, false);
        Arrays.fill(leant, 0);
        Arrays.fill(pressed, 0);
        Arrays.fill(spare, 1);
        joints = null;
        Arrays.fill(bore, 0);
    }
    private boolean judged;

    /** A wind of {@code pa} along {@code way} (0 +x, 1 -x, 4 +z, 5 -z), its strongest gust three seconds long, as the weather services and the damage scales have it. */
    void wind(double pa, int way) {
        wind(pa, way == 0 ? 1 : way == 1 ? -1 : 0, way == 4 ? 1 : way == 5 ? -1 : 0, GUST);
    }

    private float[] usual(int way) {
        if (judged) return new float[n];
        if (proven != null) return proven[way].clone();
        boolean[] now = here;
        here = new boolean[n];
        Arrays.fill(here, true);
        float[] out = usual(push(new Gusts(this, way == 0 ? 1 : way == 1 ? -1 : 0, way == 4 ? 1 : way == 5 ? -1 : 0), way < 2));
        here = now;
        return out;
    }
    private float[] usual(Push p) { return usual(p, USUAL / FINE); }
    private float[] usual(Push p, double scale) { float[] out = usualOut = new float[n]; foot(false, p, null, scale, true); return out; }

    // ---- a gust ----

    /** Pushes are added up in whole thousandths. */
    private static final double FINE = 1000;
    static final double GUST = 3;
    /** So long as it likes, s. */
    static final double STAYS = 1e6;
    /** How far a tie gives before it lets go, m: a nail drawn out (est.). */
    private static final double DRAWN = .05;
    /** What fails within a thousandth of the same strength fails together. */
    private static final double TOGETHER = 1.001;

    /** Of the whole strength of a push, what the building has been through so far, and the last that took something. */
    double level;

    /**
     * A gust rises, and what is the weakest gives first and is gone before the rest is asked ({@link Gusts} anew, with the hole it left): so a roof that leaves spares its walls or opens them, as it may be. Three questions at each strength,
     * those of a burst: does a plate bend ({@link Break}), does the lift find enough weight and ties ({@link #lifted}), does a foot tip or fold. Asked again at the same strength nothing more goes, for nothing is added up over time.
     *
     * @param pa half the density times speed squared, of the strongest gust
     * @param seconds how long the whole blow lasts, not how long one looks at it: what gives needs time to go, a part of a second for a wall; from there on length has no say
     */
    void wind(double pa, double wx, double wz, double seconds) { rise(new Gust(pa, wx, wz, seconds), judged ? 0 : Math.min(1, USUAL / pa)); }

    /** A push from the side that grows to its whole strength. */
    private abstract static class Grows {
        /** What the building is now: asked after each loss. */
        abstract void look();
        /** What gives at this share of its strength; null: nothing. */
        abstract boolean[] fails(double by);
        double strength;
    }

    private void rise(Grows g, double from) {
        level = from;
        while (true) {
            g.look();
            boolean[] go = g.fails(level);
            if (go == null) {
                if (g.fails(1) == null) { level = 1; return; }
                double lo = level, hi = 1;
                while (hi > lo * TOGETHER && hi > 1e-9) { double m = lo == 0 ? hi / 2 : Math.sqrt(lo * hi); if (g.fails(m) == null) lo = m; else hi = m; }
                go = g.fails(level = hi);
            }
            // it is flung away: no rubble on the floor below
            for (int i = 0; i < n; i++) if (go[i]) here[i] = false;
            if (told != null) told.accept(level * g.strength, go);
            settle();
        }
    }
    /** For who wants to see it: after each thing a push has taken, its strength then, and the blocks. */
    interface Told { void accept(double strength, boolean[] went); }
    Told told;

    /** The strongest gust of that length, in Pa, in which nothing more goes: below it nobody need ask again, for as many gusts as come. At most {@code most}. */
    double bears(double most, double wx, double wz, double seconds) {
        Gust g = new Gust(most, wx, wz, seconds);
        g.look();
        double lo = judged ? 0 : Math.min(1, USUAL / most), hi = 1;
        if (g.fails(1) == null) return most;
        if (g.fails(lo) != null) return lo * most;
        while (hi > lo * TOGETHER) { double m = Math.sqrt(lo * hi); if (g.fails(m) == null) lo = m; else hi = m; }
        return lo * most;
    }

    private Push push(Gusts a, boolean alongX) { Push p = new Push(n, alongX, false); p.lift = new long[n]; for (int i = 0; i < n; i++) { p.force[i] = (long) Math.rint(FINE * (alongX ? a.fx[i] : a.fz[i])); p.lift[i] = (long) Math.rint(FINE * a.fy[i]); } return p; }

    private final class Gust extends Grows {
        final double pa, wx, wz, seconds;
        final float[] ux, uz;
        final Gusts found;
        Gusts now;
        Push px, pz;
        /** What the usual wind lifts beyond all weight and ties of ours was held by something as found: N, by block. */
        final double[] held = new double[n];
        Gust(double pa, double wx, double wz, double seconds) {
            strength = pa; this.pa = pa; this.wx = wx; this.wz = wz; this.seconds = seconds;
            boolean[] is = here;
            here = new boolean[n];
            Arrays.fill(here, true);
            found = new Gusts(Stand.this, wx, wz);
            ux = judged ? new float[n] : usual(push(found, true));
            uz = judged ? new float[n] : usual(push(found, false));
            for (boolean[] in; !judged && (in = lifted(found.fy, USUAL, STAYS, held)) != null; ) {
                int c = 0;
                for (boolean b : in) if (b) c++;
                for (int i = 0; i < n; i++) if (in[i]) held[i] += Math.max(1, 1.01 * lacks / c);
            }
            here = is;
        }
        @Override void look() { now = new Gusts(Stand.this, wx, wz); px = push(now, true); pz = push(now, false); if (seconds < STAYS) { px.swing = pz.swing = seconds; px.swings = pz.swings = 1; } }

        @Override boolean[] fails(double by) {
            double q = by * pa;
            boolean[] go = null;
            for (int i = 0; i < n; i++) if (here[i] && !ground[i] && !loose[i] && !crown[i]) for (int k = 0; k < 6; k++) if (bends(i, k, q)) { if (go == null) go = new boolean[n]; go[i] = true; }
            boolean[] up = lifted(now.fy, q, seconds, held);
            if (up != null) { if (go == null) go = up; else for (int i = 0; i < n; i++) go[i] |= up[i]; }
            for (Push p : new Push[]{px, pz}) {
                int c = foot(false, p, p == px ? ux : uz, q / FINE, false);
                if (c > 0 && go == null) go = new boolean[n];
                for (int t = 0; t < c; t++) go[pick[t]] = true;
            }
            return go;
        }

        private boolean bends(int i, int k, double q) {
            double net = now.net(i, k);
            if (!(net > 0)) return false;
            double p = net * q;
            // what is pressed up has its own weight to hold it
            if (k == 3) for (int c = cell[i], d = 0; d < Break.DEEP && there(c) >= 0 && stuff[grid[c]].solid(); c += dy, d++) p -= kg[grid[c]] * G;
            if (p <= 0) return false;
            if (!judged) { double was = found.net(i, k); if (was * USUAL >= net * q) return false; }
            return Break.breaks(Break.stays(hollow, x[i], y[i], z[i], p, seconds, k ^ 1));
        }
    }

    private long sill(int i) { return Math.min(Math.min(50L * cm[i] * crush[i], 1000L * cm[i] * pull[i]), 1000 * FOOTING); }

    /**
     * {@link #stuck} the other way up: what lifts a block more than it weighs finds its way to weight, pressing on what lies on it, pulling at what it stands on, shearing its sides; a tie bears a twentieth of what its stuff bears pressed and no
     * more than that bears pulled: 4 kN a metre for boards, a roof held better than by two toe nails a rafter (1.52 kN each, tests on old houses, ASCE 41016(314)132) and worse than by straps (est.). Where there is not enough there is one smallest part that is held least against its lift, and that part flies.
     */
    private boolean[] lifted(double[] fy, double q, double seconds, double[] bonus) {
        long[] cap = new long[18 * n], out = new long[n], more = new long[n];
        int[] to = new int[18 * n];
        Arrays.fill(to, -1);
        boolean any = false;
        for (int i = 0; i < n; i++) if (here[i]) {
            long net = (long) Math.rint((fy[i] * q - kg[i] * G - bonus[i]) * 100);
            if (net > 0) { more[i] = net; any = true; } else out[i] = -net;
        }
        if (!any) return null;
        for (int i = 0; i < n; i++) if (here[i]) {
            if (ground[i] || held[i] || floating != null && floating[i] || based[i] && !rests[i]) out[i] = Long.MAX_VALUE / 4; else if (based[i]) out[i] += sill(i);
            for (int o = 0; o < 18; o++) {
                int j = there(cell[i] + over(o));
                if (j < 0 || o > 5 && (edges[i] >> o - 6 & 1) == 0 && (edges[j] >> BACK[o] - 6 & 1) == 0) continue;
                to[18 * i + o] = j;
                long face = Math.min((long) cm[i] * crush[i], (long) cm[j] * crush[j]), tie = Math.min(50 * face, 1000 * Math.min((long) cm[i] * pull[i], (long) cm[j] * pull[j]));
                cap[18 * i + o] = o == 4 ? 1000 * face : o == 5 ? rests[i] ? sill(i) : tie : 100 * face;
            }
        }
        long[] ties = cap.clone();
        boolean[] in = rest(cap, to, more, out);
        if (in == null) return null;
        // what is lifted for a moment alone may not have let go yet
        double lift = 0, kgs = 0, holds = 0;
        for (int i = 0; i < n; i++) if (in[i]) { lift += fy[i] * q; kgs += kg[i]; holds += bonus[i]; for (int o = 0; o < 18; o++) { int j = to[18 * i + o]; if (j >= 0 && !in[j]) holds += ties[18 * i + o] / 100.; } }
        lacks = lift - kgs * G - holds;
        if (seconds >= STAYS) return in;
        Push p = new Push(0, true, false);
        p.swing = seconds; p.swings = 1;
        return swung(lift, kgs * G + holds, kgs * G + holds, p, kgs) >= DRAWN ? in : null;
    }

    /** The ground shakes along x ({@code way} 0) or z (4), there and back: every block is pushed by this share of its weight, either way. What the building's own swing adds is {@link #SWAY}. */
    void shake(double g, int way) {
        shake(g, way, 2, 10);
    }

    /** What a building adds by its own swing: EN 1998-1 has 2.5 times for a stiff one that stays whole, over 1.5 to 2 for one that may crack (est.; anything from 1.3 to 2 keeps every real case where it is). */
    private static final double SWAY = 1.5;

    /**
     * The share of that by what swings slower than the ground does: what hangs together swings as one, once in 0.05 s times its height to three quarters, and past half a second it adds the less of its own the slower it is (EN 1998-1, 4.3.3.2.2 and its spectra); the
     * ground's own push is left to it, so nobody stands the better for being ever taller. Its height is that of its weight: twice as high as its middle lies over its foot. What is no plate, as a torch or a fence, neither joins nor counts. So all up to 21 blocks high has it whole.
     */
    private double[] slow() {
        double[] less = new double[n];
        Arrays.fill(less, 1);
        boolean[] seen = new boolean[n];
        int[] q = new int[n], to = {1, -1, dy, -dy, dz, -dz};
        for (int s = 0; s < n; s++) if (here[s] && !ground[s] && !slight[s] && !seen[s]) {
            int t = 0, lo = y[s];
            long all = 0, high = 0;
            seen[q[t++] = s] = true;
            for (int h = 0; h < t; h++) {
                int i = q[h];
                lo = Math.min(lo, y[i]);
                all += kg[i];
                high += (long) kg[i] * y[i];
                for (int o : to) {
                    int j = there(cell[i] + o);
                    if (j >= 0 && !ground[j] && !slight[j] && !seen[j]) seen[q[t++] = j] = true;
                }
            }
            double tall = 2. * (high - lo * all) / Math.max(1, all) + 1, l = Math.max(1 / SWAY, Math.min(1, .5 / (.05 * Math.pow(tall, .75))));
            for (int h = 0; h < t; h++) less[q[h]] = l;
        }
        return less;
    }

    /**
     * The same, said whole: its strongest push as a share of weight, how often a second it goes there and back, and how long. It grows as a gust does, and asks two of the three questions: each plate across it is pressed by its own weight's share, each foot tips or folds.
     * What does not pass what a thing bears moves it nowhere, however often; what does moves it a little with every swing (Newmark 1965, the block that slides), and it goes when that has added up to what it can give. So a quick shiver does less than a slow sway as
     * strong, and a long one more than a short one. 
     */
    void shake(double g, int way, double beat, double seconds) {
        way &= ~1;
        float[] there = usual(way), back = usual(way + 1);
        for (int i = 0; i < n; i++) there[i] = Math.min(there[i], back[i]);
        boolean x = way < 2;
        double swing = .5 / beat, swings = Math.max(1.01, beat * seconds);
        rise(new Grows() {
            { strength = g; }
            Push p, q;
            @Override void look() {
                p = new Push(n, x, false); q = new Push(n, x, false);
                p.swing = q.swing = swing; p.swings = q.swings = swings;
                boolean[] land = land();
                less = slow();
                for (int i = 0; i < n; i++) if (!land[i]) q.force[i] = -(p.force[i] = Math.round(kg[i] * less[i]));
            }
            double[] less;
            @Override boolean[] fails(double by) {
                boolean[] go = null;
                for (int i = 0; i < n; i++) if (here[i] && !ground[i] && !loose[i] && !crown[i]) for (int s = 1; s >= -1; s -= 2) {
                    int o = s * (x ? 1 : dz);
                    if (there(cell[i] - o) >= 0 && stuff[there(cell[i] - o)].solid()) continue;
                    double m = 0;
                    for (int c = cell[i], d = 0; d < (slight[i] ? 1 : Break.DEEP) && there(c) >= 0 && stuff[grid[c]].solid(); c += o, d++) m += kg[grid[c]];
                    if (slight[i] && there(cell[i] + o) >= 0 && stuff[there(cell[i] + o)].solid()) continue;
                    double pa = m * less[i] * G * g * SWAY * by;
                    // so many swings as one that moves it as far as all of them
                    if (Break.breaks(Break.press(hollow, Stand.this.x[i], Stand.this.y[i], Stand.this.z[i], pa, pa * swing / 2 * Math.sqrt(swings), (x ? 0 : 4) + (s > 0 ? 0 : 1)))) { if (go == null) go = new boolean[n]; go[i] = true; }
                }
                for (Push r : new Push[]{p, q}) {
                    int c = foot(false, r, there, g * G * SWAY * by, false);
                    if (c > 0 && go == null) go = new boolean[n];
                    for (int t = 0; t < c; t++) go[pick[t]] = true;
                }
                return go;
            }
        }, 0);
    }

    /**
     * A blow, short and all at once: it meets the building as it stands, so its feet are asked before the plates that broke are taken out. N and N·s on each block, along x and along z; a plate that breaks has
     * passed on what it bore until it did.
     */
    void blow(boolean[] broken, Push... by) {
        tip(null, 1, by);
        for (int i = 0; i < n; i++) if (broken[i]) here[i] = fell[i] = false;
        settle();
    }

    int lost() {
        int c = 0;
        for (boolean s : here) if (!s) c++;
        return c;
    }
}
