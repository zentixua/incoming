package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
import ua.zentix.incoming.client.sound.FireRoar;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.sound.Spectra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The roar of a burning city with its far cells gathered ({@link NukeAfter#storm}) is that of every cell by itself. */
class NukeAfterRoarTest {
    /** Local chunks round the ear hold real fire. */
    private static final double LOCAL = 200;

    @Test
    void gatheredFiresSoundAsEachByItself() {
        for (double kt : new double[]{1, 15, 1000}) {
            Detonation d = new Detonation(1, new Vec3(0, 664, 0), 64, kt, false, 0, .5f, 6, 20_000, 7, 1, false, 1);
            double zone = new PallField(d).fireReach();
            FireStorm.Grid g = FireStorm.build(d, zone);
            float[] map = new float[g.side() * g.side() * FireStorm.CHANNELS];
            FireStorm.fill(g, 20 * 900, null, map);
            double cell = g.cell(), half = g.side() * cell / 2, watts = cell * cell * FirePlume.BLOCK_WATTS, dy = 8;
            for (double at : new double[]{0, .3, .7, .98, 1.1, 2}) {
                double x = at * zone * Math.cos(1 + at), z = at * zone * Math.sin(1 + at), all = 0;
                NukeAfter.Place local = (px, pz) -> Math.abs(px - x) < LOCAL && Math.abs(pz - z) < LOCAL;
                FireRoar one = new FireRoar(), some = new FireRoar();
                for (int c = 0; c < g.side() * g.side(); c++) {
                    double cx = (c % g.side() + .5) * cell - half, cz = (c / g.side() + .5) * cell - half, w = map[c * FireStorm.CHANNELS] * watts;
                    if (w <= 0 || local.is(cx, cz)) continue;
                    one.add(cx - x, dy, cz - z, w);
                    all += w;
                }
                double heat = NukeAfter.storm(map, g.side(), cell, watts, x, dy, z,
                        (px, pz) -> Math.abs(px - x) < LOCAL + NukeAfter.GATHER * cell && Math.abs(pz - z) < LOCAL + NukeAfter.GATHER * cell, local, some);
                assertTrue(all > 0);
                assertEquals(all, heat, 1e-5 * all, "heat");
                for (Propagation.Weather weather : new Propagation.Weather[]{Propagation.Weather.NIGHT, Propagation.Weather.NOON}) {
                    one.finish(Spectra.NUKE_FIRE, weather);
                    some.finish(Spectra.NUKE_FIRE, weather);
                    double loudest = Double.NEGATIVE_INFINITY;
                    for (int q = 0; q < FireRoar.QUADRANTS; q++) loudest = Math.max(loudest, one.level(q));
                    for (int q = 0; q < FireRoar.QUADRANTS; q++) {
                        // beside a quarter so much louder nobody hears this one
                        if (one.level(q) < loudest - 20) continue;
                        String where = kt + " kt, ear at " + at + " of the zone, quarter " + q + ", " + weather;
                        assertEquals(one.level(q), some.level(q), .1, where);
                        assertEquals(one.margin(q), some.margin(q), .1, where);
                        assertEquals(one.distance(q), some.distance(q), .01 * one.distance(q), where);
                    }
                }
            }
        }
    }
}
