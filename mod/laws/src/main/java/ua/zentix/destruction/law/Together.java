package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

/**
 * One burst among several lands: a building and the craft beside it, or a craft alone. Each is asked by {@link Blown} itself, unchanged, in its own axes, with a front of its own there; what they have in common is the air ({@link Airs}), so all go in the same steps. A land
 * sees of the others what of them stands in its blocks' middles; whose the gas is is settled finer.
 * <p>A craft stands on nothing and is asked by no weight: what of it hangs together is for the mod that carries it. What presses on it in all comes back as push and turn.
 */
public final class Together {
    /** Blocks that move as one: what is not {@link Stuff#AIR} in the box, both corners in it. */
    public record Craft(Cells blocks, int x0, int y0, int z0, int x1, int y1, int z1, Stance pose) {}
    /** {@code when} s after the burst; {@code v} m/s along the land's own axes, nothing for what fell. */
    public record Went(int x, int y, int z, double when, boolean fell, double[] v) {}
    /** On what is left of a craft, N s and N m s about the middle of its stance, along the world's axes. */
    public record Push(double[] push, double[] turn) {}

    /** s: where no building is asked too, it is over when for so long nothing has gone and no front is to come: in 16 scenes of 0.5 to 200 kg one block at most was lost later, and the air rang on for up to seven times as long. */
    private static final double QUIET = .15;
    private static final int FREE = 2;
    private static final double TICK = .05;
    private final One[] crafts;
    private final One world;
    private final List<One> all = new ArrayList<>();
    private final double kg;
    private final boolean moves;
    private Airs shared;
    private Blown.Bare open;
    private int lift;
    /** The middle of the block of air the gas begins in, by the world. */
    private final double[] begins = new double[3];
    private final List<int[]> opened = new ArrayList<>();
    /** s since the air was last looked at; till it has to be. */
    private double since, looked, now, gave;
    private volatile boolean over;

    /**
     * @param blocks what is a building of the world's, as {@link Blown} has it: ground is below y = 0; none: only the craft are asked
     * @param x      the charge, in the world
     */
    public static Together begin(Cells world, Collection<int[]> blocks, List<Craft> crafts, double x, double y, double z, double kg) { return new Together(world, blocks, crafts, new double[]{x, y, z}, kg); }

    private Together(Cells found, Collection<int[]> blocks, List<Craft> with, double[] charge, double kg) {
        this.kg = kg;
        charge = open(found, charge);
        crafts = new One[with.size()];
        boolean m = false;
        for (int i = 0; i < crafts.length; i++) { crafts[i] = new One(with.get(i), charge); m |= !Airs.still(crafts[i].land.pose); }
        moves = m;
        world = new One(found, blocks, charge);
        for (One o : crafts) if (o.any) all.add(o);
        if (world.any) all.add(world);
        // the gas begins in the block of the smallest land that has the place
        One in = world;
        for (One o : crafts) { int c = o.land.cell(o.c[0], o.c[1], o.c[2]); if (c >= 0 && o.land.holds[c] && (in == world || o.land.size() < in.land.size())) in = o; }
        in.land.pose.world(in.c[0] + .5, in.c[1] + .5, in.c[2] + .5, begins);
        while (lift < world.c[1] && found.at(world.c[0], lift, world.c[2]).natural()) lift++;
        for (One o : all) o.begin();
        if (all.stream().noneMatch(o -> o.box != null)) return;
        List<Land> lands = new ArrayList<>();
        for (One o : crafts) if (o.box != null) lands.add(o.land);
        int[] box = box(in);
        Land rest = new Land("world", world.land.cells, new int[]{world.land.x0, world.land.y0, world.land.z0, world.land.x0 + world.land.nx - 1, world.land.y0 + world.land.ny - 1, world.land.z0 + world.land.nz - 1}, world.land.pose, false);
        System.arraycopy(world.land.gone, 0, rest.gone, 0, rest.gone.length);
        world.land = rest;
        lands.add(rest);
        Space s = new Space(lands.toArray(Land[]::new));
        int[][] boxes = new int[lands.size()][];
        boxes[boxes.length - 1] = box;
        shared = new Airs(s, boxes, begins, moves ? TICK : 1e9);
        looked = moves ? TICK : 1e9;
        for (One o : crafts) o.at = Arrays.asList(s.of).indexOf(o.land);
        world.at = boxes.length - 1;
        for (One o : all) if (o.view != null) o.view.look(false);
        gives(in);
    }

    /** The gas where its straight flight has brought it ({@link Straight}), in the land it begins in: by its blocks and not by places in the world, which a fast hull has left by the middle of the tick. */
    private void gives(One in) {
        if (in.solid == null) in.sees((int) Math.ceil(Straight.far(kg)) + 2);
        int[] c = in.c;
        Gas.Land shut = (x, y, z) -> in == world && y + c[1] < 0 || in.at(x + c[0], y + c[1], z + c[2]).solid();
        Straight to = new Straight(kg, Straight.lies(Arrays.copyOfRange(c, 3, 6), kg, shut), shut, (x, y, z) -> { Its b = its(in, x + c[0], y + c[1], z + c[2]); return b == null ? null : b.of.stand.stuff[b.i]; });
        for (var e : to.out.entrySet()) { Its b = its(in, e.getKey().get(0) + c[0], e.getKey().get(1) + c[1], e.getKey().get(2) + c[2]); if (!b.of.solid.broken[b.i]) b.of.solid.throwsOut(b.i, e.getValue()); }
        if (!opened.isEmpty()) {
            shared.opened(0, opened);
            opened.clear();
            for (One o : all) if (o.view != null) o.view.look(false);
        }
        View v = in.view != null ? in.view : new View(in);
        for (int q = 0; q < to.at.length; q++) v.gives(v.at(to.at[q][0] + c[0], to.at[q][1] + c[1], to.at[q][2] + c[2]), to.share[q] * kg * Blown.HEAT, to.share[q] * kg);
    }
    /** A block of one of the lands that are asked. */
    private record Its(One of, int i) {}
    /** Whose block stands at that place of {@code in}; null: nobody's that could go. */
    private Its its(One in, int x, int y, int z) {
        double[] w = new double[3], o = new double[3];
        in.land.pose.world(x + .5, y + .5, z + .5, w);
        Its b = in.its(x, y, z);
        for (One q : all) if (b == null && q != in) { q.land.pose.own(w[0], w[1], w[2], o); b = q.its((int) Math.floor(o[0] + 1e-7), (int) Math.floor(o[1] + 1e-7), (int) Math.floor(o[2] + 1e-7)); }
        return b;
    }

    /** A charge on a face may by rounding lie in the block behind it, where its gas would be shut in: it is put before the nearest face that is open. One set deep into something stays. */
    private static double[] open(Cells w, double[] p) {
        int[] c = {(int) Math.floor(p[0] + 1e-7), (int) Math.floor(p[1] + 1e-7), (int) Math.floor(p[2] + 1e-7)};
        if (!w.at(c[0], c[1], c[2]).solid()) return p;
        double near = .1;
        double[] to = p;
        for (int k = 0; k < 6; k++) {
            int a = k / 2;
            double far = k % 2 == 0 ? c[a] + 1 - p[a] : p[a] - c[a];
            if (far >= near || w.at(c[0] + Land.D[k][0], c[1] + Land.D[k][1], c[2] + Land.D[k][2]).solid()) continue;
            near = far;
            to = p.clone();
            to[a] = k % 2 == 0 ? c[a] + 1.01 : c[a] - .01;
        }
        return to;
    }

    /** What of the world's air is worked: round the building and round each craft, with the charge in it. */
    private int[] box(One in) {
        double[] w = new double[3];
        // half a size of the charge round it: a hull in the open lost at most 9 blocks of 130 others for it in 12 scenes of 1 to 200 kg, less than by being turned, in half the time
        int edge = 2 + (int) Math.ceil(.5 * Math.cbrt(kg));
        int[] b = {world.c[0] - 1 - edge, -1, world.c[2] - 1 - edge, world.c[0] + 2 + edge, world.c[1] + 2 + edge, world.c[2] + 2 + edge}, low = {world.c[1] - 1 - edge};
        if (world.box != null) { for (int k = 0; k < 3; k++) { b[k] = Math.min(b[k], world.box[k]); b[k + 3] = Math.max(b[k + 3], world.box[k + 3]); } low[0] = -1; }
        for (One o : crafts) if (o.box != null) for (int i = 0; i < 8; i++) {
            Land a = o.land;
            a.pose.world(a.x0 + (i & 1) * a.nx, a.y0 + (i >> 1 & 1) * a.ny, a.z0 + (i >> 2) * a.nz, w);
            for (int k = 0; k < 3; k++) { if (k != 1) b[k] = Math.min(b[k], (int) Math.floor(w[k]) - edge); b[k + 3] = Math.max(b[k + 3], (int) Math.floor(w[k]) + edge + 1); }
            low[0] = Math.min(low[0], (int) Math.floor(w[1]) - edge);
        }
        b[1] = Math.max(-1, low[0]);
        return b;
    }

    /** Goes on to that moment. @return whether nothing presses any more */
    public boolean on(double until) {
        while (!over && now < until) {
            if (shared != null && moves && looked - now < 1e-9) {
                shared.over(null);
                shared.make(TICK);
                looked += TICK; since = now;
                for (One o : all) if (o.view != null) o.view.look(true);
                for (One o : crafts) if (o.bare != null) o.bare.look();
            }
            double h = Blown.step(now, 1);
            for (One o : all) o.solid.on(Math.nextUp(now));
            if (shared != null) {
                if (!opened.isEmpty()) {
                    gave = now;
                    shared.opened(moves ? now - since : 0, opened);
                    since = now;
                    opened.clear();
                    for (One o : all) if (o.view != null) o.view.look(false);
                }
                if (now < BURNS) shared.burn(kg * Blown.AFTER * Math.min(h, BURNS - now) / BURNS);
                shared.carries = now < BURNS; shared.tau = Blown.SWING * Blown.step(now, 1); shared.on(h);
            }
            now += h;
            over = true;
            for (One o : all) over &= o.solid.calm || now >= 4 || !world.any && now - Math.max(gave, o.solid.last) > QUIET;
        }
        if (over) for (One o : all) o.solid.close();
        return over;
    }
    private static final double BURNS = Blown.BURNS;
    /** For another thread while {@link #on} goes on, if there is one free: works what the gas does in the open before it is asked for. Nothing hangs on it but time. */
    public void ahead() { Blown.Bare b = open; if (b != null) while (!over && b.ahead()) Thread.onSpinWait(); }
    public double now() { return now; }

    /** What the world's building lost; by time. */
    public List<Went> building() { if (world.solid == null) return List.of(); List<Went> l = new ArrayList<>(); for (Blown.Gone g : world.solid.answer()) l.add(new Went(g.x(), g.y(), g.z(), g.when(), g.fell(), g.fell() ? new double[3] : world.solid.speed(world.stand.at(g.x(), g.y(), g.z())))); return l; }
    /** What the push took of that craft, in its own places; by time. */
    public List<Went> craft(int k) {
        One o = crafts[k];
        List<Went> l = new ArrayList<>();
        if (o.solid == null) return l;
        for (int i = 0; i < o.stand.n; i++) if (o.solid.broken[i]) l.add(new Went(o.stand.x[i] - o.dx, o.stand.y[i] - o.dy, o.stand.z[i] - o.dz, o.solid.when[i], false, o.solid.speed(i)));
        l.sort(java.util.Comparator.comparingDouble(Went::when));
        return l;
    }
    /** The blocks of that craft, in its own places, in the order of {@link #pressed}. */
    public List<int[]> blocks(int k) { One o = crafts[k]; List<int[]> l = new ArrayList<>(); if (o.any) for (int i = 0; i < o.stand.n; i++) l.add(new int[]{o.stand.x[i] - o.dx, o.stand.y[i] - o.dy, o.stand.z[i] - o.dz}); return l; }
    /** N s each block has passed on by now, along the craft's axes, three numbers each. */
    public float[] pressed(int k) { One o = crafts[k]; float[] f = new float[o.any ? 3 * o.stand.n : 0]; for (int i = 0; i < f.length; i++) { int q = i / 3 * 6 + i % 3 * 2; f[i] = (float) (o.got[q + 1] - o.got[q]); } return f; }
    /** A block that is thrown has taken its own push with it. */
    public Push push(int k) {
        One o = crafts[k];
        double[] p = new double[3], t = new double[3], x = new double[3];
        if (o.solid != null) for (int i = 0; i < o.stand.n; i++) if (!o.solid.broken[i]) {
            double[] f = new double[3];
            for (int d = 0; d < 6; d++) f[d / 2] -= Land.D[d][d / 2] * o.got[6 * i + d];
            f = o.land.pose.out(f[0], f[1], f[2]);
            o.land.pose.world(o.stand.x[i] + .5, o.stand.y[i] + .5, o.stand.z[i] + .5, x);
            for (int j = 0; j < 3; j++) { p[j] += f[j]; x[j] -= o.land.pose.at[j]; }
            for (int j = 0; j < 3; j++) t[j] += x[(j + 1) % 3] * f[(j + 2) % 3] - x[(j + 2) % 3] * f[(j + 1) % 3];
        }
        return new Push(p, t);
    }
    /** The building as the law works it, for who asks it about more than what went (Ruin, in the library); null: none was given. To be gone on with by {@link #on} alone. */
    Blown world() { return world.solid; }

    /** J the air has over what it was given and has paid; for the trial. */
    double energy() { return shared == null ? 0 : shared.energy(); }
    Airs air() { return shared; }

    /** One land, as {@link Blown} is to see it. */
    private final class One implements Blown.With {
        Land land;
        final Stand stand;
        /** The charge, in its blocks, and its place in that one as {@link Blown} has it; and how much its places are moved against its owner's. */
        final int[] c = new int[6];
        final int dx, dy, dz;
        Blown solid;
        double[] got;
        int[] box;
        View view;
        Free bare;
        int at;
        private final boolean any;

        One(Craft f, double[] charge) {
            double[] o = new double[3];
            f.pose.own(charge[0], charge[1], charge[2], o);
            // in its own count all of it, and the charge, is over y = 0, for under that Blown has the ground
            dx = -f.x0; dz = -f.z0; dy = FREE - Math.min(f.y0, (int) Math.floor(o[1] + 1e-7));
            Stance p = f.pose.later(0);
            p = p.moved(dx, dy, dz);
            land = new Land("craft", (x, y, z) -> f.blocks.at(x - dx, y - dy, z - dz), new int[]{0, f.y0 + dy, 0, f.x1 + dx, f.y1 + dy, f.z1 + dz}, p, true);
            for (int k = 0; k < 3; k++) { c[k] = (int) Math.floor(o[k] + 1e-7) + (k == 0 ? dx : k == 1 ? dy : dz); c[k + 3] = Straight.part(o[k]); }
            List<int[]> l = new ArrayList<>();
            for (int i = 0; i < land.holds.length; i++) if (land.cells.at(land.x(i), land.y(i), land.z(i)) != Stuff.AIR) l.add(new int[]{land.x(i), land.y(i), land.z(i)});
            stand = l.isEmpty() ? null : Blown.stand((x, y, z) -> land.cell(x, y, z) < 0 ? Stuff.AIR : land.cells.at(x, y, z), l);
            any = !l.isEmpty();
        }
        One(Cells found, Collection<int[]> blocks, double[] charge) {
            dx = dy = dz = 0;
            for (int k = 0; k < 3; k++) { c[k] = (int) Math.floor(charge[k] + 1e-7); c[k + 3] = Straight.part(charge[k]); }
            any = !blocks.isEmpty();
            stand = any ? Blown.stand(found, blocks) : null;
            int[] b = {c[0], Math.max(0, c[1]), c[2], c[0], Math.max(0, c[1]), c[2]};
            if (any) for (int i = 0; i < stand.n; i++) { b[0] = Math.min(b[0], stand.x[i]); b[1] = Math.min(b[1], stand.y[i]); b[2] = Math.min(b[2], stand.z[i]); b[3] = Math.max(b[3], stand.x[i]); b[4] = Math.max(b[4], stand.y[i]); b[5] = Math.max(b[5], stand.z[i]); }
            land = new Land("world", found, b, Stance.still(), false);
            this.found = found;
        }
        private Cells found;
        Its its(int x, int y, int z) {
            int i = solid == null || box == null ? -1 : stand.at(x, y, z);
            return i < 0 || stand.ground[i] ? null : new Its(this, i);
        }
        void begin() {
            sees(2);
            got = new double[6 * stand.n];
            solid = new Blown(this::at, stand, c, kg, 1, false, this);
            // a charge set into a block has that block first
            for (int i = 0; i < stand.n; i++) if (solid.broken[i]) land.gone[land.cell(stand.x[i], stand.y[i], stand.z[i])] = true;
        }

        // ---- the others, by its blocks' middles
        private int ax, ay, az, aw, ah, ad;
        private Stuff[] others = new Stuff[0];
        private int[] tops;
        private int high = -1;
        private final double[] w = new double[3], o = new double[3];
        /** @param reach blocks from the charge, if its land is smaller */
        private void sees(int reach) {
            double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
            for (int k = 0; k < 3; k++) { int a = k == 0 ? land.x0 : k == 1 ? land.y0 : land.z0, n = k == 0 ? land.nx : k == 1 ? land.ny : land.nz; reach = Math.max(reach, Math.max(c[k] - a, a + n - 1 - c[k]) + 3); }
            for (One q : crafts) if (q != this && q.any) bounds(q.land, lo, hi);
            if (this != world) {
                // the world has walls wherever it likes: as far as the front is asked
                for (int k = 0; k < 3; k++) { lo[k] = c[k] - reach; hi[k] = c[k] + reach; }
            }
            if (hi[0] < lo[0]) return;
            ax = (int) Math.max(Math.floor(lo[0]), c[0] - reach); ay = (int) Math.max(Math.floor(lo[1]), c[1] - reach); az = (int) Math.max(Math.floor(lo[2]), c[2] - reach);
            aw = (int) Math.min(Math.floor(hi[0]), c[0] + reach) - ax + 1; ah = (int) Math.min(Math.floor(hi[1]), c[1] + reach) - ay + 1; ad = (int) Math.min(Math.floor(hi[2]), c[2] + reach) - az + 1;
            if (aw <= 0 || ah <= 0 || ad <= 0) return;
            others = new Stuff[aw * ah * ad];
            tops = new int[aw * ad];
            Arrays.fill(tops, -1);
            for (int x = 0, i = 0; x < aw; x++) for (int z = 0; z < ad; z++) for (int y = 0; y < ah; y++, i++) {
                int px = x + ax, py = y + ay, pz = z + az;
                // where the charge is there is room for it
                if (px == c[0] && py == c[1] && pz == c[2]) continue;
                land.pose.world(px + .5, py + .5, pz + .5, w);
                Stuff s = null;
                for (One q : crafts) if (q != this && q.any && s == null) { q.land.pose.own(w[0], w[1], w[2], o); s = q.is(o); }
                if (s == null && this != world) s = world.is(w);
                if (s == null) continue;
                others[i] = s;
                tops[x * ad + z] = Math.max(tops[x * ad + z], py);
                high = Math.max(high, py);
            }
        }
        private void bounds(Land a, double[] lo, double[] hi) {
            for (int i = 0; i < 8; i++) {
                a.pose.world(a.x0 + (i & 1) * a.nx, a.y0 + (i >> 1 & 1) * a.ny, a.z0 + (i >> 2) * a.nz, w);
                land.pose.own(w[0], w[1], w[2], o);
                for (int k = 0; k < 3; k++) { lo[k] = Math.min(lo[k], o[k]); hi[k] = Math.max(hi[k], o[k]); }
            }
        }
        private Stuff is(double[] p) {
            int x = (int) Math.floor(p[0] + 1e-7), y = (int) Math.floor(p[1] + 1e-7), z = (int) Math.floor(p[2] + 1e-7);
            if (this != world && land.cell(x, y, z) < 0) return null;
            Stuff s = this == world ? found.at(x, y, z) : land.cells.at(x, y, z);
            return s.solid() ? s : null;
        }
        private Stuff at(int x, int y, int z) {
            Stuff s = this == world ? found.at(x, y, z) : land.cell(x, y, z) < 0 ? Stuff.AIR : land.cells.at(x, y, z);
            if (s != Stuff.AIR || others.length == 0) return s;
            x -= ax; y -= ay; z -= az;
            if (x < 0 || y < 0 || z < 0 || x >= aw || y >= ah || z >= ad) return s;
            Stuff q = others[(x * ad + z) * ah + y];
            return q == null ? s : q;
        }
        @Override public int top(int x, int z) { x -= ax; z -= az; return others.length == 0 || x < 0 || z < 0 || x >= aw || z >= ad ? -1 : tops[x * ad + z]; }
        @Override public int high() { return high; }
        // presentation: only what presses. What sucks afterwards takes all of it back by the law's curve, and a craft that was struck would not be seen to move
        @Override public void presses(int o, double push) { if (push > 0) got[o] += push; }
        @Override public Air air(Gas.Land shut, int[] box) { this.box = box; return view = new View(this); }
        @Override public Blown.Bare bare(double kg, int high, double fine) {
            if (this == world) return Blown.Bare.of(kg, high, fine);
            return bare = new Free(this);
        }
    }

    /** The shared air, as one land asks for it: by its own places. */
    private final class View extends Air {
        private final One one;
        private int n;
        private int[] x = new int[256], y = new int[256], z = new int[256];
        private final java.util.HashMap<Long, Integer> known = new java.util.HashMap<>();
        /** By place: whose air is there, up to {@link #LOOKS} places; how many. */
        private int[] who = new int[256 * LOOKS], whose = new int[256 * LOOKS];
        private byte[] many = new byte[256];
        private static final int LOOKS = 8;
        View(One o) { super((a, b, c) -> true, 0, 0, 0, 1, 1, 1); one = o; }
        @Override public int at(int px, int py, int pz) {
            Integer k = known.get(key(px, py, pz));
            if (k != null) return k;
            if (n == x.length) { x = Arrays.copyOf(x, 2 * n); y = Arrays.copyOf(y, 2 * n); z = Arrays.copyOf(z, 2 * n); who = Arrays.copyOf(who, 2 * n * LOOKS); whose = Arrays.copyOf(whose, 2 * n * LOOKS); many = Arrays.copyOf(many, 2 * n); }
            x[n] = px; y[n] = py; z[n] = pz;
            known.put(key(px, py, pz), n);
            if (shared != null) look(n);
            return n++;
        }
        /** @param all else only what had no air before it */
        void look(boolean all) { for (int i = 0; i < n; i++) if (all || many[i] == 0) look(i); }
        private final double[] w = new double[3];
        private void look(int i) {
            many[i] = 0;
            int c = one.land.cell(x[i], y[i], z[i]);
            if (one == world) {
                int p = shared.box[one.at].at(x[i], y[i], z[i]);
                if (p < 0) { add(i, Airs.SKY, one.at); return; }
                if (shared.node(one.at, p) != Airs.SHUT) { add(i, p, one.at); return; }
            } else if (c >= 0 && one.land.holds[c]) { add(i, shared.box[one.at].at(x[i], y[i], z[i]), one.at); return; }
            Stance pose = shared.mid(one.at);
            for (int k = 0; k < LOOKS; k++) {
                pose.world(x[i] + .25 + .5 * (k & 1), y[i] + .25 + .5 * (k >> 1 & 1), z[i] + .25 + .5 * (k >> 2), w);
                int p = shared.place(w[0], w[1], w[2]);
                if (p != Airs.SHUT) add(i, p, shared.ownerLand());
            }
        }
        private void add(int i, int p, int l) { who[i * LOOKS + many[i]] = p; whose[i * LOOKS + many[i]++] = l; }
        void gives(int i, double joules, double kg) {
            if (many[i] == 0) { shared.give(Airs.SKY, one.at, joules, kg); return; }
            for (int k = i * LOOKS, m = k + many[i]; k < m; k++) shared.give(shared.node(whose[k], who[k]), whose[k], joules / many[i], kg / many[i]);
        }
        @Override public double over(int i) {
            if (i < 0 || many[i] == 0) return 0;
            double s = 0;
            for (int k = i * LOOKS, m = k + many[i]; k < m; k++) s += shared.pressure(shared.node(whose[k], who[k]), whose[k]);
            return s / many[i];
        }
        @Override double can(int i) {
            if (i < 0 || many[i] == 0) return Double.MAX_VALUE;
            double least = Double.MAX_VALUE;
            for (int k = i * LOOKS, m = k + many[i]; k < m; k++) least = Math.min(least, shared.can(shared.node(whose[k], who[k]), whose[k]));
            return least;
        }
        @Override void pays(int i, double joules) {
            if (i < 0 || many[i] == 0) { shared.pay(Airs.SKY, one.at, joules); return; }
            for (int k = i * LOOKS, m = k + many[i]; k < m; k++) shared.pay(shared.node(whose[k], who[k]), whose[k], joules / many[i]);
        }
        @Override void opens(int px, int py, int pz) {
            int c = one.land.cell(px, py, pz);
            if (c < 0) return;
            one.land.gone[c] = true;
            opened.add(new int[]{one.at, px, py, pz});
            Integer k = known.get(key(px, py, pz));
            if (k != null) many[k] = 0;
        }
        // all are given, burnt and moved on once, for all lands
        @Override public void give(int i, double joules, double kg) {}
        @Override double burn(double joules) { return joules; }
        @Override public void on(double dt) {}
        @Override public void from(double x, double y, double z) {}
        @Override double energy() { return 0; }
    }

    /** What the charge's gas does in the open at the places of a craft: worked on the world's ground, asked between its blocks. */
    private final class Free extends Blown.Bare {
        private final One one;
        private final Blown.Bare of;
        private final int high, lift;
        private int n;
        private int[] x = new int[256], y = new int[256], z = new int[256], node = new int[256 * 8];
        private float[] part = new float[256 * 8], late = new float[256], values = new float[256];
        private final java.util.HashMap<Long, Integer> known = new java.util.HashMap<>();
        Free(One o) {
            one = o;
            int l = 0;
            while (l < one.c[1] && one.at(one.c[0], l, one.c[2]).natural()) l++;
            lift = l;
            // what the ground sends back from farther off than the gas is worked comes late and weak: it is as if it were that high
            int y = Math.max(0, (int) Math.floor(begins[1]) - Together.this.lift), wide = (int) Math.ceil(5 * Math.cbrt(kg)) + 1;
            high = Math.min(y, wide);
            of = open == null ? open = Blown.Bare.of(kg, high, 1) : open;
        }
        /** From the charge; over the ground, as Blown counts. */
        @Override int at(int px, int py, int pz) {
            px += one.c[0]; pz += one.c[2]; py += lift;
            Integer k = known.get(key(px, py, pz));
            if (k != null) return k;
            if (n == x.length) { x = Arrays.copyOf(x, 2 * n); y = Arrays.copyOf(y, 2 * n); z = Arrays.copyOf(z, 2 * n); node = Arrays.copyOf(node, 16 * n); part = Arrays.copyOf(part, 16 * n); late = Arrays.copyOf(late, 2 * n); values = new float[2 * n]; }
            x[n] = px; y[n] = py; z[n] = pz;
            known.put(key(px, py, pz), n);
            look(n);
            return n++;
        }
        void look() { for (int i = 0; i < n; i++) look(i); }
        private final double[] w = new double[3];
        private void look(int i) {
            (shared == null ? one.land.pose : shared.s.at[one.at]).world(x[i] + .5, y[i] + .5, z[i] + .5, w);
            double a = w[0] - begins[0], b = w[1] - begins[1], c = w[2] - begins[2], f = 1, most = Math.max(Math.max(Math.abs(a), Math.abs(c)), Math.abs(b));
            late[i] = -1;
            // past what was worked it goes on as a ball does, as in Blown
            if (most > of.wide - 1) { f = (of.wide - 1) / most; late[i] = (float) (Math.sqrt(a * a + b * b + c * c) * (1 - f) / Air.SOUND); a *= f; b *= f; c *= f; }
            b += high;
            int p = (int) Math.floor(a + 1e-9), q = (int) Math.floor(b + 1e-9), r = (int) Math.floor(c + 1e-9);
            double fx = Math.max(0, a - p), fy = Math.max(0, b - q), fz = Math.max(0, c - r);
            for (int k = 0; k < 8; k++) {
                int m = of.at(p + (k & 1), q + (k >> 1 & 1), r + (k >> 2));
                node[8 * i + k] = Math.max(0, m);
                part[8 * i + k] = m < 0 ? 0 : (float) (f * ((k & 1) == 0 ? 1 - fx : fx) * ((k >> 1 & 1) == 0 ? 1 - fy : fy) * ((k >> 2) == 0 ? 1 - fz : fz));
            }
        }
        @Override float[] at(int step) {
            float[] v = of.at(step);
            for (int i = 0; i < n; i++) {
                double s = 0;
                for (int k = 8 * i; k < 8 * i + 8; k++) if (part[k] != 0) s += part[k] * (late[i] < 0 ? v[node[k]] : of.then(now - late[i], node[k]));
                values[i] = (float) s;
            }
            return values;
        }
    }
    private static long key(int x, int y, int z) { return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL; }
}
