package ua.zentix.incoming.client.fx.layer;

import java.io.Reader;

/** Test access to the atlas's package-private data parsers. */
public final class FxAtlasAccess {
    private FxAtlasAccess() {}

    /** {@code flame.json} as the atlas reads it: simulation fps and frame half-size per flame height. */
    public static float[] parseFlame(Reader in) {
        FxAtlas.Flame f = FxAtlas.parseFlame(in);
        return new float[]{f.fps(), f.half()};
    }
}
