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
 * in rotation (light changes as the shock wave breaks walls and roofs): entire window in 100 frames; a held section whose light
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
    /** Sections refreshed per frame. */
    static final int REFRESH = 4;
    /** Sections read from the light engine per frame at most: new ones nearest the eye first, then the refresh. */
    static final int FILL = 12;
    /** Sections in the window. */
    static final int SECTIONS = SX * SY * SX;

    private static int texture = -1;
    private static ByteBuffer section;
    /** Bytes per voxel: skylight, block light, the smoke's and dust's open share, and what a flash goes by while light and picture are not of one moment ({@link #late}) (RGBA8). */
    static final int TEXEL = 4;
    /** One section in texture order before upload. */
    private static final byte[] VOXELS = new byte[TEXEL * 4096];
    /** This frame's window sections (x, y, z order), and those to read ({@link #plan}): window indices. */
    private static final long[] KEYS = new long[SECTIONS];
    private static final int[] DUE = new int[FILL];
    /** Sections waiting (not yet read), window index and squared distance to the eye section, for {@link #plan}. */
    private static final int[] WAIT = new int[SECTIONS], WAIT_D = new int[SECTIONS];
    /** Window contents as uploaded from the light engine ({@link #TEXEL} per voxel, texture layout): the moving-light overlay restores from it. */
    private static byte[] mirror;
    /** Voxels with block light above 0 in each slot (debug line), and their sum. */
    private static int[] LIT = new int[SX * SY * SX];
    private static int lit;
    /** World section in each window slot ({@link SectionPos#asLong}); {@link Long#MIN_VALUE} — none. */
    private static long[] STORED = new long[SX * SY * SX];
    /** Whether a slot's section was read from a loaded chunk; when a cell of it was last buried ({@link #late}), ns, 0: none keeps a light. */
    private static boolean[] READ = new boolean[SX * SY * SX];
    private static long[] BURIED = new long[SX * SY * SX];
    /** How long a buried cell keeps the light it had, ns: the chunk is drawn anew well within it. */
    static final long KEEPS = 1_000_000_000L;
    /**
     * The light engine's skylight and block-light layers each slot was read from ({@link #changed}); null for a placeholder or a
     * section without its own layer.
     */
    private static Object[] SKY_SEEN = new Object[SX * SY * SX], LAMPS_SEEN = new Object[SX * SY * SX];
    /**
     * Frames in a row on which every held section of a full window came back as a new layer ({@link #engineCopies}), and whether
     * that latched: a light engine that hands out a fresh copy on each read (Starlight-style engines' vanilla view) would mark the
     * whole window changed every frame, and the nearest {@link #FILL} would be all it ever reread. Latched, held sections refresh
     * by the rotation alone.
     */
    private static int allChanged;
    private static boolean copies;
    private static int refreshAt;
    /** Lower world window corner (blocks), and whether this frame has a window. */
    private static int x0, y0, z0;
    private static boolean ready;
    /** Frame eye used by shaders to compute positions. */
    private static Vec3 eye = Vec3.ZERO;
    /**
     * World owning window sections (different world — rebuild window: sections at the same positions are not its own); weak reference avoids retaining
     * a departed world.
     */
    private static WeakReference<ClientLevel> world = new WeakReference<>(null);

    /** What a frame gives to reading sections, ns; one is read in any case. */
    private static final long TIME = 500_000;

    /** Pictures of a world begun ({@link #picture}), and the one this window was last brought to an eye for: a slow frame's second pass read it all over again. */
    private static long pictures, brought = -1;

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
        low[0] = x0; low[1] = y0; low[2] = z0; return texture;
    }

    /**
     * Window around {@code eye} for this frame (new sections and {@link #REFRESH} in rotation), by whichever pass of the frame comes first; false — no window (shader treats all air as outdoors).
     */
    public static boolean update(ClientLevel level, Vec3 eye) {
        if (kept(brought, pictures, ready && level == world.get() && eye.equals(OpenAir.eye))) return true;
        brought = pictures;
        // a skyless dimension (End) has zero skylight everywhere: no window there, all air is outdoors
        if (!level.dimensionType().hasSkyLight() || !ensure()) return ready = false;
        if (level != world.get()) {
            Arrays.fill(STORED, Long.MIN_VALUE);
            MovingLight.reset();
            world = new WeakReference<>(level);
        }
        OpenAir.eye = eye;
        int ex = (int) Math.floor(eye.x), ey = (int) Math.floor(eye.y), ez = (int) Math.floor(eye.z);
        x0 = start(ex, SIZE_XZ);
        y0 = start(ey, SIZE_Y);
        z0 = start(ez, SIZE_XZ);
        int sx0 = x0 >> 4, sy0 = y0 >> 4, sz0 = z0 >> 4;
        LayerLightEventListener sky = level.getLightEngine().getLayerListener(LightLayer.SKY);
        LayerLightEventListener block = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        // tightly packed unpacking: vanilla leaves row length and skips from its images (maps, font glyphs), and
        // the driver would read beyond a 4 KB section; section rows are 16 bytes, unaffected by alignment (4)
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        int i = 0;
        for (int sx = sx0; sx < sx0 + SX; sx++)
            for (int sy = sy0; sy < sy0 + SY; sy++)
                for (int sz = sz0; sz < sz0 + SX; sz++) KEYS[i++] = SectionPos.asLong(sx, sy, sz);
        if (nothingHeld(KEYS, STORED)) blank(level);
        int held = 0, renewed = 0;
        for (int k = 0; k < SECTIONS && !copies; k++) {
            long key = KEYS[k];
            int slot = slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key));
            if (STORED[slot] != key) continue;
            SectionPos at = SectionPos.of(key);
            STORED[slot] = changed(key, SKY_SEEN[slot], sky.getDataLayerData(at), LAMPS_SEEN[slot], block.getDataLayerData(at));
            // what buried cells kept is over
            if (BURIED[slot] != 0 && !keeps(BURIED[slot], System.nanoTime())) STORED[slot] = ~key;
            // a section with a layer of its own counts toward the copy check (an empty sky section has none)
            if (SKY_SEEN[slot] == null) continue;
            held++;
            if (STORED[slot] != key) renewed++;
        }
        allChanged = held >= SECTIONS / 2 && renewed == held ? allChanged + 1 : 0;
        if (engineCopies(allChanged) && !copies) {
            copies = true;
            ua.zentix.base.Base.LOG.info("Outdoor air: the light engine hands out a new layer on every read; changed sections wait for the rotation");
        }
        int n = plan(KEYS, STORED, ex >> 4, ey >> 4, ez >> 4, refreshAt, DUE);
        // the nearest come first; what is left keeps the light it has for some frames more
        long began = System.nanoTime();
        for (int k = 0; k < n && (k == 0 || System.nanoTime() - began < TIME); k++) {
            long key = KEYS[DUE[k]];
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key), slot = slot(sx, sy, sz);
            if (STORED[slot] == key) refreshAt = (DUE[k] + 1) % SECTIONS;
            load(level, sky, block, sx, sy, sz, slot, false);
            STORED[slot] = key;
        }
        // sections still waiting hold another place's light (the window moved) or nothing yet: outdoor air until read
        air = false;
        for (int k = 0; k < SECTIONS; k++) {
            long key = KEYS[k];
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key), slot = slot(sx, sy, sz);
            if (STORED[slot] == key || STORED[slot] == ~key) continue;
            load(level, sky, block, sx, sy, sz, slot, true);
            STORED[slot] = ~key;
        }
        // light carried by entities (LambDynamicLights) over the light engine's, after the sections it overlays were refreshed
        MovingLight.overlay(level, ex, ey, ez);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        return ready = true;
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
        org.lwjgl.opengl.ARBClearTexture.glClearTexImage(texture, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, air);
        for (int k = 0; k < mirror.length; k += TEXEL) {
            mirror[k] = mirror[k + 2] = (byte) 255;
            mirror[k + 1] = mirror[k + 3] = 0;
        }
        Arrays.fill(SKY_SEEN, null);
        Arrays.fill(LAMPS_SEEN, null);
        Arrays.fill(LIT, 0);
        lit = 0;
        for (long key : KEYS) STORED[slot(SectionPos.x(key), SectionPos.y(key), SectionPos.z(key))] = ~key;
        ByteBuffer shut = section.clear().putInt(0).flip();
        for (long key : KEYS) {
            int sx = SectionPos.x(key), sy = SectionPos.y(key), sz = SectionPos.z(key);
            if (!under(level, sx, sy, sz)) continue;
            int tx = Math.floorMod(sx, SX) * 16, ty = Math.floorMod(sy, SY) * 16, tz = Math.floorMod(sz, SX) * 16;
            org.lwjgl.opengl.ARBClearTexture.glClearTexSubImage(texture, 0, tx, ty, tz, 16, 16, 16, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, shut);
            for (int z = 0; z < 16; z++) for (int y = 0; y < 16; y++) {
                int from = TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx);
                Arrays.fill(mirror, from, from + TEXEL * 16, (byte) 0);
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
        boolean again = READ[slot] && SKY_SEEN[slot] != null && (STORED[slot] == key || STORED[slot] == ~key);
        READ[slot] = !placeholder && level.getChunkSource().getChunkNow(sx, sz) != null;
        if (!again) BURIED[slot] = 0;
        SKY_SEEN[slot] = null;
        LAMPS_SEEN[slot] = null;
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
            BURIED[slot] = fill(level, sky, block, sx, sy, sz, again, BURIED[slot]);
            SectionPos at = SectionPos.of(sx, sy, sz);
            SKY_SEEN[slot] = sky.getDataLayerData(at);
            LAMPS_SEEN[slot] = block.getDataLayerData(at);
        }
        int tx = Math.floorMod(sx, SX) * 16, ty = Math.floorMod(sy, SY) * 16, tz = Math.floorMod(sz, SX) * 16;
        int lamps = 0;
        for (int z = 0; z < 16; z++) {
            for (int y = 0; y < 16; y++) {
                int from = TEXEL * ((z * 16 + y) * 16);
                System.arraycopy(VOXELS, from, mirror, TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx), TEXEL * 16);
                if (!placeholder) for (int b = 1; b < TEXEL * 16; b += TEXEL) if (VOXELS[from + b] != 0) lamps++;
            }
        }
        lit += lamps - LIT[slot];
        LIT[slot] = lamps;
        section.clear();
        section.put(VOXELS).flip();
        send(tx, ty, tz, 16, 16, 16, section);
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
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                // sections without their own data take skylight from the column above (SkyLightSectionStorage): same at every column height
                int column = data == null ? sky.getLightValue(pos.set(sx * 16 + x, sy * 16, sz * 16 + z)) : evenSky;
                // the smoke's and dust's surface in this column (leaves and air pass): open above it
                int surface = ua.zentix.base.api.DustTop.top(chunk, sx * 16 + x, sz * 16 + z) - sy * 16;
                int top = chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) - sy * 16;
                for (int y = 0, k = TEXEL * (z * 256 + x), cell = z << 4 | x; y < 16; y++, k += TEXEL * 16, cell += 256) {
                    int s = skies == null ? column : nibble(skies, cell);
                    v[k] = (byte) (s * 17);
                    v[k + 1] = (byte) ((glows == null ? evenLamp : nibble(glows, cell)) * 17);
                    v[k + 2] = (byte) dustOpen(y > surface, s);
                    int had = 0;
                    if (s == 0 && again) {
                        int m = TEXEL * (((tz + z) * SIZE_Y + ty + y) * SIZE_XZ + tx + x);
                        int light = mirror[m] & 0xFF;
                        had = had(light, mirror[m + 3] & 0xFF, kept);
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
        return mirror[TEXEL * ((tz * SIZE_Y + ty) * SIZE_XZ + tx) + channel] & 0xFF;
    }

    /** Texture voxel of world block coordinate {@code c} along an axis of {@code size} (the window wraps modulo the size). */
    static int slot(int c, int size) {
        return Math.floorMod(c, size);
    }

    /** Whether world block (x, y, z) is inside this frame's window. */
    static boolean inside(int x, int y, int z) {
        return x >= x0 && x < x0 + SIZE_XZ && y >= y0 && y < y0 + SIZE_Y && z >= z0 && z < z0 + SIZE_XZ;
    }

    /** Whether this frame's window holds block light: from the light engine or carried by entities ({@link MovingLight}). */
    public static boolean lamps() {
        return ready && (lit > 0 || MovingLight.lit());
    }

    /**
     * Debug line part: the window's block light (voxels lit by the light engine, level at the eye block from it and as uploaded
     * with moving light), and {@link MovingLight}.
     */
    public static String describe() {
        if (!ready) return "lamps: no window";
        int ex = (int) Math.floor(eye.x), ey = (int) Math.floor(eye.y), ez = (int) Math.floor(eye.z);
        boolean in = inside(ex, ey, ez);
        int block = in ? stored(slot(ex, SIZE_XZ), slot(ey, SIZE_Y), slot(ez, SIZE_XZ), 1) / 17 : 0;
        int sky = in ? stored(slot(ex, SIZE_XZ), slot(ey, SIZE_Y), slot(ez, SIZE_XZ), 0) / 17 : 15;
        // the shader's numbers at the eye block (pall.glsl: pallLampLight, pallKeepLamps), from the same lightmap on the CPU:
        // block light's linear luminance and the share of a lit surface's light kept under a full pall shadow
        com.mojang.blaze3d.platform.NativeImage lm = net.minecraft.client.Minecraft.getInstance().gameRenderer.lightTexture().lightPixels;
        double dark = luminance(lm, 0, 0), fromBlocks = luminance(lm, block, 0) - dark, both = luminance(lm, block, sky) - dark;
        double kept = both > 1e-5 ? Math.min(Math.max(fromBlocks, 0) / both, 1) : 0;
        return String.format(java.util.Locale.ROOT,
                "lamps: %s, lit voxels %d, at eye block light %d (light engine %d) sky %d: lamp light %.3f, kept under full shadow %.2f; %s",
                lamps() ? "on" : "off", lit, block, blockAt(ex, ey, ez), sky, fromBlocks, kept, MovingLight.describe());
    }

    /** Linear luminance (pall units) of lightmap texel (block, sky) as Minecraft lights a white block with it. */
    private static double luminance(com.mojang.blaze3d.platform.NativeImage lm, int block, int sky) {
        int c = lm.getPixelRGBA(block, sky);
        return 0.2126 * Math.pow((c & 0xFF) / 255.0, 2.2) + 0.7152 * Math.pow((c >> 8 & 0xFF) / 255.0, 2.2)
                + 0.0722 * Math.pow((c >> 16 & 0xFF) / 255.0, 2.2);
    }

    /** Debug: block light / 15 the light engine put at eye block (x, y, z), −1 outside the window. */
    static int blockAt(int x, int y, int z) {
        if (!ready || !inside(x, y, z)) return -1;
        return stored(slot(x, SIZE_XZ), slot(y, SIZE_Y), slot(z, SIZE_XZ), 1) / 17;
    }

    public static int texture() {
        return texture;
    }

    /** This frame's window: its low corner in the world in {@code low}, the eye it stands round in the answer; null: none, all air is outdoors. */
    public static @Nullable Vec3 window(int[] low) {
        low[0] = x0; low[1] = y0; low[2] = z0;
        return ready && texture >= 0 ? eye : null;
    }

    /** The window's texture as programs are compiled for, before a world can fill it. */
    public static int warm() {
        ensure();
        return texture;
    }

    private static boolean ensure() {
        if (texture >= 0) return true;
        section = MemoryUtil.memAlloc(TEXEL * 4096);
        mirror = new byte[TEXEL * SIZE_XZ * SIZE_Y * SIZE_XZ];
        Arrays.fill(STORED, Long.MIN_VALUE);
        Arrays.fill(LIT, 0);
        lit = 0;
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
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

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private final MovingLight.Box moving = new MovingLight.Box();
        private int texture = -1;
        private ByteBuffer section;
        private byte[] mirror;
        private int[] LIT = new int[SX * SY * SX];
        private int lit;
        private long[] STORED = new long[SX * SY * SX];
        private boolean[] READ = new boolean[SX * SY * SX];
        private long[] BURIED = new long[SX * SY * SX];
        private Object[] SKY_SEEN = new Object[SX * SY * SX], LAMPS_SEEN = new Object[SX * SY * SX];
        private int refreshAt;
        private int x0;
        private int y0;
        private int z0;
        private boolean ready;
        private long brought = -1;
        private Vec3 eye = Vec3.ZERO;
        private WeakReference<ClientLevel> world = new WeakReference<>(null);

        public void close() {
            if (texture > 0) GlStateManager._deleteTexture(texture); org.lwjgl.system.MemoryUtil.memFree(section);
        }

        public void swap() {
            moving.swap();
            int oldtexture = OpenAir.texture;
            OpenAir.texture = texture;
            texture = oldtexture;
            ByteBuffer oldsection = OpenAir.section;
            OpenAir.section = section;
            section = oldsection;
            byte[] oldmirror = OpenAir.mirror;
            OpenAir.mirror = mirror;
            mirror = oldmirror;
            int[] oldLIT = OpenAir.LIT;
            OpenAir.LIT = LIT;
            LIT = oldLIT;
            int oldlit = OpenAir.lit;
            OpenAir.lit = lit;
            lit = oldlit;
            long[] oldSTORED = OpenAir.STORED;
            OpenAir.STORED = STORED;
            STORED = oldSTORED;
            boolean[] oldRead = OpenAir.READ;
            OpenAir.READ = READ;
            READ = oldRead;
            long[] oldBuried = OpenAir.BURIED;
            OpenAir.BURIED = BURIED;
            BURIED = oldBuried;
            Object[] oldSky = OpenAir.SKY_SEEN;
            OpenAir.SKY_SEEN = SKY_SEEN;
            SKY_SEEN = oldSky;
            Object[] oldLamps = OpenAir.LAMPS_SEEN;
            OpenAir.LAMPS_SEEN = LAMPS_SEEN;
            LAMPS_SEEN = oldLamps;
            int oldrefreshAt = OpenAir.refreshAt;
            OpenAir.refreshAt = refreshAt;
            refreshAt = oldrefreshAt;
            long oldbrought = OpenAir.brought;
            OpenAir.brought = brought;
            brought = oldbrought;
            int oldx0 = OpenAir.x0;
            OpenAir.x0 = x0;
            x0 = oldx0;
            int oldy0 = OpenAir.y0;
            OpenAir.y0 = y0;
            y0 = oldy0;
            int oldz0 = OpenAir.z0;
            OpenAir.z0 = z0;
            z0 = oldz0;
            boolean oldready = OpenAir.ready;
            OpenAir.ready = ready;
            ready = oldready;
            Vec3 oldeye = OpenAir.eye;
            OpenAir.eye = eye;
            eye = oldeye;
            WeakReference<ClientLevel> oldworld = OpenAir.world;
            OpenAir.world = world;
            world = oldworld;
        }
    }
}
