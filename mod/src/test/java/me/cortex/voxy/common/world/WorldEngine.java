package me.cortex.voxy.common.world;

import me.cortex.voxy.common.world.other.Mapper;

import java.util.HashMap;
import java.util.Map;

/** Fake class Voxy 0.2.16 for unit tests: only what the mod reads (names and signatures). */
public class WorldEngine {
    /** A world that gives {@code WorldIdentifier.ofEngineNullable}; null - Voxy does not hold peace. */
    public static WorldEngine current;
    public final Map<String, long[]> sections = new HashMap<>();
    public final Mapper mapper = new Mapper();
    public boolean live = true;
    /** Living world, but the section is not readable (storage failure). */
    public boolean broken;
    public Error readFailure;
    public int refs, acquired, released;

    public static String key(int lvl, int x, int y, int z) {
        return lvl + "/" + x + "/" + y + "/" + z;
    }

    public WorldSection acquireIfExists(int lvl, int x, int y, int z) {
        if (!live) throw new IllegalStateException("World is not live");
        if (readFailure != null) throw readFailure;
        if (broken) throw new IllegalStateException("storage failure");
        long[] data = sections.get(key(lvl, x, y, z));
        if (data == null) return null;
        acquired++;
        return new WorldSection(this, data);
    }

    public boolean isLive() {
        return live;
    }

    public Mapper getMapper() {
        return mapper;
    }

    public void acquireRef() {
        if (!live) throw new IllegalStateException();
        refs++;
    }

    public void releaseRef() {
        refs--;
    }

    /** A section's number, of its level and place; here without its height. */
    public static long at(int level, int x, int z) {
        return (long) level << 60 | (x & 0xFFFFFFL) << 24 | z & 0xFFFFFFL;
    }

    public static int getLevel(long at) {
        return (int) (at >>> 60);
    }

    public static int getX(long at) {
        return (int) (at >> 24) << 8 >> 8;
    }

    public static int getZ(long at) {
        return (int) at << 8 >> 8;
    }

    public WorldSection acquireIfExists(long at) {
        acquired++;
        return new WorldSection(this, at);
    }
}
