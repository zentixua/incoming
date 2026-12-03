package ua.zentix.incoming.client.fx.layer;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Baking frames ({@code tools/bake_fx/pack.py}: {@code fireball.json}, {@code puff6.json} and pictures) are in place, the
 *  size and number that awaits the layer sheet ({@link FxAtlas}), and all together are not heavier than the limit in jar.
 */
class FxAtlasTest {
    private static final String DIR = "/assets/incoming/textures/fx/particle/";
    /** Effect frames in jar - no more than a byte (task V: everything baked together - up to 8 MB). */
    static final long JAR_BUDGET = 8L << 20;

    private static Reader open(String name) {
        InputStream in = FxAtlasTest.class.getResourceAsStream(DIR + name);
        assertNotNull(in, name);
        return new InputStreamReader(in, StandardCharsets.UTF_8);
    }

    private static JsonObject json(String name) throws IOException {
        try (Reader r = open(name)) {
            return JsonParser.parseReader(r).getAsJsonObject();
        }
    }

    private static void image(String name, int size) throws IOException {
        try (InputStream in = FxAtlasTest.class.getResourceAsStream(DIR + name)) {
            assertNotNull(in, name);
            BufferedImage img = ImageIO.read(in);
            assertEquals(size, img.getWidth(), name);
            assertEquals(size, img.getHeight(), name);
        }
    }

    /**
     * fireball: 48 frames according to 256 (32 - combustion) and their motion vectors according to 128, the burning time increases, as it cools down it gets colder,
     *  the fire on the screen goes out to soot; the frame is not narrower than before (1,3 ball radius).
     */
    @Test
    void fireballFramesMatchTheBake() throws IOException {
        JsonObject o = json("fireball.json");
        int tile = o.get("tile").getAsInt();
        assertEquals(FxAtlas.FIREBALL_FRAMES, o.get("frames").getAsInt());
        assertEquals(FxAtlas.FIREBALL_BURN, o.get("burn_frames").getAsInt());
        assertEquals(FxAtlas.FIREBALL_SIZE, tile, "place of the ball frame on the sheet - 256");
        assertEquals(FxAtlas.FIREBALL_FLOW, o.get("flow").getAsFloat(), 1e-6, "the limit of motion vectors is what the shader expects");
        assertEquals(FxAtlas.FIREBALL_FLOW_SIZE, o.get("flow_tile").getAsInt());
        for (int i = 0; i < FxAtlas.FIREBALL_FRAMES; i++) {
            image(String.format(Locale.ROOT, "fireball_%02d.png", i), tile);
            image(String.format(Locale.ROOT, "fireballv_%02d.png", i), FxAtlas.FIREBALL_FLOW_SIZE);
        }
        FxAtlas.Fireball f;
        try (Reader r = open("fireball.json")) {
            f = FxAtlas.parseFire(r);
        }
        // the entire ball of fuel glows from the first moment (CCPS): the first frame is almost the brightest; frames - after exposure to fire
        //  (pack.py film_exposure, presentation), in the screen measure: brighter than the mid-tones, but not a flat white disk (with it folds and
        //  soot are not visible - ball 3.6)
        int peak = 0;
        for (int i = 1; i < FxAtlas.FIREBALL_FRAMES; i++) if (f.fire()[i] > f.fire()[peak]) peak = i;
        assertTrue(f.fire()[0] >= 0.85 * f.fire()[peak], "flash is almost the brightest frame");
        // (frames from the render 512 on the substance - peak 0,345, circle 2 - 0,37, 3.6 - 0,87: flat disk)
        assertTrue(f.fire()[peak] >= 0.33 && f.fire()[peak] <= 0.75, "the fire on the screen is bright, but with folds: " + f.fire()[peak]);
        assertTrue(peak < FxAtlas.FIREBALL_FRAMES / 4, "brightest at the beginning of combustion: frame " + peak);
        for (int i = 1; i < FxAtlas.FIREBALL_FRAMES; i++) {
            assertTrue(f.burn()[i] > f.burn()[i - 1], "frame time increases: " + i);
            if (i > peak) assertTrue(f.fire()[i] <= f.fire()[i - 1] + 0.02, "fire goes out: frame " + i);
            if (f.burn()[i - 1] >= 1) assertTrue(f.kelvin()[i] <= f.kelvin()[i - 1], "cooling down - colder: frame " + i);
        }
        assertTrue(f.fire()[FxAtlas.FIREBALL_FRAMES - 1] < 0.01, "last frame - soot");
        assertTrue(f.burn()[FxAtlas.FIREBALL_BURN - 1] >= 1 && f.burn()[FxAtlas.FIREBALL_BURN - 2] < 1, "burning - 32 frame");
        for (int i = 0; i < FxAtlas.FIREBALL_FRAMES; i++) assertTrue(f.half()[i] >= 1.3 - 1e-3, "frame is not narrower than 1,3 of the radius of the ball: " + i);
        // frame according to the state of the ball: burning - according to time, cooling - according to temperature, to the Draper point - the last
        assertEquals(0, FxAtlas.fireballFrameOf(f, 0, 1484, 1484), 1e-9);
        assertTrue(FxAtlas.fireballFrameOf(f, 0.5, 1484, 1484) > 2, "mid-burn - no flash");
        assertTrue(FxAtlas.fireballFrameOf(f, 2, 800, 1484) >= FxAtlas.FIREBALL_FRAMES - 3, "cooled down - near the soot");
        // cooling occurs immediately from the end of combustion, without a freeze frame: a ball of fuel (1484 K) and explosives (1500 K) - according to the share of
        //  cooling to the Draper point, and do not wait until they cool down to the simulation flame at its end
        for (double endK : new double[]{1484, 1500}) {
            double end = FxAtlas.fireballFrameOf(f, 1, endK, endK);
            assertEquals(FxAtlas.FIREBALL_BURN - 1, end, 0.05, "end of combustion - last frame of combustion");
            double last = end;
            for (double k = endK - 20; k > 820 && last < FxAtlas.FIREBALL_FRAMES - 1; k -= 20) {
                double frame = FxAtlas.fireballFrameOf(f, 1.5, k, endK);
                assertTrue(frame > last, "cooling down at 20 K, the frame goes on: " + k + " K, frame " + frame);
                assertTrue(frame - last < 2.5, "and without jumping through frames: " + k + " K");
                last = frame;
            }
        }
    }

    /** The average brightness does not catch a smooth disk: the folds should be different in the opaque core; The border is checked separately by fireballRimIsWarmAndNotGhostly. */
    @Test
    void burningFireballKeepsItsInteriorContrast() throws IOException {
        for (int i = 0; i < 10; i++) {
            try (InputStream in = FxAtlasTest.class.getResourceAsStream(DIR + String.format(Locale.ROOT, "fireball_%02d.png", i))) {
                assertNotNull(in);
                BufferedImage img = ImageIO.read(in);
                double[] light = new double[img.getWidth() * img.getHeight()];
                int count = 0;
                double middle = (img.getWidth() - 1) / 2.0, radius = 0.35 * img.getWidth();
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        int rgba = img.getRGB(x, y);
                        if ((rgba >>> 24) <= 230 || Math.hypot(x - middle, y - middle) >= radius) continue;
                        light[count++] = (0.2126 * (rgba >> 16 & 255) + 0.7152 * (rgba >> 8 & 255) + 0.0722 * (rgba & 255)) / 255;
                    }
                }
                assertTrue(count > 100, "there is an opaque fire inside the ball: frame " + i);
                Arrays.sort(light, 0, count);
                // Difference in 15% white screen: noticeable creases, not noise in almost cut off white (3.6: 4–11%).
                double contrast = light[9 * count / 10] - light[count / 10];
                assertTrue(contrast > 0.15, "folds inside the fire are visible: frame " + i + ", contrast " + contrast);
            }
        }
    }

    /** Even the thin flame remains warm: not a yellow transparent film blending into the khaki background. */
    @Test
    void fireballRimIsWarmAndNotGhostly() throws IOException {
        for (int i = 0; i < 10; i++) {
            try (InputStream in = FxAtlasTest.class.getResourceAsStream(DIR + String.format(Locale.ROOT, "fireball_%02d.png", i))) {
                assertNotNull(in);
                BufferedImage img = ImageIO.read(in);
                int orange = 0, hot = 0, white = 0;
                for (int y = 0; y < img.getHeight(); y++) {
                    for (int x = 0; x < img.getWidth(); x++) {
                        int rgba = img.getRGB(x, y);
                        double a = (rgba >>> 24) / 255.0, r = (rgba >> 16 & 255) / 255.0,
                                g = (rgba >> 8 & 255) / 255.0, b = (rgba & 255) / 255.0;
                        if (a < 0.05) continue;
                        double light = 0.2126 * r + 0.7152 * g + 0.0722 * b;
                        assertTrue(a + 2.0 / 255 >= light, "bright fire not transparent film: frame " + i);
                        if (a < 0.6 && r > 0.3) assertTrue(g < 0.7 * r, "thin flame turns red: frame " + i);
                        if (a > 0.6 && r > 0.5) {
                            hot++;
                            if (g < 0.75 * r) orange++;
                            if (b > 0.1 && r > 0.8) white++;
                        }
                    }
                }
                assertTrue(orange > hot / 2, "the body is orange, not lemon: frame " + i);
                if (i < 4) assertTrue(white > 0, "hot frames have a light core: frame " + i);
            }
        }
    }

    /**
     * The frame contains all the substance: the edge of the ball frame is empty (review #426: the cooling soot was cut off in a circle along the radius of the frame,
     *  and a “ghost sphere” with a smooth edge hung in the game).
     */
    @Test
    void fireballFramesHoldAllTheirMatter() throws IOException {
        for (int i = 0; i < FxAtlas.FIREBALL_FRAMES; i++) {
            BufferedImage img = read(String.format(Locale.ROOT, "fireball_%02d.png", i));
            int w = img.getWidth(), h = img.getHeight(), edge = 0;
            for (int k = 0; k < w; k++) {
                for (int m : new int[]{0, 1, h - 2, h - 1}) edge = Math.max(edge, Math.max(img.getRGB(k, m) >>> 24, img.getRGB(m, k) >>> 24));
            }
            assertTrue(edge <= 4, "at the edge of the frame " + i + " no substance: alpha " + edge);
        }
    }

    /**
     * Soot cooling without seed rendering (review #426: cooling frames are speckled). The reason is sampling: noise reduction Cycles cleans
     *  light, but not the opacity of transparent soot, and with 32 samples per pixel and adaptive sampling, the noise remained in soote;
     * increasing the frame 1,3 of the radius of the ball from the render 256 stretched it into spots. Render - no less than 256 samples without
     *  adaptive and twice as large as the frame (the frame of the ball in combustion - without enlargement, the cooling frame is wider - its pixel is the average of
     *  of several render pixels): this is what {@code tools/bake_fx/pack.py} writes from {@code meta.json} baking. The measure on
     *  pixels of the frame of the seed circle 2 did not catch: stretched noise - spots in 2–3 pixels, and not the spread of neighbors.
     */
    @Test
    void coolingSootIsRenderedWithoutGrain() throws IOException {
        JsonObject o = json("fireball.json");
        assertTrue(o.has("samples") && o.get("samples").getAsInt() >= 256, "samples per pixel - no less than 256");
        assertTrue(o.has("adaptive_sampling") && !o.get("adaptive_sampling").getAsBoolean(), "without adaptive sampling");
        assertTrue(o.has("render") && o.get("render").getAsInt() >= 2 * o.get("tile").getAsInt(), "render twice the size of the frame");
    }

    private static BufferedImage read(String name) throws IOException {
        try (InputStream in = FxAtlasTest.class.getResourceAsStream(DIR + name)) {
            assertNotNull(in, name);
            return ImageIO.read(in);
        }
    }

    /** The reflection does not flip the top; 256² cells do not intersect the sprites above them and each other. */
    @Test
    void fireballSlotsKeepTheTopAndTheirOwnSpace() {
        for (int i = 0; i < FxAtlas.FIREBALL_FRAMES; i++) {
            var a = FxAtlas.fireballAt(i, false);
            var b = FxAtlas.fireballAt(i, true);
            assertEquals(a.u0(), b.u1());
            assertEquals(a.u1(), b.u0());
            assertEquals(a.v0(), b.v0());
            assertEquals(a.v1(), b.v1());
            assertEquals(FxAtlas.FIREBALL_U, a.u1() - a.u0(), 1e-6);
            assertEquals(FxAtlas.FIREBALL_V, a.v1() - a.v0(), 1e-6);
            assertTrue(a.v0() >= FxAtlas.FIREBALL_TOP && a.v1() <= 1);
            assertTrue(FxAtlas.ring().v1() <= a.v0() + 1e-6, "below the ring");
            // frame movement vectors - under the frames, in their cells
            float fu = i % FxAtlas.FIREBALL_FLOW_COLUMNS * FxAtlas.FIREBALL_FLOW_U,
                    fv = FxAtlas.FIREBALL_FLOW_TOP + i / FxAtlas.FIREBALL_FLOW_COLUMNS * FxAtlas.FIREBALL_FLOW_V;
            assertTrue(fv >= FxAtlas.fireballAt(FxAtlas.FIREBALL_FRAMES - 1, false).v1() - 1e-6 && fv + FxAtlas.FIREBALL_FLOW_V <= 1 + 1e-6);
            assertTrue(fu + FxAtlas.FIREBALL_FLOW_U <= 1 + 1e-6);
            for (int j = 0; j < i; j++) {
                var c = FxAtlas.fireballAt(j, false);
                assertTrue(a.u0() >= c.u1() || a.u1() <= c.u0() || a.v0() >= c.v1() || a.v1() <= c.v0());
            }
        }
    }

    /** Flame frames and their motion vectors lie below the fireball's vectors and inside the sheet, without overlapping. */
    @Test
    void flameSlotsFitBelowTheFireball() {
        float fireEnd = FxAtlas.FIREBALL_FLOW_TOP + (FxAtlas.FIREBALL_FRAMES + FxAtlas.FIREBALL_FLOW_COLUMNS - 1) / FxAtlas.FIREBALL_FLOW_COLUMNS
                * FxAtlas.FIREBALL_FLOW_V;
        assertTrue(FxAtlas.FLAME_TOP >= fireEnd - 1e-6, "flame frames below the fireball's vectors");
        var last = FxAtlas.flame(FxAtlas.FLAME_FRAMES - 1);
        assertTrue(FxAtlas.FLAME_FLOW_TOP >= last.v1() - 1e-6, "flame vectors below the flame frames");
        float flowEnd = FxAtlas.FLAME_FLOW_TOP + (FxAtlas.FLAME_FRAMES + FxAtlas.FLAME_FLOW_COLUMNS - 1) / FxAtlas.FLAME_FLOW_COLUMNS * FxAtlas.FLAME_FLOW_V;
        assertTrue(flowEnd <= 1 + 1e-6, "inside the sheet: " + flowEnd);
    }

    /** At the border of the frames, the weight of the mixture reaches the next one, without resetting the brightness or opacity. */
    @Test
    void fireballFrameBlendIsContinuous() {
        for (int i = 1; i < FxAtlas.FIREBALL_FRAMES; i++) {
            assertEquals(1, FxAtlas.fireballMix(i - 1e-5), 2e-5);
            assertEquals(0, FxAtlas.fireballMix(i), 0);
            assertEquals(FxAtlas.fireballAt(i, false), FxAtlas.fireballAt(i + 0.5, false));
        }
        assertEquals(0.5, FxAtlas.fireballMix(3.5), 1e-6);
        assertEquals(0, FxAtlas.fireballMix(FxAtlas.FIREBALL_FRAMES - 1));
        assertEquals(0, FxAtlas.fireballMix(FxAtlas.FIREBALL_FRAMES + 3));
        assertEquals(0, FxAtlas.fireballMix(-1));
    }

    /** Everything baked and drawn with the code for the effects layer in jar is no heavier than {@link #JAR_BUDGET}. */
    @Test
    void framesFitTheJarBudget() throws IOException {
        Path dir = Path.of("src/main/resources" + DIR);
        long bytes;
        try (Stream<Path> files = Files.list(dir)) {
            bytes = files.mapToLong(p -> p.toFile().length()).sum();
        }
        assertTrue(bytes <= JAR_BUDGET, "effects shots " + bytes / 1024 + " KB");
    }
}
