package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Trace;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.BlastMod;
import ua.zentix.blast.law.Chest;
import ua.zentix.blast.law.Harm;
import ua.zentix.blast.law.Wave;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stream;
import ua.zentix.destruction.law.Stuff;

/**
 * The gas of bursts that go off under a roof, for whoever stands in the same air: it presses him, burns him and throws him out of a door or a cave ({@link Stream}). Bursts of one tick in one place are one question, worked beside the tick; the
 * walls open in it when the law that says what they lose says so. What it did is added to what the front did ({@link Bodies#gas}).
 */
final class Gases {
    /** Blocks between charges that are asked about together. */
    private static final double ONE = 24, WIDE = 48;
    /** s a question may wait for a free worker: who was there then is somewhere else; and one that only listeners ask, for of most places nothing is left to hear by then. */
    private static final double LATE = 2, UNHEARD = .5;
    /** In units of a charge's own size, m / kg^(1/3): past this its gas moves nobody (as in the law of buildings). */
    private static final double FAR = 16;
    /** Of more bursts than this the first one's copy has to do. */
    private static final int COPIES = 8;
    /** How long a body flies before it comes to lie, s: what stands in its way by then it hits. */
    private static final double FLIES = .5;
    /** What covers less of its face shuts nothing in. */
    private static final double COVERS = .5;

    /** A burst and those in its reach. */
    private static final class Shut {
        final Blasts.Waiting w;
        final Vec3 at;
        final double kg;
        final List<Bodies.Struck> who;
        final BlockWindow.Shot land;
        final LongSet gone;
        final Hulls hulls;
        /** What has gone of the walls by all who have answered; how many still have to. */
        final List<Stream.Opens> opens = new ArrayList<>(), ofHulls = new ArrayList<>();
        int open;
        /** Game time. */
        final long born;
        /** s after the first it is asked about with. */
        double when;

        Shut(Blasts.Waiting w, Vec3 at, double kg, List<Bodies.Struck> who, BlockWindow.Shot land, LongSet gone, Hulls hulls, long born) {
            this.w = w;
            this.at = at;
            this.kg = kg;
            this.who = who;
            this.land = land;
            this.gone = gone;
            this.hulls = hulls;
            this.born = born;
        }
    }

    /** {@code who}: one body as each of the bursts has it. */
    private record Did(Shut by, List<Bodies.Struck> who, Harm.Felt felt, double[] v) {}

    private final ServerLevel level;
    /** Whose walls another law still has to answer for, and those of this tick. */
    private final Map<Blasts.Waiting, List<Shut>> waiting = new IdentityHashMap<>();
    private final List<Shut> fresh = new ArrayList<>();
    private final List<CompletableFuture<List<Did>>> running = new ArrayList<>();
    private final List<Breathing> breathing = new ArrayList<>();
    /** For tests: questions worked, and s of a worker they took. */
    int asked;
    volatile double took;

    Gases(ServerLevel level) {
        this.level = level;
    }

    /**
     * A burst has gone off.
     *
     * @param struck what its front did, and to whom
     * @param asked  blocks round the burst within which others had their say of who is hurt: whoever lives there and is not among those was taken out
     * @param walls  what goes by it and when; null: {@link #known} says it later
     * @param hulls  craft near it; if there are any, {@link #hulls} says later what goes of them
     */
    void add(Blasts.Waiting w, Vec3 at, double kg, List<Bodies.Struck> struck, double asked, Supplier<LongOpenHashSet> gone, @Nullable List<Stream.Opens> walls, Hulls hulls) {
        if (kg < .1 || !roof(at) && !hulls.roof(at)) return;
        double far = Math.min(Wave.FURTHEST, FAR * Math.cbrt(kg));
        Map<Entity, Bodies.Struck> known = new IdentityHashMap<>();
        for (Bodies.Struck s : struck) known.put(s.body, s);
        List<Bodies.Struck> who = new ArrayList<>();
        for (Entity b : Bodies.round(level, w.x(), at, far, true, BlockWriter.of(level, w.cause()))) {
            // a cannon of the game shoots as it did
            if (!b.isAlive() || w.author().spares(b) || (b instanceof PrimedTnt || b instanceof FallingBlockEntity) && w.order() == null) continue;
            Bodies.Struck s = known.get(b);
            if (s == null && b instanceof LivingEntity && b.position().distanceTo(w.at()) < asked) continue;
            who.add(s != null ? s : Bodies.struck(level, b));
        }
        // for a stick on the floor alone nobody works for a second
        if (who.stream().allMatch(s -> s.body instanceof ItemEntity)) who = List.of();
        if (who.isEmpty() && !Breathing.shows(level, at)) return;
        Shut s = new Shut(w, at, kg, who, BlockWindow.shot(level, new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2)), gone.get(), hulls, level.getGameTime());
        if (walls != null) s.opens.addAll(walls);
        s.open = (walls == null ? 1 : 0) + (hulls.none() ? 0 : 1);
        if (s.open == 0) fresh.add(s);
        else waiting.computeIfAbsent(w, k -> new ArrayList<>()).add(s);
    }

    /** The law has said what of the ground's buildings these bursts take; {@code when} each went off, s after the first. */
    void known(List<Blasts.Waiting> of, double[] when, List<Stream.Opens> walls) {
        for (int i = 0; i < of.size(); i++) for (Shut s : List.copyOf(waiting.getOrDefault(of.get(i), List.of()))) {
            s.when = when[i];
            s.opens.addAll(walls);
            answered(s);
        }
    }

    /** The same of the craft near one: by craft the blocks of its plot, and s after the burst. */
    void hulls(Blasts.Waiting of, Map<UUID, Map<BlockPos, Double>> gone) {
        for (Shut s : List.copyOf(waiting.getOrDefault(of, List.of()))) {
            if (s.hulls.none()) continue;
            s.ofHulls.addAll(s.hulls.opens(gone));
            answered(s);
        }
    }

    private void answered(Shut s) {
        if (--s.open > 0) return;
        waiting.computeIfPresent(s.w, (k, l) -> {
            l.remove(s);
            return l.isEmpty() ? null : l;
        });
        for (Stream.Opens o : s.ofHulls) s.opens.add(new Stream.Opens(o.x(), o.y(), o.z(), o.at() + s.when));
        // what a claim or the author keeps stands, whatever the law has said
        List<BlockPos> goes = new ArrayList<>();
        for (Stream.Opens o : s.opens) goes.add(new BlockPos(o.x(), o.y(), o.z()));
        Blasts.allowed(level, s.w, goes);
        Set<BlockPos> may = new HashSet<>(goes);
        s.opens.removeIf(o -> !may.contains(new BlockPos(o.x(), o.y(), o.z())));
        fresh.add(s);
    }

    private boolean roof(Vec3 at) {
        LevelChunk c = level.getChunkSource().getChunkNow(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4);
        return c != null && c.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x) & 15, Mth.floor(at.z) & 15) > Mth.floor(at.y);
    }

    /** Once a tick. */
    void tick() {
        breathing.removeIf(b -> !b.tick(level));
        if (!fresh.isEmpty()) {
            ask(List.copyOf(fresh));
            fresh.clear();
        }
        for (int i = running.size() - 1; i >= 0; i--) {
            if (!running.get(i).isDone()) continue;
            try {
                List<Did> did = running.get(i).join();
                // the front comes first
                if (did.stream().anyMatch(d -> d.who.stream().anyMatch(s -> s.waits))) continue;
                running.remove(i);
                for (Did d : did) Bodies.gas(level, d.by.w.author(), d.who, d.felt, d.v);
            } catch (CompletionException | CancellationException e) {
                BlastMod.LOG.error("The gas of a burst could not be worked: nobody is hurt or thrown by it", e);
                running.remove(i);
            }
        }
    }

    boolean busy() {
        return !fresh.isEmpty() || !running.isEmpty() || !waiting.isEmpty() || !breathing.isEmpty();
    }

    private void ask(List<Shut> all) {
        List<List<Shut>> places = new ArrayList<>();
        // no farther from the first than its copy of the land reaches past them all
        for (Shut s : all) places.stream().filter(p -> p.getFirst().at.distanceToSqr(s.at) < WIDE * WIDE && p.stream().anyMatch(o -> o.at.distanceToSqr(s.at) < ONE * ONE)).findFirst().orElseGet(() -> {
            List<Shut> p = new ArrayList<>();
            places.add(p);
            return p;
        }).add(s);
        for (List<Shut> p : places) {
            asked++;
            long began = System.nanoTime();
            Shut first = p.getFirst();
            Breathing shown = p.stream().anyMatch(s -> Breathing.shows(level, s.at)) ? new Breathing(first.w.cause(), first.at, p.stream().mapToLong(s -> s.born).min().orElseThrow()) : null;
            if (shown != null) breathing.add(shown);
            // who only listens keeps nobody waiting who is hurt by it, and late there is nothing to hear
            boolean heard = p.stream().allMatch(s -> s.who.isEmpty());
            double late = heard ? UNHEARD : LATE;
            running.add(WorkBudget.background(heard ? "gas heard" : "gas", () -> {
                try {
                    return System.nanoTime() - began > late * 1e9 ? List.of() : work(p, shown);
                } finally {
                    if (shown != null) shown.told();
                }
            }));
        }
    }

    private List<Did> work(List<Shut> of, @Nullable Breathing shown) {
        long began = System.nanoTime();
        // each has a copy of the land round itself; what another of them has taken by then is gone in the later one's
        List<Sections> copies = new ArrayList<>();
        for (Shut s : of) if (copies.isEmpty() || !s.at.equals(of.getFirst().at) && of.size() <= COPIES) copies.add(new Sections(BlockWindow.without(s.land, s.gone), new BoundingBox(BlockPos.containing(s.at)).inflatedBy(Wave.FURTHEST + 2)));
        Cells all = (x, y, z) -> {
            for (Sections c : copies) if (c.box.isInside(x, y, z)) return c.at(x, y, z);
            return Stuff.UNKNOWN;
        };
        for (Shut s : of) all = s.hulls.over(all);
        Cells land = all;
        Set<Stream.Opens> walls = new LinkedHashSet<>();
        for (Shut s : of) walls.addAll(s.opens);
        // whoever several bursts reach is asked about once, in the name of the one that is nearest by its size
        Map<Entity, Shut> by = new IdentityHashMap<>();
        Map<Entity, List<Bodies.Struck>> each = new IdentityHashMap<>();
        for (Shut s : of) for (Bodies.Struck b : s.who) {
            by.merge(b.body, s, (o, n) -> near(n, b) < near(o, b) ? n : o);
            each.computeIfAbsent(b.body, k -> new ArrayList<>()).add(b);
        }
        List<List<Bodies.Struck>> bodies = List.copyOf(each.values());
        List<Stream.Who> who = new ArrayList<>();
        for (List<Bodies.Struck> b : bodies) {
            Entity e = b.getFirst().body;
            who.add(new Stream.Who(Mth.floor(e.getX()), Mth.floor(e.getY(.5)), Mth.floor(e.getZ()), Bodies.drag(e)));
        }
        List<Stream.Charge> charges = new ArrayList<>();
        for (Shut s : of) charges.add(new Stream.Charge(Mth.floor(s.at.x), Mth.floor(s.at.y), Mth.floor(s.at.z), s.kg, s.when));
        charges.sort(java.util.Comparator.comparingDouble(Stream.Charge::at));
        Stream.Felt[] felt = Stream.of((x, y, z) -> shuts(land, x, y, z), charges, List.copyOf(walls), who, shown);
        List<Did> out = new ArrayList<>();
        LongOpenHashSet open = new LongOpenHashSet();
        for (Stream.Opens o : walls) open.add(BlockPos.asLong(o.x(), o.y(), o.z()));
        for (int i = 0; felt != null && i < felt.length; i++) {
            double[] v = felt[i].v();
            double speed = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            Harm.Felt f = new Harm.Felt(Chest.speed(felt[i].seconds(), felt[i].over(), felt[i].seconds().length), speed, meets(land, open, who.get(i), v, speed), felt[i].heat());
            out.add(new Did(by.get(bodies.get(i).getFirst().body), bodies.get(i), f, v));
        }
        took += (System.nanoTime() - began) / 1e9;
        if (Trace.on()) Trace.write("gas", of.getFirst().at, charges.size(), (System.nanoTime() - began) / 1e6, "bursts under a roof, ms: %s", felt == null ? "not shut in" : out.size() + " in its air");
        return out;
    }

    private static double near(Shut s, Bodies.Struck b) {
        return s.at.distanceToSqr(b.body.position()) / Math.pow(s.kg, 2 / 3.);
    }

    private static boolean shuts(Cells land, int x, int y, int z) {
        Stuff s = land.at(x, y, z);
        // land that is not in memory lets nothing by
        return s == Stuff.UNKNOWN || s.solid() && s.cover() >= COVERS;
    }

    private static boolean meets(Cells land, LongOpenHashSet open, Stream.Who w, double[] v, double speed) {
        if (speed < 1) return false;
        double far = speed * FLIES, flat = Math.sqrt(v[0] * v[0] + v[2] * v[2]);
        // along the ground it goes over the ground
        double up = flat > Math.abs(v[1]) ? 0 : v[1];
        for (double d = .5; d < far; d += .5) {
            int x = Mth.floor(w.x() + .5 + d * v[0] / speed), y = Mth.floor(w.y() + .5 + d * up / speed), z = Mth.floor(w.z() + .5 + d * v[2] / speed);
            if (shuts(land, x, y, z) && !open.contains(BlockPos.asLong(x, y, z))) return true;
        }
        return false;
    }
}
