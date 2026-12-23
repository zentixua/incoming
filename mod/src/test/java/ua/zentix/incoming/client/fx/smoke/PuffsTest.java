package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.blast.law.Thermal;
import ua.zentix.base.api.SiteAir;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Smoke emissions: thermal rise, mass, life in thickness, general calculation of thermals, wave duration and end of the source. */
class PuffsTest {
    /** One frame's strip pieces. */
    private record Blob(double y, double sh, double soot, double dust) {}

    private static List<Blob> frame(Puffs p, double seconds) {
        List<Blob> out = new ArrayList<>();
        p.draw(seconds, (ax, ay, az, sa, sootA, dustA, bx, by, bz, sb, sootB, dustB, r, g, b, alongA, alongB, ageA, ageB) -> {
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            out.add(new Blob(0.5 * (ay + by), 0.5 * (sa + sb), 0.5 * (sootA + sootB) * len, 0.5 * (dustA + dustB) * len));
        });
        return out;
    }

    /** A frame's matter, with the mean height and width of its pieces. */
    private static Blob whole(List<Blob> pieces) {
        double y = 0, sh = 0, soot = 0, dust = 0;
        for (Blob b : pieces) {
            y += b.y / pieces.size();
            sh += b.sh / pieces.size();
            soot += b.soot;
            dust += b.dust;
        }
        return new Blob(y, sh, soot, dust);
    }

    /**
     * Burning debris (as in {@code Exhaust.debris}): for 0,1 s - 17,5 kJ of wood fire, 70% - into the air, soot
     * 0,015 kg per 12,4 MJ. The ejection floats up with its heat, grows and melts in seconds; soot is the one that burned.
     */
    @Test
    void debrisPuffRisesAndFades() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.2f, 0.2f, 0.2f, 1);
        double watts = FirePlume.BLOCK_WATTS * 0.1;
        p.add(0, 10, 0, 0, FirePlume.CONVECTIVE * watts, 800, 0.5, FirePlume.SOOT_PER_JOULE * watts, 0, 0, Double.NaN);
        assertEquals(1, p.size());
        Blob a = whole(frame(p, 0.5)), b = whole(frame(p, 3));
        assertEquals(FirePlume.SOOT_PER_JOULE * watts, a.soot, 0.02 * a.soot, "soot - burnt wood");
        assertTrue(b.y > a.y, "pops up: " + a.y + " → " + b.y);
        assertTrue(b.sh > a.sh, "growing: " + a.sh + " → " + b.sh);
        // melts when the thickness across the middle is below the threshold: a gram of soot has seconds, not minutes
        List<Blob> late = frame(p, 120);
        assertTrue(late.isEmpty(), "still visible after 2 minutes");
    }

    /** The smoldering aerosol becomes dust with the same attenuation: the thickness of the billows is its mass × its attenuation. */
    @Test
    void aerosolKeepsItsOwnExtinction() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.71f, 0.68f, 0.65f, 2);
        double kg = 0.2, k = 4.4e3;
        p.add(0, 0, 0, 0, 1e6, 600, 3, 0, kg, k, Double.NaN);
        Blob b = whole(frame(p, 1));
        float w = SmokeOptics.dustAlbedo(0.68f);
        assertEquals(kg * k, b.dust * SmokeOptics.dustK(SmokeOptics.dustAlbedo(0.71f), w, SmokeOptics.dustAlbedo(0.65f)), 0.02 * kg * k);
    }

    /** The wave sweeps away the smoke: after the deadline there is no release. A source without new emissions ends on its own when the released ones have melted. */
    @Test
    void waveEndsThePuffAndTheSourceEndsByItself() {
        Puffs p = new Puffs(SiteAir.STANDARD, 0.7f, 0.7f, 0.7f, 3);
        p.add(0, 0, 0, 0, 1e6, 600, 3, 0, 0.2, 4.4e3, 2.0);
        assertFalse(frame(p, 0.5).isEmpty());
        assertFalse(p.ended(), "just fed, release alive");
        assertFalse(frame(p, 1.9).isEmpty());
        assertTrue(frame(p, 2.1).isEmpty(), "the wave passed - the smoke remained");
        assertTrue(p.ended(), "without emissions longer than QUIET and without living ones - the end");
        // thinner than the threshold from the very beginning - not an outlier
        p = new Puffs(SiteAir.STANDARD, 0.7f, 0.7f, 0.7f, 4);
        p.add(0, 0, 0, 0, 1e3, 600, 3, 1e-9, 0, 0, Double.NaN);
        assertEquals(0, p.size());
    }

    /** Thermals of close buoyancy and radius - one calculation (thousands of steps RK4 for release would cost frames). */
    @Test
    void similarPuffsShareOneThermal() {
        Thermal a = Puffs.thermal(SiteAir.STANDARD, 1.0e5, 800, 0.5), b = Puffs.thermal(SiteAir.STANDARD, 1.1e5, 810, 0.52);
        assertSame(a, b);
    }
}
