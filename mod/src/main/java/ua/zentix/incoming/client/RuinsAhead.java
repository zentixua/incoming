package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.S2C;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * The second version of the world round the player: chunks as the wave of a missile still in flight will leave them
 * ({@code nuclear/world/AheadChunks}). The game's own section builder makes their sections one after another during the flight, from the
 * ruined blocks and their light, and the finished sections wait ({@link Builder}). When the wave comes and the real chunk with the same blocks
 * arrives, its sections are asked for as always, and the builder finds them done. A chunk that arrives different is built as it always was.
 * <p>
 * What the real chunk still changes in such a section afterwards (light near its edge, colours of the ground) is drawn {@link #SETTLE} later
 * and a few sections a frame. Render thread, but for {@link #accept}.
 */
public final class RuinsAhead {
    /** Off: the ruins are built when they come. */
    private static final boolean ON = !Boolean.getBoolean("incoming.ahead.off");
    /** After this what else changed in a section shown from the store is drawn, ns. */
    private static final long SETTLE = 4_000_000_000L;
    /** Such sections drawn a frame. */
    private static final int SETTLED_A_FRAME = 2;
    /** A chunk is built once its neighbours are here too, or after this, ns. */
    private static final long LONELY = 6_000_000_000L;
    /** So long after its strike's burst a chunk is kept, ns: the wave has passed all a player holds. */
    private static final long AFTER_BURST = 30_000_000_000L;

    /** Builds sections of the second version; the renderer in use implements it ({@code mixin/sodium}). */
    public interface Builder {
        /** Start section {@code x, y, z}; false: it cannot be built now, ask again. */
        boolean incoming$ahead(int x, int y, int z);

        /** Whether another may be started. */
        boolean incoming$room();

        /** Whether a finished section waits here. */
        boolean incoming$holds(long section);

        /** The section will not be shown. */
        void incoming$forget(long section);

        void incoming$drop();
    }

    /** One chunk of the second version; {@code sections} from the lowest of the world. */
    public static final class Twin {
        public final LevelChunk chunk;
        public final LodSections.Section[] sections;
        private final int strike;
        private final long since = System.nanoTime();
        /** When it is dropped; 0: its missile is still in flight. */
        private long ends;
        private boolean planned;
        /** Section by section: the world's own blocks are these now. */
        final boolean[] real;

        private Twin(int strike, LevelChunk chunk, LodSections.Section[] sections) {
            this.strike = strike;
            this.chunk = chunk;
            this.sections = sections;
            this.real = new boolean[sections.length];
        }
    }

    private record Got(int strike, int x, int z, List<LodSections.Section> sections) {}

    private static final ConcurrentLinkedQueue<Got> GOT = new ConcurrentLinkedQueue<>();
    private static final Long2ObjectOpenHashMap<Twin> TWINS = new Long2ObjectOpenHashMap<>();
    private static final LongArrayList WAITING = new LongArrayList(), TODO = new LongArrayList();
    /** Sections drawn later: when, in the order they were put off. */
    private static final Long2LongLinkedOpenHashMap LATER = new Long2LongLinkedOpenHashMap();
    /** Sections shown from the store. */
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet SHOWN = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    /** Of the put off, those something still changed. */
    private static final it.unimi.dsi.fastutil.longs.LongOpenHashSet MARKED = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
    @Nullable
    private static ClientLevel world;
    @Nullable
    private static Builder builder;
    private static long settling, matched, differed, differing, putOff, lastReport;
    private static int next;

    private RuinsAhead() {}

    /** The renderer whose sections are built ahead; a new one starts from nothing. */
    public static void builder(Builder b) {
        // it draws every section anew by itself
        MARKED.clear();
        clear("new renderer");
        builder = b;
    }

    /** Network thread. */
    static void accept(S2C.RuinAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (!ON || builder == null || level == null || Replay.active() || !level.dimension().location().equals(p.dimension())) return;
        GOT.add(new Got(p.strike(), p.x(), p.z(), LodSections.read(p.sections(), level.registryAccess().registryOrThrow(Registries.BIOME))));
    }

    public static void clear(String why) {
        if (!TWINS.isEmpty()) report(why);
        // a redraw put off for a shown section is still owed to the world it was put off in
        if (world != null && world == Minecraft.getInstance().level) {
            for (long s : MARKED) Minecraft.getInstance().levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
        GOT.clear();
        TWINS.clear();
        WAITING.clear();
        TODO.clear();
        LATER.clear();
        SHOWN.clear();
        MARKED.clear();
        next = 0;
        if (builder != null) builder.incoming$drop();
        matched = differed = differing = putOff = 0;
    }

    /** These strikes will not come. */
    static void cancelled(List<Integer> strikes) {
        GOT.removeIf(g -> strikes.contains(g.strike));
        drop(t -> strikes.contains(t.strike));
    }

    /** The strike burst: what its wave has not brought soon is of no more use. */
    static void burst(int strike) {
        long ends = System.nanoTime() + AFTER_BURST;
        for (Twin t : TWINS.values()) if (t.strike == strike && t.ends == 0) t.ends = ends;
    }

    private static void drop(java.util.function.Predicate<Twin> which) {
        for (var all = TWINS.long2ObjectEntrySet().fastIterator(); all.hasNext(); ) {
            var e = all.next();
            Twin t = e.getValue();
            if (!which.test(t)) continue;
            ChunkPos at = t.chunk.getPos();
            for (int i = 0; builder != null && i < t.sections.length; i++) builder.incoming$forget(SectionPos.asLong(at.x, t.chunk.getMinSection() + i, at.z));
            all.remove();
        }
    }

    @Nullable
    public static Twin twin(int x, int z) {
        return TWINS.isEmpty() ? null : TWINS.get(ChunkPos.asLong(x, z));
    }

    /** Once a frame, before the renderer asks for its sections. */
    public static void frame() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            clear("new world");
            world = level;
        }
        if (level == null || builder == null) return;
        long now = System.nanoTime();
        for (Got g; (g = GOT.poll()) != null; ) put(level, g);
        for (int i = 0; i < SETTLED_A_FRAME && !LATER.isEmpty() && LATER.get(LATER.firstLongKey()) <= now; i++) {
            long s = LATER.firstLongKey();
            LATER.removeFirstLong();
            SHOWN.remove(s);
            if (!MARKED.remove(s)) {
                i--;
                continue;
            }
            Minecraft.getInstance().levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
        if (TWINS.isEmpty()) return;
        // one chunk a frame is compared with the world as it stands
        for (int i = 0; i < Math.min(4, WAITING.size()); i++) {
            next = next + 1 < WAITING.size() ? next + 1 : 0;
            long key = WAITING.getLong(next);
            Twin t = TWINS.get(key);
            if (t != null && !ripe(key, t, now)) continue;
            WAITING.removeLong(next);
            if (t != null) plan(level, t);
            break;
        }
        while (!TODO.isEmpty() && builder.incoming$room() && System.nanoTime() - now < 1_000_000) {
            long s = TODO.removeLong(TODO.size() - 1);
            if (twin(SectionPos.x(s), SectionPos.z(s)) != null) builder.incoming$ahead(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
        if (now - lastReport > 5_000_000_000L) {
            lastReport = now;
            report("so far");
            drop(t -> t.ends != 0 && now - t.ends > 0);
        }
    }

    private static void report(String why) {
        Incoming.LOG.info("Ruins ahead ({}): chunks {}, waiting {}, sections to build {}, {}; came as foreseen {}, different {} ({} blocks), put off {}, left {}",
                why, TWINS.size(), WAITING.size(), TODO.size(), builder, matched, differed, differing, putOff, LATER.size());
        if (differed > 0) Incoming.LOG.info("Ruins ahead, came different:{}", differences());
    }

    private static void put(ClientLevel level, Got g) {
        LodSections.Section[] all = new LodSections.Section[level.getSectionsCount()];
        LevelChunkSection[] blocks = new LevelChunkSection[all.length];
        for (LodSections.Section s : g.sections) {
            int i = s.y() - level.getMinSection();
            if (i < 0 || i >= all.length) continue;
            all[i] = s;
            blocks[i] = s.blocks();
        }
        LevelChunk chunk = new LevelChunk(level, new ChunkPos(g.x, g.z), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, blocks, null, null);
        long key = ChunkPos.asLong(g.x, g.z);
        TWINS.put(key, new Twin(g.strike, chunk, all));
        WAITING.add(key);
    }

    private static boolean ripe(long key, Twin t, long now) {
        if (now - t.since > LONELY) return true;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (!TWINS.containsKey(ChunkPos.asLong(ChunkPos.getX(key) + dx, ChunkPos.getZ(key) + dz))) return false;
        return true;
    }

    /** The sections the ruins change, with those of this chunk that a neighbour's ruins reach. */
    private static void plan(ClientLevel level, Twin t) {
        t.planned = true;
        ChunkPos at = t.chunk.getPos();
        int[] masks = new int[t.sections.length];
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            LevelChunk live = level.getChunkSource().getChunk(at.x + dx, at.z + dz, false);
            if (n == null || live == null) continue;
            for (int i = 0; i < masks.length; i++) {
                int changed = blocks(live.getSection(i), n.chunk.getSection(i));
                if (changed == 0) continue;
                for (int dy = -1; dy <= 1; dy++) if (i + dy >= 0 && i + dy < masks.length && (changed & SectionMarks.bit(-dx, dy, -dz)) != 0) masks[i + dy] = 1;
            }
        }
        for (int i = 0; i < masks.length; i++) if (masks[i] != 0) TODO.add(SectionPos.asLong(at.x, level.getMinSection() + i, at.z));
    }

    private static int blocks(LevelChunkSection was, LevelChunkSection now) {
        if (was.hasOnlyAir() && now.hasOnlyAir()) return 0;
        return SectionMarks.blocks(was.getStates(), now.getStates());
    }

    /** The real chunk came from the server: its sections whose blocks are as foreseen may be shown from the store. */
    public static void arrived(LevelChunk chunk) {
        Twin t = twin(chunk.getPos().x, chunk.getPos().z);
        if (t == null || !t.planned) return;
        int min = chunk.getMinSection(), same = 0, ruined = 0, cells = 0;
        for (int i = 0; i < t.real.length; i++) {
            int n = differing(chunk.getSection(i), t.chunk.getSection(i));
            t.real[i] = n == 0;
            if (n > 0 && t.ends != 0) builder.incoming$forget(SectionPos.asLong(chunk.getPos().x, min + i, chunk.getPos().z));
            if (!builder.incoming$holds(SectionPos.asLong(chunk.getPos().x, min + i, chunk.getPos().z))) continue;
            ruined++;
            if (n == 0) same++;
            cells += n;
        }
        matched += same;
        differed += ruined - same;
        differing += cells;
        for (int i = 0; i < t.real.length; i++) {
            long s = SectionPos.asLong(chunk.getPos().x, min + i, chunk.getPos().z);
            if (t.real[i] && builder.incoming$holds(s)) Minecraft.getInstance().levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
    }

    private static int differing(LevelChunkSection a, LevelChunkSection b) {
        if (a.hasOnlyAir() && b.hasOnlyAir() || SectionMarks.blocks(a.getStates(), b.getStates()) == 0) return 0;
        int n = 0;
        for (int i = 0; i < 4096; i++) {
            BlockState x = a.getBlockState(i & 15, i >> 8, i >> 4 & 15), y = b.getBlockState(i & 15, i >> 8, i >> 4 & 15);
            if (x != y && !(x.isAir() && y.isAir())) {
                n++;
                if (DIFFER.size() < 200) DIFFER.addTo(y + " foreseen, came " + x, 1);
            }
        }
        return n;
    }

    /** What came different, for the log of the trial. */
    private static final it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<String> DIFFER = new it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap<>();

    public static String differences() {
        StringBuilder out = new StringBuilder();
        DIFFER.object2IntEntrySet().stream().sorted((a, b) -> b.getIntValue() - a.getIntValue()).limit(25).forEach(e -> out.append("\n  ").append(e.getIntValue()).append(' ').append(e.getKey()));
        return out.toString();
    }

    /** Whether the finished section may take the place of the one drawn now: the ruins came, and the world's own blocks are still the same (more may have fallen since). */
    public static boolean due(int x, int y, int z) {
        Twin t = twin(x, z);
        int i = world == null ? -1 : y - world.getMinSection();
        if (t == null || i < 0 || i >= t.real.length || !t.real[i]) return false;
        LevelChunk live = world.getChunkSource().getChunk(x, z, false);
        return live != null && differing(live.getSection(i), t.chunk.getSection(i)) == 0;
    }

    /** A finished section was shown. */
    public static void shown(long section) {
        SHOWN.add(section);
        LATER.putAndMoveToLast(section, System.nanoTime() + SETTLE);
    }

    /** Whether a mark that came with a chunk waits: the section was just shown from the store, or it will be when its own chunk comes. */
    public static boolean later(int x, int y, int z) {
        if (TWINS.isEmpty()) return false;
        long s = SectionPos.asLong(x, y, z);
        if (builder != null && builder.incoming$holds(s)) {
            if (due(x, y, z)) return false;
            // its own chunk is still to come; if it never does, the mark is not lost
            LATER.putIfAbsent(s, System.nanoTime() + SETTLE);
            MARKED.add(s);
            putOff++;
            return true;
        }
        if (!SHOWN.contains(s)) return false;
        MARKED.add(s);
        putOff++;
        return true;
    }
}
