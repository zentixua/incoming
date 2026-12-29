package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.matter.source.Front;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What lies under the wave's dust takes the ball's light through it ({@link UnderDust}, {@code ball_light.glsl}: ballDust). */
class UnderDustTest {
    private static Detonation burst(double kt, double hob) {
        return new Detonation(4, new Vec3(.5, 64 + hob, .5), 64, kt, hob == 0, 0, 0f, 7f, 20_000, 7, 1f, true, .6f);
    }

    private static GlslFunction law() throws IOException {
        String light = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/ball_light.glsl")).replaceAll("//[^\n]*", "");
        assertEquals(3, light.split("ballDust\\(", -1).length - 1, "land and water take it, once each");
        return GlslFunction.parse(light, "ballDust");
    }

    private static double at(GlslFunction law, Vector4f d, double r, double z) {
        return law.call(Map.of("dust.x", (double) d.x, "dust.y", (double) d.y, "dust.z", (double) d.z, "dust.w", (double) d.w, "r", r, "z", z));
    }

    /** 1 to the last digit before the front, then only falling, with no step an eye would see, to where one can still tell the ground. */
    @Test
    void theLandDarkensAsTheDustComesOverIt() throws IOException {
        GlslFunction law = law();
        for (double[] c : new double[][]{{1, 0, 400}, {15, 0, 1000}, {15, 0, 3000}, {15, 592, 1000}, {1000, 0, 5000}}) {
            Detonation d = burst(c[0], c[1]);
            BlastWall wall = new BlastWall(d, false);
            UnderDust dust = new UnderDust(d);
            Vector4f column = new Vector4f();
            double comes = d.arrivalTicks(d.slantOf(c[2])) / 20, before = 1;
            for (double t = 0; t < comes + 6; t += 1 / 50.) {
                dust.at(wall, t, false, 0, column);
                double share = at(law, column, c[2], 0);
                String when = c[0] + " kt, " + c[2] + " blocks, " + (t - comes) + " s after the front: " + share;
                if (t < comes - .02) assertEquals(1, share, when);
                assertTrue(share <= before + .01 && before - share < .12, when + ", was " + before);
                before = share;
            }
            assertTrue(before < .8 && before > .05, c[0] + " kt at " + c[2] + ": " + before);
        }
    }

    /** By the engine's own numbers, and what stands over the layer keeps its light. */
    @Test
    void itIsTheWavesOwnDust() throws IOException {
        GlslFunction law = law();
        Detonation d = burst(15, 0);
        Front wave = NuclearHaze.wave(d, false).wave();
        Vector4f column = new Vector4f();
        BlastWall wall = new BlastWall(d, false);
        new UnderDust(d).at(wall, 5, false, 0, column);
        double r = column.x - column.y;
        var a = wave.lifted(Ground.TURF.dust, r, 0, 60);
        assertEquals(1 / (1 + .3 * (a.fine() + a.coarse())), at(law, column, r, 0), .01, "where the wind has done lifting, at " + r + " of " + column.x);
        assertEquals(1, at(law, column, column.x - column.y, column.w + 1), 1e-9, "a roof over the dust");
        Vector4f drifted = new Vector4f();
        new UnderDust(d).at(wall, 5, false, 40, drifted);
        assertEquals(column.x - 40, drifted.x, 1e-3, "measured from a ball the wind has moved, it is not before the wave");
        new UnderDust(d).at(wall, 0, false, 0, column);
        assertEquals(1, at(law, column, 0, 0), "nothing yet");
    }
}
