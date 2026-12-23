package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.light.Sight;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A run's pieces take the light of the node they share once ({@code SmokeRibbons.StripJoint}): the ends are those of pieces lit alone. */
class StripLightTest {
    @Test
    void aSharedNodeIsLitAsAlone() {
        FarView view = new FarView(Vec3.ZERO, new Vector3f(0, 0, 1), new Vector3f(1, 0, 0), new Vector3f(0, 1, 0), 0, 1000, 0.001, 1, 1, 1,
                new Vector3f(1, 1, 1), 20_000, 1e6, 1e6, 0, Sight.Air.at(0, 20_000), FarView.NO_SUN);
        SmokeRibbons.Out none = new SmokeRibbons.Out() {
            @Override public void veil(SmokeRibbons.Veil veil, int light) {}
            @Override public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) { return true; }
        };
        SmokeRibbons.StripJoint shared = new SmokeRibbons.StripJoint();
        FarSprites.End a = new FarSprites.End(), b = new FarSprites.End(), c = new FarSprites.End(), d = new FarSprites.End();
        for (int i = 0; i < 40; i++) {
            // every seventh piece starts elsewhere; colours change halfway
            double x = i % 7 == 0 ? 3 : 0;
            float w = i < 20 ? 0.6f : 0.3f;
            strip(view, none, i, x, w, shared, a, b);
            strip(view, none, i, x, w, new SmokeRibbons.StripJoint(), c, d);
            for (FarSprites.End[] e : new FarSprites.End[][]{{a, c}, {b, d}}) {
                assertEquals(e[1].r, e[0].r, 0);
                assertEquals(e[1].g, e[0].g, 0);
                assertEquals(e[1].b, e[0].b, 0);
                assertEquals(e[1].share, e[0].share, 0);
                assertEquals(e[1].tau, e[0].tau, 0);
                assertEquals(e[1].albedo, e[0].albedo, 0);
            }
        }
        SmokeRibbons.reset();
    }

    private static void strip(FarView v, SmokeRibbons.Out out, int i, double x, float w, SmokeRibbons.StripJoint j, FarSprites.End a, FarSprites.End b) {
        SmokeRibbons.strip(v, out, x, i, 40, 0.5 + 0.01 * i, 1e-3 * i, 2e-3, 0, i + 1, 40, 0.5 + 0.01 * (i + 1), 1e-3 * (i + 1), 2e-3, w, w, 0.5f, 1,
                i, i + 1, 1, 1, 7, j, a, b);
    }
}
