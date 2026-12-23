package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.SourceProbes;
import ua.zentix.scene.light.Sight;

import java.util.EnumSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Effects-layer quad parts (GPU timing by part, {@code LayerTimes}): each distant drawing writes quads with
 * its own part and restores previous part; next quad is “other” again. Otherwise clump time would be charged to ribbons,
 * fire time to glare, and measurement would identify the wrong cause.
 */
class LayerPartsTest {
    private final FxQuads quads = new FxQuads();
    private final FarSprites sprites = new FarSprites();

    @Test
    void everyDrawingWritesItsOwnPartAndHandsBackThePrevious() {
        FarView view = view();
        quads.begin(view.left(), view.up());
        SourceProbes probes = new SourceProbes();
        sprites.begin(view, quads, probes, view.sun().w());
        double[] light = new double[5];
        expect(EnumSet.of(FxQuads.Part.RIBBONS), () -> sprites.ribbon(ribbonEnd(view, -30, 5, -80), ribbonEnd(view, 30, 8, -90), 7,
                new float[]{Float.NaN, 0, 0}));
        expect(EnumSet.of(FxQuads.Part.FIRE), () -> sprites.glowDisc(0, 0, -20, 0.3, 1, 0.6f, 0.2f, 0, 2));
        expect(EnumSet.of(FxQuads.Part.FIRE), () -> sprites.glowStrip(new Vector3f(-0.2f, 0, -20), new Vector3f(0.2f, 0, -20), new Vector3f(0.4f, 3, -20),
                new Vector3f(-0.4f, 3, -20), 1, 0.9f, 0.6f, 1, 0.5f, 0.2f, 0.3f, 20, 3, 0.5f));
        expect(EnumSet.of(FxQuads.Part.FIRE), () -> sprites.glowPlate(new Vector3f(0, 0, -15), new Vector3f(0.3f, 0, 0), new Vector3f(0, 0.3f, 0),
                1, 0.6f, 0.2f, 15, 2));
        expect(EnumSet.of(FxQuads.Part.GLARE), () -> sprites.glow(10, 4, -200, 8, 20, 1, 0.5f, 0.2f, 0.5f));
        // fireball: body is fire, eye glare and veil are glare
        expect(EnumSet.of(FxQuads.Part.FIRE, FxQuads.Part.GLARE), () -> sprites.shaped(0, 5, -120, 6, FxAtlas.fireballAt(5, false), 7, 0, 3, 1, view.pixel(),
                1, 0.7f, 0.3f, 1, 1, 1, 1, 2, light));
        // a fire far away: baked flames, not a disc; a point is a disc still
        expect(EnumSet.of(FxQuads.Part.FIRE, FxQuads.Part.GLARE), () -> sprites.flame(0, 0, -120, 6, 5, 3, 3, 1, view.pixel(), 1, 0.6f, 0.2f, 1, 0.7, 3.4, light));
        expect(EnumSet.of(FxQuads.Part.OTHER), () -> sprites.disc(-5, 3, -300, 1, 0.2f, 0.2f, 0.2f, 1));
    }

    /** Drawing writes quads only of want parts (each at least once), next quad uses previous part again. */
    private void expect(Set<FxQuads.Part> want, Runnable draw) {
        int from = quads.size();
        draw.run();
        Set<FxQuads.Part> got = EnumSet.noneOf(FxQuads.Part.class);
        for (int i = from; i < quads.size(); i++) got.add(quads.partOf(i));
        assertEquals(want, got, "drawing quad parts");
        quads.quad(1);
        for (int k = 0; k < 4; k++) quads.vertex(k % 2, k / 2, -1, 0, 0, 0, 0, 0, 0, 0, 1, LightTexture.FULL_BRIGHT, 0);
        assertEquals(FxQuads.Part.OTHER, quads.partOf(quads.size() - 1), "previous part restored after drawing");
        assertTrue(quads.size() > from + 1, "drawing wrote quads");
    }

    /** A trail's ribbon end at (x, y, z) from the eye: σ 1.5 m, centre depth across ~0.9. */
    private static FarSprites.End ribbonEnd(FarView view, double x, double y, double z) {
        return FarSprites.Ribbons.end(new FarSprites.End(), x, y, z, 1.5, 3.5, 0.7f, 0.7f, 0.7f, 1, LightTexture.FULL_BRIGHT, 0, 0, view.pixel());
    }

    private static FarView view() {
        Vec3 eye = new Vec3(0, 80, 0);
        Vector3f f = new Vector3f(0, 0, -1), left = new Vector3f(-1, 0, 0), up = new Vector3f(0, 1, 0);
        return new FarView(eye, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 720, Math.toRadians(55), 1, 1, new Vector3f(1, 1, 1),
                8000, 192, 192, 0, Sight.Air.at(0, 20000));
    }
}
