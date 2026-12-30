package ua.zentix.destruction.client.sweep;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL31C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL40C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.system.MemoryUtil;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.scene.view.LodTarget;
import ua.zentix.scene.view.ShaderPack;

/**
 * The pieces of one wave on the graphics card. What is cut ({@link Cut}) goes there once; from then on a frame tells the card the time and the eye, it puts every piece in
 * its place and gives the game's own block program, or a pack's, the faces to draw, all in one draw. Render thread.
 */
public final class Sweep {
    /** Of all waves together: faces the card holds (for the lab: fewer, to see a full one), pieces, slabs, boxes; and faces a frame draws of one. */
    private static final int FACES = Integer.getInteger("zentix.sweep.faces", 3_600_000), DRAWN = 600_000, PIECES = 750_000, SLABS = 300_000, BOXES = 32_768;
    /** Faces one sees through that a frame draws, beside those. */
    private static final int SHEER = 100_000;
    /** Numbers of the drawing calls and their counts, in {@code face.csh}. */
    private static final int CALLS = 26, MADE = 20;
    /** Groups of 64 one call may start on any card. */
    private static final int CALL = 65_535;
    /** The height map: a square of so many cells, blocks near the middle; below it in the same picture as many cells of {@code FAR} blocks, for what lies farther. */
    private static final int MAP = 2048, FAR = 8;
    /** The height where none is known. */
    private static final float NONE = -6e4f;
    /** Pieces farther than this from the eye cast none, blocks. */
    private static final double SHADOWS = 128;
    /** The last piece is gone so long after the front, s. */
    public static final double LASTS = 11;

    /** One {@link Cut} on the card. */
    public final class Batch {
        /** Where it lies in the stores: faces, pieces, slabs, box; and how many of each. */
        private final int[] at = new int[4], takes;
        private final int index, pieces, faces, moving;
        private final double apart;
        private final boolean plain;
        private final Vec3 middle;
        private final double radius;
        /** Seconds after the burst at which its first and last slab let go. */
        private final double near, far;
        private final Cut.Tints tints;
        /** The world no longer shows these cells: they are ours to draw. */
        public boolean shown;
        /** Others took its place: never drawn again. */
        public boolean gone;

        private Batch(Cut c) {
            takes = c.takes();
            for (int i = 0; i < 4; i++) at[i] = room(i, takes[i]);
            index = at[3];
            pieces = c.pieces.length / Cut.PIECE;
            faces = c.count();
            moving = c.moving;
            apart = c.apart;
            plain = c.plain;
            tints = c.tints;
            middle = c.middle;
            corner = new float[] {(float) (c.x - origin.getX()), (float) (c.y - origin.getY()), (float) (c.z - origin.getZ())};
            radius = c.radius;
            near = c.near;
            far = c.far;
        }

        /** The colours of the ground changed while it stood, as a flash changes them: its leaves are to have those of the world now. */
        public void tint(BlockAndTintGetter world) {
            if (freed || left || tints.faces.isEmpty()) return;
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, faceStore.id);
            var colours = Minecraft.getInstance().getBlockColors();
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            int[] one = new int[1];
            // by the card's own order of work: what was put there or moved a moment ago is still on its way, and would come over a write past it
            for (int i = 0; i < tints.faces.size(); i++) {
                one[0] = tints.colour(i, colours.getColor(tints.states.get(i), world, pos.set(tints.at.getLong(i)), tints.index.getInt(i))) | tints.flags.getInt(i) << 24;
                GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, ((at[0] + tints.faces.getInt(i)) * (long) Cut.FACE + 10) * 4, one);
            }
        }

        private final float[] corner;

        /** Where its parts lie, for the card. */
        private void row() {
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, boxStore.id);
            GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, index * 32L, new int[] {at[1], pieces, at[2], at[0], faces,
                    Float.floatToRawIntBits(corner[0]), Float.floatToRawIntBits(corner[1]), Float.floatToRawIntBits(corner[2])});
        }

        /** Its room is another's now. */
        private boolean left;

        private void leave() {
            left = true;
            for (int i = 0; i < 4; i++) {
                store(i).places.back(at[i], takes[i]);
                sum[i] -= takes[i];
            }
            SHARE.back(takes, plain);
        }

        public double from() {
            return law == null ? Double.MAX_VALUE : law.arrival(near);
        }

        public double to() {
            return law == null ? Double.MAX_VALUE : law.arrival(far);
        }
    }

    private final BlockPos origin;
    private @Nullable Law law;
    private final List<Batch> batches = new ArrayList<>();
    /** Faces, pieces, slabs, boxes of this wave. */
    private final int[] sum = new int[4];
    /** Who gets how much of the room there is, all waves together. */
    public static final Share SHARE = room();
    /**
     * Whether what depends on no wave is made before one comes and stays after it. {@code -Dzentix.sweep.ahead=false}: all of it is made with a wave's first pieces and goes after the last wave,
     * to tell on a card what holding it costs.
     */
    public static final boolean AHEAD = Boolean.parseBoolean(System.getProperty("zentix.sweep.ahead", "true"));
    /** One for all waves, so that what one has done with is there for the next: with stores of its own each a second burst would take the card's memory anew. */
    private static Store faceStore, pieceStore, slabStore, boxStore, poseStore;
    private final Own own = Own.take();
    private final int lawStore = own.law, groupStore = own.group, sizeStore = own.size, ground = own.ground;
    private final Hides hides = new Hides();
    private boolean freed;
    /** What a frame is drawn with, one for all waves: they are drawn one after another. Nought: not made yet ({@link #make}). */
    private static int cornerStore, drawStore, array, indices, words, pieceProgram, hideProgram;
    /** Without a pack and with one. */
    private static final int[] FACE_PROGRAMS = new int[2];
    /** {@code wide}: the list of corners has its full size ({@link #expect}). */
    private static boolean pack, broken, wide;
    /** Draws the pieces as Sodium does the world; null: it could not be read, and the game's own does. */
    private static @Nullable ShaderInstance program;
    private static final Map<String, Integer> places = new HashMap<>();
    /**
     * presentation: how much more of the blow a wall takes than a wall of whole blocks would. A block of wall stands for one a third as
     * thick; the rest is so that a house is seen to go before the dust is there.
     */
    public float force = 5;
    /** For the lab: batches of the last frame, ns the frame thread took, faces the card drew some frames ago. */
    public int active;
    /** And the pieces moved and faces looked at for it, whether they are seen or not. */
    public int moved, looked;
    public long took;
    /** Of {@link #SHEER}, how many a frame may draw; less only for the lab. */
    public static int sheer = SHEER;
    /** For the lab: what stands behind other things is drawn too. */
    public static boolean all = Boolean.getBoolean("zentix.sweep.all");
    /** For the lab: the shaders are read anew. */
    public boolean anew;

    /** Room on the card that grows with what is put there. */
    private static final class Store {
        final int most, each, use;
        final Room places;
        int id, room;

        final String name;

        Store(String name, int most, int each, int use) {
            this.name = name;
            this.most = most;
            this.each = each;
            this.use = use;
            places = new Room(most);
            id = named(name, store((long) (room = most / 16) * each, use));
        }

        /** Some hundred thousand numbers a call: a copy inside one store may not overlap, so what is moved takes a way round. */
        static final int STEP = 1 << 20;

        /** From one place to a lower one. */
        void move(int from, int to, int n, int by) {
            GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, id);
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, by);
            for (long done = 0, all = (long) n * each; done < all; done += STEP) {
                long now = Math.min(STEP, all - done);
                GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, (long) from * each + done, 0, now);
                GL31C.glCopyBufferSubData(GL31C.GL_COPY_WRITE_BUFFER, GL31C.GL_COPY_READ_BUFFER, 0, (long) to * each + done, now);
            }
            GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0);
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
        }

        boolean grown() {
            return room > most / 16;
        }

        void hold(int count) {
            if (count <= room) return;
            int now = named(name, store((long) Math.min(most, Math.max(count, room * 2)) * each, use));
            GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, id);
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, now);
            GL31C.glCopyBufferSubData(GL31C.GL_COPY_READ_BUFFER, GL31C.GL_COPY_WRITE_BUFFER, 0, 0, (long) room * each);
            GL15C.glBindBuffer(GL31C.GL_COPY_READ_BUFFER, 0);
            GL15C.glBindBuffer(GL31C.GL_COPY_WRITE_BUFFER, 0);
            GL15C.glDeleteBuffers(id);
            id = now;
            room = Math.min(most, Math.max(count, room * 2));
        }
    }

    /** Whether this card can do it at all; if not, what breaks goes without pieces. */
    public static boolean able() {
        return !broken && GL.getCapabilities().OpenGL43;
    }

    /** Only where {@link #able}. {@code origin}: near the middle of what will be broken. */
    public Sweep(BlockPos origin) {
        this.origin = origin;
        stores();
        SWEEPS.add(this);
        if (AHEAD) return;
        expect(true);
        ready();
    }

    private static boolean stores() {
        if (faceStore != null) return false;
        faceStore = new Store("faces", FACES, Cut.FACE * 4, GL15C.GL_STATIC_DRAW);
        pieceStore = new Store("pieces", PIECES, Cut.PIECE * 4, GL15C.GL_STATIC_DRAW);
        slabStore = new Store("slabs", SLABS, Cut.SLAB * 4, GL15C.GL_STATIC_DRAW);
        boxStore = new Store("boxes", BOXES, 32, GL15C.GL_STATIC_DRAW);
        poseStore = new Store("poses", PIECES, 48, GL15C.GL_DYNAMIC_COPY);
        return true;
    }

    /** What a wave has for itself: its law, the groups and sizes of a frame, the heights things come to rest on. One set waits for the next wave. */
    private record Own(int law, int group, int size, int ground) {
        static @Nullable Own spare;
        /** Another wave's numbers are still in it. */
        static boolean used;

        static Own make() {
            int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), map = GL11C.glGenTextures();
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, map);
            GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, GL30C.GL_R16F, MAP, MAP * 2);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was);
            return new Own(store(Law.STEPS * 16L, GL15C.GL_STATIC_DRAW), store(8, GL15C.GL_STREAM_DRAW), store(257 * 4, GL15C.GL_DYNAMIC_COPY), map);
        }

        static Own take() {
            Own o = spare == null ? make() : spare;
            if (spare == null || used) o.bare();
            spare = null;
            return o;
        }

        /** Nothing is counted and no height is known. The card does it: written from here the heights were sixteen million numbers in the frame of the blow. */
        void bare() {
            // a shader of the wave before counted into it
            GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
            GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, size);
            GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[257]);
            int was = GL11C.glGetInteger(GL30C.GL_DRAW_FRAMEBUFFER_BINDING), to = GL30C.glGenFramebuffers();
            boolean cut = GL11C.glIsEnabled(GL11C.GL_SCISSOR_TEST);
            int[] mask = new int[4];
            GL11C.glGetIntegerv(GL11C.GL_COLOR_WRITEMASK, mask);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, to);
            GL30C.glFramebufferTexture2D(GL30C.GL_DRAW_FRAMEBUFFER, GL30C.GL_COLOR_ATTACHMENT0, GL11C.GL_TEXTURE_2D, ground, 0);
            GL11C.glDisable(GL11C.GL_SCISSOR_TEST);
            GL11C.glColorMask(true, true, true, true);
            GL30C.glClearBufferfv(GL11C.GL_COLOR, 0, new float[] {NONE, 0, 0, 0});
            GL11C.glColorMask(mask[0] != 0, mask[1] != 0, mask[2] != 0, mask[3] != 0);
            if (cut) GL11C.glEnable(GL11C.GL_SCISSOR_TEST);
            GL30C.glBindFramebuffer(GL30C.GL_DRAW_FRAMEBUFFER, was);
            GL30C.glDeleteFramebuffers(to);
        }

        void back() {
            if (spare == null && AHEAD) {
                spare = this;
                used = true;
                return;
            }
            for (int b : new int[] {law, group, size}) GL15C.glDeleteBuffers(b);
            GL11C.glDeleteTextures(ground);
        }
    }

    private static void unpack() {
        GL15C.glBindBuffer(GL33C.GL_PIXEL_UNPACK_BUFFER, 0);
        for (int p : new int[] {GL11C.GL_UNPACK_ROW_LENGTH, GL11C.GL_UNPACK_SKIP_PIXELS, GL11C.GL_UNPACK_SKIP_ROWS}) GL11C.glPixelStorei(p, 0);
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 4);
    }

    private static int store(long bytes, int use) {
        int b = GL15C.glGenBuffers();
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, b);
        GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, bytes, use);
        return b;
    }

    /** So that a driver's own words of where a buffer lies tell whose it is. */
    private static int named(String name, int buffer) {
        GL43C.glObjectLabel(GL43C.GL_BUFFER, buffer, "Zentix pieces: " + name);
        return buffer;
    }

    private static void put(int store, long at, float[] data) {
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, store);
        GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, at, data);
    }

    /** The burst: until then nothing moves. */
    public void burst(Law by) {
        law = by;
        put(lawStore, 0, by.table());
    }

    public List<Batch> batches() {
        return batches;
    }

    /** The same room with nothing in it. */
    public static Share room() {
        return new Share(FACES, PIECES, SLABS, BOXES);
    }

    private static final List<Sweep> SWEEPS = new ArrayList<>();

    private static Store store(int i) {
        return i == 0 ? faceStore : i == 1 ? pieceStore : i == 2 ? slabStore : boxStore;
    }

    /** A place for {@code n}: {@link Share} has seen to it that there is one, if not in a row, then after all are moved together. */
    private static int room(int i, int n) {
        Store s = store(i);
        int at = s.places.take(n);
        if (at < 0) {
            pack(i);
            at = s.places.take(n);
        }
        s.hold(s.places.end());
        if (i == 1) poseStore.hold(s.places.end());
        return at;
    }

    /** Boxes are all of one size and never want it. Poses are made anew each frame. */
    private static void pack(int i) {
        List<Batch> all = new ArrayList<>();
        for (Sweep s : SWEEPS) all.addAll(s.batches);
        all.sort(java.util.Comparator.comparingInt(b -> b.at[i]));
        int by = store(Store.STEP, GL15C.GL_STREAM_COPY), to = 0;
        for (Batch b : all) {
            if (b.at[i] != to) {
                store(i).move(b.at[i], to, b.takes[i], by);
                b.at[i] = to;
                b.row();
            }
            to += b.takes[i];
        }
        GL15C.glDeleteBuffers(by);
        store(i).places.pack();
        Base.LOG.info("Sweep: {} of store {} moved together", to, i);
    }

    /** For the lab: holes are left in all stores, and all is moved together over them. */
    public static void shake() {
        if (SWEEPS.isEmpty()) return;
        for (Sweep s : SWEEPS) for (int i = 0; i < s.batches.size(); i += 3) s.batches.get(i).gone = true;
        for (Sweep s : SWEEPS) s.reclaim(Double.NEGATIVE_INFINITY);
        for (int i = 0; i < 3; i++) pack(i);
    }

    /** {@code null}: no room for it, it goes as if there were no pieces. */
    public @Nullable Batch add(Cut c) {
        int[] takes = c.takes();
        if (!broken) for (int i = 0; i < 4; i++) if (!store(i).places.fits(takes[i])) {
            Base.LOG.warn("Sweep: no room for {} faces though it was kept, {}", takes[0], SHARE);
            c.drop();
            return null;
        }
        if (broken || !c.given()) {
            c.drop();
            return null;
        }
        Batch b = new Batch(c);
        b.row();
        put(slabStore.id, (long) b.at[2] * Cut.SLAB * 4, c.slabs);
        put(pieceStore.id, (long) b.at[1] * Cut.PIECE * 4, c.pieces);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, faceStore.id);
        GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, (long) b.at[0] * Cut.FACE * 4, c.faces);
        for (int i = 0; i < 4; i++) sum[i] += takes[i];
        batches.add(b);
        ground(c.x, c.z, c.nx, c.nz, c.size, c.ground);
        return b;
    }

    /** Room is won back from what others took the place of and, {@code now} seconds after the burst, from what has fallen. */
    public void reclaim(double now) {
        if (freed) return;
        batches.removeIf(b -> {
            if (!b.gone && !(now > b.to() + LASTS)) return false;
            b.leave();
            return true;
        });
    }

    /** Land where nothing breaks but pieces may come down, {@code h}: heights of {@code n} by {@code n} cells of {@code size} blocks. Before the cut of the same place, if there is one. */
    public void land(int x, int z, int n, int size, float[] h) {
        ground(x, z, n, n, size, h);
    }

    /** Heights on which things come to rest, {@code nx} by {@code nz} cells of {@code size} blocks. */
    private void ground(int x, int z, int nx, int nz, int size, float[] h) {
        int w = nx * size, d = nz * size;
        put(x - origin.getX() + MAP / 2, z - origin.getZ() + MAP / 2, 0, w, d, (i, j) -> Math.max(NONE, h[j / size * nx + i / size]));
        put(far(x, origin.getX()), far(z, origin.getZ()), MAP, w / FAR, d / FAR, (i, j) -> {
            // a slope: the middle of what is known, else half of what comes down on it would stand above it
            float sum = 0;
            int known = 0;
            for (int k = 0; k < FAR * FAR; k++) {
                float at = h[(j * FAR + k / FAR) / size * nx + (i * FAR + k % FAR) / size];
                if (at < -9000) continue;
                sum += at;
                known++;
            }
            return known == 0 ? NONE : sum / known;
        });
    }

    private static int far(int at, int origin) {
        return Math.floorDiv(at, FAR) - Math.floorDiv(origin, FAR) + MAP / 2;
    }

    private interface Height {
        float at(int i, int j);
    }

    private void put(int tx, int tz, int below, int w, int d, Height h) {
        if (tx < 0 || tz < 0 || tx + w > MAP || tz + d > MAP) return;
        FloatBuffer f = MemoryUtil.memAllocFloat(w * d);
        for (int j = 0; j < d; j++) for (int i = 0; i < w; i++) f.put(j * w + i, h.at(i, j));
        int was = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, ground);
        unpack();
        GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, tx, below + tz, w, d, GL11C.GL_RED, GL11C.GL_FLOAT, f);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, was);
        MemoryUtil.memFree(f);
    }

    private static int program(String name, boolean pack) {
        String text;
        long began = System.nanoTime();
        try (InputStream in = Sweep.class.getResourceAsStream("/assets/zentix_effects/shaders/sweep/" + name + ".csh")) {
            if (in == null) throw new IllegalStateException("no shader sweep/" + name);
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        if (pack) text = text.replaceFirst("\n", "\n#define PACK\n");
        int id = built(name, text);
        first(id);
        step(pack ? name + " for packs" : name, began);
        return id;
    }

    private static int built(String name, String text) {
        int s = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER), id = GL20C.glCreateProgram();
        GL20C.glShaderSource(s, text);
        GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException("sweep/" + name + ": " + GL20C.glGetShaderInfoLog(s));
        GL20C.glAttachShader(id, s);
        GL20C.glLinkProgram(id);
        GL20C.glDeleteShader(s);
        if (GL20C.glGetProgrami(id, GL20C.GL_LINK_STATUS) == 0) throw new IllegalStateException("sweep/" + name + ": " + GL20C.glGetProgramInfoLog(id));
        return id;
    }

    /** The program run once on a box with nothing in it, over a map of heights as a wave has it: a driver may finish it only then, and by what is bound. */
    private static void first(int program) {
        int before = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), none = store(4096, GL15C.GL_STATIC_DRAW);
        GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[1024]);
        for (int at = 8; at < 16; at++) bind(at, none);
        int unit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        int texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), sampler = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        if (Own.spare != null) GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, Own.spare.ground);
        GL33C.glBindSampler(0, 0);
        GL20C.glUseProgram(program);
        GL43C.glDispatchCompute(1, 1, 1);
        GL20C.glUseProgram(before);
        GL33C.glBindSampler(0, sampler);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL13C.glActiveTexture(unit);
        GL15C.glDeleteBuffers(none);
    }

    /**
     * All of it, while the game loads its resources, behind its loading screen: a driver that sees a program for the first time, after an install or its own update, may take 200 ms over it.
     * {@code packs}: one day a shader pack may draw the world.
     */
    public static void load(boolean packs) {
        if (!able()) return;
        loading = true;
        try {
            map();
            while (make());
        } catch (RuntimeException | LinkageError e) {
            // the game would not start for it
            off(e);
        }
        if (packs && !broken) try {
            if (FACE_PROGRAMS[1] == 0) FACE_PROGRAMS[1] = program("face", true);
        } catch (RuntimeException e) {
            // without a pack all goes on; with one it is tried again, and then there are no pieces
            Base.LOG.warn("Pieces under a shader pack will be missing", e);
        }
        loading = false;
    }

    /** One set for the next wave, clean. */
    private static void map() {
        if (Own.spare == null && !SWEEPS.isEmpty() || Own.spare != null && !Own.used) return;
        long began = System.nanoTime();
        if (Own.spare == null) Own.spare = Own.make();
        Own.spare.bare();
        Own.used = false;
        step("map of heights", began);
    }

    /** The next program; false: all are there. */
    private static boolean programs(boolean pack) {
        try {
            if (pieceProgram == 0) pieceProgram = program("piece", false);
            else if (FACE_PROGRAMS[pack ? 1 : 0] == 0) FACE_PROGRAMS[pack ? 1 : 0] = program("face", pack);
            else if (hideProgram == 0) hideProgram = program("hide", false);
            else if (counter == 0) {
                long began = System.nanoTime();
                first(countProgram());
                step("count", began);
            } else return false;
            return true;
        } catch (IllegalStateException e) {
            off(e);
            return false;
        }
    }

    /** A driver that will not take it, another Iris: things break without pieces, the game goes on. */
    private static void off(Throwable why) {
        broken = true;
        Base.LOG.error("Pieces before the wave are off", why);
    }

    /** What the pieces are drawn with depends on whether a pack draws the world. All of it is there after this; as a rule it was before ({@link #load}, {@link #warm}). */
    private boolean ready() {
        if (broken) return false;
        if (anew) {
            dropPrograms();
            anew = false;
        }
        fit();
        while (make());
        return !broken;
    }

    private static void dropPrograms() {
        for (int p : new int[] {pieceProgram, FACE_PROGRAMS[0], FACE_PROGRAMS[1], hideProgram}) GL20C.glDeleteProgram(p);
        pieceProgram = hideProgram = FACE_PROGRAMS[0] = FACE_PROGRAMS[1] = 0;
        places.clear();
    }

    /** What was made for another way of drawing the world goes. */
    private static void fit() {
        boolean now = ShaderPack.on();
        if (now == pack) return;
        dropArray();
        pack = now;
    }

    private static void dropArray() {
        for (int b : new int[] {cornerStore, drawStore}) GL15C.glDeleteBuffers(b);
        GL30C.glDeleteVertexArrays(array);
        cornerStore = drawStore = array = 0;
    }

    /** The next of the things that depend on no wave, each about as much as a frame may bear; false: there is nothing more to make, or it will not go. */
    private static boolean make() {
        if (broken) return false;
        if (programs(pack)) return true;
        if (broken) return false;
        long began = System.nanoTime();
        String what;
        try {
            if (stores()) what = "stores";
            else if (indices == 0) {
                // in one call: a driver may keep what is written piece by piece out of the card's own memory, and every frame reads it
                IntBuffer i = MemoryUtil.memAllocInt((DRAWN + SHEER) * 6);
                for (int q = 0; q < DRAWN + SHEER; q++) i.put(q * 4).put(q * 4 + 1).put(q * 4 + 2).put(q * 4 + 2).put(q * 4 + 3).put(q * 4);
                indices = GL15C.glGenBuffers();
                GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, indices);
                GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, i.flip(), GL15C.GL_STATIC_DRAW);
                named("indices", indices);
                MemoryUtil.memFree(i);
                what = "indices";
            } else if (array == 0) {
                array();
                what = "array";
            } else return false;
        } catch (IllegalStateException | ReflectiveOperationException | LinkageError e) {
            off(e);
            return false;
        }
        step(what, began);
        return !broken;
    }

    private static void array() throws ReflectiveOperationException {
        VertexFormat format = pack ? (VertexFormat) Class.forName("net.irisshaders.iris.vertices.IrisVertexFormats").getField("TERRAIN").get(null) : DefaultVertexFormat.BLOCK;
        words = format.getVertexSize() / 4;
        // face.csh writes corners of this many
        if (words != (pack ? 13 : 8)) throw new IllegalStateException("a corner has " + words + " words");
        cornerStore = named("corners", store(corners(), GL15C.GL_DYNAMIC_COPY));
        drawStore = store(CALLS * 4, GL15C.GL_DYNAMIC_COPY);
        array = GL30C.glGenVertexArrays();
        GlStateManager._glBindVertexArray(array);
        GlStateManager._glBindBuffer(GL15C.GL_ARRAY_BUFFER, cornerStore);
        format.setupBufferState();
        GlStateManager._glBindBuffer(GL15C.GL_ELEMENT_ARRAY_BUFFER, indices);
        GlStateManager._glBindVertexArray(0);
        BufferUploader.invalidate();
    }

    /** Of the list of corners, bytes: before the first sign of a wave one face's. */
    private static long corners() {
        return (wide ? DRAWN + SHEER : 1) * 4L * words * 4;
    }

    /** Whether a wave may come in this world: the longest list, which nothing else needs, waits for the first sign of one. It is made without data, and best in a frame of its own. */
    public static void expect(boolean wave) {
        if (wide == wave) return;
        wide = wave;
        if (array == 0) return;
        long began = System.nanoTime();
        // a new one, not the short one made longer: a driver judges a buffer by its past
        dropArray();
        try {
            array();
        } catch (IllegalStateException | ReflectiveOperationException | LinkageError e) {
            off(e);
            return;
        }
        if (wave) Base.LOG.info(String.format(Locale.ROOT, "Pieces before a wave: one may come, %d MB more on the card, %.2f ms", corners() >> 20, (System.nanoTime() - began) / 1e6));
    }

    /** What was made beforehand and how long each took, for the log: before a world was seen, and in it. */
    private static final List<String> MADE_IN = new ArrayList<>();
    private static final double[] SPENT = new double[2];
    private static boolean loading, told;
    private static int frames;
    private static double longest;
    private static String slowest = "nothing";

    private static void step(String what, long began) {
        double ms = (System.nanoTime() - began) / 1e6;
        SPENT[loading ? 0 : 1] += ms;
        if (!loading && ms > longest) {
            longest = ms;
            slowest = what;
        }
        if (!told) MADE_IN.add(String.format(Locale.ROOT, "%s %.1f%s", what, ms, loading ? "" : " (in the world)"));
    }

    /** Once a frame with a world, before anything of it is drawn: one of the things that are wanted anew after a change of pack or a wave. */
    public static void warm() {
        if (!able()) return;
        fit();
        if (make() || broken) return;
        map();
        if (told || ++frames < 200) return;
        told = true;
        Base.LOG.info(String.format(Locale.ROOT, "Pieces before a wave: ready, %d MB on the card; %.0f ms before the world, %.0f in it, the longest there %.1f (%s)", waits() >> 20, SPENT[0], SPENT[1], longest, slowest));
        Base.LOG.debug("Pieces before a wave, ms: {}", MADE_IN);
    }

    /** Card memory of what waits for a first sign of a wave, bytes. */
    private static long waits() {
        long all = (DRAWN + SHEER) * 24L + corners() + MAP * MAP * 4L;
        for (Store s : new Store[] {faceStore, pieceStore, slabStore, boxStore, poseStore}) all += (long) s.room * s.each;
        return all;
    }

    /** The programs of the world the way of drawing was tried with: in the picture, in a pack's shadow map, among far terrain. */
    private static final List<Set<ShaderInstance>> TRIED = List.of(Collections.newSetFromMap(new WeakHashMap<>()), Collections.newSetFromMap(new WeakHashMap<>()), Collections.newSetFromMap(new WeakHashMap<>()));

    /**
     * No wave is there: a draw of nothing, once with each program of the world, for a driver finishes a program at its first draw and holds the frame for it. A pack changed or resources read
     * anew bring others. {@code seen}: a world is on the screen; those of the game itself are there before.
     */
    public static void rehearse(Vec3 eye, Matrix4f model, Matrix4f projection, boolean sun, boolean seen) {
        if (!able() || !SWEEPS.isEmpty() || Own.spare == null || array == 0 || pack != ShaderPack.on()) return;
        ShaderInstance with = pack || program == null ? GameRenderer.getRendertypeCutoutMippedShader() : program;
        if (with == null || !TRIED.get(sun ? 1 : seen && LodTarget.projection() != null ? 2 : 0).add(with)) return;
        loading = !seen;
        long began = System.nanoTime();
        Sweep s = new Sweep(BlockPos.containing(eye));
        s.burst(Law.of(eye, 3200, r -> new Law.At(r / 340, 0, 1, 0)));
        // a box with nothing in it
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, boxStore.id);
        GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[8]);
        s.draw(0, eye, model, projection, sun, true);
        s.close();
        Own.used = false;
        step(sun ? "first draw of shadows" : "first draw", began);
        loading = false;
    }

    private int at(int program, String name) {
        return places.computeIfAbsent(program + name, n -> GL20C.glGetUniformLocation(program, name));
    }

    /** {@code now}: seconds since the burst. */
    public void draw(double now, Vec3 eye, Matrix4f model, Matrix4f projection) {
        draw(now, eye, model, projection, false, false);
    }

    /** What stands or flies near the eye, for a pack's shadow map: places are from the eye as in the picture itself. */
    public void shadows(double now, Vec3 eye, Matrix4f model, Matrix4f projection) {
        draw(now, eye, model, projection, true, false);
    }

    /** {@code nothing}: all is done as for a wave, with no piece ({@link #rehearse}). */
    private void draw(double now, Vec3 eye, Matrix4f model, Matrix4f projection, boolean sun, boolean nothing) {
        if (freed || law == null) return;
        long began = System.nanoTime();
        List<Batch> seen = new ArrayList<>();
        Matrix4f whole = new Matrix4f(projection).mul(model);
        Vector4f[] planes = new Vector4f[5];
        for (int i = 0; i < 5; i++) {
            Vector4f p = whole.frustumPlane(i, new Vector4f());
            planes[i] = p.div((float) Math.sqrt(p.x * p.x + p.y * p.y + p.z * p.z));
        }
        for (Batch b : batches) {
            if (!b.shown || b.gone || now > b.to() + LASTS) continue;
            double x = b.middle.x - eye.x, y = b.middle.y - eye.y, z = b.middle.z - eye.z, r = b.radius + (now > b.from() ? 40 : 1);
            boolean out = sun && x * x + y * y + z * z > (SHADOWS + r) * (SHADOWS + r);
            for (int i = 0; i < 5 && !out; i++) out = planes[i].x * x + planes[i].y * y + planes[i].z * z + planes[i].w < -r;
            if (!out) seen.add(b);
        }
        active = seen.size();
        if (seen.isEmpty() && !nothing) {
            took = System.nanoTime() - began;
            return;
        }
        if (!ready()) return;
        if (!nothing) expect(true);
        if (broken) return;
        if (!sun && !all && !nothing) hides.make(hideProgram);
        // the draw before this one, of the shadows or of the last frame, may still read what is written anew here
        GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL42C.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT | GL42C.GL_BUFFER_UPDATE_BARRIER_BIT);
        int before = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, drawStore);
        GL15C.glBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, new int[] {0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, DRAWN * 6, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0, 0, 0, 0});
        int unit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        int texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), sampler = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, ground);
        GL33C.glBindSampler(0, 0);

        int p = pieceProgram, faceProgram = FACE_PROGRAMS[pack ? 1 : 0];
        GL20C.glUseProgram(p);
        bind(8, slabStore.id);
        bind(9, pieceStore.id);
        bind(10, poseStore.id);
        bind(11, lawStore);
        Vec3 burst = law.burst();
        GL20C.glUniform1f(at(p, "now"), (float) now);
        GL20C.glUniform1f(at(p, "range"), (float) law.range());
        GL20C.glUniform1f(at(p, "force"), force);
        GL20C.glUniform3f(at(p, "burst"), (float) (burst.x - origin.getX()), (float) (burst.y - origin.getY()), (float) (burst.z - origin.getZ()));
        GL20C.glUniform2i(at(p, "groundAt"), Math.floorMod(origin.getX(), FAR), Math.floorMod(origin.getZ(), FAR));
        GL20C.glUniform1f(at(p, "groundY"), origin.getY());
        boolean knows = !sun && !all && hides.bind();
        GL20C.glUniform1i(at(p, "hides"), knows ? 1 : 0);
        if (knows) {
            GL20C.glUniformMatrix4fv(at(p, "was"), false, hides.view);
            GL20C.glUniform3f(at(p, "wasEye"), (float) (hides.eye.x - origin.getX()), (float) (hides.eye.y - origin.getY()), (float) (hides.eye.z - origin.getZ()));
            GL20C.glUniform2f(at(p, "wasSize"), hides.width, hides.height);
            GL20C.glUniform1f(at(p, "wasPixels"), hides.pixels * hides.height);
            GL20C.glUniform1f(at(p, "smokes"), hides.smokes);
        }
        run(p, seen, false, now, nothing);
        if (knows) hides.unbind();
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);

        p = faceProgram;
        GL20C.glUseProgram(p);
        bind(8, faceStore.id);
        bind(12, cornerStore);
        bind(13, drawStore);
        bind(11, sizeStore);
        Window window = Minecraft.getInstance().getWindow();
        GL20C.glUniform1i(at(p, "most"), DRAWN);
        GL20C.glUniform1i(at(p, "mostClear"), sheer);
        GL20C.glUniform1i(at(p, "all"), sun ? 1 : 0);
        GL20C.glUniform1i(at(p, "ours"), program == null ? 0 : 1);
        GL20C.glUniform1f(at(p, "pixel"), 2 / (projection.m11() * window.getHeight()));
        GL20C.glUniform3f(at(p, "eye"), (float) (eye.x - origin.getX()), (float) (eye.y - origin.getY()), (float) (eye.z - origin.getZ()));
        for (int i = 0; i < 5; i++) GL20C.glUniform4f(at(p, "view[" + i + "]"), planes[i].x, planes[i].y, planes[i].z, planes[i].w);
        // past the world's far plane its depth tells nothing apart: those faces go among the far terrain
        Matrix4f beyond = sun ? null : LodTarget.projection();
        GL20C.glUniform4f(at(p, "ahead"), whole.m03(), whole.m13(), whole.m23(), whole.m33());
        GL20C.glUniform1f(at(p, "beyond"), beyond == null ? 1e9f : .95f * projection.m32() / (projection.m22() + 1));
        run(p, seen, true, now, nothing);
        GL42C.glMemoryBarrier(GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        // six indices a face, and never more than there is room for
        GL20C.glUseProgram(countProgram());
        GL20C.glUniform1i(0, DRAWN);
        GL20C.glUniform1i(1, sheer);
        GL43C.glDispatchCompute(1, 1, 1);
        GL42C.glMemoryBarrier(GL42C.GL_COMMAND_BARRIER_BIT | GL42C.GL_VERTEX_ATTRIB_ARRAY_BARRIER_BIT | GL43C.GL_SHADER_STORAGE_BARRIER_BIT);
        GL20C.glUseProgram(before);
        GL33C.glBindSampler(0, sampler);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL13C.glActiveTexture(unit);
        paint(model, projection, beyond);
        if (!sun && !nothing) hides.keep(whole, eye, projection);
        took = System.nanoTime() - began;
    }

    /** One call for all that is seen: a call a box cost the frame thread 5 ms over a city. */
    private void run(int program, List<Batch> seen, boolean ofFaces, double now, boolean nothing) {
        int n = 0, all = 0;
        int[] of = new int[seen.size()];
        for (int i = 0; i < of.length; i++) {
            Batch b = seen.get(i);
            int count = !ofFaces ? b.pieces : now > b.to() + b.apart ? b.moving : b.faces;
            all += count;
            n += of[i] = count + 63 >> 6;
        }
        if (ofFaces) looked = all;
        else moved = all;
        // of nothing the first group, of the empty box
        IntBuffer groups = MemoryUtil.memCallocInt(Math.max(1, n) * 2);
        for (int i = 0; i < of.length; i++) for (int g = 0; g < of[i]; g++) groups.put(seen.get(i).index).put(g);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, groupStore);
        if (nothing) n = 1;
        GL15C.glBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, groups.rewind(), GL15C.GL_STREAM_DRAW);
        MemoryUtil.memFree(groups);
        bind(14, groupStore);
        bind(15, boxStore.id);
        for (int from = 0; from < n; from += CALL) {
            GL20C.glUniform1i(at(program, "from"), from);
            GL43C.glDispatchCompute(Math.min(CALL, n - from), 1, 1);
        }
    }

    private static int counter;

    private static int countProgram() {
        if (counter != 0) return counter;
        return counter = built("count", """
                #version 430 core
                layout(local_size_x = 1) in;
                layout(std430, binding = 13) buffer Draw { uint near[5], far[5], clear[5], clearFar[5], made, nears, fars, clears, clearFars, sheers; };
                layout(location = 0) uniform int most;
                layout(location = 1) uniform int mostClear;
                layout(std430, binding = 11) buffer Sizes { uint least, sizes[256]; };
                void main() {
                    near[0] = nears * 6u;
                    far[0] = fars * 6u;
                    far[2] = (uint(most) - fars) * 6u;
                    clear[0] = clears * 6u;
                    clearFar[0] = clearFars * 6u;
                    clearFar[2] = (uint(most + mostClear) - clearFars) * 6u;
                    // for the next frame: from the largest on, as many sizes as there is room for
                    uint all = 0u;
                    least = 0u;
                    for (int i = 255; i >= 0; i--) {
                        all += sizes[i];
                        if (all > uint(mostClear) && least == 0u) least = uint(min(i + 1, 255));
                        sizes[i] = 0u;
                    }
                    sheers = all;
                }
                """);
    }

    private static void bind(int at, int store) {
        GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, at, store);
    }

    private void paint(Matrix4f model, Matrix4f projection, @Nullable Matrix4f beyond) {
        RenderType type = RenderType.cutoutMipped();
        type.setupRenderState();
        float fogFrom = RenderSystem.getShaderFogStart(), fogTo = RenderSystem.getShaderFogEnd();
        if (net.neoforged.fml.ModList.get().isLoaded("voxy") && ownEdge(fogTo, Minecraft.getInstance().gameRenderer.getRenderDistance())) {
            RenderSystem.setShaderFogStart(1e8f);
            RenderSystem.setShaderFogEnd(2e8f);
        }
        ShaderInstance shader = pack || program == null ? RenderSystem.getShader() : program;
        if (shader != null) {
            Window window = Minecraft.getInstance().getWindow();
            GlStateManager._glBindVertexArray(array);
            GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, drawStore);
            boolean clamp = GL11C.glIsEnabled(GL33C.GL_DEPTH_CLAMP);
            GL11C.glEnable(GL33C.GL_DEPTH_CLAMP);
            // a wall still standing lies over the rubble that is already in its place
            RenderSystem.enablePolygonOffset();
            // little by the slant: a whole pixel's worth of it is blocks of depth on a floor seen from afar, and rooms showed through their walls as dark lines
            RenderSystem.polygonOffset(-.05f, -4);
            // a pack has what one sees through among the others
            ShaderInstance sheer = pack ? null : GameRenderer.getRendertypeTranslucentShader();
            // all far ones first, glass too: what is near does not stand in their depth
            if (beyond != null) {
                paint(shader, model, beyond, window, 20, true);
                if (sheer != null) glass(sheer, model, beyond, window, 60, true);
            }
            paint(shader, model, projection, window, 0, false);
            if (sheer != null) glass(sheer, model, projection, window, 40, false);
            RenderSystem.polygonOffset(0, 0);
            RenderSystem.disablePolygonOffset();
            if (!clamp) GL11C.glDisable(GL33C.GL_DEPTH_CLAMP);
            GL15C.glBindBuffer(GL40C.GL_DRAW_INDIRECT_BUFFER, 0);
            GlStateManager._glBindVertexArray(0);
            BufferUploader.invalidate();
        }
        RenderSystem.setShaderFogStart(fogFrom);
        RenderSystem.setShaderFogEnd(fogTo);
        type.clearRenderState();
    }

    public static void shaders(RegisterShadersEvent e) {
        program = null;
        try {
            e.registerShader(new ShaderInstance(e.getResourceProvider(), Base.id("pieces"), DefaultVertexFormat.BLOCK), s -> program = s);
        } catch (IOException ex) {
            Base.LOG.error("Shader pieces failed to load: thin glass is lost from afar", ex);
        }
    }

    /** One call, {@code at} bytes into the list of them. {@code far}: among the far terrain. A pack's program binds its own buffer as it begins and the game's as it ends, so the far one comes between the two. */
    private static void paint(ShaderInstance shader, Matrix4f model, Matrix4f projection, Window window, long at, boolean far) {
        shader.setDefaultUniforms(VertexFormat.Mode.QUADS, model, projection, window);
        if (shader.CHUNK_OFFSET != null) shader.CHUNK_OFFSET.set(0f, 0f, 0f);
        shader.apply();
        boolean among = far && LodTarget.bind();
        GL40C.glDrawElementsIndirect(GL11C.GL_TRIANGLES, GL11C.GL_UNSIGNED_INT, at);
        if (among) LodTarget.unbind();
        shader.clear();
    }

    /** Blended over what is behind it, and no wall in the depth: the next frame would leave out what is seen through it ({@link Hides}). */
    private static void glass(ShaderInstance shader, Matrix4f model, Matrix4f projection, Window window, long at, boolean far) {
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        paint(shader, model, projection, window, at, far);
        RenderSystem.depthMask(true);
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    /**
     * Whether the world's fog is only that of its own last chunk, which must not lie on what stands beyond it. One that reaches farther was set for the far terrain as well (Roxy, over all that
     * Voxy draws, from 192 blocks on): without it a house far away lost its haze as its pieces took its place.
     */
    static boolean ownEdge(float fogTo, float drawn) {
        return fogTo <= drawn * 1.01f + 1;
    }

    /** For the lab, it stops the card: faces of the last frame. */
    public int drawn() {
        if (drawStore == 0) return 0;
        int[] n = new int[CALLS];
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, drawStore);
        GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, n);
        return n[MADE] + n[MADE + 5];
    }

    /** For the lab, it stops the card: faces one sees through that the last frame had, drawn or not. */
    public int clear() {
        if (drawStore == 0) return 0;
        int[] n = new int[CALLS];
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, drawStore);
        GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, n);
        return n[MADE + 5];
    }

    /** For the lab, it stops the card: how many pieces of the last frame are hidden and by what, with some of each. */
    public String hidden() {
        if (law == null || freed) return "";
        FloatBuffer all = MemoryUtil.memAllocFloat(pieceStore.places.end() * 12);
        GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, poseStore.id);
        GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, all);
        int[] n = new int[3];
        StringBuilder some = new StringBuilder();
        for (Batch b : batches) for (int i = b.at[1]; i < b.at[1] + b.pieces; i++) {
            int why = Math.clamp((int) all.get(12 * i + 10), 0, 2);
            if (n[why]++ % 20_000 != 1_000) continue;
            Vec3 at = new Vec3(origin.getX() + all.get(12 * i), origin.getY() + all.get(12 * i + 1), origin.getZ() + all.get(12 * i + 2));
            some.append(String.format(java.util.Locale.ROOT, "; %d at %.0f %.0f %.0f, %.0f from the eye, before %.0f", why, at.x, at.y, at.z, at.distanceTo(hides.eye), all.get(12 * i + 11)));
        }
        MemoryUtil.memFree(all);
        return "seen " + n[0] + ", behind things " + n[1] + ", in smoke " + n[2] + some;
    }

    @Override
    public String toString() {
        return sum[3] + " boxes, " + sum[2] + " slabs, " + sum[1] + " pieces, " + sum[0] + " faces; in view " + active + " boxes, " + hides + ", frame thread " + took / 1000 + " us";
    }

    public void free() {
        if (freed) return;
        Base.LOG.info("Sweep ended: {}; {}", this, SHARE);
        close();
    }

    /** What the next wave needs as well stays; of the stores only their first size: one city can have made them 300 MB. */
    private void close() {
        freed = true;
        batches.forEach(Batch::leave);
        batches.clear();
        SWEEPS.remove(this);
        if (SWEEPS.isEmpty()) {
            if (!AHEAD || faceStore.grown() || pieceStore.grown() || slabStore.grown() || boxStore.grown()) {
                for (Store s : new Store[] {faceStore, pieceStore, slabStore, boxStore, poseStore}) GL15C.glDeleteBuffers(s.id);
                faceStore = null;
            }
            if (!AHEAD) {
                dropArray();
                dropPrograms();
                GL15C.glDeleteBuffers(indices);
                indices = 0;
            }
            SHARE.forget();
        }
        hides.free();
        own.back();
    }
}
