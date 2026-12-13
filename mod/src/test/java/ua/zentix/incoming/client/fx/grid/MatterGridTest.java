package ua.zentix.incoming.client.fx.grid;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** The matter grid's transport law: conservation, motion, walls, settling, determinism, level change. */
class MatterGridTest {
    static Flow wind(double ux, double uy, double uz, double k) {
        return new Flow() {
            @Override
            public void velocity(double x, double y, double z, double t, double[] out) {
                out[0] = ux;
                out[1] = uy;
                out[2] = uz;
            }

            @Override
            public void diffusivity(double x, double y, double z, double t, double cell, double[] out) {
                out[0] = k;
                out[1] = k;
            }

            @Override
            public double maxSpeed(double t) {
                return Math.max(Math.abs(ux), Math.max(Math.abs(uy), Math.abs(uz)));
            }

            @Override
            public double maxDiffusivity(double t, double cell) {
                return k;
            }
        };
    }

    static double[] centroid(MatterGrid g) {
        double w = 0, x = 0, y = 0, z = 0, v = g.cell * g.cell * g.cell;
        for (MatterGrid.Brick b : g.sorted())
            for (int i = 0; i < MatterGrid.N; i++) {
                double q = b.q[i] + b.q[MatterGrid.N + i] + b.q[2 * MatterGrid.N + i];
                if (q == 0) continue;
                double cx = (b.bx * MatterGrid.B + i % MatterGrid.B + 0.5) * g.cell, cy = (b.by * MatterGrid.B + (i / MatterGrid.B) % MatterGrid.B + 0.5) * g.cell,
                        cz = (b.bz * MatterGrid.B + i / (MatterGrid.B * MatterGrid.B) + 0.5) * g.cell;
                w += q * v;
                x += q * v * cx;
                y += q * v * cy;
                z += q * v * cz;
            }
        return new double[] {x / w, y / w, z / w, w};
    }

    @Test
    void windCarriesMatterAndConservesIt() {
        MatterGrid g = new MatterGrid(1, MatterGrid.Blocks.NONE, wind(7, 0, -3, 0.5));
        g.deposit(10, 40, 10, 3, 3, new double[] {100, 50, 0});
        double before = g.total(0) + g.total(1);
        for (int i = 0; i < 100; i++) g.step(i * 0.05, 0.05);
        double[] c = centroid(g);
        assertEquals(before, c[3], before * 2e-3, "mass kept to fp16 stochastic rounding");
        assertEquals(10 + 7 * 5, c[0], 0.3);
        assertEquals(10 - 3 * 5, c[2], 0.3);
        assertTrue(g.clamped < 1e-6 * before, "MUSCL with van Leer at CFL 0.9 stays positive: " + g.clamped);
    }

    @Test
    void solidWallStopsMatterAndFloorCollectsSettlingDust() {
        // a closed box of blocks around x 20..30: wind toward it; nothing enters
        MatterGrid.Blocks box = (x, y, z) -> y < 30 || (x >= 20 && x <= 30 && y <= 40 && z >= 0 && z <= 20 && !(x > 20 && x < 30 && y > 30 && y < 40 && z > 0 && z < 20));
        MatterGrid g = new MatterGrid(1, box, wind(4, 0, 0, 0.3));
        g.deposit(10, 35, 10, 2, 2, new double[] {0, 50, 50});
        for (int i = 0; i < 200; i++) g.step(i * 0.05, 0.05);
        double inside = 0;
        for (int x = 21; x < 30; x++) for (int y = 31; y < 40; y++) for (int z = 1; z < 20; z++) inside += g.at(1, x + .5, y + .5, z + .5) + g.at(2, x + .5, y + .5, z + .5);
        assertEquals(0, inside, 0, "a closed room stays empty");
        assertTrue(g.deposited > 1, "coarse dust settles onto the floor: " + g.deposited);
        double left = g.total(1) + g.total(2) + g.deposited;
        assertEquals(100, left, 0.5, "matter plus deposit is conserved");
    }

    @Test
    void stepIsDeterministic() {
        MatterGrid a = new MatterGrid(0.5, MatterGrid.Blocks.floor(30), wind(3, 1, 0, 1)), b = new MatterGrid(0.5, MatterGrid.Blocks.floor(30), wind(3, 1, 0, 1));
        for (MatterGrid g : new MatterGrid[] {a, b}) {
            g.deposit(5, 33, 5, 1.5, 1, new double[] {3, 2, 1});
            for (int i = 0; i < 40; i++) g.step(i * 0.05, 0.05);
        }
        assertEquals(a.bricks(), b.bricks());
        for (MatterGrid.Brick x : a.sorted()) assertArrayEquals(x.q, b.brick(x.bx, x.by, x.bz).q);
    }

    @Test
    void coarsenConservesMatter() {
        MatterGrid g = new MatterGrid(0.5, MatterGrid.Blocks.floor(30), Flow.STILL);
        g.deposit(5, 31, 5, 2, 1, new double[] {3, 2, 1});
        MatterGrid c = g.coarser(Flow.STILL);
        for (int s = 0; s < 3; s++) assertEquals(g.total(s), c.total(s), 1e-4 * g.total(s));
    }

    @Test
    void halfRoundingIsUnbiased() {
        double sum = 0, want = 0;
        for (int i = 0; i < 100000; i++) {
            float v = 1.0003f + i * 1e-7f;
            want += v;
            sum += MatterGrid.toHalf(v, MatterGrid.unit(i, 0, 0, 0, 0));
        }
        assertEquals(want, sum, want * 1e-6);
    }
}
