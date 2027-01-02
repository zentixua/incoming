package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import ua.zentix.base.api.Material;
import ua.zentix.laws.front.OneFront;

/**
 * What charges, of one moment or several, take of all that is built round them, by the law in which front, air and solid are worked together ({@link Village}). This is the only way from the game into it: a land and its charges go in, blocks
 * with their moments come out, one event after another and each on a thread of its own, if there are any. The stuffs of the land are {@link Stuff#even}. What is built and what is land is said here ({@link #built}) until the law says it itself.
 */
public final class Ruin {
    /**
     * @param x y z the open block it lies in
     * @param hole  blocks it has cut by touch ({@link Opening}) or flown through, {@link Places#key}: gone from its first instant
     * @param at    when it goes off, s after the first
     */
    public record Charge(int x, int y, int z, double kg, Collection<Long> hole, double at) {
        public Charge(int x, int y, int z, double kg, Collection<Long> hole) {
            this(x, y, z, kg, hole, 0);
        }
    }

    /** What stands and is strained: it wears cracks. */
    public record Bent(int x, int y, int z, double share) {}

    /** @param seconds after the burst; {@code speed}: with which it was pushed out, m/s; {@code fell}: it lost its hold, nothing pushed it */
    public record Gone(int x, int y, int z, double seconds, double speed, boolean fell) {}

    /** One event's answer: what it takes, in the order it goes, and what of the rest is strained. */
    public record Answer(List<Gone> gone, List<Bent> bent) {}

    /** More than this the gas of a charge among walls has not been run with (docs/design/laws/foundation.md, section 10): its air would be hundreds of thousands of blocks. */
    public static final double MOST = 1000;
    /** Share of its strength from which a block shows cracks: the least the game draws. */
    private static final double CRACKS = .2;
    /** What the law takes for more than a block bore as found, and how it counts a load that comes at once ({@code Stand.posts}). */
    private static final double MORE = 1.15, AT_ONCE = 2, G = 9.81;
    private static final int[][] SIDES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};

    private final Village village;
    private final Cells world;
    private final int low;
    /** Which of the {@link Village#moments} all events are worked up to now, and how many have come to the next: what each has left by then is the land the later fronts go through, so none goes past it before all are there. */
    private volatile int stage;
    private int there, done;

    private Ruin(Cells world, List<int[]> blocks, List<Charge> charges) {
        // the law counts from a floor under which all is ground
        int floor = Integer.MAX_VALUE;
        for (int[] b : blocks) floor = Math.min(floor, b[1]);
        for (Charge c : charges) floor = Math.min(floor, c.y);
        low = floor;
        List<int[]> lifted = new ArrayList<>(blocks.size());
        for (int[] b : blocks) lifted.add(new int[]{b[0], b[1] - low, b[2]});
        List<Many.Charge> of = new ArrayList<>();
        for (Charge c : charges) of.add(new Many.Charge(c.x, c.y - low, c.z, c.kg, c.at, c.hole.stream().map(p -> new Many.At((int) (p >> 38), (int) (p << 52 >> 52) - low, (int) (p << 26 >> 38))).toList()));
        this.world = new Lifted(world, low);
        village = new Village(this.world, lifted, of, Village.LINK, 1);
        village.comes(village.moments[0]);
    }

    /** The land as the law counts it. */
    private record Lifted(Cells world, int low) implements Cells {
        @Override
        public Stuff at(int x, int y, int z) {
            return world.at(x, y + low, z);
        }

        @Override
        public double strain(int x, int y, int z) {
            return world.strain(x, y + low, z);
        }

        @Override
        public boolean loosened(int x, int y, int z) {
            return world.loosened(x, y + low, z);
        }

        @Override
        public boolean gone(int x, int y, int z) {
            return world.gone(x, y + low, z);
        }
    }

    /** So far round a charge and what is built the law looks at the land, blocks: the air it works, and the first cells beside a front. */
    public static int edge(double kg) {
        return 8 + (int) Math.ceil(Blown.EDGE * Math.cbrt(kg));
    }

    /** How far from a charge blocks are looked for: where its front breaks no pane any more, or as far as the law follows it. */
    public static int reach(double kg) {
        return Math.min(FAR, OneFront.reach(kg, true));
    }

    /** Whether that is as far as it breaks anything: of a greater one the panes farther off are somebody else's to say. */
    public static boolean whole(double kg) {
        return OneFront.reach(kg, true) <= FAR;
    }

    private static final int FAR = 60;

    /** Land that knows whole cubes of 16 without a block in them. */
    public interface Land extends Cells {
        boolean empty(int x, int y, int z);
    }

    /**
     * All that is built and that the charges may reach: what hangs together with a block near enough, as far as {@code box} goes (x, y, z of its lowest and highest corner). Soil and rock are land and are not among them; nor is what
     * grows or lies about by itself, a tree, grass, a torch on a rock: that is no building, and a wood would be one of a hundred thousand blocks. A tree
     * is asked about when a log of it is among {@code touched} ({@link Places#key}).
     */
    public static List<int[]> built(Land world, List<Charge> charges, int[] box, Set<Long> touched) {
        List<int[]> all = new ArrayList<>();
        int wide = box[3] - box[0] + 1, high = box[4] - box[1] + 1, deep = box[5] - box[2] + 1;
        BitSet seen = new BitSet(wide * high * deep);
        List<Ball> balls = new ArrayList<>();
        for (Charge c : charges) balls.add(new Ball(c.x, c.y, c.z, (long) reach(c.kg) * reach(c.kg)));
        for (int y0 = box[1]; y0 <= box[4]; y0 = (y0 | 15) + 1) for (int z0 = box[2]; z0 <= box[5]; z0 = (z0 | 15) + 1) for (int x0 = box[0]; x0 <= box[3]; x0 = (x0 | 15) + 1) {
            if (world.empty(x0, y0, z0)) continue;
            int x0m = x0, y0m = y0, z0m = z0;
            int x1 = Math.min(x0 | 15, box[3]), y1 = Math.min(y0 | 15, box[4]), z1 = Math.min(z0 | 15, box[5]);
            List<Ball> near = balls.stream().filter(b -> b.meets(x0m, y0m, z0m, x1, y1, z1)).toList();
            if (near.isEmpty()) continue;
            for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) for (int x = x0; x <= x1; x++) {
                int at = ((y - box[1]) * deep + z - box[2]) * wide + x - box[0];
                if (seen.get(at) || !made(world.at(x, y, z))) continue;
                boolean in = false;
                for (int i = 0; i < near.size() && !in; i++) in = near.get(i).meets(x, y, z, x, y, z);
                if (!in) continue;
                // the list is its own queue
                List<int[]> one = new ArrayList<>();
                boolean building = false;
                seen.set(at);
                one.add(new int[]{x, y, z});
                for (int q = 0; q < one.size(); q++) {
                    int[] p = one.get(q);
                    Stuff s = world.at(p[0], p[1], p[2]);
                    building |= s.solid() && (!s.name().equals("log") || !touched.isEmpty() && touched.contains(Places.key(p[0], p[1], p[2])));
                    for (int b = Math.max(box[1], p[1] - 1); b <= Math.min(box[4], p[1] + 1); b++) for (int d = Math.max(box[2], p[2] - 1); d <= Math.min(box[5], p[2] + 1); d++) for (int a = Math.max(box[0], p[0] - 1); a <= Math.min(box[3], p[0] + 1); a++) {
                        int n = ((b - box[1]) * deep + d - box[2]) * wide + a - box[0];
                        if (seen.get(n) || !made(world.at(a, b, d))) continue;
                        seen.set(n);
                        one.add(new int[]{a, b, d});
                    }
                }
                if (building) all.addAll(one);
            }
        }
        return all;
    }

    /** As far as a charge reaches, {@code far} squared. */
    private record Ball(int cx, int cy, int cz, long far) {
        boolean meets(int x0, int y0, int z0, int x1, int y1, int z1) {
            long x = Math.max(0, Math.max(x0 - cx, cx - x1)), y = Math.max(0, Math.max(y0 - cy, cy - y1)), z = Math.max(0, Math.max(z0 - cz, cz - z1));
            return x * x + y * y + z * z <= far;
        }
    }

    /** What never breaks, bedrock or a place that is not known, bears what stands on it as the land does. */
    private static boolean made(Stuff s) {
        return s.form() != Stuff.Form.VOID && s.form() != Stuff.Form.FIRM && !s.natural();
    }

    /** Null: nothing is built there. Any thread. */
    public static Ruin of(Cells world, List<int[]> blocks, List<Charge> charges) {
        return blocks.isEmpty() || charges.isEmpty() ? null : new Ruin(world, blocks, charges);
    }

    /**
     * Asks the law about made-up houses for some seconds, off the server's thread at its start: the first burst of a world would else wait for the compiler as long as for the law. Houses of several stuffs, charges inside and
     * outside and two at once: what the compiler has not met here it would compile again.
     */
    public static void warm(long until) {
        Stuff[] stuff = {Stuff.of(Material.BOARDS, 1).even(), Stuff.of(Material.BRICK, 1).even(), Stuff.of(Material.CONCRETE, 1).even(), Stuff.of(Material.GLASS, 1).even(), Stuff.of(Material.SOIL, 1).even()};
        for (int k = 0; System.nanoTime() < until; k++) {
            Stuff wall = stuff[k % 3], floor = stuff[(k + 1) % 3], pane = stuff[3];
            Land land = new Land() {
                @Override
                public Stuff at(int x, int y, int z) {
                    if (y < 0) return stuff[4];
                    if (x < 0 || z < 0 || x > 12 || z > 8 || y > 7) return Stuff.AIR;
                    if (y % 4 == 3) return floor;
                    return x != 0 && z != 0 && x != 12 && z != 8 && x != 6 ? Stuff.AIR : y % 4 == 1 && x % 3 == 2 ? pane : x == 6 && z == 4 ? Stuff.AIR : wall;
                }

                @Override
                public boolean empty(int x, int y, int z) {
                    return false;
                }
            };
            List<Charge> c = new ArrayList<>(List.of(new Charge(3, 0, k % 2 == 0 ? 4 : -3, new double[]{1, 4, 8, 19.2}[k % 4], List.of())));
            if (k % 3 == 2) c.add(new Charge(9, 4, 4, 4, List.of()));
            Ruin r = of(land, built(land, c, new int[]{-30, -4, -30, 40, 30, 40}, Set.of()), c);
            if (r != null) r.work();
        }
    }

    /** How many events share no charge: each may be worked on a thread of its own. */
    public int events() {
        return village.events.size();
    }

    /** x, y, z of the lowest and highest block of an event. */
    public int[] box(int event) {
        int[] b = village.events.get(event).box().clone();
        b[1] += low;
        b[4] += low;
        return b;
    }

    /** One event, to be worked a little at a time among others. One thread at a time. */
    public interface Work {
        /** How far its own clock has come, s after the burst. */
        double now();

        /** Goes on for so many seconds of its own clock. What the push has taken by then is told in the order it went; what loses its hold, only at the end. */
        List<Gone> on(double seconds);

        boolean over();

        /** It has come to the moment of a later charge, and another event has not yet: there is nothing to do for it. */
        boolean waits();

        /** The law has failed here: the others do not wait for it. */
        void fails();

        /** When it is {@link #over}: all that has not been told yet, what has lost its hold among it, and what is left strained. */
        Answer rest();
    }

    /** Whoever has craft standing in what is built: they are asked with it, over one air ({@link Together}). {@code world} is counted from {@code low} up, as its blocks and the charge are. */
    public interface Beside {
        Together begin(Cells world, int low, List<int[]> blocks, int x, int y, int z, double kg);

        /** It has gone on. */
        void told(Together t, boolean over);

        void failed(Throwable e);
    }

    /** Whether craft can be asked with this event: there is one charge, and its gas comes there. */
    public boolean takesCraft(int event) {
        Village.Event e = village.events.get(event);
        return village.moments.length == 1 && e.all().size() == 1 && !e.gas().isEmpty();
    }

    /** An event with craft in it, if it {@link #takesCraft}: in place of {@link #begin(int)}. Its one charge is asked by {@link Blown}, which is the law that knows of several lands. */
    public Work begin(int event, Beside beside) {
        return new Manned(village.events.get(event), beside);
    }

    private final class Manned implements Work {
        private final Village.Event of;
        private final Beside beside;
        private final List<Gone> cut = new ArrayList<>();
        private Together all;
        private Blown one;
        private boolean[] told;
        private double now;
        private boolean over;

        Manned(Village.Event of, Beside beside) {
            this.of = of;
            this.beside = beside;
        }

        @Override
        public double now() {
            return now;
        }

        private void begin() {
            Many.Charge c = of.all().getFirst();
            // what the charge has cut by touch is gone before front and gas come
            Set<Long> hole = new java.util.HashSet<>();
            for (Many.At p : c.cut()) hole.add(Places.key(p.x(), p.y(), p.z()));
            List<int[]> blocks = new ArrayList<>();
            for (int[] b : of.blocks()) {
                if (hole.contains(Places.key(b[0], b[1], b[2]))) cut.add(new Gone(b[0], b[1] + low, b[2], 0, 0, false));
                else blocks.add(b);
            }
            all = beside.begin(hole.isEmpty() ? world : (x, y, z) -> hole.contains(Places.key(x, y, z)) ? Stuff.AIR : world.at(x, y, z), low, blocks, c.x(), c.y(), c.z(), c.kg());
            one = all.world();
            told = new boolean[one == null ? 0 : one.s.n];
        }

        @Override
        public List<Gone> on(double seconds) {
            List<Gone> l = new ArrayList<>();
            if (all == null) {
                begin();
                l.addAll(cut);
            }
            now += seconds;
            over = all.on(now);
            beside.told(all, over);
            for (int i = 0; i < told.length; i++) if (one.broken[i] && !told[i]) {
                told[i] = true;
                l.add(new Gone(one.s.x[i], one.s.y[i] + low, one.s.z[i], one.when[i], one.pace[i], false));
            }
            l.sort(ORDER);
            return l;
        }

        @Override
        public boolean over() {
            return over;
        }

        @Override
        public boolean waits() {
            return false;
        }

        @Override
        public void fails() {
            if (!over) beside.failed(new IllegalStateException("the law has failed"));
            over = true;
        }

        @Override
        public Answer rest() {
            List<Gone> l = new ArrayList<>();
            if (one == null) return new Answer(l, List.of());
            for (Blown.Gone g : one.answer()) {
                int i = one.s.at(g.x(), g.y(), g.z());
                if (!told[i]) l.add(new Gone(g.x(), g.y() + low, g.z(), g.when(), g.fell() ? 0 : one.pace[i], g.fell()));
            }
            return new Answer(l, bent(one.s, one.t, one.had, one.most));
        }
    }

    private final class Event implements Work {
        private final Many of;
        private final boolean[] told;
        private double now;
        private boolean over, arrived;
        private int mine;

        private Event(int event) {
            of = village.many.get(event);
            told = new boolean[of.s.n];
        }

        @Override
        public double now() {
            return now;
        }

        @Override
        public List<Gone> on(double seconds) {
            if (mine < stage) {
                mine = stage;
                arrived = false;
            }
            double to = village.after(village.moments[mine]);
            now = Math.min(now + seconds, to);
            over = of.on(now);
            List<Gone> l = new ArrayList<>();
            Stand s = of.s;
            for (int i = 0; i < s.n; i++) if (of.out[i] && !told[i] && !of.fell[i]) {
                told[i] = true;
                l.add(new Gone(s.x[i], s.y[i] + low, s.z[i], of.when[i], of.pace[i], false));
            }
            l.sort(ORDER);
            // last: from here on another event's thread may change what this one has lost
            if (over || now >= to) arrives(over);
            return l;
        }

        @Override
        public boolean over() {
            return over;
        }

        @Override
        public boolean waits() {
            return arrived && mine == stage;
        }

        @Override
        public void fails() {
            if (!over) arrives(true);
            over = true;
        }

        private void arrives(boolean over) {
            arrived = true;
            synchronized (Ruin.this) {
                if (over) done++;
                else there++;
                next();
            }
        }

        @Override
        public Answer rest() {
            List<Gone> l = new ArrayList<>();
            for (Blown.Gone g : of.answer()) {
                int i = of.s.at(g.x(), g.y(), g.z());
                if (!told[i]) l.add(new Gone(g.x(), g.y() + low, g.z(), g.when(), g.fell() ? 0 : of.pace[i], g.fell()));
            }
            return new Answer(l, bent(of.s, of.world, of.had, of.most));
        }
    }

    private static final Comparator<Gone> ORDER = Comparator.comparingDouble(Gone::seconds).thenComparingInt(Gone::y).thenComparingInt(Gone::x).thenComparingInt(Gone::z);

    public Work begin(int event) {
        return new Event(event);
    }

    /** With the lock: all that still go on are at the next moment, so it comes. */
    private void next() {
        if (there == 0 || there + done < events()) return;
        there = 0;
        try {
            village.comes(village.moments[stage + 1]);
        } finally {
            // if the law has failed there the others go on all the same, or they would wait for ever
            stage++;
        }
    }

    /** Works all events to their end, at once: the answer of each. */
    public List<Answer> work() {
        List<Work> all = new ArrayList<>();
        List<List<Gone>> gone = new ArrayList<>();
        for (int i = 0; i < events(); i++) {
            all.add(begin(i));
            gone.add(new ArrayList<>());
        }
        for (boolean more = true; more; ) {
            more = false;
            for (int i = 0; i < all.size(); i++) if (!all.get(i).over()) {
                more = true;
                if (!all.get(i).waits()) gone.get(i).addAll(all.get(i).on(Double.MAX_VALUE));
            }
        }
        List<Answer> l = new ArrayList<>();
        for (int i = 0; i < all.size(); i++) {
            Answer a = all.get(i).rest();
            gone.get(i).addAll(a.gone);
            gone.get(i).sort(ORDER);
            l.add(new Answer(gone.get(i), a.bent));
        }
        return l;
    }

    /** How far what stands has been strained: by the load it bears now, if it is more than it bore as found, and by how far it has bent under the push and held. Read out of what the law has worked out; it changes none of it. */
    private List<Bent> bent(Stand s, Cells world, double[] had, double[] most) {
        long[] now = s.loads(), was = s.bore;
        List<Bent> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) {
            Stuff m = s.stuff[i];
            if (!s.here[i] || s.ground[i] || !m.solid()) continue;
            double share = 0, bears = m.thickness() * 1000 * 5000 * m.hold().crush() / 30;
            if (now[i] > MORE * was[i] && bears > 0) share = now[i] * G * AT_ONCE / bears;
            for (int k = 0; k < SIDES.length; k++) if (had[6 * i + k] > 0) {
                long a = Break.press(world, s.x[i], s.y[i], s.z[i], most[6 * i + k], had[6 * i + k], k ^ 1);
                if (!Break.breaks(a)) share = Math.max(share, Break.strain(a));
            }
            if (share >= CRACKS) l.add(new Bent(s.x[i], s.y[i] + low, s.z[i], Math.min(1, share)));
        }
        return l;
    }
}
