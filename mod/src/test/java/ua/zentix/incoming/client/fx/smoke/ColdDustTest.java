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
}
