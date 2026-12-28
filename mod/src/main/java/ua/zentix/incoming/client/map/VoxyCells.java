package ua.zentix.incoming.client.map;

import it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.HandleFailures;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/** The far picture as Voxy holds it, cell by cell at one of its levels; for one background thread, between {@link #enter} and {@link #leave}. */
public final class VoxyCells {
    private static VoxyTerrain.@Nullable Access access;
    private static boolean tried;
    private static final int KEPT = 96;
    private static final Long2ObjectLinkedOpenHashMap<long[]>[] SECTIONS = kept();
    private static @Nullable Object of;

    /** Voxy's world must not close while it is read: {@link #leave} after it. False: it has closed. */
    public static boolean enter(Object engine) {
        if (access == null) return false;
        try {
            if (!(boolean) access.isLive.invokeExact(engine)) return false;
            access.acquireRef.invokeExact(engine);
            return true;
        } catch (IllegalStateException e) {
            // closed between the two
            return false;
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    public static void leave(Object engine) {
        try {
            access.releaseRef.invokeExact(engine);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    /** What was read is of land that has changed since, or of a world that is no more. The reading thread. */
    public static void forget() {
        for (var s : SECTIONS) s.clear();
        of = null;
    }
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
                settings();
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

    private static @Nullable MethodHandle config, renders, distance, divides;
    /** A section has so many voxels along a side; its size on the screen by Voxy's own default, pixels. */
    private static final int SECTION = 32;
    private static final double DIVIDES = 64;

    /** How far Voxy draws, blocks, by its own settings; 0: it does not. Unknown: as far as it holds the land. */
    public static double shown() {
        if (distance == null) return Double.MAX_VALUE;
        try {
            Object c = (Object) config.invokeExact();
            return (boolean) renders.invokeExact(c) ? (float) distance.invokeExact(c) * 512. : 0;
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    /**
     * The level Voxy draws land at: the finest at which a section covers no more of the screen than its setting says, by the area of the cube as the eye sees it, so that a voxel is one to two pixels.
     *
     * @param pixels a block takes a block away
     */
    public static int drawn(Vec3 fromEye, double pixels) {
        double most = DIVIDES;
        if (divides != null) try {
            most = (float) divides.invokeExact((Object) config.invokeExact());
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
        return drawn(fromEye, pixels, most);
    }

    static int drawn(Vec3 fromEye, double pixels, double most) {
        double d = Math.max(1, fromEye.length()), sides = (Math.abs(fromEye.x) + Math.abs(fromEye.y) + Math.abs(fromEye.z)) / d, side = SECTION * pixels / d * Math.sqrt(sides);
        int level = 0;
        while (level < SECTIONS.length - 1 && side * (1 << level + 1) <= most) level++;
        return level;
    }

    private static void settings() throws ReflectiveOperationException {
        Class<?> c = Class.forName("me.cortex.voxy.client.config.VoxyConfig", false, VoxyCells.class.getClassLoader());
        MethodHandles.Lookup l = MethodHandles.publicLookup();
        config = l.unreflectGetter(c.getField("CONFIG")).asType(MethodType.methodType(Object.class));
        renders = l.unreflect(c.getMethod("isRenderingEnabled")).asType(MethodType.methodType(boolean.class, Object.class));
        distance = l.unreflectGetter(c.getField("sectionRenderDistance")).asType(MethodType.methodType(float.class, Object.class));
        divides = l.unreflectGetter(c.getField("subDivisionSize")).asType(MethodType.methodType(float.class, Object.class));
    }

    public static VoxyCells of(Object engine, int level) {
        if (of != engine) forget();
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

    private Object @Nullable [] biomes;
    private final Map<Integer, Biome> known = new HashMap<>();

    /** Null: not known, or air. */
    public @Nullable Biome biome(int x, int y, int z, Function<ResourceLocation, @Nullable Biome> all) {
        if (access.biomeId == null) return null;
        long v = at(x, y, z);
        try {
            if ((int) access.blockId.invokeExact(v) == 0) return null;
            int id = (int) access.biomeId.invokeExact(v);
            if (known.containsKey(id)) return known.get(id);
            if (biomes == null) biomes = (Object[]) access.biomes.invokeExact(mapper);
            ResourceLocation name = id >= biomes.length ? null : ResourceLocation.tryParse((String) access.biomeName.invokeExact(biomes[id]));
            Biome b = name == null ? null : all.apply(name);
            known.put(id, b);
            return b;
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
