package ua.zentix.scene.view;

import ua.zentix.base.api.sound.Outdoor;
import com.mojang.blaze3d.platform.GlStateManager;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LayerLightEventListener;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.matter.MatterStream;

import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.util.Arrays;

/**
 * Outdoor air and block light near the camera: Minecraft skylight and block light in a 160×64×160-block window around the eye,
 * as a 3D texture (RGBA8: skylight / 15, block light / 15, the smoke's and dust's open share, unused). Pall dust and haze, wall head — matter in outdoor air: it enters tunnels, caves and basements
 * only through openings; pall rays (and pall shadow on the world, and pall before layer quads) use field extinction ×
 * this fraction ({@code pall.glsl}: {@code pallOpen}). Without it the pall field depends on height above coarse terrain, and
 * a few-block ray to a wall in a mine below the pall passed through dense dust — underground haze.
 * <p>
 * Skylight measures connection to open sky, computed by Minecraft itself: 15 outdoors (14 under leaves),
 * 15 to the bottom of a shaft open to the sky, then decreasing by 1 per tunnel block from its base; 0 in a sealed working. It does
 * not know how much dust enters an opening: the skylight fraction is an estimate (indoor concentration by air exchange with outdoors
 * is not computed), rather than a law. Outside the window — outdoor air (1): distant pall stays as before.
 * <p>
 * Block light ({@code G}, from the same client light engine) is what torches, lamps and other light-emitting blocks put into
 * that air: the pall's dust scatters it (a glow around a lamp in the haze) and the pall's shadow on the world
 * leaves the share of a pixel's light that came from them (the pass that shades it). Light carried by entities (a torch held
 * with LambDynamicLights) is not in the light engine; {@link MovingLight} overlays it near the eye, as the larger of the two,
 * the way that mod lights blocks.
 * <p>
 * Smoke and dust ({@code B}, {@code MatterPicture.Open}) lie on the surface leaves and air let them through (the low dust's
 * own ground, {@link ua.zentix.base.api.DustTop#top}): above it a voxel is open (1) whatever the leaves left of its
 * skylight (a forest floor under a closed canopy reads skylight 11 or less); below it (under a roof, in the ground) its skylight,
 * so a room is reached only through its openings. Skylight alone read every forest floor as a room.
 * <p>
 * Window uses 16³ sections, wrapped modulo texture size (world section (x, y, z) always uses the same texture slot): eye
 * enters a neighbouring section — fill only newly included sections; reread {@link #REFRESH} sections per frame
 * in rotation (light changes as the shock wave breaks walls and roofs), {@link #TURN} apart at least: entire window in 100 frames, 1.7 s; a held section whose light
 * layer the engine replaced is read again at once, nearest first ({@link #changed}). A frame reads at most
 * {@link #FILL} sections from the light engine, nearest the eye first ({@link #plan}): a fresh window (the first pall frame
 * of a detonation, a teleport) read all its sections (216 then) in one frame, 349 ms with cold code in a 300 kt repro; sections still
 * waiting read as outdoor air, as an unloaded chunk does, until their turn (a whole fresh window in 34 frames).
 * While the pall is out of view, the window is neither updated nor reset (returning does not refill it all);
 * reset on world change. No client chunk — outdoor air.
 */
public final class OpenAir {
    /** Window, blocks: horizontal and vertical (multiples of 16). */
    public static final int SIZE_XZ = 160, SIZE_Y = 64;
    private static final int SX = SIZE_XZ / 16, SY = SIZE_Y / 16;
    /** Sections refreshed per frame, those of a chunk, and the least time between two such turns, ns: at more frames a second the window need not be read more often. */
    static final int REFRESH = SY;
    static final long TURN = 1_000_000_000L / 60;
    /** Sections read from the light engine per frame at most: new ones nearest the eye first, then the refresh. */
    static final int FILL = 12;
    /** Sections in the window. */
    static final int SECTIONS = SX * SY * SX;

    /** Bytes per voxel: skylight, block light, the smoke's and dust's open share, and what a flash goes by while light and picture are not of one moment ({@link #late}) (RGBA8). */
    static final int TEXEL = 4;
    private static ByteBuffer section;
    /** One section in texture order before upload. */
    private static final byte[] VOXELS = new byte[TEXEL * 4096];
    /** This frame's window sections (chunk by chunk, so the four of one that are read in a frame share its {@link #SURFACE}), and those to read ({@link #plan}): window indices. */
    private static final long[] KEYS = new long[SECTIONS];
    private static final int[] DUE = new int[FILL];
    /** Sections waiting (not yet read), window index and squared distance to the eye section, for {@link #plan}. */
    private static final int[] WAIT = new int[SECTIONS], WAIT_D = new int[SECTIONS];
    /** How long a buried cell keeps the light it had, ns: the chunk is drawn anew well within it. */
    static final long KEEPS = 1_000_000_000L;
    /**
     * Frames in a row on which every held section of a full window came back as a new layer ({@link #engineCopies}), and whether
     * that latched: a light engine that hands out a fresh copy on each read (Starlight-style engines' vanilla view) would mark the
     * whole window changed every frame, and the nearest {@link #FILL} would be all it ever reread. Latched, held sections refresh
     * by the rotation alone.
     */
    private static int allChanged;
    private static boolean copies;
    /** What a frame gives to reading sections, ns; one is read in any case. */
    private static final long TIME = 500_000;

    /** Pictures of a world begun ({@link #picture}). */
    private static long pictures;

    private static View view = new View();

    /** What one view keeps. */
    private static final class View {
        int texture = -1;
        /** Window contents as uploaded from the light engine ({@link #TEXEL} per voxel, texture layout): the moving-light overlay restores from it. */
        byte[] mirror;
        /** Voxels with block light above 0 in each slot, and their sum. */
        final int[] litOf = new int[SECTIONS];
        int lit;
        /** World section in each window slot ({@link SectionPos#asLong}); {@link Long#MIN_VALUE} — none. */
        final long[] stored = new long[SECTIONS];
        /** Whether a slot's section was read from a loaded chunk; when a cell of it was last buried ({@link #late}), ns, 0: none keeps a light. */
        final boolean[] read = new boolean[SECTIONS];
        final long[] buried = new long[SECTIONS];
        /**
         * The light engine's skylight and block-light layers each slot was read from ({@link #changed}); null for a placeholder or a
         * section without its own layer.
         */
        final Object[] skySeen = new Object[SECTIONS], lampsSeen = new Object[SECTIONS];
        MovingLight.Box moving = new MovingLight.Box();
        int refreshAt;
        /** When the rotation had its last turn, ns. */
        long turned = System.nanoTime() - TURN;
        /** Lower world window corner (blocks), and whether this frame has a window. */
        int x0, y0, z0;
        boolean ready;
        /** The picture this window was last brought to an eye for: a slow frame's second pass read it all over again. */
        long brought = -1;
        /** Frame eye used by shaders to compute positions. */
        Vec3 eye = Vec3.ZERO;
        /**
         * World owning window sections (different world — rebuild window: sections at the same positions are not its own); weak reference avoids retaining
         * a departed world.
         */
        WeakReference<ClientLevel> world = new WeakReference<>(null);
    }

    private OpenAir() {}

    /** A picture of the world begins, the player's or another camera's. */
    public static void picture() {
        pictures++;
    }

    /** Whether a window brought to its eye for picture {@code brought} is good for {@code now}: a camera that stands still needs it kept up all the same. */
    static boolean kept(long brought, long now, boolean same) {
        return same && brought == now;
    }

    /**
     * The window for the matter engine: its low corner in {@code low} (blocks of the world); the 3D texture, a world block at its
     * coordinates modulo {@link #SIZE_XZ}, {@link #SIZE_Y}. 0: none, all air is outdoors.
     */
    public static int around(ClientLevel level, Vec3 at, int[] low) {
        if (!update(level, at)) return 0;
        low[0] = view.x0; low[1] = view.y0; low[2] = view.z0; return view.texture;
    }

    /**
     * Window around {@code eye} for this frame (new sections and {@link #REFRESH} in rotation), by whichever pass of the frame comes first; false — no window (shader treats all air as outdoors).
     */
    public static boolean update(ClientLevel level, Vec3 eye) {
        if (kept(view.brought, pictures, view.ready && level == view.world.get() && eye.equals(view.eye))) return true;
        view.brought = pictures;
        // a skyless dimension (End) has zero skylight everywhere: no window there, all air is outdoors
        if (!level.dimensionType().hasSkyLight() || !ensure()) return view.ready = false;
        if (level != view.world.get()) {
            Arrays.fill(view.stored, Long.MIN_VALUE);
            view.moving = new MovingLight.Box();
            view.world = new WeakReference<>(level);
        }
        view.eye = eye;
        int ex = (int) Math.floor(eye.x), ey = (int) Math.floor(eye.y), ez = (int) Math.floor(eye.z);
        view.x0 = start(ex, SIZE_XZ);
        view.y0 = start(ey, SIZE_Y);
        view.z0 = start(ez, SIZE_XZ);
        int sx0 = view.x0 >> 4, sy0 = view.y0 >> 4, sz0 = view.z0 >> 4;
        LayerLightEventListener sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
        LayerLightEventListener block = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        // tightly packed unpacking: vanilla leaves row length and skips from its images (maps, font glyphs), and
        // the driver would read beyond a 4 KB section; section rows are 16 bytes, unaffected by alignment (4)
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, view.texture);
        int i = 0;
        for (int sx = sx0; sx < sx0 + SX; sx++)
            for (int sz = sz0; sz < sz0 + SX; sz++)
                for (int sy = sy0; sy < sy0 + SY; sy++) KEYS[i++] = SectionPos.asLong(sx, sy, sz);
        if (nothingHeld(KEYS, view.stored)) blank(level);
        int held = 0, renewed = 0;
        for (int k = 0; k < SECTIONS && !copies; k++) {
            long key = KEYS[k];
            int slot = slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
            if (view.stored[slot] != key) continue;
            SectionPos at = SectionPos.of(key);
            view.stored[slot] = changed(key, view.skySeen[slot], sky.getDataLayerData(at), view.lampsSeen[slot], block.getDataLayerData(at));
            // what buried cells kept is over
            if (view.buried[slot] != 0 && !keeps(view.buried[slot], System.nanoTime())) view.stored[slot] = ~key;
            // a section with a layer of its own counts toward the copy check (an empty sky section has none)
            if (view.skySeen[slot] == null) continue;
            held++;
            if (view.stored[slot] != key) renewed++;
        }
        allChanged = held >= SECTIONS / 2 && renewed == held ? allChanged + 1 : 0;
        if (engineCopies(allChanged) && !copies) {
            copies = true;
            ua.zentix.base.Base.LOG.info("Outdoor air: the light engine hands out a new layer on every read; changed sections wait for the rotation");
        }
        surfaceOf = null;
        int n = plan(KEYS, view.stored, ex >> 4, ey >> 4, ez >> 4, view.refreshAt, DUE);
        // the nearest come first; what is left keeps the light it has for some frames more
        long began = System.nanoTime();
        boolean turn = began - view.turned >= TURN;
        // counted from the turn that was due, not from this frame: frames a hair shorter than a turn would halve the rate
        if (turn) view.turned = Math.max(view.turned + TURN, began - TURN);
        boolean reread = false;
        for (int k = 0; k < n && (k == 0 || System.nanoTime() - began < TIME); k++) {
            long key = KEYS[DUE[k]];
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key), slot = slot(sx, sy, sz);
            if (view.stored[slot] == key) {
                // those held already come last; a turn ends with its chunk, so one cut short does not set all later ones across two
                if (!turn || reread && view.refreshAt % SY == 0) break;
                reread = true;
                view.refreshAt = (DUE[k] + 1) % SECTIONS;
            }
            load(level, sky, block, sx, sy, sz, slot, false);
            view.stored[slot] = key;
        }
        // sections still waiting hold another place's light (the window moved) or nothing yet: outdoor air until read
        air = false;
        for (int k = 0; k < SECTIONS; k++) {
            long key = KEYS[k];
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key), slot = slot(sx, sy, sz);
            if (view.stored[slot] == key || view.stored[slot] == ~key) continue;
            load(level, sky, block, sx, sy, sz, slot, true);
            view.stored[slot] = ~key;
        }
        // a chunk is not kept past the frame
        surfaceOf = null;
        // light carried by entities (LambDynamicLights) over the light engine's, after the sections it overlays were refreshed
        MovingLight.overlay(view.moving, ex, ey, ez);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return view.ready = true;
    }

    /**
     * What a held section's slot stores now: {@code key} while the light engine still holds the layers it was read from, else
     * {@code ~key}, a section waiting to be read again ({@link #plan}: nearest the eye first), its old light kept until then. The
     * light engine writes a changed section's light into a copy of its layer ({@code LayerLightSectionStorage.getDataLayerToWrite})
     * and shows the copy, so a wall or roof a blast broke, a crater it dug, or a chunk that arrived is a new layer object. The
     * rotation ({@link #REFRESH}) needs up to {@link #SECTIONS} / {@code REFRESH} frames (seconds at a blast's frame rate) to
     * reach a section; a fresh crater's dust would wait that long hidden in it as in solid ground ({@code MatterPicture.Open}).
     */
    static long changed(long key, Object skySeen, Object skyNow, Object lampsSeen, Object lampsNow) {
        return skySeen == skyNow && lampsSeen == lampsNow ? key : ~key;
    }

    /**
     * Whether {@code frames} frames in a row with every held section of a full window renewed mean an engine that copies its
     * layers on every read: vanilla renews only the sections whose light changed, and the frames of a broken town light up
     * section by section.
     */
    static boolean engineCopies(int frames) {
        return frames >= 3;
    }

    /**
     * Lower window bound along an axis of {@code size} with eye in block {@code eye}: section-aligned, eye at least
     * size/2 − 8 blocks from the edge (40 horizontally, 24 vertically).
     */
    public static int start(int eye, int size) {
        return Math.floorDiv(eye - size / 2 + 8, 16) * 16;
    }

    /** Window slot of world section (sx, sy, sz): the window wraps modulo its size. */
    static int slot(int sx, int sy, int sz) {
        return (Math.floorMod(sx, SX) * SY + Math.floorMod(sy, SY)) * SX + Math.floorMod(sz, SX);
    }

    /**
     * This frame's sections to read into {@code due} (indices into {@code keys}, the window's sections), returns their count,
     * at most {@code due.length}: sections whose slot does not hold them yet ({@code stored} ≠ key; a waiting placeholder
     * is stored as ~key), nearest the eye section (ex, ey, ez) first; the rest of the budget, up to {@link #REFRESH},
     * rereads held sections in rotation from window index {@code refreshAt}. Without GL: {@code OpenAirTest}.
     */
    static int plan(long[] keys, long[] stored, int ex, int ey, int ez, int refreshAt, int[] due) {
        int waiting = 0;
        for (int k = 0; k < keys.length; k++) {
            long key = keys[k];
            if (stored[slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))] == key) continue;
            int dx = SectionPos.x(key) - ex, dy = SectionPos.y(key) - ey, dz = SectionPos.z(key) - ez;
            int d = dx * dx + dy * dy + dz * dz, at = waiting++;
            // insertion by distance: 400 entries at most, once per frame
            while (at > 0 && WAIT_D[at - 1] > d) {
                WAIT[at] = WAIT[at - 1];
                WAIT_D[at] = WAIT_D[at - 1];
                at--;
            }
            WAIT[at] = k;
            WAIT_D[at] = d;
        }
        int n = Math.min(waiting, due.length);
        System.arraycopy(WAIT, 0, due, 0, n);
        for (int k = 0, left = Math.min(REFRESH, due.length - n); k < keys.length && left > 0; k++) {
            int at = (refreshAt + k) % keys.length;
            long key = keys[at];
            if (stored[slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))] != key) continue;
            due[n++] = at;
            left--;
        }
        return n;
    }

    /** {@link #VOXELS} hold a waiting section's outdoor air. */
    private static boolean air;

    /** No slot holds or awaits its section: a new world, or an eye put far away. */
    static boolean nothingHeld(long[] keys, long[] stored) {
        for (long key : keys) {
            long have = stored[slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))];
            if (have == key || have == ~key) return false;
        }
        return true;
    }

    /** The whole window outdoor air, each section waiting to be read; the card fills it at once, where it can, instead of section by section. */
    private static void blank(ClientLevel level) {
        if (org.lwjgl.opengl.GL.getCapabilities().glClearTexImage == 0) return;
        ByteBuffer air = section.clear().put((byte) 255).put((byte) 0).put((byte) 255).put((byte) 0).flip();
        org.lwjgl.opengl.ARBClearTexture.glClearTexImage(view.texture, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, air);
        for (int k = 0; k < view.mirror.length; k += TEXEL) {
            view.mirror[k] = view.mirror[k + 2] = (byte) 255;
            view.mirror[k + 1] = view.mirror[k + 3] = 0;
        }
        Arrays.fill(view.skySeen, null);
        Arrays.fill(view.lampsSeen, null);
        Arrays.fill(view.litOf, 0);
        view.lit = 0;
        for (long key : KEYS) view.stored[slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))] = ~key;
        ByteBuffer shut = section.clear().putInt(0).flip();
        for (long key : KEYS) {
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
            if (!under(level, sx, sy, sz)) continue;
            int tx = Math.floorMod(sx, SX) * 16, ty = Math.floorMod(sy, SY) * 16, tz = Math.floorMod(sz, SX) * 16;
            org.lwjgl.opengl.ARBClearTexture.glClearTexSubImage(view.texture, 0, tx, ty, tz, 16, 16, 16, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, shut);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
                int from = TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx);
                Arrays.fill(view.mirror, from, from + TEXEL * 16, (byte) 0);
            }
        }
    }

    /**
     * Whether a section not read yet lies wholly under the land: shut, not outdoors, until it is read. A flash asks for the window first and it takes some thirty
     * frames; meanwhile the ball lit the rock of a mine. The few whose cave is open to the sky are dark for as long.
     */
    private static boolean under(ClientLevel level, int sx, int sy, int sz) {
        net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        if (chunk == null) return false;
        int lowest = Integer.MAX_VALUE;
        for (int i = 0; i < 9; i++)
            lowest = Math.min(lowest, chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, i % 3 * 7, i / 3 * 7));
        return under(lowest, sy);
    }

    /** Whether section {@code sy} ends under land whose lowest top block is at {@code lowest}. */
    static boolean under(int lowest, int sy) {
        return sy * 16 + 15 < lowest;
    }

    /** Section (sx, sy, sz) into window slot {@code slot}: from the light engine, or outdoor air while it waits ({@code placeholder}). */
    private static void load(ClientLevel level, LayerLightEventListener sky, LayerLightEventListener block, int sx, int sy, int sz, int slot,
                             boolean placeholder) {
        long key = SectionPos.asLong(sx, sy, sz);
        // what the slot holds was read from this same section
        boolean again = view.read[slot] && view.skySeen[slot] != null && (view.stored[slot] == key || view.stored[slot] == ~key);
        view.read[slot] = !placeholder && level.getChunkSource().getChunkNow(sx, sz) != null;
        if (!again) view.buried[slot] = 0;
        view.skySeen[slot] = null;
        view.lampsSeen[slot] = null;
        if (placeholder) {
            // a fresh window waits with all its sections in one frame: the same voxels for each
            for (int k = 0; k < 4096 && !air; k++) {
                VOXELS[TEXEL * k] = (byte) 255;
                VOXELS[TEXEL * k + 1] = 0;
                VOXELS[TEXEL * k + 2] = (byte) 255;
                VOXELS[TEXEL * k + 3] = 0;
            }
            air = true;
        } else {
            view.buried[slot] = fill(level, sky, block, sx, sy, sz, again, view.buried[slot]);
            SectionPos at = SectionPos.of(sx, sy, sz);
            view.skySeen[slot] = sky.getDataLayerData(at);
            view.lampsSeen[slot] = block.getDataLayerData(at);
        }
        int tx = Math.floorMod(sx, SX) * 16, ty = Math.floorMod(sy, SY) * 16, tz = Math.floorMod(sz, SX) * 16;
        // most sections the rotation reads are as they were: the texture has them. One never sent holds nobody knows what
        boolean other = view.stored[slot] == Long.MIN_VALUE;
        int lamps = 0;
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < 16; y++) {
                int from = TEXEL * ((z * 16 + y) * 16), to = TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx);
                if (Arrays.mismatch(VOXELS, from, from + TEXEL * 16, view.mirror, to, to + TEXEL * 16) >= 0) {
                    System.arraycopy(VOXELS, from, view.mirror, to, TEXEL * 16);
                    other = true;
                }
                if (!placeholder) for (int b = 1; b < TEXEL * 16; b += TEXEL) if (VOXELS[from + b] != 0) lamps++;
            }
        }
        view.lit += lamps - view.litOf[slot];
        view.litOf[slot] = lamps;
        if (!other) return;
        section.clear();
        section.put(VOXELS).flip();
        send(tx, ty, tz, 16, 16, 16, section);
        view.moving.sent(sx, sy, sz);
    }

    /** World heights of a chunk's columns, x + 16 z: what dust lies on ({@link ua.zentix.base.api.DustTop#top}) and the game's own top. Of {@link #surfaceOf}, for one frame. */
    private static final int[] SURFACE = new int[256], TOP = new int[256];
    private static net.minecraft.world.level.chunk.LevelChunk surfaceOf;

    private static void surface(net.minecraft.world.level.chunk.LevelChunk chunk) {
        if (chunk == surfaceOf) return;
        surfaceOf = chunk;
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            SURFACE[z << 4 | x] = ua.zentix.base.api.DustTop.top(chunk, x0 + x, z0 + z);
            TOP[z << 4 | x] = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z);
        }
    }

    /** To the card through memory it is not using: queued frames still read the window's texture. */
    private static MatterStream stream;

    /** Voxels to a box of the bound window texture. */
    static void send(int x, int y, int z, int w, int h, int d, ByteBuffer voxels) {
        if (stream == null) stream = new MatterStream();
        stream.room(voxels.remaining()).put(0, voxels, voxels.position(), voxels.remaining());
        stream.image(GL12.GL_TEXTURE_3D, 0, x, y, z, w, h, d, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE);
    }

    /**
     * Section skylight, block light and the smoke's and dust's open share into {@link #VOXELS} ({@link #TEXEL} bytes per voxel; x
     * fastest, then y, then z — texture order). {@code again}: the slot holds this section as it was, with cells buried at {@code buried}; returns when they were now ({@link #BURIED}).
     */
    private static long fill(ClientLevel level, LayerLightEventListener sky, LayerLightEventListener block, int sx, int sy, int sz, boolean again, long buried) {
        byte[] v = VOXELS;
        if (level.getChunkSource().getChunkNow(sx, sz) == null || sy < level.getMinSection() || sy >= level.getMaxSection()) {
            // no chunk — unknown: outdoor air, no lamps; above world — sky, below — enclosed
            byte open = sy < level.getMinSection() ? 0 : (byte) 255;
            for (int k = 0; k < 4096; k++) {
                v[TEXEL * k] = open;
                v[TEXEL * k + 1] = 0;
                v[TEXEL * k + 2] = open;
                v[TEXEL * k + 3] = 0;
            }
            return 0;
        }
        long now = System.nanoTime();
        boolean kept = keeps(buried, now), fresh = false, any = false;
        SectionPos at = SectionPos.of(sx, sy, sz);
        DataLayer data = sky.getDataLayerData(at);
        // block light: a section without data has none (BlockLightSectionStorage: no light there)
        DataLayer lamps = block.getDataLayerData(at);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunkNow(sx, sz);
        // the layers' own bytes, two cells each; one that holds the same light everywhere has none, and asking it for them would give it some
        byte[] skies = data == null || data.isDefinitelyHomogenous() ? null : data.getData(), glows = lamps == null || lamps.isDefinitelyHomogenous() ? null : lamps.getData();
        var states = chunk.getSection(level.getSectionIndexFromSectionY(sy));
        int tx = Math.floorMod(sx, SX) * 16, ty = Math.floorMod(sy, SY) * 16, tz = Math.floorMod(sz, SX) * 16;
        int evenSky = data == null ? 0 : data.get(0, 0, 0), evenLamp = lamps == null ? 0 : lamps.get(0, 0, 0);
        surface(chunk);
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                // sections without their own data take skylight from the column above (SkyLightSectionStorage): same at every column height
                int column = data == null ? sky.getLightValue(pos.set(sx * 16 + x, sy * 16, sz * 16 + z)) : evenSky;
                // the smoke's and dust's surface in this column (leaves and air pass): open above it
                int surface = SURFACE[z << 4 | x] - sy * 16;
                int top = TOP[z << 4 | x] - sy * 16;
                for (int y = 0, k = TEXEL * (z * 256 + x), cell = z << 4 | x; y < 16; y++, k += TEXEL * 16, cell += 256) {
                    int s = skies == null ? column : nibble(skies, cell);
                    v[k] = (byte) (s * 17);
                    v[k + 1] = (byte) ((glows == null ? evenLamp : nibble(glows, cell)) * 17);
                    v[k + 2] = (byte) dustOpen(y > surface, s);
                    int had = 0;
                    if (s == 0 && again) {
                        int m = TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx + x);
                        int light = view.mirror[m] & 0xFF;
                        had = had(light, view.mirror[m + 3] & 0xFF, kept);
                        // a full block alone: a slab's or a carpet's cell is seen, and a room may have been roofed over it
                        if (had > 0 && !states.getBlockState(x, y, z).isSolidRender(level, pos.set(sx * 16 + x, sy * 16 + y, sz * 16 + z))) had = 0;
                        any |= had > 0;
                        fresh |= had > 0 && light > 0;
                    }
                    v[k + 3] = (byte) late(y > top, had);
                }
            }
        }
        return !any ? 0 : fresh ? now : buried;
    }

    /** Cell {@code y·256 + z·16 + x} of a light layer's bytes, as {@link DataLayer#get} reads it. */
    static int nibble(byte[] layer, int cell) {
        return layer[cell >> 1] >> ((cell & 1) << 2) & 15;
    }

    /**
     * The smoke's and dust's open share of a voxel, 0..255 ({@code MatterPicture.Open} maps it): open air above the column's dust
     * surface ({@code above}), its skylight {@code sky} (0..15) below it.
     */
    static int dustOpen(boolean above, int sky) {
        return above ? 255 : sky * 17;
    }

    /**
     * The light of the sky a flash goes by where the light engine's is not of the picture's moment, 0..255; 0: the engine's. As a wave breaks a wall, a cell that has just become rubble holds no light while the
     * wall behind it is drawn still: it keeps what it {@code had} as air, 254 at most, and the block there is still in the light it was drawn in. And a cell with nothing over it is open (255) before the
     * engine has brought the light there, whatever the block was drawn in. In rock and rooms neither is so.
     * What is kept ends after {@link #KEEPS}, or a room built since would be lit for good.
     */
    static int late(boolean open, int had) {
        return open ? 255 : Math.min(had, 254);
    }

    /** The light a cell now without any had, 0..255: by the engine at the last reading ({@code light}), or what it {@code stood} for since, while that is {@link #keeps kept}. */
    static int had(int light, int stood, boolean kept) {
        return Math.max(light, kept ? stood : 0);
    }

    /** Whether a light kept since {@code buried} is kept still at {@code now}, ns; 0: none is. */
    static boolean keeps(long buried, long now) {
        return buried != 0 && now - buried < KEEPS;
    }

    /**
     * Uploaded light-engine voxel at texture voxel (tx, ty, tz): skylight (channel 0), block light (1) or the smoke's and dust's open
     * share (2), a flash's light of the sky (3: {@link #late}), 0..255.
     */
    public static int stored(int tx, int ty, int tz, int channel) {
        return view.mirror[TEXEL * ((tz * SIZE_Y + ty) * SIZE_XZ + tx) + channel] & 0xFF;
    }

    /** Texture voxel of world block coordinate {@code c} along an axis of {@code size} (the window wraps modulo the size). */
    static int slot(int c, int size) {
        return Math.floorMod(c, size);
    }

    /** Whether this frame's window holds block light: from the light engine or carried by entities ({@link MovingLight}). */
    public static boolean lamps() {
        return view.ready && (view.lit > 0 || view.moving.had);
    }

    public static int texture() {
        return view.texture;
    }

    /** This frame's window: its low corner in the world in {@code low}, the eye it stands round in the answer; null: none, all air is outdoors. */
    public static @Nullable Vec3 window(int[] low) {
        low[0] = view.x0; low[1] = view.y0; low[2] = view.z0;
        return view.ready && view.texture >= 0 ? view.eye : null;
    }

    private static boolean ensure() {
        if (view.texture >= 0) return true;
        if (section == null) section = MemoryUtil.memAlloc(TEXEL * 4096);
        view.mirror = new byte[TEXEL * SIZE_XZ * SIZE_Y * SIZE_XZ];
        Arrays.fill(view.stored, Long.MIN_VALUE);
        Arrays.fill(view.litOf, 0);
        view.lit = 0;
        view.texture = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, view.texture);
        // linear and repeating: block light for the dust is read between voxel centres (pallBlockLight), across the window's
        // wrap seam as across any other voxel boundary; skylight and the surface's block light are read texel by texel
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL11.GL_REPEAT);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL11.GL_REPEAT);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL11.GL_RGBA8, SIZE_XZ, SIZE_Y, SIZE_XZ, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, (ByteBuffer) null);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return true;
    }

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private View its = new View();

        public void swap() {
            View v = view;
            view = its;
            its = v;
        }

        public void close() {
            FxViews.textures(its.texture);
        }
    }
}
