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
 * strikes seed the {@link PuffLedger} on a worker thread at the young cloud's apex; each client tick the worker steps the
 * ledger to the motion clock, refreshes rooms when asked and publishes an immutable {@link Snapshot}; the renderer
 * ({@code fx/layer/ProbePass}) draws it; the young cloud fades by {@link #keep} as the puffs appear.
 */
public final class SmokeProbe {
    private SmokeProbe() {}

    /** The switch: JVM property {@code incoming.smokeProbe}, read once. */
    public static final boolean ON = Boolean.getBoolean("incoming.smokeProbe");

    /** What the worker publishes: puffs ({@link PuffLedger#STRIDE} floats; AGE holds vx, RISE vz), rooms. */
    public record Snapshot(int gen, float[] puffs, int count, long[] ids, long tick, byte[] roomIds, int roomX, int roomY, int roomZ, float[] roomExt) {
        static Snapshot empty(int gen) {
            return new Snapshot(gen, new float[0], 0, new long[0], 0, null, 0, 0, 0, new float[64]);
        }

        boolean has(long id) {
            for (long i : ids) if (i == id) return true;
            return false;
        }
    }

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
    /** Worker only: the ledger's generation, its sea level (captured with its first seed), a seed of a newer generation. */
    private static int ledgerGen = -1;
    private static double ledgerSea = Terrain.VANILLA_SEA;
    private static Add carry;
    private static final AtomicLong WORKER_NANOS = new AtomicLong(), WORKER_STEPS = new AtomicLong();
    private static volatile int sea = Terrain.VANILLA_SEA;
    private static PuffLedger ledger;

    /** A strike waiting for its model's ground dust ({@code CloudModel.ready}). */
    private record Pending(long id, CloudModel model, long born, double x, double y, double z, double floor) {}

    /** Per strike on the render thread: seed age, cap sigma, cap centre at the seed, handover latch. */
    private static final class Strike {
        final long id, born;
        final double seedAge, sigma, x, y, z, floor;
        double share;

        Strike(long id, long born, double seedAge, double sigma, double x, double y, double z, double floor) {
            this.floor = floor;
            this.id = id;
            this.born = born;
            this.seedAge = seedAge;
            this.sigma = sigma;
            this.x = x;
            this.y = y;
            this.z = z;
        }
    }

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<Long, Strike> STRIKES = new HashMap<>();
    private static volatile byte[] roomAsk;
    private static volatile int askX, askY, askZ;
    private static int roomTick;

    /** A strike's cloud was built (live or resent): its seed waits for the model's ground dust. */
    public static void strike(long id, CloudModel model, long born, double x, double y, double z, double floor) {
        if (!ON) return;
        PENDING.add(new Pending(id, model, born, x, y, z, floor));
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
            double ts = ProbeSeeds.seedAge(p.model());
            long seedTick = p.born() + Math.round(ts * 20);
            long gameAtSeed = level.getGameTime() - (now - seedTick);
            PuffLedger.Seed seed = ProbeSeeds.seed(p.id(), p.model(), p.born(), gameAtSeed, p.x(), p.y(), p.z(), p.floor());
            ADD.add(new Add(gen, seed));
            double[] r = seed.rows();
            STRIKES.put(p.id(), new Strike(p.id(), p.born(), ts, ProbeSeeds.capSigma(p.model()) * PuffLedger.CAP_PUFF, r[PuffLedger.X], r[PuffLedger.Y],
                    r[PuffLedger.Z], p.floor()));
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

    /** A strike whose model is not ready this long after its birth is dropped, ticks. */
    static final long PENDING_TICKS = 20 * 60 * 20;

    /** The worker's turn: add seeds, step to {@code now}, rooms if asked, publish. */
    private static void work(long now, long game, int gen) {
        long start = System.nanoTime();
        try {
            if (ledger == null) ledger = new PuffLedger(SmokeProbe::air);
            if (ledgerGen != gen) {
                ledger.clear();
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
            int count = ledger.snapshot(puffs, seedIds);
            double[] wind = new double[2];
            for (int i = 0; i < count; i++) {
                int o = i * PuffLedger.STRIDE;
                air(game, puffs[o + PuffLedger.Y], wind);
                puffs[o + PuffLedger.AGE] = (float) wind[0];
                puffs[o + PuffLedger.RISE] = (float) wind[1];
            }
            Snapshot next = new Snapshot(gen, puffs, count, seedIds, now, ids, rx, ry, rz, ext);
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
     * The young cloud's drawn share (1 − h, {@link Handover}) for strike {@code id} at cloud age {@code age} s seen from
     * the eye at (ex, ey, ez); 1 with the probe off or before its seed. Latched: never returns.
     */
    public static double keep(long id, double age, double ex, double ey, double ez) {
        if (!ON) return 1;
        Strike s = STRIKES.get(id);
        // the young cloud stays whole until the probe draws this strike's puffs (renderer failed, seek re-integrating)
        if (s == null || !drawing || !LATEST.get().has(id)) return 1;
        double d = Math.sqrt((s.x - ex) * (s.x - ex) + (s.y - ey) * (s.y - ey) + (s.z - ez) * (s.z - ez));
        double h = Handover.share(age, Handover.start(s.seedAge, s.sigma, PuffLedger.GROW_H, d), Handover.length(s.seedAge));
        s.share = Math.max(s.share, h);
        return 1 - s.share;
    }

    /** The puffs' drawn share h of strike {@code id} now (the latch {@link #keep} keeps; updated by the frame). */
    public static double share(long id, double ex, double ey, double ez) {
        Strike s = STRIKES.get(id);
        if (s == null) return 0;
        double age = Math.max(0, BlastTime.ticks() - s.born) / 20.0;
        return 1 - keep(id, age, ex, ey, ez);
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

    public static long takeSteps() {
        return WORKER_STEPS.getAndSet(0);
    }
}
