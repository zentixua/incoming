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
 * pixel: the frame's transmittance there to the power of the volumes' share in front by their boxes ({@code fx.fsh heroFront}),
 * never by the screen grid's sums at its depth. The grid's cells hold a 12-16 px mean, and its 64 slices are ~190 m deep at 1.5
 * km: a 24 m launch cloud's matter lay in front of the column or behind it by where the column's depth fell in a slice, and the
 * column's silhouette in the cloud became a flat light patch with its straight edges.
 */
class LayerQuadHeroFrontTest {
    @Test
    void layerQuadsTakeStrikeSmokeAtTheirPixel() throws IOException, URISyntaxException {
        Path core = Path.of(LayerQuadHeroFrontTest.class.getResource("/assets/incoming/shaders/core").toURI());
        String fsh = Files.readString(core.resolve("fx.fsh")).replaceAll("//[^\\n]*", "");
        String vsh = Files.readString(core.resolve("fx.vsh")).replaceAll("//[^\\n]*", "");
        String front = body(fsh, "float heroFront(");
        assertTrue(front.contains("heroBoxesTo(Sampler11"), "the volumes' share in front by their boxes on the pixel's ray");
        assertTrue(front.contains("pow(max(through"), "the pixel's own transmittance on the frame");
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
