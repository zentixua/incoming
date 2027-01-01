package ua.zentix.destruction.law;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

/** Blocks for tests: boxes on flat ground at y = 0 (soil below). */
public final class Town implements Cells {
    /** The lead's: who works an answer out notes every place it has asked about, that of air too. */
    public static final ThreadLocal<LongOpenHashSet> READ = new ThreadLocal<>();
    public Town copy() { Town t = new Town(); t.ground = ground; t.put.putAll(put); return t; }
    /** Not a HashMap: these keys fall into few of its bins, and a look at a building took most of a test's time. */
    private final Long2ObjectOpenHashMap<Stuff> put = new Long2ObjectOpenHashMap<>();
    public Stuff ground = Stuffs.SOIL;

    public static long key(int x, int y, int z) {
        return (x + 4096L) << 40 | (y + 4096L) << 20 | z + 4096L;
    }

    @Override
    public Stuff at(int x, int y, int z) {
        LongOpenHashSet r = READ.get();
        if (r != null) r.add(key(x, y, z));
        Stuff s = put.get(key(x, y, z));
        return s != null ? s : y < 0 ? ground : Stuff.AIR;
    }

    public Town set(int x, int y, int z, Stuff s) {
        put.put(key(x, y, z), s);
        return this;
    }

    public Town box(int x0, int y0, int z0, int x1, int y1, int z1, Stuff s) {
        for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, s);
        return this;
    }

    /** Hollow house w × d outside, walls h high, flat roof on top. */
    public Town house(int x, int z, int w, int d, int h, Stuff wall, Stuff roof) {
        box(x, 0, z, x + w - 1, h - 1, z, wall).box(x, 0, z + d - 1, x + w - 1, h - 1, z + d - 1, wall);
        box(x, 0, z, x, h - 1, z + d - 1, wall).box(x + w - 1, 0, z, x + w - 1, h - 1, z + d - 1, wall);
        return box(x, h, z, x + w - 1, h, z + d - 1, roof);
    }
}
