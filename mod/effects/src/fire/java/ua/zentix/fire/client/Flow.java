package ua.zentix.fire.client;

import com.mojang.blaze3d.platform.GlStateManager;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.lwjgl.opengl.GL44;
import org.lwjgl.system.MemoryUtil;

/**
 * Burning gas in one box of the world, on the card: given off by burning faces, it rises by its heat, curls, goes round blocks, leans with the wind and burns
 * out (Stam's stable fluids with MacCormack for what is seen, vorticity confinement, a few Chebyshev steps with the last pressure as the first guess).
 */
final class Flow {
    private static final String[] PARTS = {"curl", "advect", "div", "jacobi", "project", "clear", "empty", "look"};
    private static final int CURL = 0, ADVECT = 1, DIV = 2, JACOBI = 3, PROJECT = 4, CLEAR = 5, EMPTY = 6, LOOK = 7, PRESSURE = 5;
    /** How slowly plain steps of the pressure would end, 0..1: how far each is carried on follows from it. */
    private static final double SLOW = .9;
    /** Seconds a parcel burns; how fast it cools, 1/s; its lift, m/s² (hot gas: 1.7 g); curl; push off the face, m/s²; swelling, 1/s: tuned by the picture. */
    private static final float LIFE = .85f, COOL = 1.5f, LIFT = 17, SWIRL = 5, GUSH = 30, SWELL = 2.5f;

    /** Shared by all boxes, made with the first. */
    private static final int[] STEP = new int[PARTS.length];
    private static int draw, vao, noise;
    private static final Map<Long, Integer> NAMES = new HashMap<>();
    /** Frames after which the card is surely done with a volume: deleting one it still works on stops the frame until it is. */
    private static final int DONE = 8;
    /** Volumes given up, oldest first, with the frame of it. */
    private static final ArrayDeque<Gone> GONE = new ArrayDeque<>();
    private static long frame;

    private record Gone(long frame, int[] textures, int buffer) {
        void delete() {
            GL11.glDeleteTextures(textures);
            GL15.glDeleteBuffers(buffer);
        }
    }

    /** Corner and size in blocks; cells in a metre; size in cells. */
    final int x0, y0, z0, bx, by, bz, fine, nx, ny, nz;
    /** Speed; reaction and heat; pressure. After a step the second of speed and of heat is the step before: the picture lies between the two. */
    private final int[] v, s, x;
    /** Round: divergence, and which sides of a cell are solid. */
    private final int blocks, round;
    private int curl;
    /** Tiles of {@link #TILE} cells: how many each way, on the card those that are solved, and a map of where flames are for the picture (look.glsl). */
    static final int TILE = 8;
    private final int tx, ty, tz, solved, map;
    /** By tile: 0 still air, else one more than the ticks its gas may still live. */
    private final byte[] lives;
    private int many;
    /** Nothing was solved yet: the air of the whole box is to be given its wind. */
    private boolean fresh = true;
    private boolean fading;
    /** The gas is no longer what the map was made of. */
    private boolean unseen = true;
    private int[] list = new int[0];
    /** The part that is solved, in blocks from the corner. */
    private final int[] low = new int[3], high = new int[3];

    /** @param from the box before this one, whose gas stays where it is; it must be of the same fineness to be kept, and is given up */
    Flow(int x0, int y0, int z0, int bx, int by, int bz, int fine, @Nullable Flow from) {
        make();
        this.x0 = x0;
        this.y0 = y0;
        this.z0 = z0;
        this.bx = bx;
        this.by = by;
        this.bz = bz;
        this.fine = fine;
        nx = bx * fine;
        ny = by * fine;
        nz = bz * fine;
        v = new int[] {gas(), gas()};
        s = new int[] {volume(nx, ny, nz, GL30.GL_RG16F), volume(nx, ny, nz, GL30.GL_RG16F)};
        x = new int[] {volume(nx, ny, nz, GL30.GL_R16F), volume(nx, ny, nz, GL30.GL_R16F)};
        round = volume(nx, ny, nz, GL30.GL_RG16F);
        curl = gas();
        blocks = volume(nx, ny, nz, GL30.GL_RG8);
        tx = (nx + TILE - 1) / TILE;
        ty = (ny + TILE - 1) / TILE;
        tz = (nz + TILE - 1) / TILE;
        lives = new byte[tx * ty * tz];
        map = map(2 * tx, 2 * ty, 2 * tz);
        solved = GL15.glGenBuffers();
        if (from == null) return;
        if (from.fine == fine) {
            int[] a = {Math.max(x0, from.x0), Math.max(y0, from.y0), Math.max(z0, from.z0)};
            int[] n = {Math.min(x0 + bx, from.x0 + from.bx) - a[0], Math.min(y0 + by, from.y0 + from.by) - a[1], Math.min(z0 + bz, from.z0 + from.bz) - a[2]};
            if (n[0] > 0 && n[1] > 0 && n[2] > 0) {
                for (int[] k : new int[][] {{from.v[0], v[0]}, {from.s[0], s[0]}, {from.v[1], v[1]}, {from.s[1], s[1]}}) {
                    GL43.glCopyImageSubData(k[0], GL12.GL_TEXTURE_3D, 0, (a[0] - from.x0) * fine, (a[1] - from.y0) * fine, (a[2] - from.z0) * fine,
                            k[1], GL12.GL_TEXTURE_3D, 0, (a[0] - x0) * fine, (a[1] - y0) * fine, (a[2] - z0) * fine, n[0] * fine, n[1] * fine, n[2] * fine);
                }
            }
        }
        // the gas that came along lives on for a while
        if (from.fine == fine) {
            for (int i = 0; i < from.lives.length; i++) {
                if (from.lives[i] == 0) continue;
                int[] a = {i % from.tx * TILE + (from.x0 - x0) * fine, i / from.tx % from.ty * TILE + (from.y0 - y0) * fine, i / from.tx / from.ty * TILE + (from.z0 - z0) * fine};
                for (int z = Math.max(0, a[2] / TILE); z < tz && z * TILE < a[2] + TILE; z++) {
                    for (int y = Math.max(0, a[1] / TILE); y < ty && y * TILE < a[1] + TILE; y++) {
                        for (int x = Math.max(0, a[0] / TILE); x < tx && x * TILE < a[0] + TILE; x++) lives[x + tx * (y + ty * z)] = LAST;
                    }
                }
            }
        }
        from.free();
    }

    /** Looks at the fire from one time to the next for which gas without fire under it lives on: 1.5 s at five a second. */
    private static final byte LAST = 8;

    /**
     * Where fire is within reach; the rest of the box is still air, and costs nothing.
     *
     * @param reach by block of the box, x first, then y, then z
     */
    void solve(boolean[] reach, double windX, double windZ) {
        boolean[] on = new boolean[lives.length];
        for (int z = 0, i = 0; z < bz; z++) {
            for (int y = 0; y < by; y++) {
                for (int x = 0; x < bx; x++, i++) {
                    if (!reach[i]) continue;
                    for (int c = z * fine / TILE; c <= (z * fine + fine - 1) / TILE; c++) {
                        for (int b = y * fine / TILE; b <= (y * fine + fine - 1) / TILE; b++) {
                            for (int a = x * fine / TILE; a <= (x * fine + fine - 1) / TILE; a++) on[a + tx * (b + ty * c)] = true;
                        }
                    }
                }
            }
        }
        int[] all = new int[lives.length], left = new int[lives.length];
        int gone = 0;
        many = 0;
        fading = false;
        Arrays.fill(low, Integer.MAX_VALUE);
        Arrays.fill(high, 0);
        for (int i = 0; i < lives.length; i++) {
            boolean was = fresh || lives[i] > 0;
            if (on[i]) lives[i] = LAST;
            else if (lives[i] > 0) lives[i]--;
            int[] at = {i % tx, i / tx % ty, i / tx / ty};
            int name = at[0] | at[1] << 10 | at[2] << 20;
            if (lives[i] == 0) {
                if (was) left[gone++] = name;
                continue;
            }
            fading |= !on[i];
            all[many++] = name;
            int[] size = {bx, by, bz};
            for (int k = 0; k < 3; k++) {
                low[k] = Math.min(low[k], at[k] * TILE / fine);
                high[k] = Math.max(high[k], Math.min(size[k], (at[k] * TILE + TILE + fine - 1) / fine));
            }
        }
        if (gone > 0) {
            tiles(Arrays.copyOf(left, gone));
            int p = STEP[CLEAR];
            GlStateManager._glUseProgram(p);
            GL20.glUniform3f(name(p, "wind"), (float) windX, 0, (float) windZ);
            for (int i = 0; i < 2; i++) dispatch(p, 0, 0, gone, GL30.GL_RGBA16F, v[i], GL30.GL_RG16F, s[i]);
            // the curl's volume is by turns that of speed
            dispatch(p, 0, 0, gone, GL30.GL_RGBA16F, curl, GL30.GL_RG16F, round);
            GlStateManager._glUseProgram(STEP[EMPTY]);
            dispatch(STEP[EMPTY], 0, 0, gone, GL30.GL_R16F, x[0], GL30.GL_R16F, x[1]);
            written();
            done();
        }
        fresh = false;
        int[] now = Arrays.copyOf(all, many);
        if (gone == 0 && Arrays.equals(now, list)) return;
        list = now;
        tiles(now);
        unseen = true;
    }

    /** Gas without fire under it is left: {@link #solve} is to be asked again though the fire stays as it is. */
    boolean fading() {
        return fading || fresh;
    }

    private void tiles(int[] list) {
        GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, solved);
        GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, list.length == 0 ? new int[1] : list, GL15.GL_DYNAMIC_DRAW);
    }

    /** Corners of the part where gas is, in the world. */
    @Nullable AABB part() {
        return many == 0 ? null : new AABB(x0 + low[0], y0 + low[1], z0 + low[2], x0 + high[0], y0 + high[1], z0 + high[2]);
    }

    /** Tiles that are solved. */
    int tiles() {
        return many;
    }

    int cells() {
        return nx * ny * nz;
    }

    void free() {
        GONE.add(new Gone(frame, new int[] {v[0], v[1], s[0], s[1], x[0], x[1], blocks, curl, round, map}, solved));
    }

    /** Once a frame: deletes what was given up long enough ago. */
    static void sweep() {
        frame++;
        while (!GONE.isEmpty() && GONE.peek().frame <= frame - DONE) GONE.poll().delete();
    }

    /** Deletes all that was given up, at once. */
    static void sweepAll() {
        while (!GONE.isEmpty()) GONE.poll().delete();
    }

    /** Solid and burning, two bytes a cell, x first, then y, then z; layers {@code from..to} of z, in cells. */
    void blocks(ByteBuffer cells, int from, int to) {
        plain();
        read(0, blocks);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, from, nx, ny, to - from, GL30.GL_RG, GL11.GL_UNSIGNED_BYTE, MemoryUtil.memSlice(cells, from * nx * ny * 2, (to - from) * nx * ny * 2));
        read(0, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
    }

    /**
     * All boxes go on together, part by part: a part of one box does not wait for that of another, and the card stands still once a part, not once a part
     * and box.
     */
    static void step(List<Flow> boxes, double dt, double time, double windX, double windZ) {
        List<Flow> all = boxes.stream().filter(f -> f.many > 0).toList();
        if (all.isEmpty()) return;
        read(4, noise);
        run(all, CURL, dt, time);
        int p = STEP[ADVECT];
        GlStateManager._glUseProgram(p);
        GL20.glUniform3f(name(p, "wind"), (float) windX, 0, (float) windZ);
        GL20.glUniform1f(name(p, "LIFE"), LIFE);
        GL20.glUniform1f(name(p, "COOL"), COOL);
        GL20.glUniform1f(name(p, "LIFT"), LIFT);
        GL20.glUniform1f(name(p, "SWIRL"), SWIRL);
        GL20.glUniform1f(name(p, "GUSH"), GUSH);
        run(all, ADVECT, dt, time);
        GlStateManager._glUseProgram(STEP[DIV]);
        GL20.glUniform1f(name(STEP[DIV], "SWELL"), SWELL);
        run(all, DIV, dt, time);
        double on = 1;
        for (int i = 0; i < PRESSURE; i++) {
            if (i > 0) on = 1 / (1 - SLOW * SLOW * (i == 1 ? .5 : on * .25));
            GlStateManager._glUseProgram(STEP[JACOBI]);
            GL20.glUniform1f(name(STEP[JACOBI], "on"), (float) on);
            run(all, JACOBI, dt, time);
        }
        run(all, PROJECT, dt, time);
        for (Flow f : all) f.unseen = true;
        done();
    }

    /** One part of the step in every box: it reads what stands first of each pair; what it wrote stands first after it. */
    private static void run(List<Flow> all, int part, double dt, double time) {
        GlStateManager._glUseProgram(STEP[part]);
        for (Flow f : all) {
            read(0, f.v[0]);
            read(1, f.s[0]);
            read(2, f.blocks);
            // the volume that is written is not to be one of those that are read
            read(3, part == ADVECT ? f.curl : part == JACOBI || part == PROJECT ? f.x[0] : 0);
            read(5, part == JACOBI || part == PROJECT ? f.round : 0);
            switch (part) {
                case CURL -> f.dispatch(STEP[part], dt, time, f.many, GL30.GL_RGBA16F, f.curl);
                case ADVECT -> {
                    f.dispatch(STEP[part], dt, time, f.many, GL30.GL_RGBA16F, f.v[1], GL30.GL_RG16F, f.s[1]);
                    swap(f.v);
                    swap(f.s);
                }
                case DIV -> f.dispatch(STEP[part], dt, time, f.many, GL30.GL_RG16F, f.round, GL30.GL_R16F, f.x[0]);
                case JACOBI -> {
                    f.dispatch(STEP[part], dt, time, f.many, GL30.GL_R16F, f.x[1]);
                    swap(f.x);
                }
                default -> {
                    // not over the speed of the step before: the curl has done its work
                    f.dispatch(STEP[part], dt, time, f.many, GL30.GL_RGBA16F, f.curl, GL30.GL_RG16F, f.s[0]);
                    int spare = f.v[0];
                    f.v[0] = f.curl;
                    f.curl = spare;
                }
            }
        }
        written();
    }

    /** Marks where there is something to see, in every box whose gas has changed since; before {@link #draw}. */
    static void look(List<Flow> boxes) {
        List<Flow> all = boxes.stream().filter(f -> f.unseen).toList();
        if (all.isEmpty()) return;
        for (Flow f : all) {
            f.unseen = false;
            for (int i = 0; i < 2; i++) GL44.glClearTexImage(f.map, i, GL11.GL_RED, GL11.GL_FLOAT, (ByteBuffer) null);
        }
        GlStateManager._glUseProgram(STEP[LOOK]);
        for (Flow f : all) {
            if (f.many == 0) continue;
            read(1, f.s[0]);
            read(3, f.s[1]);
            GL42.glBindImageTexture(1, f.map, 1, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_R8);
            f.dispatch(STEP[LOOK], 0, 0, f.many, GL30.GL_R8, f.map);
        }
        written();
        done();
    }

    /**
     * To the target that is bound, colour and depth.
     *
     * @param m from places relative to the eye to the screen
     * @param behind depth of what stands there already
     * @param time of the last step but one, s
     * @param since how far this frame is past it, s
     * @param left how far the last step is past this frame, s
     */
    void draw(Matrix4f m, double eyeX, double eyeY, double eyeZ, int behind, double time, double since, double left) {
        read(0, v[0]);
        read(1, s[0]);
        read(3, map);
        read(4, noise);
        read(5, v[1]);
        read(6, s[1]);
        GlStateManager._activeTexture(GL13.GL_TEXTURE2);
        GlStateManager._bindTexture(behind);
        GlStateManager._glUseProgram(draw);
        GlStateManager._glBindVertexArray(vao);
        GL20.glUniform1f(name(draw, "t"), (float) (time + since));
        GL20.glUniform1f(name(draw, "since"), (float) since);
        GL20.glUniform1f(name(draw, "left"), (float) left);
        GL20.glUniform1f(name(draw, "h"), 1f / fine);
        GL20.glUniform3f(name(draw, "org"), near(x0), near(y0), near(z0));
        GL20.glUniform3f(name(draw, "lo"), (float) (x0 - eyeX), (float) (y0 - eyeY), (float) (z0 - eyeZ));
        GL20.glUniform3f(name(draw, "size"), bx, by, bz);
        GL20.glUniform3f(name(draw, "from"), low[0], low[1], low[2]);
        GL20.glUniform3f(name(draw, "upto"), high[0], high[1], high[2]);
        float[] all = new float[16];
        GL20.glUniformMatrix4fv(name(draw, "M"), false, m.get(all));
        GL20.glUniformMatrix4fv(name(draw, "I"), false, new Matrix4f(m).invert().get(all));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GlStateManager._bindTexture(0);
        // not the images: they are OwnLight's, and the next box writes into them too
        apart();
        GlStateManager._glBindVertexArray(0);
    }

    /** @param out what is written, by its image unit: its kind and it */
    private void dispatch(int p, double dt, double time, int tiles, int... out) {
        GL20.glUniform3i(name(p, "N"), nx, ny, nz);
        GL20.glUniform1f(name(p, "dt"), (float) dt);
        GL20.glUniform1f(name(p, "t"), (float) time);
        GL20.glUniform1f(name(p, "h"), 1f / fine);
        GL20.glUniform3f(name(p, "org"), near(x0), near(y0), near(z0));
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, solved);
        for (int i = 0; i < out.length; i += 2) GL42.glBindImageTexture(i / 2, out[i + 1], 0, true, 0, GL15.GL_READ_WRITE, out[i]);
        GL43.glDispatchCompute(tiles, 1, 1);
    }

    /** What was dispatched is done before what follows reads it. */
    private static void written() {
        GL42.glMemoryBarrier(GL42.GL_TEXTURE_FETCH_BARRIER_BIT | GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42.GL_TEXTURE_UPDATE_BARRIER_BIT);
    }

    /** Far from the middle of the world a float has no room for parts of a metre. */
    private static float near(int v) {
        return Math.floorMod(v, 1024);
    }

    /** Bytes go to the card as they lie. */
    private static void plain() {
        for (int k : new int[] {GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}) GlStateManager._pixelStore(k, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
    }

    private static void done() {
        apart();
        for (int i = 0; i < 2; i++) GL42.glBindImageTexture(i, 0, 0, true, 0, GL15.GL_WRITE_ONLY, GL30.GL_RGBA16F);
    }

    private static void apart() {
        for (int i = 6; i >= 0; i--) read(i, 0);
        GlStateManager._glUseProgram(0);
    }

    private static void swap(int[] a) {
        int b = a[0];
        a[0] = a[1];
        a[1] = b;
    }

    private static void read(int unit, int texture) {
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + unit);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
    }

    private static int name(int program, String n) {
        return NAMES.computeIfAbsent((long) program << 32 | n.hashCode() & 0xffffffffL, k -> GL20.glGetUniformLocation(program, n));
    }

    private int gas() {
        return volume(nx, ny, nz, GL30.GL_RGBA16F);
    }

    private static int volume(int w, int h, int d, int kind) {
        int t = GL11.glGenTextures();
        read(0, t);
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 1, kind, w, h, d);
        GL44.glClearTexImage(t, 0, kind == GL30.GL_RG8 || kind == GL30.GL_RG16F ? GL30.GL_RG : kind == GL30.GL_R8 || kind == GL30.GL_R16F ? GL11.GL_RED : GL11.GL_RGBA, GL11.GL_FLOAT, (ByteBuffer) null);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        for (int way : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) {
            GL11.glTexParameteri(GL12.GL_TEXTURE_3D, way, kind == GL30.GL_R8 ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE);
        }
        read(0, 0);
        return t;
    }

    /** Two levels, read by the cell. */
    private static int map(int w, int h, int d) {
        int t = GL11.glGenTextures();
        read(0, t);
        GL42.glTexStorage3D(GL12.GL_TEXTURE_3D, 2, GL30.GL_R8, w, h, d);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST_MIPMAP_NEAREST);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        read(0, 0);
        return t;
    }

    // ---- once ----

    private static final int NOISE = 64;
    /** A fifth of a second of work: done behind the game's start, not in the frame of the first flame. */
    private static final CompletableFuture<byte[]> READY = CompletableFuture.supplyAsync(() -> noise(NOISE), Util.backgroundExecutor());

    /** Starts what can be done ahead: the class is loaded by it. */
    static void begin() {}

    /** Programs and noise for all boxes; called on the way into a world, so that the first flame costs no more than the next. */
    static void make() {
        if (vao != 0) return;
        String common = text("common.glsl");
        for (int i = 0; i < PARTS.length; i++) STEP[i] = program(shader(GL43.GL_COMPUTE_SHADER, common + text(PARTS[i] + ".glsl")));
        draw = program(shader(GL20.GL_VERTEX_SHADER, "#version 330\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0.,1.);}"),
                shader(GL20.GL_FRAGMENT_SHADER, text("draw.fsh")));
        int n = NOISE;
        noise = volume(n, n, n, GL30.GL_R8);
        ByteBuffer b = MemoryUtil.memAlloc(n * n * n);
        b.put(0, READY.join());
        plain();
        read(0, noise);
        GL12.glTexSubImage3D(GL12.GL_TEXTURE_3D, 0, 0, 0, 0, n, n, n, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b);
        read(0, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        MemoryUtil.memFree(b);
        vao = GL30.glGenVertexArrays();
    }

    /** Three octaves that repeat, spread so that every value is as frequent: a threshold cuts out the share it names. */
    private static byte[] noise(int n) {
        double[] a = new double[n * n * n];
        Random r = new Random(3);
        double[] share = {.5, .3, .2};
        for (int o = 8, k = 0; k < 3; k++, o *= 2) {
            double[] g = r.doubles((long) o * o * o).toArray();
            for (int z = 0; z < n; z++) {
                for (int y = 0; y < n; y++) {
                    for (int x = 0; x < n; x++) {
                        double[] c = {(double) x * o / n, (double) y * o / n, (double) z * o / n};
                        double sum = 0;
                        for (int q = 0; q < 8; q++) {
                            double w = 1;
                            int[] at = new int[3];
                            for (int d = 0; d < 3; d++) {
                                int i = (int) c[d], up = q >> d & 1;
                                double f = c[d] - i;
                                f = f * f * (3 - 2 * f);
                                w *= up == 1 ? f : 1 - f;
                                at[d] = (i + up) % o;
                            }
                            sum += w * g[at[0] + o * (at[1] + o * at[2])];
                        }
                        a[x + n * (y + n * z)] += share[k] * sum;
                    }
                }
            }
        }
        double[] sorted = a.clone();
        Arrays.sort(sorted);
        byte[] to = new byte[a.length];
        for (int i = 0; i < a.length; i++) to[i] = (byte) (255L * Math.max(0, Arrays.binarySearch(sorted, a[i])) / a.length);
        return to;
    }

    private static String text(String file) {
        try (var in = Flow.class.getResourceAsStream("/assets/zentix_effects/flame/" + file)) {
            return new String(Objects.requireNonNull(in, file).readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static int shader(int kind, String code) {
        int k = GL20.glCreateShader(kind);
        GL20.glShaderSource(k, code);
        GL20.glCompileShader(k);
        if (GL20.glGetShaderi(k, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(k));
        return k;
    }

    private static int program(int... shaders) {
        int p = GL20.glCreateProgram();
        for (int k : shaders) GL20.glAttachShader(p, k);
        GL20.glLinkProgram(p);
        if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(p));
        for (int k : shaders) GL20.glDeleteShader(k);
        return p;
    }
}
