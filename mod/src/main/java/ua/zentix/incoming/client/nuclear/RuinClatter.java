package ua.zentix.incoming.client.nuclear;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.sound.Clatter;
import ua.zentix.incoming.client.sound.Sources;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.radiation.Shielding;
import ua.zentix.incoming.sound.Noise;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/**
 * Chunk destruction sound ({@link Clatter}): each removed block is its material mass (block = meter,
 * {@link Shielding#density}: glass is a 25 kg window), thrown by dynamic pressure at {@link Detonation#throwSpeed} and
 * falling to first block beneath its position in the post-ruin world ({@link Landing}), giving {@link Clatter#watts}. Packet
 * positions sample all removals ({@link S2C.NukeDebris#weight}); windows ({@link Shielding#window}) and others are separate,
 * each one event at the energy-weighted center from front arrival there. Ruins more than one second after front
 * ({@link NukeDust#DEBRIS_LATE}) have no sound, just as no pieces.
 * <p>
 * A town's ruins come by the hundred chunks a tick and most are heard a second later, for sound has a way to go. So what follows from the burst alone (how fast each piece is
 * thrown) is made by a worker as the front reaches it, and the world is asked for the landings a little each tick, what is heard first before the rest; a chunk whose sound may
 * be at the ear this tick is asked in any case, so every sound starts in the tick it would have.
 */
final class RuinClatter {
    /**
     * Ticks after debris packet to wait for chunk ruins on client: server sends packet on replacement tick, ruins themselves
     * (section changes) go to player next server tick; until then client world at those positions is unchanged, so it cannot
     * tell where dislodged matter will land.
     */
    static final int RUINS_SETTLE = 2;

    /** Height of the first thing under a place in the world as it stands now ({@code NukeSounds}). */
    @FunctionalInterface
    interface Landing {
        double under(BlockPos pos);
    }

    /** What the wave tore off a chunk and the front has reached at once. */
    private final class Ruins implements Runnable {
        final WaveEvents.Receipt batch;
        final List<S2C.NukeDebris.Piece> pieces;
        /** Mass of each, kg, below zero: of a window. */
        final double[] kg;
        /** Middle of them and how far off it the farthest is, blocks. */
        final double x, y, z, wide;
        /** When the front is at the nearest of them, ticks of the detonation's age, and the power each has a second of fall and nothing of its height: {@link #run}. */
        double reached;
        private volatile double @Nullable [] thrown;
        /** Not before this tick is any of it at the ear. */
        double heard;

        Ruins(WaveEvents.Receipt batch, List<S2C.NukeDebris.Piece> pieces, double[] kg) {
            this.batch = batch;
            this.pieces = pieces;
            this.kg = kg;
            double sx = 0, sy = 0, sz = 0, far = 0;
            for (S2C.NukeDebris.Piece p : pieces) {
                sx += p.pos().getX() + .5;
                sy += p.pos().getY() + .5;
                sz += p.pos().getZ() + .5;
            }
            x = sx / pieces.size();
            y = sy / pieces.size();
            z = sz / pieces.size();
            for (S2C.NukeDebris.Piece p : pieces) far = Math.max(far, Math.sqrt(p.pos().distToCenterSqr(x, y, z)));
            wide = far;
        }

        /** Speeds of the pieces, blocks a tick. Any thread; the same numbers whoever makes them. */
        @Override
        public void run() {
            if (thrown != null) return;
            double[] speed = new double[pieces.size()];
            for (int i = 0; i < speed.length; i++) if (kg[i] != 0) speed[i] = Detonation.throwSpeed(d.dynamicPressureKpa(Vec3.atCenterOf(pieces.get(i).pos())));
            reached = d.arrivalTicks(Math.max(0, d.burst().distanceTo(new Vec3(x, y, z)) - wide));
            thrown = speed;
        }

        void hear(Vec3 ear) {
            run();
            double dx = x - ear.x, dy = y - ear.y, dz = z - ear.z;
            heard = reached + 20 * Math.max(0, Math.sqrt(dx * dx + dy * dy + dz * dz) - wide) / Noise.SOUND;
        }
    }

    private final Detonation d;
    private final Executor workers;
    /** Told of every sound made, by its batch; null: nobody asks. */
    @Nullable
    private final BiConsumer<WaveEvents.Receipt, Clatter.Event> trace;
    private final List<Ruins> settling = new ArrayList<>(), standing = new ArrayList<>();

    RuinClatter(Detonation d, Executor workers, @Nullable BiConsumer<WaveEvents.Receipt, Clatter.Event> trace) {
        this.d = d;
        this.workers = workers;
        this.trace = trace;
    }

    /** The front has reached these; {@code kg}: mass of each, below zero of a window, 0: makes no sound. */
    void add(WaveEvents.Receipt batch, List<S2C.NukeDebris.Piece> pieces, double[] kg) {
        if (pieces.isEmpty()) return;
        Ruins r = new Ruins(batch, pieces, kg);
        settling.add(r);
        workers.execute(r);
    }

    boolean idle() {
        return settling.isEmpty() && standing.isEmpty();
    }

    /** Chunks whose landings are still to be asked. */
    int waiting() {
        return settling.size() + standing.size();
    }

    void clear() {
        settling.clear();
        standing.clear();
    }

    /**
     * @param age  own ticks of the detonation's record, as of {@link WaveEvents.Receipt#receivedAt}
     * @param now  its shown age, ticks: what may be at the ear by then goes to {@code out} in this tick
     * @param time asked before each of the others
     */
    void tick(long age, double now, Vec3 ear, Landing world, Clatter out, BooleanSupplier time) {
        for (int i = 0, n = settling.size(); i < n; i++) {
            Ruins r = settling.get(i);
            if (age >= r.batch.receivedAt() + RUINS_SETTLE) standing.add(r);
        }
        if (standing.isEmpty()) return;
        settling.removeIf(r -> age >= r.batch.receivedAt() + RUINS_SETTLE);
        for (Ruins r : standing) r.hear(ear);
        standing.sort(Comparator.comparingDouble(r -> r.heard));
        int done = 0;
        for (; done < standing.size(); done++) {
            Ruins r = standing.get(done);
            if (r.heard > now && !time.getAsBoolean()) break;
            sound(r, world, out);
        }
        standing.subList(0, done).clear();
    }

    /** A chunk's ruins of {@code d}, their wind and their sounds, thrown away: run in the background at world entry ({@link ClientNuclear#warm}), or the first chunks of a session's first burst go through code Java has not compiled. */
    static void warm(Detonation d) {
        List<S2C.NukeDebris.Piece> pieces = new ArrayList<>();
        double[] kg = new double[64];
        for (int i = 0; i < kg.length; i++) {
            pieces.add(new S2C.NukeDebris.Piece(new BlockPos(300 + i % 16, 70 + i % 5, i / 4), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()));
            kg[i] = i % 6 == 0 ? -25 : 2300;
        }
        WaveEvents events = new WaveEvents();
        RuinClatter ruins = new RuinClatter(d, Runnable::run, null);
        Clatter out = new Clatter(new ua.zentix.base.api.sound.Spectrum[]{Sources.RUIN_GLASS.spectrum(), Sources.RUIN_CLATTER.spectrum()});
        events.receive(new S2C.NukeDebris(d.id(), pieces, 200), 0, 0, p -> d.arrivalTicks(Math.sqrt(p.pos().distToCenterSqr(d.burst()))));
        List<Clatter.Play> heard = new ArrayList<>();
        double[] air = new double[3];
        for (int t = 0; t < 60; t++) {
            int now = t;
            events.drain(t, () -> true, (batch, some) -> {
                ruins.add(batch, some, java.util.Arrays.copyOf(kg, some.size()));
                for (S2C.NukeDebris.Piece p : some) BlastGust.of(d, Vec3.atCenterOf(p.pos()), () -> now).at(p.pos().getX() + 1, p.pos().getY(), p.pos().getZ(), air);
            }, null);
            ruins.tick(t, t, new Vec3(500, 66, 0), p -> 64, out, () -> true);
            out.tick(t, 500, 66, 0, ua.zentix.base.api.sound.Propagation.Weather.NIGHT, heard);
        }
    }

    private final double[] watts = new double[Clatter.WAVE_KINDS], seconds = new double[Clatter.WAVE_KINDS], x = new double[Clatter.WAVE_KINDS],
            y = new double[Clatter.WAVE_KINDS], z = new double[Clatter.WAVE_KINDS];

    private void sound(Ruins r, Landing world, Clatter out) {
        for (double[] sum : new double[][]{watts, seconds, x, y, z}) java.util.Arrays.fill(sum, 0);
        double weight = r.batch.packet().weight();
        double[] thrown = r.thrown;
        for (int i = 0; i < r.kg.length; i++) {
            double kg = Math.abs(r.kg[i]);
            if (kg == 0 || thrown == null) continue;
            int kind = r.kg[i] < 0 ? Clatter.GLASS : Clatter.DEBRIS;
            BlockPos pos = r.pieces.get(i).pos();
            double cy = pos.getY() + .5, h = cy - world.under(pos);
            // power is energy over fall time; position/time weighted by power
            double w = weight * Clatter.watts(kg, 20 * thrown[i], h);
            watts[kind] += w;
            seconds[kind] += w * Clatter.seconds(h);
            x[kind] += w * (pos.getX() + .5);
            y[kind] += w * cy;
            z[kind] += w * (pos.getZ() + .5);
        }
        for (int k = 0; k < Clatter.WAVE_KINDS; k++) {
            if (watts[k] <= 0) continue;
            Vec3 at = new Vec3(x[k] / watts[k], y[k] / watts[k], z[k] / watts[k]);
            var event = new Clatter.Event(at.x, at.y, at.z, d.arrivalTicks(at.distanceTo(d.burst())), Sources.lw(watts[k]), seconds[k] / watts[k], k);
            if (trace != null) trace.accept(r.batch, event);
            out.add(event);
        }
    }
}
