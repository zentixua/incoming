package ua.zentix.incoming.client.fx.grid;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.*;
import ua.zentix.incoming.strike.WeaponType;

class DiagTest {
    @Test
    void diag() {
        CloudModel m = GridGatesTest.model(WeaponType.MISSILE);
        GridStrike s = GridGatesTest.strike(m, 0);
        for (double t : new double[] {0.5, 1, 2, 3, 5, 7, 10}) {
            s.live(t);
            MatterGrid g = s.grid;
            double w = 0, y = 0, y2 = 0, r2 = 0, v = g.cell * g.cell * g.cell;
            for (MatterGrid.Brick b : g.sorted()) for (int i = 0; i < MatterGrid.N; i++) {
                double q = b.q[i]; if (q == 0) continue;
                double cx = (b.bx * 16 + i % 16 + .5) * g.cell - 100, cy = (b.by * 16 + (i / 16) % 16 + .5) * g.cell - 64, cz = (b.bz * 16 + i / 256 + .5) * g.cell + 40;
                w += q * v; y += q * v * cy; y2 += q * v * cy * cy; r2 += q * v * (cx * cx + cz * cz);
            }
            double[] vt = s.flow.vortex(t);
            System.out.printf("t=%.1f cell=%.1f soot %.0f yc=%.1f sy=%.1f sr=%.1f | H=%.1f R=%.1f w=%.2f vortexY=%.1f emitted=%.0f/%.0f/%.0f%n", t, g.cell, w, y / w,
                Math.sqrt(y2 / w - (y / w) * (y / w)), Math.sqrt(r2 / w / 2), m.height(t), m.radius(t), m.rise(t), vt[1] - 64, s.source.emitted[0], s.source.emitted[1], s.source.emitted[2]);
        }
    }
}
