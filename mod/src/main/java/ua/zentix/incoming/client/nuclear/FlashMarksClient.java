package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.RuinsAhead;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client flash marks: per chunk, what the server sent ({@link S2C.NukeFlashMarks}), while the chunk is on the client.
 * A detonation layer becomes visible when the world clock reaches the flash: a Flashback replay sought to just before detonation shows
 * clean walls (seek chunks arrive without ruins, while the client remembers the marks). Changes to visibility or marks rebuild
 * the chunk sections ({@code setSectionDirty}); {@link FlashMarksMesh} draws the faces.
 * <p>
 * Section-building threads also read these (Sodium may call the section event off the client thread): the map is thread-safe,
 * the marks are immutable.
 */
public final class FlashMarksClient {
    /** Clock tolerance: the client receives the time once per second, and its clock jumps back when the server catches up. */
    private static final int CLOCK_SLACK = 20;

    /** A chunk's marks, and what they touch by section ({@link #round}). */
    record Held(FlashMarks marks, int[] round) {}

    private static final Map<Long, Held> CHUNKS = new ConcurrentHashMap<>();
    /** How many chunk layers are visible now (client thread): a change rebuilds its sections. */
    private static final Long2IntOpenHashMap SHOWN = new Long2IntOpenHashMap();

    private FlashMarksClient() {}

    /**
     * Server packet: all marks for the chunk. Any thread: a flash marks a whole city within a few ticks, hundreds of marks a chunk, so what can be known of them is found where the packet is read.
     *
     * @return what is left for the client thread
     */
    public static Received receive(S2C.NukeFlashMarks p) {
        Held before = CHUNKS.get(p.chunk());
        return new Received(p.chunk(), new Held(p.marks(), round(p.marks())), before, before == null ? NONE : apart(before.marks, p.marks()));
    }

    /** @param before the chunk's marks as it was read, null: none; {@code apart}: what only one of the two has */
    public record Received(long chunk, Held now, @Nullable Held before, int[] apart) implements Runnable {
        @Override
        public void run() {
            Minecraft mc = Minecraft.getInstance();
            run(mc.levelRenderer == null ? (x, y, z) -> {} : mc.levelRenderer::setSectionDirty);
        }

        /** {@code to}: gets the sections to be drawn anew. */
        public void run(Sections to) {
            Held old = now.marks.isEmpty() ? CHUNKS.remove(chunk) : CHUNKS.put(chunk, now);
            INDEX.remove(chunk);
            int shown = shown(now.marks, FlashMarksClient.now()), was = SHOWN.put(chunk, shown);
            drawn(old, shown == was, to);
        }

        /** The ruins bring all marks of a chunk once more, for the few that went with a wall: a section whose marks stay looks as it did. */
        void drawn(@Nullable Held old, boolean sameLayers, Sections to) {
            int x = ChunkPos.getX(chunk), z = ChunkPos.getZ(chunk);
            if (old != null && old == before && sameLayers) rebuilt(x, z, NONE, apart, to);
            else rebuilt(x, z, old == null ? NONE : old.round, now.round, to);
        }
    }

    /** No flash is to come. */
    public static void forgetAhead() {
        AHEAD.clear();
    }

    /** Marks of one visible layer in one section: char, silhouettes and their masks ({@link FlashMarks.Layer}). */
    record Slice(int[] chars, int[] shadows, long[] masks) {}

    /** Marks of visible chunk layers in section {@code sy} (world section index), in layer order; null — none. */
    @Nullable
    static List<Slice> section(long chunk, int sy, long now) {
        Index i = index(chunk, now);
        return i == null ? null : i.sections.get(sy);
    }

    /** Face grades of visible chunk layers ({@link FlashChar#key} → highest grade); null — no marks. */
    @Nullable
    static Int2IntOpenHashMap levels(long chunk, long now) {
        Index i = index(chunk, now);
        return i == null ? null : i.levels;
    }

    /**
     * Visible chunk layers parsed for the mesh once for these marks and this visible-layer count: face grades and marks by
     * section (rebuilding a section does not scan every mark in the chunk). Read-only.
     */
    private record Index(FlashMarks marks, int shown, Int2IntOpenHashMap levels, Int2ObjectOpenHashMap<List<Slice>> sections) {}

    private static final Map<Long, Index> INDEX = new ConcurrentHashMap<>();
    /** The same of marks still to come. Render thread. */
    private static final Long2ObjectOpenHashMap<Index> AHEAD = new Long2ObjectOpenHashMap<>();

    @Nullable
    private static Index index(long chunk, long now) {
        // a section built before the flash is marked as it will be; started here only, while other threads build the world's own
        FlashMarks ahead = RenderSystem.isOnRenderThread() ? RuinsAhead.marksAhead(chunk) : null;
        if (ahead != null) {
            Index had = AHEAD.get(chunk);
            if (had == null || had.marks != ahead) AHEAD.put(chunk, had = parsed(ahead, ahead.layers().size(), Long.MAX_VALUE));
            return had;
        }
        FlashMarks m = of(chunk);
        if (m == null) return null;
        int shown = shown(m, now);
        Index cached = INDEX.get(chunk);
        if (cached != null && cached.marks == m && cached.shown == shown) return cached;
        Index built = parsed(m, shown, now + CLOCK_SLACK);
        INDEX.put(chunk, built);
        return built;
    }

    private static Index parsed(FlashMarks m, int shown, long until) {
        Int2IntOpenHashMap levels = new Int2IntOpenHashMap();
        Int2ObjectOpenHashMap<List<Slice>> sections = new Int2ObjectOpenHashMap<>();
        for (FlashMarks.Layer l : m.layers()) {
            if (l.time() > until) continue;
            Int2ObjectOpenHashMap<IntArrayList> chars = new Int2ObjectOpenHashMap<>(), shadows = new Int2ObjectOpenHashMap<>();
            Int2ObjectOpenHashMap<LongArrayList> masks = new Int2ObjectOpenHashMap<>();
            for (int c : l.chars()) {
                levels.mergeInt(c & FlashChar.KEY_MASK, FlashChar.level(c), Math::max);
                chars.computeIfAbsent(FlashChar.y(c) >> 4, k -> new IntArrayList()).add(c);
            }
            for (int k = 0; k < l.shadows().length; k++) {
                int c = l.shadows()[k], sy = FlashChar.y(c) >> 4;
                levels.mergeInt(c & FlashChar.KEY_MASK, FlashChar.level(c), Math::max);
                shadows.computeIfAbsent(sy, y -> new IntArrayList()).add(c);
                LongArrayList ms = masks.computeIfAbsent(sy, y -> new LongArrayList());
                ms.addElements(ms.size(), l.masks(), k * FlashMarks.MASK_LONGS, FlashMarks.MASK_LONGS);
            }
            IntOpenHashSet ys = new IntOpenHashSet(chars.keySet());
            ys.addAll(shadows.keySet());
            for (int sy : ys) {
                IntArrayList c = chars.get(sy), sh = shadows.get(sy);
                LongArrayList ms = masks.get(sy);
                sections.computeIfAbsent(sy, y -> new ArrayList<>()).add(new Slice(c == null ? new int[0] : c.toIntArray(),
                        sh == null ? new int[0] : sh.toIntArray(), ms == null ? new long[0] : ms.toLongArray()));
            }
        }
        return new Index(m, shown, levels, sections);
    }

    /** Chunk marks as stored (checks, scenario). */
    @Nullable
    public static FlashMarks of(long chunk) {
        Held h = CHUNKS.get(chunk);
        return h == null ? null : h.marks;
    }

    /** What the chunk's marks touch, by section from {@code lowest} on ({@link SectionMarks#bit}). */
    public static int[] touched(long chunk, int lowest, int sections) {
        Held h = CHUNKS.get(chunk);
        return h == null ? new int[sections] : of(h.round, lowest, sections);
    }

    /** Of a table of all sections ({@link #round}) those a world has. */
    public static int[] of(int[] round, int lowest, int sections) {
        return Arrays.copyOfRange(round, lowest - LOWEST, lowest - LOWEST + sections);
    }

    /** Number of chunks with marks on the client. */
    public static int chunks() {
        return CHUNKS.size();
    }

    /** The clock reached a layer flash or moved backward (seek): rebuild the chunk sections. */
    public static void tick() {
        if (CHUNKS.isEmpty()) return;
        long now = now();
        for (Map.Entry<Long, Held> e : CHUNKS.entrySet()) {
            long chunk = e.getKey();
            int shown = shown(e.getValue().marks, now);
            if (SHOWN.getOrDefault(chunk, -1) == shown) continue;
            SHOWN.put(chunk, shown);
            dirty(chunk, e.getValue().round, NONE);
        }
    }

    private static int shown(FlashMarks m, long now) {
        int n = 0;
        for (FlashMarks.Layer l : m.layers()) if (l.time() <= now + CLOCK_SLACK) n++;
        return n;
    }

    private static long now() {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? Long.MIN_VALUE / 2 : level.getGameTime();
    }

    /**
     * Rebuild chunk sections containing marks, before or now, and sections across the edge in a marked neighbor: face corners at the edge
     * are smoothed against faces in the neighboring chunk ({@link FlashMarksMesh}).
     */
    private static void dirty(long chunk, int[] was, int[] is) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer != null) rebuilt(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), was, is, mc.levelRenderer::setSectionDirty);
    }

    public interface Sections {
        void at(int x, int y, int z);
    }

    /**
     * Sections to rebuild for a chunk's marks. A flash marks every chunk of a city at once: the sections of a tower between a mark on its roof and one in the street, rebuilt too, held every core
     * for seconds. Across an edge a mark shades corners in the next section up and down too, within its own chunk it does not.
     */
    static void rebuilt(int cx, int cz, int[] was, int[] is, Sections to) {
        for (int i = 0; i < SECTIONS; i++) {
            int round = (was.length == 0 ? 0 : was[i]) | (is.length == 0 ? 0 : is[i]);
            if (round == 0) continue;
            if ((round & SectionMarks.bit(0, 0, 0)) != 0) to.at(cx, LOWEST + i, cz);
            for (int side = 0; side < 4; side++) for (int dy = -1; dy <= 1; dy++) {
                int dx = side == 0 ? -1 : side == 1 ? 1 : 0, dz = side == 2 ? -1 : side == 3 ? 1 : 0;
                if ((round & SectionMarks.bit(dx, dy, dz)) != 0) to.at(cx + dx, LOWEST + i + dy, cz + dz);
            }
        }
    }

    /** Sections a mark can lie in ({@link FlashChar#key}), and the lowest of them. */
    static final int SECTIONS = 256, LOWEST = -128;
    private static final int[] NONE = {};

    /** By section from {@link #LOWEST} on, the sections within one block of its marks ({@link SectionMarks#bit}). Any thread. */
    public static int[] round(FlashMarks m) {
        int[] out = new int[SECTIONS];
        for (FlashMarks.Layer l : m.layers()) {
            round(l.chars(), out);
            round(l.shadows(), out);
        }
        return out;
    }

    /** As {@link #round} what only one of the two has. */
    public static int[] apart(FlashMarks a, FlashMarks b) {
        IntOpenHashSet one = all(a), other = all(b);
        int[] out = new int[SECTIONS];
        round(one.intStream().filter(c -> !other.contains(c)).toArray(), out);
        round(other.intStream().filter(c -> !one.contains(c)).toArray(), out);
        // silhouettes lie on few faces: drawn anew with whatever else is
        for (FlashMarks m : List.of(a, b)) for (FlashMarks.Layer l : m.layers()) round(l.shadows(), out);
        return out;
    }

    private static IntOpenHashSet all(FlashMarks m) {
        IntOpenHashSet out = new IntOpenHashSet();
        for (FlashMarks.Layer l : m.layers()) for (int c : l.chars()) out.add(c);
        return out;
    }

    /** A mark's lower twelve bits are its cell in the section as the game keeps them, the eight above its section. */
    private static void round(int[] marks, int[] out) {
        for (int c : marks) out[c >> 12 & SECTIONS - 1] |= SectionMarks.around(c & 0xFFF);
    }

    /**
     * A chunk left the client: remove its marks too (the server resends them when it returns). Keep them in Flashback replay: a snapshot
     * of a recording segment contains only the last marks packet; a sought replay would otherwise lose marks in all but one chunk.
     */
    public static void onChunkUnload(ChunkEvent.Unload e) {
        if (!e.getLevel().isClientSide() || ua.zentix.incoming.client.replay.Replay.active()) return;
        long key = e.getChunk().getPos().toLong();
        CHUNKS.remove(key);
        SHOWN.remove(key);
        INDEX.remove(key);
        AHEAD.remove(key);
    }

    /** Client world changed (dimension, logout). */
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) reset();
    }

    public static void reset() {
        CHUNKS.clear();
        SHOWN.clear();
        INDEX.clear();
        AHEAD.clear();
    }
}
