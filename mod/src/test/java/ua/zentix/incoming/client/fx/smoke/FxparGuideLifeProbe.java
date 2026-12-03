package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Independent review (fxpar) probe: the player guide (docs/guide/weapons.md, "What a blast looks like") promises a cloud
 * visible about 2 minutes for a Lancet or a Grad, 4.5 for a Shahed-136, 6.5 for a cruise missile. Prints the model's
 * {@link CloudModel#life} on soil for each and checks the guide's numbers within 20 %.
 */
class FxparGuideLifeProbe {
    @Test
    void guideLivesMatchTheModel() {
        Object[][] cases = {{WeaponType.LOITER, 2.0}, {WeaponType.ROCKET, 2.0}, {WeaponType.DRONE, 4.5}, {WeaponType.MISSILE, 6.5}};
        StringBuilder off = new StringBuilder();
        for (Object[] c : cases) {
            WeaponType w = (WeaponType) c[0];
            BlastSource s = BlastSource.of(w, false);
            CloudModel m = new CloudModel(s, CloudModel.Air.STANDARD, false, 0, GroundDust.Ground.uniform(0, 1));
            double minutes = m.life / 60, guide = (double) c[1];
            System.out.printf(Locale.ROOT, "fxpar life %s: charge %.1f kg, life %.1f s = %.2f min (guide %.1f)%n", w, s.chargeKg(), m.life, minutes, guide);
            if (Math.abs(minutes - guide) > 0.2 * guide) off.append(String.format(Locale.ROOT, " %s %.2f min (guide %.1f);", w, minutes, guide));
        }
        assertTrue(off.isEmpty(), "guide lives off the model:" + off);
    }
}
