package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.incoming.warhead.GroundMaterial;

/**
 * A blast cloud's low dust fills the crater its burst dug ({@link HeroShape#sink}), as deep below the ground as the low part
 * stands above it. The cloud's low parts end at the lowest surface their clumps rest on, read from the relief when the blast
 * arrived, before the crater is dug: without the crater's floor read again, the crater, the cloud's own source, is cut out of
 * the dust (six bunker-busters at one spot: the bomb hole clear air under a flat dust ceiling a few blocks over the eye).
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
        CloudModel m = CloudModel.buried(BlastSource.buried(-10, 0), AIR, law, false, GroundDust.Ground.BARE).ejecta(law, GroundMaterial.DIRT);
        assertEquals(law.craterRadius(CraterModel.Soil.DRY), m.crater, 1e-9, "the cloud knows the crater its bomb digs");
        double bottom = -law.craterDepth(CraterModel.Soil.DRY);
        for (double t : new double[]{2, 8, 16, 23, 45}) {
            float[] o = new float[HeroShape.TEXELS * 4];
            assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0));
            double base = o[21];
            assertEquals(0, base, 1e-3, t + " s: level ground, the skirt stands on it");
            // over the crater's middle, near its floor or as deep as the skirt stands, whichever is higher: clear before
            double x = 0, y = -0.9 * Math.min(-bottom, o[24]);
            assertEquals(0, skirt(o, x, y, 0), 0, t + " s: before, the crater is cut out of the dust");
            HeroShape.sink(o, 0, bottom);
            assertEquals(bottom, o[50], 1e-4, t + " s: the skirt rests on the crater's floor");
            double inside = skirt(o, x, y, 0), above = skirt(o, x, 0.5, 0);
            assertTrue(inside > 0.2 * above, t + " s: dust in the crater " + inside + " against " + above + " over its rim");
            assertTrue(o[41] <= bottom + 1e-3, t + " s: the box reaches the crater's floor, " + o[41]);
            // never up: a floor already lower stays
            HeroShape.sink(o, 0, bottom + 3);
            assertEquals(bottom, o[50], 1e-4, t + " s: a higher floor never lifts the dust's floor");
        }
    }

    /**
     * The client's crater is the server's ({@code Craters.dig}, {@code Warheads.BunkerBlast.crater}): one bowl in the ground's soil,
     * dug wherever the ground lies within the bowl's depth plus a block of the charge; a bomb's ejecta crater in the soil at
     * its bore's mouth.
     */
    @Test
    void cloudsKnowTheServersCrater() {
        BlastSource drone = BlastSource.of(WeaponType.DRONE, false);
        double kg = drone.chargeKg();
        for (GroundMaterial g : new GroundMaterial[]{GroundMaterial.DIRT, GroundMaterial.STONE, GroundMaterial.SNOW}) {
            CraterModel.Soil soil = g.soil();
            double depth = CraterModel.chargeDepth(kg, soil), radius = CraterModel.chargeRadius(kg, soil);
            for (double hob : new double[]{0, 0.7, 0.5 * (depth + 1), depth + 0.99, depth + 1.01, 30}) {
                CloudModel m = new CloudModel(drone, AIR, BlastTarget.of(g, kg, hob), hob, GroundDust.Ground.BARE);
                assertEquals(CraterModel.digs(depth, hob) ? radius : 0, m.crater, 1e-9, g + " at " + hob + " m");
                assertEquals(hob <= depth + 1, m.crater > 0, g + " at " + hob + " m: the server digs within the depth plus a block");
            }
        }
        assertEquals(0, new CloudModel(drone, AIR, BlastTarget.of(GroundMaterial.WATER, kg, 0), 0, GroundDust.Ground.BARE).crater, 0,
                "water keeps no crater");
        BlastSource gas = new BlastSource(WeaponType.BUNKER, 8.5, 0, true, true);
        assertEquals(0, new CloudModel(gas, AIR, false).crater, 0, "a vent's gas digs none");
        BuriedBlast law = new BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
        CloudModel bomb = CloudModel.buried(BlastSource.buried(-10, 0), AIR, law, false, GroundDust.Ground.BARE);
        for (GroundMaterial g : new GroundMaterial[]{GroundMaterial.DIRT, GroundMaterial.STONE, GroundMaterial.SNOW})
            assertEquals(law.craterRadius(g.soil()), bomb.ejecta(law, g).crater, 1e-9, "a bomb's crater in " + g + " at the mouth");
        assertEquals(0, bomb.ejecta(law, GroundMaterial.WATER).crater, 0, "a bomb under water digs none");
    }

    /** No part with dust, no crater reading: nothing moves (a cloud without low parts, a crater with no loaded column). */
    @Test
    void sinkLeavesWhatHasNoFloor() {
        BuriedBlast law = new BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
        CloudModel m = CloudModel.buried(BlastSource.buried(-10, 0), AIR, law, false, GroundDust.Ground.BARE).ejecta(law, GroundMaterial.DIRT);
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
