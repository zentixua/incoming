package ua.zentix.scene.view;

import java.lang.invoke.MethodHandleProxies;
import java.lang.invoke.MethodHandles;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/** Whether Iris draws the world by a shader pack now: asked of its public API, which may not be there. */
public final class ShaderPack {
    @Nullable
    private static BooleanSupplier pack, sun;
    @Nullable
    private static Supplier<?> which;

    private ShaderPack() {}

    public static boolean on() {
        if (pack == null) pack = iris("isShaderPackInUse");
        try {
            return pack.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            Base.LOG.warn("Iris did not say whether a shader pack is on: drawn as without one", e);
            pack = () -> false;
            return false;
        }
    }

    /** Whether the pack draws its shadow map now: the world's events come from there too, with the sun's matrices for the camera's. */
    public static boolean shadows() {
        if (sun == null) sun = iris("isRenderingShadowPass");
        try {
            return sun.getAsBoolean();
        } catch (RuntimeException | LinkageError e) {
            Base.LOG.warn("Iris did not say whether it draws shadows", e);
            sun = () -> false;
            return false;
        }
    }

    /** The pack as loaded: another object after another pack, or the same with other settings, is loaded; null: none, or Iris does not say (its public API does not tell). */
    @Nullable
    public static Object which() {
        try {
            if (which == null) which = MethodHandleProxies.asInterfaceInstance(Supplier.class, MethodHandles.publicLookup().unreflect(Class.forName("net.irisshaders.iris.Iris").getMethod("getCurrentPack")));
            return which.get() instanceof Optional<?> o ? o.orElse(null) : null;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            which = () -> null;
            return null;
        }
    }

    private static BooleanSupplier iris(String asks) {
        try {
            Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object iris = api.getMethod("getInstance").invoke(null);
            return MethodHandleProxies.asInterfaceInstance(BooleanSupplier.class, MethodHandles.publicLookup().unreflect(api.getMethod(asks)).bindTo(iris));
        } catch (ClassNotFoundException e) {
            // no Iris
        } catch (ReflectiveOperationException | LinkageError e) {
            Base.LOG.warn("Iris is not the one this was built for: drawn as without a shader pack", e);
        }
        return () -> false;
    }
}
