package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import java.util.Arrays;
import org.jetbrains.annotations.Nullable;

/** Cells as they were when first asked for: a look asks for each some twenty times, and who answers goes through what a fall has changed every time. */
public final class Shot implements Cells {
    private final Cells of;
    private final Long2ObjectOpenHashMap<Stuff[]> sections = new Long2ObjectOpenHashMap<>();
    /** Those asked for last, by their lowest bits: a block and its neighbours lie in eight at most. */
    private final long[] keys = new long[8];
    private final Stuff[][] last = new Stuff[8][];

    /** Whose sections these are; null: of whoever keeps this. */
    @Nullable private final Scratch room;

    public Shot(Cells of) {
        this(of, null);
    }

    /** For a while: until {@link #done} its sections are borrowed. */
    Shot(Cells of, @Nullable Scratch room) {
        this.of = of;
        this.room = room;
    }

    void done() {
        room.back(sections.values());
        sections.clear();
        Arrays.fill(last, null);
    }

    @Override
    public Stuff at(int x, int y, int z) {
        int sx = x >> 4, sy = y >> 4, sz = z >> 4, slot = (sx & 1) << 2 | (sz & 1) << 1 | sy & 1;
        long k = (long) (sx & 0x3FFFFF) << 42 | (long) (sz & 0x3FFFFF) << 20 | sy & 0xFFFFF;
        Stuff[] section = last[slot];
        if (section == null || keys[slot] != k) {
            section = sections.get(k);
            if (section == null) sections.put(k, section = room == null ? new Stuff[4096] : room.section());
            keys[slot] = k;
            last[slot] = section;
        }
        int c = (y & 15) << 8 | (z & 15) << 4 | x & 15;
        Stuff s = section[c];
        return s != null ? s : (section[c] = of.at(x, y, z));
    }

    /** Whether all that was asked for is so in {@code now} too, or whoever found something from it is content with the change: then it is asked for as it is now. */
    public boolean holds(Cells now, Change change) {
        for (var e : sections.long2ObjectEntrySet()) {
            long k = e.getLongKey();
            int x = (int) (k >> 42) << 4, z = (int) (k << 22 >> 42) << 4, y = (int) (k << 44 >> 44) << 4;
            Stuff[] section = e.getValue();
            for (int c = 0; c < section.length; c++) {
                Stuff was = section[c];
                if (was == null) continue;
                int cx = x + (c & 15), cy = y + (c >> 8), cz = z + (c >> 4 & 15);
                Stuff is = now.at(cx, cy, cz);
                if (was == is || was.form() == Stuff.Form.VOID && is.form() == Stuff.Form.VOID || was.equals(is)) continue;
                if (!change.is(cx, cy, cz, was, is)) return false;
                section[c] = is;
            }
        }
        return true;
    }

    public interface Change {
        boolean is(int x, int y, int z, Stuff was, Stuff is);
    }

    @Override
    public boolean gone(int x, int y, int z) {
        return of.gone(x, y, z);
    }

    @Override
    public boolean loosened(int x, int y, int z) {
        return of.loosened(x, y, z);
    }
}
