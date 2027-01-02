package ua.zentix.destruction.law;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What charges of one moment take of all that is built round them, by the law in which front, air and solid are worked together ({@link Village}). This is the only way from the game into it: a land and its charges go in, blocks
 * with their moments come out, one event after another and each on a thread of its own, if there are any. What is built and what is land is said here ({@link #built}) until the law says it itself.
 */
public final class Ruin {
    /**
     * @param x y z the open block it lies in
     * @param hole  blocks it has cut by touch ({@link Opening}) or flown through, {@link #key}: gone from the first instant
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

    private final Village village;
    private final Set<Long> hole = new HashSet<>();
    private final int low;

    /** As the game packs a place: x, z 26 bits, y 12. */
    public static long key(int x, int y, int z) {
        return (x & 0x3FFFFFFL) << 38 | (z & 0x3FFFFFFL) << 12 | y & 0xFFFL;
    }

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
        village = new Village(new Lifted(world, low), lifted, of, Village.LINK, 1);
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

    /** How far from a charge blocks are looked for: where its front breaks no pane any more, or as far as the law follows it. */
    public static int reach(double kg) {
        return Math.min(60, OneFront.reach(kg, true));
    }

    /**
     * All that is built and that the charges may reach: what hangs together with a block near enough, as far as {@code box} goes (x, y, z of its lowest and highest corner). Soil and rock are land and are not among them; nor is what
     * grows or lies about by itself, a tree, grass, a torch on a rock: that is no building, and a wood would be one of a hundred thousand blocks.
     */
    public static List<int[]> built(Cells world, List<Charge> charges, int[] box) {
        List<int[]> all = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<int[]> next = new ArrayDeque<>();
        for (Charge c : charges) {
            int r = reach(c.kg);
            for (int x = Math.max(box[0], c.x - r); x <= Math.min(box[3], c.x + r); x++) for (int z = Math.max(box[2], c.z - r); z <= Math.min(box[5], c.z + r); z++) for (int y = Math.max(box[1], c.y - r); y <= Math.min(box[4], c.y + r); y++) {
                long dx = x - c.x, dy = y - c.y, dz = z - c.z;
                if (dx * dx + dy * dy + dz * dz > (long) r * r || !made(world.at(x, y, z)) || !seen.add(key(x, y, z))) continue;
                List<int[]> one = new ArrayList<>();
                boolean building = false;
                next.add(new int[]{x, y, z});
                while (!next.isEmpty()) {
                    int[] p = next.poll();
                    one.add(p);
                    Stuff s = world.at(p[0], p[1], p[2]);
                    building |= s.solid() && !s.name().equals("log");
                    for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = -1; k <= 1; k++) {
                        int a = p[0] + i, b = p[1] + j, d = p[2] + k;
                        if (a < box[0] || b < box[1] || d < box[2] || a > box[3] || b > box[4] || d > box[5] || !made(world.at(a, b, d)) || !seen.add(key(a, b, d))) continue;
                        next.add(new int[]{a, b, d});
                    }
                }
                if (building) all.addAll(one);
            }
        }
        return all;
    }

    private static boolean made(Stuff s) {
        return s.form() != Stuff.Form.VOID && !s.natural() && s != Stuff.UNKNOWN;
    }

    /** Null: nothing is built there. Any thread. */
    public static Ruin of(Cells world, List<int[]> blocks, List<Charge> charges) {
        return blocks.isEmpty() || charges.isEmpty() ? null : new Ruin(world, blocks, charges);
    }

    /** How many events share no charge: each may be worked on a thread of its own. */
    public int events() {
        return village.many.size();
    }

    /** x, y, z of the lowest and highest block of an event. */
    public int[] box(int event) {
        int[] b = village.events.get(event).box().clone();
        b[1] += low;
        b[4] += low;
        return b;
    }

    /** Works one event to its end. */
    public Answer work(int event) {
        Many m = village.many.get(event);
        for (int i = 0; i < m.s.n; i++) if (!hole.isEmpty() && hole.contains(key(m.s.x[i], m.s.y[i] + low, m.s.z[i]))) m.cut(i);
        // what each face has had is forgotten when the building is asked
        double[] had = new double[m.had.length], most = new double[m.had.length];
        m.seen = h -> {
            System.arraycopy(m.had, 0, had, 0, had.length);
            System.arraycopy(m.most, 0, most, 0, most.length);
        };
        m.on(Double.MAX_VALUE);
        List<Gone> gone = new ArrayList<>();
        for (Blown.Gone g : m.answer()) gone.add(new Gone(g.x(), g.y() + low, g.z(), g.when(), g.fell() ? 0 : m.pace[m.s.at(g.x(), g.y(), g.z())], g.fell()));
        return new Answer(gone, bent(m, had, most));
    }

    /** How far what stands has been strained: by the load it bears now, if it is more than it bore as found, and by how far it has bent under the push and held. Read out of what the law has worked out; it changes none of it. */
    private List<Bent> bent(Many m, double[] had, double[] most) {
        Stand s = m.s;
        long[] now = s.loads(), was = s.bore;
        List<Bent> l = new ArrayList<>();
        for (int i = 0; i < s.n; i++) {
            Stuff of = s.stuff[i];
            if (!s.here[i] || s.ground[i] || !of.solid()) continue;
            double share = 0, bears = of.thickness() * 1000 * 5000 * of.hold().crush() / 30;
            if (now[i] > MORE * was[i] && bears > 0) share = now[i] * G * AT_ONCE / bears;
            for (int k = 0; k < SIDES.length; k++) if (had[6 * i + k] > 0) {
                long a = EvenBreak.press(m.world, s.x[i], s.y[i], s.z[i], most[6 * i + k], had[6 * i + k], k ^ 1);
                if (!EvenBreak.breaks(a)) share = Math.max(share, EvenBreak.strain(a));
            }
            if (share >= CRACKS) l.add(new Bent(s.x[i], s.y[i] + low, s.z[i], Math.min(1, share)));
        }
        return l;
    }
}
