package ua.zentix.scene.view;

import java.lang.invoke.MethodHandleProxies;
import java.lang.invoke.MethodHandles;
import java.util.function.BooleanSupplier;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;

/** Whether Iris draws the world by a shader pack now: asked of its public API, which may not be there. */
public final class ShaderPack {
    @Nullable
    private static BooleanSupplier pack, sun;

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
