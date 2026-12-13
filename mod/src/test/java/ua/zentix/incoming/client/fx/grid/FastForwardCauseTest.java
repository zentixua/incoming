package ua.zentix.incoming.client.fx.grid;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.strike.WeaponType;

/** Gate 3's cause: which of the fast-forward's two changes (coarser young level, long steps) moves the column field. */
@EnabledIfEnvironmentVariable(named = "INCOMING_GRID_GATES", matches = "1", disabledReason = "minutes of CPU: run with INCOMING_GRID_GATES=1")
class FastForwardCauseTest {
    @Test
    void cause() {
        CloudModel m = GridGatesTest.model(WeaponType.MISSILE);
        GridStrike live = GridGatesTest.strike(m, 0), coarseLive = GridGatesTest.strike(m, 1), sameLevelFf = GridGatesTest.strike(m, 0),
                again = GridGatesTest.strike(m, 0);
        StringBuilder out = new StringBuilder("GATE3 causes (column tau RMS vs live)\n");
        for (double t : new double[] {20, 120}) {
            live.live(t);
            again.live(t);
            coarseLive.live(t);
            sameLevelFf.fastForward(t);
            double[] a = GridGatesTest.compare(live.grid, again.grid), b = GridGatesTest.compare(live.grid, coarseLive.grid),
                    c = GridGatesTest.compare(live.grid, sameLevelFf.grid);
            out.append(String.format(java.util.Locale.ROOT,
                    " t=%5.1f live again %.1f %%  | young one level coarser, live 0.05 s steps: %.1f %% (%.2f/255, cell %.0f)  | live level, fast-forward steps: %.1f %% (%.2f/255)%n",
                    t, 100 * a[0], 100 * b[0], 255 * b[1], coarseLive.grid.cell, 100 * c[0], 255 * c[1]));
        }
        System.out.print(out);
    }
}
