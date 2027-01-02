package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Wave;
import ua.zentix.blast.law.Worn;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stuff;

/**
 * What bursts take of all that is built, by the law that works front, air and solid together ({@link Ruin}). One burst reaches bodies, lights and sounds when it goes off, by {@link Blast}; its blocks follow as soon as the law
 * has answered, and what is built near a player is answered first. Nothing waits in a tick.
 * <p>
 * Bursts handed over in one tick are one question: they are worked together over one copy of the land. A later one within reach of one that is not answered yet waits for that answer, for it finds what the first has left. So
 * what goes follows from the bursts and their ticks, and not from how busy the machine is. Soil and rock, and what grows or lies about by itself, are no buildings: of them {@link Blast} says what goes, as it did.
 */
public final class Bursts {
    /** The developer's switch between the two ways, and the only place that asks for it: {@code -Dzentix.law=new}. Until the new one has passed, the old one is what a player gets. */
    public static boolean on = "new".equals(System.getProperty("zentix.law"));
    /** A block the law says was pushed out slower than this only lets go, m/s. */
    private static final double PUSHED = .5;

    /** @param today what the burst does by {@link Blast}: the blocks of it that are no building, and how those fly that both take */
    record One(Blasts.Waiting w, Vec3 at, Blast today, List<Ruin.Charge> charges, Runnable gone) {}

    /** For tests and the log: what was asked, how much of it was built, what the law takes, s on its threads and s by the clock until the last answer. */
    public record Told(List<Ruin.Charge> charges, LongOpenHashSet built, LongOpenHashSet taken, double first, double last) {}

    /** What has come out of the law and waits for the world's thread. */
    private interface Comes {
        void go();
    }

    private final Blasts blasts;
    private final ServerLevel level;
    private List<One> fresh = new ArrayList<>();
    private final List<Ask> waiting = new ArrayList<>(), running = new ArrayList<>();
    /** The last questions that were answered, for tests. */
    public final List<Told> told = new ArrayList<>();

    Bursts(Blasts blasts, ServerLevel level) {
        this.blasts = blasts;
        this.level = level;
    }

    /** Whether this burst's blocks are the new law's to say. */
    static boolean takes(Blast today, double kg) {
        return on && kg <= Ruin.MOST && today.out > .1 && today.wave.radius() > 0;
    }

    /** One that has gone off in this tick. {@code gone}: told when the last block it takes has left the world. */
    void add(Blasts.Waiting w, Vec3 at, Blast today, BlockWindow window, Runnable gone) {
        List<Ruin.Charge> c = new ArrayList<>();
        List<Long> hole = new ArrayList<>();
        for (int i = 0; i < today.contact.size; i++) hole.add(BlockPos.asLong(today.contact.x[i], today.contact.y[i], today.contact.z[i]));
        if (w.order() != null) for (BlockPos p : w.order().what().pierced()) hole.add(p.asLong());
        BlockPos in = open(window, BlockPos.containing(at));
        c.add(new Ruin.Charge(in.getX(), in.getY(), in.getZ(), today.out, hole));
        if (today.inside != null && today.inside.out > .1) c.add(new Ruin.Charge(Mth.floor(today.inside.x), Mth.floor(today.inside.y), Mth.floor(today.inside.z), today.inside.out, List.of()));
        fresh.add(new One(w, at, today, c, gone));
    }

    /** A charge on a floor or a face may round into it: it lies before it. */
    private static BlockPos open(BlockWindow window, BlockPos p) {
        if (!Matter.of(window.at(p.getX(), p.getY(), p.getZ())).solid()) return p;
        for (BlockPos q : new BlockPos[]{p.above(), p.north(), p.south(), p.east(), p.west(), p.below()}) if (!Matter.of(window.at(q.getX(), q.getY(), q.getZ())).solid()) return q;
        return p;
    }

    public boolean busy() {
        return !fresh.isEmpty() || !waiting.isEmpty() || !running.isEmpty();
    }

    /** Once a tick, when all that goes off in it has: what came out goes into the world, and the next questions are asked. Server thread. */
    void tick(Blasts.Going g) {
        for (List<One> l : apart(fresh)) waiting.add(new Ask(l));
        fresh = new ArrayList<>();
        for (Ask a : running) for (Comes c; (c = a.out.poll()) != null; ) c.go();
        running.removeIf(Ask::over);
        for (int i = 0; i < waiting.size(); i++) {
            Ask a = waiting.get(i);
            // whoever came before it in its reach has to have been answered
            if (running.stream().anyMatch(a::meets) || waiting.subList(0, i).stream().anyMatch(a::meets)) continue;
            waiting.remove(i--);
            a.begin(g);
            running.add(a);
        }
    }

    /** Those that may meet belong together. */
    private static List<List<One>> apart(List<One> all) {
        List<List<One>> l = new ArrayList<>();
        for (One o : all) {
            List<One> mine = new ArrayList<>(List.of(o));
            l.removeIf(q -> q.stream().anyMatch(p -> meet(o, p)) && mine.addAll(q));
            l.add(mine);
        }
        return l;
    }

    private static boolean meet(One a, One b) {
        double far = reach(a) + reach(b);
        return a.at.distanceToSqr(b.at) <= far * far;
    }

    private static int reach(One o) {
        return Ruin.reach(o.today.out);
    }

    /** One question: bursts of one tick that may meet. */
    private final class Ask {
        final List<One> of;
        /** What the law has said, one event after another, for the world's thread. */
        final ConcurrentLinkedQueue<Comes> out = new ConcurrentLinkedQueue<>();
        private BlockWindow.Shot shot;
        private BlockWindow left;
        private final long began = System.nanoTime();
        private double first, last;
        /** Events still worked; -1: how many there are is not known yet. */
        private int events = -1;
        /** By burst: parts that still come or are on their way out of the world. */
        private final Map<One, int[]> parts = new HashMap<>();
        private final LongOpenHashSet taken = new LongOpenHashSet();
        private Land land;

        Ask(List<One> of) {
            of.sort(Comparator.comparingDouble((One o) -> o.at.y).thenComparingDouble(o -> o.at.x).thenComparingDouble(o -> o.at.z));
            this.of = of;
        }

        boolean meets(Ask a) {
            for (One o : of) for (One p : a.of) if (meet(o, p)) return true;
            return false;
        }

        boolean over() {
            return events == 0;
        }

        void begin(Blasts.Going g) {
            BoundingBox box = null;
            for (One o : of) {
                BoundingBox b = new BoundingBox(BlockPos.containing(o.at)).inflatedBy(Wave.FURTHEST + 2);
                box = box == null ? b : new BoundingBox(Math.min(box.minX(), b.minX()), Math.min(box.minY(), b.minY()), Math.min(box.minZ(), b.minZ()), Math.max(box.maxX(), b.maxX()), Math.max(box.maxY(), b.maxY()), Math.max(box.maxZ(), b.maxZ()));
                parts.put(o, new int[]{1});
            }
            BoundingBox all = new BoundingBox(box.minX(), Math.max(box.minY(), level.getMinBuildHeight()), box.minZ(), box.maxX(), Math.min(box.maxY(), level.getMaxBuildHeight() - 1), box.maxZ());
            shot = BlockWindow.shot(level, all);
            left = BlockWindow.without(shot, g.taken());
            Cells cracks = ua.zentix.destruction.api.Destruction.cracked(level, all, Worn.NONE);
            List<Vec3> eyes = level.players().stream().map(p -> p.position()).toList();
            g.last = WorkBudget.background("blast", () -> {
                try {
                    Land l = new Land(left, all, cracks, of);
                    Ruin r = Ruin.of(l.cells, l.built, l.charges);
                    int n = r == null ? 0 : r.events();
                    out.add(() -> starts(l, n));
                    // what is near a player is waited for
                    List<Integer> order = new ArrayList<>();
                    for (int i = 0; i < n; i++) order.add(i);
                    order.sort(Comparator.comparingDouble(i -> away(r.box(i), eyes)));
                    for (int i : order) WorkBudget.background("blast", () -> {
                        try {
                            Ruin.Answer a = r.work(i);
                            out.add(() -> answers(a));
                        } catch (RuntimeException e) {
                            fails(e);
                        }
                        return null;
                    });
                } catch (RuntimeException e) {
                    out.add(() -> starts(null, 1));
                    fails(e);
                }
                return null;
            });
        }

        private void fails(RuntimeException e) {
            BlastMod.LOG.error("The law of bursts has failed at {}: what it had to say there stays as it stands", of.getFirst().at, e);
            out.add(() -> answers(new Ruin.Answer(List.of(), List.of())));
        }

        private static double away(int[] b, List<Vec3> eyes) {
            double d = Double.MAX_VALUE;
            for (Vec3 e : eyes) d = Math.min(d, Math.max(0, Math.max(b[0] - e.x, e.x - b[3])) + Math.max(0, Math.max(b[2] - e.z, e.z - b[5])));
            return d;
        }

        /** What is no building goes at once, but for the ground under one: that waits until it is known whether the building stands. */
        private void starts(@Nullable Land l, int n) {
            land = l;
            events = n;
            first = last = (System.nanoTime() - began) / 1e9;
            if (l != null) for (One o : of) {
                Blast b = new Blast();
                b.told();
                for (int i = 0; i < o.today.size; i++) if (!l.isBuilt(o.today.place[i]) && !l.under(o.today.place[i])) take(b, o.today, i);
                b.contact.clear();
                goes(o, b, true);
            }
            if (n == 0) ends();
        }

        private void take(Blast to, Blast from, int i) {
            long p = from.place[i];
            to.goes(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), from.seconds[i], from.vx[i], from.vy[i], from.vz[i], from.crushed[i]);
        }

        private void answers(Ruin.Answer a) {
            last = (System.nanoTime() - began) / 1e9;
            Map<One, Blast> by = new HashMap<>();
            for (Ruin.Gone g : a.gone()) {
                long p = BlockPos.asLong(g.x(), g.y(), g.z());
                taken.add(p);
                // somebody has changed it meanwhile: it is not what the law was asked about
                if (!shot.current(level, g.x(), g.y(), g.z())) continue;
                One o = whose(g.x(), g.y(), g.z());
                Blast b = by.computeIfAbsent(o, k -> fresh());
                int i = g.fell() ? -1 : land.of.get(o).get(p);
                if (i >= 0) b.goes(g.x(), g.y(), g.z(), g.seconds(), o.today.vx[i], o.today.vy[i], o.today.vz[i], o.today.crushed[i]);
                else if (g.fell() || g.speed() < PUSHED) b.drops(g.x(), g.y(), g.z(), g.seconds());
                else {
                    Vec3 v = new Vec3(g.x() + .5, g.y() + .5, g.z() + .5).subtract(o.at).normalize().scale(g.speed());
                    b.goes(g.x(), g.y(), g.z(), g.seconds(), v.x, v.y, v.z, false);
                }
            }
            for (Ruin.Bent b : a.bent()) by.computeIfAbsent(whose(b.x(), b.y(), b.z()), k -> fresh()).bent.put(BlockPos.asLong(b.x(), b.y(), b.z()), (float) b.share());
            by.forEach((o, b) -> goes(o, b, false));
            if (--events == 0) ends();
        }

        private static Blast fresh() {
            Blast b = new Blast();
            b.told();
            return b;
        }

        /** The ground under what went goes too; whoever waits for a burst's last block is told when all its parts have left the world. */
        private void ends() {
            if (land != null) for (One o : of) {
                Blast b = fresh();
                for (int i = 0; i < o.today.size; i++) if (!land.isBuilt(o.today.place[i]) && land.under(o.today.place[i]) && !land.stands(o.today.place[i], taken)) take(b, o.today, i);
                if (b.size > 0) goes(o, b, false);
            }
            for (One o : of) done(o);
            if (land != null) {
                told.add(new Told(land.charges, land.places, taken, first, last));
                if (told.size() > 16) told.removeFirst();
                if (Trace.on()) Trace.write("ruin", of.getFirst().at, of.size(), land.places.size(), "bursts, built blocks they may reach: the law takes %d; known what is there after %.2f s, the last answer after %.2f s", taken.size(), first, last);
            }
        }

        private void done(One o) {
            if (--parts.get(o)[0] == 0) o.gone.run();
        }

        private void goes(One o, Blast b, boolean first) {
            b.sort();
            parts.get(o)[0]++;
            // what is late goes at once, and the rest keeps its distance from it
            float late = (float) ((System.nanoTime() - began) / 1e9);
            for (int i = 0; i < b.size; i++) b.seconds[i] = Math.max(0, b.seconds[i] - late);
            blasts.goes(level, o.w, first, left, b, () -> done(o));
        }

        /** Of several the one that is nearest by its own size. */
        private One whose(int x, int y, int z) {
            One of = this.of.getFirst();
            double best = Double.MAX_VALUE;
            for (One o : this.of) {
                double d = o.at.distanceToSqr(x + .5, y + .5, z + .5) / Math.pow(o.today.out, 2 / 3.);
                if (d >= best) continue;
                best = d;
                of = o;
            }
            return of;
        }
    }

    /** The copy of the land a question is asked over, and what of it is built. Made off the server's thread. */
    private static final class Land {
        final Cells cells;
        final List<int[]> built;
        final List<Ruin.Charge> charges = new ArrayList<>();
        final LongOpenHashSet places = new LongOpenHashSet();
        /** By burst: where in its own list a place stands. */
        final Map<One, Long2IntOpenHashMap> of = new HashMap<>();

        Land(BlockWindow window, BoundingBox box, Cells cracks, List<One> all) {
            Sections s = new Sections(window, box);
            // translated whole before others read it
            for (int y = box.minY(); y <= box.maxY(); y = (y | 15) + 1) for (int z = box.minZ(); z <= box.maxZ(); z = (z | 15) + 1) for (int x = box.minX(); x <= box.maxX(); x = (x | 15) + 1) s.at(x, y, z);
            cells = Worn.of(s, cracks);
            for (One o : all) {
                charges.addAll(o.charges);
                Long2IntOpenHashMap m = new Long2IntOpenHashMap();
                m.defaultReturnValue(-1);
                for (int i = 0; i < o.today.size; i++) m.put(o.today.place[i], i);
                of.put(o, m);
            }
            built = Ruin.built(cells, charges, new int[]{box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()});
            for (int[] b : built) places.add(BlockPos.asLong(b[0], b[1], b[2]));
        }

        boolean isBuilt(long p) {
            return places.contains(p);
        }

        /** Whether something built stands on this column of ground. */
        boolean under(long p) {
            return places.contains(top(p));
        }

        boolean stands(long p, LongOpenHashSet taken) {
            return !taken.contains(top(p));
        }

        /** The first place over this one that is no ground. */
        private long top(long p) {
            int x = BlockPos.getX(p), y = BlockPos.getY(p) + 1, z = BlockPos.getZ(p);
            for (int k = 0; k < 16; k++, y++) {
                Stuff s = cells.at(x, y, z);
                if (!s.natural()) break;
            }
            return BlockPos.asLong(x, y, z);
        }
    }
}
