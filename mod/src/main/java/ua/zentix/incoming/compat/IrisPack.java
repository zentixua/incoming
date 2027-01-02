package ua.zentix.incoming.compat;

import net.irisshaders.iris.api.v0.IrisApi;

/** Iris through its public API. Loaded only with Iris installed ({@code client/fx/layer/WaterDecal}). */
public final class IrisPack {
    private IrisPack() {}

    /** A shader pack currently renders the world. */
    public static boolean inUse() {
        return IrisApi.getInstance().isShaderPackInUse();
    }
}
