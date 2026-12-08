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
 * A blast cloud's low dust fills the crater its burst dug ({@link LowGround#lower}): the crater, dug after the blast arrived and
 * read from the world as it is now, is a hollow under the ground the dust stands on, and the dust fills it down to its floor.
 * Without the crater read again the crater, the cloud's own source, was cut out of the dust (six bunker-busters at one spot: the
 * bomb hole clear air under a flat dust ceiling a few blocks over the eye); taken as the ground the whole layer stands on, the
 * dust around it went under the ground.
 */
class CraterDustTest {
    private static final float[] W = {0.6f, 0.55f, 0.5f};
    private static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);

    /** A grid over the shape's low discs on level ground at the blast base (relative frame), read before the crater exists. */
    static LowGround level(float[] o) {
        LowGround g = new LowGround();
        double r = Math.max(o[23], o[55]);
        g.build((x, z) -> 0, -r, -r, r, r, 0, 0);
        return g;
    }

    static double dust(float[] o, LowGround g, double x, double y) {
        return HeroShape.lowSmooth(o, 0, x, y, 0, g.at(x, 0), g.floorAt(x, 0));
    }

    /**
     * A bomb 10 m down (λ 0.75) breaks out over level ground, the relief read before its crater: its skirt fills the crater down
     * to its floor, and the ground two cells past its rim keeps the dust it had.
     */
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
            LowGround g = level(o);
            double cell = 2 * g.half() / (LowGround.N - 1), far = m.crater + 2 * cell;
            double[] around = new double[8];
            for (int k = 0; k < around.length; k++) around[k] = dust(o, g, far + k * cell / 2, 0.5);
            // over the crater's middle, near its floor: clear before
            double x = 0, y = 0.9 * bottom;
            assertEquals(0, dust(o, g, x, y), 0, t + " s: before, the crater is cut out of the dust");
            g.lower(0, 0, m.crater, bottom);
            assertEquals(bottom, g.floorAt(0, 0), 1e-4, t + " s: the floor under the crater's middle is its floor");
            for (double r = 0; r < m.crater; r += 0.5)
                assertTrue(g.floorAt(r, 0) <= bottom + 1e-4, t + " s: the floor at " + r + " m is at or below the crater's, " + g.floorAt(r, 0));
            double inside = dust(o, g, x, y), above = dust(o, g, x, 0.5);
            assertTrue(inside > 0.2 * above, t + " s: dust in the crater " + inside + " against " + above + " over its rim");
            for (int k = 0; k < around.length; k++)
                assertEquals(around[k], dust(o, g, far + k * cell / 2, 0.5), 1e-9, t + " s: the crater takes no dust off the ground "
                        + (far + k * cell / 2) + " m out");
            HeroShape.ground(o, 0, new float[LowGround.TEXELS * 4], 0, g, 0, 0, 0);
            assertTrue(o[41] <= bottom + 1e-3, t + " s: the box reaches the crater's floor, " + o[41]);
            // never up: a floor already lower stays
            g.lower(0, 0, m.crater, bottom + 3);
            assertEquals(bottom, g.floorAt(0, 0), 1e-4, t + " s: a higher floor never lifts the ground");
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

    /** No crater reading moves no ground; a cloud without low parts keeps its bounds. */
    @Test
    void noReadingMovesNothing() {
        BuriedBlast law = new BuriedBlast(WeaponType.BUNKER.spec().warheadTnt(), 10);
        CloudModel m = CloudModel.buried(BlastSource.buried(-10, 0), AIR, law, false, GroundDust.Ground.BARE).ejecta(law, GroundMaterial.DIRT);
        float[] o = new float[HeroShape.TEXELS * 4];
        assertTrue(HeroShape.write(m, 8, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0));
        LowGround g = level(o);
        g.lower(0, 0, m.crater, Double.MAX_VALUE);
        assertEquals(0, g.min(), 0, "no reading");
        o[25] = 0;
        o[57] = 0;
        float[] empty = o.clone();
        g.lower(0, 0, m.crater, -30);
        HeroShape.ground(o, 0, new float[LowGround.TEXELS * 4], 0, g, 0, 0, 0);
        assertTrue(java.util.Arrays.equals(empty, o), "no low dust: its bounds stay");
    }
}
