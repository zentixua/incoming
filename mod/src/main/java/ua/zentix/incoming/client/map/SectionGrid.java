package ua.zentix.incoming.client.map;

import org.jetbrains.annotations.Nullable;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;

/**
 * {@link VoxyTerrain}'s summaries by key, and beside them a grid per level for {@link VoxyTerrain#peek}: thousands of columns are asked a client tick (nuclear
 * dust, firestorm, sight lines, smoke), each at up to five levels, and a hash map costs several memory misses for each level, found or not. The grid costs one.
 * Any thread reads; writers take turns, so the grid never holds what the map has not.
 */
final class SectionGrid extends ConcurrentHashMap<Long, VoxyTerrain.Section> {
    private static final long serialVersionUID = 1;
    /** Section columns a side: neighbours never share a slot; those this far apart do, and the one put earlier is then found in the map. */
    static final int SIDE = 256;

    private record Slot(long key, @Nullable VoxyTerrain.Section section) {}

    /** Something was here: a slot's other owner may still be in the map. */
    private static final Slot GONE = new Slot(-1, null);

    private final transient AtomicReferenceArray<Slot> slots = new AtomicReferenceArray<>((TerrainTiles.MAX_LEVEL + 1) * SIDE * SIDE);

    private static int slot(int level, int sx, int sz) {
        return (level * SIDE + (sz & SIDE - 1)) * SIDE + (sx & SIDE - 1);
    }

    private static int slot(long key) {
        return slot((int) (key >>> 60), (int) (key >>> 30), (int) key);
    }

    /** The section column's summary, or null: as {@link #get} by {@link VoxyTerrain#key}. */
    @Nullable
    VoxyTerrain.Section at(int level, int sx, int sz) {
        Slot s = slots.get(slot(level, sx, sz));
        if (s == null) return null;
        long key = VoxyTerrain.key(level, sx, sz);
        return s.key == key ? s.section : get(key);
    }

    @Override
    public synchronized VoxyTerrain.Section put(Long key, VoxyTerrain.Section section) {
        VoxyTerrain.Section was = super.put(key, section);
        slots.set(slot(key), new Slot(key, section));
        return was;
    }

    @Override
    public synchronized VoxyTerrain.Section remove(Object key) {
        VoxyTerrain.Section was = super.remove(key);
        if (was != null) slots.set(slot((Long) key), GONE);
        return was;
    }
}
