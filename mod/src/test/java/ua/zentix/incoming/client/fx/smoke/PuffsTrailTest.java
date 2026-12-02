package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Smoke a moving thing leaves behind it ({@link Puffs#trail}: burning debris, a spent booster, a clod's dust) is one strip
 * through its puffs: the strips hold the puffs' matter whole, their places along the matter run on with the path, and a lone
 * puff is a short strip of its own.
 */
class PuffsTrailTest {
    /** One strip piece: matter of the piece (linear between ends), places along it. */
    private record Piece(double soot, double dust, double alongA, double alongB) {}

    private static List<Piece> frame(Puffs p, double seconds) {
        List<Piece> out = new ArrayList<>();
        p.emit(seconds, new SmokeGrid.Sink() {
            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float dustR, float dustG, float dustB, double kelvin, double rise) {
                throw new AssertionError("a trail lays strips, not clumps");
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise,
                              double alongA, double alongB, double ageA, double ageB) {
                double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
                out.add(new Piece(0.5 * (sootA + sootB) * len, 0.5 * (dustA + dustB) * len, alongA, alongB));
            }
        });
        return out;
    }

    @Test
    void stripsHoldThePuffsMatter() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 5).trail();
        double soot = 1e-4, total = 0;
        // a piece flying at ~10 m/s, a puff every 0.1 s
        for (int i = 0; i < 12; i++) {
            p.add(i, 20 - 0.2 * i, 0, 0.1 * i, 2e4, 600, 0.5, soot, 0, 0, Double.NaN);
            total += soot;
        }
        List<Piece> pieces = frame(p, 1.25);
        assertEquals(11, pieces.size(), "one strip through twelve puffs");
        double sum = 0, along = -1;
        for (Piece c : pieces) {
            sum += c.soot;
            assertTrue(c.alongB > c.alongA && c.alongA >= along, "places run on along the trail");
            along = c.alongA;
        }
        assertEquals(total, sum, 0.02 * total, "the strip holds the puffs' soot");
    }

    @Test
    void aStillSourceStillLaysAColumnAndALonePuffIsAShortStrip() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.6f, 0.58f, 0.55f, 6).trail();
        p.add(0, 0, 0, 0, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> one = frame(p, 0.2);
        assertEquals(1, one.size(), "a lone puff");
        assertEquals(2, one.getFirst().dust * SmokeGrid.dustK(SmokeGrid.dustAlbedo(0.6f), SmokeGrid.dustAlbedo(0.58f), SmokeGrid.dustAlbedo(0.55f)), 0.02,
                "its strip holds its extinction");
        p.add(0, 0, 0, 0.1, 0, CloudModel.T_AIR_K, 0.3, 0, 2, 1, Double.NaN);
        List<Piece> two = frame(p, 0.3);
        assertEquals(1, two.size(), "two puffs at one spot are one piece");
        assertEquals(Puffs.CHAIN_FLOW * 0.1, two.getFirst().alongB - two.getFirst().alongA, 1e-9, "the gas leaving it moves the place along");
    }
}
