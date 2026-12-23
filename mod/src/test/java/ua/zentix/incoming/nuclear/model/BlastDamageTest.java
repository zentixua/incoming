package ua.zentix.incoming.nuclear.model;

import ua.zentix.blast.law.FuelBall;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import ua.zentix.incoming.nuclear.world.BlockResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BlastDamageTest {
    /** Kinney–Graham impulse against UFC 3-340-02 (Fig. 2-7, free air): within 20%. */
    @ParameterizedTest
    @CsvSource({"1, 134", "10, 18"})
    void impulseMatchesUfc(double z, double scaledPas) {
        double i = BlastModel.chemicalImpulse(z, 1, false);
        assertEquals(scaledPas, i, 0.2 * scaledPas, "Z = " + z);
    }

    /** The momentum grows as ∛W at the same scaled range. */
    @Test
    void impulseScalesWithCubeRoot() {
        double w = 125;
        assertEquals(5 * BlastModel.chemicalImpulse(2, 1, false), BlastModel.chemicalImpulse(2 * 5, w, false), 1e-6);
    }

    /** Threshold of masonry (12 psi) and wood (5 psi) at a large charge - Jarrett levels A and B (3,8 and 5,6), within 5 %. */
    @Test
    void thresholdsAreJarrettLevels() {
        assertEquals(BlastDamage.JARRETT_A, BlastDamage.scaledRange(BlastModel.kpa(12)), 0.05 * BlastDamage.JARRETT_A);
        assertEquals(BlastDamage.JARRETT_B, BlastDamage.scaledRange(BlastModel.kpa(5)), 0.05 * BlastDamage.JARRETT_B);
    }

    /** The pressure-impulse curve gives the Jarrett radius of weapon charges (3 kg - 2,4 t) with the accuracy of the table. */
    @ParameterizedTest
    @CsvSource({"12, 3", "12, 50", "12, 150", "12, 2400", "5, 6.4", "5, 50", "5, 150", "2, 50", "0.8, 150"})
    void curveGivesJarrettRadius(double psi, double tnt) {
        double pc = BlastModel.kpa(psi);
        double lo = 0.05, hi = 1e4;
        for (int i = 0; i < 80; i++) {
            double m = Math.sqrt(lo * hi);
            if (BlastDamage.breaks(BlastModel.surfaceOverpressureKpa(m, tnt), BlastModel.chemicalImpulse(m, tnt, true), pc)) lo = m;
            else hi = m;
        }
        double jarrett = BlastDamage.breakRange(pc, tnt);
        assertEquals(jarrett, lo, 0.03 * jarrett, psi + " psi, " + tnt + " kg");
    }

    /** A wall block's median breaking level is Jarrett's B (half the walls), not A (nearly all): masonry K ≈ 5.6. */
    @Test
    void wallBlocksBreakAtJarrettB() {
        assertEquals(BlastDamage.JARRETT_B, BlastDamage.blockRange(BlastModel.kpa(12), true), 0.08 * BlastDamage.JARRETT_B);
        double fragile = BlastModel.kpa(BlockResponse.FRAGILE_PSI);
        assertEquals(BlastDamage.scaledRange(fragile), BlastDamage.blockRange(fragile, true), 1e-6, "glazing keeps its own range");
        assertEquals(BlastDamage.scaledRange(BlastModel.kpa(2)), BlastDamage.blockRange(BlastModel.kpa(2), false), 1e-9, "trees keep the pressure range");
    }

    /**
     * Glass is the first block a wave breaks: no class (the 1 psi soft blocks, leaves, logs, walls) breaks below the
     * glazing pressure however long the load lasts, so the glass reach bounds every block's ({@code Warheads.breakReach}).
     */
    @ParameterizedTest
    @CsvSource({"1, true", "2, false", "4, true", "5, false", "5, true", "8, true", "12, true", "15, true", "24, true", "25, true"})
    void nothingBreaksBelowGlass(double psi, boolean wall) {
        double pc = BlastModel.kpa(psi);
        assertTrue(!BlastDamage.breaks(BlastDamage.GLAZING_KPA * 0.999, 1e12, pc, wall), psi + " psi");
        assertTrue(BlastDamage.blockRange(pc, wall) <= BlastDamage.blockRange(BlastDamage.GLAZING_KPA, true) + 1e-9, psi + " psi");
    }

    /** Spec radii: Shahed takes half the masonry walls within ~5.2 m (Jarrett B for 50 kg), "Tomahawk" within ~10.7 m. */
    @Test
    void passportRadii() {
        assertEquals(BlastDamage.jarrett(BlastDamage.JARRETT_B, 50), BlastDamage.breakRange(BlastModel.kpa(12), 50), 0.5);
        assertEquals(BlastDamage.jarrett(BlastDamage.JARRETT_B, 150), BlastDamage.breakRange(BlastModel.kpa(12), 150), 1.0);
        assertTrue(BlastDamage.breakRange(BlastModel.kpa(5), 50) > BlastDamage.breakRange(BlastModel.kpa(12), 50) * 1.3, "wood breaks farther than masonry");
    }

    /**
     * The guide's weapon table (docs/guide/weapons.md, "Breaks ... walls up to"): the median break radius of each wall
     * material for each warhead, as the guide rounds it.
     */
    @ParameterizedTest
    @CsvSource({
            "12, DRONE, 5", "12, LOITER, 0.8", "12, MISSILE, 10", "12, ROCKET, 1.3",
            "24, DRONE, 3.6", "24, LOITER, 0.6", "24, MISSILE, 7.6", "24, ROCKET, 0.9",
            "4, DRONE, 8.5", "4, LOITER, 1.3", "4, MISSILE, 18", "4, ROCKET, 2.2"})
    void guideWallRadii(double psi, ua.zentix.incoming.strike.WeaponType weapon, double guide) {
        double r = BlastDamage.breakRange(BlastModel.kpa(psi), weapon.spec().charge());
        assertEquals(guide, r, Math.max(0.1, guide * 0.04), weapon + " at " + psi + " psi: " + r);
    }

    /**
     * An endless load (a large charge's impulse, or gases held in a room) breaks a wall block at the B-level pressure:
     * about 5 psi for 12 psi masonry, Glasstone & Dolan 1977 §5.67 (an unreinforced brick house at 5 psi is damaged beyond
     * repair); never below it however long it lasts.
     */
    @Test
    void endlessLoadBreaksMasonryAtTheBLevel() {
        double pc = BlastModel.kpa(12);
        assertTrue(BlastDamage.breaks(BlastModel.kpa(6), 1e9, pc));
        assertTrue(!BlastDamage.breaks(BlastModel.kpa(4), 1e9, pc));
    }

    /**
     * The conventional and nuclear laws agree on a wall facing the burst: the endless-load (B-level) pressure that breaks
     * a wall block is the incident pressure whose normal reflection is the nuke's threshold P_c, within 6 % (masonry 5.4
     * psi reflects to 12.3, concrete 10.0 to 25.4: Jarrett's fixed B/A ratio against a reflection factor that grows with
     * pressure).
     */
    @ParameterizedTest
    @CsvSource({"12", "24"})
    void wallLevelReflectsToTheNuclearThreshold(double psi) {
        double pc = BlastModel.kpa(psi);
        double lo = 1, hi = pc;
        for (int i = 0; i < 60; i++) {
            double m = 0.5 * (lo + hi);
            if (BlastDamage.breaks(m, 1e12, pc)) hi = m;
            else lo = m;
        }
        assertEquals(pc, BlastInjury.reflectedKpa(hi), 0.06 * pc, psi + " psi: floor " + BlastModel.psi(hi) + " psi incident");
    }

    /** Gases 10 kg in the room 3×3×3: 2,25·(10/27)^0,72 MPa ≈ 1,1 MPa; without openings they hold, with a window 1 m² - ~0,13 s. */
    @Test
    void roomGasPressure() {
        assertEquals(1101, BlastDamage.quasiStaticKpa(10, 27), 5);
        assertTrue(Double.isInfinite(BlastDamage.ventSeconds(27, 0)));
        assertEquals(0.132, BlastDamage.ventSeconds(27, 1), 0.002);
        // shahed gases in the house 5×8×5 break the entire masonry of the walls (pressure is above the threshold, impulse - the curve has no limit)
        double kpa = BlastDamage.quasiStaticKpa(50, 200);
        assertTrue(BlastDamage.breaks(kpa, kpa * 1000 * BlastDamage.ventSeconds(200, 8), BlastModel.kpa(12 * BlockResponse.JITTER_MAX)));
    }

    /**
     * Below the UFC chart (about 0.03 kg/m³) the gases' energy bounds their pressure: a Lancet's breach share (0.44 kg)
     * in a 100 m³ room gives 0.4 × 15 MJ/kg × 0.0044 kg/m³ = 26 kPa, below the masonry B level (the fit's 54 kPa is more
     * than the gases hold), so brick walls stand; the Shahed's room keeps the fit.
     */
    @Test
    void lightGasesInABigRoomStayWithinTheirEnergy() {
        assertEquals(26.4, BlastDamage.quasiStaticKpa(0.44, 100), 0.1);
        assertEquals(2250 * Math.pow(50 / 108.0, 0.72), BlastDamage.quasiStaticKpa(50, 108), 1e-9);
        // continuous where the two meet, and never above the bound
        for (double w = 0.01; w < 100; w *= 1.3) {
            double kpa = BlastDamage.quasiStaticKpa(w, 100);
            assertTrue(kpa <= 6000 * w / 100 + 1e-9 && kpa <= 2250 * Math.pow(w / 100, 0.72) + 1e-9, w + " kg: " + kpa);
        }
        double pc = BlastModel.kpa(12);
        double lancet = BlastDamage.quasiStaticKpa(0.44, 100);
        assertTrue(!BlastDamage.breaks(lancet, lancet * 1000 * BlastDamage.ventSeconds(100, 12), pc), "brick walls stand a Lancet's breach gases");
    }

    /**
     * Gases fill a room with its windows and doorways (a 5×5×4 room with one window, or with a whole wall missing), not
     * the air under an eave (a 24 m strip one block deep and 4 high, open along its length) or a 3×3×3 porch open on
     * three sides: those vent within one sound crossing.
     */
    @Test
    void onlyEnclosedSpacesHoldGas() {
        assertTrue(BlastDamage.holdsGas(100, 1));
        assertTrue(BlastDamage.holdsGas(100, 20));
        assertTrue(BlastDamage.holdsGas(100, 0));
        assertTrue(!BlastDamage.holdsGas(96, 104));
        assertTrue(!BlastDamage.holdsGas(27, 27));
    }

    /** A broken block at the threshold dampens the wave, deep in the zone it hardly interferes. */
    @Test
    void brokenBlockPassesTheRest() {
        double pc = BlastModel.kpa(5);
        double edge = BlastDamage.breakRange(pc, 50);
        double near = BlastDamage.passes(BlastModel.surfaceOverpressureKpa(1, 50), BlastModel.chemicalImpulse(1, 50, true), pc, true);
        double far = BlastDamage.passes(BlastModel.surfaceOverpressureKpa(edge * 0.98, 50), BlastModel.chemicalImpulse(edge * 0.98, 50, true), pc, true);
        assertTrue(near > 0.5, "at the charge " + near);
        assertTrue(far < 0.1, "at the edge " + far);
        assertEquals(0, BlastDamage.passes(BlastModel.surfaceOverpressureKpa(edge * 1.2, 50), BlastModel.chemicalImpulse(edge * 1.2, 50, true), pc, true));
    }

    /** crater Shahed in dry soil - 2,4 m in diameter, 0,6 m in depth; ball of fuel 30 kg - 18 m, 1,4 s, ~9 cal/cm². */
    @Test
    void craterAndFuelFireball() {
        assertEquals(1.2, CraterModel.chargeRadius(50, CraterModel.Soil.DRY), 0.01);
        assertEquals(0.6, CraterModel.chargeDepth(50, CraterModel.Soil.DRY), 0.01);
        assertEquals(Math.PI / 4 * Math.pow(1.2, 3), CraterModel.chargeVolume(50, CraterModel.Soil.DRY), 0.02);
        assertEquals(18.0, FuelBall.diameter(30), 0.1);
        assertEquals(1.40, FuelBall.seconds(30), 0.01);
        assertEquals(9.2, FuelBall.exposure(30), 0.2);
        // ball burns three quarters of the fuel to impact: Shahed 22,5 kg from 30
        assertEquals(22.5, FuelBall.ballKg(30), 1e-9);
    }
}
