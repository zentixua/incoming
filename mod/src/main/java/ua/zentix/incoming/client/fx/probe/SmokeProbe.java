package ua.zentix.incoming.client.fx.probe;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.util.Wind;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;

/**
 * The smoke matter probe's switch and glue ({@code docs/design/smoke-matter.md}): client-only, off by default
 * ({@code -Dincoming.smokeProbe=true}). With it off nothing here runs and every hook returns the identity. With it on:
 * strikes enter the {@link PuffLedger} at the blast as their cloud model's clumps ({@link Guide}: samples taken on the
 * client thread within a budget, free puffs after the guided minute); each client tick the worker steps the ledger to the
 * motion clock, refreshes rooms when asked and publishes an immutable {@link Snapshot}; the renderer
 * ({@code fx/layer/ProbePass}) draws it from the first frame to the end. One method from birth: while the renderer draws,
 * the young cloud's own smoke and dust (its volume and matter rows) are not drawn at all ({@link #keep}).
 */
public final class SmokeProbe {
    private SmokeProbe() {}

    /** The switch: JVM property {@code incoming.smokeProbe}, read once. */
    public static final boolean ON = Boolean.getBoolean("incoming.smokeProbe");

    /** What the worker publishes: puffs ({@link PuffLedger#STRIDE} floats; AGE holds vx, RISE vz), rooms. */
    public record Snapshot(int gen, float[] puffs, int count, long[] ids, long tick, byte[] roomIds, int roomX, int roomY, int roomZ, float[] roomExt,
                           Built built, long[] plumes) {
        static Snapshot empty(int gen) {
            return new Snapshot(gen, new float[0], 0, new long[0], 0, null, 0, 0, 0, new float[64], Built.NONE, new long[0]);
        }

        /** Whether fire plume {@code id}'s puffs are in this snapshot ({@link ProbePlumes}). */
        public boolean hasPlume(long id) {
            for (long i : plumes) if (i == id) return true;
            return false;
        }

        public boolean has(long id) {
            for (long i : ids) if (i == id) return true;
            return false;
        }
    }

    /**
     * A brick build ({@link Bricks}) of the puffs at motion tick {@code tick} (moved to it along their velocities): the puffs
     * it was built from (their rows index the set's lists) and their strikes' ids; the renderer splats it once.
     */
    public record Built(Bricks.Set set, float[] puffs, int count, long[] ids, long tick, double ms) {
        static final Built NONE = new Built(Bricks.Set.EMPTY, new float[0], 0, new long[0], 0, 0);
    }

    /** Bricks are rebuilt every this many ticks (4 Hz: the ledger's step; the march compensates by each brick's drift). */
    static final int BUILD_EVERY = 5;
    private static Built lastBuilt = Built.NONE;
    /** The fire plumes {@link #lastBuilt} holds: a change rebuilds at once, so the snapshot's plumes are the drawn build's. */
    private static long[] lastPlumes = new long[0];
    private static final AtomicLong BUILD_NANOS = new AtomicLong();

    /** Rooms window, blocks (the eye at its centre). */
    public static final int ROOM_X = 64, ROOM_Y = 32, ROOM_Z = 64;
    /** Room refresh, ticks. */
    static final int ROOM_EVERY = 20;

    private static final ExecutorService WORKER = ON ? Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Incoming Smoke Probe");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    }) : null;
    /** A seed stamped with the generation it belongs to: a reset (world change, seek) starts a new generation. */
    private record Add(int gen, PuffLedger.Seed seed) {}

    private static final ConcurrentLinkedQueue<Add> ADD = new ConcurrentLinkedQueue<>();
    private static final AtomicBoolean BUSY = new AtomicBoolean();
    private static final AtomicInteger GEN = new AtomicInteger();
    private static final AtomicReference<Snapshot> LATEST = new AtomicReference<>(Snapshot.empty(0));
    /** Whether the renderer drew the last frame (set by {@code ProbePass}); the young cloud fades only then. */
    private static volatile boolean drawing;
    /** The fire plumes as their law holds them at the last client tick ({@code FireSmoke.probePlumes}), for the worker. */
    private static volatile java.util.List<ProbePlumes.Plume> plumes = java.util.List.of();
    /** Worker only: the ledger's generation, its sea level (captured with its first seed), a seed of a newer generation. */
    private static int ledgerGen = -1;
    private static double ledgerSea = Terrain.VANILLA_SEA;
    private static Add carry;
    private static final AtomicLong WORKER_NANOS = new AtomicLong(), WORKER_STEPS = new AtomicLong();
    private static volatile int sea = Terrain.VANILLA_SEA;
    private static PuffLedger ledger;

    /** A strike waiting for its model's ground dust ({@code CloudModel.ready}). */
    private record Pending(long id, CloudModel model, ProbeSeeds.Look look, long born, double x, double y, double z, double floor) {}

    /** Per strike on the client thread: its model (until its guide is complete), the guide, the cap's look at the latest sample. */
    private static final class Strike {
        final long id, born;
        final double floor;
        /** Until complete; then only the ledger holds it, until the strike's puffs are gone. */
        Guide guide;
        final ProbeSeeds.Look look;
        CloudModel model;
        /** The sampler's own ground-dust clump paths ({@code ProbeSeeds.sample}). */
        final Object[] paths = new Object[2];
        int samples;
        /** The cap dust's albedo w' at the latest sample (its colour mixes target matter and lifted dust by the model's share). */
        final float[] albedo = new float[3];
        /** A snapshot listed it once: only then can its absence mean its puffs are gone (render thread). */
        boolean seen;
        /** Prunes in a row that found its guide done and no track listed (render thread). */
        int missed;
        /** The cap's torus share at the latest sample (its drawn shape: {@code HeroShape.capTorus}); rolled up before the guide ends. */
        double torus = TORUS_ROLLED;

        Strike(long id, long born, CloudModel model, ProbeSeeds.Look look, Guide guide, double floor) {
            this.id = id;
            this.born = born;
            this.model = model;
            this.look = look;
            this.guide = guide;
            this.floor = floor;
        }

        /** Takes the guide's next sample. */
        void sample() {
            double a = guide.nextAge();
            float[] rows = ProbeSeeds.sample(model, a, look, floor - guide.y0, paths);
            guide.add(a, rows, ua.zentix.incoming.client.fx.smoke.ProbeSeeds.thermal(model, a));
            samples++;
            torus = ua.zentix.incoming.client.fx.smoke.HeroShape.capTorus(model, a);
            double m = model.capMatterShare(a);
            albedo[0] = (float) (look.dustR() + (look.matterR() - look.dustR()) * Math.clamp(m, 0, 1));
            albedo[1] = (float) (look.dustG() + (look.matterG() - look.dustG()) * Math.clamp(m, 0, 1));
            albedo[2] = (float) (look.dustB() + (look.matterB() - look.dustB()) * Math.clamp(m, 0, 1));
            if (guide.complete()) {
                guide = null;
                model = null;
                paths[0] = paths[1] = null;
            }
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<Long, Strike> STRIKES = new HashMap<>();
    private static volatile byte[] roomAsk;
    private static volatile int askX, askY, askZ;
    private static int roomTick;

    /** A strike's cloud was built (live or resent): its seed waits for the model's ground dust. */
    public static void strike(long id, CloudModel model, ProbeSeeds.Look look, long born, double x, double y, double z, double floor) {
        if (!ON) return;
        PENDING.add(new Pending(id, model, look, born, x, y, z, floor));
    }

    /** World change or replay seek: no strikes; resent ones come again at their ages. */
    public static void reset() {
        if (!ON) return;
        PENDING.clear();
        STRIKES.clear();
        // the worker drops every seed and snapshot of an older generation (one in flight included)
        int gen = GEN.incrementAndGet();
        LATEST.set(Snapshot.empty(gen));
    }

    /** The renderer's frame result: true when it drew the probe this frame. */
    public static void drawing(boolean drew) {
        drawing = drew;
    }

    /** Client tick (unpaused): seeds whose models are ready go to the worker, and the worker steps to now. */
    public static void tick() {
        if (!ON) return;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        sea = Terrain.sea(level);
        long now = BlastTime.ticks();
        int gen = GEN.get();
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Pending p = PENDING.get(i);
            // a model cancelled before its ground dust (evicted) never gets ready
            if (!p.model().ready() && now - p.born() > PENDING_TICKS) PENDING.remove(i);
            if (!p.model().ready()) continue;
            PENDING.remove(i);
            long seedTick = p.born() + Math.round(ProbeSeeds.START * 20);
            long gameAtSeed = level.getGameTime() - (now - seedTick);
            Guide guide = ProbeSeeds.guide(p.model(), p.x(), p.y(), p.z());
            ADD.add(new Add(gen, new PuffLedger.Seed(p.id(), seedTick, gameAtSeed, p.floor(), new double[0], guide)));
            STRIKES.put(p.id(), new Strike(p.id(), p.born(), p.model(), p.look(), guide, p.floor()));
        }
        sampleGuides(now);
        plumes = ua.zentix.incoming.client.fx.FireSmoke.probePlumes(ua.zentix.incoming.client.fx.smoke.SmokeGrid.seconds(0));
        if (++pruneTick >= PRUNE_EVERY) {
            pruneTick = 0;
            prune(now, gen);
        }
        if (++roomTick >= ROOM_EVERY && mc.gameRenderer != null) {
            roomTick = 0;
            var eye = mc.gameRenderer.getMainCamera().getPosition();
            int x0 = (int) Math.floor(eye.x) - ROOM_X / 2, y0 = (int) Math.floor(eye.y) - ROOM_Y / 2, z0 = (int) Math.floor(eye.z) - ROOM_Z / 2;
            byte[] f = new byte[ROOM_X * ROOM_Y * ROOM_Z];
            GasCells.copy(x0, y0, z0, ROOM_X, ROOM_Y, ROOM_Z, f);
            askX = x0;
            askY = y0;
            askZ = z0;
            roomAsk = f;
        }
        long game = level.getGameTime();
        if (BUSY.compareAndSet(false, true)) WORKER.execute(() -> work(now, game, gen));
    }

    private static int pruneTick;
    /** Strikes are pruned this often, ticks. */
    static final int PRUNE_EVERY = 100;

    /**
     * Drops strikes the ledger no longer lists (their puffs are gone) once they are well past their seed: without it every
     * strike of a session stayed in {@link #STRIKES}.
     */
    private static void prune(long now, int gen) {
        Snapshot snap = LATEST.get();
        if (snap.gen() != gen) return;
        java.util.Set<Long> listed = new java.util.HashSet<>();
        boolean behind = false;
        for (long id : snap.ids()) {
            if (id == PuffLedger.BEHIND) behind = true;
            else listed.add(id);
        }
        for (Strike s : STRIKES.values()) if (listed.contains(s.id)) s.seen = true;
        // a strike behind the clock is listed without its id: prune another time
        if (behind) return;
        for (Strike s : STRIKES.values()) s.missed = s.guide == null && !listed.contains(s.id) ? s.missed + 1 : 0;
        // every track is listed (by id or behind): a strike never listed whose guide is done and that two snapshots in a
        // row lack had its track end between prunes
        STRIKES.values().removeIf(s -> s.guide == null && !listed.contains(s.id)
                && (s.seen && now - s.born > Math.round((ProbeSeeds.START + 30) * 20) || s.missed >= 2));
    }

    /**
     * Guide sampling budget per client tick, ns. A sample costs 0.18-0.55 ms warm (64 clumps, kept ground-dust paths), 45
     * samples a strike to 60 s: a 300-strike raid asks about 1.2 ms a tick, so 1.5 ms keeps its strikes guided (a strike
     * behind falls back to the young cloud). The young cloud's own emit of a strike the probe draws is skipped, which pays
     * for most of it.
     */
    static final long SAMPLE_NANOS = 1_500_000;

    /**
     * Guide samples due (one sample ahead of each strike's cloud age), most behind first, within {@link #SAMPLE_NANOS}: the
     * model is client-thread state, so samples are taken here; the worker waits for them.
     */
    private static void sampleGuides(long now) {
        long until = System.nanoTime() + SAMPLE_NANOS;
        while (System.nanoTime() < until) {
            Strike due = null;
            double lag = Double.NEGATIVE_INFINITY;
            for (Strike s : STRIKES.values()) {
                if (s.model == null) continue;
                double age = (now - s.born) / 20.0, l = age + Guide.step(age) - s.guide.nextAge();
                // (a strike's model and guide are dropped together when the guide is complete)
                if (l >= 0 && l > lag) {
                    lag = l;
                    due = s;
                }
            }
            if (due == null) return;
            due.sample();
        }
    }

    /** A strike whose model is not ready this long after its birth is dropped, ticks. */
    static final long PENDING_TICKS = 20 * 60 * 20;

    /** The worker's turn: add seeds, step to {@code now}, rooms if asked, publish. */
    private static void work(long now, long game, int gen) {
        long start = System.nanoTime();
        try {
            if (ledger == null) ledger = new PuffLedger(SmokeProbe::air);
            if (ledgerGen != gen) {
                ledger.clear();
                lastBuilt = Built.NONE;
                ledgerGen = gen;
                ledgerSea = sea;
                lastRooms = null;
                lastRoomOrigin = null;
            }
            // seeds of older generations are dropped; one of a newer generation waits for its turn
            if (carry != null && carry.gen() <= gen) {
                if (carry.gen() == gen) ledger.add(carry.seed());
                carry = null;
            }
            if (carry == null) {
                for (Add a; (a = ADD.poll()) != null; ) {
                    if (a.gen() > gen) {
                        carry = a;
                        break;
                    }
                    if (a.gen() == gen) ledger.add(a.seed());
                }
            }
            WORKER_STEPS.addAndGet(ledger.advanceTo(now));
            Snapshot last = LATEST.get();
            byte[] ids = last.roomIds();
            int rx = last.roomX(), ry = last.roomY(), rz = last.roomZ();
            float[] ext = new float[64];
            byte[] ask = roomAsk;
            Rooms rooms = null;
            if (ask != null) {
                roomAsk = null;
                rx = askX;
                ry = askY;
                rz = askZ;
                rooms = Rooms.find(ask, ROOM_X, ROOM_Y, ROOM_Z, 63);
                ids = new byte[ask.length];
                for (int i = 0; i < ids.length; i++) ids[i] = (byte) rooms.id[i];
                lastRooms = rooms;
                lastRoomOrigin = new int[] {rx, ry, rz};
            }
            rooms = lastRooms;
            // indoor matter changes over minutes: recomputed with the rooms (every ROOM_EVERY ticks), else kept
            if (ask == null) ext = last.gen() == gen ? last.roomExt() : ext;
            else if (rooms != null && lastRoomOrigin != null) {
                double[] wind = new double[2];
                for (Rooms.Room room : rooms.rooms) {
                    if (room.openings() == 0 || room.id() >= 64) continue;
                    double ox = lastRoomOrigin[0] + room.ox(), oy = lastRoomOrigin[1] + room.oy(), oz = lastRoomOrigin[2] + room.oz();
                    air(game, oy, wind);
                    double k = BoxModel.rate(room.volume(), room.openings(), Math.hypot(wind[0], wind[1]));
                    PuffLedger l = ledger;
                    ext[room.id()] = (float) BoxModel.indoor(k, ago -> l.density(ox, oy, oz, now - Math.round(ago * 20)));
                }
            }
            int n = ledger.puffs();
            float[] puffs = new float[n * PuffLedger.STRIDE];
            long[] seedIds = new long[ledger.strikes()];
            double[] lag = new double[seedIds.length];
            int count = ledger.snapshot(puffs, seedIds, lag, now);
            double[] wind = new double[2];
            for (int i = 0; i < count; i++) {
                int o = i * PuffLedger.STRIDE;
                air(game, puffs[o + PuffLedger.Y], wind);
                puffs[o + PuffLedger.AGE] = (float) wind[0];
                puffs[o + PuffLedger.RISE] = (float) wind[1];
                // each strike's puffs are at its last step: moved to now along their velocities (the bricks of all strikes
                // are built at one instant)
                int si = (int) puffs[o + PuffLedger.HEAVY];
                double dt = si < lag.length ? lag[si] : 0;
                puffs[o + PuffLedger.X] += (float) (wind[0] * dt);
                puffs[o + PuffLedger.Z] += (float) (wind[1] * dt);
                puffs[o + PuffLedger.Y] += (float) (puffs[o + PuffLedger.VY] * dt);
                puffs[o + PuffLedger.SH] += (float) (puffs[o + PuffLedger.GH] * dt);
                puffs[o + PuffLedger.SV] += (float) (puffs[o + PuffLedger.GV] * dt);
            }
            // fire plumes laid from their law (ProbePlumes): they stand in place, the wind moves only their billows
            java.util.List<ProbePlumes.Plume> fires = plumes;
            long[] plumeIds = new long[fires.size()];
            if (!fires.isEmpty()) {
                float[] all = java.util.Arrays.copyOf(puffs, (count + fires.size() * ProbePlumes.MOST) * PuffLedger.STRIDE);
                for (int i = 0; i < plumeIds.length; i++) {
                    plumeIds[i] = fires.get(i).id();
                    count = ProbePlumes.write(fires.get(i), all, count, seedIds.length);
                }
                puffs = all;
            }
            Built built = lastBuilt.set().count() > 0 && last.gen() == gen && now - lastBuilt.tick() < BUILD_EVERY && now >= lastBuilt.tick()
                    && lastBuilt.count() > 0 == count > 0 && java.util.Arrays.equals(lastPlumes, plumeIds) ? lastBuilt : null;
            if (built == null) {
                long b0 = System.nanoTime();
                float[] drawn = Bricks.joinCaps(puffs, count);
                int drawnCount = drawn.length / PuffLedger.STRIDE;
                Bricks.Set set = Bricks.build(drawn, drawnCount, view, lastBuilt.set().bias());
                long b1 = System.nanoTime();
                BUILD_NANOS.addAndGet(b1 - b0);
                built = new Built(set, drawn, drawnCount, seedIds, now, (b1 - b0) / 1e6);
                lastBuilt = built;
                lastPlumes = plumeIds;
            }
            Snapshot next = new Snapshot(gen, puffs, count, seedIds, now, ids, rx, ry, rz, ext, built, plumeIds);
            // a reset since this turn began wins: its empty snapshot stays
            Snapshot was = LATEST.get();
            if (was.gen() == gen) LATEST.compareAndSet(was, next);
        } catch (RuntimeException e) {
            Incoming.LOG.error("[smoke-probe] worker failed", e);
        } finally {
            WORKER_NANOS.addAndGet(System.nanoTime() - start);
            BUSY.set(false);
        }
    }

    private static Rooms lastRooms;
    private static int[] lastRoomOrigin;

    /** World wind at game time and world height, m/s (neutral profile: the stability class is not observer-independent). */
    static void air(long game, double y, double[] out) {
        Wind w = Wind.at(game);
        double s = w.at(y - ledgerSea, Stability.alpha(Stability.D));
        out[0] = s * w.x();
        out[1] = s * w.z();
    }

    public static Snapshot snapshot() {
        return LATEST.get();
    }

    /**
     * The young cloud's drawn share of strike {@code id}'s own smoke and dust (its volume and matter rows): 0 while the
     * renderer draws and the published snapshot lists the strike (its puffs draw it from its blast), else 1: with the probe
     * off, its renderer failed, or the strike not drawn by the puffs yet.
     */
    public static double keep(long id) {
        if (!ON || !drawing) return 1;
        // a strike the puffs do not draw yet (model pending, behind the clock, re-integrating after a seek) keeps its young
        // cloud whole, so no strike is ever drawn by neither
        Snapshot snap = LATEST.get();
        return STRIKES.containsKey(id) && snap.has(id) ? 0 : 1;
    }

    /**
     * Whether fire plume {@code id} keeps the young cloud's plume row: false only while the renderer draws and the published
     * snapshot holds the plume's puffs, so no plume is ever drawn by neither or by both.
     */
    public static boolean keepPlume(long id) {
        if (!ON || !drawing) return true;
        return !LATEST.get().hasPlume(id);
    }

    /**
     * The share of strike {@code id}'s cap smoke shown now, seen in sky light {@code sky} (white wall at noon 1): the glowing
     * ball is the fire body, drawn by its own path, and melts the cap's smoke by its glow share, as the young cloud does
     * ({@code FarBlasts.heroes}: 1 − {@code CloudModel.glowShare}); 1 once the ball has cooled or the model is gone.
     */
    public static double capSmoke(long id, double sky, float partial) {
        Strike s = STRIKES.get(id);
        if (s == null || s.model == null) return 1;
        double age = Math.max(0, ua.zentix.incoming.client.TickTime.at(BlastTime.ticks(), partial) - s.born) / 20.0;
        return 1 - CloudModel.glowShare(s.model.kelvin(age), sky);
    }

    /** Whether strike {@code id}'s cloud is still guided (its model sampled: the young cloud's rise). */
    public static boolean guided(long id) {
        Strike s = STRIKES.get(id);
        return s != null && s.guide != null;
    }

    /** Strike {@code id}'s cap billow phase (0..1), fixed for its life. */
    public static double phase(long id) {
        long h = id * 0x9E3779B97F4A7C15L;
        return ((h >>> 40) & 0xFFFFFF) / (double) 0x1000000;
    }

    /** Whether strike {@code id} is known on the render thread (its puffs draw whole from the blast). */
    public static boolean known(long id) {
        return STRIKES.containsKey(id);
    }

    /** Dust albedo w' of strike {@code id}'s cap at its latest sample (the drawn dust's colour); a mid soil when unknown. */
    public static float[] albedo(long id) {
        Strike s = STRIKES.get(id);
        return s == null || s.samples == 0 ? NO_ALBEDO : s.albedo;
    }

    private static final float[] NO_ALBEDO = {0.7f, 0.7f, 0.7f};

    /** A rolled-up cap's torus share ({@code HeroShape.TORUS_MAX}): a strike's cap shape when unknown. */
    public static final double TORUS_ROLLED = 0.8;

    /** Strike {@code id}'s cap torus share at its latest sample (the young cloud's cap shape). */
    public static double torus(long id) {
        Strike s = STRIKES.get(id);
        return s == null ? TORUS_ROLLED : s.torus;
    }

    /** The floor under strike {@code id} (its server-measured surface), or the eye's sea level when unknown. */
    public static double floor(long id) {
        Strike s = STRIKES.get(id);
        return s == null ? sea : s.floor;
    }

    /** Strikes with seeds known on the render thread (stats line). */
    public static int strikes() {
        return STRIKES.size();
    }

    /** Worker ms since the last call, and steps (stats line). */
    public static double takeWorkerMs() {
        return WORKER_NANOS.getAndSet(0) / 1e6;
    }

    /** The last frame's eye and footprint per metre (render thread), for the worker's builds; null before the first frame. */
    private static volatile Bricks.View view;

    /** Render thread: the eye the next builds leave out the levels the march cannot read from ({@link Bricks#viewLevel}). */
    public static void view(double x, double y, double z, double pixelAngle) {
        view = new Bricks.View(x, y, z, pixelAngle);
    }

    /** Brick build ms (worker) since the last call (stats line). */
    public static double takeBuildMs() {
        return BUILD_NANOS.getAndSet(0) / 1e6;
    }

    public static long takeSteps() {
        return WORKER_STEPS.getAndSet(0);
    }
}
