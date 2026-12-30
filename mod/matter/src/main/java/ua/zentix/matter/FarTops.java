package ua.zentix.matter;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.world.level.ChunkPos;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.blocks.ClientGas;

/**
 * Surfaces of chunk columns the client does not hold ({@link ClientGas#ground}), kept until the ground there changes: a wave and the coarse bricks ask for thousands at once. A change tells its place, so
 * the others stay; but where nothing is known of the land a column borrows its height from the nearest chunk held, whose changes name another place: those alone are asked anew, {@link #LENT} after a
 * change. All of them went at the first change after a quiet time, and that is the flash: its first steps asked for the whole land again.
 */
final class FarTops {
    /** So long after a change what is borrowed is asked anew, ns. */
    static final long LENT = 2_000_000_000L;

    private Long2ObjectOpenHashMap<int[]> tops = new Long2ObjectOpenHashMap<>();
    private final LongArrayList lent = new LongArrayList(), dated = new LongArrayList();
    /** The change after which borrowed heights are out of date, ns; only {@code stale}. */
    private long since;
    private boolean stale;

    @Nullable int[] get(long chunk) { return tops.get(chunk); }

    /** Heights of a column none of which is read yet. */
    int[] add(long chunk) { int[] of = ClientGas.unread(); tops.put(chunk, of); return of; }

    /** This one's height was just borrowed. */
    void lent(long chunk) { lent.add(chunk); }

    /** This one has the last event's ground, for no chunk is held on the way to it. */
    void dated(long chunk) { dated.add(chunk); }

    /** Another event tells another ground: what stands on the one before is asked anew, and nothing else, or a burst dropped the land made ready for it. */
    void datum() { back(dated); }

    int size() { return tops.size(); }

    /** Never {@code clear}: the store keeps its largest size and wipes all of it, 24 ms in one frame of a landing. */
    void drop() { if (!tops.isEmpty()) tops = new Long2ObjectOpenHashMap<>(); lent.clear(); dated.clear(); stale = false; drops++; }

    private int drops;
    /** How often all was dropped. */
    int drops() { return drops; }

    /** The ground changed there, blocks. */
    void changed(int x0, int z0, int x1, int z1, long now) {
        if (x1 < x0) return;
        if (!stale) { stale = true; since = now; }
        if ((long) ((x1 >> 4) - (x0 >> 4) + 1) * ((z1 >> 4) - (z0 >> 4) + 1) > tops.size()) { if (!tops.isEmpty()) drop(); return; }
        for (int x = x0 >> 4; x <= x1 >> 4; x++) for (int z = z0 >> 4; z <= z1 >> 4; z++) tops.remove(ChunkPos.asLong(x, z));
    }

    /** Once a frame. */
    void frame(long now) {
        if (!stale || now - since <= LENT) return;
        stale = false; back(lent);
    }

    private void back(LongArrayList these) {
        if (these.isEmpty()) return;
        if (2 * these.size() > tops.size()) { drop(); return; }
        for (int i = 0; i < these.size(); i++) tops.remove(these.getLong(i));
        these.clear();
    }
}
