package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.world.ScarQueue;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * The second version of the world round the player: chunks as the wave of a strike will leave them ({@code nuclear/world/AheadChunks}).
 * The game's own section builder makes their sections one after another while the missile flies, or while the wave of a sudden burst is on
 * its way, from the ruined blocks and their light, and the finished sections wait ({@link Builder}). When the wave comes and the real chunk
 * with the same blocks arrives, its sections are asked for as always, and the builder finds them done. A section that arrives different is
 * built as it always was.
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
    /** Sections looked at for it a frame. */
    private static final int LOOKED_A_FRAME = 8;
    /** A chunk is built once its neighbours are here too, or after this, ns; sooner where the wave is near ({@link #ripe}). */
    private static final long LONELY = 6_000_000_000L;
    /** So long after its wave a chunk is kept, ns, and after the last chunk that came: a busy server brings the ruins late. */
    private static final long AFTER_WAVE = 30_000_000_000L;
    /** Of a frame, for choosing the sections and as much for starting them: ns at least, and one part in this many of the last frame. */
    private static final long A_FRAME = 1_000_000L, SHARE = 20;
    private static final long SWEEP = 5_000_000_000L;

    /** Builds sections of the second version; the renderer in use implements it ({@code mixin/sodium}). */
    public interface Builder {
        /** Start section {@code x, y, z}; nothing where nothing is drawn now. */
        void incoming$ahead(int x, int y, int z);

        /** Whether another may be started. */
        boolean incoming$room();

        /** Whether a finished section waits here. */
        boolean incoming$holds(long section);

        /** The section will not be shown. */
        void incoming$forget(long section);

        /** The world's section changed though it is not drawn anew now: what is built beside it must not take an old copy of it. */
        void incoming$stale(int x, int y, int z);

        void incoming$drop();
    }

    /** One chunk of the second version; {@code sections} from the lowest of the world. */
    public static final class Twin {
        public final LevelChunk chunk;
        public final LodSections.Section[] sections;
        private final int strike;
        private final long since = System.nanoTime();
        /** When its wave comes, ns; only {@code timed}, otherwise its missile is still in flight. */
        private long wave;
        private boolean timed, planned;
        /** The real chunk came: nothing more to build ahead here. */
        private boolean arrived;
        /** What the ruins change in each section ({@link SectionMarks#bit}); null: not compared yet. */
        private int @Nullable [] changed;
        /** Section by section: the chunk that came had these blocks. */
        private final boolean[] real;
        /** Section by section, how often what was built of it went out of date. */
        private final int[] version;

        private Twin(int strike, LevelChunk chunk, LodSections.Section[] sections) {
            this.strike = strike;
            this.chunk = chunk;
            this.sections = sections;
            this.real = new boolean[sections.length];
            this.version = new int[sections.length];
        }

        private void comes(long wave) {
            this.wave = wave;
            this.timed = true;
        }
    }

    /** What a section was built from. */
    public record Source(Twin twin, int index, int version) {
        /** Nothing newer has come for it. */
        public boolean current() {
            return twin.version[index] == version && TWINS.get(twin.chunk.getPos().toLong()) == twin;
        }
    }

    private record Got(S2C.RuinAhead packet, List<LodSections.Section> sections, long at) {}

    private static final ConcurrentLinkedQueue<Got> GOT = new ConcurrentLinkedQueue<>();
    private static final Long2ObjectOpenHashMap<Twin> TWINS = new Long2ObjectOpenHashMap<>();
    /** Chunks whose sections are to be chosen, and sections to build, the first come first. */
    private static final LongLinkedOpenHashSet WAITING = new LongLinkedOpenHashSet(), TODO = new LongLinkedOpenHashSet();
    /** Sections drawn later: when, in the order they were put off. */
    private static final Long2LongLinkedOpenHashMap LATER = new Long2LongLinkedOpenHashMap();
    /** Sections shown from the store. */
    private static final LongOpenHashSet SHOWN = new LongOpenHashSet();
    /** Of the put off, those something still changed. */
    private static final LongOpenHashSet MARKED = new LongOpenHashSet();
    @Nullable
    private static ClientLevel world;
    @Nullable
    private static Builder builder;
    /** The last burst: chunks sent before it may be read after it. */
    @Nullable
    private static Detonation burst;
    private static int burstStrike;
    /** Sections ready when their chunk came: with the blocks foreseen, and with others. */
    private static int matched, differed;
    private static long swept, last, frameTime, news;

    private RuinsAhead() {}

    /** Tell the server that chunks are of use here, and that none is held: on world entry and with each new renderer. */
    static void login() {
        if (ON && ModList.get().isLoaded("sodium") && !Replay.active()) PacketDistributor.sendToServer(new C2S.BuildsAhead());
    }

    /** The renderer whose sections are built ahead; a new one starts from nothing. */
    public static void builder(Builder b) {
        // it draws every section anew by itself
        MARKED.clear();
        clear();
        builder = b;
        if (Minecraft.getInstance().getConnection() != null) login();
    }

    /** The renderer is no more, nor may be its world. */
    public static void gone(Builder b) {
        if (builder != b) return;
        MARKED.clear();
        clear();
        builder = null;
        world = null;
    }

    /** Network thread. */
    static void accept(S2C.RuinAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (p.far() || !ON || builder == null || level == null || Replay.active() || !level.dimension().location().equals(p.dimension())) return;
        GOT.add(new Got(p, LodSections.read(p.sections(), level.registryAccess().registryOrThrow(Registries.BIOME)), System.nanoTime()));
    }

    /** The server told the whole state anew: from nothing, and it must know, or what it has sent would not come again. */
    static void again() {
        boolean had = !TWINS.isEmpty() || !GOT.isEmpty();
        clear();
        if (had) login();
    }

    public static void clear() {
        // a redraw put off for a shown section is still owed to the world it was put off in
        if (world != null && world == Minecraft.getInstance().level) for (long s : MARKED) dirty(s);
        GOT.clear();
        TWINS.clear();
        WAITING.clear();
        TODO.clear();
        LATER.clear();
        SHOWN.clear();
        MARKED.clear();
        burst = null;
        matched = differed = 0;
        if (builder != null) builder.incoming$drop();
    }

    /** These strikes will not come. */
    static void cancelled(List<Integer> strikes) {
        GOT.removeIf(g -> strikes.contains(g.packet.strike()));
        drop(t -> strikes.contains(t.strike));
    }

    /** The strike burst: from now on the time of its wave is known. */
    static void burst(int strike, Detonation d) {
        burst = d;
        burstStrike = strike;
        for (Twin t : TWINS.values()) if (t.strike == strike && !t.timed) timed(t);
    }

    private static void timed(Twin t) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && burst != null) t.comes(System.nanoTime() + (ScarQueue.due(burst, t.chunk.getPos()) - level.getGameTime()) * 50_000_000L);
    }

    private static void drop(Predicate<Twin> which) {
        for (var all = TWINS.long2ObjectEntrySet().fastIterator(); all.hasNext(); ) {
            Twin t = all.next().getValue();
            if (!which.test(t)) continue;
            for (int i = 0; i < t.sections.length; i++) forget(t, i);
            all.remove();
        }
    }

    private static void forget(Twin t, int i) {
        t.version[i]++;
        if (builder != null) builder.incoming$forget(section(t, i));
    }

    private static long section(Twin t, int i) {
        return SectionPos.asLong(t.chunk.getPos().x, t.chunk.getMinSection() + i, t.chunk.getPos().z);
    }

    private static void dirty(long s) {
        Minecraft.getInstance().levelRenderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
    }

    @Nullable
    public static Twin twin(int x, int z) {
        return TWINS.isEmpty() ? null : TWINS.get(ChunkPos.asLong(x, z));
    }

    /** What a section built now is built from; null: no second version here. */
    @Nullable
    public static Source source(int x, int y, int z) {
        Twin t = twin(x, z);
        int i = t == null ? -1 : y - t.chunk.getMinSection();
        return i < 0 || i >= t.sections.length ? null : new Source(t, i, t.version[i]);
    }

    /** Once a frame, before the renderer asks for its sections. */
    public static void frame() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            // ruins that came before the first frame of this world are dropped here, and the server would not send them again
            boolean came = !GOT.isEmpty();
            clear();
            world = level;
            if (level != null && came) login();
        }
        if (level == null || builder == null) return;
        long now = System.nanoTime();
        frameTime = Math.min(now - last, 1_000_000_000L);
        last = now;
        long budget = Math.max(A_FRAME, frameTime / SHARE);
        for (Got g; (g = GOT.poll()) != null; news = now) put(level, g);
        settle(level, now);
        if (TWINS.isEmpty()) return;
        for (var it = WAITING.iterator(); it.hasNext() && System.nanoTime() - now < budget; ) {
            long key = it.nextLong();
            Twin t = TWINS.get(key);
            if (t != null && !ripe(level, key, t, now)) continue;
            it.remove();
            if (t != null) plan(level, t);
        }
        long from = System.nanoTime();
        while (!TODO.isEmpty() && builder.incoming$room() && System.nanoTime() - from < budget) {
            long s = TODO.removeFirstLong();
            Twin t = twin(SectionPos.x(s), SectionPos.z(s));
            if (t != null && !t.arrived) builder.incoming$ahead(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
        }
        if (now - swept > SWEEP) {
            swept = now;
            sweep(level, now);
        }
    }

    /** Of the last frame, ns. */
    public static long frameTime() {
        return frameTime;
    }

    /** What the wave has not brought is of no more use, nor is a chunk the player left behind. */
    private static void sweep(ClientLevel level, long now) {
        // a film's frame takes seconds: by the wall clock the wave would be long past before it comes
        if (ua.zentix.incoming.client.nuclear.ClientNuclear.filmed) return;
        boolean[] over = {false};
        drop(t -> {
            if (t.timed && now - t.wave > AFTER_WAVE && now - news > AFTER_WAVE) return over[0] = true;
            return now - t.since > SWEEP && live(level, t) == null;
        });
        if (!over[0] || !TWINS.isEmpty()) return;
        Incoming.LOG.info("Ruins built ahead of the wave: {}; came as foreseen {}, different {}", builder, matched, differed);
        clear();
    }

    /** What was put off is drawn where the section shown is not what the world is now. */
    private static void settle(ClientLevel level, long now) {
        int drawn = 0;
        for (int looked = 0; looked < LOOKED_A_FRAME && drawn < SETTLED_A_FRAME && !LATER.isEmpty() && LATER.get(LATER.firstLongKey()) - now <= 0; looked++) {
            long s = LATER.firstLongKey();
            LATER.removeFirstLong();
            boolean shown = SHOWN.remove(s), marked = MARKED.remove(s);
            if (!marked && !(shown && differs(level, s))) continue;
            dirty(s);
            drawn++;
        }
    }

    /** Whether something in the section or round it is not as in the second version it was built from: blocks at its side, light that reaches it, colours. */
    private static boolean differs(ClientLevel level, long s) {
        int x = SectionPos.x(s), y = SectionPos.y(s), z = SectionPos.z(s);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin t = twin(x + dx, z + dz);
            LevelChunk live = t == null ? null : live(level, t);
            if (live == null) continue;
            for (int dy = -1; dy <= 1; dy++) {
                int i = y + dy - live.getMinSection(), side = SectionMarks.bit(-dx, -dy, -dz);
                if (i < 0 || i >= t.sections.length) continue;
                if ((changed(live.getSection(i), t.chunk.getSection(i)) & side) != 0) return true;
                SectionPos at = SectionPos.of(x + dx, y + dy, z + dz);
                LodSections.Section was = t.sections[i];
                if ((lit(level, LightLayer.BLOCK, at, was == null ? null : was.blockLight()) & side) != 0) return true;
                if (was != null && (lit(level, LightLayer.SKY, at, was.skyLight()) & side) != 0) return true;
            }
        }
        return repainted(level, x, y, z);
    }

    /** What the world's light touches where it is not that of the second version; null there: dark. */
    private static int lit(ClientLevel level, LightLayer type, SectionPos at, @Nullable DataLayer was) {
        DataLayer now = level.getLightEngine().getLayerListener(type).getDataLayerData(at);
        // over the highest blocks the world keeps no layer of the sky: it is full there
        if (now == null) now = type == LightLayer.SKY ? new DataLayer(15) : new DataLayer();
        return SectionMarks.light(was, now, true);
    }

    /** Whether the section has something coloured and the biomes that colour it are not those it was built with. */
    public static boolean repainted(ClientLevel level, int x, int y, int z) {
        if (!new SectionMarks.Coloured(level).redrawn(x, y, z, false)) return false;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin t = twin(x + dx, z + dz);
            LevelChunk live = t == null ? null : live(level, t);
            if (live != null && !SectionMarks.sameBiomes(live.getSection(y - live.getMinSection()).getBiomes(), t.chunk.getSection(y - live.getMinSection()).getBiomes())) return true;
        }
        return false;
    }

    private static void put(ClientLevel level, Got g) {
        S2C.RuinAhead p = g.packet;
        ChunkPos at = new ChunkPos(p.x(), p.z());
        LevelChunk here = level.getChunkSource().getChunk(at.x, at.z, false);
        LodSections.Section[] all = new LodSections.Section[level.getSectionsCount()];
        LevelChunkSection[] blocks = new LevelChunkSection[all.length];
        for (LodSections.Section s : g.sections) {
            int i = s.y() - level.getMinSection();
            if (i < 0 || i >= all.length) continue;
            all[i] = s;
            // a section of air comes without its biomes, and they colour what is beside it
            blocks[i] = here != null && s.blocks().hasOnlyAir() ? new LevelChunkSection(s.blocks().getStates(), here.getSection(i).getBiomes()) : s.blocks();
        }
        Twin t = new Twin(p.strike(), new LevelChunk(level, at, UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, blocks, null, null), all);
        if (p.ticks() >= 0) t.comes(g.at + p.ticks() * 50_000_000L);
        else if (burst != null && burstStrike == p.strike()) timed(t);
        Twin old = TWINS.put(at.toLong(), t);
        WAITING.add(at.toLong());
        if (old == null) return;
        // the sections built with the old one, its neighbours' too, are built again
        for (int i = 0; i < old.sections.length; i++) forget(old, i);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n == t || !n.planned) continue;
            n.planned = false;
            for (int i = 0; i < n.sections.length; i++) forget(n, i);
            WAITING.add(n.chunk.getPos().toLong());
        }
    }

    /** The world's own chunk; null: not here. */
    @Nullable
    private static LevelChunk live(ClientLevel level, Twin t) {
        return level.getChunkSource().getChunk(t.chunk.getPos().x, t.chunk.getPos().z, false);
    }

    private static boolean ripe(ClientLevel level, long key, Twin t, long now) {
        if (live(level, t) == null) return false;
        if (now - t.since > (t.timed ? Math.min(LONELY, (t.wave - t.since) / 4) : LONELY)) return true;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (!TWINS.containsKey(ChunkPos.asLong(ChunkPos.getX(key) + dx, ChunkPos.getZ(key) + dz))) return false;
        return true;
    }

    /** Choose the sections the ruins change, with those of this chunk that a neighbour's ruins reach, and those of a neighbour chosen before this one came. */
    private static void plan(ClientLevel level, Twin t) {
        t.planned = true;
        ChunkPos at = t.chunk.getPos();
        boolean[] mine = new boolean[t.sections.length];
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null) continue;
            reach(changed(level, n), -dx, -dz, mine);
            if (n == t || !n.planned) continue;
            boolean[] theirs = new boolean[mine.length];
            reach(changed(level, t), dx, dz, theirs);
            for (int i = 0; i < theirs.length; i++) {
                if (!theirs[i]) continue;
                forget(n, i);
                TODO.add(section(n, i));
            }
        }
        for (int i = 0; i < mine.length; i++) if (mine[i]) TODO.add(section(t, i));
    }

    /** Which sections of the chunk at {@code dx, dz} from a changed one its changes touch. */
    private static void reach(int[] changed, int dx, int dz, boolean[] out) {
        for (int i = 0; i < changed.length; i++) {
            if (changed[i] == 0) continue;
            for (int y = Math.max(0, i - 1); y <= Math.min(out.length - 1, i + 1); y++) if ((changed[i] & SectionMarks.bit(dx, y - i, dz)) != 0) out[y] = true;
        }
    }

    /** What the ruins of a chunk change in each of its sections ({@link SectionMarks#bit}), against the world's own as it was when first asked. */
    static int[] changed(ClientLevel level, Twin t) {
        if (t.changed != null) return t.changed;
        int[] masks = new int[t.sections.length];
        LevelChunk live = live(level, t);
        // not here yet: compared when it is
        if (live == null) return masks;
        for (int i = 0; i < masks.length; i++) masks[i] = changed(live.getSection(i), t.chunk.getSection(i));
        return t.changed = masks;
    }

    private static int changed(LevelChunkSection was, LevelChunkSection now) {
        return was.hasOnlyAir() && now.hasOnlyAir() ? 0 : SectionMarks.blocks(was.getStates(), now.getStates());
    }

    /** The same picture: a kind of air is no difference. */
    private static boolean same(LevelChunkSection a, LevelChunkSection b) {
        if (changed(a, b) == 0) return true;
        for (int i = 0; i < 4096; i++) {
            BlockState x = a.getBlockState(i & 15, i >> 8, i >> 4 & 15), y = b.getBlockState(i & 15, i >> 8, i >> 4 & 15);
            if (x != y && !(x.isAir() && y.isAir())) return false;
        }
        return true;
    }

    /** The real chunk came from the server: its sections whose blocks are as foreseen may be shown from the store. */
    public static void arrived(LevelChunk chunk) {
        Twin t = twin(chunk.getPos().x, chunk.getPos().z);
        if (t == null || builder == null) return;
        for (int i = 0; i < t.real.length; i++) {
            t.real[i] = same(chunk.getSection(i), t.chunk.getSection(i));
            if (!builder.incoming$holds(section(t, i))) continue;
            if (t.real[i]) dirty(section(t, i));
            if (!t.timed || t.arrived) continue;
            if (t.real[i]) matched++;
            else differed++;
        }
        // before the burst it is some other change of the chunk
        if (!t.timed) return;
        t.arrived = true;
        news = System.nanoTime();
    }

    /** Whether the finished section may take the place of the one drawn now: the ruins came, and the world's own blocks are still the same (more may have fallen since). */
    public static boolean due(int x, int y, int z) {
        if (!came(x, y, z) || world == null) return false;
        Twin t = twin(x, z);
        LevelChunk live = live(world, t);
        int i = y - t.chunk.getMinSection();
        return live != null && same(live.getSection(i), t.chunk.getSection(i));
    }

    private static boolean came(int x, int y, int z) {
        Twin t = twin(x, z);
        int i = t == null ? -1 : y - t.chunk.getMinSection();
        return i >= 0 && i < t.real.length && t.real[i];
    }

    /** A finished section was shown. */
    public static void shown(long section) {
        SHOWN.add(section);
        LATER.putAndMoveToLast(section, System.nanoTime() + SETTLE);
    }

    /**
     * Whether the mark of section {@code x, y, z} waits: what changed is the ruins coming as foreseen in {@code fromX, fromY, fromZ}, and the section was just shown from the
     * store, or will be when its own chunk comes.
     */
    public static boolean later(int x, int y, int z, int fromX, int fromY, int fromZ) {
        if (TWINS.isEmpty()) return false;
        long s = SectionPos.asLong(x, y, z);
        if (!came(fromX, fromY, fromZ)) {
            outdated(x, y, z, fromX, fromZ);
            return false;
        }
        if (!SHOWN.contains(s)) {
            if (builder == null || !builder.incoming$holds(s) || due(x, y, z)) return false;
            // its own chunk is still to come; if it never does, the mark is not lost
            LATER.putIfAbsent(s, System.nanoTime() + SETTLE);
            MARKED.add(s);
        }
        builder.incoming$stale(x, y, z);
        return true;
    }

    /** One block changed: what waits beside it was built with the old one. */
    public static void blockChanged(BlockPos pos) {
        if (TWINS.isEmpty()) return;
        int cx = pos.getX() >> 4, cz = pos.getZ() >> 4;
        for (int x = pos.getX() - 1 >> 4; x <= pos.getX() + 1 >> 4; x++) for (int z = pos.getZ() - 1 >> 4; z <= pos.getZ() + 1 >> 4; z++) {
            for (int y = pos.getY() - 1 >> 4; y <= pos.getY() + 1 >> 4; y++) outdated(x, y, z, cx, cz);
        }
    }

    /** Something changed in chunk {@code fromX, fromZ} that was not foreseen; where its ruins are still to come it does not count, they bring their own blocks. */
    private static void outdated(int x, int y, int z, int fromX, int fromZ) {
        Twin from = twin(fromX, fromZ), t = twin(x, z);
        if (t == null || from != null && !from.arrived) return;
        int i = y - t.chunk.getMinSection();
        if (i >= 0 && i < t.sections.length) forget(t, i);
    }
}
