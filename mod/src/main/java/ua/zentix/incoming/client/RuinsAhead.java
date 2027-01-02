package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.LevelChunkTicks;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.FlashMarksClient;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.LodSections;
import ua.zentix.incoming.compat.SodiumHooks;
import ua.zentix.incoming.mixin.client.SectionBiomes;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.nuclear.world.ScarQueue;
import ua.zentix.incoming.util.Checks;
import ua.zentix.incoming.work.ChunkDelivery;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * The second version of the world round the player: chunks as the wave of a strike will leave them ({@code nuclear/world/AheadChunks}).
 * The game's own section builder makes their sections one after another while the missile flies, or while the wave of a sudden burst is on
 * its way, from the ruined blocks and their light, and the finished sections wait ({@link Builder}). When the wave comes and the real chunk
 * with the same blocks arrives, its sections are asked for as always, and the builder finds them done. A section that arrives different is
 * built as it always was.
 * <p>
 * Where houses break as the wave comes ({@link WaveFalls}) a chunk changes twice, and has a picture for each time: with the blow what falls is gone from it ({@link Bare}), and
 * when the front has passed all that is new lies there. A section in which nothing is new has one picture for both.
 * <p>
 * What the real chunk still changes in such a section afterwards (light near its edge, colours of the ground) is drawn {@link #SETTLE} later
 * and a few sections a frame. Render thread, but for {@link #accept}.
 */
public final class RuinsAhead {
    /** Off: the ruins are built when they come. */
    private static final boolean ON = !Checks.aheadOff;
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
    /** A whole chunk that comes so long before its wave at most, ticks, may be its ruins though it is not as foreseen; earlier it is the flash's work. */
    private static final int EARLY = 2;
    /** Ruins that came and are kept from the eye for the front are shown so long after their time whatever happens, ticks. */
    private static final int AT_LAST = 20;
    private static final long HOLDS = 1_000_000_000L;
    /** Ticks between two looks at what the flash did to the chunks. */
    private static final int LOOK = 2;

    /** Builds sections of the second version; the renderer in use implements it ({@code mixin/sodium}). */
    public interface Builder {
        /** Start section {@code x, y, z}; nothing where nothing is drawn now. */
        void incoming$ahead(int x, int y, int z);

        /** Whether another may be started. */
        boolean incoming$room();

        /** Whether a finished section waits here. */
        boolean incoming$holds(long section);

        /** Whether the player looks at the section: it is drawn now. */
        boolean incoming$seen(int x, int y, int z);

        /** The same as {@link #incoming$holds} and {@link #incoming$forget} for the picture of the burnt land ({@link BurntAhead}). */
        boolean incoming$holdsBurnt(long section);

        void incoming$forgetBurnt(long section);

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
        /** The tick of its wave; only {@code timed}. */
        private long due;
        /** Its ruins came: nothing more to build ahead here. */
        private boolean arrived;
        /** What the eye is shown of the wave's work. */
        private int stage = STANDS;
        /** {@link WaveFalls} shows its ruins at their moment; when they come before that they wait. */
        private boolean awaited;
        /** By section, the cells whose block a piece takes; null: no pieces are cut here. */
        private BitSet @Nullable [] gone;
        /** What is seen between the blow and the front; null: not made yet, or not to be. */
        @Nullable
        private Bare bare;
        @Nullable
        private LevelChunk bareChunk;
        /** Its sections for the client's own chunk, those that lose something. */
        private @Nullable LevelChunkSection @Nullable [] own;
        /** The blocks those were made from, by section, where pieces take something; what differs in the chunk at the blow is brought in then ({@link #apply}). */
        private @Nullable PalettedContainer<BlockState> @Nullable [] stood;
        /** Its sections with two pictures, and those the blow changes; those the ruins change. */
        private boolean @Nullable [] split, moved, chosen;
        /** The bare picture is being made anew; something has changed in the chunk since the last was begun. */
        private boolean making, stale;
        /** What the pictures were made with: the flash's marks, and the colours of the ground. */
        @Nullable
        private FlashMarks marks;
        private PalettedContainerRO<Holder<Biome>> @Nullable [] colours;
        /** Sections, its own and neighbours', to be drawn when its ruins are shown. */
        private final LongOpenHashSet owed = new LongOpenHashSet();
        /** Sections the flash has burnt that nobody will see so: the chunk falls while the picture is still white, and they are drawn with that ({@link #hold}). */
        private final LongOpenHashSet burnt = new LongOpenHashSet();
        /** Since when they wait, ns: no longer than {@link #HOLDS}, whatever becomes of the blow. */
        private long held;
        /** The server said that its houses stay ({@link #stand}). */
        private boolean kept;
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

        private void comes(long wave, long due) {
            this.wave = wave;
            this.due = due;
            this.timed = true;
        }
    }

    /** What the server said last of a chunk, where the eye is not shown it ({@link #late}): the whole of it and the blocks it told of since; without the {@code chunk}, the client took the houses out of its own ({@link #lost}) and has it no more. Whether it holds is asked of the server from the tick {@code from} on, or once {@code owed}: nobody waits for its ruins here any more. */
    static final class Said {
        final ClientLevel level;
        final @Nullable ClientboundLevelChunkWithLightPacket chunk;
        final Map<BlockPos, BlockState> since = new LinkedHashMap<>();
        final long from;
        final int strike;
        boolean owed;
        /** The tick at which it was asked last. */
        long asked = Long.MIN_VALUE;

        Said(ClientLevel level, @Nullable ClientboundLevelChunkWithLightPacket chunk, long from, int strike) {
            this.strike = strike;
            this.level = level;
            this.chunk = chunk;
            this.from = from;
        }
    }

    /** By chunk, and not with its twin: a twin goes with its strike or the renderer, this only with the chunk itself. */
    static final Long2ObjectOpenHashMap<Said> HIDDEN = new Long2ObjectOpenHashMap<>();

    /** The houses stand; what falls is gone; the ruins with all that is new. */
    private static final int STANDS = 0, BARE = 1, WHOLE = 2;

    /** What a finished section is a picture of. */
    public sealed interface Picture permits Source, BurntAhead.Source {
        /** Nothing newer has come for it. */
        boolean current();

        /** The later begun has the greater. */
        long order();
    }

    /** What a section was built from. {@code bare}: for the time between the blow and the front; {@code marks}: the flash's, as they were; {@code order}: the later begun has the greater. */
    public record Source(Twin twin, int index, int version, boolean bare, @Nullable FlashMarks marks, long order) implements Picture {
        @Override
        public boolean current() {
            return twin.version[index] == version && TWINS.get(twin.chunk.getPos().toLong()) == twin;
        }
    }

    private record Made(Twin twin, Bare bare, @Nullable LevelChunkSection[] own, @Nullable PalettedContainer<BlockState>[] stood) {}

    private static final Finished<Made> MADE = new Finished<>();
    /** Of the bare pictures: chunks whose sections are to be chosen, and sections to build. */
    private static final LongLinkedOpenHashSet BARE_WAITING = new LongLinkedOpenHashSet(), BARE_TODO = new LongLinkedOpenHashSet();
    /** A section of the bare picture is being started. */
    private static boolean building;
    private static long order, looked;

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
        if (ON && SodiumHooks.sodium() && !Replay.active()) PacketDistributor.sendToServer(new C2S.BuildsAhead());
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
        gone(b, Minecraft.getInstance().level);
    }

    /** @param now the world the game is in: what is kept from the eye goes with its own world, not with the renderer. No frame comes after the last world to let go of it. */
    static void gone(Builder b, @Nullable ClientLevel now) {
        HIDDEN.values().removeIf(said -> said.level != now);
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

    /** The game is still in the world all this is of. */
    static boolean here() {
        return world != null && world == Minecraft.getInstance().level;
    }

    /** The server told the whole state anew: from nothing, and it must know, or what it has sent would not come again. */
    static void again() {
        boolean had = !TWINS.isEmpty() || !GOT.isEmpty() || BurntAhead.any();
        clear();
        if (had) login();
    }

    public static void clear() {
        // a redraw put off for a shown section is still owed to the world it was put off in
        if (here()) {
            for (long s : MARKED) dirty(s);
            for (Twin t : TWINS.values()) repay(t);
        }
        BurntAhead.clear();
        GOT.clear();
        TWINS.clear();
        WAITING.clear();
        TODO.clear();
        MADE.drop();
        BARE_WAITING.clear();
        BARE_TODO.clear();
        LATER.clear();
        SHOWN.clear();
        MARKED.clear();
        burst = null;
        matched = differed = 0;
        if (builder != null) builder.incoming$drop();
    }

    /** These strikes will not come. */
    static void cancelled(List<Integer> strikes) {
        BurntAhead.cancelled(strikes);
        GOT.removeIf(g -> strikes.contains(g.packet.strike()));
        drop(t -> strikes.contains(t.strike));
    }

    /** The strike burst: from now on the time of its wave is known. */
    static void burst(int strike, Detonation d) {
        BurntAhead.burst(strike);
        burst = d;
        burstStrike = strike;
        for (Twin t : TWINS.values()) if (t.strike == strike && !t.timed) timed(t);
    }

    private static void timed(Twin t) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || burst == null) return;
        long due = ScarQueue.due(burst, t.chunk.getPos());
        t.comes(System.nanoTime() + (due - level.getGameTime()) * 50_000_000L, due);
    }

    private static void drop(Predicate<Twin> which) {
        for (var all = TWINS.long2ObjectEntrySet().fastIterator(); all.hasNext(); ) {
            Twin t = all.next().getValue();
            if (!which.test(t)) continue;
            repay(t);
            for (int i = 0; i < t.sections.length; i++) forget(t, i);
            all.remove();
        }
    }

    /** A chunk whose ruins came and were kept from the eye, or which is between the blow and the front, is forgotten: nobody will draw it at its moment. */
    private static void repay(Twin t) {
        Said said = HIDDEN.get(t.chunk.getPos().toLong());
        if (said != null) said.owed = true;
        for (long s : t.owed) dirty(s);
        t.owed.clear();
        release(t);
        if (t.stage == BARE || t.arrived && t.stage != WHOLE) for (int i = 0; i < t.sections.length; i++) {
            if (t.chosen == null || t.chosen[i] || t.split != null && t.split[i]) dirty(section(t, i));
        }
    }

    /** Whether the drawing of a burnt section waits for the blow, a moment from now ({@link WaveFalls#fallsUnseen}): built burnt first it was built twice, and seen once. */
    static boolean hold(int x, int y, int z) {
        Twin t = twin(x, z);
        if (t == null || t.stage != STANDS || t.arrived || !WaveFalls.fallsUnseen(ChunkPos.asLong(x, z), t.strike)) return false;
        if (t.burnt.isEmpty()) t.held = System.nanoTime();
        if (builder != null) builder.incoming$stale(x, y, z);
        t.burnt.add(SectionPos.asLong(x, y, z));
        return true;
    }

    private static void release(Twin t) {
        for (long s : t.burnt) dirty(s);
        t.burnt.clear();
    }

    /** The flash has changed blocks or colours of this chunk, {@code masks} by section ({@link SectionMarks#bit}): as {@link #blockChanged} for each of them. */
    static void burnt(LevelChunk chunk, int[] masks) {
        if (TWINS.isEmpty()) return;
        int cx = chunk.getPos().x, cz = chunk.getPos().z;
        Twin own = twin(cx, cz);
        if (own != null) {
            own.stale = true;
            // what waits beside a chunk whose ruins are still to come has them already
            if (!own.arrived) return;
        }
        for (int i = 0; i < masks.length; i++) if (masks[i] != 0) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if ((masks[i] & SectionMarks.bit(dx, dy, dz)) != 0) outdated(cx + dx, chunk.getMinSection() + i + dy, cz + dz, cx, cz);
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
    public static Picture source(int x, int y, int z) {
        if (BurntAhead.building()) return BurntAhead.source(x, y, z);
        Twin t = twin(x, z);
        int i = t == null ? -1 : y - t.chunk.getMinSection();
        return i < 0 || i >= t.sections.length ? null : new Source(t, i, t.version[i], building, marks(t), ++order);
    }

    /** The chunk a section of the picture being built now is copied from; null: the world's own. */
    @Nullable
    public static LevelChunk blocks(int x, int z) {
        Twin t = BurntAhead.building() ? null : twin(x, z);
        return t == null ? BurntAhead.blocks(x, z, strike) : !building ? t.chunk : t.bareChunk;
    }

    /** The section's light is the world's own: the flash alone was here. */
    public static boolean litAsNow(int x, int z) {
        return BurntAhead.building() || twin(x, z) == null;
    }

    /** What the eye will see charred at the flash, or sees since. */
    @Nullable
    private static FlashMarks marks(Twin t) {
        long chunk = t.chunk.getPos().toLong();
        FlashMarks to = BurntAhead.marks(chunk, t.strike);
        return to != null ? to : FlashMarksClient.of(chunk);
    }

    /** What is copied beside the section from now on is copied from the world anew. */
    static void staleCopy(int x, int y, int z) {
        if (builder != null) builder.incoming$stale(x, y, z);
    }

    static boolean builds() {
        return builder != null;
    }

    static boolean holdsBurnt(long section) {
        return builder != null && builder.incoming$holdsBurnt(section);
    }

    static void forgetBurnt(long section) {
        if (builder != null) builder.incoming$forgetBurnt(section);
    }

    /** The blow has not taken anything from the section or beside it. */
    static boolean stands(int x, int y, int z) {
        Twin t = twin(x, z);
        int i = t == null ? -1 : y - t.chunk.getMinSection();
        return t == null || t.stage == STANDS || t.stage == BARE && t.moved != null && i >= 0 && i < t.moved.length && !t.moved[i];
    }

    /** The chunk's ruins are seen. */
    static boolean past(int x, int z) {
        Twin t = twin(x, z);
        return t != null && t.stage == WHOLE;
    }

    /** By section, the cells the blow has taken from the client's chunk already; null: none. */
    @Nullable
    static BitSet @Nullable [] taken(int x, int z) {
        Twin t = twin(x, z);
        return t == null || t.stage == STANDS ? null : t.gone;
    }

    /** The same section's light; null: full daylight. */
    @Nullable
    public static LodSections.Section light(int x, int z, int index) {
        Twin t = twin(x, z);
        return (building ? t.bare.sections() : t.sections)[index];
    }

    /** Once a frame, before the renderer asks for its sections. */
    public static void frame() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != world) {
            // ruins that came before the first frame of this world are dropped here, and the server would not send them again
            boolean came = !GOT.isEmpty() || BurntAhead.any();
            clear();
            world = level;
            if (level != null && came) login();
        }
        if (level == null) HIDDEN.clear();
        else if (!HIDDEN.isEmpty()) ask(level);
        if (level == null || builder == null) return;
        long now = System.nanoTime();
        frameTime = Math.min(now - last, 1_000_000_000L);
        last = now;
        long budget = Math.max(A_FRAME, frameTime / SHARE);
        for (Got g; (g = GOT.poll()) != null; news = now) put(level, g);
        settle(level, now);
        // the flash comes first
        BurntAhead.frame(level, builder, now + budget);
        if (TWINS.isEmpty()) return;
        now = System.nanoTime();
        for (Made m; System.nanoTime() - now < budget && (m = MADE.poll()) != null; ) made(level, m);
        if (Math.abs(level.getGameTime() - looked) >= LOOK) look(level, System.nanoTime() + budget);
        for (var it = WAITING.iterator(); it.hasNext() && System.nanoTime() - now < budget; ) {
            long key = it.nextLong();
            Twin t = TWINS.get(key);
            if (t != null && !ripe(level, key, t, now)) continue;
            it.remove();
            if (t != null) plan(level, t);
        }
        for (var it = BARE_WAITING.iterator(); it.hasNext() && System.nanoTime() - now < budget; ) {
            Twin t = TWINS.get(it.nextLong());
            if (t != null && t.bare != null && !ripeBare(t, now)) continue;
            it.remove();
            if (t != null && t.bare != null) planBare(t);
        }
        long from = System.nanoTime();
        // what is seen first is built first
        while (!(BARE_TODO.isEmpty() && TODO.isEmpty()) && builder.incoming$room() && System.nanoTime() - from < budget) {
            boolean bare = !BARE_TODO.isEmpty();
            long s = (bare ? BARE_TODO : TODO).removeFirstLong();
            Twin t = twin(SectionPos.x(s), SectionPos.z(s));
            if (t == null || (bare ? t.stage != STANDS || t.bare == null : t.arrived || t.stage == WHOLE)) continue;
            building = bare;
            try {
                start(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s), t.strike);
            } finally {
                building = false;
            }
        }
        if (now - swept > SWEEP) {
            swept = now;
            sweep(level, now);
        }
    }

    /** A section of the world to come is being started: what it is built from is asked for now. */
    private static boolean starts;
    /** Whose. */
    private static int strike;

    /** The marks a section being started now is to be drawn with, of a flash still to come; null: those there are. Render thread. */
    @Nullable
    public static FlashMarks marksAhead(long chunk) {
        return starts ? BurntAhead.marks(chunk, strike) : null;
    }

    static void start(int x, int y, int z, int of) {
        strike = of;
        starts = true;
        try {
            builder.incoming$ahead(x, y, z);
        } finally {
            starts = false;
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
            Twin t = twin(SectionPos.x(s), SectionPos.z(s));
            if (t != null && t.stage == BARE) {
                // on a slow picture the front is still to come: drawn now it would show what is new
                LATER.putAndMoveToLast(s, now + SETTLE);
                continue;
            }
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
        return repainted(level, x, y, z, false);
    }

    /** What the world's light touches where it is not that of the second version; null there: dark. */
    private static int lit(ClientLevel level, LightLayer type, SectionPos at, @Nullable DataLayer was) {
        DataLayer now = level.getLightEngine().getLayerListener(type).getDataLayerData(at);
        // over the highest blocks the world keeps no layer of the sky: it is full there
        if (now == null) now = type == LightLayer.SKY ? new DataLayer(15) : new DataLayer();
        return SectionMarks.light(was, now, true);
    }

    /** Whether the section has something coloured and the biomes that colour it are not those it was built with. */
    public static boolean repainted(ClientLevel level, int x, int y, int z, boolean bare) {
        if (!new SectionMarks.Coloured(level).redrawn(x, y, z, false)) return false;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin t = twin(x + dx, z + dz);
            LevelChunk live = t == null ? null : live(level, t);
            if (live == null) continue;
            LevelChunk as = bare && t.bareChunk != null ? t.bareChunk : t.chunk;
            // the blow may be sooner than word of the flash
            LevelChunk burnt = BurntAhead.blocks(x + dx, z + dz, t.strike);
            if (burnt != null) live = burnt;
            if (!SectionMarks.sameBiomes(live.getSection(y - live.getMinSection()).getBiomes(), as.getSection(y - live.getMinSection()).getBiomes())) return true;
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
        if (p.ticks() >= 0) t.comes(g.at + p.ticks() * 50_000_000L, level.getGameTime() + p.ticks());
        else if (burst != null && burstStrike == p.strike()) timed(t);
        Twin old = TWINS.put(at.toLong(), t);
        WAITING.add(at.toLong());
        if (old == null) return;
        // the sections built with the old one, its neighbours' too, are built again
        repay(old);
        for (int i = 0; i < old.sections.length; i++) forget(old, i);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n == t || !n.planned) continue;
            n.planned = false;
            for (int i = 0; i < n.sections.length; i++) forget(n, i);
            WAITING.add(n.chunk.getPos().toLong());
            if (n.bare != null) BARE_WAITING.add(n.chunk.getPos().toLong());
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
        t.chosen = mine;
        for (int i = 0; i < mine.length; i++) if (mine[i]) TODO.add(section(t, i));
    }

    /** Whether the chunk's ruins of this strike are here, and nobody has told yet what pieces take from it. */
    static boolean unasked(int x, int z, int strike) {
        Twin t = of(x, z, strike);
        return t != null && t.gone == null;
    }

    /** The chunk's twin, if it is what this strike leaves: another may be on its way to the same land while the wave of the first runs. */
    @Nullable
    private static Twin of(int x, int z, int strike) {
        Twin t = twin(x, z);
        return t == null || t.strike != strike ? null : t;
    }

    static boolean knows(int x, int z, int strike) {
        return of(x, z, strike) != null;
    }

    /** What pieces take from the chunk is known ({@link WaveFalls}): between the blow and the front it is seen without that, and without what is new. */
    static void falls(ClientLevel level, Twin t, BitSet[] gone) {
        t.gone = gone;
        t.stale = true;
        make(level, t);
    }

    /** The bare picture from the chunk as it stands. */
    private static void make(ClientLevel level, Twin t) {
        LevelChunk live = live(level, t);
        if (live == null || t.gone == null || t.making || !t.stale || t.stage != STANDS || t.arrived) return;
        // the blow comes after the flash
        LevelChunk burnt = BurntAhead.blocks(t.chunk.getPos().x, t.chunk.getPos().z, t.strike);
        if (burnt != null) live = burnt;
        t.stale = false;
        t.making = true;
        // a flash changes hundreds of chunks at once: here only the blocks are copied, a section counts them all as it is made
        PalettedContainer<BlockState>[] stood = containers(t.sections.length);
        PalettedContainerRO<Holder<Biome>>[] biomes = biomes(stood.length);
        for (int i = 0; i < stood.length; i++) if (!live.getSection(i).hasOnlyAir()) {
            stood[i] = WaveFalls.own(live.getSection(i).getStates());
            biomes[i] = live.getSection(i).getBiomes();
        }
        BitSet[] gone = t.gone;
        int begun = MADE.begin();
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            try {
                LevelChunkSection[] stands = new LevelChunkSection[stood.length];
                for (int i = 0; i < stands.length; i++) {
                    if (stood[i] == null) continue;
                    // the picture is written into the section
                    stands[i] = new LevelChunkSection(gone[i] == null ? stood[i] : WaveFalls.own(stood[i]), biomes[i]);
                    if (gone[i] == null) stood[i] = null;
                }
                Bare bare = Bare.of(stands, t.sections, t.chunk.getSections(), gone);
                LevelChunkSection[] own = new LevelChunkSection[stands.length];
                for (int i = 0; i < own.length; i++) if (bare.goes()[i] != 0) {
                    LevelChunkSection as = bare.sections()[i] == t.sections[i] ? t.chunk.getSection(i) : bare.sections()[i].blocks();
                    own[i] = WaveFalls.ruined(as, stands[i].getBiomes());
                }
                MADE.add(begun, new Made(t, bare, own, stood));
            } catch (RuntimeException e) {
                // it stays without: its ruins are shown at once
                Incoming.LOG.warn("Ruins ahead: chunk {} has no picture between the blow and the front", t.chunk.getPos(), e);
            }
        });
    }

    @SuppressWarnings("unchecked")
    static PalettedContainer<BlockState>[] containers(int n) {
        return (PalettedContainer<BlockState>[]) new PalettedContainer<?>[n];
    }

    @SuppressWarnings("unchecked")
    static PalettedContainerRO<Holder<Biome>>[] biomes(int n) {
        return (PalettedContainerRO<Holder<Biome>>[]) new PalettedContainerRO<?>[n];
    }

    private static void made(ClientLevel level, Made m) {
        Twin t = m.twin;
        t.making = false;
        if (TWINS.get(t.chunk.getPos().toLong()) != t || t.stage != STANDS) return;
        LevelChunk was = t.bareChunk;
        LevelChunkSection[] blocks = new LevelChunkSection[t.sections.length];
        for (int i = 0; i < blocks.length; i++) {
            LodSections.Section s = m.bare.sections()[i];
            blocks[i] = s == t.sections[i] ? t.chunk.getSection(i) : s.blocks();
        }
        t.bare = m.bare;
        t.own = m.own;
        t.stood = m.stood;
        t.bareChunk = new LevelChunk(level, t.chunk.getPos(), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, blocks, null, null);
        if (t.split == null) {
            BARE_WAITING.add(t.chunk.getPos().toLong());
            // neighbours chosen before this one came
            int[] touched = t.bare.comes().clone();
            for (int i = 0; i < touched.length; i++) touched[i] |= t.bare.goes()[i];
            again(t, touched, true);
        } else {
            // the flash was here since: only what it touched is built again, and the older picture stays till then
            int[] touched = new int[blocks.length];
            for (int i = 0; i < blocks.length; i++) touched[i] = changed(was.getSection(i), blocks[i]) | (SectionMarks.sameBiomes(was.getSection(i).getBiomes(), blocks[i].getBiomes()) ? 0 : SectionMarks.SELF);
            sides(t);
            again(t, touched, true);
        }
        make(level, t);
    }

    /** Which sections of the chunk have two pictures, and which the blow changes, its own work and the neighbours'. */
    private static void sides(Twin t) {
        boolean[] split = new boolean[t.sections.length], moved = new boolean[split.length];
        ChunkPos at = t.chunk.getPos();
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n.bare == null) continue;
            reach(n.bare.comes(), -dx, -dz, split);
            reach(n.bare.goes(), -dx, -dz, moved);
        }
        t.split = split;
        t.moved = moved;
    }

    private static boolean ripeBare(Twin t, long now) {
        if (now - t.since > (t.timed ? Math.min(LONELY, (t.wave - t.since) / 4) : LONELY)) return true;
        ChunkPos at = t.chunk.getPos();
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n.bare == null) return false;
        }
        return true;
    }

    private static void planBare(Twin t) {
        sides(t);
        for (int i = 0; i < t.split.length; i++) if (t.split[i] && t.moved[i]) BARE_TODO.add(section(t, i));
    }

    /** The bare pictures that {@code touched} of this chunk reaches are built again; {@code other}: its bare picture is another, and with it which sections have two. */
    private static void again(Twin t, int[] touched, boolean other) {
        ChunkPos at = t.chunk.getPos();
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n.split == null || n.stage != STANDS) continue;
            boolean[] theirs = new boolean[n.sections.length];
            reach(touched, dx, dz, theirs);
            if (other) sides(n);
            for (int i = 0; i < theirs.length; i++) if (theirs[i] && n.split[i] && n.moved[i]) BARE_TODO.add(section(n, i));
        }
    }

    /**
     * What the flash did to the chunks since their pictures were made: charred faces are drawn into a section's mesh, so one built before them would show clean walls when the wave comes;
     * burnt plants and scorched ground change the bare picture.
     */
    private static void look(ClientLevel level, long until) {
        looked = level.getGameTime();
        List<Twin> all = new ArrayList<>(TWINS.values());
        // the flash changes all of them within a few ticks: those the wave reaches first are made anew first
        if (burst != null) all.sort(java.util.Comparator.comparingLong(t -> t.timed ? t.due : Long.MAX_VALUE));
        for (Twin t : all) {
            if (t.arrived) {
                // nobody has shown them
                if (t.stage != WHOLE && looked > t.due + AT_LAST) whole(t);
                continue;
            }
            LevelChunk live = live(level, t);
            if (live == null) continue;
            if (t.stage != STANDS) continue;
            if (!t.burnt.isEmpty() && System.nanoTime() - t.held > HOLDS) release(t);
            FlashMarks marks = marks(t);
            if (marks != t.marks) {
                FlashMarks was = t.marks;
                t.marks = marks;
                if (was == null || marks == null || !marks.looks(was)) marked(t, was);
            }
            if (t.gone == null) continue;
            boolean first = t.colours == null;
            if (first) t.colours = biomes(t.sections.length);
            LevelChunk burnt = BurntAhead.blocks(t.chunk.getPos().x, t.chunk.getPos().z, t.strike);
            for (int i = 0; i < t.colours.length; i++) {
                PalettedContainerRO<Holder<Biome>> now = (burnt == null ? live : burnt).getSection(i).getBiomes(), was = t.colours[i];
                if (was == now) continue;
                t.colours[i] = now;
                // burnt as foreseen they are others and yet the same
                if (!first && !SectionMarks.sameBiomes(was, now)) t.stale = true;
            }
            // the rest at the next look
            if (System.nanoTime() < until) make(level, t);
        }
    }

    /** Sections with new marks are built again, as are those beside a mark on the edge; what was built without them stays till then. */
    private static void marked(Twin t, @Nullable FlashMarks was) {
        ChunkPos at = t.chunk.getPos();
        // other marks than foreseen, or none after all: what lacks the new ones and what has the old ones
        int[] touched = was != null ? FlashMarksClient.of(FlashMarksClient.apart(t.marks == null ? FlashMarks.EMPTY : t.marks, was), t.chunk.getMinSection(), t.sections.length)
                : t.marks == FlashMarksClient.of(at.toLong()) ? FlashMarksClient.touched(at.toLong(), t.chunk.getMinSection(), t.sections.length)
                : FlashMarksClient.of(FlashMarksClient.round(t.marks), t.chunk.getMinSection(), t.sections.length);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Twin n = twin(at.x + dx, at.z + dz);
            if (n == null || n.chosen == null || n.stage != STANDS) continue;
            boolean[] theirs = new boolean[n.sections.length];
            reach(touched, dx, dz, theirs);
            for (int i = 0; i < theirs.length; i++) if (theirs[i] && n.chosen[i]) TODO.add(section(n, i));
        }
        again(t, touched, false);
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

    /**
     * A whole chunk came from the server. Its ruins, as foreseen or, once its wave is due, otherwise: their sections may be shown from the store. Before that it is some other change, the
     * flash's as a rule: taken for the ruins it ended the building ahead of a whole view a second after the burst.
     */
    public static void arrived(LevelChunk chunk) {
        Twin t = twin(chunk.getPos().x, chunk.getPos().z);
        if (t == null || builder == null || world == null) return;
        boolean[] real = new boolean[t.real.length];
        boolean all = true;
        for (int i = 0; i < real.length; i++) all &= real[i] = same(chunk.getSection(i), t.chunk.getSection(i));
        if (!ruins(all, t.timed, t.due, world.getGameTime(), !all && t.stage == STANDS && stands(chunk.getSections(), t.chunk.getSections(), t.gone))) {
            t.stale = true;
            return;
        }
        System.arraycopy(real, 0, t.real, 0, real.length);
        if (!t.arrived) for (int i = 0; i < real.length; i++) {
            if (!builder.incoming$holds(section(t, i))) continue;
            if (real[i]) matched++;
            else differed++;
        }
        t.arrived = true;
        news = System.nanoTime();
        if (!t.awaited || t.stage == WHOLE) whole(t);
    }

    /** Whether a whole chunk is the ruins: {@code all} its blocks are as foreseen, or it is time for them and what the wave takes no longer {@code stands}: the flash's work may come late. */
    static boolean ruins(boolean all, boolean timed, long due, long now, boolean stands) {
        return timed && (all || now >= due - EARLY && !stands);
    }

    /** Whole chunks that came with their houses standing after the blow, and single blocks, for the log. */
    static int late, lateBlocks;
    /** So long after its wave the ruins of a chunk have come as a rule, ticks: only what is late then is asked for, and once more after as long again. */
    private static final int LONG = ChunkDelivery.UNSEEN_LIMIT + ChunkDelivery.READY_LIMIT;

    /**
     * A whole chunk was just read from the server, before anything is drawn of it. The server holds one back for its light and for the player's sake, up to {@code ChunkDelivery.UNSEEN_LIMIT}: what
     * the flash did to a chunk may come when pieces stand in the place of its houses already, and the houses stand in it. They are taken out again as the blow or the front did, or they would be
     * drawn among their own rubble till the ruins come, and over a slow line that is as long as the line takes. Only the server knows whether they come at all: it is asked ({@link #ask}), and what it
     * says to stand is shown ({@link #stand}).
     *
     * @return true: it was such a one, and not the ruins
     */
    public static boolean late(LevelChunk chunk, @Nullable ClientboundLevelChunkWithLightPacket packet) {
        anew(chunk.getPos());
        Twin t = twin(chunk.getPos().x, chunk.getPos().z);
        if (t == null || packet == null || t.stage == STANDS || t.arrived || t.kept || world == null) return false;
        // of one that was not built ahead nobody knows what pieces take ({@link #take})
        if (t.gone == null ? t.stage != WHOLE || !houses(chunk.getSections(), t.chunk.getSections()) : !stands(chunk.getSections(), t.chunk.getSections(), t.gone)) return false;
        HIDDEN.put(chunk.getPos().toLong(), new Said(world, packet, t.due + LONG + 1, t.strike));
        if (t.stage == BARE) fell(chunk.getSections(), t.chunk.getSections(), t.gone);
        else for (int i = 0; i < t.sections.length; i++) {
            LevelChunkSection then = t.chunk.getSection(i);
            if (!same(chunk.getSection(i), then)) chunk.getSections()[i] = WaveFalls.ruined(then, then.getBiomes());
        }
        WaveFalls.unhoused(chunk);
        late++;
        return true;
    }

    /** The chunk came whole once more, or left: what was said of it before counts no more. */
    public static void anew(ChunkPos at) {
        HIDDEN.remove(at.toLong());
    }

    /** The client has changed this chunk by itself: what it holds is not what the server sent. */
    public static boolean ours(int x, int z) {
        Twin t = twin(x, z);
        return t != null && t.stage != STANDS || HIDDEN.containsKey(ChunkPos.asLong(x, z));
    }

    /** The server told of one block, be it what stands there already. */
    public static void told(BlockPos pos, BlockState state) {
        Said said = HIDDEN.isEmpty() ? null : HIDDEN.get(ChunkPos.asLong(pos));
        if (said == null || said.chunk == null) return;
        said.since.remove(pos);
        said.since.put(pos.immutable(), state);
    }

    /** The client has just changed its chunk by itself, before the server did; that it ever will is not sure. */
    private static void lost(Twin t) {
        long key = t.chunk.getPos().toLong();
        if (world != null && !t.arrived && !t.kept && !HIDDEN.containsKey(key)) HIDDEN.put(key, new Said(world, null, t.due + LONG + 1, t.strike));
    }

    /** No ruins came for these, as on a claim, or not yet, or nobody waits for them any more. */
    private static void ask(ClientLevel level) {
        HIDDEN.values().removeIf(said -> said.level != level);
        long now = level.getGameTime();
        List<Long> hidden = new ArrayList<>(), lost = new ArrayList<>();
        for (var e : HIDDEN.long2ObjectEntrySet()) {
            Said said = e.getValue();
            if (hidden.size() + lost.size() >= C2S.ChunksAsked.MAX) break;
            if (!asks(now, said.from, said.owed, said.asked)) continue;
            said.asked = now;
            (said.chunk == null ? lost : hidden).add(e.getLongKey());
        }
        if (hidden.size() + lost.size() > 0 && Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new C2S.ChunksAsked(hidden, lost));
    }

    static boolean asks(long now, long from, boolean owed, long asked) {
        return (owed || now >= from) && (asked == Long.MIN_VALUE || now - asked >= LONG);
    }

    /** The server has nothing more to say of these: what it said holds, rather than stand unseen. It is read again as any chunk is. */
    static void stand(long[] chunks) {
        ClientLevel level = Minecraft.getInstance().level;
        var from = Minecraft.getInstance().getConnection();
        for (long key : chunks) {
            // meanwhile it came anew, or left
            Twin t = twin(ChunkPos.getX(key), ChunkPos.getZ(key));
            Said said = HIDDEN.remove(key);
            if (said == null) continue;
            WaveFalls.stays(key);
            // what comes next is not to be hidden either
            if (t != null && said.strike == t.strike) t.kept = true;
            if (said.chunk == null || said.level != level || from == null || level.getChunkSource().getChunk(said.chunk.getX(), said.chunk.getZ(), false) == null) continue;
            from.handleLevelChunkWithLight(said.chunk);
            said.since.forEach((pos, state) -> level.setServerVerifiedBlockState(pos, state, Block.UPDATE_ALL | Block.UPDATE_KNOWN_SHAPE));
        }
    }

    /** How the chunks lost what pieces took, for the log: sections put in as they were made ahead, those of them that something had changed since and in how many blocks, and sections with nothing made ahead. */
    static final class Blown {
        int ahead, changed, blocks, atOnce;

        void add(Blown one) {
            ahead += one.ahead;
            changed += one.changed;
            blocks += one.blocks;
            atOnce += one.atOnce;
        }

        @Override
        public String toString() {
            return "sections ready ahead " + ahead + ", of them changed since " + changed + " in " + blocks + " blocks, made at once " + atOnce;
        }
    }

    static final Blown BLOWN = new Blown();

    /**
     * What pieces take leaves the client's sections, hundreds of chunks within a second: those made ahead are put in, and only what is not as it was when they were made is done now, block by block.
     * The flash changes the ground of a whole city in the tick before, some blocks a chunk: for their sake all of a house was taken down by single blocks.
     *
     * @param own   made ahead, from {@code stood}; both null: not yet
     */
    static Blown apply(LevelChunkSection[] live, @Nullable LevelChunkSection @Nullable [] own, @Nullable PalettedContainer<BlockState> @Nullable [] stood, LevelChunkSection[] ruin, @Nullable BitSet[] gone) {
        Blown out = new Blown();
        for (int i = 0; i < gone.length; i++) {
            if (gone[i] == null) continue;
            if (own == null || own[i] == null || stood[i] == null) {
                // nothing was to go from it, and nothing has changed
                if (stood != null && stood[i] != null && SectionMarks.blocks(stood[i], live[i].getStates()) == 0) continue;
                out.atOnce++;
                fell(live[i], ruin[i], gone[i]);
                continue;
            }
            LevelChunkSection now = live[i], ready = own[i], then = ruin[i];
            BitSet taken = gone[i];
            int blocks = SectionMarks.differ(stood[i], now.getStates(), c -> {
                BlockState stands = now.getBlockState(c & 15, c >> 8, c >> 4 & 15);
                ready.setBlockState(c & 15, c >> 8, c >> 4 & 15, taken.get(c) ? Bare.after(stands, then.getBlockState(c & 15, c >> 8, c >> 4 & 15), true) : stands, false);
            });
            out.ahead++;
            if (blocks > 0) out.changed++;
            out.blocks += blocks;
            live[i] = ready;
        }
        return out;
    }

    /** What pieces take leaves these sections. */
    static void fell(LevelChunkSection[] live, LevelChunkSection[] ruin, @Nullable BitSet[] gone) {
        for (int i = 0; i < gone.length; i++) if (gone[i] != null) fell(live[i], ruin[i], gone[i]);
    }

    private static void fell(LevelChunkSection now, LevelChunkSection then, BitSet gone) {
        for (int c = gone.nextSetBit(0); c >= 0; c = gone.nextSetBit(c + 1)) {
            BlockState stood = now.getBlockState(c & 15, c >> 8, c >> 4 & 15), left = Bare.after(stood, then.getBlockState(c & 15, c >> 8, c >> 4 & 15), true);
            if (stood != left) now.setBlockState(c & 15, c >> 8, c >> 4 & 15, left, false);
        }
    }

    /** Most of what pieces take is still in these sections. */
    static boolean stands(LevelChunkSection[] live, LevelChunkSection[] ruin, @Nullable BitSet @Nullable [] gone) {
        if (gone == null) return false;
        int still = 0, all = 0;
        for (BitSet g : gone) if (g != null) all += g.cardinality();
        int left = all;
        for (int i = 0; i < gone.length; i++) {
            if (gone[i] == null) continue;
            LevelChunkSection now = live[i], then = ruin[i];
            for (int c = gone[i].nextSetBit(0); c >= 0; c = gone[i].nextSetBit(c + 1)) {
                // hundreds of chunks with some thousands of such cells come within a second: no further than the answer
                if (still * 2 > all || (still + left) * 2 <= all) return still * 2 > all;
                left--;
                BlockState b = now.getBlockState(c & 15, c >> 8, c >> 4 & 15);
                if (!b.isAir() && b != then.getBlockState(c & 15, c >> 8, c >> 4 & 15)) still++;
            }
        }
        return still * 2 > all;
    }

    /** {@link WaveFalls} shows the chunk's ruins when their moment is there; until then what comes from the server is not drawn. */
    static void await(int x, int z, int strike, boolean awaited) {
        Twin t = of(x, z, strike);
        if (t == null) return;
        t.awaited = awaited;
        if (!awaited) release(t);
        if (!awaited && t.arrived && t.stage != WHOLE) whole(t);
    }

    /**
     * The blow: what falls leaves the client's chunk, and what is new in the ruins is still to come. False: there is no such picture of this chunk, or nothing is new in it: its ruins
     * may be shown at once.
     */
    static boolean blow(ClientLevel level, int x, int z, int strike) {
        Twin t = of(x, z, strike);
        LevelChunk live = t == null ? null : live(level, t);
        if (live == null || t.bare == null || t.gone == null || t.stage != STANDS) return false;
        last(t);
        sides(t);
        boolean two = false;
        for (boolean s : t.split) two |= s;
        if (!two) return false;
        t.stage = BARE;
        lost(t);
        // its ruins may be here already
        if (!t.arrived) {
            LevelChunkSection[] was = live.getSections().clone();
            BLOWN.add(apply(live.getSections(), t.own, t.stood, t.chunk.getSections(), t.gone));
            for (int i = 0; i < was.length; i++) {
                LevelChunkSection now = live.getSection(i);
                // the flash has given the ground other colours since
                if (now == was[i] || now.getBiomes() == was[i].getBiomes()) continue;
                if (now instanceof SectionBiomes ready) ready.incoming$biomes(was[i].getBiomes());
                else live.getSections()[i] = new LevelChunkSection(now.getStates(), was[i].getBiomes());
            }
        }
        t.own = null;
        t.stood = null;
        for (int i = 0; i < t.moved.length; i++) if (t.moved[i]) t.burnt.add(section(t, i));
        release(t);
        return true;
    }

    /** Of a chunk that came too late to be built ahead: it becomes the ruins the far picture has, or those that came for it and are not cut yet. Whether they hold is asked of the server ({@link #ask}). */
    static boolean take(ClientLevel level, LevelChunk live, S2C.RuinAhead packet, int strike, List<LodSections.Section> sections) {
        ChunkPos at = live.getPos();
        Twin t = twin(at.x, at.z);
        // another strike's ruins came after these, or the server has said that the houses stay
        if (builder == null || t != null && (t.strike != strike || t.kept)) return false;
        LevelChunkSection[] ruin = t != null ? t.chunk.getSections() : left(live.getSections(), live.getMinSection(), sections);
        if (!houses(live.getSections(), ruin)) return false;
        if (t == null) {
            put(level, new Got(packet, sections, System.nanoTime()));
            t = of(at.x, at.z, strike);
            if (t == null) return false;
            for (int i = 0; i < ruin.length && ruin[i] == live.getSection(i); i++) t.chunk.getSections()[i] = WaveFalls.ruined(ruin[i], ruin[i].getBiomes());
        }
        t.arrived = false;
        for (int i = 0; i < t.sections.length; i++) {
            LevelChunkSection then = t.chunk.getSection(i);
            if (same(live.getSection(i), then)) continue;
            live.getSections()[i] = WaveFalls.ruined(then, then.getBiomes());
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) dirty(SectionPos.asLong(at.x + dx, live.getMinSection() + i + dy, at.z + dz));
        }
        whole(t);
        return true;
    }

    /** Fewer blocks than this that the ruins lack are no house (est.): the chunk came with its ruins, a little other than foreseen. */
    private static final int HOUSE = 100;

    /** A chunk as the far picture's copy leaves it: one from the disk begins a little below what changes, and under that all stands as it is. Null: only air. */
    static @Nullable LevelChunkSection[] left(LevelChunkSection[] live, int lowest, List<LodSections.Section> copy) {
        LevelChunkSection[] out = new LevelChunkSection[live.length];
        int from = live.length;
        for (LodSections.Section s : copy) {
            int i = s.y() - lowest;
            if (i < 0 || i >= out.length) continue;
            out[i] = s.blocks();
            from = Math.min(from, i);
        }
        System.arraycopy(live, 0, out, 0, from);
        return out;
    }

    /** {@code ruin}: null, only air. */
    static boolean houses(LevelChunkSection[] live, @Nullable LevelChunkSection[] ruin) {
        int still = 0;
        for (int i = 0; i < live.length; i++) {
            if (live[i].hasOnlyAir() || ruin[i] != null && changed(live[i], ruin[i]) == 0) continue;
            for (int c = 0; c < 4096; c++) if (!live[i].getBlockState(c & 15, c >> 8, c >> 4 & 15).isAir() && (ruin[i] == null || ruin[i].getBlockState(c & 15, c >> 8, c >> 4 & 15).isAir()) && ++still >= HOUSE) return true;
        }
        return false;
    }

    /** The front has passed: the chunk's ruins are in the client's world, and are seen. */
    static void whole(int x, int z, int strike) {
        Twin t = of(x, z, strike);
        if (t != null) whole(t);
    }

    /** Nobody looks at the chunk from now on ({@link #look}), and the flash may have marked it otherwise than foreseen a moment ago. The ruins, once here, brought marks of their own. */
    private static void last(Twin t) {
        if (!t.arrived) t.marks = marks(t);
    }

    private static void whole(Twin t) {
        int was = t.stage;
        if (was == STANDS) last(t);
        t.stage = WHOLE;
        release(t);
        lost(t);
        java.util.Arrays.fill(t.real, true);
        LevelChunk live = world == null ? null : live(world, t);
        if (live == null) return;
        for (int i = 0; i < t.real.length; i++) {
            t.real[i] = same(live.getSection(i), t.chunk.getSection(i));
            boolean changes = was == BARE ? t.split[i] : was == STANDS && (t.chosen != null ? t.chosen[i] : builder.incoming$holds(section(t, i)));
            if (!changes && !(t.real[i] && builder.incoming$holds(section(t, i)))) continue;
            // the bare picture was shown here; if this one is not ready it is built from the world, and what the light still brings is drawn
            SHOWN.remove(section(t, i));
            LATER.remove(section(t, i));
            MARKED.remove(section(t, i));
            dirty(section(t, i));
        }
        ChunkPos at = t.chunk.getPos();
        for (long s : t.owed.toLongArray()) {
            // its own chunk's moment may be still to come
            if (!later(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s), at.x, SectionPos.y(s), at.z)) dirty(s);
        }
        t.owed.clear();
    }

    /** For the lab: the ruins themselves are here, nothing older comes after them. */
    public static boolean delivered(int x, int z) {
        Twin t = twin(x, z);
        return t != null && t.arrived;
    }

    /** Whether the chunk's ruins came from the server. */
    static boolean delivered(int x, int z, int strike) {
        Twin t = of(x, z, strike);
        return t != null && t.arrived;
    }

    /**
     * Whether a finished section may take the place of the one drawn now: its moment is there, and the world's own blocks are still the same (more may have fallen since).
     *
     * @param bare the picture between the blow and the front, where the section has two
     */
    public static boolean due(int x, int y, int z, boolean bare) {
        Twin t = twin(x, z);
        LevelChunk live = t == null || world == null ? null : live(world, t);
        int i = live == null ? -1 : y - t.chunk.getMinSection();
        if (i < 0 || i >= t.sections.length || bare != (t.stage == BARE && t.split[i]) || t.stage == STANDS) return false;
        return same(live.getSection(i), t.chunk.getSection(i)) || bare && same(live.getSection(i), t.bareChunk.getSection(i));
    }

    private static boolean came(int x, int y, int z) {
        Twin t = twin(x, z);
        int i = t == null ? -1 : y - t.chunk.getMinSection();
        return i >= 0 && i < t.real.length && t.real[i];
    }

    /** A finished section was shown. One built before the flash had marked its chunk is drawn anew as soon as may be. */
    public static void shown(long section, Source of) {
        BurntAhead.brought(section, of.twin.strike);
        SHOWN.add(section);
        // or built with marks that were foreseen otherwise, and the wave came before it was built again
        boolean clean = !of.bare && FlashMarksClient.of(of.twin.chunk.getPos().toLong()) != null && (of.marks == null || of.twin.marks != null && !of.twin.marks.looks(of.marks));
        if (clean) {
            LATER.putAndMoveToFirst(section, System.nanoTime());
            MARKED.add(section);
            return;
        }
        // what marked it was what this picture shows
        MARKED.remove(section);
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
        Twin from = twin(fromX, fromZ);
        if (from.awaited && from.stage != WHOLE) {
            from.owed.add(s);
            if (builder != null) builder.incoming$stale(x, y, z);
            return true;
        }
        if (!SHOWN.contains(s)) {
            if (builder == null || !builder.incoming$holds(s) || due(x, y, z, false) || due(x, y, z, true)) return false;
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
        Twin own = twin(cx, cz);
        if (own != null) {
            own.stale = true;
            backAgain(own, pos);
        }
        for (int x = pos.getX() - 1 >> 4; x <= pos.getX() + 1 >> 4; x++) for (int z = pos.getZ() - 1 >> 4; z <= pos.getZ() + 1 >> 4; z++) {
            for (int y = pos.getY() - 1 >> 4; y <= pos.getY() + 1 >> 4; y++) outdated(x, y, z, cx, cz);
        }
    }

    /**
     * The same as {@link #late} for one block the server changes where a piece has taken it: the blackout runs ahead of the wave, and the lamps it put out hung in the air where their mast had been.
     * Once the wave is due here a change may be the ruins' own.
     */
    private static void backAgain(Twin t, BlockPos pos) {
        int i = SectionPos.blockToSectionCoord(pos.getY()) - t.chunk.getMinSection();
        if (world == null || t.stage == STANDS || t.arrived || t.stage == WHOLE && world.getGameTime() >= t.due || t.gone == null || i < 0 || i >= t.gone.length || t.gone[i] == null || !t.gone[i].get(Bare.cell(pos.getX(), pos.getY(), pos.getZ()))) return;
        LevelChunk live = live(world, t);
        if (live == null) return;
        int x = pos.getX() & 15, y = pos.getY() & 15, z = pos.getZ() & 15;
        BlockState now = live.getSection(i).getBlockState(x, y, z), left = left(t, i, Bare.cell(x, y, z), now);
        if (now == left) return;
        live.getSection(i).setBlockState(x, y, z, left, false);
        lateBlocks++;
    }

    /** What stands where a piece has taken the block already, though the server says {@code now}. */
    private static BlockState left(Twin t, int i, int cell, BlockState now) {
        BlockState ruin = t.chunk.getSection(i).getBlockState(cell & 15, cell >> 8, cell >> 4 & 15);
        return t.stage == BARE ? Bare.after(now, ruin, true) : ruin;
    }

    /** Which of a chunk's blocks the flash may change, once the client has changed that chunk by itself; {@code cell} by its place in the section. The same law as {@link #backAgain}. */
    interface Stays {
        BlockState at(int section, int cell, BlockState now);
    }

    /** Null: it is not known, or all is written down for the server's answer ({@link #told}); then block by block. */
    @Nullable
    static Stays stays(int x, int z) {
        Twin t = twin(x, z);
        Said said = HIDDEN.get(ChunkPos.asLong(x, z));
        if (t == null || world == null || said != null && said.chunk != null) return null;
        boolean theirs = t.arrived || t.gone == null || t.stage == WHOLE && world.getGameTime() >= t.due;
        return (i, cell, now) -> {
            if (theirs || i >= t.gone.length || t.gone[i] == null || !t.gone[i].get(cell)) return now;
            BlockState left = left(t, i, cell, now);
            if (left != now) lateBlocks++;
            return left;
        };
    }

    /** Something changed in chunk {@code fromX, fromZ} that was not foreseen; where its ruins are still to come it does not count, they bring their own blocks. */
    private static void outdated(int x, int y, int z, int fromX, int fromZ) {
        Twin from = twin(fromX, fromZ), t = twin(x, z);
        if (t == null || from != null && !from.arrived) return;
        int i = y - t.chunk.getMinSection();
        if (i >= 0 && i < t.sections.length) forget(t, i);
    }
}
