package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The eddies kept for a rising cloud: large ones, unlike each other, that go on from frame to frame, the last into the first. */
class EddiesTest {
    private static final byte[] ALL = Eddies.load(); private static final int N = Eddies.SIDE, F = Eddies.FRAMES;
    /** Of a place, in rises: way 0 east, 1 up, 2 south. */
    private static double at(int f, int x, int y, int z, int way) { return ALL[3 * (((Math.floorMod(f, F) * N + z) * N + y) * N + x) + way] / 63.5; }
    private static double radii(int i) { return (i + .5) / N * 3.2 - 1.6; }

    /** Of the places in the cloud, how alike the motion is {@code dx} places aside and {@code df} frames later, 1: the same. */
    private static double alike(int f, int dx, int df) {
        double a = 0, b = 0, ab = 0;
        for (int z = 6; z < 26; z++) for (int y = 11; y < 26; y++) for (int x = 6; x < 26 - dx; x++) for (int w = 0; w < 3; w++) { double p = at(f, x, y, z, w), q = at(f + df, x + dx, y, z, w); a += p * p; b += q * q; ab += p * q; }
        return ab / Math.sqrt(a * b);
    }

    /** The picture holds the numbers the solver gave bit for bit. */
    @Test
    void thePictureKeepsEveryBit() throws Exception {
        assertEquals("1dde09659aeac985b4e6ee4836ee03d60b357663dc795168db9f4fb51d345383", java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(ALL)));
    }

    @Test
    void theyAreAsStrongInEveryFrame() {
        for (int f = 0; f < F; f++) {
            double sum = 0; int n = 0; for (int z = 0; z < N; z++) for (int y = 0; y < N; y++) for (int x = 0; x < N; x++) { double r = Math.sqrt(radii(x) * radii(x) + radii(y) * radii(y) + radii(z) * radii(z)); if (r < 1 && radii(y) > -.2) { n++; for (int w = 0; w < 3; w++) sum += at(f, x, y, z, w) * at(f, x, y, z, w) / 3; } }
            double strong = Math.sqrt(sum / n); assertTrue(strong > .2 && strong < .6, "frame " + f + ": " + strong + " of the rise");
        }
    }

    /** An eddy is wider than what the engine's cells hold, a fifteenth of the radius, and there are many unlike ones across the cloud, not one great swing. */
    @Test
    void theyAreAFewLargeOnes() {
        for (int f = 0; f < F; f++) { assertTrue(alike(f, 1, 0) > .7, "a tenth of the radius aside it is the same eddy, frame " + f + ": " + alike(f, 1, 0)); assertTrue(alike(f, 8, 0) < .4, "and .8 aside another, frame " + f + ": " + alike(f, 8, 0)); }
    }

    @Test
    void oneFrameGoesOnFromAnotherAndTheLastIntoTheFirst() { for (int f = 0; f < F; f++) assertTrue(alike(f, 0, 1) > .8, "frame " + f + " to the next: " + alike(f, 0, 1)); }

    @Test
    void theStemUnderItHasNone() { for (int f = 0; f < F; f++) for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) for (int w = 0; w < 3; w++) for (int y = 0; y < 5; y++) assertEquals(0, at(f, x, y, z, w), .01); }

    /** The shader, the loader and the tool that wrote the file name the same numbers. */
    @Test
    void whoReadsThemKnowsHowTheyAreWritten() throws java.io.IOException {
        String shader = Files.readString(Path.of("matter/src/main/resources/assets/matter/shaders/eddies.glsl")), tool = Files.readString(Path.of("../tools/bake_fx/eddies.py"));
        Matcher of = Pattern.compile("SIDE, FRAMES, EVERY, REACH, MOST = ([\\d.]+), ([\\d.]+), ([\\d.]+), ([\\d.]+), ([\\d.]+)").matcher(tool); assertTrue(of.find()); String[] names = {"SIDE", "FRAMES", "EVERY", "REACH", "MOST"};
        for (int i = 0; i < names.length; i++) { Matcher m = Pattern.compile("\\b" + names[i] + " = ([\\d.]+)").matcher(shader); assertTrue(m.find(), names[i]); assertEquals(Double.parseDouble(of.group(i + 1)), Double.parseDouble(m.group(1)), 1e-9, names[i]); }
        assertEquals(Double.parseDouble(of.group(1)), Eddies.SIDE); assertEquals(Double.parseDouble(of.group(2)), Eddies.FRAMES);
        assertEquals((byte) 128, Eddies.texels(new byte[3]).get(0), "still air"); assertEquals((byte) 255, Eddies.texels(new byte[] {127, 0, 0}).get(0)); assertEquals((byte) 1, Eddies.texels(new byte[] {0, -127, 0}).get(1));
    }
}
