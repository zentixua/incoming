package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.law.Worn;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;

/**
 * Charges of one moment or several and the land round them, asked of the law of bursts ({@link Ruin}). It is named by nothing but what its answer hangs on ({@link Land#same}), so one that was asked while the fuse still burned is the answer
 * of the burst itself if the land is the same then. Made off the server's thread.
 */
final class Question {
    /** What one event has said in one go. {@code late}: behind its own moment when it was known, s; of each block. */
    record Part(List<Ruin.Gone> gone, List<Ruin.Bent> bent, double far, long at) {}

    final Land land;
    private final List<Job> jobs = new ArrayList<>();
    private final List<Part> said = new ArrayList<>();
    private int left;
    /** When it goes off or went off, by {@link System#nanoTime}. */
    private volatile long moment;
    private volatile boolean ahead, dropped;
    private boolean claimed;

    /** Craft stand in what is asked, and are asked with it. */
    final boolean craft;

    Question(Land land, List<Vec3> eyes, long moment, boolean ahead) {
        this(land, eyes, moment, ahead, null);
    }

    /** A burst beside craft: if they are near a building its gas comes to, that building has them, else they are begun alone. */
    Question(Land land, List<Vec3> eyes, long moment, Aboard craft) {
        this(land, eyes, moment, false, craft);
    }

    private Question(Land land, List<Vec3> eyes, long moment, boolean ahead, @Nullable Aboard aboard) {
        this.land = land;
        this.moment = moment;
        this.ahead = ahead;
        Ruin r = Ruin.of(land.cells, land.built, land.charges);
        int in = -1;
        for (int i = 0; aboard != null && r != null && in < 0 && i < r.events(); i++) if (r.takesCraft(i) && aboard.near(r.box(i), NEAR)) in = i;
        Ruin.Beside beside = in < 0 ? null : aboard.with();
        craft = beside != null;
        if (aboard != null && !craft) aboard.alone();
        for (int i = 0; r != null && i < r.events(); i++) jobs.add(new Job(i == in && craft ? r.begin(i, beside) : r.begin(i), away(r.box(i), eyes)));
        left = jobs.size();
    }

    /** Blocks between a craft and a building that share their air. */
    static final double NEAR = 2;

    void begin() {
        Crew.add(jobs);
    }

    /** The burst is there and takes this answer; false: it has been let go, or another has it. */
    synchronized boolean claim(long moment) {
        if (dropped || claimed) return false;
        claimed = true;
        this.moment = moment;
        ahead = false;
        return true;
    }

    /** Nobody will ask for it any more; one that is claimed goes on. */
    synchronized void drop() {
        dropped = !claimed;
    }

    /** The world it was asked in is gone. */
    void end() {
        dropped = true;
    }

    /** What has been said since the last call; null: that was all. */
    synchronized @Nullable List<Part> next() {
        if (said.isEmpty() && left == 0) return null;
        List<Part> l = List.copyOf(said);
        said.clear();
        return l;
    }

    private synchronized void says(Part p, boolean last) {
        if (!p.gone.isEmpty() || !p.bent.isEmpty()) said.add(p);
        if (last) left--;
    }

    private static double away(int[] b, List<Vec3> eyes) {
        double d = Double.MAX_VALUE;
        for (Vec3 e : eyes) d = Math.min(d, Math.hypot(Math.max(0, Math.max(b[0] - e.x, e.x - b[3] - 1)), Math.max(0, Math.max(b[2] - e.z, e.z - b[5] - 1))));
        return d;
    }

    /** One event of it. */
    final class Job {
        /** Null once it is over: it holds the air it was worked in. */
        private volatile Ruin.@Nullable Work work;
        private final double far;

        Job(Ruin.Work work, double far) {
            this.work = work;
            this.far = far;
        }

        boolean dropped() {
            return dropped;
        }

        int rank() {
            return ahead ? 2 : far <= Crew.NEAR ? 0 : 1;
        }

        boolean waits() {
            Ruin.Work w = work;
            return w != null && w.waits();
        }

        /** The moment its own clock shows: the earlier, the more it is behind. */
        long behind() {
            Ruin.Work w = work;
            return moment + (w == null ? 0 : (long) (w.now() * 1e9));
        }

        /** False: over. */
        boolean works(double seconds) {
            Ruin.Work work = this.work;
            try {
                List<Ruin.Gone> gone = work.on(seconds);
                if (!work.over()) {
                    says(new Part(gone, List.of(), far, System.nanoTime()), false);
                    return true;
                }
                Ruin.Answer a = work.rest();
                List<Ruin.Gone> all = new ArrayList<>(gone);
                all.addAll(a.gone());
                this.work = null;
                says(new Part(all, a.bent(), far, System.nanoTime()), true);
            } catch (Throwable e) {
                this.work = null;
                BlastMod.LOG.error("The law of bursts has failed at {}: what it has not said yet there stays as it stands", land.charges.getFirst(), e);
                says(new Part(List.of(), List.of(), far, System.nanoTime()), true);
                work.fails();
            }
            return false;
        }
    }

    /** A copy of the land, and what of it is built. */
    static final class Land {
        final Cells cells;
        private final Sections sections;
        final List<Ruin.Charge> charges;
        final List<int[]> built;
        final LongOpenHashSet places = new LongOpenHashSet();
        private final float[] strained;

        /** @param touched what the bursts take by {@link ua.zentix.blast.law.Blast}: a tree among it is asked about like a building, for its crown falls */
        Land(Sections read, Cells cracks, List<Ruin.Charge> charges, LongSet touched) {
            sections = read.even();
            cells = Worn.of(sections, cracks);
            this.charges = charges;
            BoundingBox b = read.box;
            built = Ruin.built(sections, charges, new int[]{b.minX(), b.minY(), b.minZ(), b.maxX(), b.maxY(), b.maxZ()}, touched);
            strained = new float[built.size()];
            for (int i = 0; i < strained.length; i++) {
                int[] p = built.get(i);
                places.add(BlockPos.asLong(p[0], p[1], p[2]));
                strained[i] = (float) cells.strain(p[0], p[1], p[2]);
            }
        }

        /** Read whole at once: several threads ask it afterwards. */
        static Sections read(BlockWindow window, BoundingBox box) {
            Sections s = new Sections(window, box);
            s.all();
            return s;
        }

        /**
         * Whether the law would be asked the very same. Of the land only what lies round the charges and all that is built has a say: a chunk that has come into memory beyond it neither stands in the way nor shuts anything in.
         */
        boolean same(Land o) {
            return charges.equals(o.charges) && places.equals(o.places) && Arrays.equals(strained, o.strained) && sections.same(o.sections, said());
        }

        private BoundingBox said() {
            int[] b = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE};
            int edge = 0;
            for (Ruin.Charge c : charges) {
                more(b, c.x(), c.y(), c.z());
                edge = Math.max(edge, Ruin.edge(c.kg()));
            }
            for (int[] p : built) more(b, p[0], p[1], p[2]);
            return new BoundingBox(b[0], b[1], b[2], b[3], b[4], b[5]).inflatedBy(edge);
        }

        private static void more(int[] b, int x, int y, int z) {
            b[0] = Math.min(b[0], x);
            b[1] = Math.min(b[1], y);
            b[2] = Math.min(b[2], z);
            b[3] = Math.max(b[3], x);
            b[4] = Math.max(b[4], y);
            b[5] = Math.max(b[5], z);
        }

        boolean isBuilt(long p) {
            return places.contains(p);
        }

        /** The first place over this one that is no ground. */
        long top(long p) {
            int x = BlockPos.getX(p), y = BlockPos.getY(p) + 1, z = BlockPos.getZ(p);
            for (int k = 0; k < 16; k++, y++) {
                Stuff s = cells.at(x, y, z);
                if (!s.natural()) break;
            }
            return BlockPos.asLong(x, y, z);
        }
    }
}
