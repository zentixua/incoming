package ua.zentix.destruction.client.compat;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.client.Vacated;

/**
 * Create Aeronautics shows the hot air of a balloon, and hears of its envelope from {@code LevelChunk.setBlockState}, which falling blocks pass by. One that still stands in the world, not yet a craft, would
 * go on glowing where its envelope has fallen. It has no open interface for it: the methods are public and called by name.
 */
public final class Balloons {
    private static final String MAP = "dev.eriksonn.aeronautics.content.blocks.hot_air.balloon.map.BalloonMap";

    private final Object maps;
    private final MethodHandle of, empty, changed;
    private boolean broken;

    private Balloons() throws ReflectiveOperationException {
        ClassLoader loader = Balloons.class.getClassLoader();
        var look = MethodHandles.publicLookup();
        Class<?> map = Class.forName(MAP, true, loader);
        maps = map.getField("MAP").get(null);
        of = look.unreflect(maps.getClass().getMethod("get", net.minecraft.world.level.LevelAccessor.class)).asType(MethodType.methodType(Object.class, Object.class, ClientLevel.class));
        empty = look.findVirtual(map, "isEmpty", MethodType.methodType(boolean.class)).asType(MethodType.methodType(boolean.class, Object.class));
        changed = look.findVirtual(map, "updateNearbyBalloons", MethodType.methodType(void.class, BlockPos.class, BlockState.class, BlockState.class))
                .asType(MethodType.methodType(void.class, Object.class, BlockPos.class, BlockState.class, BlockState.class));
    }

    public static void register() {
        if (!ModList.get().isLoaded("aeronautics")) return;
        try {
            Vacated.listen(new Balloons()::near);
        } catch (ReflectiveOperationException | LinkageError | RuntimeException e) {
            lost(e);
        }
    }

    private static void lost(Throwable e) {
        DestructionMod.LOG.warn("Create Aeronautics is not as the mod knows it: a balloon may show its hot air on where its envelope fell ({})", e.toString());
    }

    /** Null: no balloon is shown in this world, and nobody is told block by block. */
    @Nullable
    private Vacated.Each near(ClientLevel level) {
        if (broken) return null;
        try {
            Object map = (Object) of.invokeExact(maps, level);
            return (boolean) empty.invokeExact(map) ? null : (at, was, now) -> tell(map, at, was, now);
        } catch (Throwable e) {
            broken(e);
            return null;
        }
    }

    private void tell(Object map, BlockPos at, BlockState was, BlockState now) {
        if (broken) return;
        try {
            changed.invokeExact(map, at.immutable(), was, now);
        } catch (Throwable e) {
            broken(e);
        }
    }

    private void broken(Throwable e) {
        if (e instanceof Error error && !(e instanceof LinkageError)) throw error;
        broken = true;
        lost(e);
    }
}
