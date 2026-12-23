package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The laws of pall and firestorm in the shader ({@code shaders/include/pall.glsl}) are the same as in Java ({@link PallField},
 * {@link FireStorm}, {@link VolumeNoise#shape}): shader functions are read from a file and are considered a small parse of
 *  expressions GLSL, numbers are compared with Java throughout the area. Changing the law in just one place breaks this test.
 */
class PallGlslTest {
    private static final String GLSL = read("include/pall.glsl");
    /** 15 kt near the ground, scale 1, wall of dust in the distance - 0,42 speed of sound. */
    private static final Detonation GROUND = new Detonation(1, new Vec3(0, 64, 0), 64, 15, true, 0, 0.5f, 8, 20_000, 7, 1f, false, 0.42f);
    /** The same 15 kt in the air, at 500 m above the ground. */
    private static final Detonation AIR = new Detonation(2, new Vec3(0, 64 + 500, 0), 64, 15, false, 0, 0.5f, 8, 20_000, 9, 1f, false, 0.42f);

    private static String read(String path) {
        try (InputStream in = PallGlslTest.class.getResourceAsStream("/assets/incoming/shaders/" + path)) {
            assertNotNull(in, path);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replaceAll("//[^\n]*", "");
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void sceneDistanceKeepsOnlyTheWorldInFront() {
        // distance to the world behind the pixel (SceneDepth): worthless - NaN, infinity, behind the eye (alien depth LOD) -
        //  like the sky, 1e9: otherwise the pall beam would go through NaN, and the frame pixel would come out black
        GlslFunction f = GlslFunction.parse(GLSL, "pallScene");
        for (double d : new double[] {0, 0.5, 64, 3000, 9.9e7}) assertEquals(d, f.call(Map.of("d", d)), 0, "d = " + d);
        for (double d : new double[] {Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, -0.01, -5000, 1e8, 1e9, 3e38}) {
            assertEquals(1e9, f.call(Map.of("d", d)), 0, "d = " + d);
        }
    }

    /** The body of the shader function with this beginning of the declaration, spaces - one at a time. */
    private static String body(String source, String header) {
        int at = source.indexOf(header);
        if (at < 0) throw new AssertionError("not in the shader " + header);
        int open = source.indexOf('{', at), depth = 1, i = open + 1;
        for (; depth > 0; i++) {
            if (source.charAt(i) == '{') depth++;
            if (source.charAt(i) == '}') depth--;
        }
        return source.substring(open + 1, i - 1).replaceAll("\\s+", " ");
    }

    /**
     * The haze to the mushroom, pall and wall ({@code pallAir}) is the same as that of the distant picture ({@link Sight.Air}): the air of the frame in the
     *  blocks of the model ({@code NukeBall.air}) at any scale, up, down and along the ground.
     */
    @Test
    void airMatchesJava() {
        GlslFunction depth = GlslFunction.parse(GLSL, "pallAirDepth");
        double heights = scalar(GLSL, "PALL_AIR_HEIGHTS");
        assertEquals(Sight.HAZE_HEIGHT / Sight.AIR_HEIGHT, heights, 1e-7);
        for (double scale : new double[] {1, 0.25}) {
            Detonation d = new Detonation(1, new Vec3(0, 64, 0), 64, 15, false, 0, 0.5f, 8, 20_000, 7, (float) scale, false, 0.42f);
            for (double eyeY : new double[] {40, 70, 300}) {
                Vec3 eye = new Vec3(0, eyeY, 0);
                for (double range : new double[] {Sight.CLEAR, Sight.RAIN, Sight.THUNDER}) {
                    org.joml.Vector4f air = new org.joml.Vector4f();
                    NukeBall.air(d, eye, range, air);
                    Sight.Air metres = NukeBall.air(d, eye, range);
                    for (double t : new double[] {0, 5, 400, 6000, 30000}) {
                        for (double dy : new double[] {-0.3, -1e-6, 0, 1e-6, 0.2, 0.9}) {
                            double glsl = Math.exp(-depth.call(Map.of("t", t, "dy", dy, "haze", (double) air.x, "clean", (double) air.y,
                                    "weather", (double) air.z, "kh", (double) air.w, "PALL_AIR_HEIGHTS", heights)));
                            double java = metres.transmittance(d.metres(t), d.metres(dy * t));
                            assertEquals(java, glsl, 1e-5 + 1e-5 * java, "scale " + scale + ", eye " + eyeY + ", t " + t + ", dy " + dy);
                        }
                    }
                }
            }
        }
    }

    /** Light and the screen in the shader ({@code pallLinear}, {@code pallDisplay}) are the same as in {@link PallLight}. */
    @Test
    void displayMatchesJava() {
        GlslFunction linear = GlslFunction.parse(GLSL, "pallLinear"), display = GlslFunction.parse(GLSL, "pallDisplay");
        for (double v = 0; v <= 1.5; v += 0.01) {
            assertEquals(PallLight.linear(v), linear.call(Map.of("v", v)), 1e-12, "v = " + v);
            assertEquals(PallLight.display(v), display.call(Map.of("v", v)), 1e-6 * (1 + v), "v = " + v);
        }
        assertEquals(PallLight.CROSS, scalar(GLSL, "PALL_CROSS"), 0);
        assertEquals(PallLight.LAND, scalar(GLSL, "PALL_LAND"), 0);
    }

    /** The mist of a Wilson cloud ({@code PALL_MIST_W}, {@code PALL_MIST_G}) scatters so that a thick layer of it has the colour of spray ({@link CloudPuffs#SPRAY}). */
    @Test
    void mistIsTheColourOfSpray() {
        double g = scalar(GLSL, "PALL_MIST_G");
        assertEquals(PallLight.truncated(PallLight.MIST_G), g, 1e-7);
        double[] w = vec3(GLSL, "PALL_MIST_W");
        for (int c = 0; c < 3; c++) assertEquals((CloudPuffs.SPRAY >> (16 - 8 * c) & 0xFF) / 255.0, PallLight.display(PallLight.reflectance(w[c], g)), 0.5 / 255 + 1e-4, "channel " + c);
    }

    /**
     * A large halo effects layer is drawn according to the formula ({@code glowAlpha} in {@code fx.fsh}), a small halo is drawn from the picture
     * {@code far/glow} ({@code tools/gen_particles.py}): this is the same halo - the middle of the pixels of the picture are at r from
     * −1 to 1 through 63 step, for each pixel the formula gives its value (with an accuracy of 8 bits).
     */
    @Test
    void glowFormulaIsThePicture() throws IOException {
        GlslFunction f = GlslFunction.parse(read("core/fx.fsh"), "glowAlpha");
        BufferedImage img;
        try (InputStream in = PallGlslTest.class.getResourceAsStream("/assets/incoming/textures/far/glow.png")) {
            assertNotNull(in, "far/glow.png");
            img = ImageIO.read(in);
        }
        int n = img.getWidth();
        assertEquals(64, n, "fx.fsh counts the midpoints of the outer pixels in the picture 64×64");
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                double x = -1 + 2.0 * i / (n - 1), y = -1 + 2.0 * j / (n - 1);
                double a = (img.getRGB(i, j) >>> 24) / 255.0;
                assertEquals(a, f.call(Map.of("r", Math.hypot(x, y))), 0.5 / 255 + 1e-4, "pixel " + i + ", " + j);
            }
        }
    }

    private static int occurrences(String text, String what) {
        int n = 0;
        for (int i = text.indexOf(what); i >= 0; i = text.indexOf(what, i + 1)) n++;
        return n;
    }

    /** Shader constant {@code const float name = a;}. */
    private static double scalar(String source, String name) {
        Matcher m = Pattern.compile("const\\s+float\\s+" + name + "\\s*=\\s*([^;]+);").matcher(source);
        if (!m.find()) throw new AssertionError("no const float " + name);
        return Double.parseDouble(m.group(1).strip());
    }

    /** Shader constant {@code const vec3 name = vec3(a, b, c);}. */
    private static double[] vec3(String source, String name) {
        Matcher m = Pattern.compile("const\\s+vec3\\s+" + name + "\\s*=\\s*vec3\\(([^)]*)\\)").matcher(source);
        if (!m.find()) throw new AssertionError("no const vec3 " + name);
        String[] p = m.group(1).split(",");
        return new double[]{Double.parseDouble(p[0].strip()), Double.parseDouble(p[1].strip()), Double.parseDouble(p[2].strip())};
    }

    /** Glow of a burning city on what stands over it ({@code fireGlowLod}): the same as {@link FireStorm#glowLod}. */
    @Test
    void fireGlowMatchesJava() {
        GlslFunction glow = GlslFunction.parse(GLSL, "fireGlowLod");
        for (double h = -60; h <= 400; h += 0.5) for (double cell : new double[]{4, 32}) {
            assertEquals(FireStorm.glowLod(h, cell), glow.call(Map.of("h", h, "cell", cell)), 1e-9, "h = " + h);
        }
    }
}
