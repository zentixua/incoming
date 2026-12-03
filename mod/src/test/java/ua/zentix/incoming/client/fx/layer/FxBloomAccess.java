package ua.zentix.incoming.client.fx.layer;

import ua.zentix.incoming.IncomingConfig;

/** Test access to {@link FxBloom#glow} from other packages. */
public final class FxBloomAccess {
    private FxBloomAccess() {}

    public static String glow(String effectsQuality) {
        return FxBloom.glow(IncomingConfig.Client.EffectsQuality.valueOf(effectsQuality)).name();
    }
}
