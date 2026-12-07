package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Review1 probes of the visible-life law (CloudModel.thin/fade/groundFade). Prints; REVIEW1_STRICT=1 makes the findings fail.
 * Run: ./gradlew test --tests '*Review1LifeProbe*' -i
 */
class Review1LifeProbe {
    private static final CloudModel.Air AIR = new CloudModel.Air(Stability.brunt(3), 3, 0, Stability.alpha(3), 3, 0.5);
    private static final boolean STRICT = System.getenv("REVIEW1_STRICT") != null;

    /** Share of the cap's matter removed by thinning in the cloud's first minute, when the footage still shows it dense. */
    @Test
    void earlyThinning() {
        for (WeaponType w : new WeaponType[]{WeaponType.LOITER, WeaponType.ROCKET, WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = new CloudModel(BlastSource.of(w, false), AIR);
            StringBuilder b = new StringBuilder();
            for (double t : new double[]{5, 10, 20, 30, 60, 120})
                b.append(String.format(Locale.ROOT, " t%.0f fade %.3f tau %.2f shown %.2f |", t, m.fade(t), m.tau(t), m.tau(t) * m.fade(t)));
            System.out.printf(Locale.ROOT, "LIFE %s W %.1f capLife %.0f groundLife %.0f own %.0f:%s%n", w, BlastSource.of(w, false).chargeKg(),
                    m.capLife(), m.groundLife(), m.life(), b);
            if (STRICT) org.junit.jupiter.api.Assertions.assertTrue(m.fade(0.1 * m.capLife()) > 0.9,
                    w + ": cap matter at a tenth of its life thinned to " + m.fade(0.1 * m.capLife()));
        }
    }

    /**
     * When the cap ends before its ground dust (capLife < groundLife), blobs() takes the cap-gone branch, which emits the ground
     * and skirt clumps without their slot() calls: every puff of the low dust renumbers in one frame (new offsets, sizes,
     * frames, mirrors) and Snapshot rates match by emission order. Sweep for such strikes and count the identity change.
     */
    @Test
    void capGoneBranchDropsSlots() {
        int found = 0;
        for (double kg : new double[]{0.5, 1, 3, 6.4, 20, 50, 150, 450}) {
            for (double hob : new double[]{0, 1, 3, 6}) {
                for (var air : new CloudModel.Air[]{AIR, new CloudModel.Air(Stability.brunt(5), 1, 0, Stability.alpha(5), 5, 0.9),
                        new CloudModel.Air(Stability.brunt(0), 8, 0, Stability.alpha(0), 0, 0.2)}) {
                    CloudModel m = new CloudModel(new BlastSource(WeaponType.MISSILE, kg, 0, true, false), air, false, hob);
                    if (!(m.capLife() < m.groundLife())) continue;
                    double before = m.capLife() * (1 - 1e-6), after = Math.min(m.capLife() * (1 + 1e-6) + 1e-6, 0.5 * (m.capLife() + m.groundLife()));
                    List<Integer> a = slots(m, before), c = slots(m, after);
                    if (found++ < 100)
                        System.out.printf(Locale.ROOT, "CAPGONE kg %.1f hob %.0f capLife %.1f groundLife %.1f slots before %s after %s%n", kg, hob, m.capLife(),
                                m.groundLife(), a.subList(0, Math.min(6, a.size())), c.subList(0, Math.min(6, c.size())));
                    if (STRICT) org.junit.jupiter.api.Assertions.assertFalse(c.isEmpty() && !a.isEmpty(),
                            "ground clumps lose their identity when the cap ends: kg " + kg + " hob " + hob);
                }
            }
        }
        System.out.println("CAPGONE cases " + found);
    }

    /** slot() calls that precede ground/crushed clumps at age t (empty list: they come unnumbered). */
    private static List<Integer> slots(CloudModel m, double t) {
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

    /** Real weapons (spec charge and fuel), contact burst on soil, Pasquill A–F and wind 1/3/8 m/s: strikes whose cap ends first. */
    @Test
    void realWeaponsCapEndsFirst() {
        for (WeaponType w : WeaponType.values()) {
            BlastSource s;
            try { s = BlastSource.of(w, false); } catch (RuntimeException e) { continue; }
            System.out.printf(Locale.ROOT, "REALW %s W %.1f fuel %.1f%n", w, s.chargeKg(), s.fuelKg());
            if (!(s.chargeKg() > 0)) continue;
            for (double hob : new double[]{0, 1, 2, 4, 8}) for (int cls = 0; cls <= 5; cls++) for (double wind : new double[]{1, 3, 8}) for (double hum : new double[]{0.2, 0.5, 0.9}) {
                CloudModel m = new CloudModel(s, new CloudModel.Air(Stability.brunt(cls), wind, 0, Stability.alpha(cls), cls, hum), false, hob);
                if (m.capLife() < m.groundLife())
                    System.out.printf(Locale.ROOT, "REALCAP %s W %.1f hob %.0f class %d wind %.0f hum %.1f capLife %.1f groundLife %.1f%n", w, s.chargeKg(), hob, cls, wind, hum,
                            m.capLife(), m.groundLife());
            }
        }
    }

    /** SAM interceptor bursts (FarBlasts.airburst: BlastSource.air, STONE target at its height): low bursts whose cap ends first. */
    @Test
    void samBurstCapEndsFirst() {
        double kg = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt();
        int n = 0;
        for (double hob : new double[]{0.5, 1, 2, 3, 5, 8, 12}) for (int cls = 0; cls <= 5; cls++) for (double wind : new double[]{1, 3, 8}) {
            BlastSource s = BlastSource.air(kg);
            CloudModel m = new CloudModel(s, new CloudModel.Air(Stability.brunt(cls), wind, 0, Stability.alpha(cls), cls, 0.5),
                    BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.STONE, kg, hob), hob, GroundDust.Ground.BARE);
            if (m.capLife() < m.groundLife()) {
                n++;
                System.out.printf(Locale.ROOT, "SAMCAP W %.1f hob %.1f class %d wind %.0f capLife %.1f groundLife %.1f family %s%n", kg, hob, cls, wind,
                        m.capLife(), m.groundLife(), m.target.family());
            }
        }
        System.out.println("SAMCAP cases " + n);
    }

    /** Bomb breach clouds (BlastSource.buried: BUNKER, the share of the charge in the air, no fuel). */
    @Test
    void bombBreachCapEndsFirst() {
        int n = 0, all = 0;
        for (double kg : new double[]{5, 20, 50, 100, 200, 400, 700}) for (int cls = 0; cls <= 5; cls++) for (double wind : new double[]{1, 3, 8}) {
            CloudModel m = new CloudModel(new BlastSource(WeaponType.BUNKER, kg, 0, true, false),
                    new CloudModel.Air(Stability.brunt(cls), wind, 0, Stability.alpha(cls), cls, 0.5));
            all++;
            if (m.capLife() < m.groundLife()) {
                n++;
                System.out.printf(Locale.ROOT, "BOMBCAP W %.0f class %d wind %.0f capLife %.1f groundLife %.1f%n", kg, cls, wind, m.capLife(), m.groundLife());
            }
        }
        System.out.println("BOMBCAP cases " + n + " of " + all);
    }

    @Test
    void whichAir() {
        for (BlastSource s : new BlastSource[]{new BlastSource(WeaponType.MISSILE, 50, 0, true, false), BlastSource.of(WeaponType.DRONE, false),
                BlastSource.of(WeaponType.ROCKET, false), BlastSource.of(WeaponType.MISSILE, false), new BlastSource(WeaponType.BUNKER, 200, 0, true, false)})
            for (int cls : new int[]{0, 3, 5}) for (double wind : new double[]{1, 8}) for (double hum : new double[]{0.2, 0.9}) {
                CloudModel m = new CloudModel(s, new CloudModel.Air(Stability.brunt(cls), wind, 0, Stability.alpha(cls), cls, hum));
                if (m.capLife() < m.groundLife()) System.out.printf(Locale.ROOT, "WHICH %s W %.0f fuel %.0f class %d wind %.0f hum %.1f cap %.1f ground %.1f%n",
                        s.weapon(), s.chargeKg(), s.fuelKg(), cls, wind, hum, m.capLife(), m.groundLife());
            }
    }

    @Test
    void realWeaponsOnMaterials() {
        int n = 0, all = 0;
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET, WeaponType.LOITER})
            for (var mat : ua.zentix.incoming.warhead.GroundMaterial.values()) for (int cls : new int[]{0, 1, 3, 5}) for (double wind : new double[]{1, 4, 8}) {
                BlastSource s = BlastSource.of(w, false);
                CloudModel m;
                try {
                    m = new CloudModel(s, new CloudModel.Air(Stability.brunt(cls), wind, 0, Stability.alpha(cls), cls, 0.5),
                            BlastTarget.of(mat, s.chargeKg(), 0), 0, GroundDust.Ground.BARE);
                } catch (RuntimeException e) { continue; }
                all++;
                if (m.capLife() < m.groundLife()) {
                    n++;
                    System.out.printf(Locale.ROOT, "MAT %s %s class %d wind %.0f cap %.1f ground %.1f%n", w, mat, cls, wind, m.capLife(), m.groundLife());
                }
            }
        System.out.println("MAT cases " + n + " of " + all);
    }

    /**
     * LIFE_AIR (7) applies only while the burst lofts no ground dust at all; the first gram of wave dust switches the cap to LIFE_SOIL
     * (75): a SAM burst a little lower keeps its smoke ~10 times longer. Prints capLife against height of burst over bare soil.
     */
    @Test
    void airburstLifeSwitch() {
        double kg = ua.zentix.incoming.defense.InterceptorSpec.SAM.passport().warhead().tnt();
        double prev = Double.NaN;
        for (double hob = 0.5; hob <= 3000; hob *= 1.08) {
            BlastSource s = BlastSource.air(kg);
            CloudModel m = new CloudModel(s, AIR, BlastTarget.of(ua.zentix.incoming.warhead.GroundMaterial.STONE, kg, hob), hob, GroundDust.Ground.BARE);
            double lofted = m.ground().total + m.ground().underBall(CloudModel.LIFE_MAX) + m.dust;
            System.out.printf(Locale.ROOT, "AIRLIFE W %.1f hob %.2f lofted %.3g kg capLife %.1f groundLife %.1f tau10 %.3f shown10 %.3f%n", kg, hob, lofted,
                    m.capLife(), m.groundLife(), m.tau(10), m.tau(10) * m.fade(10));
            if (STRICT && !Double.isNaN(prev))
                org.junit.jupiter.api.Assertions.assertTrue(m.capLife() > 0.5 * prev, "cap life jumps from " + prev + " to " + m.capLife() + " at hob " + hob);
            prev = m.capLife();
        }
    }
}
