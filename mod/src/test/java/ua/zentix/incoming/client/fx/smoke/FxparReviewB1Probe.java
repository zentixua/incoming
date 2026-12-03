package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review probes (fxpar, independent review of B1 "trails as ribbons only"). Each test states the behaviour the code should
 * have and fails on the reviewed head where the finding holds.
 */
class FxparReviewB1Probe {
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
     * Finding 1 (minor): a trail source that never gets a puff (made at the first call, fed only after {@code Exhaust.PUFF_S}; a clod
     * that stops within 0.1 s, a strike's drops whose sparks were refused by a full pool) has {@code lastFed} NaN, never closes and
     * stays in SmokeGrid's sources (drawn every frame) until the world changes.
     */
    @Test
    void anUnfedTrailSourceEnds() {
        Puffs p = new Puffs(CloudModel.Air.STANDARD, 0.54f, 0.51f, 0.47f, 3).trail();
        for (double t = 0; t < 60; t += 1) p.emit(t, NONE);
        assertTrue(p.ended(), "a trail source nobody fed ends after its quiet second");
    }

    /**
     * Finding 2 (minor, latent): {@code Puffs.strips} numbers each kept node {@code slot(3·id)}, but one node can lay up to
     * 2·END_PIECES = 8 pieces (a lone puff) or END_PIECES + 1 = 5 (a run's old end), so its pieces take the identities of the next
     * puffs' pieces. The Sink contract (identity names the same matter every frame, later pieces count on from the slot) breaks:
     * SmokePreparation's snapshot rates (lookup by id, last writer wins) would extrapolate one piece by another's motion if trail
     * sources were ever budgeted. Expected: identities within one emit are unique.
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
        System.out.println("PROBE slots: " + seen.size() + " identities, repeated: " + dup);
        assertFalse(seen.isEmpty());
        assertTrue(dup.isEmpty(), "pieces of different puffs share identities " + dup);
    }
}
