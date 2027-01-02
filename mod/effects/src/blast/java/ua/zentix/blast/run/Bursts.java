package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Function;
import java.util.function.ToIntFunction;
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
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.law.Blast;
import ua.zentix.blast.law.Wave;
import ua.zentix.blast.law.Worn;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Ruin;
import ua.zentix.destruction.law.Stream;

/**
 * What bursts take of all that is built, by the law that works front, air and solid together ({@link Ruin}). One burst reaches bodies, lights and sounds when it goes off, by {@link Blast}; its blocks follow as soon as the law
 * has answered, and what is built near a player is answered first. Nothing waits in a tick.
 * <p>
 * Bursts handed over in one tick are one question: they are worked together over one copy of the land. A later one within reach of one that is not answered yet waits for that answer, for it finds what the first has left; and
 * all that wait for the same answer are then one question again, each at its own moment: a chain of a thousand TNT is a few questions, not one for each of its ticks. Soil and rock, and what grows or lies about by itself, are no buildings: of them {@link Blast} says what goes, as it did.
 */
public final class Bursts {
    /** The developer's switch between the two ways, and the only place that asks for it: {@code -Dzentix.law=new}. Until the new one has passed, the old one is what a player gets. */
    public static boolean on = "new".equals(System.getProperty("zentix.law"));
    /** A block the law says was pushed out slower than this only lets go, m/s. */
    private static final double PUSHED = .5;

    /** @param today what the burst does by {@link Blast}: the blocks of it that are no building, and how those fly that both take */
    record One(Blasts.Waiting w, Vec3 at, Blast today, List<Ruin.Charge> charges, int reach, Runnable gone, int tick, long moment, @Nullable Aboard craft) {}

    /** For tests and the log: what was asked, how much of it was built, what the law takes, s on its threads and s by the clock until the last answer. */
    public record Told(List<Ruin.Charge> charges, LongOpenHashSet built, LongOpenHashSet taken, double first, double last, List<Late> parts, boolean ahead) {}

    /** One block: how far its event is from the nearest player, blocks, and how long after its own moment it was known to go, s. */
    public record Late(double far, double seconds) {}

    /** A burst that is known before it comes: where, and how strong. */
    record Fore(Vec3 at, double kg, @Nullable Detonation what, int reach) {
        Fore(Vec3 at, double kg, @Nullable Detonation what) {
            this(at, kg, what, Ruin.reach(kg));
        }
    }

    /** A question asked ahead, and until when it may still be of use. */
    private static final class Early {
        /** Who has said it; null: fuses of the game. */
        final @Nullable Object who;
        final int due;
        private volatile @Nullable Question question;
        private volatile List<Aboard> craft = List.of();
        /** What the same one said before: good until this one's question is made. */
        private volatile @Nullable Early before;
        private volatile boolean dropped;

        Early(@Nullable Object who, int due) {
            this.who = who;
            this.due = due;
        }

        @Nullable Question question() {
            Question q = question;
            Early b = before;
            return q != null || b == null ? q : b.question();
        }

        List<Aboard> craft() {
            Early b = before;
            return b == null ? craft : b.craft();
        }

        void drop() {
            dropped = true;
            Question q = question();
            if (q != null) q.drop();
            for (Aboard a : craft()) a.drop();
        }
    }

    private static final Comparator<One> ORDER = Comparator.comparingInt(One::tick).thenComparingDouble(o -> o.at.y).thenComparingDouble(o -> o.at.x).thenComparingDouble(o -> o.at.z);

    /** Ticks an answer is kept after its burst should have come. */
    private static final int KEPT = 20;

    private final Blasts blasts;
    private final Gases gases;
    private final ServerLevel level;
    /** The craft round bursts that are about to be handed over: asked with the building they stand in, if there is one. */
    final Map<Blasts.Waiting, Aboard> craft = new IdentityHashMap<>();
    final Fuses fuses;
    private List<One> fresh = new ArrayList<>();
    private final List<Ask> waiting = new ArrayList<>(), running = new ArrayList<>();
    private final List<Early> early = new ArrayList<>();
    /** The last questions that were answered, for tests. */
    public final List<Told> told = new ArrayList<>();

    Bursts(Blasts blasts, ServerLevel level, Gases gases) {
        this.gases = gases;
        this.blasts = blasts;
        this.level = level;
        fuses = new Fuses(level);
    }

    /** Whether this burst's blocks are the new law's to say. */
    static boolean takes(Blast today, double kg) {
        return on && kg <= Ruin.MOST && today.out > .1 && today.wave.radius() > 0;
    }

    /** One that has gone off in this tick. {@code gone}: told when the last block it takes has left the world. */
    void add(Blasts.Waiting w, Vec3 at, Blast today, BlockWindow window, Runnable gone) {
        fresh.add(new One(w, at, today, charges(at, today, (x, y, z) -> Matter.of(window.at(x, y, z)), w.order() == null ? List.of() : w.order().what().pierced()), Ruin.reach(today.out), gone, level.getServer().getTickCount(), System.nanoTime(), craft.remove(w)));
    }

    private static List<Ruin.Charge> charges(Vec3 at, Blast today, Cells cells, List<BlockPos> pierced) {
        List<Ruin.Charge> c = new ArrayList<>();
        List<Long> hole = new ArrayList<>();
        for (int i = 0; i < today.contact.size; i++) hole.add(BlockPos.asLong(today.contact.x[i], today.contact.y[i], today.contact.z[i]));
        for (BlockPos p : pierced) hole.add(p.asLong());
        hole.sort(null);
        BlockPos in = open(cells, BlockPos.containing(at));
        c.add(new Ruin.Charge(in.getX(), in.getY(), in.getZ(), today.out, hole));
        if (today.inside != null && today.inside.out > .1) c.add(new Ruin.Charge(Mth.floor(today.inside.x), Mth.floor(today.inside.y), Mth.floor(today.inside.z), today.inside.out, List.of()));
        return c;
    }

    /** A charge on a floor or a face may round into it: it lies before it. */
    private static BlockPos open(Cells cells, BlockPos p) {
        if (!cells.at(p.getX(), p.getY(), p.getZ()).solid()) return p;
        for (BlockPos q : new BlockPos[]{p.above(), p.north(), p.south(), p.east(), p.west(), p.below()}) if (!cells.at(q.getX(), q.getY(), q.getZ()).solid()) return q;
        return p;
    }

    public boolean busy() {
        return !fresh.isEmpty() || !waiting.isEmpty() || !running.isEmpty();
    }

    /** Once a tick, when all that goes off in it has: what came out goes into the world, and the next questions are asked. Server thread. */
    void tick(Blasts.Going g) {
        if (!on) return;
        for (List<One> l : apart(fresh, One::at, One::reach)) waiting.add(new Ask(l));
        fresh = new ArrayList<>();
        for (Ask a : running) a.tick();
        running.removeIf(Ask::over);
        for (int i = 0; i < waiting.size(); i++) {
            Ask a = waiting.get(i);
            // whoever came before it in its reach has to have been answered
            if (running.stream().anyMatch(a::meets) || waiting.subList(0, i).stream().anyMatch(a::meets)) continue;
            waiting.remove(i--);
            takes(a);
            a.begin(g);
            running.add(a);
        }
        int now = level.getServer().getTickCount();
        fuses.tick().forEach((due, l) -> {
            for (List<Fore> f : apart(l, Fore::at, Fore::reach)) ahead(g, null, f, due);
        });
        for (Said s : said) ahead(g, s.who, List.of(s.what), s.due);
        said.clear();
        early.removeIf(e -> {
            if (now < e.due + KEPT) return false;
            e.drop();
            return true;
        });
    }

    /** All that wait for nothing else than this one, and meet it, go with it. */
    private void takes(Ask a) {
        for (int i = 0; i < waiting.size(); i++) {
            Ask b = waiting.get(i);
            if (!b.meets(a) || !a.fits(b) || running.stream().anyMatch(b::meets) || waiting.subList(0, i).stream().anyMatch(b::meets)) continue;
            waiting.remove(i);
            a.takes(b);
            // who did not meet it before may now
            i = -1;
        }
    }

    /** {@link Detonation#ahead}. */
    void ahead(Object who, Detonation d, Vec3 at, int ticks) {
        said.add(new Said(who, new Fore(at, d.kg(), d), level.getServer().getTickCount() + ticks));
    }

    /** All that was asked of craft before its burst. */
    List<Aboard> aboard() {
        List<Aboard> l = new ArrayList<>();
        for (Early e : early) for (Aboard a : e.craft()) if (!a.dropped()) l.add(a);
        return l;
    }

    /** {@link Detonation#off}. */
    void off(Object who) {
        said.removeIf(s -> s.who.equals(who));
        early.removeIf(e -> {
            if (!who.equals(e.who)) return false;
            e.drop();
            return true;
        });
    }

    /** What is said ahead just now by {@code who}, for tests. */
    public boolean expects(Object who) {
        return said.stream().anyMatch(s -> s.who.equals(who)) || early.stream().anyMatch(e -> who.equals(e.who));
    }

    private record Said(Object who, Fore what, int due) {}

    /** What was said in this tick. */
    private final List<Said> said = new ArrayList<>();

    /** Asks what these will do in so many ticks, over the land as it is now. */
    private void ahead(Blasts.Going g, @Nullable Object who, List<Fore> of, int due) {
        List<Fore> in = new ArrayList<>();
        for (Fore f : of) {
            // TNT beside it goes off with it
            if (f.what != null) {
                in.add(f);
                continue;
            }
            Heap h = Heap.round(blasts.world(level, g, BlockPos.containing(f.at)), BlockPos.containing(f.at));
            if (h.blocks.isEmpty()) in.add(f);
            else return;
        }
        in.sort(Comparator.comparingDouble((Fore f) -> f.at.y).thenComparingDouble(f -> f.at.x).thenComparingDouble(f -> f.at.z));
        // as they lie now: whoever flies at one aims at it where it is, so the place in its frame is right though the craft flies on
        List<@Nullable Crafts> by = new ArrayList<>();
        for (Fore f : in) by.add(Crafts.round(level, f.at, f.kg, f.what == null ? List.of() : f.what.pierced(), Blast.CRATER));
        // one that goes in deep asks for more land
        boolean deep = in.stream().anyMatch(f -> f.what != null && f.what.deep() > 0);
        if (deep && by.stream().allMatch(c -> c == null)) return;
        Early e = new Early(who, due);
        for (Iterator<Early> i = early.iterator(); who != null && i.hasNext(); ) {
            Early o = i.next();
            if (!who.equals(o.who)) continue;
            e.before = o;
            i.remove();
        }
        early.add(e);
        BoundingBox box = box(in, Fore::at);
        BlockWindow left = BlockWindow.without(BlockWindow.shot(level, box), g.taken());
        Cells cracks = Destruction.cracked(level, box, Worn.NONE);
        List<Vec3> eyes = eyes();
        long moment = System.nanoTime() + 50_000_000L * (due - level.getServer().getTickCount());
        WorkBudget.background("blast", () -> {
            try {
                Sections s = Question.Land.read(left, box);
                Cells cells = Worn.of(s, cracks);
                List<Ruin.Charge> c = new ArrayList<>();
                LongOpenHashSet touched = new LongOpenHashSet();
                Question old = e.question();
                List<Aboard> had = e.craft(), craft = new ArrayList<>();
                for (int i = 0; i < in.size(); i++) {
                    Fore f = in.get(i);
                    Crafts near = by.get(i);
                    List<BlockPos> through = f.what == null ? List.of() : f.what.pierced();
                    Blast b;
                    if (f.what == null) {
                        b = new Blast();
                        b.run(cells, f.at.x, f.at.y, f.at.z, f.kg, 0, Blasts.grounded(cells, f.at) ? -1 : 0, 0, Blast.CRATER);
                    } else {
                        LongOpenHashSet holes = new LongOpenHashSet();
                        for (BlockPos p : through) holes.add(p.asLong());
                        b = Blasts.count(f.what, f.at, f.kg, Blast.CRATER, left, holes.isEmpty() ? left : BlockWindow.without(left, holes), holes, box, cracks, near != null);
                    }
                    c.addAll(charges(f.at, b, s, through));
                    touched.addAll(LongArrayList.wrap(b.place, b.size));
                    if (near != null) {
                        near.early = had;
                        Aboard a = near.ask(b, cells, f.what == null ? Vec3.ZERO : f.what.way());
                        if (a != null) craft.add(a);
                    }
                    b.free();
                }
                Question.Land l = new Question.Land(s, cracks, c, touched);
                // in a building they are asked with it, when it comes
                if (deep && !l.built.isEmpty()) return null;
                Aboard fresh = old == null || old.craft == null || by.getFirst() == null ? null : by.getFirst().fresh;
                boolean land = deep ? old == null : old != null && old.land.same(l), same = had.equals(craft) && (fresh == null || old.craft.lies(fresh));
                // what was asked with a building is the answer only while both are as they were
                if (e.dropped || land && same) return null;
                if (fresh != null) {
                    craft.clear();
                    craft.add(fresh);
                }
                Question q = null;
                if (deep) craft.forEach(Aboard::alone);
                else {
                    // one burst and its gas: as in Ask
                    Aboard with = craft.size() == 1 && c.size() == 1 ? craft.getFirst() : null;
                    for (Aboard a : craft) if (a != with) a.alone();
                    q = new Question(l, eyes, moment, true, with);
                }
                e.question = q;
                e.craft = craft;
                e.before = null;
                // let go in between
                if (e.dropped || closed) e.drop();
                if (old != null) old.drop();
                for (Aboard a : had) if (!craft.contains(a)) a.drop();
                if (q != null) q.begin();
            } catch (RuntimeException x) {
                BlastMod.LOG.error("A burst at {} could not be asked ahead", in.getFirst().at, x);
            }
            return null;
        });
    }

    /** The world is closed. */
    void end() {
        closed = true;
        for (Early e : early) e.drop();
        craft.clear();
        for (Ask a : running) if (a.question != null) a.question.end();
        early.clear();
        running.clear();
        waiting.clear();
    }

    private volatile boolean closed;

    private List<Vec3> eyes() {
        return level.players().stream().map(p -> p.position()).toList();
    }

    private <T> BoundingBox box(List<T> of, Function<T, Vec3> at) {
        BoundingBox b = BoundingBox.encapsulatingPositions(of.stream().map(o -> BlockPos.containing(at.apply(o))).toList()).orElseThrow().inflatedBy(Wave.FURTHEST + 2);
        return new BoundingBox(b.minX(), Math.max(b.minY(), level.getMinBuildHeight()), b.minZ(), b.maxX(), Math.min(b.maxY(), level.getMaxBuildHeight() - 1), b.maxZ());
    }

    /** Those that may meet belong together. */
    private static <T> List<List<T>> apart(List<T> all, Function<T, Vec3> at, ToIntFunction<T> reach) {
        List<List<T>> l = new ArrayList<>();
        for (T o : all) {
            List<T> mine = new ArrayList<>(List.of(o));
            l.removeIf(q -> q.stream().anyMatch(p -> meet(at.apply(o), reach.applyAsInt(o), at.apply(p), reach.applyAsInt(p))) && mine.addAll(q));
            l.add(mine);
        }
        return l;
    }

    private static boolean meet(Vec3 a, int ra, Vec3 b, int rb) {
        double far = ra + rb;
        return a.distanceToSqr(b) <= far * far;
    }

    /** Bursts of one tick that may meet, and later ones that had to wait together, from their moment until the last of what they take is on its way. */
    private final class Ask {
        final List<One> of;
        private BlockWindow.Shot shot;
        private BlockWindow left;
        /** The moment of the first of them. */
        private final long began;
        private double first, last;
        private CompletableFuture<Question> asked;
        /** Once it has been taken up; {@code index}: by burst, where in its own list a place stands. */
        private Question question;
        private Map<One, Long2IntOpenHashMap> index;
        private boolean over, known;
        /** By burst: parts that still come or are on their way out of the world. */
        private final Map<One, int[]> parts = new IdentityHashMap<>();
        /** By burst: the ground it digs under something built. */
        private final Map<One, Blast> under = new IdentityHashMap<>();
        private final LongOpenHashSet taken = new LongOpenHashSet();
        /** What has gone and when, for those the gas comes to. */
        private final List<Stream.Opens> walls = new ArrayList<>();
        private final List<Late> late = new ArrayList<>();

        Ask(List<One> of) {
            of.sort(ORDER);
            this.of = of;
            began = of.getFirst().moment;
        }

        /** The places of one question are counted in one number ({@link Ruin#built}). */
        boolean fits(Ask later) {
            List<One> all = new ArrayList<>(of);
            all.addAll(later.of);
            BoundingBox b = box(all, One::at);
            return (double) b.getXSpan() * b.getYSpan() * b.getZSpan() < Integer.MAX_VALUE;
        }

        void takes(Ask later) {
            of.addAll(later.of);
            of.sort(ORDER);
        }

        /** s after the first of them, by the world's own clock. */
        private double at(One o) {
            return (o.tick - of.getFirst().tick) * .05;
        }

        boolean meets(Ask a) {
            for (One o : of) for (One p : a.of) if (meet(o.at, o.reach, p.at, p.reach)) return true;
            return false;
        }

        boolean over() {
            return over;
        }

        void begin(Blasts.Going g) {
            for (One o : of) parts.put(o, new int[]{1});
            BoundingBox box = box(of, One::at);
            shot = BlockWindow.shot(level, box);
            left = BlockWindow.without(shot, g.taken());
            Cells cracks = Destruction.cracked(level, box, Worn.NONE);
            List<Vec3> eyes = eyes();
            List<Early> before = List.copyOf(early);
            asked = WorkBudget.background("blast", () -> {
                List<Ruin.Charge> c = new ArrayList<>();
                for (One o : of) for (Ruin.Charge q : o.charges) c.add(new Ruin.Charge(q.x(), q.y(), q.z(), q.kg(), q.hole(), at(o)));
                LongOpenHashSet touched = new LongOpenHashSet();
                for (One o : of) touched.addAll(LongArrayList.wrap(o.today.place, o.today.size));
                Question.Land l = new Question.Land(Question.Land.read(left, box), cracks, c, touched);
                // one burst and its gas: craft in what is built are asked with it. Of several each has its craft alone
                Aboard craft = of.size() == 1 && c.size() == 1 ? of.getFirst().craft : null;
                for (One o : of) if (o.craft != null && o.craft != craft) o.craft.alone();
                if (craft != null && craft.waits()) {
                    // asked before with what is built here: the answer for both, while both are as they were
                    Question q = craft.lies() ? claimed(before, l, craft) : null;
                    if (q != null) {
                        craft.settled();
                        return q;
                    }
                    for (Early e : before) {
                        Question o = e.question();
                        if (o != null && o.craft == craft) o.drop();
                    }
                    craft.again();
                }
                if (craft != null) {
                    Question q = new Question(l, eyes, began, false, craft);
                    if (q.craft != null) {
                        q.begin();
                        return q;
                    }
                }
                Question q = claimed(before, l, null);
                if (q != null) return q;
                q = new Question(l, eyes, began, false, null);
                if (closed) q.end();
                q.begin();
                return q;
            });
            g.last = asked;
        }

        private @Nullable Question claimed(List<Early> before, Question.Land l, @Nullable Aboard craft) {
            for (Early e : before) {
                Question q = e.question();
                if (q == null || q.craft != craft || !q.land.same(l) || !q.claim(began)) continue;
                known = true;
                return q;
            }
            return null;
        }

        void tick() {
            if (question == null) {
                if (!asked.isDone()) return;
                try {
                    question = asked.join();
                } catch (CompletionException | CancellationException e) {
                    BlastMod.LOG.error("The law of bursts could not be asked at {}: what is built there stays as it stands", of.getFirst().at, e);
                    gases.known(of.stream().map(One::w).toList(), of.stream().mapToDouble(this::at).toArray(), List.of());
                    for (One o : of) {
                        if (o.craft != null) o.craft.alone();
                        done(o);
                    }
                    over = true;
                    return;
                }
                if (known) early.removeIf(e -> {
                    if (e.question() != question) return false;
                    // what has been claimed goes on
                    e.drop();
                    return true;
                });
                starts();
            }
            List<Question.Part> l = question.next();
            if (l == null) ends();
            else if (!l.isEmpty()) answers(l);
        }

        /** What is no building goes at once as {@link Blast} has it, but for the ground under one: that waits until it is known whether the building stands. */
        private void starts() {
            first = last = (System.nanoTime() - began) / 1e9;
            index = new IdentityHashMap<>();
            Question.Land land = question.land;
            for (One o : of) {
                Long2IntOpenHashMap m = new Long2IntOpenHashMap();
                m.defaultReturnValue(-1);
                Blast b = part();
                for (int i = 0; i < o.today.size; i++) {
                    long p = o.today.place[i];
                    m.put(p, i);
                    if (!land.isBuilt(p) && land.isBuilt(land.top(p))) b.goes(BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p), o.today.seconds[i], o.today.vx[i], o.today.vy[i], o.today.vz[i], o.today.crushed[i]);
                }
                index.put(o, m);
                under.put(o, b);
                fly.put(o, new float[][]{o.today.vx.clone(), o.today.vy.clone(), o.today.vz.clone()});
                dust.put(o, o.today.crushed.clone());
                float since = (float) at(o);
                for (int i = 0; i < o.today.size; i++) o.today.seconds[i] += since;
                for (int i = 0; i < b.size; i++) b.seconds[i] += since;
                o.today.keep(p -> !land.isBuilt(p) && !land.isBuilt(land.top(p)) && asItWas(p));
                goes(o, o.today, true);
            }
        }

        /** By burst and place in its own list: how a block that both laws take flies, m/s, and whether it is dust. */
        private final Map<One, float[][]> fly = new IdentityHashMap<>();
        private final Map<One, boolean[]> dust = new IdentityHashMap<>();

        /** Nobody has put something else there since the burst. */
        private boolean asItWas(long p) {
            return shot.current(level, BlockPos.getX(p), BlockPos.getY(p), BlockPos.getZ(p));
        }

        private void answers(List<Question.Part> l) {
            last = (System.nanoTime() - began) / 1e9;
            Map<One, Blast> by = new IdentityHashMap<>();
            for (Question.Part part : l) {
                for (Ruin.Gone g : part.gone()) {
                    walls.add(new Stream.Opens(g.x(), g.y(), g.z(), g.seconds()));
                    long p = BlockPos.asLong(g.x(), g.y(), g.z());
                    taken.add(p);
                    late.add(new Late(part.far(), Math.max(0, (part.at() - began) / 1e9 - g.seconds())));
                    // somebody has changed it meanwhile: it is not what the law was asked about
                    if (!asItWas(p)) continue;
                    One o = whose(g.x(), g.y(), g.z());
                    Blast b = by.computeIfAbsent(o, k -> part());
                    int i = g.fell() ? -1 : index.get(o).get(p);
                    float[][] v0 = fly.get(o);
                    if (i >= 0) b.goes(g.x(), g.y(), g.z(), g.seconds(), v0[0][i], v0[1][i], v0[2][i], dust.get(o)[i]);
                    else if (g.fell() || g.speed() < PUSHED) b.drops(g.x(), g.y(), g.z(), g.seconds());
                    else {
                        Vec3 v = new Vec3(g.x() + .5, g.y() + .5, g.z() + .5).subtract(o.at).normalize().scale(g.speed());
                        b.goes(g.x(), g.y(), g.z(), g.seconds(), v.x, v.y, v.z, false);
                    }
                }
                for (Ruin.Bent b : part.bent()) by.computeIfAbsent(whose(b.x(), b.y(), b.z()), k -> part()).bent.put(BlockPos.asLong(b.x(), b.y(), b.z()), (float) b.share());
            }
            for (One o : of) if (by.containsKey(o)) goes(o, by.get(o), false);
        }

        private static Blast part() {
            Blast b = new Blast();
            b.told();
            return b;
        }

        /** The ground under what went goes too; whoever waits for a burst's last block is told when all its parts have left the world. */
        private void ends() {
            over = true;
            gases.known(of.stream().map(One::w).toList(), of.stream().mapToDouble(this::at).toArray(), walls);
            Question.Land land = question.land;
            for (One o : of) {
                Blast b = under.get(o);
                b.keep(p -> taken.contains(land.top(p)) && asItWas(p));
                if (b.size > 0) goes(o, b, false);
            }
            for (One o : of) done(o);
            told.add(new Told(land.charges, land.places, taken, first, last, late, known));
            if (told.size() > 16) told.removeFirst();
            if (Trace.on()) Trace.write("ruin", of.getFirst().at, of.size(), land.places.size(), "bursts, built blocks they may reach: the law takes %d; known what is there after %.2f s, the last answer after %.2f s%s", taken.size(), first, last, known ? ", asked ahead" : "");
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
            blasts.goes(level, o.w, first, question.land.built.isEmpty(), left, b, () -> done(o));
        }

        /** By burst: its own size, squared. */
        private double @Nullable [] size;

        /** Of several the one that is nearest by its own size. */
        private One whose(int x, int y, int z) {
            if (size == null) size = this.of.stream().mapToDouble(o -> Math.pow(o.today.out, 2 / 3.)).toArray();
            One of = this.of.getFirst();
            double best = Double.MAX_VALUE;
            for (int i = 0; i < size.length; i++) {
                One o = this.of.get(i);
                double d = o.at.distanceToSqr(x + .5, y + .5, z + .5) / size[i];
                if (d >= best) continue;
                best = d;
                of = o;
            }
            return of;
        }
    }
}
