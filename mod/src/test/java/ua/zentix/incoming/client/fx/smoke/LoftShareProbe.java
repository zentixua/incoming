package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.Locale;

/** Probe (LOFT_PROBE=1): the share of a cloud's extinction that lofted ground dust carries, for real strikes and SAM bursts. */
class LoftShareProbe {
    static final CloudModel.Air AIR = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);

    static String row(CloudModel m) {
        double dust = DustModel.K_MIX * (m.dust + m.ground().underBall(CloudModel.LIFE_MAX) + m.ground().total + m.crushed().total);
        double soot = CloudModel.SOOT_K * m.soot;
        return String.format(Locale.ROOT, "dust ext %.3g m2 (cap %.3g kg, under %.3g, wave %.3g, skirt %.3g), soot ext %.3g m2 -> share %.4f; capLife %.0f",
                dust, m.dust, m.ground().underBall(CloudModel.LIFE_MAX), m.ground().total, m.crushed().total, soot, dust / (dust + soot), m.capLife());
    }

    @Test
    void print() {
        if (System.getenv("LOFT_PROBE") == null) return;
        for (WeaponType w : new WeaponType[]{WeaponType.LOITER, WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE})
            System.out.println("LOFT " + w + " contact: " + row(new CloudModel(BlastSource.of(w, false), AIR)));
        double kg = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt();
        for (double hob : new double[]{0.5, 2, 5, 10, 15, 18, 20, 22, 24, 26, 28, 32, 36, 45})
            System.out.println(String.format(Locale.ROOT, "LOFT SAM %.0f kg hob %5.1f: ", kg, hob) + row(new CloudModel(BlastSource.air(kg), AIR,
                    BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.STONE, kg, hob), hob, GroundDust.Ground.BARE)));
        for (double hob : new double[]{2, 10, 45})
            System.out.println(String.format(Locale.ROOT, "LOFT Shahed airburst hob %4.0f: ", hob) + row(new CloudModel(BlastSource.of(WeaponType.DRONE, false), AIR,
                    BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.STONE, 50, hob), hob, GroundDust.Ground.BARE)));
    }
}
