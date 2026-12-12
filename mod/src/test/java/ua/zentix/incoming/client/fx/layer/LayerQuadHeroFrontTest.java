package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A layer quad inside strike smoke (the ICBM column's foot in its launch cloud) is veiled by the smoke in front of it at its own
 * pixel ({@code fx.fsh heroFront}): the frame's transmittance there to the power of the share of the optical depth in front, the
 * screen grid's sums placing it slice by slice and the volumes' boxes within the quad's slice. The grid alone at the quad's depth
 * holds a 12-16 px mean, and its 64 slices are ~190 m deep at 1.5 km: a 24 m launch cloud's matter lay in front of the column or
 * behind it by where the column's depth fell in a slice (a flat light patch with the column's straight edges). Boxes alone over
 * the whole ray weigh every volume by its box's length: a quad in a bent plume's clear box took a dense cloud behind it.
 */
class LayerQuadHeroFrontTest {
    @Test
    void layerQuadsTakeStrikeSmokeAtTheirPixel() throws IOException, URISyntaxException {
        Path core = Path.of(LayerQuadHeroFrontTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String fsh = Files.readString(core.resolve("fx.fsh")).replaceAll("//[^\\n]*", "");
        String vsh = Files.readString(core.resolve("fx.vsh")).replaceAll("//[^\\n]*", "");
        String front = body(fsh, "float heroFront(");
        assertTrue(front.contains("froxelNear(HeroFront, HeroFrontF, pixel, z0)") && front.contains("froxelNear(HeroFront, HeroFrontF, pixel, z1)")
                && front.contains("froxelNear(HeroFront, HeroFrontF, pixel, zw)"), "the grid's depth to the quad's slice and to the world");
        assertTrue(front.contains("heroBoxesTo(Sampler11, eyeAt / len, uv * 2.0 - 1.0, z0 * ray, len, z1 * ray"), "the boxes within the slice");
        assertTrue(front.contains("pow(max(through, 1e-4), clamp(front / whole"), "the pixel's own transmittance on the frame");
        assertTrue(fsh.contains("pallFront * heroFront(frag, frame.a)"), "the layer veils its quads by it");
        String pall = body(vsh, "float pall(vec3 p)");
        assertTrue(pall.contains("if (HeroFrontF.w > 1.5) heroes = heroFrontThrough(p);"),
                "the grid cells' mean veils a layer quad only as the diagnostic");
    }

    /**
     * The cause by number: the screen grid's sums ({@code pall.glsl froxelNear}: 64 slices, log-spaced from 1 m to the grid's far
     * edge, linear between slices) give a quad at the centre of a 24 m cloud 1.4-1.6 km off a share in front anywhere from near 0 to
     * near 1 by slice alignment; its boxes give 0.5 everywhere.
     */
    @Test
    void theGridCannotPlaceALaunchCloudInDepth() {
        double near = 1, far = 4000, growth = Math.log(far / near) / 64, half = 12;
        double lo = 1, hi = 0;
        StringBuilder report = new StringBuilder();
        for (double d = 1400; d <= 1600; d += 5) {
            double share = grid(d, d - half, d + half, near, growth) / grid(far, d - half, d + half, near, growth);
            lo = Math.min(lo, share);
            hi = Math.max(hi, share);
            report.append(String.format(Locale.ROOT, "%.0f m: grid share %.2f, boxes 0.50%n", d, share));
        }
        System.out.print(report);
        assertTrue(hi - lo > 0.5, "the grid's share swings with slice alignment\n" + report);
    }

    static final double NEAR = 1, FAR = 4000, GROWTH = Math.log(FAR / NEAR) / 64;

    /**
     * A volume on the ray: its box from a to b, its matter tau spread evenly over [ma, mb] inside it; an empty box (a = b) is a
     * neighbouring ray's volume that the grid's cells blur onto this one.
     */
    record Volume(double a, double b, double ma, double mb, double tau) {}

    /** The grid's optical depth in front of z: each volume's matter as {@link #grid} reads the slices. */
    static double gridTau(double z, Volume... vs) {
        double t = 0;
        for (Volume v : vs) t += v.tau * grid(z, v.ma, v.mb, NEAR, GROWTH) / (v.mb - v.ma);
        return t;
    }

    static double boundary(double k) {
        return k <= 0 ? 0 : NEAR * Math.exp(k * GROWTH);
    }

    /** fx.fsh heroFront's law for a quad at z with the world at zw (the ray along the view axis). */
    static double law(double z, double zw, Volume... vs) {
        double through = 0;
        for (Volume v : vs) through += v.tau;
        through = Math.exp(-through);
        double k = z >= boundary(1) ? Math.floor(Math.log(z / NEAR) / GROWTH) : 0;
        double z0 = Math.min(boundary(k), z), z1 = Math.clamp(boundary(k + 1), z, zw);
        double tau0 = gridTau(z0, vs), tau1 = gridTau(z1, vs), whole = gridTau(zw, vs);
        double before = 0, upTo = 0, slice = 0;
        for (Volume v : vs) {
            before += upTo(z0, v.a, v.b);
            upTo += upTo(z, v.a, v.b);
            slice += upTo(z1, v.a, v.b);
        }
        double share = slice - before > 0 ? Math.clamp((upTo - before) / (slice - before), 0, 1) : 0;
        double front = tau0 + Math.max(tau1 - tau0, 0) * share;
        return Math.pow(through, Math.clamp(front / whole, 0, 1));
    }

    /**
     * The review's rays: a fireball 150 m out in a bent plume's clear box (τ 0.05 over 0-200 m) with a dense cloud (τ 3) just
     * behind it passes the plume's share, not the cloud (boxes alone: 0.15); a quad behind a dense near cloud with a 500 m clear
     * plume box behind it is hidden (boxes alone: 0.8); a column at the middle of a 24 m launch cloud 1.4-1.6 km out takes half of
     * it at every slice alignment.
     */
    @Test
    void theQuadTakesTheMatterInFrontOfIt() {
        double inPlume = law(150, 5000, new Volume(0, 200, 0, 200, 0.05), new Volume(200, 240, 200, 240, 3));
        assertTrue(inPlume > 0.9, "a fireball in a plume's clear box in front of a cloud: " + inPlume);
        double behind = law(300, 5000, new Volume(100, 140, 100, 140, 3), new Volume(150, 650, 150, 650, 0.05));
        assertTrue(behind < 0.07, "a quad behind a dense cloud: " + behind);
        for (double d = 1400; d <= 1600; d += 5) {
            double t = law(d, 5000, new Volume(d - 12, d + 12, d - 12, d + 12, 2));
            assertTrue(Math.abs(t - Math.exp(-1)) < 0.03, String.format(Locale.ROOT, "%.0f m: %.3f against %.3f", d, t, Math.exp(-1)));
        }
    }

    /**
     * A quad beside a volume's boxes (the trail's foot, the launch cloud's puffs past its rows' boxes) whose pixel the grid's cells
     * cover with that volume at the quad's own depth: the matter is not in front of it, so no more than the part of the cloud the
     * slices place before the quad's slice dims it (taken as in front, the quad drew at e^-2 of itself: gone in the sandbox).
     */
    @Test
    void aQuadBesideTheBoxesKeepsTheBlurredMatterBehind() {
        for (double d = 1400; d <= 1600; d += 5) {
            double t = law(d, 5000, new Volume(d, d, d - 12, d + 12, 2));
            assertTrue(t >= Math.exp(-1) - 1e-9, String.format(Locale.ROOT, "%.0f m: %.3f", d, t));
        }
    }

    /** Matter of a uniform cloud from a to b (1 per metre) in front of depth z as froxelNear reads the slices' sums. */
    private static double grid(double z, double a, double b, double near, double growth) {
        double first = near * Math.exp(growth);
        if (z < first) return 0;
        double s = Math.log(z / near) / growth - 1;
        int k = (int) Math.floor(s);
        // slice k holds the matter up to boundary k + 1
        double at = upTo(near * Math.exp((k + 1) * growth), a, b), next = upTo(near * Math.exp((k + 2) * growth), a, b);
        return at + (next - at) * (s - k);
    }

    private static double upTo(double z, double a, double b) {
        return Math.clamp(z - a, 0, b - a);
    }

    private static String body(String source, String head) {
        int at = source.indexOf(head);
        assertTrue(at >= 0, "no " + head);
        int open = source.indexOf('{', at), depth = 1, i = open + 1;
        for (; depth > 0; i++) {
            if (source.charAt(i) == '{') depth++;
            if (source.charAt(i) == '}') depth--;
        }
        return source.substring(open, i);
    }
}
