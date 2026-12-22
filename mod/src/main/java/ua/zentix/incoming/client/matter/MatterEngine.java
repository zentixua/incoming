package ua.zentix.incoming.client.matter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL32C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Smoke, dust and haze as matter carried by a solved flow of air (docs/design/matter-engine.md). Holds the state on the GPU and
 * steps it; knows no weapon. Everything here is called with a GL 4.3 context; state it binds is the caller's to restore.
 */
public final class MatterEngine {
    /** Atlas width of a brick with its apron, and of its light. */
    static final int PAD = 18, LIGHT = 10;
    private static final int PAGE_X = 64, PAGE_Y = 32, PAGE_Z = 64, STAT = 12;
    /** Sources a step takes. */
    static final int MOST = 1024;

    /** Laws every source and step share. All lengths in metres, times in seconds. */
    public static final class Law {
        /** World wind at {@link #windHeight} above {@link #ground}, m/s. */
        public float windX, windZ, windHeight = 10, ground;
        public float confinement = .25f, dustWeight = .03f, fall = (float) ua.zentix.incoming.client.matter.source.Grains.COARSE_SETTLE, stable = 1.5e-4f, cooling = .02f;
        /** Fall of thrown grains, m/s: millimetre soil and drops (est.; 1 mm falls at 4–7 m/s). */
        public float drop = 5;
        /** Seconds in which clean air, and air with matter, return to the world wind. */
        public float calmClean = 6, calmMatter = 60;
        public int sweeps = 5;
        public float over = 1.5f;
        /** Optical depth of a cell below which matter is not worth a brick, and buoyancy likewise. */
        public float faint = 4e-4f, tepid = .05f;
        /** Largest angle of a cell seen from the eye, rad. */
        public float angle = .011f;
    }

    private record Reading(int buffer, long fence, int[] born) {}

    public final Law law = new Law();
    final MatterGrid grid;
    private final MatterBlocks blocks;
    private final int ax, ay, az;
    private final MatterGl.Program advU, advM, srcM, curl, force, weigh, restrict, apron, pInit, smooth, project, birth, stats, light, march, coords;
    private final MatterGl.Program[] all;
    /** Velocity and two scratch volumes, matter twice, pressure, openness, light, pages. */
    private final int u, u1, phi, p, a, lt, page;
    /** Mist, thrown grains and the dust's colour beside {@link #m}. */
    private int n, n1;
    private int m, m1;
    /** Carried coordinates of the detail noise, two phases, and the volume the next step is written to. */
    private final int[] carried = new int[2];
    private int carriedNext;
    private final int noise;
    private final float[] phaseSeed = {0, 17.3f};
    /** Seconds a phase of the detail lives. */
    private static final float PHASE = 2.4f;
    private final int bricks, lists, sources, sums, spare;
    private final Waves waves = new Waves();
    private final int[] offset = new int[MatterGrid.LEVELS], count = new int[MatterGrid.LEVELS];
    private int total;
    private final int[] record = new int[MatterGrid.WORDS];
    private final ByteBuffer open = BufferUtils.createByteBuffer(PAD * PAD * PAD * 4);
    private final List<Reading> readings = new ArrayList<>();
    private final List<Integer> idleBuffers = new ArrayList<>();
    private int steps;
    private float time;
    private final int[] low = new int[3 * MatterGrid.LEVELS];
    private float eyeX, eyeY, eyeZ;
    /** Sums of the last reading over the finest cells: soot, dust, coarse dust, heat; for checks. */
    public final double[] totals = new double[4];
    public double worstDivergence, topSpeed;
    /** Cells that hold no number. */
    public long broken;
    /** Highest finest-level brick with matter, for checks. */
    public float top;

    public MatterEngine(int slots, MatterBlocks blocks) {
        this.blocks = blocks;
        ax = 8; ay = 8; az = (slots + 63) / 64;
        grid = new MatterGrid(ax * ay * az, blocks);
        advU = new MatterGl.Program("adv_u"); advM = new MatterGl.Program("adv_m"); srcM = new MatterGl.Program("src_m"); weigh = new MatterGl.Program("weigh"); curl = new MatterGl.Program("curl");
        force = new MatterGl.Program("force"); restrict = new MatterGl.Program("restrict"); apron = new MatterGl.Program("apron"); pInit = new MatterGl.Program("p_init");
        smooth = new MatterGl.Program("smooth"); project = new MatterGl.Program("project"); birth = new MatterGl.Program("birth"); stats = new MatterGl.Program("stats");
        light = new MatterGl.Program("light"); march = new MatterGl.Program("march"); coords = new MatterGl.Program("coords");
        all = new MatterGl.Program[]{advU, advM, srcM, weigh, curl, force, restrict, apron, pInit, smooth, project, birth, stats, light, march, coords};
        int x = ax * PAD, y = ay * PAD, z = az * PAD;
        u = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); u1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); phi = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true);
        m = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); m1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); n = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true); n1 = MatterGl.volume(MatterGl.RGBA16F, x, y, z, true);
        p = MatterGl.volume(MatterGl.R32F, x, y, z, true); a = MatterGl.volume(GL11C.GL_RGBA8, x, y, z, false);
        lt = MatterGl.volume(MatterGl.RGBA16F, ax * LIGHT, ay * LIGHT, az * LIGHT, true);
        for (int i = 0; i < 2; i++) carried[i] = MatterGl.volume(MatterGl.RGBA16F, ax * LIGHT, ay * LIGHT, az * LIGHT, true);
        carriedNext = MatterGl.volume(MatterGl.RGBA16F, ax * LIGHT, ay * LIGHT, az * LIGHT, true);
        noise = MatterGl.volume(GL11C.GL_RGBA8, 64, 64, 64, true);
        for (int w : new int[]{GL11C.GL_TEXTURE_WRAP_S, GL11C.GL_TEXTURE_WRAP_T, GL12C.GL_TEXTURE_WRAP_R}) GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, w, GL11C.GL_REPEAT);
        MatterGl.Program make = new MatterGl.Program("noise"); make.use(); MatterGl.write(0, noise, GL11C.GL_RGBA8); GL43C.glDispatchCompute(8, 8, 8); MatterGl.barrier(); GL20C.glDeleteProgram(make.id);
        page = MatterGl.volume(GL30C.GL_R16UI, PAGE_X, PAGE_Y, PAGE_Z * MatterGrid.LEVELS, false);
        clearPages();
        bricks = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, (long) grid.slots * MatterGrid.WORDS * 4, GL15C.GL_DYNAMIC_DRAW);
        lists = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * 4L, GL15C.GL_DYNAMIC_DRAW);
        spare = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, grid.slots * 4L, GL15C.GL_DYNAMIC_DRAW);
        sources = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, 16 + (long) MOST * Release.BYTES, GL15C.GL_DYNAMIC_DRAW);
        sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, MOST * 4L, GL15C.GL_DYNAMIC_DRAW);
        float[] cell = new float[24], ratio = new float[24];
        for (int l = 0; l < 8; l++) {
            cell[3 * l] = cell[3 * l + 2] = MatterGrid.ACROSS[l]; cell[3 * l + 1] = MatterGrid.UP[l];
            ratio[3 * l] = ratio[3 * l + 2] = 2; ratio[3 * l + 1] = MatterGrid.ratioUp(l);
        }
        for (MatterGl.Program q : all) {
            q.use(); GL20C.glUniform3fv(q.at("CELL"), cell); GL20C.glUniform3fv(q.at("RAT"), ratio); q.f3("SZ", x, y, z);
        }
    }

    /** Frees everything on the GPU. */
    public void close() {
        for (MatterGl.Program q : all) GL20C.glDeleteProgram(q.id);
        GL11C.glDeleteTextures(new int[]{u, u1, phi, p, a, lt, page, m, m1, n, n1, carried[0], carried[1], carriedNext, noise});
        GL15C.glDeleteBuffers(new int[]{bricks, lists, sources, sums, spare}); waves.close();
        for (Reading r : readings) { GL32C.glDeleteSync(r.fence); GL15C.glDeleteBuffers(r.buffer); }
        for (int b : idleBuffers) GL15C.glDeleteBuffers(b);
    }

    private void clearPages() {
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, page);
        GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, PAGE_X, PAGE_Y, PAGE_Z * MatterGrid.LEVELS, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_SHORT,
                BufferUtils.createByteBuffer(PAGE_X * PAGE_Y * PAGE_Z * MatterGrid.LEVELS * 2));
    }

    public int bricksInUse() { return grid.slots - grid.freeSlots(); }
    public int[] bricksByLevel() { int[] n = new int[8]; for (int i = 0; i < 8; i++) n[i] = grid.levels.get(i).size(); return n; }
    public float time() { return time; }

    /** The eye chooses the finest level kept at a distance; it never changes the flow otherwise. */
    public void eye(float x, float y, float z) { eyeX = x; eyeY = y; eyeZ = z; }

    /** How much coarser than {@link Law#angle} everything is kept, so that the bricks suffice: 1 with room to spare. */
    private float tight = 1;

    private void budget() {
        float free = (float) grid.freeSlots() / grid.slots;
        if (free < .15f) tight = Math.min(tight * 1.06f, 64); else if (free > .35f) tight = Math.max(tight * .985f, 1);
    }

    public float tight() { return tight; }

    private int levelFor(float x, float y, float z) {
        float d = (float) Math.sqrt((x - eyeX) * (x - eyeX) + (y - eyeY) * (y - eyeY) + (z - eyeZ) * (z - eyeZ));
        int l = 0;
        while (l < MatterGrid.LEVELS - 1 && MatterGrid.ACROSS[l + 1] < law.angle * tight * d) l++;
        return l;
    }

    private int levelFor(Brick b) {
        float s = MatterGrid.ACROSS[b.level] * 16, t = MatterGrid.UP[b.level] * 16;
        return levelFor(clamp(eyeX, b.x * s, b.x * s + s), clamp(eyeY, b.y * t, b.y * t + t), clamp(eyeZ, b.z * s, b.z * s + s));
    }

    private static float clamp(float v, float lo, float hi) { return Math.max(lo, Math.min(hi, v)); }

    private final float[] box = new float[6];

    /** Level a source is born in: cells of about a tenth of its size. */
    private int levelFor(Release s) {
        int l = levelFor(s.x(), s.y(), s.z()); float size = (float) Math.cbrt(s.volume()) * .6f;
        while (l < MatterGrid.LEVELS - 1 && MatterGrid.ACROSS[l + 1] <= size / 9) l++;
        return l;
    }

    private void room(Release s) {
        int l = levelFor(s); float g = 2 * MatterGrid.ACROSS[l]; s.box(box);
        if (s.shape().kind() != ua.zentix.incoming.client.matter.source.Shape.Kind.COLUMN) { room(l, box[0] - g, box[1] - g, box[2] - g, box[3] + g, box[4] + g, box[5] + g); return; }
        // a column: a ball at each radius along it
        float ax = (float) s.shape().ax(), ay = (float) s.shape().ay(), az = (float) s.shape().az(), r = (float) s.shape().radius() + g; int n = 1 + (int) (Math.sqrt(ax * ax + ay * ay + az * az) / r);
        for (int i = 0; i <= n; i++) { float f = (float) i / n, x = s.x() + ax * f, y = s.y() + ay * f, z = s.z() + az * f; room(l, x - r, y - r, z - r, x + r, y + r, z + r); }
    }

    /** Bricks for a patch of dust {@code top} m deep, of optical depth {@code depth} from above, on the ground at {@code y}. */
    void roomAt(float x, float y, float z, float side, float top, float depth) {
        int l = levelFor(x, y, z); while (l < MatterGrid.LEVELS - 1 && MatterGrid.UP[l + 1] <= Math.max(top, 1) * .7f) l++;
        if (depth < .05f) l = Math.min(Math.max(l + 1, 2), MatterGrid.LEVELS - 1);     // a veil has no detail worth its cells
        room(l, x - side, y + .1f, z - side, x + side, y + top, z + side);
    }

    /** What a blast wave lifts from the ground it meets; the burst was at engine time {@code born}. */
    public void wave(ua.zentix.incoming.client.matter.source.GroundWave law, float x, float z, double born, long seed) { waves.add(law, x, z, born, .6f, seed, blocks); }

    /** Keeps bricks of a level over a box for the coming steps. */
    public void room(int level, float x0, float y0, float z0, float x1, float y1, float z1) {
        float s = MatterGrid.ACROSS[level] * 16, t = MatterGrid.UP[level] * 16;
        for (int x = floor(x0 / s); x <= floor(x1 / s); x++) for (int y = floor(y0 / t); y <= floor(y1 / t); y++) for (int z = floor(z0 / s); z <= floor(z1 / s); z++) {
            Brick b = grid.make(level, x, y, z);
            for (; b != null; b = b.parent) { b.idle = -20; b.smooth = -20; }
        }
    }

    private static int floor(float v) { return (int) Math.floor(v); }

    /** Moves everything {@code dt} on, with what the causes give meanwhile. Violent moments are cut into shorter steps. */
    public void step(float dt, List<Release> now) {
        double hard = topSpeed * dt / 4;                        // the fastest gas crosses at most about four of the finest cells a step
        for (Release r : now) hard = Math.max(hard, Math.max(r.amounts().gas() / (.12 * r.volume()), Math.abs(r.amounts().outward()) / r.volume() * dt / 4));
        int n = (int) Math.clamp(Math.ceil(hard), 1, 6);
        if (n > 1) { List<Release> part = new ArrayList<>(); for (Release r : now) part.add(r.times(1. / n)); now = part; }
        for (int i = 0; i < n; i++) advance(dt / n, now);
    }

    private void advance(float dt, List<Release> now) {
        listen(dt); budget();
        for (Release s : now) room(s);
        waves.room(this, time, time + dt);
        settle();
        if (total == 0) { time += dt; return; }
        frame(dt);
        upload(now);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, bricks);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, lists);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 2, sources);
        MatterGl.read(1, a);
        // matter first: it goes with the flow that has no divergence left
        int[] axes = steps % 2 == 0 ? new int[]{0, 2, 1} : new int[]{2, 0, 1};
        advM.use(); advM.f4("LAW", law.fall, law.stable, law.cooling, law.drop);
        int[] done = new int[3];
        for (int k = 0; k < 3; k++) {
            MatterGl.read(0, u); MatterGl.read(2, k % 2 == 0 ? m : m1); MatterGl.write(0, k % 2 == 0 ? m1 : m, MatterGl.RGBA16F); MatterGl.read(3, k % 2 == 0 ? n : n1); MatterGl.write(1, k % 2 == 0 ? n1 : n, MatterGl.RGBA16F);
            advM.i("AX", axes[k]); advM.i("SEED", steps * 3 + k); advM.i3("DONE", done[0], done[1], done[2]);
            over(advM, 8); done[axes[k]] = 1;
        }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums);
        if (!now.isEmpty()) {
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums);
            GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
            weigh.use(); over(weigh, 8); org.lwjgl.opengl.GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        }
        srcM.use(); waves.use(srcM, time, time + dt); MatterGl.read(2, m1); MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.read(3, n1); MatterGl.write(1, n, MatterGl.RGBA16F); over(srcM, 8);
        average(m, 0); aprons(m, 0); average(n, 0); aprons(n, 0);
        // velocity
        advU.use(); MatterGl.read(0, u); advU.i("MODE", 0); MatterGl.write(0, phi, MatterGl.RGBA16F); over(advU, 8);
        aprons(phi, 1);
        advU.use(); MatterGl.read(0, u); MatterGl.read(2, phi); advU.i("MODE", 1); MatterGl.write(0, u1, MatterGl.RGBA16F); over(advU, 8);
        aprons(u1, 1);
        curl.use(); MatterGl.read(0, u1); MatterGl.write(0, phi, MatterGl.RGBA16F); over(curl, 8);
        aprons(phi, 0);
        force.use(); force.f4("FORCE", law.confinement, law.dustWeight, law.calmClean, law.calmMatter);
        MatterGl.read(0, u1); MatterGl.read(2, m); MatterGl.read(3, phi); MatterGl.read(4, n); MatterGl.write(0, u, MatterGl.RGBA16F); over(force, 8);
        average(u, 1); aprons(u, 1);
        long t0 = 0; if (cost != null) { GL11C.glFinish(); t0 = System.nanoTime(); }
        pressure();
        if (cost != null) { GL11C.glFinish(); cost.merge("pressure", (System.nanoTime() - t0) / 1e6, Double::sum); }
        average(u, 1); aprons(u, 1);
        carry(dt);
        measure();
        steps++; time += dt;
    }

    private void carry(float dt) {
        coords.use(); coords.i("OFS", 0); coords.i("BIRTH", 0); MatterGl.read(0, u);
        for (int k = 0; k < 2; k++) {
            float was = (time + k * PHASE / 2) / PHASE, is = (time + dt + k * PHASE / 2) / PHASE;
            boolean renew = floor(was) != floor(is);
            if (renew) phaseSeed[k] = floor(is) * 7.13f % 61 + k * 31.7f;
            coords.i("RENEW", renew ? 1 : 0); MatterGl.read(2, carried[k]); MatterGl.write(0, carriedNext, MatterGl.RGBA16F); over(coords, 2);
            int t = carried[k]; carried[k] = carriedNext; carriedNext = t;
        }
    }

    /** Coarse to fine: each level starts from the pressure of the one above and only has to find its own detail. */
    private void pressure() {
        for (int l = MatterGrid.LEVELS - 1; l >= 0; l--) {
            if (count[l] == 0) continue;
            boolean root = l == MatterGrid.LEVELS - 1;
            pInit.use(); pInit.i("OFS", offset[l]); pInit.i("DETAIL", 1); MatterGl.read(0, p); MatterGl.write(0, p, MatterGl.R32F);
            GL43C.glDispatchCompute(count[l] * 27, 1, 1); MatterGl.barrier();
            smooth.use(); smooth.i("OFS", offset[l]); MatterGl.read(0, u); MatterGl.write(0, p, MatterGl.R32F);
            int n = root ? 12 : law.sweeps;
            for (int k = 0; k < 2 * n; k++) {
                smooth.i("COL", k & 1); smooth.f("OM", k < 2 || k >= 2 * n - 2 ? 1 : law.over);
                GL43C.glDispatchCompute(count[l] * 8, 1, 1); MatterGl.barrier();
            }
            project.use(); project.i("OFS", offset[l]); MatterGl.read(2, p); MatterGl.write(0, u, MatterGl.RGBA16F);
            GL43C.glDispatchCompute(count[l] * 8, 1, 1); MatterGl.barrier();
            apron.use(); apron.i("OFS", offset[l]); apron.i("WHAT", 2); MatterGl.read(0, u); MatterGl.read(2, p); MatterGl.write(0, u, MatterGl.RGBA16F);
            GL43C.glDispatchCompute(count[l] * 31, 1, 1); MatterGl.barrier();
        }
        pInit.use(); pInit.i("DETAIL", 0); MatterGl.read(0, p); MatterGl.write(0, p, MatterGl.R32F);
        for (int l = 0; l < MatterGrid.LEVELS; l++) if (count[l] > 0) { pInit.i("OFS", offset[l]); GL43C.glDispatchCompute(count[l] * 27, 1, 1); MatterGl.barrier(); }
    }

    /** Checks: milliseconds by pass, waiting for each; null off. */
    public java.util.Map<String, Double> cost;

    private void over(MatterGl.Program q, int groups) {
        if (cost != null) { GL11C.glFinish(); long t = System.nanoTime(); q.i("OFS", 0); GL43C.glDispatchCompute(total * groups, 1, 1); MatterGl.barrier(); GL11C.glFinish(); cost.merge(q.name, (System.nanoTime() - t) / 1e6, Double::sum); return; }
        q.i("OFS", 0); GL43C.glDispatchCompute(total * groups, 1, 1); MatterGl.barrier(); }

    private void average(int t, int what) {
        restrict.use(); restrict.i("WHAT", what); MatterGl.read(0, t); MatterGl.write(0, t, MatterGl.RGBA16F);
        for (int l = 1; l < MatterGrid.LEVELS; l++) if (count[l] > 0) { restrict.i("OFS", offset[l]); GL43C.glDispatchCompute(count[l] * 8, 1, 1); MatterGl.barrier(); }
    }

    private void aprons(int t, int what) {
        apron.use(); apron.i("WHAT", what); MatterGl.read(0, t); MatterGl.write(0, t, MatterGl.RGBA16F);
        for (int l = MatterGrid.LEVELS - 1; l >= 0; l--) if (count[l] > 0) { apron.i("OFS", offset[l]); GL43C.glDispatchCompute(count[l] * 31, 1, 1); MatterGl.barrier(); }
    }

    private void frame(float dt) {
        for (MatterGl.Program q : all) { q.use(); q.f("DT", dt); q.f4("WIND", law.windX, law.ground, law.windZ, law.windHeight); }
    }

    private void upload(List<Release> now) {
        int n = Math.min(now.size(), MOST);
        ByteBuffer b = BufferUtils.createByteBuffer(16 + n * Release.BYTES);
        b.putInt(n).putInt(0).putInt(0).putInt(0);
        for (int i = 0; i < n; i++) { int l = levelFor(now.get(i)); now.get(i).write(b, MatterGrid.ACROSS[l] * MatterGrid.ACROSS[l] * MatterGrid.UP[l]); }
        b.flip();
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sources); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, b);
    }

    /** Brings the GPU's records, pages and lists up to the grid and fills the bricks made since the last step. */
    private void settle() {
        if (!grid.changed) return;
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, bricks);
        for (int s = 0; s < grid.slots; s++) {
            if (!grid.dirty[s] || grid.at[s] == null) continue;
            grid.at[s].write(record, 0, s % ax * PAD, s / ax % ay * PAD, s / (ax * ay) * PAD);
            GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, (long) s * MatterGrid.WORDS * 4, record);
        }
        total = 0;
        int[] list = new int[grid.slots];
        for (int l = 0; l < MatterGrid.LEVELS; l++) { offset[l] = total; count[l] = grid.levels.get(l).size(); for (Brick b : grid.levels.get(l)) list[total++] = b.slot; }
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, lists); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, list);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, page); int seen = 0, old = pagesUsed; int[] was = pagesAt, now = new int[grid.slots]; short[] slot = new short[grid.slots];
        for (int l = 0; l < MatterGrid.LEVELS; l++) {
            low[3 * l] = floor(eyeX / (MatterGrid.ACROSS[l] * 16)) - PAGE_X / 2; low[3 * l + 1] = floor(eyeY / (MatterGrid.UP[l] * 16)) - PAGE_Y / 2; low[3 * l + 2] = floor(eyeZ / (MatterGrid.ACROSS[l] * 16)) - PAGE_Z / 2;
            for (Brick b : grid.levels.get(l)) {
                int x = b.x - low[3 * l], y = b.y - low[3 * l + 1], z = b.z - low[3 * l + 2];
                if (x < 0 || y < 0 || z < 0 || x >= PAGE_X || y >= PAGE_Y || z >= PAGE_Z) continue;
                now[seen] = b.x & 63 | (b.y & 31) << 6 | ((b.z & 63) + 64 * l) << 11; slot[seen++] = (short) (b.slot + 1);
            }
        }
        // only what changed: pages no brick holds any more, then new holders
        for (int i = 0; i < seen; i++) pageNew[now[i]] = slot[i];
        for (int i = 0; i < old; i++) if (pageNew[was[i]] == 0) { page(was[i], (short) 0); pageOld[was[i]] = 0; }
        for (int i = 0; i < seen; i++) { if (pageOld[now[i]] != slot[i]) { page(now[i], slot[i]); pageOld[now[i]] = slot[i]; } pageNew[now[i]] = 0; }
        pagesAt = now; pagesUsed = seen;
        for (Brick b : grid.fresh) {
            open.clear(); blocks.fill(b.level, b.x, b.y, b.z, open); open.clear();
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, a);
            GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, b.slot % ax * PAD, b.slot / ax % ay * PAD, b.slot / (ax * ay) * PAD, PAD, PAD, PAD, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, open);
        }
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, bricks); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, spare);
        birth.use(); birth.f4("WIND", law.windX, law.ground, law.windZ, law.windHeight); birth.i("OFS", 0);
        MatterGl.read(1, a);
        for (int l = MatterGrid.LEVELS - 1; l >= 0; l--) {
            int n = 0;
            for (Brick b : grid.fresh) if (b.level == l) list[n++] = b.slot;
            if (n == 0) continue;
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, spare); GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, java.util.Arrays.copyOf(list, n));
            birth.use(); MatterGl.read(0, u); MatterGl.read(2, m); MatterGl.write(0, m, MatterGl.RGBA16F); MatterGl.write(1, u, MatterGl.RGBA16F); MatterGl.write(2, p, MatterGl.R32F); MatterGl.read(3, this.n); MatterGl.write(3, this.n, MatterGl.RGBA16F);
            GL43C.glDispatchCompute(n * 27, 1, 1); MatterGl.barrier();
            coords.use(); coords.i("OFS", 0); coords.i("BIRTH", 1); coords.i("RENEW", 0);
            for (int t : carried) { MatterGl.read(2, t); MatterGl.write(0, t, MatterGl.RGBA16F); GL43C.glDispatchCompute(n * 2, 1, 1); MatterGl.barrier(); }
        }
        grid.settle();
    }

    private int[] pagesAt = {};
    private int pagesUsed;
    private final short[] pageOld = new short[PAGE_X * PAGE_Y * PAGE_Z * MatterGrid.LEVELS], pageNew = new short[pageOld.length];

    private void page(int at, short v) { GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, at & 63, at >> 6 & 31, at >> 11, 1, 1, 1, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_SHORT, new short[]{v}); }

    /** Asks the GPU for the facts the allocator needs; the answer is taken when it is ready, never waited for. */
    private void measure() {
        if (readings.size() > 4) return;
        int bytes = grid.slots * STAT * 4;
        int b = idleBuffers.isEmpty() ? MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, bytes, GL15C.GL_STREAM_READ) : idleBuffers.removeLast();
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b);
        GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, b);
        stats.use(); stats.f4("EPS", law.faint, law.tepid, 3, 0); MatterGl.read(0, u); MatterGl.read(2, m); MatterGl.read(4, n); over(stats, 8);
        org.lwjgl.opengl.GL42C.glMemoryBarrier(org.lwjgl.opengl.GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
        int[] born = new int[grid.slots];
        for (int i = 0; i < born.length; i++) born[i] = grid.at[i] == null ? 0 : grid.at[i].born;
        readings.add(new Reading(b, GL32C.glFenceSync(GL32C.GL_SYNC_GPU_COMMANDS_COMPLETE, 0), born));
    }

    private void listen(float dt) {
        while (!readings.isEmpty()) {
            Reading r = readings.getFirst();
            int s = GL32C.glClientWaitSync(r.fence, GL32C.GL_SYNC_FLUSH_COMMANDS_BIT, wait ? 1_000_000_000L : 0);
            if (s != GL32C.GL_ALREADY_SIGNALED && s != GL32C.GL_CONDITION_SATISFIED) return;
            readings.removeFirst(); GL32C.glDeleteSync(r.fence);
            IntBuffer d = BufferUtils.createIntBuffer(grid.slots * STAT);
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, r.buffer); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, d);
            idleBuffers.add(r.buffer);
            act(d, r.born);
        }
    }

    /** For checks: all soot, fine, coarse dust (m²), heat (m⁴/s²), mist and thrown grains (m²) in the finest cells there are; reads the whole volumes back. */
    double[] held() {
        java.nio.FloatBuffer all = org.lwjgl.system.MemoryUtil.memAllocFloat(ax * PAD * ay * PAD * az * PAD * 4);
        double[] sum = new double[8];
        for (int half = 0; half < 2; half++) {
            GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, half == 0 ? m : n); GL11C.glGetTexImage(GL12C.GL_TEXTURE_3D, 0, GL11C.GL_RGBA, GL11C.GL_FLOAT, all);
            for (Brick b : grid.at) {
                if (b == null) continue;
                double v = MatterGrid.ACROSS[b.level] * MatterGrid.ACROSS[b.level] * MatterGrid.UP[b.level];
                int up = b.level == 0 ? 1 : MatterGrid.ratioUp(b.level - 1);
                for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) {
                    if (b.child[(x >> 3) + 2 * (y * up >> 4) + 4 * (z >> 3)] != null) continue;
                    int k = 4 * (b.slot % ax * PAD + 1 + x + ax * PAD * (b.slot / ax % ay * PAD + 1 + y + ay * PAD * (b.slot / (ax * ay) * PAD + 1 + z)));
                    for (int i = 0; i < 4; i++) sum[4 * half + i] += all.get(k + i) * v;
                }
            }
        }
        org.lwjgl.system.MemoryUtil.memFree(all);
        return sum;
    }

    /** Checks run without frames in between: wait for each reading. */
    public boolean wait;
    public boolean detail = true;

    /** Neighbours where matter comes near a side, fewer where a brick has nothing to show. */
    private void act(IntBuffer d, int[] born) {
        java.util.Arrays.fill(totals, 0); worstDivergence = 0; topSpeed = 0; broken = 0; top = -1e9f;
        List<Brick> now = new ArrayList<>();
        for (Brick b : grid.at) if (b != null && b.born == born[b.slot]) now.add(b);
        now.sort(java.util.Comparator.comparingInt(b -> -b.level));
        List<Brick> gone = new ArrayList<>();
        for (Brick b : now) {
            int i = b.slot * STAT;
            float tau = (d.get(i) & 0xffffffffL) / 1e5f, heat = (d.get(i + 1) & 0xffffffffL) / 1e4f, fine = (d.get(i + 3) & 0xffffffffL) / 1e5f;
            int sides = d.get(i + 2); broken += d.get(i + 10);
            if (b.kids == 0) {
                for (int k = 0; k < 4; k++) totals[k] += (d.get(i + 4 + k) & 0xffffffffL) / 1000.;
                worstDivergence = Math.max(worstDivergence, (d.get(i + 8) & 0xffffffffL) / 1e4); topSpeed = Math.max(topSpeed, (d.get(i + 9) & 0xffffffffL) / 100.);
                if (tau > .02) top = Math.max(top, (b.y + 1) * MatterGrid.UP[b.level] * 16);
            }
            boolean busy = tau > law.faint || heat > law.tepid;
            b.idle = busy ? Math.min(b.idle + 1, 0) : b.idle + 1;
            int want = levelFor(b);
            // no detail over the neighbours' mean: the parent says the same
            boolean plain = b.level >= 1 && fine < Math.max(.02f * tau, law.faint) || b.level == 0 && fine < Math.max(.03f * tau, law.faint);
            b.smooth = plain || want > b.level ? b.smooth + 1 : Math.min(b.smooth, 0);
            if (busy && want <= b.level && b.smooth < 8)
                for (int k = 0; k < 6; k++) if ((sides >> k & 1) != 0) {
                    int e = (k & 1) * 2 - 1, n = k >> 1;
                    int x = b.x + (n == 0 ? e : 0), y = b.y + (n == 1 ? e : 0), z = b.z + (n == 2 ? e : 0);
                    if (grid.freeSlots() > 8 || b.level > 3) { Brick q = grid.make(b.level, x, y, z); if (q != null && q.idle > 0) q.idle = 0; }
                }
            if (b.idle > 10 || b.smooth > 20 && b.level < MatterGrid.LEVELS - 1) gone.add(b);
        }
        Collections.reverse(gone);  // finest first
        for (Brick b : gone) if (b.kids == 0) grid.drop(b);
    }

    /** Light for the picture: after the last step of a frame. */
    public void shine(float sx, float sy, float sz) {
        if (total == 0) return;
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, bricks); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 1, lists);
        light.use(); MatterGl.read(3, n); GL30C.glUniform3iv(light.at("PLO"), low); light.f3("SUN", sx, sy, sz);
        MatterGl.read(0, u); MatterGl.read(1, a); MatterGl.read(2, m); MatterGl.read(4, page); MatterGl.write(0, lt, MatterGl.RGBA16F);
        over(light, 2);
    }

    /** One picture's camera and light. {@code rays}: from the frame's -1..1 square to a direction. */
    public record View(int width, int height, float eyeX, float eyeY, float eyeZ, float[] rays, float pixel, float[] sun, float[] sunLight, float[] skyLight, float[] dust, int frame) {}

    /** Marches the matter into {@code colour} (light, share of the scene seen) and {@code depth}, given the world distance behind each pixel. */
    public void draw(View v, int distance, int colour, int depth) {
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, bricks);
        march.use(); GL30C.glUniform3iv(march.at("PLO"), low);
        march.f3("EYE", v.eyeX, v.eyeY, v.eyeZ); GL20C.glUniformMatrix4fv(march.at("RAYS"), false, v.rays);
        march.f4("PIX", v.width, v.height, v.pixel, v.frame);
        GL20C.glUniform3fv(march.at("SUN"), v.sun); GL20C.glUniform3fv(march.at("SUNC"), v.sunLight); GL20C.glUniform3fv(march.at("SKYC"), v.skyLight); GL20C.glUniform3fv(march.at("DUSTC"), v.dust);
        org.lwjgl.opengl.GL13C.glActiveTexture(org.lwjgl.opengl.GL13C.GL_TEXTURE0); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, distance);
        MatterGl.read(1, a); MatterGl.read(2, m); MatterGl.read(3, lt); MatterGl.read(4, page); MatterGl.read(5, carried[0]); MatterGl.read(6, carried[1]); MatterGl.read(7, noise); MatterGl.read(8, n);
        float at = time / PHASE + .5f; at -= floor(at);
        // the second phase is newest, and unseen, when the first is in the middle of its life
        march.f4("PHASE", 1 - Math.abs(2 * at - 1) , phaseSeed[0], phaseSeed[1], detail ? 1 : 0);
        org.lwjgl.opengl.GL42C.glBindImageTexture(0, colour, 0, false, 0, GL15C.GL_WRITE_ONLY, MatterGl.RGBA16F);
        org.lwjgl.opengl.GL42C.glBindImageTexture(1, depth, 0, false, 0, GL15C.GL_WRITE_ONLY, MatterGl.R32F);
        GL43C.glDispatchCompute((v.width + 7) / 8, (v.height + 7) / 8, 1);
        MatterGl.barrier();
    }
}
