package ua.zentix.incoming.nuclear.model;

import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/**
 * Where the shared strength law, under the nuke's long wave, breaks the walls of an ordinary room, against the failure
 * pressures observed on real buildings: Glasstone 1977, table 5.145 (incident overpressure at which the element fails: glass 0.5–1 psi,
 * wood siding 1–2, unreinforced concrete or cinder block 1.5–5.5, unreinforced brick 3–10).
 */
class WaveLoadTest {
    /** A room 5 wide, 3 high: front wall at z = 0 facing the burst, side walls, floor and roof of the same material. */
    private static Cells room(Stuff wall, Stuff window, int w, int h) {
        return (x, y, z) -> {
            if (y < 0) return Stuff.of(Material.SOIL, 1);
            if (x < 0 || x > w || y > h || z < 0 || z > w) return Stuff.AIR;
            if (x == 3 && y == 1 && z == 0) return window;
            return x == 0 || x == w || y == h || z == 0 || z == w ? wall : Stuff.AIR;
        };
    }

    private static boolean breaks(Cells c, int x, int y, int z, double psi, double kt, boolean roof) {
        double peak = BlastModel.kpa(psi) * 1000;
        double metres = HobBlast.rangeFor(psi, 0, kt);
        WaveLoad load = new WaveLoad(peak, BlastModel.dynamicPressureKpa(peak / 1000) * 1000, HobBlast.positivePhaseSeconds(metres, 0, kt));
        if (!roof && Break.breaks(Break.ask(c, x, y, z, peak, load.blow(4, load.closed(1)), 0, 0, 1))) return true;
        double p = load.closed(roof ? 0 : 1);
        return Break.breaks(Break.ask(c, x, y, z, p, load.held(p), 0, 0, 0));
    }

    /** Lowest pressure, psi, at which the wall facing the burst, its window or the roof first gives way. */
    private static double fails(Material wall, int w, int h, double kt, Part part) {
        Cells c = room(Stuff.of(wall, 1), Stuff.of(Material.GLASS, 1), w, h);
        double lo = .01, hi = 200;
        for (int i = 0; i < 40; i++) {
            double mid = Math.sqrt(lo * hi);
            boolean any = false;
            if (part == Part.WINDOW) any = breaks(c, 3, 1, 0, mid, kt, false);
            else for (int a = 1; a < w && !any; a++) {
                for (int b = part == Part.ROOF ? 1 : 0; b < (part == Part.ROOF ? w : h) && !any; b++) {
                    if (part == Part.WALL && a == 3 && b == 1) continue;
                    any = part == Part.ROOF ? breaks(c, a, h, b, mid, kt, true) : breaks(c, a, b, 0, mid, kt, false);
                }
            }
            if (any) hi = mid; else lo = mid;
        }
        return hi;
    }

    private enum Part { WINDOW, WALL, ROOF }

    private static void within(double low, double high, double psi, String what) {
        assertTrue(psi >= low && psi <= high, () -> what + " fails at " + psi + " psi, real ones at " + low + "–" + high);
    }

    @Test
    void elementsFailWhereRealOnesDid() {
        for (double kt : new double[]{15, 1000}) {
            // the ruins are searched for out to Detonation.RUIN_EDGE_KPA, 0.34 psi: no window may break farther
            within(.34, 1, fails(Material.BRICK, 8, 4, kt, Part.WINDOW), "a window at " + kt + " kt");
            within(.9, 2, fails(Material.BOARDS, 8, 4, kt, Part.WALL), "a board wall at " + kt + " kt");
            within(.85, 2, fails(Material.BOARDS, 8, 4, kt, Part.ROOF), "a board roof at " + kt + " kt");
            within(2, 10, fails(Material.BRICK, 8, 4, kt, Part.WALL), "a brick wall at " + kt + " kt");
            // between a panel without steel (1.5–5.5) and the frame of a reinforced building (about 10)
            within(1.5, 10, fails(Material.CONCRETE, 8, 4, kt, Part.WALL), "a concrete wall at " + kt + " kt");
        }
    }

    /** A wall standing free is let go as soon as the wave has gone round it; the same wall of a closed room is not. */
    @Test
    void waveFlowsRoundWhatStandsFree() {
        WaveLoad load = new WaveLoad(30e3, 3e3, 1);
        assertTrue(load.free() < load.closed(0) / 5);
        assertTrue(load.blow(4, load.free()) < load.blow(4, load.closed(1)));
        assertTrue(load.clearing(100) == load.clearing(WaveLoad.FRONT));
    }

    /** A piece in the air: the blow of its face and then the wind; a longer wave pushes longer, a wider piece clears later. */
    @Test
    void whatIsInTheAirGetsTheBlowAndTheWind() {
        WaveLoad load = new WaveLoad(100e3, 30e3, .35);
        assertTrue(load.push(10) > load.held(load.free()) && load.push(10) < load.held(ua.zentix.base.api.Shock.reflected(100e3)), load.push(10) + " Pa s");
        assertTrue(load.push(2) < load.push(10));
        assertTrue(new WaveLoad(100e3, 30e3, 2).push(10) > 3 * load.push(10));
    }
}
