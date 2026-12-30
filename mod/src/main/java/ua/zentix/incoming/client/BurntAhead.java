package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.longs.Long2LongLinkedOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.nuclear.FlashMarksClient;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.nuclear.world.RuinPlan;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * The land as the flash of a missile in flight will leave it, chunk by chunk as the server foresees it ({@link S2C.BurnAhead}): the sections it changes are built while there is time and wait beside those of
 * the ruins ({@link RuinsAhead}), which are made with it too. When the flash has burnt a chunk just so, its sections are asked for as always and are there; hundreds of them went to the builders in the frames of the burst before.
 * <p>
 * A finished section is good as long as nobody but the flash asks to draw it anew ({@link #asked}): the renderer is told of every change in and round a section, so nothing has to be compared at the flash.
 * Render thread, but for {@link #accept}.
 */
public final class BurntAhead {
    /** A chunk's sections are chosen so long after the last news of it or round it, ns: the server tells of a view within seconds. */
    private static final long RESTS = 1_500_000_000L;
    /** So long after the burst nothing foreseen comes any more, ticks: what was shown with it is drawn as it is. */
    private static final int LAST = 60;
    /** So long after it sections nobody has looked at are kept, ticks. */
    private static final int KEPT = 600;

    /** One chunk. */
    static final class Foreseen {
        final S2C.BurnAhead told;
        /** The chunk burnt, and what that changes by section ({@link SectionMarks#bit}); null: to be made. */
        @Nullable
        private LevelChunk chunk;
        private int @Nullable [] masks;
        /** The flash has burnt it so. */
        private boolean came;
        /** What marks it had before those of its ruins ({@link #ruined}). */
        @Nullable
        private FlashMarks before;

        Foreseen(S2C.BurnAhead told) {
            this.told = told;
        }

        /** The flash is still to come here. */
        boolean waits() {
            return told.flash() && !came;
        }
    }

    private static final ConcurrentLinkedQueue<S2C.BurnAhead> GOT = new ConcurrentLinkedQueue<>();
    private static final Long2ObjectOpenHashMap<Foreseen> ALL = new Long2ObjectOpenHashMap<>();
    /** Chunks whose sections are to be chosen, and since when; the sections to build. */
    private static final Long2LongLinkedOpenHashMap WAITING = new Long2LongLinkedOpenHashMap();
    private static final LongLinkedOpenHashSet TODO = new LongLinkedOpenHashSet();
    /** Sections shown from here: burnt round them too, though that may be still to come. */
    private static final LongOpenHashSet SHOWN = new LongOpenHashSet();
    /** Grows with every change of what a section was built from. */
    private static final Long2LongLinkedOpenHashMap VERSION = new Long2LongLinkedOpenHashMap();
    /** The flash itself is asking. */
    private static boolean flash;
    /** Something has burnt since the last frame that was not foreseen. */
    private static boolean strange;
    private static long last;
    /** For the log: chunks foreseen, those the flash burnt so, and otherwise. */
    private static int foreseen, same, other;

    private BurntAhead() {}

    /** Network thread. */
    static void accept(S2C.BurnAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null && RuinsAhead.works() && level.dimension().location().equals(p.dimension())) GOT.add(p);
    }

    @Nullable
    static Foreseen at(int x, int z) {
        return ALL.isEmpty() ? null : ALL.get(ChunkPos.asLong(x, z));
    }

    /** The chunk as the flash will leave it; null: the world's own is so, or nobody knows. */
    @Nullable
    static LevelChunk chunk(int x, int z) {
        Foreseen f = at(x, z);
        return f == null || !f.waits() || !made(f) ? null : f.chunk;
    }

    /** The marks a picture made ahead has: of the ruins, or of the flash. Null: those the chunk has. */
    @Nullable
    static FlashMarks marks(long chunk, boolean ruined) {
        Foreseen f = ALL.get(chunk);
        return f == null ? null : ruined ? f.told.ruined() : f.waits() ? f.told.burnt().marks() : null;
    }

    private static boolean made(Foreseen f) {
        if (f.chunk != null) return true;
        ClientLevel level = Minecraft.getInstance().level;
        LevelChunk live = level == null ? null : level.getChunkSource().getChunk(ChunkPos.getX(f.told.chunk()), ChunkPos.getZ(f.told.chunk()), false);
        if (live == null) return false;
        S2C.FlashBurnt p = f.told.burnt();
        BurntChunk burnt = BurntChunk.of(live, p, level.registryAccess().registryOrThrow(Registries.BIOME));
        LevelChunkSection[] sections = live.getSections().clone();
        int[] masks = burnt.masks().clone();
        PalettedContainer<BlockState>[] blocks = RuinsAhead.containers(sections.length);
        for (int i = 0; i < blocks.length; i++) if (burnt.own()[i] != null) blocks[i] = burnt.own()[i].getStates();
        for (int c : burnt.left()) {
            int i = RuinPlan.sectionOf(c);
            if (blocks[i] == null) blocks[i] = WaveFalls.own(burnt.stood()[i]);
            blocks[i].getAndSetUnchecked(c & 15, c >> 8 & 15, c >> 4 & 15, p.states().get(RuinPlan.state(c)));
            masks[i] |= SectionMarks.around(c & 0xFFF);
        }
        for (int i = 0; i < sections.length; i++) {
            var colours = burnt.colours() == null ? null : burnt.colours()[i];
            if (blocks[i] != null || colours != null) sections[i] = new LevelChunkSection(blocks[i] != null ? blocks[i] : WaveFalls.own(sections[i].getStates()), colours != null ? colours : sections[i].getBiomes());
            if (colours != null) masks[i] |= SectionMarks.COLOURS;
        }
        f.chunk = new LevelChunk(level, live.getPos(), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, sections, null, null);
        f.masks = masks;
        return true;
    }

    /** Once a frame, before {@link RuinsAhead} starts what is to be built. */
    static void frame(ClientLevel level, long until) {
        long now = System.nanoTime();
        for (S2C.BurnAhead p; (p = GOT.poll()) != null; ) {
            forget(p.chunk());
            ALL.put(p.chunk(), new Foreseen(p));
            foreseen++;
            round(p.chunk(), now);
        }
        if (ALL.isEmpty()) return;
        while (!WAITING.isEmpty() && System.nanoTime() < until) {
            long chunk = WAITING.firstLongKey();
            if (now - WAITING.get(chunk) < RESTS) break;
            WAITING.removeFirstLong();
            choose(level, ChunkPos.getX(chunk), ChunkPos.getZ(chunk));
        }
        long burst = RuinsAhead.burstAge(level);
        if (burst > LAST && last != level.getGameTime()) {
            last = level.getGameTime();
            // a claim, or a chunk that was changed: round it the land was shown as if it had burnt
            List.copyOf(ALL.values()).stream().filter(Foreseen::waits).filter(f -> f.told.strike() == RuinsAhead.burstStrike()).forEach(f -> gone(level, f));
            // out of view they waited so long
            if (burst > KEPT) for (Foreseen f : List.copyOf(ALL.values())) if (f.told.strike() == RuinsAhead.burstStrike() && !RuinsAhead.twins(f.told.chunk())) forget(f.told.chunk());
        }
    }

    /** All round a chunk is to be chosen anew. */
    private static void round(long chunk, long now) {
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            long c = ChunkPos.asLong(ChunkPos.getX(chunk) + dx, ChunkPos.getZ(chunk) + dz);
            if (ALL.containsKey(c)) WAITING.putAndMoveToLast(c, now);
        }
    }

    /** The sections the flash will change in this chunk, by itself or from the next one: the same law as {@link FlashBurn}'s. */
    private static void choose(ClientLevel level, int x, int z) {
        Foreseen own = at(x, z);
        if (own == null || !own.waits()) return;
        SectionMarks.Coloured coloured = new SectionMarks.Coloured(level);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Foreseen f = at(x + dx, z + dz);
            if (f == null || !f.waits() || !made(f)) continue;
            touched(level, f, coloured, s -> {
                if (SectionPos.x(s) == x && SectionPos.z(s) == z) TODO.add((long) s);
                return false;
            });
        }
    }

    /** Every section round the chunk that its burning changes; {@code to} is asked of each. */
    private static void touched(ClientLevel level, Foreseen f, SectionMarks.Coloured coloured, Predicate<Long> to) {
        int cx = ChunkPos.getX(f.told.chunk()), cz = ChunkPos.getZ(f.told.chunk()), low = level.getMinSection();
        LongOpenHashSet all = new LongOpenHashSet();
        boolean colours = false;
        for (int i = 0; i < f.masks.length; i++) {
            colours |= (f.masks[i] & SectionMarks.COLOURS) != 0;
            for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if ((f.masks[i] & SectionMarks.bit(dx, dy, dz)) != 0) all.add(SectionPos.asLong(cx + dx, low + i + dy, cz + dz));
            }
        }
        if (colours) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) for (int y = low; y < level.getMaxSection(); y++) {
            if (coloured.redrawn(cx + dx, y, cz + dz, dx == 0 && dz == 0)) all.add(SectionPos.asLong(cx + dx, y, cz + dz));
        }
        FlashMarksClient.rebuilt(cx, cz, f.told.burnt().marks(), (x, y, z) -> all.add(SectionPos.asLong(x, y, z)));
        for (long s : all) to.test(s);
    }

    /** The next section to build; {@link Long#MIN_VALUE}: none. */
    static long next() {
        while (!TODO.isEmpty()) {
            long s = TODO.removeFirstLong();
            Foreseen f = at(SectionPos.x(s), SectionPos.z(s));
            if (f != null && f.waits()) return s;
        }
        return Long.MIN_VALUE;
    }

    /** What a section built now is built from; null: nothing burns here. */
    @Nullable
    static RuinsAhead.Source source(int x, int y, int z, long order) {
        Foreseen f = at(x, z);
        if (f == null || !f.waits() || !made(f)) return null;
        long s = SectionPos.asLong(x, y, z), version = VERSION.get(s);
        return new RuinsAhead.Source(RuinsAhead.Picture.BURNT, () -> ALL.get(f.told.chunk()) == f && VERSION.get(s) == version, null, order);
    }

    /** What the server has just told of the flash. True: it is what was foreseen, and what was made with it is right. */
    static boolean came(S2C.FlashBurnt p) {
        Foreseen f = ALL.get(p.chunk());
        if (f == null || !f.waits()) {
            strange = true;
            return false;
        }
        if (alike(f.told.burnt(), p)) {
            same++;
            return f.came = true;
        }
        other++;
        strange = true;
        gone(Minecraft.getInstance().level, f);
        return false;
    }

    static boolean alike(S2C.FlashBurnt a, S2C.FlashBurnt b) {
        return Arrays.equals(a.cells(), b.cells()) && a.states().equals(b.states()) && Arrays.equals(a.levels(), b.levels()) && Arrays.equals(a.from(), b.from()) && FlashMarksClient.alike(a.marks(), b.marks());
    }

    /** The flash has burnt the chunk as foreseen, marks included, and it has the same marks still. */
    static boolean knew(long chunk, @Nullable FlashMarks now) {
        Foreseen f = ALL.get(chunk);
        return f != null && f.came && FlashMarksClient.alike(f.told.burnt().marks(), now == null ? FlashMarks.EMPTY : now);
    }

    /** It did not come as foreseen: what was built or shown with it is not right. */
    private static void gone(@Nullable ClientLevel level, Foreseen f) {
        ALL.remove(f.told.chunk());
        if (level == null || f.masks == null) return;
        touched(level, f, new SectionMarks.Coloured(level), s -> {
            drop(s);
            if (SHOWN.remove((long) s)) RuinsAhead.dirty(s);
            return false;
        });
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) RuinsAhead.anotherFlash(ChunkPos.getX(f.told.chunk()) + dx, ChunkPos.getZ(f.told.chunk()) + dz);
    }

    /** Whether a finished section may be shown: its land has burnt as foreseen, and round it every house stands still. */
    public static boolean due(int x, int z) {
        Foreseen own = at(x, z);
        if (own == null || !own.came) return false;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (RuinsAhead.blown(x + dx, z + dz)) return false;
        return true;
    }

    static void shown(long section) {
        SHOWN.add(section);
    }

    /** What the flash asks to be drawn. A section shown with the burnt land round it has this already. */
    static void flash(Runnable marks) {
        flash = true;
        try {
            marks.run();
        } finally {
            flash = strange = false;
        }
    }

    static boolean has(long section) {
        return !strange && !SHOWN.isEmpty() && SHOWN.contains(section);
    }

    /** The renderer is asked to draw a section anew: for anything but the flash what waits for it is no longer right. */
    public static void asked(int x, int y, int z) {
        if (flash || ALL.isEmpty()) return;
        long s = SectionPos.asLong(x, y, z);
        SHOWN.remove(s);
        drop(s);
        // blocks or light changed in it: while there is time, once more
        Foreseen f = at(x, z);
        if (f == null || !f.waits()) return;
        f.chunk = null;
        WAITING.putAndMoveToLast(ChunkPos.asLong(x, z), System.nanoTime());
    }

    private static void drop(long s) {
        VERSION.addTo(s, 1);
        TODO.remove(s);
        RuinsAhead.forgetBurnt(s);
    }

    /** The chunk's ruins are shown: its marks are theirs, as the server will say in a moment. {@code to}: gets the sections that have others. */
    static void ruined(long chunk, FlashMarksClient.Sections to) {
        Foreseen f = ALL.get(chunk);
        // the flash was not told of, or not as foreseen: the ruins may have other marks too
        if (f == null || f.waits() || f.before != null) return;
        FlashMarks now = FlashMarksClient.of(chunk);
        f.before = now == null ? FlashMarks.EMPTY : now;
        if (!FlashMarksClient.alike(f.before, f.told.ruined())) FlashMarksClient.set(chunk, f.told.ruined(), to);
    }

    /** The houses stay after all. */
    static void stands(long chunk) {
        Foreseen f = ALL.remove(chunk);
        if (f == null || f.before == null || !FlashMarksClient.alike(f.told.ruined(), FlashMarksClient.of(chunk) == null ? FlashMarks.EMPTY : FlashMarksClient.of(chunk))) return;
        FlashMarksClient.set(chunk, f.before, (x, y, z) -> RuinsAhead.dirty(SectionPos.asLong(x, y, z)));
    }

    private static void forget(long chunk) {
        ALL.remove(chunk);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) for (int y = level.getMinSection(); y < level.getMaxSection(); y++) {
            long s = SectionPos.asLong(ChunkPos.getX(chunk) + dx, y, ChunkPos.getZ(chunk) + dz);
            if (RuinsAhead.holdsBurnt(s)) drop(s);
        }
    }

    /** The chunk left the client, or came anew. */
    static void left(ChunkPos at) {
        if (ALL.containsKey(at.toLong())) forget(at.toLong());
    }

    static void cancelled(List<Integer> strikes) {
        GOT.removeIf(p -> strikes.contains(p.strike()));
        for (Foreseen f : List.copyOf(ALL.values())) if (strikes.contains(f.told.strike())) forget(f.told.chunk());
    }

    static void clear() {
        GOT.clear();
        ALL.clear();
        WAITING.clear();
        TODO.clear();
        SHOWN.clear();
        strange = false;
        VERSION.clear();
        foreseen = same = other = 0;
    }

    static String describe() {
        return "burnt land foreseen " + foreseen + " chunks, came so " + same + ", otherwise " + other;
    }
}
