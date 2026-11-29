package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.DustWallPass;
import ua.zentix.incoming.nuclear.Detonation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The dust is one field for every camera ({@link PallField#drawnColumn}: the haze level the law's held column, the young textured
 * level its transfer), so the blanket seen from a hill or from above stays opaque while the law's column is thick, and a camera
 * inside the dust sees the same dust. Complaint (29.11, 3.14.1): with the eye a few blocks under the haze level's top the ground
 * below it showed clear (the camera inside took its own lighter column, about 700 m of sight) and the haze stood only above the
 * horizon, while from a few blocks higher the same ground was hidden.
 */
class DustOneFieldTest {
    private static final int N = DustWallPass.NODES;

    private static Detonation burst(double kt) {
        return new Detonation(1, new Vec3(0, 64, 0), 64, kt, true, 0, 0, 0, 20_000, 7, 1f, false, 0.35f);
    }

    private record Wave(Detonation d, PallField f, float[] table, double reach, double end) {
        static Wave of(double kt) {
            Detonation d = burst(kt);
            PallField f = new PallField(d);
            return new Wave(d, f, f.waveTableNow(), f.reach(), f.lifetimeEnd());
        }

        int node(double metres) {
            return (int) Math.round(d.blocks(metres) / reach * (N - 1));
        }

        double radius(int j) {
            return j / (double) (N - 1) * reach;
        }

        /** Model time when node j's dust is {@code age} s old. */
        double time(int j, double age) {
            return table[4 * j] + age;
        }

        /** Vertical drawn optical depth at node j, age s. */
        double drawn(int j, double age) {
            return column(j, age)[0];
        }

        double[] column(int j, double age) {
            double[] c = new double[6];
            PallField.drawnColumn(table, N, end, reach, time(j, age), radius(j), 0, 0, c);
            return c;
        }
    }

    /**
     * Complaint (time.md §1.1): a minute after the front the blanket was drawn see-through from outside, 55 % of the light
     * straight down at 1.5 km from 15 kt. From outside the column is the law's to what the screen shows (the haze level,
     * {@link PallField#hazeDepth}): it passes 1 % of the light straight down at one minute (law τ 14.0) and 1.7 % at twenty (τ 5.2),
     * and seen slant (three times the vertical path) it stays opaque through those twenty minutes.
     */
    @Test
    void fromOutsideTheBlanketFollowsTheLaw() {
        Wave w = Wave.of(15);
        int j = w.node(1564);
        double minute = Math.exp(-w.drawn(j, 60)), twenty = Math.exp(-w.drawn(j, 1200));
        assertTrue(minute < 0.011, "straight down at one minute: " + minute);
        assertTrue(twenty > 0.012 && twenty < 0.022, "straight down at twenty minutes: " + twenty);
        for (double age = 60; age <= 1200; age += 30)
            assertTrue(Math.exp(-3 * w.drawn(j, age)) < 0.01, "slant at " + age + " s: " + Math.exp(-3 * w.drawn(j, age)));
    }

    /**
     * From 400 m above the layer, 2 km from a 15 kt surface burst, 70° down, at 70 s and two minutes, the ground stays hidden
     * under the blanket (the transfer alone draws the law's τ 6.7–9 as about 1.9: 15 % of the light). Seen from outside, the haze level draws the law's own depth up to the depth the screen shows (the march's exit, ln 100):
     * the column is that once the textured level has gone (60 s), the law within 1 % up to τ 3.3, and the 70° ray passes under
     * 1 % of the light while the law's column is over 6; the textured young level keeps the transfer.
     */
    @Test
    void fromAboveTheHazeIsTheLaw() {
        Wave w = Wave.of(15);
        int j = w.node(2000);
        double down = Math.sin(Math.toRadians(70));
        for (double age : new double[] {60, 70, 90, 120, 300, 600, 1200}) {
            double[] c = w.column(j, age);
            assertEquals(PallField.hazeDepth(c[3]), c[0], 1e-9 * c[3], "the haze level's column at " + age + " s");
            if (c[3] > 6) assertTrue(Math.exp(-c[0] / down) < 0.01, "70° down at " + age + " s: " + Math.exp(-c[0] / down));
        }
        assertTrue(w.column(j, 70)[3] > 6 && w.column(j, 120)[3] > 6, "the law's column at 70 s and 2 min: " + w.column(j, 70)[3]);
        for (double tau = 0.01; tau <= 3.3; tau += 0.01)
            assertEquals(tau, PallField.hazeDepth(tau), 0.01 * tau, "the haze level's column is the law's at τ " + tau);
        for (double tau = 2; tau < 400; tau *= 1.1)
            assertTrue(PallField.hazeDepth(tau) <= PallField.HAZE_SEEN && PallField.hazeDepth(tau * 1.1) >= PallField.hazeDepth(tau),
                    "held under the march's exit depth, never falling, at τ " + tau);
        // the young textured level: the law through the transfer (the matte face), and between them by the textured share
        double[] young = w.column(j, 10);
        assertEquals(PallField.transfer(young[3]) * (1 + 0.5 * Math.exp(-10 / 1.1)), young[0], 1e-9 * young[0], "at 10 s");
        double[] mid = w.column(j, 42);
        double f = PallField.textured(42);
        double haze = PallField.hazeDepth(mid[3]);
        assertEquals(haze + f * (PallField.transfer(mid[3]) - haze), mid[0], 1e-9 * mid[0], "at 42 s");
    }

    /**
     * Over hard ground (roads, roofs, rock: the table's paved share of the soil's dust) the column seen from above is the hold
     * of the law's column there, as over soil: 15 kt at 1, 1.5 and 2 km, 70 s and two minutes, eye 400 m up, 70° down, the drawn
     * transmission within ×1.5 of the law's, or under 1.5 % where the law's is under 1 % (the hold's most straight down;
     * review probe {@code DustAboveHardGroundProbeTest}).
     */
    @Test
    void hardGroundFromAboveFollowsTheLaw() {
        Wave w = Wave.of(15);
        double down = Math.sin(Math.toRadians(70));
        for (double m : new double[] {1000, 1500, 2000}) {
            int j = w.node(m);
            for (double age : new double[] {70, 120}) {
                double[] soil = new double[6], hard = new double[6];
                PallField.drawnColumn(w.table, N, w.end, w.reach, w.time(j, age), w.radius(j), 0, 0, soil);
                PallField.drawnColumn(w.table, N, w.end, w.reach, w.time(j, age), w.radius(j), 0, 1, hard);
                double law = soil[3] * w.table[4 * j + 1], tLaw = Math.exp(-law / down), tDrawn = Math.exp(-hard[0] / down);
                assertEquals(PallField.hazeDepth(law), hard[0], 1e-6 * law, m + " m, " + age + " s: the hold of the law's column");
                assertTrue(tDrawn < 0.015 && tLaw < 0.01 || tDrawn < 1.5 * tLaw && tDrawn > tLaw / 1.5,
                        m + " m, " + age + " s: drawn T " + tDrawn + ", the law's " + tLaw);
            }
        }
    }

    /** At a shore (the ground water by half, no spray) the world's readers take the hold of the mixed column, as the march draws it. */
    @Test
    void aShoreIsTheMixedColumn() {
        Wave w = Wave.of(15);
        int j = w.node(1000);
        for (double age : new double[] {70, 300}) {
            double[] soil = new double[6], shore = new double[6];
            PallField.drawnColumn(w.table, N, w.end, w.reach, w.time(j, age), w.radius(j), 0, 0, soil);
            PallField.drawnColumn(w.table, N, w.end, w.reach, w.time(j, age), w.radius(j), 0, 0, 0.5, shore);
            assertEquals(PallField.hazeDepth(0.5 * soil[3]), shore[0], 1e-6 * soil[3], age + " s");
        }
    }

    /**
     * The complaint's case: an eye walking up through old haze over the ground under it (15 kt at 1.5 km and 1 Mt at 4.5 km, 2 to
     * 20 minutes; and the low haze near ground zero, 300 m from 15 kt). The ground straight below it is hidden by the dust between
     * them (the column's share under the eye, the eye's readers' profile, {@code dwColumnAbove}), the dust above it by the rest:
     * both from the one column, at every height. No step as the eye passes the haze level's top: the optical depth below the eye
     * grows with height and moves by at most its profile's slope, never by a switch of field (the eye 15 blocks over the floor saw
     * 0.45 of the column's light straight down at one minute where from 28 blocks it saw under 0.01).
     */
    @Test
    void theEyeInTheDustSeesTheSameDust() {
        for (double[] at : new double[][] {{15, 1564}, {1000, 4500}, {15, 300}}) {
            Wave w = Wave.of(at[0]);
            int j = w.node(at[1]);
            for (double age : new double[] {120, 300, 600, 1200}) {
                double[] c = w.column(j, age);
                if (c[0] <= 0) continue;
                double total = c[0], top = c[1], last = 0;
                for (double h = 0; h <= 2 * top; h += 0.25) {
                    float[] eye = {(float) w.radius(j), (float) h, 0};
                    double above = DustSources.eyeDepth(w.table, N, w.end, w.reach, w.time(j, age), eye, 0);
                    double below = total - above;
                    assertTrue(below >= last - 1e-9, at[0] + " kt at " + at[1] + " m, " + age + " s: depth below the eye falls at " + h);
                    assertTrue(below - last <= 1.25 * total * 0.25 / top + 1e-9,
                            at[0] + " kt at " + at[1] + " m, " + age + " s: a step of " + (below - last) + " at " + h + " blocks");
                    last = below;
                }
                assertEquals(total, last, 1e-9, at[0] + " kt at " + at[1] + " m, " + age + " s: over the top the whole column is below");
            }
        }
    }

    /** The march takes no camera input into the dust's density: the frame inputs carry no inside share, the shader no DwSight. */
    @Test
    void theDensityHasNoCameraShare() throws Exception {
        String glsl = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/resources/assets/incoming/shaders/include/dustwall.glsl"));
        assertTrue(!glsl.contains("DwSight") && !glsl.contains("dwSight"), "dustwall.glsl reads no camera share");
        String sources = java.nio.file.Files.readString(java.nio.file.Path.of("src/main/java/ua/zentix/incoming/client/nuclear/DustSources.java"));
        assertTrue(sources.contains("put(p, 5, lit[0], lit[1], lit[2], 0);") && !sources.contains("p[4 * 5 + 3]"), "texel 5's w stays 0");
        assertEquals(PallField.TABLE_ROWS * N * 4, Wave.of(15).table.length, "the table: row 0, the age rows and the spray row");
    }
}
