package ua.zentix.incoming.client;

import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.LevelChunkTicks;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.nuclear.FlashMarksClient;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.flash.FlashMarks;
import ua.zentix.incoming.util.Checks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.function.Predicate;

/**
 * The land a flash will burn, drawn while its missile flies. The server tells it chunk by chunk ({@link S2C.BurnAhead}); here the burnt chunk is made beside the client's own ({@link BurntChunk}), and
 * the sections the player looks at are built from it by the renderer's own builder, one after another, and wait. At the flash the server says what has burnt as it always does ({@link FlashBurn}), and
 * where that is what was foreseen the finished sections are shown: hundreds of them were built in the first second, by every core, with the picture waiting for them. The ruins behind the
 * wave ({@link RuinsAhead}) are drawn from the burnt land too, so the flash no longer outdates them.
 * <p>
 * Nothing here is ever taken on trust: the world is compared with what was foreseen, section by section ({@link #arrived}), and whatever marks a section to be drawn anew for any other reason
 * ends its picture ({@link #changed}). Render thread, but for {@link #accept} and {@link #ready}.
 */
public final class BurntAhead {
    /** Off: burnt land is built when it burns. */
    private static final boolean ON = !Checks.aheadOff;
    /** A chunk is drawn once its neighbours are told too, or after this, ns: one that does not burn is never told. */
    private static final long LONELY = 3_000_000_000L;
    /** A chunk something changes in is made anew no sooner than this after the last time, ns. */
    private static final long ANEW = 2_000_000_000L;
    /** Between two looks through all chunks, ns. */
    private static final long LOOK = 200_000_000L;
    /** A section beside burnt land whose own chunk still has not burnt is drawn as it is after this, ns: a claim, or a chunk the server is late with. */
    private static final long ALONE = 1_000_000_000L;
    /** No strike has this number. */
    private static final int NOBODY = Integer.MIN_VALUE;
    /** Chunks in the making at most. */
    private static final int MAKING = 16;
    /** So long after the burst what has not burnt by then does not, ns. */
    private static final long OVER = 10_000_000_000L;

    /** One chunk to burn. */
    private static final class Land {
        final S2C.FlashBurnt told;
        final int strike;
        final LevelChunk live;
        final long since = System.nanoTime();
        /** Read where the flash's own packet is read. */
        @Nullable
        volatile BurntChunk made;
        /** The chunk with that in it; null: not made yet. */
        @Nullable
        LevelChunk chunk;
        /** Sections, its own and neighbours', that look another way once it has burnt. */
        LongOpenHashSet reaches = new LongOpenHashSet();
        boolean making, stale = true, burnt;
        long at;

        Land(S2C.FlashBurnt told, int strike, LevelChunk live) {
            this.told = told;
            this.strike = strike;
            this.live = live;
        }

        boolean ready() {
            return chunk != null && !stale;
        }
    }

    /** What a section was built from; the later begun has the greater {@code order}. */
    public record Source(long section, int version, long order) implements RuinsAhead.Picture {
        @Override
        public boolean current() {
            return VERSION.get(section) == version;
        }
    }

    private record Made(Land land, @Nullable BurntChunk chunk, @Nullable LevelChunkSection @Nullable [] recoloured) {}

    private static final Map<Long, Land> LAND = new ConcurrentHashMap<>();
    private static final ConcurrentLinkedQueue<S2C.BurnAhead> GOT = new ConcurrentLinkedQueue<>();
    private static final List<S2C.BurnAhead> EARLY = new ArrayList<>();
    /** Of two missiles on their way to one place the word of the later one: it waits until the first has burst and is over, or is called off. In its place at once it left both with nothing ready. */
    static final Map<Long, S2C.BurnAhead> NEXT = new java.util.HashMap<>();
    private static final Finished<Made> MADE = new Finished<>();
    /** How often what was built of a section went out of date, and at which of these it was last given to the builder: what cannot be kept is not tried again and again. */
    private static final Long2IntOpenHashMap VERSION = new Long2IntOpenHashMap(), TRIED = new Long2IntOpenHashMap();
    /** Sections whose moment is there, and those shown so. */
    private static final LongOpenHashSet DUE = new LongOpenHashSet();
    /** By section the strike whose burnt land it shows, whose was built last, and whose word came for its neighbour while its own chunk is still to burn: its picture is of both. */
    private static final Long2IntOpenHashMap SHOWN = new Long2IntOpenHashMap(), BUILT = new Long2IntOpenHashMap(), WAITS = new Long2IntOpenHashMap();
    /** By strike when it burst, ns; its land is kept so long as {@link #OVER}. */
    private static final Int2LongOpenHashMap BURSTS = new Int2LongOpenHashMap();
    /** Strikes that are over: a word of theirs that waited, or came late over a slow line, would lie here for good and keep the next missile's out. */
    static final IntOpenHashSet PAST = new IntOpenHashSet();
    /** Chunks still to be looked through for sections to build, the nearest at the end. */
    private static final LongArrayList ROUND = new LongArrayList();
    private static int making;
    private static long order, looked;
    /** A section of ours is being started; one of ours is being marked. */
    private static boolean building, showing;
    /** For the log: chunks that burnt as foreseen and otherwise, sections shown as they were built, not marked a second time, and not ready. */
    private static int foreseen, otherwise, shown, once, late;
    /** Sections given to the builder, and finished ones that something else outdated. */
    private static int begun, lost;

    static {
        TRIED.defaultReturnValue(-1);
        for (var m : List.of(SHOWN, BUILT, WAITS)) m.defaultReturnValue(NOBODY);
    }

    private BurntAhead() {}

    /** Network thread. */
    static void accept(S2C.BurnAhead p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (ON && level != null && RuinsAhead.builds() && !Replay.active() && level.dimension().location().equals(p.dimension())) GOT.add(p);
    }

    /** What the flash makes of this chunk, if it was made in flight: nothing is left but to put it in. Any thread. */
    @Nullable
    static BurntChunk ready(S2C.FlashBurnt p) {
        Land land = LAND.get(p.chunk());
        BurntChunk made = land == null ? null : land.made;
        return made != null && same(p, land.told) ? made : null;
    }

    /** The same blocks and colours. */
    private static boolean same(S2C.FlashBurnt a, S2C.FlashBurnt b) {
        return Arrays.equals(a.cells(), b.cells()) && a.states().equals(b.states()) && Arrays.equals(a.levels(), b.levels()) && Arrays.equals(a.from(), b.from());
    }

    static boolean any() {
        return !LAND.isEmpty() || !GOT.isEmpty() || !EARLY.isEmpty();
    }

    static void clear() {
        NEXT.clear();
        // what stands on screen of a flash that has not come
        drop(l -> true);
        GOT.clear();
        EARLY.clear();
        MADE.drop();
        VERSION.clear();
        TRIED.clear();
        DUE.clear();
        SHOWN.clear();
        BUILT.clear();
        WAITS.clear();
        BURSTS.clear();
        PAST.clear();
        ROUND.clear();
        making = 0;
        looked = 0;
        foreseen = otherwise = shown = once = late = begun = lost = 0;
    }

    static void cancelled(List<Integer> strikes) {
        GOT.removeIf(p -> strikes.contains(p.strike()));
        EARLY.removeIf(p -> strikes.contains(p.strike()));
        NEXT.values().removeIf(p -> strikes.contains(p.strike()));
        letGo(l -> strikes.contains(l.strike));
    }

    static void burst(int strike) {
        BURSTS.put(strike, System.nanoTime());
    }

    /** These are over: whose word waited behind them has its turn. */
    private static void letGo(Predicate<Land> which) {
        drop(which);
        NEXT.entrySet().removeIf(e -> !LAND.containsKey(e.getKey()) && EARLY.add(e.getValue()));
    }

    /**
     * Whose land it is: the one launched first bursts first (est.).
     *
     * @param has   the word this place has
     * @param burst its burst was there: it keeps the place till that is over
     * @return which of the two it is to have; the other waits in {@code next}
     */
    static S2C.BurnAhead first(S2C.BurnAhead has, boolean burst, S2C.BurnAhead comes, Map<Long, S2C.BurnAhead> next) {
        if (has.strike() == comes.strike()) return comes;
        S2C.BurnAhead first = burst || has.strike() < comes.strike() ? has : comes;
        next.put(comes.land().chunk(), first == has ? comes : has);
        return first;
    }

    private static void drop(Predicate<Land> which) {
        List<Land> gone = new ArrayList<>();
        for (Land l : LAND.values()) if (which.test(l)) gone.add(l);
        if (gone.isEmpty()) return;
        LAND.values().removeAll(gone);
        // a neighbour's edge was drawn as if this one had burnt too: asked of all of them before any is forgotten
        LongOpenHashSet owed = new LongOpenHashSet();
        for (Land l : gone) if (!l.burnt) for (long s : l.reaches) if (SHOWN.containsKey(s)) owed.add(s);
        for (Land l : gone) for (long s : l.reaches) {
            SHOWN.remove(s);
            if (WAITS.remove(s) != NOBODY) owed.add(s);
            outdated(s);
        }
        // the world they lie in may be left
        if (RuinsAhead.here()) for (long s : owed) dirty(s);
        // nobody hears of changes while there is nothing: what stays here would pass for the land of the next flash
        if (LAND.isEmpty()) {
            SHOWN.clear();
            WAITS.clear();
            FlashMarksClient.forgetAhead();
        }
    }

    private static void dirty(long s) {
        var renderer = Minecraft.getInstance().levelRenderer;
        if (renderer != null) renderer.setSectionDirty(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
    }

    /** What was built of this section, or is being built, is not what will be there. */
    static void outdated(long s) {
        VERSION.addTo(s, 1);
        DUE.remove(s);
        RuinsAhead.forgetBurnt(s);
    }

    /** The section is to be drawn anew, whatever the reason: a block, its light, a colour. */
    public static void changed(int x, int y, int z) {
        if (showing || LAND.isEmpty()) return;
        long s = SectionPos.asLong(x, y, z);
        if (RuinsAhead.holdsBurnt(s)) lost++;
        outdated(s);
        SHOWN.remove(s);
        WAITS.remove(s);
        Land own = LAND.get(ChunkPos.asLong(x, z));
        if (own != null) own.stale |= !own.burnt;
        // it has no land of its own, but may have got something in the colours of the ground beside it
        else for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (LAND.get(ChunkPos.asLong(x + dx, z + dz)) instanceof Land n && !n.burnt) n.stale = true;
    }

    /** The chunk as the flash of this strike will leave it, from when that is known until it has burnt; null: the world's own is all there is. */
    @Nullable
    static LevelChunk blocks(int x, int z, int strike) {
        Land l = LAND.isEmpty() ? null : LAND.get(ChunkPos.asLong(x, z));
        return l == null || l.burnt || l.strike != strike ? null : l.chunk;
    }

    /** Its marks. */
    @Nullable
    public static FlashMarks marks(long chunk, int strike) {
        Land l = LAND.isEmpty() ? null : LAND.get(chunk);
        return l == null || l.burnt || l.strike != strike || l.chunk == null ? null : l.told.marks();
    }

    static boolean building() {
        return building;
    }

    static Source source(int x, int y, int z) {
        long s = SectionPos.asLong(x, y, z);
        return new Source(s, VERSION.get(s), ++order);
    }

    /** Once a frame, within {@code until}. */
    static void frame(ClientLevel level, RuinsAhead.Builder builder, long until) {
        for (S2C.BurnAhead p : EARLY) put(level, p);
        EARLY.clear();
        // taken off the network's thread at once, it may be here before its chunk, which waits for this one: that is there by the next frame
        for (S2C.BurnAhead p; (p = GOT.poll()) != null; ) if (!put(level, p)) EARLY.add(p);
        for (Made m; System.nanoTime() < until && (m = MADE.poll()) != null; ) made(level, m);
        if (LAND.isEmpty()) return;
        long now = System.nanoTime();
        for (var it = BURSTS.int2LongEntrySet().fastIterator(); it.hasNext(); ) {
            var e = it.next();
            int strike = e.getIntKey();
            if (now - e.getLongValue() > ALONE && !WAITS.isEmpty()) alone(strike);
            if (now - e.getLongValue() <= OVER) continue;
            Incoming.LOG.info("Burnt land built ahead of the flash: {}", describe());
            it.remove();
            PAST.add(strike);
            letGo(l -> l.strike == strike);
        }
        if (ROUND.isEmpty() && now - looked > LOOK) {
            looked = now;
            round(level, now);
        }
        while (!ROUND.isEmpty() && System.nanoTime() < until && builder.incoming$room()) {
            Land l = LAND.get(ROUND.getLong(ROUND.size() - 1));
            if (l != null && !l.burnt && !over(l) && build(l, builder, now)) continue;
            ROUND.popLong();
        }
    }

    /** Its flash is there: what is not built by now is built as it burns. */
    private static boolean over(Land l) {
        return BURSTS.containsKey(l.strike);
    }

    /** All chunks once more; what is to be made anew is given away. */
    private static void round(ClientLevel level, long now) {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        int px = player.chunkPosition().x, pz = player.chunkPosition().z;
        for (var e : LAND.entrySet()) {
            Land l = e.getValue();
            if (l.burnt) continue;
            if (level.getChunkSource().getChunk(ChunkPos.getX(e.getKey()), ChunkPos.getZ(e.getKey()), false) != l.live) {
                letGo(o -> o == l);
                continue;
            }
            ROUND.add((long) e.getKey());
        }
        ROUND.sort((a, b) -> Long.compare(away(b, px, pz), away(a, px, pz)));
        for (int i = ROUND.size() - 1; i >= 0 && making < MAKING; i--) if (!over(LAND.get(ROUND.getLong(i)))) make(level, LAND.get(ROUND.getLong(i)), now);
    }

    private static long away(long chunk, int px, int pz) {
        long dx = ChunkPos.getX(chunk) - px, dz = ChunkPos.getZ(chunk) - pz;
        return dx * dx + dz * dz;
    }

    /** Start one section of what this chunk changes that is in sight and not there; false: none. */
    private static boolean build(Land l, RuinsAhead.Builder builder, long now) {
        if (!l.ready()) return false;
        for (long s : l.reaches) {
            int version = VERSION.get(s);
            if (TRIED.get(s) == version) continue;
            int x = SectionPos.x(s), y = SectionPos.y(s), z = SectionPos.z(s);
            if (!builder.incoming$seen(x, y, z) || !ripe(x, z, l.strike, now)) continue;
            TRIED.put(s, version);
            BUILT.put(s, l.strike);
            begun++;
            building = true;
            try {
                RuinsAhead.start(x, y, z, l.strike);
            } finally {
                building = false;
            }
            return true;
        }
        return false;
    }

    /** Everything round the section is known as it will be. */
    private static boolean ripe(int x, int z, int strike, long now) {
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            Land n = LAND.get(ChunkPos.asLong(x + dx, z + dz));
            if (n != null && n.strike == strike && !n.burnt && !n.ready()) return false;
            if (n == null) for (int ez = -1; ez <= 1; ez++) for (int ex = -1; ex <= 1; ex++) {
                Land o = LAND.get(ChunkPos.asLong(x + ex, z + ez));
                if (o != null && o.strike == strike && now - o.since < LONELY) return false;
            }
        }
        return true;
    }

    /** False: its chunk is not here. */
    static boolean put(ClientLevel level, S2C.BurnAhead p) {
        if (PAST.contains(p.strike())) return true;
        long key = p.land().chunk();
        LevelChunk live = level.getChunkSource().getChunk(ChunkPos.getX(key), ChunkPos.getZ(key), false);
        Land has = LAND.get(key);
        if (live != null && has != null && has.live == live && first(new S2C.BurnAhead(has.strike, p.dimension(), has.told), over(has), p, NEXT) != p) return true;
        if (has != null) drop(l -> l == has);
        if (live == null) return false;
        LAND.put(key, new Land(p.land(), p.strike(), live));
        return true;
    }

    private static void make(ClientLevel level, Land l, long now) {
        if (!l.stale || l.making || l.at != 0 && now - l.at < ANEW) return;
        l.stale = false;
        l.making = true;
        l.at = now;
        making++;
        int begun = MADE.begin();
        var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
        net.minecraft.Util.backgroundExecutor().execute(() -> {
            BurntChunk made = null;
            LevelChunkSection[] recoloured = null;
            try {
                BurntChunk of = BurntChunk.of(l.live, l.told, biomes);
                recoloured = of.recoloured(l.live.getSections());
                made = of;
            } catch (RuntimeException e) {
                // copied while a palette grew: once more, later
                Incoming.LOG.debug("Burnt land ahead: chunk {}", l.live.getPos(), e);
            }
            MADE.add(begun, new Made(l, made, recoloured));
        });
    }

    private static void made(ClientLevel level, Made m) {
        Land l = m.land;
        making = Math.max(0, making - 1);
        l.making = false;
        if (LAND.get(l.told.chunk()) != l || l.burnt) return;
        // too late: a neighbour may be shown already as if this one did not burn
        if (over(l)) {
            l.stale = true;
            return;
        }
        // the copy is taken beside this thread: one that is not the chunk as it stands is no picture of it
        if (m.chunk == null || !m.chunk.stands(l.live.getSections())) {
            l.stale = true;
            return;
        }
        LevelChunk was = l.chunk;
        l.made = m.chunk;
        l.chunk = new LevelChunk(level, l.live.getPos(), UpgradeData.EMPTY, new LevelChunkTicks<>(), new LevelChunkTicks<>(), 0, m.chunk.burnt(l.live.getSections(), m.recoloured), null, null);
        int[] masks = m.chunk.masks().clone();
        boolean colours = m.chunk.colours() != null;
        if (colours) for (int i = 0; i < masks.length; i++) masks[i] |= SectionMarks.COLOURS;
        LongOpenHashSet reaches = reached(level, l, masks);
        for (long s : reaches) if (l.reaches.add(s)) {
            // a neighbour's edge may be built already, or shown since an earlier flash, without this
            outdated(s);
            SHOWN.remove(s);
        }
        int[] other = was == null ? masks : apart(was.getSections(), l.chunk.getSections());
        if (any(other)) RuinsAhead.burnt(l.live, other);
    }

    private static LongOpenHashSet reached(ClientLevel level, Land l, int[] masks) {
        int lowest = l.live.getMinSection();
        LongOpenHashSet out = new LongOpenHashSet();
        FlashBurn.reached(level, l.live.getPos(), lowest, masks, out);
        FlashBurn.reached(level, l.live.getPos(), lowest, FlashMarksClient.of(FlashMarksClient.round(l.told.marks()), lowest, masks.length), out);
        // over the roofs nothing is drawn, before and after
        out.removeIf((long s) -> empty(level, s, l.strike));
        return out;
    }

    /** Sections whose own chunk has not burnt after all are drawn beside the burnt ones as they are. */
    private static void alone(int strike) {
        for (var it = WAITS.long2IntEntrySet().fastIterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getIntValue() != strike) continue;
            long s = e.getLongKey();
            it.remove();
            outdated(s);
            showing = true;
            dirty(s);
            showing = false;
        }
    }

    private static boolean empty(ClientLevel level, long s, int strike) {
        int i = SectionPos.y(s) - level.getMinSection();
        if (i < 0 || i >= level.getSectionsCount()) return true;
        LevelChunk live = level.getChunkSource().getChunk(SectionPos.x(s), SectionPos.z(s), false), burnt = blocks(SectionPos.x(s), SectionPos.z(s), strike);
        // it may still come
        return live != null && live.getSection(i).hasOnlyAir() && (burnt == null || burnt.getSection(i).hasOnlyAir());
    }

    /** By section, what differs between the two and what that touches ({@link SectionMarks#bit}, {@link SectionMarks#COLOURS}). */
    static int[] apart(LevelChunkSection[] a, LevelChunkSection[] b) {
        return apart(a, b, null, null, null);
    }

    /**
     * @param fallen sections pieces have taken blocks from already, not null there: they were given burnt with the blow, so only what the flash's own word still {@code changed} in them is another
     *               picture; compared with the houses that stood there, each cost its four thousand cells in the frames of the burst
     * @param told what the foreseen blocks {@code a} was made with touch. Where that is nothing its section holds the world's own blocks, and what was just written into them shows in both
     */
    static int[] apart(LevelChunkSection[] a, LevelChunkSection[] b, @Nullable BitSet @Nullable [] fallen, int @Nullable [] changed, int @Nullable [] told) {
        int[] out = new int[a.length];
        for (int i = 0; i < out.length; i++) {
            if (told != null && told[i] == 0) out[i] = changed[i] & SectionMarks.ALL;
            if (a[i] == b[i]) continue;
            if (fallen != null && fallen[i] != null) out[i] = changed[i] & SectionMarks.ALL;
            else if (a[i].getStates() != b[i].getStates() && !(a[i].hasOnlyAir() && b[i].hasOnlyAir())) out[i] |= SectionMarks.blocks(a[i].getStates(), b[i].getStates());
            if (!SectionMarks.sameBiomes(a[i].getBiomes(), b[i].getBiomes())) out[i] |= SectionMarks.COLOURS;
        }
        return out;
    }

    static boolean any(int[] masks) {
        for (int m : masks) if (m != 0) return true;
        return false;
    }

    /**
     * The flash has burnt this chunk, and the client has it so. Its sections as foreseen go into {@code expected}.
     *
     * @param changed by section, what the blocks written just now touch
     * @return by section, what is not as foreseen and what that touches; null: nothing was foreseen
     */
    static int @Nullable [] arrived(LevelChunk chunk, FlashMarks marks, int[] changed, Long2IntOpenHashMap expected) {
        Land l = LAND.get(chunk.getPos().toLong());
        if (l == null || l.burnt) return null;
        if (l.chunk == null || l.live != chunk || !over(l)) {
            // another strike's flash was here first
            l.stale = true;
            return null;
        }
        l.burnt = true;
        // the front has passed already: the ruins are seen
        if (RuinsAhead.past(chunk.getPos().x, chunk.getPos().z)) return null;
        // where the blow was sooner, what pieces took is no difference
        int[] off = apart(l.chunk.getSections(), chunk.getSections(), RuinsAhead.taken(chunk.getPos().x, chunk.getPos().z), changed, l.made.masks());
        if (!marks.looks(l.told.marks())) {
            int[] other = FlashMarksClient.of(FlashMarksClient.apart(marks, l.told.marks()), chunk.getMinSection(), off.length);
            for (int i = 0; i < off.length; i++) off[i] |= other[i];
        }
        if (any(off)) otherwise++;
        else foreseen++;
        for (long s : l.reaches) expected.put(s, l.strike);
        // something has changed since it was made, which may take the colours of the ground
        if (l.stale) for (long s : reached(level(chunk), l, colouredOnly(off.length))) expected.put(s, l.strike);
        for (int i = 0; i < off.length; i++) {
            long s = SectionPos.asLong(chunk.getPos().x, chunk.getMinSection() + i, chunk.getPos().z);
            if (WAITS.remove(s) != NOBODY) expected.put(s, l.strike);
        }
        return off;
    }

    private static ClientLevel level(LevelChunk chunk) {
        return (ClientLevel) chunk.getLevel();
    }

    private static int[] colouredOnly(int sections) {
        int[] out = new int[sections];
        out[0] = SectionMarks.COLOURS;
        return out;
    }

    /** What to do with a section the flash of {@code strike} has reached. */
    enum Show {
        /** It shows this land already: a neighbour that burnt a tick sooner brought it. */
        SHOWN,
        /** Its own chunk burns yet, and is in its picture. */
        WAITS,
        READY, BUILD
    }

    static Show show(int shown, int strike, boolean ownToBurn, boolean held, int built) {
        return shown == strike ? Show.SHOWN : ownToBurn ? Show.WAITS : held && built == strike ? Show.READY : Show.BUILD;
    }

    /** The section has burnt as foreseen: it is shown as it was built, or built now. */
    static void show(long s, int strike) {
        int x = SectionPos.x(s), y = SectionPos.y(s), z = SectionPos.z(s);
        switch (show(SHOWN.get(s), strike, blocks(x, z, strike) != null, RuinsAhead.holdsBurnt(s), BUILT.get(s))) {
            case SHOWN -> {
                once++;
                // what is built beside it must not take a copy of it from before
                RuinsAhead.staleCopy(x, y, z);
                return;
            }
            case WAITS -> {
                WAITS.put(s, strike);
                return;
            }
            case READY -> DUE.add(s);
            case BUILD -> {
                late++;
                outdated(s);
            }
        }
        showing = true;
        try {
            dirty(s);
        } finally {
            showing = false;
        }
    }

    /** Whether the finished picture of the burnt section may be shown. */
    public static boolean due(long s) {
        return DUE.contains(s) && RuinsAhead.stands(SectionPos.x(s), SectionPos.y(s), SectionPos.z(s));
    }

    public static void shown(long s) {
        DUE.remove(s);
        SHOWN.put(s, BUILT.get(s));
        shown++;
    }

    /** A picture of the ruins of {@code strike}, or of the time before their front, is shown: where its flash is still to be told, it has it already. */
    static void brought(long s, int strike) {
        if (LAND.isEmpty()) return;
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) if (blocks(SectionPos.x(s) + dx, SectionPos.z(s) + dz, strike) != null) {
            SHOWN.put(s, strike);
            return;
        }
    }

    static String describe() {
        return "built in flight " + begun + ", outdated " + lost + "; chunks as foreseen " + foreseen + ", otherwise " + otherwise + "; sections shown as built ahead " + shown + ", not drawn a second time " + once + ", not ready " + late;
    }
}
