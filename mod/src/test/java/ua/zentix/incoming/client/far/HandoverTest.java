package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.strike.WeaponType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Old clouds hand over from puffs to the fog-tint haze ({@link FarBlasts#handover}) continuously: nothing before the apex,
 * all of it by {@link FarBlasts#HANDOVER} apex times after it, and no step on any tick between (the advisor's "old clouds
 * hand over to the shared haze rather than merge into puff groups": the merge was a pop source).
 */
class HandoverTest {
    @Test
    void handoverIsContinuousAndComplete() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET, WeaponType.LOITER}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), CloudModel.Air.STANDARD);
            double top = Math.max(m.topSeconds, 1);
            assertEquals(0, FarBlasts.handover(m, 0.99 * top), w + ": before the apex");
            assertEquals(1, FarBlasts.handover(m, (1 + FarBlasts.HANDOVER) * top + 0.01), w + ": done");
            double last = 0;
            for (double t = 0; t < (2 + FarBlasts.HANDOVER) * top; t += 0.05) {
                double h = FarBlasts.handover(m, t);
                assertTrue(h >= last - 1e-12, w + ": never back");
                assertTrue(h - last <= 1.5 * 0.05 / (FarBlasts.HANDOVER * top) + 1e-9, w + ": no step at " + t);
                last = h;
            }
        }
    }
}
