package ua.zentix.incoming.client.fx.layer;

import java.util.Map;
import ua.zentix.incoming.client.matter.MatterPass;
import ua.zentix.incoming.client.nuclear.NukeBallSurface;
import ua.zentix.scene.view.SceneDepth;

/**
 * Texture units of what the layer binds itself: 3D textures, and flat ones past the twelve the game has. One home for all programs ({@link ua.zentix.scene.view.OwnShader}); within a program each kind of
 * sampler has a unit of its own ({@code LayerUnitsTest}).
 */
public final class LayerUnits {
    private LayerUnits() {}

    public static final Map<String, Integer> ALL = Map.ofEntries(
            Map.entry("HalfCut", FxQuads.CUT_UNIT), Map.entry("HalfRect", FxQuads.RECT_UNIT),
            Map.entry("PallOpen", PallAir.UNIT), Map.entry("PallBall", NukeBallSurface.UNIT), Map.entry("HeatSolids", Solids.UNIT),
            Map.entry("FxGlass", SceneDepth.GLASS_UNIT),
            Map.entry("MatterFront", MatterPass.FRONT_UNIT), Map.entry("MatterSeen", MatterPass.SEEN_UNIT), Map.entry("MatterOthers", MatterPass.OTHERS_UNIT),
            Map.entry("TubeNoise", TubePass.NOISE_UNIT), Map.entry("TubeData", TubePass.DATA_UNIT));
}
