package ua.zentix.incoming.client.fx.grid;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.probe.GasCells;
import ua.zentix.incoming.client.fx.probe.Rooms;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;
import ua.zentix.incoming.util.Terrain;

/**
 * Probe P1 "matter grid" in the game ({@code docs/design/smoke-grid-probe.md}): client-only, off by default
 * ({@code -Dincoming.smokeGrid=true}; with the matter probe's own switch on, that probe runs instead). With it off nothing
 * here runs and every hook returns the identity. With it on every strike's cloud smoke and dust is one matter grid from the
 * blast ({@link #keep} 0 once its grid draws): the cloud model's new matter as sources ({@link StrikeSource}), moved by the
 * strike's prescribed flow ({@link StrikeFlow}) and the local wind among blocks ({@link ProjectedWind} with its block
 * zones), stepped on the GPU at 20 Hz on motion age ({@link GridGpu}, mirroring {@link MatterGrid}), coarsening with the
 * matter's scale ({@link GridStrike#cellAt}); a late join or seek fast-forwards with long steps at the live level. Strikes
 * never interact (each its own grid in one brick pool). Render thread only, except the local wind solve (a worker).
 */
public final class GridProbe {
    private GridProbe() {}

    /** The switch: JVM property {@code incoming.smokeGrid}, read once; the matter probe ({@code incoming.smokeProbe}) wins. */
    public static final boolean ON = Boolean.getBoolean("incoming.smokeGrid") && !Boolean.getBoolean("incoming.smokeProbe");

    /** Steps a frame may take for strikes behind the clock (a late join or seek; live play takes one a tick). */
    static final int CATCH_UP_STEPS = 40;
    /** A strike's grid is dropped this long after the blast, s (its smoke long thinned to the floor). */
    static final double LIFE = 900;
    /** Local wind box around a strike among blocks: half width and height, m (1 m cells). */
    static final int LOCAL_HALF = 32, LOCAL_UP = 32;
    /** Lag (s) past which a drawn grid hands its cloud back to the young cloud. */
    static final double HOLD = 0.5;

    private static final ExecutorService WORKER = ON ? Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "Incoming Smoke Grid wind");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    }) : null;

    /**
     * The wind the strike's cloud model drifts in ({@link CloudModel#air}: the world's air at the blast, its 10 m wind and
     * profile over the explosion surface), so the grid carries matter as the model moves the thermal: one phenomenon, one
     * wind.
     */
    static final class ModelWind implements StrikeFlow.Wind {
        final CloudModel.Air air;
        final double surface;

        ModelWind(CloudModel.Air air, double surface) {
            this.air = air;
            this.surface = surface;
        }

        @Override
        public void at(double y, double[] out) {
            double s = air.wind(y - surface);
            out[0] = s * air.windX();
            out[1] = s * air.windZ();
        }
    }

    /** One strike's grid. */
    public static final class Live {
        final long id, born, gameAtBorn;
        final CloudModel model;
        final ProbeSeeds.Look look;
        final double x0, y0, z0, floorRel;
        final ModelWind wind;
        final StrikeFlow flow;
        final StrikeSource source;
        double cell, age;
        long steps;
        /** The pool copy holding the current state, and the flags buffer the last pass wrote. */
        int parity, rot;
        final Map<Long, Integer> bricks = new HashMap<>();
        CompletableFuture<ProjectedWind> localJob;
        ProjectedWind local;
        int localTex;
        int[] localSize = new int[3];
        double[] localMin = new double[3];
        /** Sub-steps of the last step (the allocation margin of the next). */
        int lastSubs = 1;
        boolean emptyOnce;
        /** Age at which the ball was first seen dark (NaN while it is there). */
        double ballGone = Double.NaN;

        Live(long id, long born, long gameAtBorn, CloudModel model, ProbeSeeds.Look look, double x, double y, double z, double floor, double sea) {
            this.id = id;
            this.born = born;
            this.gameAtBorn = gameAtBorn;
            this.model = model;
            this.look = look;
            this.x0 = x;
            this.y0 = y;
            this.z0 = z;
            this.floorRel = floor - y;
            this.wind = new ModelWind(model.air, y);
            this.flow = new StrikeFlow(model, look, x, y, z, floorRel, wind);
            this.source = new StrikeSource(model, look, x, y, z, floorRel);
            this.cell = GridStrike.cellAt(flow, 0, 0, GridStrike.FINEST, Double.POSITIVE_INFINITY);
        }

        double target(long now) {
            return Math.max(0, (now - born) / 20.0);
        }

        public long id() {
            return id;
        }

        public double cell() {
            return cell;
        }

        public int parity() {
            return parity;
        }

        public ProbeSeeds.Look look() {
            return look;
        }

        /**
         * The drawn detail's frame (presentation: billows; the grid's matter and where it is stay the transport's): the
         * thermal's centre (world) and radius, its translation, and for the two flow-noise phases ({@code grid/march.fsh}
         * {@code detail}) each phase's age and the centre's rise since that phase began, and phase 0's weight: cx, cy, cz,
         * r, vx, vz, rise0, rise1, age0, age1, weight0. The phase period grows with age, 3 s + age / 2 (3 s young, 30 s
         * after a minute: below half a vortex turn), through the phase 2 ln(1 + age / 6), so it never jumps.
         */
        public double[] detail() {
            double[] v = flow.vortex(age);
            double[] out = new double[11];
            System.arraycopy(v, 0, out, 0, 3);
            out[3] = v[6];
            out[4] = v[3];
            out[5] = v[5];
            double phase = 2 * Math.log1p(age / 6);
            for (int i = 0; i < 2; i++) {
                double u = (phase + 0.5 * i) % 1.0, began = Math.max(0, 6 * (Math.exp((phase - u) / 2) - 1));
                out[6 + i] = v[1] - flow.vortex(began)[1];
                out[8 + i] = age - began;
            }
            out[10] = 1 - Math.abs(2 * (phase % 1.0) - 1);
            return out;
        }

        /** Brick key ({@link #brickOf}) to pool slot. */
        public Map<Long, Integer> bricks() {
            return bricks;
        }
    }

    /** Brick coordinates of a brick key. */
    public static int[] brickOf(long k) {
        return new int[] {bx(k), by(k), bz(k)};
    }

    private record Pending(long id, CloudModel model, ProbeSeeds.Look look, long born, double x, double y, double z, double floor) {}

    private static final List<Pending> PENDING = new ArrayList<>();
    private static final Map<Long, Live> LIVE = new HashMap<>();
    /** Strikes whose grid draws (caught up with the clock): the young cloud draws none of their smoke and dust. */
    private static final java.util.Set<Long> DRAWN = new java.util.HashSet<>();
    private static volatile boolean drawing;

    public static void strike(long id, CloudModel model, ProbeSeeds.Look look, long born, double x, double y, double z, double floor) {
        if (!ON) return;
        PENDING.add(new Pending(id, model, look, born, x, y, z, floor));
    }

    public static void reset() {
        if (!ON) return;
        PENDING.clear();
        for (Live l : LIVE.values()) drop(l);
        LIVE.clear();
        DRAWN.clear();
        MARCHED.clear();
    }

    /** The renderer's frame result. */
    public static void drawing(boolean drew) {
        drawing = drew;
    }

    /** Strikes the march drew last frame (the nearest {@code GridPass.MAX_GRIDS}): only these hand the young cloud over. */
    private static final java.util.Set<Long> MARCHED = new java.util.HashSet<>();

    /** The march's grids this frame ({@code GridPass}). */
    public static void marched(java.util.Collection<Long> ids) {
        MARCHED.clear();
        MARCHED.addAll(ids);
    }

    /** Crossfade (s) from the young cloud to the grid once the ball has gone dark. */
    static final double HANDOFF_FADE = 1.0;
    /**
     * The young cloud's drawn share of strike {@code id}'s own smoke and dust: 1 while the grid does not draw it, and while
     * its ball is there or its gas still glows at all ({@link CloudModel#ballRadius}, {@link CloudModel#glowShare(double)}:
     * the fire body, which only the young cloud draws; the grid alone dropped the fire at 0.75 s, and the ball's radius or a
     * daylight glow share let go of it too early), then down to 0 over {@link #HANDOFF_FADE} (a crossfade; the grid draws
     * 1 - keep).
     */
    public static double keep(long id) {
        return ON && MARCHED.contains(id) ? handoff(id) : 1;
    }

    /** {@link #keep} before the march's choice: the young cloud's share were its grid drawn. */
    public static double handoff(long id) {
        if (!ON || !drawing || !DRAWN.contains(id)) return 1;
        Live l = LIVE.get(id);
        if (l == null) return 1;
        if (l.model.ballRadius(l.age) > 0 || CloudModel.glowShare(l.model.kelvin(l.age)) > 0) {
            l.ballGone = Double.NaN;
            return 1;
        }
        if (Double.isNaN(l.ballGone)) l.ballGone = l.age;
        return Math.clamp(1 - (l.age - l.ballGone) / HANDOFF_FADE, 0, 1);
    }

    public static boolean any() {
        return ON && !GridGpu.failed() && (!LIVE.isEmpty() || !PENDING.isEmpty());
    }

    public static Iterable<Live> live() {
        return LIVE.values();
    }

    private static double sea = Terrain.VANILLA_SEA;

    /** Render thread, once a frame before drawing: new strikes, every grid stepped to the motion clock. */
    public static void advance(ClientLevel level) {
        if (!ON || !GridGpu.ensure()) return;
        sea = Terrain.sea(level);
        long now = BlastTime.ticks();
        for (int i = PENDING.size() - 1; i >= 0; i--) {
            Pending p = PENDING.get(i);
            if (!p.model().ready()) {
                if (now - p.born() > 20 * 60 * 20) PENDING.remove(i);
                continue;
            }
            PENDING.remove(i);
            long game = level.getGameTime() - (now - p.born());
            Live l = new Live(p.id(), p.born(), game, p.model(), p.look(), p.x(), p.y(), p.z(), p.floor(), sea);
            startLocalWind(level, l);
            LIVE.put(p.id(), l);
        }
        // each strike its own share of the frame's steps: one strike fast-forwarding must not stall the others' clocks
        int share = Math.max(2, CATCH_UP_STEPS / Math.max(1, LIVE.size()));
        long t0 = System.nanoTime();
        for (Iterator<Live> it = LIVE.values().iterator(); it.hasNext(); ) {
            Live l = it.next();
            int budget = share;
            pollLocalWind(l);
            double target = l.target(now);
            if (l.age == 0 && l.steps == 0) {
                // the blast's first matter
                emit(level, l, 0);
                refresh(level, l);
            }
            while (l.age < target - 1e-9 && budget > 0) {
                double behind = target - l.age;
                double dt = behind > 2 * GridStrike.STEP ? fastStep(l, behind) : Math.min(GridStrike.STEP, behind);
                step(level, l, dt);
                budget--;
            }
            // drawn once within two steps of its clock, kept while within HOLD (a short lag must not hand the cloud back and forth)
            double behind = target - l.age;
            if (behind <= 2 * GridStrike.STEP && !l.bricks.isEmpty()) DRAWN.add(l.id);
            else if (behind > HOLD) DRAWN.remove(l.id);
            if (l.age > LIFE || l.bricks.isEmpty() && l.age > ProbeSeeds.end(l.model)) {
                drop(l);
                DRAWN.remove(l.id);
                it.remove();
            }
        }
        cpuNanos += System.nanoTime() - t0;
        second();
    }

    /** A fast-forward step: as long as one sub-step allows while the model still emits, then {@link GridStrike#OLD_STEP}. */
    static double fastStep(Live l, double behind) {
        double youngEnd = ProbeSeeds.end(l.model), dt;
        if (l.age < youngEnd) {
            double u = l.flow.maxSpeed(l.age) + MatterGrid.SETTLE[MatterGrid.COARSE], k = l.flow.maxDiffusivity(l.age, l.cell), c = l.cell;
            dt = Math.min(MatterGrid.COURANT * c / Math.max(u, 1e-9), MatterGrid.CFL * c * c / Math.max(2 * k, 1e-9));
            while (dt > GridStrike.STEP && MatterGrid.subSteps(u, k, dt, c) > 1) dt -= GridStrike.STEP;
            dt = Math.min(dt, MatterGrid.STRAIN / Math.max(l.flow.maxStrain(l.age), 1e-9));
            dt = Math.max(GridStrike.STEP, Math.floor(dt / GridStrike.STEP) * GridStrike.STEP);
            dt = Math.min(dt, youngEnd - l.age);
        } else dt = GridStrike.OLD_STEP;
        return Math.max(Math.min(dt, behind), 1e-3);
    }

    // ---- one step on the GPU

    private static final int[] FLAGS = new int[GridGpu.SLOTS];

    static void step(ClientLevel level, Live l, double dt) {
        l.flow.prepare(l.age + dt);
        int n = MatterGrid.subStepsOf(l.flow, l.age, dt, l.cell);
        double h = dt / n;
        int move = (int) Math.ceil(MatterGrid.COURANT) + 1;
        int margin = MatterGrid.MARGIN, alloc = Math.min(16, (n + 1) * move);
        l.lastSubs = n;
        if (!l.bricks.isEmpty()) {
            int[][] work = workLists(l);
            GL20.glUseProgram(GridGpu.transport);
            int prog = GridGpu.transport;
            uniform(prog, "Cell", (float) l.cell);
            uniform(prog, "H", (float) h);
            GL20.glUniform3f(loc(prog, "Settle"), (float) MatterGrid.SETTLE[0], (float) MatterGrid.SETTLE[1], (float) MatterGrid.SETTLE[2]);
            GL20.glUniform1i(loc(prog, "Margin"), margin);
            GL20.glUniform1i(loc(prog, "AllocMargin"), alloc);
            uniform(prog, "Floor", MatterGrid.FLOOR);
            GL30.glUniform1ui(loc(prog, "Step"), (int) l.steps);
            GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 3, GridGpu.solidBuf);
            GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 7, GridGpu.counterBuf);
            bindLocal(l, prog);
            int order = (int) (l.steps & 1);
            for (int i = 0; i < n; i++) {
                flowUniforms(l, prog, l.age + (i + 0.5) * h);
                for (int p = 0; p < 3; p++) {
                    int axis = order == 0 ? p : 2 - p;
                    IntBuffer b = MemoryUtil.memAllocInt(work[axis].length);
                    b.put(work[axis]).flip();
                    GridGpu.upload(GridGpu.workBuf, b);
                    MemoryUtil.memFree(b);
                    GL20.glUseProgram(prog);
                    GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, GridGpu.workBuf);
                    GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 4, GridGpu.FLAGS[l.rot]);
                    GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 5, GridGpu.FLAGS[(l.rot + 2) % 3]);
                    GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 6, GridGpu.FLAGS[(l.rot + 1) % 3]);
                    GL42.glBindImageTexture(0, GridGpu.POOL[l.parity], 0, true, 0, GL15.GL_READ_ONLY, GL30.GL_RGBA16F);
                    GL42.glBindImageTexture(1, GridGpu.POOL[1 - l.parity], 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
                    GL20.glUniform1i(loc(prog, "Axis"), axis);
                    GL20.glUniform1i(loc(prog, "Count"), work[axis].length / 8);
                    GL20.glUniform1i(loc(prog, "Round"), 1);
                    GL20.glUniform1i(loc(prog, "Pass"), 3 * i + p);
                    GL43.glDispatchCompute(work[axis].length / 8, 1, 1);
                    GridGpu.barrier();
                    l.parity = 1 - l.parity;
                    l.rot = (l.rot + 1) % 3;
                }
            }
            unbindLocal();
            cellSteps += (long) n * l.bricks.size() * MatterGrid.N;
            subSteps += n;
        }
        l.age += dt;
        l.steps++;
        emit(level, l, l.age);
        refresh(level, l);
        double want = GridStrike.cellAt(l.flow, l.age, 0, GridStrike.FINEST, Double.POSITIVE_INFINITY);
        // a full pool coarsens the strike early (counted): never silently lose matter
        // early enough that the coarse bricks fit beside the old ones (at most half as many in a cloud's shape)
        if (GridGpu.free() < Math.max(GridGpu.SLOTS / 16, l.bricks.size() / 2) && l.bricks.size() > 64) {
            want = Math.max(want, l.cell * 2);
            forced++;
        }
        while (l.cell < want - 1e-9) {
            if (!coarsen(level, l)) break;
            refresh(level, l);
        }
    }

    /** Per axis: for every brick, its slot, low and high neighbour slots and brick coordinates (8 ints). */
    static int[][] workLists(Live l) {
        int[][] w = new int[3][l.bricks.size() * 8];
        int i = 0;
        long[] keys = l.bricks.keySet().stream().mapToLong(Long::longValue).sorted().toArray();
        for (long k : keys) {
            int bx = bx(k), by = by(k), bz = bz(k), slot = l.bricks.get(k);
            for (int a = 0; a < 3; a++) {
                Integer lo = l.bricks.get(MatterGrid.key(bx - (a == 0 ? 1 : 0), by - (a == 1 ? 1 : 0), bz - (a == 2 ? 1 : 0)));
                Integer hi = l.bricks.get(MatterGrid.key(bx + (a == 0 ? 1 : 0), by + (a == 1 ? 1 : 0), bz + (a == 2 ? 1 : 0)));
                int o = i * 8;
                w[a][o] = slot;
                w[a][o + 1] = lo == null ? -1 : lo;
                w[a][o + 2] = hi == null ? -1 : hi;
                w[a][o + 4] = bx;
                w[a][o + 5] = by;
                w[a][o + 6] = bz;
            }
            i++;
        }
        return w;
    }

    static int bx(long k) {
        return (int) (k << 1 >> 43);
    }

    static int by(long k) {
        return (int) (k << 22 >> 43);
    }

    static int bz(long k) {
        return (int) (k << 43 >> 43);
    }

    /** The flow's uniforms at time t (StrikeFlow's thermal and outflow, the model wind's table). */
    static void flowUniforms(Live l, int prog, double t) {
        float[] wx = new float[48], wz = new float[48];
        double[] w = new double[2];
        double floor = l.y0 + l.floorRel;
        for (int i = 0; i < 48; i++) {
            double hgt = 2000 * Math.pow(i / 47.0, 2);
            l.wind.at(floor + hgt, w);
            wx[i] = (float) w[0];
            wz[i] = (float) w[1];
        }
        GL20.glUniform1fv(loc(prog, "WindX"), wx);
        GL20.glUniform1fv(loc(prog, "WindZ"), wz);
        boolean thermal = l.flow.thermal && t < l.flow.riseEnd;
        double[] v = thermal ? l.flow.vortex(t) : new double[7];
        GL20.glUniform4f(loc(prog, "Vortex"), (float) v[0], (float) v[1], (float) v[2], (float) Math.max(v[6], 0.5));
        GL20.glUniform4f(loc(prog, "VortexV"), (float) v[3], (float) v[4], (float) v[5], thermal ? 1 : 0);
        double[] g = l.flow.ground(t);
        GL20.glUniform4f(loc(prog, "Outflow"), (float) l.x0, (float) l.z0, (float) floor, (float) Math.max(StrikeFlow.OUTFLOW_DEPTH, 2 * g[2]));
        GL20.glUniform2f(loc(prog, "OutflowR"), (float) g[0], (float) (g[1] > 0 ? g[1] : 0));
        double scale = StrikeFlow.SCALE_CELLS * l.cell;
        GL20.glUniform3f(loc(prog, "Mix"), (float) (StrikeFlow.GROW_H * scale), (float) (StrikeFlow.GROW_V * scale), (float) StrikeFlow.BETA);
    }

    static void bindLocal(Live l, int prog) {
        GL20.glUniform3f(loc(prog, "LocalMin"), (float) l.localMin[0], (float) l.localMin[1], (float) l.localMin[2]);
        boolean on = l.localTex > 0;
        GL20.glUniform3f(loc(prog, "LocalSize"), on ? l.localSize[0] : 0, on ? l.localSize[1] : 0, on ? l.localSize[2] : 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + 9);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, on ? l.localTex : ua.zentix.incoming.client.fx.layer.Empty3D.texture());
        GL20.glUniform1i(loc(prog, "Local"), 9);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    static void unbindLocal() {
        GL13.glActiveTexture(GL13.GL_TEXTURE0 + 9);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
    }

    // ---- sources

    /** The model's new matter to age t into the grid (allocating the bricks its Gaussians reach). */
    static void emit(ClientLevel level, Live l, double t) {
        List<double[]> blobs = new ArrayList<>();
        l.source.emit((cx, cy, cz, sh, sv, e) -> blobs.add(new double[] {cx, cy, cz, Math.max(sh, 0.25 * l.cell), Math.max(sv, 0.25 * l.cell), e[0], e[1], e[2]}), t);
        if (blobs.isEmpty()) return;
        Map<Integer, List<Integer>> perSlot = new java.util.TreeMap<>();
        Map<Integer, Long> slotKey = new HashMap<>();
        double s = l.cell * MatterGrid.B;
        for (int g = 0; g < blobs.size(); g++) {
            double[] b = blobs.get(g);
            int x0 = (int) Math.floor((b[0] - 4 * b[3]) / s), x1 = (int) Math.floor((b[0] + 4 * b[3]) / s);
            int y0 = (int) Math.floor((b[1] - 4 * b[4]) / s), y1 = (int) Math.floor((b[1] + 4 * b[4]) / s);
            int z0 = (int) Math.floor((b[2] - 4 * b[3]) / s), z1 = (int) Math.floor((b[2] + 4 * b[3]) / s);
            for (int z = z0; z <= z1; z++)
                for (int y = y0; y <= y1; y++)
                    for (int x = x0; x <= x1; x++) {
                        int slot = obtain(level, l, x, y, z);
                        if (slot < 0) {
                            lostBlobs++;
                            continue;
                        }
                        perSlot.computeIfAbsent(slot, k -> new ArrayList<>()).add(g);
                        slotKey.put(slot, MatterGrid.key(x, y, z));
                    }
        }
        FloatBuffer fb = MemoryUtil.memAllocFloat(blobs.size() * 8);
        for (double[] b : blobs) for (int i = 0; i < 8; i++) fb.put((float) b[i]);
        fb.flip();
        GridGpu.upload(GridGpu.blobBuf, fb);
        MemoryUtil.memFree(fb);
        int items = perSlot.size(), total = 0;
        for (List<Integer> v : perSlot.values()) total += v.size();
        IntBuffer work = MemoryUtil.memCallocInt(items * 8), list = MemoryUtil.memAllocInt(Math.max(total, 1));
        int first = 0, i = 0;
        for (var e : perSlot.entrySet()) {
            long k = slotKey.get(e.getKey());
            work.put(i * 8, e.getKey()).put(i * 8 + 1, first).put(i * 8 + 2, e.getValue().size());
            work.put(i * 8 + 4, bx(k)).put(i * 8 + 5, by(k)).put(i * 8 + 6, bz(k));
            for (int g : e.getValue()) list.put(g);
            first += e.getValue().size();
            i++;
        }
        list.flip();
        GridGpu.upload(GridGpu.workBuf, work);
        GridGpu.upload(GridGpu.listBuf, list);
        MemoryUtil.memFree(work);
        MemoryUtil.memFree(list);
        int prog = GridGpu.deposit;
        GL20.glUseProgram(prog);
        GL42.glBindImageTexture(0, GridGpu.POOL[l.parity], 0, true, 0, GL15.GL_READ_WRITE, GL30.GL_RGBA16F);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, GridGpu.workBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 3, GridGpu.solidBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 6, GridGpu.FLAGS[l.rot]);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 8, GridGpu.blobBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 9, GridGpu.listBuf);
        GL20.glUniform1i(loc(prog, "Count"), items);
        uniform(prog, "Cell", (float) l.cell);
        GL20.glUniform1i(loc(prog, "Margin"), MatterGrid.MARGIN);
        GL20.glUniform1i(loc(prog, "AllocMargin"), Math.min(16, (l.lastSubs + 1) * ((int) Math.ceil(MatterGrid.COURANT) + 1)));
        GL43.glDispatchCompute(items, 1, 1);
        GridGpu.barrier();
    }

    /** The slot of brick (x, y, z) of the strike's grid, allocated with its solid mask if new; -1 when the pool is full. */
    static int obtain(ClientLevel level, Live l, int x, int y, int z) {
        long k = MatterGrid.key(x, y, z);
        Integer s = l.bricks.get(k);
        if (s != null) return s;
        int slot = GridGpu.allocate(solidMask(level, l.cell, x, y, z));
        if (slot >= 0) l.bricks.put(k, slot);
        return slot;
    }

    /**
     * Solid cells of a brick: the block at each cell's centre holds gas on all three axes ({@code GasCells.flagsOf}, the
     * probe's gas tags). Only loaded chunks; elsewhere open air.
     */
    static int[] solidMask(ClientLevel level, double cell, int bx, int by, int bz) {
        int[] m = new int[GridGpu.SOLID_WORDS];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int x0 = (int) Math.floor((bx * 16 + 0.5) * cell), x1 = (int) Math.floor((bx * 16 + 15.5) * cell);
        int y0 = (int) Math.floor((by * 16 + 0.5) * cell), y1 = (int) Math.floor((by * 16 + 15.5) * cell);
        int z0 = (int) Math.floor((bz * 16 + 0.5) * cell), z1 = (int) Math.floor((bz * 16 + 15.5) * cell);
        if (y1 < level.getMinBuildHeight() || y0 >= level.getMaxBuildHeight()) return m;
        // a brick wholly in air sections is open (most bricks: no block reads)
        boolean anyBlocks = false;
        for (int cx = x0 >> 4; cx <= x1 >> 4 && !anyBlocks; cx++)
            for (int cz = z0 >> 4; cz <= z1 >> 4 && !anyBlocks; cz++) {
                LevelChunk ch = level.getChunkSource().getChunk(cx, cz, false);
                if (ch == null) continue;
                for (int sy = Math.max(y0, level.getMinBuildHeight()) >> 4; sy <= Math.min(y1, level.getMaxBuildHeight() - 1) >> 4; sy++) {
                    LevelChunkSection sec = ch.getSection(ch.getSectionIndexFromSectionY(sy));
                    if (!sec.hasOnlyAir()) {
                        anyBlocks = true;
                        break;
                    }
                }
            }
        if (!anyBlocks) return m;
        for (int i = 0; i < MatterGrid.N; i++) {
            int x = i % 16, y = (i / 16) % 16, z = i / 256;
            int wx = (int) Math.floor((bx * 16 + x + 0.5) * cell), wy = (int) Math.floor((by * 16 + y + 0.5) * cell), wz = (int) Math.floor((bz * 16 + z + 0.5) * cell);
            if (wy < level.getMinBuildHeight() || wy >= level.getMaxBuildHeight()) continue;
            LevelChunk ch = level.getChunkSource().getChunk(wx >> 4, wz >> 4, false);
            if (ch == null) continue;
            if ((GasCells.flagsOf(ch.getBlockState(p.set(wx, wy, wz))) & Rooms.SOLID) == Rooms.SOLID) m[i >> 5] |= 1 << (i & 31);
        }
        return m;
    }

    /** The world as solid blocks (gas-holding, loaded chunks) for the CPU's local wind and the tests' views. */
    static boolean blockSolid(ClientLevel level, int x, int y, int z) {
        if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) return false;
        LevelChunk ch = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
        if (ch == null) return false;
        return (GasCells.flagsOf(ch.getBlockState(new BlockPos(x, y, z))) & Rooms.SOLID) == Rooms.SOLID;
    }

    // ---- allocation after a step

    /**
     * Reads the flags the GPU left (matter and the faces it is near) and fits the strike's bricks to them, as the CPU
     * grid's halo and round do: neighbours that matter can reach in the next step are allocated, empty bricks nothing can
     * reach are freed.
     */
    static void refresh(ClientLevel level, Live l) {
        if (l.bricks.isEmpty()) return;
        GridGpu.readFlags(l.rot, FLAGS);
        List<long[]> add = new ArrayList<>();
        int[] freeList = new int[l.bricks.size()];
        int nFree = 0;
        for (var e : l.bricks.entrySet()) {
            int f = FLAGS[e.getValue()];
            if ((f & 1) == 0) continue;
            int edges = f >>> 7 & 63;
            long k = e.getKey();
            int bx = bx(k), by = by(k), bz = bz(k);
            int xl = (edges & 1) != 0 ? -1 : 0, xh = (edges & 2) != 0 ? 1 : 0, yl = (edges & 4) != 0 ? -1 : 0, yh = (edges & 8) != 0 ? 1 : 0,
                    zl = (edges & 16) != 0 ? -1 : 0, zh = (edges & 32) != 0 ? 1 : 0;
            for (int dz = zl; dz <= zh; dz++)
                for (int dy = yl; dy <= yh; dy++)
                    for (int dx = xl; dx <= xh; dx++) if (dx != 0 || dy != 0 || dz != 0) add.add(new long[] {bx + dx, by + dy, bz + dz});
        }
        java.util.Set<Long> wanted = new java.util.HashSet<>();
        for (long[] a : add) wanted.add(MatterGrid.key((int) a[0], (int) a[1], (int) a[2]));
        for (Iterator<Map.Entry<Long, Integer>> it = l.bricks.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if ((FLAGS[e.getValue()] & 1) != 0 || wanted.contains(e.getKey())) continue;
            freeList[nFree++] = e.getValue();
            it.remove();
        }
        GridGpu.release(freeList, nFree);
        for (long[] a : add) if (obtain(level, l, (int) a[0], (int) a[1], (int) a[2]) < 0) lostBlobs++;
    }

    // ---- coarsening

    /** One level coarser; false (nothing changed, counted) when the pool cannot hold the coarse bricks beside the old. */
    static boolean coarsen(ClientLevel level, Live l) {
        if (l.bricks.isEmpty()) {
            l.cell *= 2;
            return true;
        }
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (long k : l.bricks.keySet()) {
            minX = Math.min(minX, bx(k));
            minY = Math.min(minY, by(k));
            minZ = Math.min(minZ, bz(k));
            maxX = Math.max(maxX, bx(k));
            maxY = Math.max(maxY, by(k));
            maxZ = Math.max(maxZ, bz(k));
        }
        int sx = maxX - minX + 1, sy = maxY - minY + 1, sz = maxZ - minZ + 1;
        int[] map = new int[sx * sy * sz];
        for (var e : l.bricks.entrySet()) {
            long k = e.getKey();
            map[bx(k) - minX + sx * (by(k) - minY + sy * (bz(k) - minZ))] = e.getValue() + 1;
        }
        java.util.TreeSet<Long> coarse = new java.util.TreeSet<>();
        for (long k : l.bricks.keySet()) coarse.add(MatterGrid.key(Math.floorDiv(bx(k), 2), Math.floorDiv(by(k), 2), Math.floorDiv(bz(k), 2)));
        if (GridGpu.free() < coarse.size()) {
            coarsenRefused++;
            return false;
        }
        Map<Long, Integer> old = new HashMap<>(l.bricks);
        l.bricks.clear();
        l.cell *= 2;
        IntBuffer work = MemoryUtil.memCallocInt(coarse.size() * 8);
        int i = 0;
        for (long k : coarse) {
            int slot = obtain(level, l, bx(k), by(k), bz(k));
            if (slot < 0) {
                lostBlobs++;
                continue;
            }
            work.put(i * 8, slot).put(i * 8 + 4, bx(k)).put(i * 8 + 5, by(k)).put(i * 8 + 6, bz(k));
            i++;
        }
        work.limit(i * 8);
        GridGpu.upload(GridGpu.workBuf, work);
        MemoryUtil.memFree(work);
        IntBuffer mb = MemoryUtil.memAllocInt(map.length);
        mb.put(map).flip();
        GridGpu.upload(GridGpu.mapBuf, mb);
        MemoryUtil.memFree(mb);
        int prog = GridGpu.coarsen;
        GL20.glUseProgram(prog);
        GL42.glBindImageTexture(0, GridGpu.POOL[l.parity], 0, true, 0, GL15.GL_READ_ONLY, GL30.GL_RGBA16F);
        GL42.glBindImageTexture(1, GridGpu.POOL[1 - l.parity], 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 2, GridGpu.workBuf);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 6, GridGpu.FLAGS[l.rot]);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 9, GridGpu.mapBuf);
        GL20.glUniform1i(loc(prog, "Count"), i);
        GL20.glUniform3i(loc(prog, "OldMin"), minX, minY, minZ);
        GL20.glUniform3i(loc(prog, "OldSize"), sx, sy, sz);
        GL20.glUniform1i(loc(prog, "Margin"), MatterGrid.MARGIN);
        GL20.glUniform1i(loc(prog, "AllocMargin"), 16);
        GL43.glDispatchCompute(i, 1, 1);
        GridGpu.barrier();
        l.parity = 1 - l.parity;
        int[] oldSlots = old.values().stream().mapToInt(Integer::intValue).toArray();
        GridGpu.release(oldSlots, oldSlots.length);
        coarsenings++;
        return true;
    }

    // ---- local wind among blocks

    /** Copies the blocks around a strike and solves its local wind on the worker when blocks stand above its floor. */
    static void startLocalWind(ClientLevel level, Live l) {
        int fx = (int) Math.floor(l.x0) - LOCAL_HALF, fy = (int) Math.floor(l.y0 + l.floorRel), fz = (int) Math.floor(l.z0) - LOCAL_HALF;
        int nx = 2 * LOCAL_HALF, ny = LOCAL_UP, nz = 2 * LOCAL_HALF;
        boolean[] solid = new boolean[nx * ny * nz];
        boolean obstacle = false;
        for (int k = 0; k < nz; k++)
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++) {
                    boolean s = blockSolid(level, fx + i, fy + j, fz + k);
                    solid[i + nx * (j + ny * k)] = s;
                    if (s && j >= 1) obstacle = true;
                }
        if (!obstacle) return;
        l.localMin[0] = fx;
        l.localMin[1] = fy;
        l.localMin[2] = fz;
        l.localSize[0] = nx;
        l.localSize[1] = ny;
        l.localSize[2] = nz;
        // the model's wind: the box's steady field (the strike's flow adds its thermal and outflow)
        ModelWind w = l.wind;
        MatterGrid.Blocks blocks = (x, y, z) -> {
            int i = x - fx, j = y - fy, k = z - fz;
            if (j < 0) return true;
            if (i < 0 || k < 0 || i >= nx || j >= ny || k >= nz) return false;
            return solid[i + nx * (j + ny * k)];
        };
        l.localJob = CompletableFuture.supplyAsync(() -> new ProjectedWind(1, fx, fy, fz, fx + nx, fy + ny, fz + nz, blocks, w, true), WORKER);
    }

    static void pollLocalWind(Live l) {
        if (l.localJob == null || !l.localJob.isDone()) return;
        try {
            ProjectedWind pw = l.localJob.join();
            l.local = pw;
            l.flow.among(pw).deflectAt((x, y, z) -> {
                int i = x - pw.ix0, j = y - pw.iy0, k = z - pw.iz0;
                return i >= 0 && j >= 0 && k >= 0 && i < pw.nx && j < pw.ny && k < pw.nz && pw.solid[pw.id(i, j, k)];
            });
            int nx = pw.nx, ny = pw.ny, nz = pw.nz;
            FloatBuffer b = MemoryUtil.memAllocFloat(nx * ny * nz * 4);
            for (int k = 0; k < nz; k++)
                for (int j = 0; j < ny; j++)
                    for (int i = 0; i < nx; i++) {
                        b.put((float) pw.ux[pw.fx(i, j, k)]).put((float) pw.uy[pw.fy(i, j, k)]).put((float) pw.uz[pw.fz(i, j, k)]);
                        b.put(pw.solid[pw.id(i, j, k)] ? -1f : (float) pw.kb[pw.id(i, j, k)]);
                    }
            b.flip();
            // the frame leaves unpack offsets set (the light map sets a row length every tick): reset them for this upload
            for (int u : new int[] {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT,
                    GL12.GL_UNPACK_SKIP_IMAGES})
                com.mojang.blaze3d.platform.GlStateManager._pixelStore(u, 0);
            com.mojang.blaze3d.platform.GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
            GL15.glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_UNPACK_BUFFER, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0 + 9);
            int t = GL11.glGenTextures();
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, t);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_MAX_LEVEL, 0);
            GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_RGBA32F, nx, ny, nz, 0, GL11.GL_RGBA, GL11.GL_FLOAT, b);
            GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
            GL13.glActiveTexture(GL13.GL_TEXTURE0);
            MemoryUtil.memFree(b);
            l.localTex = t;
            Incoming.LOG.info(String.format(Locale.ROOT, "[smoke-grid] local wind for strike %d: %d x %d x %d cells, |div| %.2f -> %.1e, front-eddy K max %.2f",
                    l.id, nx, ny, nz, pw.divBefore, pw.divAfter, pw.kbMax));
        } catch (RuntimeException e) {
            Incoming.LOG.error("[smoke-grid] local wind failed", e);
        }
        l.localJob = null;
    }

    static void drop(Live l) {
        int[] slots = l.bricks.values().stream().mapToInt(Integer::intValue).toArray();
        if (GridGpu.ready) GridGpu.release(slots, slots.length);
        l.bricks.clear();
        if (l.localTex > 0) GL11.glDeleteTextures(l.localTex);
        l.localTex = 0;
        if (l.localJob != null) l.localJob.cancel(false);
    }

    // ---- stats

    static long cellSteps, subSteps, lostBlobs, forced, coarsenings, coarsenRefused, cpuNanos;
    private static long lastSecond = System.nanoTime(), lastCellSteps;

    private static void second() {
        long now = System.nanoTime();
        if (now - lastSecond < 1_000_000_000L) return;
        double dt = (now - lastSecond) * 1e-9;
        GridGpu.readCounters();
        int bricks = 0;
        double finest = Double.POSITIVE_INFINITY;
        for (Live l : LIVE.values()) {
            bricks += l.bricks.size();
            finest = Math.min(finest, l.cell);
        }
        double rate = (cellSteps - lastCellSteps) / dt;
        Incoming.LOG.info(String.format(Locale.ROOT,
                "[smoke-grid] grids %d bricks %d cells %.2fM finest %.1f m cellSteps %.1fM/s traffic %.2f GB/s subSteps %d steppedBricks %d lost %.3f m2 clamped %.3f m2 poolFull %d forcedCoarsen %d coarsenings %d refused %d free %d cpu %.1f ms/s",
                LIVE.size(), bricks, bricks * (double) MatterGrid.N / 1e6, Double.isInfinite(finest) ? 0 : finest, rate / 1e6,
                rate * MatterGrid.BYTES_PER_CELL_STEP / 1e9, subSteps, GridGpu.steppedBricks, GridGpu.lostMilli * 1e-6, GridGpu.clampedMilli * 1e-6, lostBlobs, forced,
                coarsenings, coarsenRefused, GridGpu.free(), cpuNanos * 1e-6 / dt));
        lastSecond = now;
        lastCellSteps = cellSteps;
        cpuNanos = 0;
    }

    private static final Map<String, Integer> LOCS = new HashMap<>();

    static int loc(int prog, String name) {
        return LOCS.computeIfAbsent(prog + ":" + name, k -> GL20.glGetUniformLocation(prog, name));
    }

    static void uniform(int prog, String name, float v) {
        GL20.glUniform1f(loc(prog, name), v);
    }

    static {
        Arrays.fill(FLAGS, 0);
    }
}
