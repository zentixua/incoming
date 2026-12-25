package ua.zentix.incoming.client.matter.source;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.CloudModel;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.source.WindProfile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindProfileTest {
    @Test
    void aTallCellHasTheMeanOfTheLowOnesInIt() {
        for (double stirred : new double[]{0, 37, 100}) {
            double sum = 0; for (int i = 0; i < 256; i++) sum += WindProfile.mean(i, i + 1, stirred);
            assertEquals(sum / 256, WindProfile.mean(0, 256, stirred), 1e-9);
        }
        assertEquals(1, WindProfile.at(10), 1e-9); assertEquals(WindProfile.at(100), WindProfile.at(2500), 0);
        assertEquals(WindProfile.mean(0, 1, 60), WindProfile.mean(50, 60, 60), 1e-9, "mixed air has one wind");
    }

    @Test
    void theCloudMixesTheGroundsAirAndLeavesIt() {
        double before = 0, end = CloudModel.stabilizationSeconds(15), life = MushroomModel.lifeSeconds(15);
        for (double t = 0; t <= end; t += .5) { double h = Mushroom.stirred(15, 0, true, 1, 1, t); assertTrue(h >= before && h - before < 10, t + " s: " + h); before = h; }
        assertEquals(WindProfile.EVEN, before, 0);
        assertEquals(.1 * Mushroom.stirred(15, 0, true, 1, 1, 20), Mushroom.stirred(15, 0, true, .1, 10, 2), 1e-9, "a small one alike");
        assertEquals(0, Mushroom.stirred(15, 0, true, 1, 1, life), 0); assertEquals(0, Mushroom.stirred(15, 0, true, 1, 1, Double.NaN), 0);
        assertTrue(Mushroom.stirred(15, 0, true, 1, 1, life - 1) < 1);
    }
}
