package ua.zentix.destruction.law;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import ua.zentix.base.api.Material;
import ua.zentix.laws.front.OneFront;
import org.jetbrains.annotations.Nullable;

/**
 * What charges of one moment take of all that is built round them, by the law in which front, air and solid are worked together ({@link Village}). This is the only way from the game into it: a land and its charges go in, blocks
 * with their moments come out, one event after another and each on a thread of its own, if there are any. The stuffs of the land are {@link Stuff#even}. What is built and what is land is said here ({@link #built}) until the law says it itself.
 */
public final class Ruin {
    /**
     * @param x y z the open block it lies in
     * @param hole  blocks it has cut by touch ({@link Opening}) or flown through, {@link Places#key}: gone from the first instant
     */
    public record Charge(int x, int y, int z, double kg, Collection<Long> hole) {}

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

    private final Cells world;
    private final List<Village.Event> events;
    /** Where more than one charge has to do with an event; null: nowhere. */
    private final Village village;
    private final Set<Long> hole = new HashSet<>();
    private final int low;

    private Ruin(Cells world, List<int[]> blocks, List<Charge> charges) {
        // the law counts from a floor under which all is ground
        int floor = Integer.MAX_VALUE;
        for (int[] b : blocks) floor = Math.min(floor, b[1]);
        for (Charge c : charges) floor = Math.min(floor, c.y);
        low = floor;
        List<int[]> lifted = new ArrayList<>(blocks.size());
        for (int[] b : blocks) lifted.add(new int[]{b[0], b[1] - low, b[2]});
        List<Many.Charge> of = new ArrayList<>();
        for (Charge c : charges) {
            of.add(new Many.Charge(c.x, c.y - low, c.z, c.kg, 0));
            hole.addAll(c.hole);
        }
        this.world = new Lifted(world, low);
        events = Village.events(lifted, of, Village.LINK).stream().filter(e -> !e.all().isEmpty()).toList();
        village = events.stream().anyMatch(e -> !alone(e)) ? new Village(this.world, lifted, of, Village.LINK, 1) : null;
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
        return Math.min(60, OneFront.reach(kg, true));
    }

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
            for (int i = 0; r != null && i < r.events(); i++) r.work(i);
        }
    }

    /** Whoever has craft standing in what is built: they are asked with it, over one air ({@link Together}). {@code world} is counted from {@code low} up, as its blocks and the charge are. */
    public interface Beside {
        Together begin(Cells world, int low, List<int[]> blocks, int x, int y, int z, double kg);

        /** It has gone on. */
        void told(Together t, boolean over);
    }

    /** Whether craft can be asked with this event: one charge, whose gas comes there. */
    public boolean takesCraft(int event) {
        return alone(events.get(event));
    }

    /** How many events share no charge: each may be worked on a thread of its own. */
    public int events() {
        return events.size();
    }

    /** x, y, z of the lowest and highest block of an event. */
    public int[] box(int event) {
        int[] b = events.get(event).box().clone();
        b[1] += low;
        b[4] += low;
        return b;
    }

    /**
     * One charge alone with its gas is asked by the law of one charge: that of many stands on an older air (docs/design/laws/laws-two.md) and says something else of it. Where only its front comes there is no air to be worked, and
     * both say the same.
     */
    private static boolean alone(Village.Event e) {
        return e.all().size() == 1 && !e.gas().isEmpty();
    }

    /** One event, to be worked a little at a time among others. One thread at a time. */
    public final class Work {
        private final Village.Event of;
        private Blown one;
        private final @Nullable Beside beside;
        private Together together;
        private Many many;
        private double[] had, most;
        private boolean[] told;
        private double now;
        private boolean over;

        private Work(int event, @Nullable Beside beside) {
            this.beside = beside;
            of = events.get(event);
            if (!alone(of)) many = village.many.get(event);
        }

        /** How far its own clock has come, s after the burst. */
        public double now() {
            return now;
        }

        /** Goes on for so many seconds of its own clock. What the push has taken by then is told in the order it went; what loses its hold, only at the end. */
        public List<Gone> on(double seconds) {
            if (told == null) begin();
            now += seconds;
            over = together != null ? together.on(now) : one != null ? one.on(now) : many.on(now);
            if (together != null) beside.told(together, over);
            List<Gone> l = new ArrayList<>();
            Stand s = stand();
            boolean[] out = one != null ? one.broken : many.out;
            double[] when = one != null ? one.when : many.when, pace = one != null ? one.pace : many.pace;
            for (int i = 0; i < s.n; i++) if (out[i] && !told[i] && !(many != null && many.fell[i])) {
                told[i] = true;
                l.add(new Gone(s.x[i], s.y[i] + low, s.z[i], when[i], pace[i], false));
            }
            l.sort(ORDER);
            return l;
        }

        public boolean over() {
            return over;
        }

        private void begin() {
            if (many == null) {
                Many.Charge c = of.all().getFirst();
                if (beside != null) together = beside.begin(world, low, of.blocks(), c.x(), c.y(), c.z(), c.kg());
                one = together != null ? together.world() : Blown.begin(world, of.blocks(), c.x(), c.y(), c.z(), c.kg());
                had = one.had;
                most = one.most;
            } else {
                // what each face has had is forgotten when the building is asked
                had = new double[many.had.length];
                most = new double[many.had.length];
                many.seen = h -> {
                    System.arraycopy(many.had, 0, had, 0, had.length);
                    System.arraycopy(many.most, 0, most, 0, most.length);
                };
            }
            Stand s = stand();
            told = new boolean[s.n];
            for (int i = 0; i < s.n; i++) if (cut(s, i)) {
                if (one != null) one.cut(i);
                else many.cut(i);
            }
        }

        private Stand stand() {
            return one != null ? one.s : many.s;
        }

        /** When it is {@link #over}: all that has not been told yet, what has lost its hold among it, and what is left strained. */
        public Answer rest() {
            List<Gone> l = new ArrayList<>();
            Stand s = stand();
            double[] pace = one != null ? one.pace : many.pace;
            for (Blown.Gone g : one != null ? one.answer() : many.answer()) {
                int i = s.at(g.x(), g.y(), g.z());
                if (!told[i]) l.add(new Gone(g.x(), g.y() + low, g.z(), g.when(), g.fell() ? 0 : pace[i], g.fell()));
            }
            return new Answer(l, bent(s, one != null ? one.t : many.world, had, most));
        }
    }

    private static final Comparator<Gone> ORDER = Comparator.comparingDouble(Gone::seconds).thenComparingInt(Gone::y).thenComparingInt(Gone::x).thenComparingInt(Gone::z);

    public Work begin(int event) {
        return begin(event, null);
    }

    /** @param beside craft asked with it, if it {@link #takesCraft}; null: none */
    public Work begin(int event, @Nullable Beside beside) {
        return new Work(event, beside);
    }

    /** Works one event to its end, at once. */
    public Answer work(int event) {
        Work w = begin(event);
        List<Gone> all = new ArrayList<>(w.on(Double.MAX_VALUE));
        Answer a = w.rest();
        all.addAll(a.gone);
        all.sort(ORDER);
        return new Answer(all, a.bent);
    }

    private boolean cut(Stand s, int i) {
        return !hole.isEmpty() && hole.contains(Places.key(s.x[i], s.y[i] + low, s.z[i]));
    }

    /** How far what stands has been strained: by the load it bears now, if it is more than it bore as found, and by how far it has bent under the push and held. Read out of what the law has worked out; it changes none of it. */
    private List<Bent> bent(Stand s, Cells world, double[] had, double[] most) {
        long[] now = s.loads(), was = s.bore;
        List<Bent> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) {
            Stuff of = s.stuff[i];
            if (!s.here[i] || s.ground[i] || !of.solid()) continue;
            double share = 0, bears = of.thickness() * 1000 * 5000 * of.hold().crush() / 30;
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
