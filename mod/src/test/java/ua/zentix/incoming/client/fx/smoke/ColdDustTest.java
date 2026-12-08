package ua.zentix.incoming.client.fx.smoke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

/**
 * Dust raised without heat (a collapse, a bomb's entry: {@link CloudModel#dust}) does not rise as a thermal and is drawn as ground
 * dust lying on the ground under it, never as a cap: a cap is a plateau with a sharp edge at the height the dust started, and drifted
 * over lower ground it draws a flat underside with clear air under it (a bunker-buster's collapse dust at 85 s: 1.2 /m from 6 m
 * over a meadow, 0 below, from the eye of a player standing in it).
 */
class ColdDustTest {
    private static final float[] W = {0.6f, 0.55f, 0.5f};
    private static final CloudModel.Air AIR = new CloudModel.Air(CloudModel.N_STANDARD, 4, 0, 0.1, (int) Stability.C, 0.5);
    /** The meadow the dust drifts over: this far under the ground the dust started on. */
    private static final double LOWER = 6;

    @Test
    void heatlessDustLiesOnTheGroundUnderIt() {
        BlastSource none = new BlastSource(WeaponType.BUNKER, 0, 0, true, true);
        for (double volume : new double[]{30, 300, 3000}) {
            CloudModel m = CloudModel.dust(none, AIR, volume, Math.cbrt(3 * volume / (4 * Math.PI)));
            assertEquals(0, m.buoyancy, 0, "no heat");
            for (double t : new double[]{2, 20, 85}) {
                if (t >= m.life()) continue;
                String at = volume + " m³ at " + t + " s";
                float[] o = new float[HeroShape.TEXELS * 4];
                assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0), at + ": drawn");
                assertEquals(0, o[6], 0, at + ": no cap");
                double peak = o[57];
                assertTrue(peak > 0, at + ": ground dust");
                double x = o[52], z = o[54], r = o[55];
                LowGround g = new LowGround();
                g.build((bx, bz) -> -LOWER, x - r, z - r, x + r, z + r, -LOWER, 0);
                double foot = HeroShape.lowSmooth(o, 0, x, -LOWER + 0.5, z, g.at(x, z), g.floorAt(x, z));
                assertTrue(foot > 0.5 * peak, at + ": the dust stands on the lower ground under it (" + foot + " /m against its peak " + peak + ")");
            }
        }
    }

    /**
     * Its extinction per kilogram is its own ({@link HeroShape#HEATLESS_FINE} of the fines'), held to street-level collapse
     * footage, not the thrown-out skirt's ({@link HeroShape#SKIRT_FINE}): at the skirt's share a cruise missile's town collapse was
     * a faint wisp, at the fines' whole a bunker-buster's collapse dust was a brown wall at the eye of a player in it.
     */
    @Test
    void heatlessDustHasItsOwnExtinction() {
        CloudModel m = CloudModel.dust(new BlastSource(WeaponType.BUNKER, 0, 0, true, true), AIR, 300, Math.cbrt(3 * 300 / (4 * Math.PI)));
        for (double t : new double[]{2, 20, 85}) {
            float[] skirt = new float[HeroShape.TEXELS * 4], all = new float[HeroShape.TEXELS * 4];
            assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, skirt, 0));
            assertTrue(HeroShape.write(m, t, W, W, W, 1, true, 1, all, 0));
            assertEquals(all[57], skirt[57], 1e-6 * all[57], t + " s: the skirt's share does not reach it");
        }
    }

    /**
     * A cruise missile's town collapse (64 blocks, 7.7 m³ of material, in a light wind) stands as a dense mass at street level
     * for tens of seconds: footage shows the street inside it seen 10-20 m deep (est.), by Koschmieder (V = 3.9/σ) 0.2-0.4 /m,
     * so at least 0.2 /m through its first minute (at the skirt's share it was a faint wisp, 0.09 /m at 52 s).
     */
    @Test
    void aTownCollapseIsDenseDustAtStreetLevelForAMinute() {
        CloudModel.Air light = new CloudModel.Air(CloudModel.N_STANDARD, 1, 0, 0.1, (int) Stability.C, 0.5);
        double volume = 64 * 0.12;
        CloudModel m = CloudModel.dust(new BlastSource(WeaponType.MISSILE, 0, 0, true, true), light, volume,
                Math.cbrt(3 * volume / (4 * Math.PI)));
        for (double t : new double[]{10, 30, 52, 60}) {
            float[] o = new float[HeroShape.TEXELS * 4];
            assertTrue(HeroShape.write(m, t, W, W, W, 1, true, HeroShape.SKIRT_FINE, o, 0));
            assertTrue(o[57] >= 0.2, t + " s: " + o[57] + " /m");
        }
    }
}
