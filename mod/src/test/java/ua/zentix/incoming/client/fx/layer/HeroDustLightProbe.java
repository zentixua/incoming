package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.GlslFunction;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Probe: hero light terms (hero.glsl heroStep) for thin sunlit dust, as radiance over a white wall's. Prints only. */
class HeroDustLightProbe {
    @Test
    void thinDustInSun() throws Exception {
        String src = Files.readString(Path.of("src/main/resources/assets/incoming/shaders/include/pall.glsl")).replaceAll("//[^\n]*", "");
        GlslFunction diffuse = GlslFunction.parse(src, "pallDiffuse");
        double w = 0.8, g = 0.375;
        for (double tau : new double[]{0.01, 0.1, 0.5, 2}) {
            Map<String, Double> a = new HashMap<>(Map.of("w", w, "g", g, "tau", tau, "tc", 2 * tau, "ground", 0.0, "mu1", 1.0, "f1", 1.0, "mu2", 1.0, "f2", 0.0, "top", 0.0));
            a.put("bottom", 0.0); a.put("c", 0.0);
            double sun = diffuse.call(a);
            Map<String, Double> v = new HashMap<>(Map.of("w", w, "g", g, "tau", tau, "tc", 2 * tau, "ground", 0.2, "mu1", 1.0, "f1", 0.0, "mu2", 1.0, "f2", 0.0, "top", 0.4));
            v.put("bottom", 0.2 * 0.8); v.put("c", 0.0);
            double vert = diffuse.call(v);
            System.out.printf(Locale.ROOT, "tau %.2f: sun diffuse %.3f, vertical (sky 0.4, land 0.16) %.3f, single at 90 deg %.3f%n", tau, sun, vert,
                    0.25 * (1 - g * g) / Math.pow(1 + g * g, 1.5));
        }
    }
}
