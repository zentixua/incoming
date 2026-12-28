package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.plume.Smoke;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The Grad trail's ribbon against its law: the centre depth across from {@code TrailModel} (salts, 650 m burn path, class D,
 * wind 3 m/s), the colour per opacity of a thin layer of white salts, the strip's matter whole under the pixel floor, and its
 * break-up with age. A thin trail drawn in the thick layer's colour (R∞ of salts, 0.44 linear) read as a faint grey smudge
 * against the sky at a quarter of the light it scatters.
 */
class GradRibbonTest {
    private static final double WIND = 3, BRUNT = 0.012, CLASS = Stability.D;

    private static TrailModel.Trail grad() {
        return ClientWeaponSpec.of(WeaponType.ROCKET).airframe(false).far().stage(FlightPhase.BOOST).trail();
    }

    /** Centre depth across at age seconds and the matter's albedo ({@link TrailModel#look}). */
    private static double[] look(double age) {
        TrailModel.Trail t = grad();
        double inv = t.inverseSpeed(80, WIND), out[] = new double[TrailModel.LOOK];
        TrailModel.look(t, age, inv, 0, WIND, 0, TrailModel.riseScale(t, inv, BRUNT), BRUNT, CLASS, out);
        return new double[]{out[5] / (Math.sqrt(2 * Math.PI) * out[4]), out[6], out[4], out[5]};
    }

    @Test
    void depthAcrossFollowsTheLaw() {
        // E = 0.211 kg/s of salts × 1.9 s / 650 m × 2000 m²/kg = 1.23 m²/m; σ 0.47 → 2.37 m over 10 s
        TrailModel.Trail t = grad();
        assertEquals(1.23, TrailModel.smoke(t, t.inverseSpeed(80, WIND)), 0.03);
        // centre opacity across 0.65, 0.42, 0.19, 0.12 at 0, 2, 10, 20 s
        double[][] expect = {{0, 0.65}, {2, 0.42}, {10, 0.19}, {20, 0.12}};
        for (double[] e : expect) System.out.println("GRAD " + e[0] + " " + (1 - Math.exp(-look(e[0])[0])) + " " + look(e[0])[2]);
        for (double[] e : expect) assertEquals(e[1], 1 - Math.exp(-look(e[0])[0]), 0.05 * e[1], "centre opacity at " + e[0] + " s");
        double[] life = new double[2];
        TrailModel.birth(t, t.inverseSpeed(80, WIND), Air.SEA + 70, WIND, Air.CALM, life);
        assertEquals(170, life[0], 20, "visible life, s");
    }

    @Test
    void thinSaltsScatterNearlyAllTheyExtinguish() {
        double w = Smoke.SALTS.albedo, f = Smoke.ASYMMETRY * Smoke.ASYMMETRY, scaled = (1 - f) * w / (1 - f * w);
        // limits of the slab: thin — ω', thick — the thick layer's R∞
        assertEquals(scaled, Smoke.perOpacity(w, 1e-5), 1e-3);
        assertEquals(Smoke.reflectance(w) , Smoke.perOpacity(w, 400), 0.15 * Smoke.reflectance(w),
                "thick salts approach their R∞ (" + Smoke.reflectance(w) + ")");
        // absorbing smoke: the more of it, the darker per opacity
        double last = 2;
        for (double tau = 0.01; tau < 100; tau *= 2) {
            double c = Smoke.perOpacity(w, tau);
            assertTrue(c <= last + 1e-12, "monotone at τ " + tau);
            last = c;
        }
        assertEquals(1, Smoke.perOpacity(1, 0.4, 3), 1e-9, "conservative scattering sends back all it extinguishes");
        // the Grad trail at 0, 10 and 20 s: 0.8–0.9 of white per opacity, about twice its thick layer's
        for (double age : new double[]{0, 10, 20}) {
            double[] l = look(age);
            double c = Smoke.perOpacity(l[1], l[0]);
            assertTrue(c > 0.8 && c < 0.91, "Grad at " + age + " s: " + c);
            assertTrue(c > 1.8 * Smoke.reflectance(l[1]), "brighter than the thick layer at " + age + " s");
        }
    }

    @Test
    void pixelFloorKeepsTheMatterAndBreakUpIsTheLaws() {
        double[] l = look(10);
        double pixel = Math.toRadians(70) / 1080;
        FarSprites.End near = FarSprites.Ribbons.end(new FarSprites.End(), 0, 0, 100, l[2], l[3], 1, 1, 1, 1, 0, 0, 0, pixel);
        assertEquals(l[2], near.sigma, 1e-12, "at 100 m the tube is wider than the floor");
        assertEquals(l[0], near.tau, 1e-9);
        FarSprites.End far = FarSprites.Ribbons.end(new FarSprites.End(), 0, 0, 6000, l[2], l[3], 1, 1, 1, 1, 0, 0, 0, pixel);
        assertTrue(far.sigma > l[2], "at 6 km the floor widens it");
        assertEquals(l[0] * l[2], far.tau * far.sigma, 1e-9, "the same matter across");
        assertEquals(TrailModel.torn(l[0]), far.sparse, 1e-12, "break-up from the law's depth, not the floored one");
        // break-up grows as the trail fades: intact while dense, fully torn at the visibility threshold
        double prev = -1;
        for (double age : new double[]{0, 2, 10, 20, 60, 120}) {
            double s = TrailModel.torn(look(age)[0]);
            assertTrue(s >= prev, "break-up never undoes itself: " + age + " s");
            prev = s;
        }
        assertEquals(0, TrailModel.torn(TrailModel.INTACT), 1e-12);
        assertEquals(1, TrailModel.torn(TrailModel.THRESHOLD), 1e-12);
        assertEquals(0, TrailModel.torn(look(0)[0]), 1e-12, "a fresh Grad trail is whole");
        // BM-21 footage: the salvo's trails stay continuous columns for their first ~10 s, never torn into wisps by 8 s
        assertEquals(0, TrailModel.torn(look(10)[0]), 1e-12, "whole at 10 s");
        assertEquals(0, TrailModel.torn(look(20)[0]), 1e-12, "whole at 20 s, faint");
    }
}
