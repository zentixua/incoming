package ua.zentix.incoming.client.replay;

import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.core.Holder;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.compat.HandleFailures;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Voxy's methods that take or give the game's own classes: its published jar names those as Minecraft 1.21.11 for Fabric does, so they cannot be compiled against, only looked up in
 * what Roxy made of it. Loaded only beside Voxy, as {@link FarRecorder}, {@link FarReplay} and {@link FarCopy}, which call the rest of it directly.
 */
final class VoxyWorld {
    private static final MethodHandle ENGINE, STATE, BLOCK, BIOME;

    static {
        MethodHandles.Lookup lookup = MethodHandles.lookup();
        try {
            ENGINE = lookup.findStatic(Class.forName("me.cortex.voxy.commonImpl.WorldIdentifier"), "ofEngineNullable", MethodType.methodType(WorldEngine.class, Level.class));
            STATE = lookup.findVirtual(Mapper.class, "getBlockStateFromBlockId", MethodType.methodType(BlockState.class, int.class));
            BLOCK = lookup.findVirtual(Mapper.class, "getIdForBlockState", MethodType.methodType(int.class, BlockState.class));
            BIOME = lookup.findVirtual(Mapper.class, "getIdForBiome", MethodType.methodType(int.class, Holder.class));
        } catch (ReflectiveOperationException e) {
            throw new LinkageError("Voxy differs from 0.2.16", e);
        }
    }

    private VoxyWorld() {}

    /** Voxy's world of this level, where it has one open. Game thread. */
    @Nullable
    static WorldEngine of(Level level) {
        try {
            return (WorldEngine) ENGINE.invokeExact(level);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    static BlockState state(Mapper mapper, int block) {
        try {
            return (BlockState) STATE.invokeExact(mapper, block);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    static int block(Mapper mapper, BlockState state) {
        try {
            return (int) BLOCK.invokeExact(mapper, state);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }

    static int biome(Mapper mapper, Holder<Biome> biome) {
        try {
            return (int) BIOME.invokeExact(mapper, (Holder<?>) biome);
        } catch (Throwable t) {
            throw HandleFailures.propagate(t);
        }
    }
}
