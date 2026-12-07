package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.BuriedBlast;

/**
 * A blast cloud's low dust fills the crater its burst dug ({@link HeroShape#sink}). Artem's report (07.12, six B-2
 * bunker-busters into one spot): looking up from inside the bomb hole, the hole below a flat dust ceiling a few blocks over the
 * eye was clear air down to its bottom 20 m lower. The cloud's low parts end at the lowest surface their clumps rest on, read
 * from the relief when the blast arrived, before the crater was dug: the crater, the cloud's own source, was cut out of it.
 */
class CraterDustTest {
    private static final float[] W = {0.6f, 0.55f, 0.5f};
    private static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);

    /** The skirt's density at a point relative to the blast base: {@code hero.glsl heroFlatD} and {@code heroSmooth}'s skirt term. */
    static double skirt(float[] o, double x, double y, double z) {
        double qx = x - o[20], qy = y - o[21], qz = z - o[22], h = Math.max(o[24], 1e-3), w = o[50];
        if (qy < 0 && y < w) return 0;
        double rx = Math.hypot(qx, qz) / Math.max(o[23], 1e-3), ry = qy / h;
        double k2 = Math.sqrt(rx * rx * rx * rx + ry * ry * ry * ry);
        return o[25] * Math.max(1 - k2, 0);
    }

    /** A bomb 10 m down (λ 0.75) breaks out over level ground, the relief read before its crater: its skirt fills the crater. */
    @Test
    void lowDustFillsTheCraterDugAfterTheBlastArrived() {
        BuriedBlast law = new BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
        assertTrue(law.breaches());
        CloudModel m = CloudModel.buried(BlastSource.buried(-10, 0), AIR, law, false, GroundDust.Ground.BARE);
        assertEquals(law.craterRadius(CraterModel.Soil.DRY), m.crater, 1e-9, "the cloud knows the crater its bomb digs");
        double bottom = -law.craterDepth(CraterModel.Soil.DRY);
        for (double t : new double[]{2, 8, 16, 23, 45}) {
            float[] o = new float[HeroShape.TEXELS * 4];
            assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0));
            double base = o[21];
            assertEquals(0, base, 1e-3, t + " s: level ground, the skirt stands on it");
            // over the crater's middle, half its depth down: clear before
            double x = 0, y = 0.5 * bottom;
            assertEquals(0, skirt(o, x, y, 0), 0, t + " s: before, the crater is cut out of the dust");
            HeroShape.sink(o, 0, bottom);
            assertEquals(bottom, o[50], 1e-4, t + " s: the skirt rests on the crater's floor");
            double inside = skirt(o, x, y, 0), above = skirt(o, x, 0.5, 0);
            assertTrue(inside > 0.5 * above, t + " s: dust in the crater " + inside + " against " + above + " over its rim");
            assertTrue(o[41] <= bottom + 1e-3, t + " s: the box reaches the crater's floor, " + o[41]);
            // never up: a floor already lower stays
            HeroShape.sink(o, 0, bottom + 3);
            assertEquals(bottom, o[50], 1e-4, t + " s: a higher floor never lifts the dust's floor");
        }
    }

    /** A Shahed-136 on soil digs its bowl; one on a slab, an airburst and a deep bomb's vent dig none. */
    @Test
    void cloudsKnowTheirCrater() {
        CloudModel ground = new CloudModel(BlastSource.of(WeaponType.DRONE, false), AIR, false, 0);
        BlastSource drone = BlastSource.of(WeaponType.DRONE, false);
        assertEquals(CraterModel.chargeRadius(drone.chargeKg(), ua.zentix.incoming.warhead.GroundMaterial.DIRT.soil()), ground.crater, 1e-9);
        assertEquals(0, new CloudModel(drone, AIR, false, 30).crater, 0, "an airburst 30 m up digs none");
        BlastSource gas = new BlastSource(WeaponType.BUNKER, 8.5, 0, true, true);
        assertEquals(0, new CloudModel(gas, AIR, false).crater, 0, "a vent's gas digs none");
    }

    /** No part with dust, no crater reading: nothing moves (a cloud without low parts, a crater with no loaded column). */
    @Test
    void sinkLeavesWhatHasNoFloor() {
        CloudModel m = CloudModel.buried(BlastSource.buried(-10, 0), AIR, new BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10), false,
                GroundDust.Ground.BARE);
        float[] o = new float[HeroShape.TEXELS * 4];
        assertTrue(HeroShape.write(m, 8, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0));
        float[] before = o.clone();
        HeroShape.sink(o, 0, Double.MAX_VALUE);
        assertTrue(java.util.Arrays.equals(before, o), "no reading");
        o[25] = 0;
        o[57] = 0;
        float[] empty = o.clone();
        HeroShape.sink(o, 0, -30);
        assertTrue(java.util.Arrays.equals(empty, o), "no low dust");
    }
}
