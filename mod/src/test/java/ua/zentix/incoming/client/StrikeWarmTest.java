package ua.zentix.incoming.client;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.HobBlast;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A strike's frame: what is made ready at world entry, and laws computed once where several parts ask, with the very same numbers. */
class StrikeWarmTest {
    @Test
    void packagesExistAndLeaveOthersAlone() {
        for (String p : StrikeWarm.PACKAGES)
            assertTrue(Files.isDirectory(Path.of("src/main/java/ua/zentix/incoming", p.replace('.', '/'))), p);
        assertTrue(StrikeWarm.wanted("ua.zentix.incoming.client.fx.smoke.Puffs$Puff"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.mixin.sable.Anything"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.compat.SubLevels"));
        assertFalse(StrikeWarm.wanted("ua.zentix.incoming.Incoming"));
    }

    @Test
    void lawsGiveNumbers() {
        assertTrue(Double.isFinite(StrikeWarm.laws()));
    }

    /** An end's nodes at once are the nodes one by one, to the bit; its matter their sum. */
    @Test
    void anEndAtOnceIsItsNodesOneByOne() {
        int n = RibbonNoise.END_PIECES;
        double[] at = new double[n + 1], share = new double[n + 1];
        for (double tau = 1e-4; tau < 500; tau *= 1.07) {
            RibbonNoise.end(tau, at, share);
            double sum = 0;
            for (int k = 0; k <= n; k++) {
                assertEquals(recursive(k, tau), at[k], 0, "node " + k + " at " + tau);
                assertEquals(RibbonNoise.endAt(k, tau), at[k], 0);
                assertEquals(RibbonNoise.endShare(k, tau), share[k], 0);
                if (k > 0) sum += 0.5 * (share[k - 1] + share[k]) * (at[k] - at[k - 1]);
            }
            assertEquals(sum, RibbonNoise.endMatter(tau), 0);
        }
    }

    /** The law of {@link RibbonNoise#endAt} as it is defined: each node from the one before it. */
    private static double recursive(int k, double tau) {
        double[] depths = {3, 0.8, 0.18};
        double e = RibbonNoise.edge(tau);
        if (k <= 0) return 0;
        if (k >= RibbonNoise.END_PIECES) return e;
        double prev = recursive(k - 1, tau), gap = 0.5 * (e - prev) / (RibbonNoise.END_PIECES - k + 1);
        double x = tau > depths[k - 1] ? Math.sqrt(2 * Math.log(tau / depths[k - 1])) : 0;
        return Math.clamp(x, prev + gap, e - (RibbonNoise.END_PIECES - k) * gap);
    }

    /** The wave's layer top is the same over every ground: a column that is given it is the column that finds it. */
    @Test
    void aColumnGivenItsTopIsTheSame() {
        for (double hob : new double[]{0, 3, 12}) for (double r = 0.1; r < 200; r *= 1.6) for (var s : java.util.List.of(DustModel.Surface.FIELD, DustModel.Surface.COVERED)) {
            double kt = 1e-4, top = DustModel.waveTop(r, hob, kt, HobBlast.positivePhaseSeconds(r, hob, kt));
            assertEquals(DustModel.chemical(r, hob, kt, 3, s), DustModel.chemical(r, hob, kt, 3, s, top));
        }
    }
}
