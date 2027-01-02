package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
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
    private static final double ONE = 24;
    /** In units of a charge's own size, m / kg^(1/3): past this its gas moves nobody (as in the law of buildings). */
    private static final double FAR = 16;
    /** How long a body flies before it comes to lie, s: what stands in its way by then it strikes. */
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
        final List<Stream.Opens> opens = new ArrayList<>();
        int open;
        /** s after the first it is asked about with. */
        double when;

        Shut(Blasts.Waiting w, Vec3 at, double kg, List<Bodies.Struck> who, BlockWindow.Shot land, LongSet gone, Hulls hulls) {
            this.w = w;
            this.at = at;
            this.kg = kg;
            this.who = who;
            this.land = land;
            this.gone = gone;
            this.hulls = hulls;
        }
    }

    private record Did(Shut by, Bodies.Struck who, Harm.Felt felt, double[] v) {}

    private final ServerLevel level;
    /** Whose walls another law still has to answer for, and those of this tick. */
    private final Map<Blasts.Waiting, List<Shut>> waiting = new IdentityHashMap<>();
    private final List<Shut> fresh = new ArrayList<>();
    private final List<CompletableFuture<List<Did>>> running = new ArrayList<>();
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
     * @param walls  what goes by it and when; null: {@link #known} says it later
     * @param hulls  craft near it; if there are any, {@link #hulls} says later what goes of them
     */
    void add(Blasts.Waiting w, Vec3 at, double kg, List<Bodies.Struck> struck, LongSet gone, @Nullable List<Stream.Opens> walls, Hulls hulls) {
        if (kg < .1 || !roof(at) && !hulls.roof(at)) return;
        double far = Math.min(Wave.FURTHEST, FAR * Math.cbrt(kg));
        Map<Entity, Bodies.Struck> known = new IdentityHashMap<>();
        for (Bodies.Struck s : struck) known.put(s.body, s);
        List<Bodies.Struck> who = new ArrayList<>();
        for (Entity b : Bodies.round(level, w.x(), at, far, true, BlockWriter.of(level, w.cause()))) {
            // a cannon of the game shoots as it did
            if (!b.isAlive() || w.author().spares(b) || b instanceof PrimedTnt && w.order() == null) continue;
            Bodies.Struck s = known.get(b);
            who.add(s != null ? s : Bodies.struck(level, b));
        }
        if (who.isEmpty()) return;
        Shut s = new Shut(w, at, kg, who, BlockWindow.shot(level, new BoundingBox(BlockPos.containing(at)).inflatedBy(Wave.FURTHEST + 2)), gone, hulls);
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
            s.opens.addAll(s.hulls.opens(gone));
            answered(s);
        }
    }

    private void answered(Shut s) {
        if (--s.open > 0) return;
        waiting.computeIfPresent(s.w, (k, l) -> {
            l.remove(s);
            return l.isEmpty() ? null : l;
        });
        fresh.add(s);
    }

    private boolean roof(Vec3 at) {
        LevelChunk c = level.getChunkSource().getChunkNow(Mth.floor(at.x) >> 4, Mth.floor(at.z) >> 4);
        return c != null && c.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(at.x) & 15, Mth.floor(at.z) & 15) > Mth.floor(at.y);
    }

    /** Once a tick. */
    void tick() {
        if (!fresh.isEmpty()) {
            ask(List.copyOf(fresh));
            fresh.clear();
        }
        for (int i = running.size() - 1; i >= 0; i--) {
            if (!running.get(i).isDone()) continue;
            try {
                List<Did> did = running.get(i).join();
                // the front comes first
                if (did.stream().anyMatch(d -> d.who.waits)) continue;
                running.remove(i);
                for (Did d : did) Bodies.gas(level, d.by.w.author(), d.who, d.felt, d.v);
            } catch (CompletionException | CancellationException e) {
                BlastMod.LOG.error("The gas of a burst could not be worked: nobody is hurt or thrown by it", e);
                running.remove(i);
            }
        }
    }

    boolean busy() {
        return !fresh.isEmpty() || !running.isEmpty() || !waiting.isEmpty();
    }

    private void ask(List<Shut> all) {
        List<List<Shut>> places = new ArrayList<>();
        for (Shut s : all) {
            List<Shut> mine = new ArrayList<>(List.of(s));
            places.removeIf(p -> p.stream().anyMatch(o -> o.at.distanceToSqr(s.at) < ONE * ONE) && mine.addAll(p));
            places.add(mine);
        }
        for (List<Shut> p : places) {
            asked++;
            running.add(WorkBudget.background("gas", () -> work(p)));
        }
    }

    private List<Did> work(List<Shut> of) {
        long began = System.nanoTime();
        BoundingBox box = BoundingBox.encapsulatingPositions(of.stream().map(s -> BlockPos.containing(s.at)).toList()).orElseThrow().inflatedBy(Wave.FURTHEST + 2);
        // the widest of their copies: all are of this tick or of the one they were asked in together
        Cells land = of.getFirst().hulls.over(new Sections(BlockWindow.without(of.getFirst().land, of.getFirst().gone), box));
        Set<Stream.Opens> walls = new LinkedHashSet<>();
        for (Shut s : of) walls.addAll(s.opens);
        // whoever several bursts reach is asked about once, in the name of the one that is nearest by its size
        Map<Entity, Shut> by = new IdentityHashMap<>();
        Map<Entity, Bodies.Struck> first = new IdentityHashMap<>();
        for (Shut s : of) for (Bodies.Struck b : s.who) {
            by.merge(b.body, s, (o, n) -> near(n, b) < near(o, b) ? n : o);
            first.merge(b.body, b, (o, n) -> n.given > o.given ? n : o);
        }
        List<Bodies.Struck> bodies = List.copyOf(first.values());
        List<Stream.Who> who = new ArrayList<>();
        for (Bodies.Struck b : bodies) {
            Entity e = b.body;
            who.add(new Stream.Who(Mth.floor(e.getX()), Mth.floor(e.getY(.5)), Mth.floor(e.getZ()), Bodies.drag(e)));
        }
        List<Stream.Charge> charges = new ArrayList<>();
        for (Shut s : of) charges.add(new Stream.Charge(Mth.floor(s.at.x), Mth.floor(s.at.y), Mth.floor(s.at.z), s.kg, s.when));
        charges.sort(java.util.Comparator.comparingDouble(Stream.Charge::at));
        Stream.Felt[] felt = Stream.of((x, y, z) -> shuts(land, x, y, z), charges, List.copyOf(walls), who);
        List<Did> out = new ArrayList<>();
        LongOpenHashSet open = new LongOpenHashSet();
        for (Stream.Opens o : walls) open.add(BlockPos.asLong(o.x(), o.y(), o.z()));
        for (int i = 0; felt != null && i < felt.length; i++) {
            double[] v = felt[i].v();
            double speed = Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
            Harm.Felt f = new Harm.Felt(Chest.speed(felt[i].seconds(), felt[i].over(), felt[i].seconds().length), speed, meets(land, open, who.get(i), v, speed), felt[i].heat());
            out.add(new Did(by.get(bodies.get(i).body), bodies.get(i), f, v));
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
