package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Trail sources: one nobody fed still ends, and strip pieces of different puffs never share an identity (review of #865, minors 1, 2). */
class TrailSourceReviewTest {
    @BeforeEach
    void noTrails() {
        Puffs.forgetTrails();
    }

    private static final SmokeGrid.Sink NONE = new SmokeGrid.Sink() {
        @Override
        public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                            double water, float r, float g, float b, double kelvin, double rise) {}

        @Override
        public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                          double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise, double alongA,
                          double alongB, double ageA, double ageB) {}
    };

    /**
     * A trail source nobody fed (a clod that stops within {@code Exhaust.PUFF_S}, a strike's drops whose sparks a full pool refused)
     * ends a quiet second after its first draw; else it stays among SmokeGrid's sources until the world changes.
     */
    @Test
    void anUnfedTrailSourceEnds() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.54f, 0.51f, 0.47f, 3).trail();
        for (double t = 0; t < 60; t += 1) p.emit(t, NONE);
        assertTrue(p.ended(), "a trail source nobody fed ends after its quiet second");
    }

    /**
     * One node lays up to 2·END_PIECES pieces (a lone puff's two ends) and a piece on, so each node's pieces count from their own
     * slot and never take the next puff's identities: the snapshot's rates (by identity) would move one piece by another's motion.
     */
    @Test
    void stripIdentitiesAreUniqueWithinAFrame() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.2f, 0.19f, 0.18f, 5).trail();
        // two trails of one source (a strike's drops): a lone puff and a run of three
        p.add(0, 0, 10, 0, 0, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
        for (int i = 0; i < 3; i++) p.add(1, 30 + 5 * i, 10, 0, 0.1 * i, 1e4, 600, 0.3, 1e-4, 0, 0, Double.NaN);
        Map<Integer, Integer> seen = new HashMap<>();
        int[] next = {0};
        List<String> dup = new ArrayList<>();
        p.emit(0.3, new SmokeGrid.Sink() {
            @Override
            public void slot(int id) {
                next[0] = id;
            }

            private void entry() {
                int id = next[0]++;
                if (seen.merge(id, 1, Integer::sum) > 1) dup.add(Integer.toString(id));
            }

            @Override
            public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot, double dust,
                                double water, float r, float g, float b, double kelvin, double rise) {
                entry();
            }

            @Override
            public void strip(double ax, double ay, double az, double sha, double sva, double sootA, double dustA, double bx, double by, double bz,
                              double shb, double svb, double sootB, double dustB, float r, float g, float b, double kelvin, double rise, double alongA,
                              double alongB, double ageA, double ageB) {
                entry();
            }
        });
        assertFalse(seen.isEmpty());
        assertTrue(dup.isEmpty(), "pieces of different puffs share identities " + dup);
    }
}
