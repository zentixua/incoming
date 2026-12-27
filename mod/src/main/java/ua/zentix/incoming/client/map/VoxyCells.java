package ua.zentix.incoming.client.map;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.HandleFailures;

/** The far picture as Voxy holds it, cell by cell at one of its levels; for one background thread. */
public final class VoxyCells {
    private static VoxyTerrain.@Nullable Access access;
    private static boolean tried;
    private static final int KEPT = 96;
    private static final Long2ObjectLinkedOpenHashMap<long[]>[] SECTIONS = kept();
    private static @Nullable Object of;
    private static final long[] NONE = new long[0];

    private final Object engine, mapper;
    private final int level;

    private VoxyCells(Object engine, Object mapper, int level) {
        this.engine = engine;
        this.mapper = mapper;
        this.level = level;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Long2ObjectLinkedOpenHashMap<long[]>[] kept() {
        Long2ObjectLinkedOpenHashMap<long[]>[] all = new Long2ObjectLinkedOpenHashMap[5];
        for (int i = 0; i < 5; i++) all[i] = new Long2ObjectLinkedOpenHashMap<>();
        return all;
    }

    /** Voxy's picture of this world; null: none. Render thread. */
    public static @Nullable Object engine(ClientLevel level) {
        if (!tried) {
            tried = true;
            try {
                access = new VoxyTerrain.Access(VoxyCells.class.getClassLoader());
            } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
                // no Voxy, or not the one we know: VoxyTerrain has said so
            }
        }
        if (access == null) return null;
        try {
            return (Object) access.ofEngineNullable.invokeExact((Level) level);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    /** Pixels a section takes on the screen before Voxy draws the finer one. */
    public static double finest() {
        try {
            Class<?> config = Class.forName("me.cortex.voxy.client.config.VoxyConfig");
            return ((Number) config.getField("subDivisionSize").get(config.getField("CONFIG").get(null))).doubleValue();
        } catch (ReflectiveOperationException | LinkageError e) {
            return 64;
        }
    }

    public static VoxyCells of(Object engine, int level) {
        if (of != engine) for (var s : SECTIONS) s.clear();
        of = engine;
        try {
            return new VoxyCells(engine, (Object) access.mapper.invokeExact(engine), level);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    private long at(int x, int y, int z) {
        long key = SectionPos.asLong(x >> 5, y >> 5, z >> 5);
        var kept = SECTIONS[level];
        long[] s = kept.getAndMoveToLast(key);
        if (s == null) {
            s = NONE;
            try {
                Object section = (Object) access.acquireIfExists.invokeExact(engine, level, x >> 5, y >> 5, z >> 5);
                if (section != null) try {
                    s = new long[32768];
                    access.copyDataTo.invokeExact(section, s);
                } finally {
                    access.release.invokeExact(section);
                }
            } catch (Throwable t) {
                throw HandleFailures.propagate(t);
            }
            kept.putAndMoveToLast(key, s);
            if (kept.size() > KEPT) kept.removeFirst();
        }
        return s.length == 0 ? 0 : s[(y & 31) << 10 | (z & 31) << 5 | x & 31];
    }

    public BlockState state(int x, int y, int z) {
        long v = at(x, y, z);
        try {
            int id = (int) access.blockId.invokeExact(v);
            return id == 0 ? Blocks.AIR.defaultBlockState() : (BlockState) (Object) access.stateOf.invokeExact(mapper, id);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    /** Light of blocks in the high four bits, of the sky in the low. */
    public int light(int x, int y, int z) {
        long v = at(x, y, z);
        return v == 0 ? 15 : (int) (v >> 56 & 255);
    }
}
