package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The pall ladder in a closed loop (review probes of PR #812, round 2). The real {@link PallPass.Detail} runs against a scene
 * whose GPU parts follow the rung the way the GPU does; the composites are reported (the frame ran the dust pass, as
 * {@code PallPass.poll} reports them), but the wall foreground has nothing to step: only the haze level is left and its haze
 * starts at the eye ({@code fx_pall_composite} aroundEye: wallForeground is not called), or no mushroom or smoke lies inside
 * the dust's span. Then {@link PallPass.Step#coarseMedium} saves nothing, yet the estimate scales the whole composite part by
 * {@link PallPass#COMPOSITE_COARSE} between rungs 9 and 10.
 */
class PallLadderReview2ProbeTest {
    private static final long MS = 1_000_000L;
    private static final double B = PallPass.Quality.MEDIUM.budget;

    /** Parts at MEDIUM's rung (ms): rest, rays, near volume, composites; {@code saved}: the share coarseMedium halves. */
    private record Scene(double rest, double rays, double near, double composite, double saved) {
        private static PallPass.Step from() {
            return PallPass.LADDER[PallPass.Quality.MEDIUM.step()];
        }

        double raysAt(int k) {
            return rays * PallPass.LADDER[k].cost() / from().cost();
        }

        double nearAt(int k) {
            return near * PallPass.LADDER[k].volumeCost() / from().volumeCost();
        }

        double compositeAt(int k) {
            return composite - (PallPass.LADDER[k].coarseMedium() ? saved * (1 - PallPass.COMPOSITE_COARSE) : 0);
        }

        double at(int k) {
            return rest + raysAt(k) + nearAt(k) + compositeAt(k);
        }
    }

    private static int run(Scene s, boolean reportComposite) {
        PallPass.Detail d = new PallPass.Detail();
        d.setting(PallPass.Quality.MEDIUM);
        long clock = 0;
        for (int i = 0; i < 125 + 60 * 62; i++) {
            clock += 16 * MS;
            int k = d.level;
            // a heavy moment first (the flash, a firestorm's peak): 2 s at 1.6 × every part, then a minute of the steady scene
            double spike = i < 125 ? 1.6 : 1.0;
            d.sample(spike * s.at(k), spike * s.raysAt(k), 0, 0, spike * s.nearAt(k), reportComposite ? spike * s.compositeAt(k) : 0,
                    d.generation, clock);
        }
        return d.level;
    }

    private static int finestFitting(Scene s) {
        for (int k = PallPass.Quality.MEDIUM.step(); k < PallPass.LADDER.length; k++) {
            if (s.at(k) <= PallPass.Detail.UP_SHARE * B) return k;
        }
        return PallPass.LADDER.length - 1;
    }

    /**
     * Eye in the late haze (dust pass on, wall foreground idle), MEDIUM, parts at rung 2: rest 1.5, rays 18, near 2,
     * composites 8 ms. Rung 9 costs 13.02 ms, under the 13.5 the ladder climbs at; the floor (rung 10) 12.38. The estimate
     * from 10 to 9 adds 8 × (1/0.82 − 1) = 1.76 ms of composite the GPU never spends: 14.78 ms, so the ladder stays on the floor
     * (13.02 without that term).
     */
    @Test
    void idleWallForegroundDoesNotKeepTheFloor() {
        Scene s = new Scene(1.5, 18, 2, 8, 0);
        int fits = finestFitting(s);
        assertEquals(PallPass.LADDER.length - 2, fits, "the scene: rung 9 fits, " + String.format(Locale.ROOT, "%.2f ms", s.at(fits)));
        int level = run(s, true);
        assertTrue(level <= fits, "rung " + level + " a minute later, true cost " + String.format(Locale.ROOT, "%.2f", s.at(level))
                + " ms; rung " + fits + " costs " + String.format(Locale.ROOT, "%.2f", s.at(fits)) + " ms of the "
                + String.format(Locale.ROOT, "%.1f", PallPass.Detail.UP_SHARE * B) + " the ladder climbs at");
    }

    /** Control: the same scene with no composite part reported climbs back to rung 9. */
    @Test
    void controlWithoutCompositeClimbsBack() {
        Scene s = new Scene(1.5, 18, 2, 8, 0);
        assertEquals(finestFitting(s), run(s, false));
    }
}
