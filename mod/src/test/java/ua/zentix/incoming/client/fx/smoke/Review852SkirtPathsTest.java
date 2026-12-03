package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Review of PR #852, finding 3: the crushed skirt's footage calibration ({@link HeroShape#SKIRT_FINE}, the guide's "a
 * twentieth of the mass") was applied by the volume alone; the same skirt as clumps ({@code FarBlasts.Event.emit} crushed →
 * the matter rows of clouds without a slot or with a fading one, the puffs with the volume off) went at the model's whole
 * mass: 20 times denser (Shahed-136 at 2 s: 720.9 m² against 14 420 m²). Every path draws the model's skirt at that share: the
 * volume here, the emission by the same factor (its source checked; {@code Event} needs a level).
 */
class Review852SkirtPathsTest {
    private static final float[] DUST = {0.85f, 0.78f, 0.70f};

    @Test
    void skirtIsOneMatterOnEveryPath() throws Exception {
        CloudModel m = new CloudModel(BlastSource.of(WeaponType.DRONE, false), CloudModel.Air.STANDARD);
        double k = SmokeGrid.dustK(DUST[0], DUST[1], DUST[2]);
        float[] out = new float[HeroShape.TEXELS * 4];
        for (double t : new double[]{2, 10, 40}) {
            if (!HeroShape.write(m, t, DUST, DUST, DUST, 1, true, HeroShape.SKIRT_FINE, out, 0)) continue;
            double[] model = {0};
            m.blobs(t, new CloudModel.Blobs() {
                @Override public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double kelvin, double rise) {}
                @Override public void ground(double x, double y, double z, double sh, double sv, double dust, double kelvin) {}
                @Override public void crushed(double x, double y, double z, double sh, double sv, double dust, double kelvin) { model[0] += k * dust; }
                @Override public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb, double massB, double kelvin, double rise) {}
            });
            double rs = out[5 * 4 + 3], hs = out[6 * 4], ks = out[6 * 4 + 1];
            double volume = ks * HeroShape.SKIRT_VOLUME * rs * rs * hs, clumps = HeroShape.SKIRT_FINE * model[0];
            System.out.printf(Locale.ROOT, "Shahed-136 t %.0f s: skirt volume %.4g m², clumps %.4g m²%n", t, volume, clumps);
            assertEquals(volume, clumps, 1e-3 * volume, "skirt drawn by the volume and by the clumps, t " + t);
        }
        String src = Files.readString(Path.of("src/main/java/ua/zentix/incoming/client/far/FarBlasts.java"));
        int at = src.indexOf("public void crushed(");
        assertTrue(at > 0, "FarBlasts.Event.emit crushed");
        assertTrue(src.substring(at, src.indexOf("}", at)).contains("dustKg * HeroShape.SKIRT_FINE"), "the clumps carry the skirt's seen share");
    }
}
