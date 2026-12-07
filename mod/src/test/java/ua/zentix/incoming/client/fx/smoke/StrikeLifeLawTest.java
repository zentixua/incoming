package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The visible-life law's review1 findings held as checks (review1-report S1, M2, M7; probes in {@code Review1LifeProbe}): the
 * life is continuous in what a burst lofts, and the low dust keeps its slots after the cap has gone.
 */
class StrikeLifeLawTest {
    private static final CloudModel.Air AIR = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);

    static CloudModel sam(double hob) {
        double kg = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt();
        return new CloudModel(BlastSource.air(kg), AIR, BlastTarget.of(GroundMaterial.STONE, kg, hob), hob, GroundDust.Ground.BARE);
    }

    /**
     * S1: a SAM burst's cloud life follows what it lofts, with no switch on a gram: between two heights the life changes no more than
     * the lofted share does (the share itself falls 40 times between 24 and 26 m, the wave layer's saltation threshold), and at the
     * Shahed-136's 45 m cruise it is an airburst's.
     */
    @Test
    void lifeIsContinuousInWhatTheBurstLofts() {
        double kg0 = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt(), span = (CloudModel.LIFE_SOIL - CloudModel.LIFE_AIR) * Math.cbrt(kg0);
        double prevLife = Double.NaN, prevShare = Double.NaN;
        for (double hob = 0.5; hob <= 3000; hob *= 1.08) {
            CloudModel m = sam(hob);
            double life = m.capLife(), share = Math.min(1, m.loftedShare() / CloudModel.LOFT_FULL);
            if (!Double.isNaN(prevLife)) assertTrue(Math.abs(life - prevLife) <= span * Math.abs(share - prevShare) + 1e-6 * span,
                    "cap life steps from " + prevLife + " to " + life + " at hob " + hob + " while the lofted share goes " + prevShare + " → " + share);
            prevLife = life;
            prevShare = share;
        }
        double kg = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt(), air = CloudModel.LIFE_AIR * Math.cbrt(kg);
        assertEquals(air, sam(45).capLife(), 0.05 * air, "45 m burst: an airburst's life");
        assertEquals(air, sam(200).capLife(), 1e-6 * air, "200 m burst: lofts nothing");
        // contact strikes keep the ground burst's life
        for (WeaponType w : new WeaponType[]{WeaponType.LOITER, WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR);
            assertEquals(CloudModel.LIFE_SOIL * Math.cbrt(BlastSource.of(w, false).chargeKg()), m.capLife(), 1e-6 * m.capLife(), w + " cap life");
        }
    }

    /**
     * The observed visible lives (life-report §6, a = 75 s·kg^-⅓ on soil): Lancet 108 s, Grad 139 s, Shahed-136 276 s, cruise
     * missile 398 s; the low dust ends at 0.7 of the cloud's life; the dust a contact burst lifts splits by COMBIC into cap 0.089,
     * stem 0.259 and skirt 0.652.
     */
    @Test
    void observedLivesAndMatterSplit() {
        WeaponType[] weapons = {WeaponType.LOITER, WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE};
        double[] lives = {108, 139, 276, 398};
        for (int i = 0; i < weapons.length; i++) {
            CloudModel m = new CloudModel(BlastSource.of(weapons[i], false), AIR);
            assertEquals(lives[i], m.capEnd(), 1, weapons[i] + " visible life");
            assertEquals(0.7 * m.capEnd(), m.groundEnd(), 1e-9, weapons[i] + " low dust life");
            assertTrue(m.life() <= m.capEnd() + 1e-9, weapons[i] + " drawn no longer than its observed life: " + m.life());
        }
        assertEquals(0.089, CloudModel.CAP_SHARE, 5e-4, "cap share");
        assertEquals(0.259, CloudModel.STEM_SHARE, 5e-4, "stem share");
        assertEquals(0.652, CloudModel.SKIRT_SHARE, 5e-4, "skirt share");
        assertEquals(1, CloudModel.CAP_SHARE + CloudModel.STEM_SHARE + CloudModel.SKIRT_SHARE, 1e-12, "split is whole");
    }

    /** M2: the wave layer and the skirt keep their slots once the cap has gone (synthetic no-fuel charges whose cap ends first). */
    @Test
    void lowDustKeepsItsSlotsAfterTheCap() {
        int found = 0;
        for (double kg : new double[]{0.5, 1, 3, 6.4, 20, 50, 150, 450}) for (double hob : new double[]{0, 1, 3, 6})
            for (var air : new CloudModel.Air[]{AIR, new CloudModel.Air(Stability.brunt(5), 1, 0, Stability.alpha(5), 5, 0.9),
                    new CloudModel.Air(Stability.brunt(0), 8, 0, Stability.alpha(0), 0, 0.2)}) {
                CloudModel m = new CloudModel(new BlastSource(WeaponType.MISSILE, kg, 0, true, false), air, false, hob);
                if (!(m.capLife() < m.groundLife())) continue;
                found++;
                double before = m.capLife() * (1 - 1e-6), after = Math.min(m.capLife() * (1 + 1e-6) + 1e-6, 0.5 * (m.capLife() + m.groundLife()));
                List<Integer> a = slots(m, before), c = slots(m, after);
                assertFalse(!a.isEmpty() && c.size() < a.size(), "ground clumps lose their identity when the cap ends: kg " + kg + " hob " + hob);
            }
        assertTrue(found > 0, "the fixture must reach the cap-gone branch");
    }

    /** Slots announced before each ground or skirt clump at age t. */
    static List<Integer> slots(CloudModel m, double t) {
        List<Integer> out = new ArrayList<>();
        int[] last = {-1};
        m.blobs(t, new CloudModel.Blobs() {
            @Override
            public void slot(int id) { last[0] = id; }

            @Override
            public void blob(double x, double y, double z, double sh, double sv, double soot, double dust, double water, double k, double rise) {}

            @Override
            public void ground(double x, double y, double z, double sh, double sv, double dust, double k) {
                if (last[0] >= 0) out.add(last[0]);
                last[0] = -1;
            }

            @Override
            public void crushed(double x, double y, double z, double sh, double sv, double dust, double k) {
                if (last[0] >= 0) out.add(last[0]);
                last[0] = -1;
            }
        });
        return out;
    }
}
