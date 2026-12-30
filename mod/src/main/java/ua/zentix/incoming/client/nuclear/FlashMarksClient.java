package ua.zentix.incoming.client.nuclear;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.SectionMarks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashChar;
import ua.zentix.incoming.nuclear.flash.FlashMarks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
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

    /** A chunk's marks, what they touch by section ({@link #round}), and by section their print ({@link #prints}). */
    record Held(FlashMarks marks, int[] round, long[] prints) {
        static Held of(FlashMarks marks) {
            return new Held(marks, FlashMarksClient.round(marks), FlashMarksClient.prints(marks));
        }
    }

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
        return new Received(p.chunk(), Held.of(p.marks()));
    }

    public record Received(long chunk, Held now) implements Runnable {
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
            // the ruins bring the marks of a whole chunk again, for the few that went with a wall: only where they are others is there another picture
            int[] before = old == null ? NONE : old.round, after = now.round;
            if (old != null && shown == was) {
                before = differing(before, old.prints, now.prints);
                after = differing(after, old.prints, now.prints);
            }
            rebuilt(ChunkPos.getX(chunk), ChunkPos.getZ(chunk), before, after, to);
        }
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

    @Nullable
    private static Index index(long chunk, long now) {
        FlashMarks ahead = foreseen == null || !Minecraft.getInstance().isSameThread() ? null : foreseen.at(chunk);
        if (ahead != null) return ahead.isEmpty() ? null : FORESEEN.computeIfAbsent(ahead, k -> {
            Index of = index(k, now);
            // no hold on its key
            return new Index(FlashMarks.EMPTY, of.shown, of.levels, of.sections);
        });
        FlashMarks m = of(chunk);
        if (m == null) return null;
        int shown = shown(m, now);
        Index cached = INDEX.get(chunk);
        if (cached != null && cached.marks == m && cached.shown == shown) return cached;
        Index built = index(m, now);
        INDEX.put(chunk, built);
        return built;
    }

    private static Index index(FlashMarks m, long now) {
        Int2IntOpenHashMap levels = new Int2IntOpenHashMap();
        Int2ObjectOpenHashMap<List<Slice>> sections = new Int2ObjectOpenHashMap<>();
        for (FlashMarks.Layer l : m.layers()) {
            if (l.time() > now + CLOCK_SLACK) continue;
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
        return new Index(m, shown(m, now), levels, sections);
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

    /** The same for a chunk without marks that gets these. */
    public static void rebuilt(int cx, int cz, FlashMarks marks, Sections to) {
        rebuilt(cx, cz, NONE, round(marks), to);
    }

    /** Sections a mark can lie in ({@link FlashChar#key}), and the lowest of them. */
    static final int SECTIONS = 256, LOWEST = -128;
    private static final int[] NONE = {};

    /** Of a table by section ({@link #round}), the sections whose marks are others. */
    static int[] differing(int[] round, long[] was, long[] is) {
        int[] out = round.clone();
        for (int i = 0; i < out.length; i++) if (was[i] == is[i]) out[i] = 0;
        return out;
    }

    /** Of the sections from {@code lowest} on, those that have others after than before. */
    public static void differing(FlashMarks before, FlashMarks after, int lowest, boolean[] out) {
        long[] was = prints(before), is = prints(after);
        for (int i = 0; i < out.length; i++) out[i] |= was[lowest - LOWEST + i] != is[lowest - LOWEST + i];
    }

    /** By section from {@link #LOWEST} on, a number its marks give: the same for the same marks, in any order and of any detonation. Any thread. */
    static long[] prints(FlashMarks m) {
        long[] out = new long[SECTIONS];
        for (FlashMarks.Layer l : m.layers()) {
            for (int c : l.chars()) out[c >> 12 & SECTIONS - 1] += HashCommon.mix((long) c);
            for (int k = 0; k < l.shadows().length; k++) {
                long mask = 1;
                for (int i = 0; i < FlashMarks.MASK_LONGS; i++) mask = HashCommon.mix(mask ^ l.masks()[k * FlashMarks.MASK_LONGS + i]);
                out[l.shadows()[k] >> 12 & SECTIONS - 1] += HashCommon.mix(l.shadows()[k] ^ mask);
            }
        }
        return out;
    }

    /** The marks a strike in flight will leave, for a picture made ahead: read in the place of the chunk's own while it is being started; null: its own. Render thread. */
    public interface Foreseen {
        @Nullable
        FlashMarks at(long chunk);
    }

    @Nullable
    private static Foreseen foreseen;
    /** Their marks by section, as long as somebody holds them. Render thread. */
    private static final Map<FlashMarks, Index> FORESEEN = new WeakHashMap<>();

    /** What {@code picture} reads of marks is what will be. */
    public static void with(Foreseen marks, Runnable picture) {
        foreseen = marks;
        try {
            picture.run();
        } finally {
            foreseen = null;
        }
    }

    /** The marks of the chunk are these from now on, and the server has still to say so; {@code to}: gets the sections where they are others. */
    public static void set(long chunk, FlashMarks marks, Sections to) {
        new Received(chunk, Held.of(marks)).run(to);
    }

    /** The same marks, whatever detonation they are said to be of. */
    public static boolean alike(FlashMarks a, FlashMarks b) {
        return a == b || Arrays.equals(prints(a), prints(b));
    }

    /** By section from {@link #LOWEST} on, the sections within one block of its marks ({@link SectionMarks#bit}). Any thread. */
    public static int[] round(FlashMarks m) {
        int[] out = new int[SECTIONS];
        for (FlashMarks.Layer l : m.layers()) {
            round(l.chars(), out);
            round(l.shadows(), out);
        }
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
    }

    /** Client world changed (dimension, logout). */
    public static void onLevelUnload(LevelEvent.Unload e) {
        if (e.getLevel().isClientSide()) reset();
    }

    public static void reset() {
        CHUNKS.clear();
        SHOWN.clear();
        INDEX.clear();
    }
}
