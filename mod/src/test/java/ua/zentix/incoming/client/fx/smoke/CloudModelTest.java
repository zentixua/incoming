package ua.zentix.incoming.client.fx.smoke;

import ua.zentix.incoming.util.Stability;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.nuclear.model.BlackBody;
import ua.zentix.incoming.nuclear.model.FuelFireball;
import ua.zentix.incoming.strike.WeaponType;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Conventional-explosion cloud laws: MTT rise, Church, CCPS fuel fireball, matter, fire color, lifetime. */
class CloudModelTest {
    private static CloudModel model(WeaponType w, CloudModel.Air air) {
        return new CloudModel(BlastSource.of(w, false), air);
    }

    /** Source: charge and fuel without a fire stage (little heat, small fireball), rising nearly like a point thermal. */
    private static CloudModel point(double tntKg, CloudModel.Air air) {
        return new CloudModel(new BlastSource(WeaponType.MISSILE, tntKg, 0, true, false), air);
    }

    /**
     * MTT thermal in stable air: maximum center height (8F/(α³N²))^¼ (F = 3B/(4π)), reached after π/N seconds, in two
     * stratifications (standard atmosphere and nighttime inversion). A finite initial sphere is the same thermal from
     * a "virtual origin" R₀/α below it (a point source would reach R₀ at height R₀/α); apex time is independent of sphere size.
     */
    @Test
    void riseFollowsMttInTwoStratifications() {
        for (double n : new double[]{CloudModel.N_STANDARD, Stability.brunt(Stability.F)}) {
            CloudModel.Air air = new CloudModel.Air(n, 0, 0, 0.14, 3, 0.5);
            for (double kg : new double[]{6.4, 50, 450}) {
                CloudModel m = point(kg, air);
                double f = 3 * m.buoyancy / (4 * Math.PI);
                // point thermal of the same buoyancy starting at the virtual origin: sphere radius / α below its center
                double zMax = Math.pow(8 * f / (Math.pow(CloudModel.ALPHA, 3) * n * n), 0.25) - m.radius(0) / CloudModel.ALPHA + m.height(0);
                assertEquals(1, m.topZ / zMax, 0.03, "N " + n + ", " + kg + " kg: apex " + m.topZ + " versus MTT " + zMax);
                assertEquals(Math.PI / n, m.topSeconds, 0.08 * Math.PI / n, "N " + n + ", " + kg + " kg: apex time");
                // thermal radius at the apex is α·height (MTT: dR/dz = α), corrected for the initial sphere
                assertEquals(CloudModel.ALPHA, (m.topR - m.radius(0)) / (m.topZ - m.height(0)), 0.03);
            }
        }
    }

    /** At night (inversion), the cloud is lower than by day: z ∝ N^(−½). */
    @Test
    void stableNightKeepsTheCloudLower() {
        CloudModel day = model(WeaponType.DRONE, air(Stability.B, 0.9, 0.45, 0.5)), night = model(WeaponType.DRONE, air(Stability.F, 0.9, 0.45, 0.5));
        assertTrue(night.topZ < day.topZ, "night " + night.topZ + ", day " + day.topZ);
        assertEquals(Math.sqrt(CloudModel.N_STANDARD / Stability.brunt(Stability.F)), night.topZ / day.topZ, 0.1);
    }

    /** Explosive cloud in a standard atmosphere: Church top (92.6·W^¼ m); the W^¼ law itself follows from MTT. */
    @Test
    void highExplosiveCloudFollowsChurch() {
        for (double kg : new double[]{3, 6.4, 50, 150, 450}) {
            CloudModel m = point(kg, CloudModel.Air.STANDARD);
            double church = 92.6 * Math.pow(kg, 0.25);
            assertEquals(1, (m.topZ + m.topR) / church, 0.1, kg + " kg: top " + (m.topZ + m.topR) + " versus Church " + church);
        }
        // explosive heat in the cloud is one third of TNT energy; the wave and light carry away the rest
        assertEquals(0.31, CloudModel.HE_HEAT / 4.184e6, 0.03);
    }

    /**
     * CCPS fuel fireball: D = 5.8·M^⅓ m, burning for 0.45·M^⅓ s; the initial cloud volume, in which the heat sustains
     * fireball temperature, has the same size (the same fireball derived from heat and black-body radiation rather than CCPS).
     */
    @Test
    void fuelFireballFollowsCcps() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            CloudModel m = model(w, CloudModel.Air.STANDARD);
            double mass = ua.zentix.incoming.nuclear.model.FuelFireball.ballKg(BlastSource.of(w, false).fuelKg());
            assertEquals(5.8 * Math.cbrt(mass), m.fuelBall, 1e-9);
            assertEquals(0.45 * Math.cbrt(mass), m.fuelBallSeconds, 1e-9);
            assertEquals(1, m.radius(0) / (0.5 * m.fuelBall), 0.15, w + ": initial radius " + m.radius(0) + " versus CCPS fireball " + 0.5 * m.fuelBall);
            assertEquals(CloudModel.FUEL_BALL_K, m.ballKelvin(0.5 * (m.heBallSeconds + m.fuelBallSeconds)), 1e-9, "after the flash, fuel fireball");
        }
        // Shahed: 30 kg gasoline, 22.5 kg in the fireball (a quarter in the crater): 16.4 m fireball for 1.27 s (ref/passport.md: 12–21 m, 1.0–1.7 s)
        CloudModel drone = model(WeaponType.DRONE, CloudModel.Air.STANDARD);
        assertEquals(16.4, drone.fuelBall, 0.2);
        assertEquals(1.27, drone.fuelBallSeconds, 0.02);
        // Grad and Lancet have no fuel, hence no fuel fireball
        assertEquals(0, model(WeaponType.ROCKET, CloudModel.Air.STANDARD).fuelBall);
        assertEquals(0, model(WeaponType.LOITER, CloudModel.Air.STANDARD).fuelBall);
    }

    /**
     * Fire color follows a black body: the fuel fireball (~1480 K from 275 kW/m²) is orange (red > green > blue,
     * almost no blue); the detonation-products flash (3000 K) is warm white and hundreds of times brighter:
     * the same {@link BlackBody} as the nuke.
     */
    @Test
    void fireColourIsBlackBody() {
        assertEquals(1484, CloudModel.FUEL_BALL_K, 1);
        double[] fuel = new double[4], flash = new double[4];
        BlackBody.light(CloudModel.FUEL_BALL_K, fuel);
        BlackBody.light(CloudModel.HE_BALL_HOT, flash);
        assertTrue(fuel[0] > fuel[1] && fuel[1] > 10 * fuel[2], "fuel fireball is orange");
        assertTrue(flash[2] > 0.1 * flash[0], "flash is warm white");
        assertTrue(flash[3] > 100 * fuel[3], "flash is hundreds of times brighter than the fuel fireball");
        // cloud temperature falls: fire stage, then the thermal cools by entraining air
        CloudModel m = model(WeaponType.DRONE, CloudModel.Air.STANDARD);
        double prev = m.kelvin(0);
        for (double t = m.fireSeconds; t < 120; t += 1) {
            double k = m.kelvin(t);
            assertTrue(k <= prev + 1e-9, "t " + t);
            prev = k;
        }
        assertTrue(m.kelvin(60) < 300, "after a minute, cloud temperature is close to air temperature");
    }

    /** Free carbon and oxygen balance of the explosives: TNT is black, RDX has no free carbon. */
    @Test
    void sootFollowsTheComposition() {
        assertEquals(0.185, BlastSource.Explosive.TNT.freeCarbon(), 0.002);
        assertEquals(0, BlastSource.Explosive.RDX.freeCarbon(), 1e-12);
        assertEquals(-0.74, BlastSource.Explosive.TNT.oxygenBalance(), 0.005);
        assertEquals(-0.216, BlastSource.Explosive.RDX.oxygenBalance(), 0.002);
    }

    /** Two hot balls during the fire: detonation products flash hotter, then the fuel ball burns within its own budget. */
    @Test
    void theFlashIsBrighterThanTheFuelBall() {
        CloudModel m = model(WeaponType.DRONE, CloudModel.Air.STANDARD);
        double[] both = new double[4], late = new double[4];
        m.ballLight(0.1, both);
        m.ballLight(1.0, late);
        assertTrue(both[3] > late[3], "flash is brighter");
        assertEquals(BlackBody.luminance(CloudModel.FUEL_BALL_K) * m.radiation.fuel(), late[3], 1e-9, "after the flash, fuel fireball within its own budget");
    }

    /** Wind carries the cloud along, more strongly at height; condensation cloud occurs only in humid air. */
    @Test
    void windAndHumidity() {
        CloudModel calm = model(WeaponType.DRONE, air(Stability.B, 0, 0, 0.5)), windy = model(WeaponType.DRONE, air(Stability.B, 2, 0, 0.5));
        assertEquals(0, calm.driftX(120), 1e-9);
        assertTrue(windy.driftX(120) > 2 * 120, "wind is stronger aloft than at 10 m");
        assertEquals(0, model(WeaponType.MISSILE, air(Stability.B, 1, 0, 0.1)).condensation(), "dry: no condensation cloud");
        assertTrue(model(WeaponType.MISSILE, air(Stability.B, 1, 0, 0.8)).condensation() > 10, "humid: cloud present");
    }

    private static CloudModel.Air air(double stability, double windX, double windZ, double humidity) {
        return new CloudModel.Air(Stability.brunt(stability), windX, windZ, Stability.alpha(stability), (int) Math.round(stability), humidity);
    }

    /**
     * Fireball light does not switch off in a step (3.5.0: full fuel-fireball light until burnout, then 0): each tick,
     * radius changes by at most a fifth of its maximum (fuel fireball grows to D over a fifth of its burn), temperature
     * by at most 300 K (detonation-products flash cools in fractions of a second), and light, while above a thousandth
     * of the fuel maximum, falls no more than tenfold (Planck cooling is fast: 1700 → 1500 K gives an eightfold drop,
     * without cutting to zero). At the Draper point light is thousandths. Holds for all projectiles, day and night.
     * The short explosive pulse ends in less than a tick; FireballRadiationTest checks its continuity and budget.
     */
    @Test
    void fireballFadesWithoutSteps() {
        double[] light = new double[4];
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET, WeaponType.LOITER}) {
            for (double day : new double[]{1, 0}) {
                CloudModel m = model(w, air(day > 0.5 ? Stability.B : Stability.F, 0.9, 0.45, 0.5));
                assertTrue(m.fireSeconds > m.burnSeconds, w + ": cools after burnout");
                double rMax = 0, yMax = 0;
                for (double t = 0.05; t < m.fireSeconds + 0.5; t += 0.05) {
                    m.ballLight(t, light);
                    rMax = Math.max(rMax, m.ballRadius(t));
                    yMax = Math.max(yMax, light[3]);
                }
                double prevR = m.ballRadius(0.05), prevK = m.ballKelvin(0.05), prevY;
                m.ballLight(0.05, light);
                prevY = light[3];
                for (double t = 0.1; t < m.fireSeconds + 0.5; t += 0.05) {
                    m.ballLight(t, light);
                    double r = m.ballRadius(t), y = light[3], k = m.ballKelvin(t);
                    String at = w + " day " + day + " at " + String.format(java.util.Locale.ROOT, "%.2f", t) + " s: ";
                    // radius is checked while the fireball emits visibly (at the Draper point it is absent from screen: the fire body is already smoke)
                    if (prevY > 1e-3 * yMax) assertTrue(Math.abs(r - prevR) <= 0.2 * rMax, at + "radius " + prevR + " → " + r);
                    if (k > 0 && prevK > 0) assertTrue(Math.abs(k - prevK) <= 300, at + "temperature " + prevK + " → " + k);
                    if (m.source.fuelKg() > 0 && prevY > 1e-3 * yMax)
                        assertTrue(y >= 0.1 * prevY, at + "light " + prevY + " → " + y);
                    prevR = r;
                    prevY = y;
                    prevK = k;
                }
                m.ballLight(m.fireSeconds - 0.05, light);
                assertTrue(light[3] < 1e-3 * yMax, w + ": at the Draper point, light is thousandths, " + light[3] / yMax);
            }
        }
        // the fire body fades into smoke and smoke emerges with the same temperature share
        assertEquals(1, CloudModel.glowShare(CloudModel.FUEL_BALL_K), 1e-12);
        assertEquals(0, CloudModel.glowShare(CloudModel.DRAPER_K), 1e-12);
    }

    /**
     * Fireball grows from the impact point and rises without jumps (BLASTSEQ D01: at 0.1–0.2 s, center jumped 6 m for
     * Shahed and 14 m for missile; fuel fireball appeared at D/2 above ground): after detonation-products expansion,
     * center moves by at most 0.15 maximum radius per 0.05 s, including when the larger sphere changes, at burnout,
     * and for airbursts. While the fuel fireball grows, it rests on ground (bottom no higher than the impact point);
     * at burnout its center is 0.75·D (CCPS).
     */
    @Test
    void fireballGrowsFromTheGroundWithoutJumps() {
        List<CloudModel> models = new ArrayList<>();
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET, WeaponType.LOITER}) {
            models.add(model(w, air(Stability.D, 5, 0, 0.5)));
        }
        models.add(new CloudModel(BlastSource.air(20), air(Stability.D, 5, 0, 0.5), false, 15));
        for (CloudModel m : models) {
            String name = m.source.weapon() + " at " + m.hob + " m";
            double rMax = 0;
            for (double t = 0; t < m.fireSeconds; t += 0.01) rMax = Math.max(rMax, m.ballRadius(t));
            // first 0.05 s: detonation-products expansion (almost the full radius in a few percent of lifetime), growth rather than a jump
            double prev = m.ballHeight(0.05);
            for (double t = 0.1; t < m.fireSeconds; t += 0.05) {
                double h = m.ballHeight(t);
                assertTrue(Math.abs(h - prev) <= 0.15 * rMax, name + ": fireball center " + prev + " → " + h + " m at " + t + " s");
                prev = h;
            }
            if (m.fuelBall > 0) {
                for (double t = 0.01; t < 0.2 * m.fuelBallSeconds; t += 0.01) {
                    assertTrue(m.ballHeight(t) - m.fuelBallRadius(t) <= 1e-9, name + ": growing fuel fireball left ground at " + t + " s");
                }
                assertEquals(0.75 * m.fuelBall, m.ballHeight(m.fuelBallSeconds - 1e-9), 1e-6, name + ": center at burnout is 0.75·D");
            }
        }
    }

    /** The fireball's image, light and heat travel with the wind that carries its smoke (BLASTSEQ D01: a ball stood above the crater). */
    @Test
    void fireballTravelsWithTheWind() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            CloudModel m = model(w, air(Stability.D, 5, 2, 0.5));
            assertTrue(Math.hypot(m.ballX(m.burnSeconds), m.ballZ(m.burnSeconds)) > 1, w + ": fireball leaves the impact in 5 m/s wind");
        }
    }

    /**
     * Fire stays visible while its emission is at least sky light on its smoke ({@link CloudModel#glowShare(double, double)}):
     * bomb fireball (venting ~1.3 t) is smoke by 3 s during the day (look gate RV2, bomb at 150 m: entirely orange fireball),
     * still fire at night; while burning, fire is visible by day too. The share is smooth and no greater than the temperature-only share.
     */
    @Test
    void fireballFadesIntoSmokeByWhatTheEyeSees() {
        CloudModel m = new CloudModel(new BlastSource(WeaponType.BUNKER, 1340, 0, true, false), CloudModel.Air.STANDARD);
        // sky light: 1 by day, ambient^ADAPT at night (FarView.skyLuminance)
        double day = 1, night = Math.pow(0.17, ua.zentix.incoming.client.far.Sight.ADAPT);
        assertTrue(CloudModel.glowShare(m.ballKelvin(1), day) > 0.95, "while burning, fire is visible by day too");
        assertTrue(CloudModel.glowShare(m.ballKelvin(3), day) < 0.15, "smoke by 3 s during the day: " + CloudModel.glowShare(m.ballKelvin(3), day));
        assertTrue(CloudModel.glowShare(m.ballKelvin(3), night) > 0.9, "fire at 3 s at night");
        // at night, gas at the Draper point is no darker than the temperature-only half share (soot clump over the nighttime fireball, F6)
        assertTrue(CloudModel.glowShare(1000, night) > 0.4 * CloudModel.glowShare(1000), "warm gas still glows at night");
        // fire brighter than smoke light by the contrast threshold is entirely fire: none of its matter renders as smoke (tons of fireball dust)
        assertEquals(1, CloudModel.glowShare(m.ballKelvin(0.5), day), 0, "burning fireball by day is exactly fire");
        assertEquals(0, CloudModel.glowShare(900, day), 0, "warm gas by day is exactly smoke");
        double prev = 1;
        for (double k = 3000; k >= 700; k -= 5) {
            double g = CloudModel.glowShare(k, day);
            assertTrue(g <= CloudModel.glowShare(k) + 1e-12);
            assertTrue(g <= prev + 1e-12 && prev - g < 0.06, "no jumps: " + k);
            if (k > CloudModel.DRAPER_K) assertEquals(BlackBody.luminance(k), CloudModel.glowLuminance(k), 0.002 * BlackBody.luminance(k));
            prev = g;
        }
    }

    /**
     * Crater fuel (Tieszen, Attaway 1996: 25–50 % remains in the crater at steep impact; burns as a thin layer, one fifth
     * of deep-pool burn rate, Mealy et al. 2011): follows area burn rate over crater area, Heskestad flame law; Grad has
     * no fuel and no fire. Shahed burns for minutes (complaint F: the 3.5.0 pool went out after 12 s), missile for more than ten minutes.
     */
    @Test
    void craterFuelBurnsForMinutes() {
        CloudModel drone = model(WeaponType.DRONE, CloudModel.Air.STANDARD), rocket = model(WeaponType.ROCKET, CloudModel.Air.STANDARD),
                missile = model(WeaponType.MISSILE, CloudModel.Air.STANDARD);
        assertEquals(0, rocket.poolSeconds);
        // no crater on water, hence no crater fire
        assertEquals(0, new CloudModel(drone.source, CloudModel.Air.STANDARD, true).poolSeconds);
        double area = Math.PI * drone.poolRadius * drone.poolRadius;
        assertEquals(CloudModel.POOL_SHARE * drone.source.fuelKg() / (ua.zentix.incoming.nuclear.model.FuelPool.THIN_LAYER * ua.zentix.incoming.nuclear.model.FuelPool.Fuel.PETROL.poolBurn * area),
                drone.poolSeconds, 1e-9);
        assertEquals(drone.pool.kg() * ua.zentix.incoming.nuclear.model.FuelPool.Fuel.PETROL.heatJPerKg, drone.poolWatts * drone.poolSeconds, 1e-6 * drone.pool.kg() * 43.4e6);
        assertTrue(drone.poolSeconds > 90 && drone.poolSeconds < 300, "Shahed: fuel burns for " + drone.poolSeconds + " s");
        assertTrue(missile.poolSeconds > 600 && missile.poolSeconds < 1800, "missile: fuel burns for " + missile.poolSeconds + " s");
        assertTrue(drone.pool.flame() > 1 && drone.pool.flame() < 15, "flame " + drone.pool.flame() + " m");
        assertEquals(1, drone.pool.share(60), 1e-12, "after a minute, Shahed still burns at full strength");
        assertEquals(0, drone.pool.share(drone.poolSeconds), 1e-12);
    }

    /**
     * The fireball igniting server blocks ({@link FuelFireball.Sweep}, {@code Craters.ignite}) is the same one players see
     * (BLASTSEQ D18): radius and center height at every burning step exactly match the visual fuel fireball; wind drift
     * is within a meter or 15 % of visual drift (the visual follows cloud thermal motion; server uses wind at fireball-center height).
     */
    @Test
    void serverFireballIsTheBallThePlayerSees() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE}) {
            for (double wind : new double[]{0, 2, 5, 10}) {
                CloudModel.Air air = air(Stability.D, wind * 0.8, wind * 0.6, 0.5);
                CloudModel m = model(w, air);
                FuelFireball.Sweep ball = FuelFireball.Sweep.of(FuelFireball.ballKg(m.source.fuelKg()), m.hob, air.windX(), air.windZ(), air.shear());
                for (int i = 0; i < ball.r().length; i++) {
                    double t = (i + 0.5) * ball.dt();
                    String at = w + ", wind " + wind + " m/s, " + t + " s";
                    assertEquals(m.fuelBallRadius(t), ball.r()[i], 1e-9, at + ": radius");
                    // the first instants show the products' ball, larger than the fuel's
                    if (m.fuelBallRadius(t) >= m.heBallRadius(t)) assertEquals(m.ballHeight(t), ball.y()[i], 1e-9, at + ": center height");
                    double far = Math.hypot(m.ballX(t), m.ballZ(t));
                    assertEquals(0, Math.hypot(ball.x()[i] - m.ballX(t), ball.z()[i] - m.ballZ(t)), Math.max(1, 0.15 * far), at + ": drift");
                }
            }
        }
    }
}
