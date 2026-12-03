package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The ribbon's samples for {@code tools/ribbon_noise_gl.py}, which runs the shipped {@code fx.fsh} {@code ribbonAlpha} with the
 * {@code fx.vsh} decode of the vertex bytes on Mesa llvmpipe against them: the vertex bytes as {@link FxQuads#ribbon} writes them
 * (look: break-up, age ticks low and high, seed; the depth code; the coarse share's byte), the place across and along, the
 * pixel's footprint, and the opacity {@link RibbonNoise} draws from what those bytes decode to. The file is this code's: it
 * fails when the Java law moves without the file ({@code INCOMING_RECORD=1} in the environment rewrites it, and the GL check then holds the
 * shader to it).
 */
class RibbonFixtureTest {
    static final Path FIXTURE = Path.of("../tools/fixtures/ribbon_noise.tsv");

    static String samples() {
        Random r = new Random(20261203);
        StringBuilder b = new StringBuilder("# look.x look.y look.z look.w emit coarseByte u along pxAlong pxAcross alpha sunAcross sunAlong lump rise\n");
        for (int i = 0; i < 512; i++) {
            int sparse = r.nextInt(256), ticks = r.nextInt(24000), seed = r.nextInt(256), code = 1 + r.nextInt(255);
            int coarse = i % 4 == 0 ? 0 : i % 4 == 1 ? 127 : r.nextInt(128);
            // the numbers as the file holds them, so the GL check reads the very inputs
            double u = round(r.nextDouble() * 2 - 1, 1e6), along = round(r.nextDouble() * 3000, 1e4);
            double pxAlong = i % 3 == 0 ? 0 : round(Math.exp(r.nextDouble() * 6 - 4), 1e6), pxAcross = i % 3 == 0 ? 0 : round(Math.exp(r.nextDouble() * 4 - 4), 1e6);
            double tau = RibbonNoise.tau(code);
            double alpha = 1 - Math.exp(-RibbonNoise.depth(u, RibbonNoise.edge(tau), tau, along, coarse / 127.0, sparse / 255.0,
                    ticks / 20.0, seed, pxAlong, pxAcross));
            double sa = round(r.nextDouble() * 2 - 1, 1e3), sl = round((r.nextDouble() * 2 - 1) * Math.sqrt(1 - sa * sa), 1e3);
            double[] lump = RibbonNoise.sunLump(u * RibbonNoise.edge(tau), along, coarse / 127.0, sparse / 255.0, ticks / 20.0, seed, sa, sl, pxAlong, pxAcross);
            b.append(String.format(Locale.ROOT, "%d %d %d %d %d %d %.6f %.4f %.6f %.6f %.6f %.3f %.3f %.6f %.6f%n", sparse, ticks & 255, ticks >> 8, seed, code, coarse, u,
                    along, pxAlong, pxAcross, alpha, sa, sl, lump[0], lump[1]));
        }
        return b.toString();
    }

    private static double round(double v, double scale) {
        return Math.round(v * scale) / scale;
    }

    @Test
    void fixtureIsTheJavaLaw() throws IOException {
        String now = samples();
        if (System.getenv("INCOMING_RECORD") != null) Files.writeString(FIXTURE, now);
        assertEquals(now, Files.readString(FIXTURE), "tools/fixtures/ribbon_noise.tsv is RibbonNoise's: rewrite it with INCOMING_RECORD=1");
    }
}
