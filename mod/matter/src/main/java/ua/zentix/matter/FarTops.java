package ua.zentix.matter;

import it.unimi.dsi.fastutil.HashCommon;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.blocks.ClientGas;

/**
 * Surfaces of chunk columns the client does not hold ({@link ClientGas#ground}), kept until the ground there changes: a wave and the coarse bricks ask for thousands at once. A change tells its place, so
 * the others stay; but where nothing is known of the land a column borrows its height from the nearest chunk held, whose changes name another place: those alone are asked anew, {@link #LENT} after a
 * change. All of them went at the first change after a quiet time, and that is the flash: its first steps asked for the whole land again. Where the land is known none of that comes, and each burst of a long
 * war left its own behind: so once there is much of it, what nobody has asked for of late ({@link #LATELY}) is let go, never what a burst still asks for or one in flight had made ready.
 */
final class FarTops {
    /** So long after a change what is borrowed is asked anew, ns. */
    static final long LENT = 2_000_000_000L;

    /** Fewer columns than this are all kept: a great burst asks for some 230 000 with its widest cells (counted), 20 MB. */
    static final int TURN = 1 << 18;
    /** A turn lasts so long at least, ns: more than a missile flies, or the land asked for ahead of it were gone at its flash. */
    static final long LATELY = 120_000_000_000L;

    /**
     * Columns in many small stores. One store of a great burst's land is an array of 4 MB, and doubling it moved all of it in one frame; an array that large also makes the collector begin a whole cycle.
     */
    static final class Land {
        /** So that the land of a great burst ({@link #TURN}) makes stores of 64 KB. */
        static final int STORES = 64;
        final Long2ObjectOpenHashMap<?>[] stores = new Long2ObjectOpenHashMap<?>[STORES];
        private int size;

        @SuppressWarnings("unchecked")
        private Long2ObjectOpenHashMap<int[]> store(long chunk, boolean make) {
            // the stores' own places come from the low bits of the same mix
            int i = (int) (HashCommon.mix(chunk) >>> 58);
            if (stores[i] == null && make) stores[i] = new Long2ObjectOpenHashMap<int[]>();
            return (Long2ObjectOpenHashMap<int[]>) stores[i];
        }

        @Nullable int[] get(long chunk) { var of = store(chunk, false); return of == null ? null : of.get(chunk); }

        void put(long chunk, int[] tops) { if (store(chunk, true).put(chunk, tops) == null) size++; }

        void remove(long chunk) { var of = store(chunk, false); if (of != null && of.remove(chunk) != null) size--; }

        int size() { return size; }
    }

    /** Asked for in this turn, and in the one before; what is asked for again is in both. */
    private Land tops = new Land(), before = new Land();
    /** When this turn began, ns. */
    private long turned;
    private final LongArrayList lent = new LongArrayList(), dated = new LongArrayList();
    /** The change after which borrowed heights are out of date, ns; only {@code stale}. */
    private long since;
    private boolean stale;

    @Nullable int[] get(long chunk) {
        int[] of = tops.get(chunk);
        if (of == null && (of = before.get(chunk)) != null) tops.put(chunk, of);
        return of;
    }

    /** Heights of a column none of which is read yet. */
    int[] add(long chunk) { int[] of = ClientGas.unread(); tops.put(chunk, of); return of; }

    /** This one's height was just borrowed. */
    void lent(long chunk) { lent.add(chunk); }

    /** This one has the last event's ground, for no chunk is held on the way to it. */
    void dated(long chunk) { dated.add(chunk); }

    /** Another event tells another ground: what stands on the one before is asked anew, and nothing else, or a burst dropped the land made ready for it. */
    void datum() { back(dated); }

    /** At most: what is in both turns counts twice. */
    int size() { return tops.size() + before.size(); }

    private void remove(long chunk) { tops.remove(chunk); before.remove(chunk); }

    /** Never {@code clear}: the store keeps its largest size and wipes all of it, 24 ms in one frame of a landing. */
    void drop() { if (size() > 0) { tops = new Land(); before = new Land(); } lent.clear(); dated.clear(); stale = false; drops++; }

    private int drops;
    /** How often land was let go, all or what nobody asked for: who has asked ahead asks once more, or a second burst on an old place found nothing ready. */
    int drops() { return drops; }

    /** The ground changed there, blocks. */
    void changed(int x0, int z0, int x1, int z1, long now) {
        if (x1 < x0) return;
        if (!stale) { stale = true; since = now; }
        if ((long) ((x1 >> 4) - (x0 >> 4) + 1) * ((z1 >> 4) - (z0 >> 4) + 1) > size()) { if (size() > 0) drop(); return; }
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) remove(ChunkPos.asLong(x, z));
    }

    /** Once a frame. */
    void frame(long now) {
        if (tops.size() == 0) turned = now;
        else if (tops.size() >= TURN && now - turned > LATELY) { before = tops; tops = new Land(); turned = now; drops++; }
        if (!stale || now - since <= LENT) return;
        stale = false; back(lent);
    }

    private void back(LongArrayList these) {
        if (these.isEmpty()) return;
        if (2 * these.size() > size()) { drop(); return; }
        for (int i = 0; i < these.size(); i++) remove(these.getLong(i));
        these.clear();
    }
}
