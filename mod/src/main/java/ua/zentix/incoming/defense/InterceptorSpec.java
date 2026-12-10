package ua.zentix.incoming.defense;

import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.strike.FlightScale;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.util.Air;

/**
 * SAM spec: radar and engagement ranges, missile flight values, and the real article's specifications ({@link
 * Passport}, 9M96). Air defense uses our own game model (Artem, 21.10): ranges, flight, and fuze use game values,
 * not physical, chosen for game scale (hundreds of blocks visible, a slower missile so flight can be seen),
 * rather than real system data. There is no hit probability: the target is shot down if the missile bursts within
 * fuze radius ({@link Interceptor}). Rail count and reload are world rules ({@code air_defense}). The world
 * flight scale ({@link FlightScale}) takes maximum missile speed ({@link #maxSpeed()}) and the boost motor
 * ({@link #boostAccel()}, {@link #boostTicks()}) from game to real values; turn limit and ranges remain game values.
 *
 * @param radarRange radar range, blocks (game value): projectiles beyond it are unseen; low-signature ones are
 * seen closer, per their spec ({@code WeaponSpec.Signature.visibility}); a hill or building between radar and
 * target hides it ({@link Radar})
 * @param engageRange engagement range, blocks (game value): the SAM launches at targets within it
 * @param railTicks first ticks after ignition when nose and path hold the rail angle without turning toward the
 * target (0 for a cold ejection: out of the canister before ignition, the nose tipping over while it coasts up)
 * @param elevation rail angle above the horizon, degrees: the missile leaves upward toward the target (90 is
 * vertical)
 * @param launchSpeed launch rail exit speed, blocks/tick
 * @param gameBoostTicks acceleration ticks at game speed
 * @param gameBoostAccel speed gain per acceleration tick at game speed, blocks/tick²
 * @param gameMaxSpeed maximum speed, blocks/tick (game value, not physical)
 * @param lateralG maximum lateral acceleration, g: how fast the flight path follows the nose ({@link
 * #pathTurnLimit}), and the nose's turn limit at speed ({@link #turnLimit}), so a slow missile turns more sharply
 * @param bodyRate fastest turn of the body, °/tick: the nose's turn limit while slow ({@link #turnLimit}), where
 * one lateral acceleration would allow an almost instant swing
 * @param bodyAccel fastest change of the nose's turn rate under power, °/tick²: the nose eases into a turn and
 * out of it ({@link Interceptor}); while it coasts up from a cold ejection the gas-dynamic jets turn it instead ({@link
 * #tipAccel}, {@link #tipRate})
 * @param fuelTicks flight duration in ticks before self-destruct
 * @param fuse proximity fuze radius, blocks (beyond half the target body length)
 * @param noseLength half the body length, blocks (model and nozzle exit: {@code
 * client.render.InterceptorRenderer})
 * @param passport real article specifications
 */
public record InterceptorSpec(double radarRange, double engageRange, int railTicks, double elevation, double launchSpeed, int gameBoostTicks, double gameBoostAccel, double gameMaxSpeed,
                              double lateralG, double bodyRate, double bodyAccel, int fuelTicks, double fuse, double noseLength, Passport passport) {
    /** Maximum speed on the world flight scale, blocks/tick ({@link #maxSpeed(double)}). */
    public double maxSpeed() {
        return maxSpeed(FlightScale.x());
    }

    /** Maximum speed at scale {@code x}, blocks/tick: game to real ({@link Passport#maxSpeed}). */
    public double maxSpeed(double x) {
        return FlightScale.blend(gameMaxSpeed, passport.maxSpeed() / 20, x);
    }

    /** Speed gain per acceleration tick on the world flight scale, blocks/tick² ({@link #boostAccel(double)}). */
    public double boostAccel() {
        return boostAccel(FlightScale.x());
    }

    /**
     * Speed gain per acceleration tick at scale {@code x}, blocks/tick²: game to the real boost motor's mean
     * acceleration ({@link Passport#boostAccel}). Real speed with the game's 1.5 s acceleration would mean ~70 g
     * along the axis: the missile would leave the canister at 9 blocks/tick and gain speed through its pitch-over,
     * its turn rate (one lateral acceleration, {@link #turnLimit}) falling with speed, and climb ~800 blocks before
     * it could level off, above any low target such as a cruise missile at 40 m.
     */
    public double boostAccel(double x) {
        return FlightScale.blend(gameBoostAccel, passport.boostAccel(), x);
    }

    /** Acceleration ticks on the world flight scale ({@link #boostTicks(double)}). */
    public int boostTicks() {
        return boostTicks(FlightScale.x());
    }

    /** Acceleration ticks at scale {@code x}: game to the real boost motor's burn ({@link Article.SolidMotor#burn}). */
    public int boostTicks(double x) {
        return (int) Math.round(FlightScale.blend(gameBoostTicks, passport.boost().burn() * 20, x));
    }

    /**
     * The missile does not fly above this many blocks over the world's sea level {@code sea}
     * ({@code util/Terrain.sea}): upper altitude boundary ({@link Passport#altitudeMax}).
     */
    public double ceiling(int sea) {
        return sea + passport.altitudeMax();
    }

    /**
     * Interceptor missile specifications use SI units; the marker (est.) identifies an estimate derived by a law
     * from other values, with a range.
     *
     * @param launchMass launch mass, kg
     * @param length length, m
     * @param diameter diameter, m
     * @param maxSpeed maximum speed, m/s
     * @param lateralG maximum maneuver load, g
     * @param rangeMin inner engagement boundary, m
     * @param rangeMax outer boundary, m
     * @param altitudeMin lower altitude boundary, m
     * @param altitudeMax upper boundary, m
     * @param warhead warhead
     * @param fuse proximity fuze activation radius, m
     * @param boost engine (flow and exhaust also used for the client's plume)
     * @param sustain sustain mode after game acceleration until the end of game flight: not physical, see {@link
     * #M96}
     * @param tipJets gas-dynamic side jets near the nose that tip the cold-ejected missile over ({@link TipJets})
     */
    public record Passport(double launchMass, double length, double diameter, double maxSpeed, double lateralG, double rangeMin,
                           double rangeMax, double altitudeMin, double altitudeMax, Article.Charge warhead, double fuse,
                           Article.SolidMotor boost, Article.SolidMotor sustain, TipJets tipJets) {
        /**
         * Pitch moment of inertia about the centre of mass, kg·m²: a uniform slender body, m·L²/12 (est.: the real mass
         * distribution is unpublished).
         */
        public double pitchInertia() {
            return launchMass * length * length / 12;
        }

        /**
         * Angular acceleration one tip-over jet gives the coasting body, °/tick²: torque over inertia, F·l / I (rad/s²), 1 s² =
         * 400 tick². Aerodynamic moments are left out: at the coast's 16–29 m/s (dynamic pressure 0.2–0.5 kPa) the cross-flow on
         * a body tipped well over gives at most ~0.8 kN·m of restoring moment, an order below the jet's ~9.7 kN·m. Not physical: the
         * jet's side force on the whole body (10 m/s² for ~0.2 s, ~2 blocks of drift toward the target before the stop pulse
         * cancels it) is left out; the coasting path stays vertical.
         */
        public double tipAccel() {
            return Math.toDegrees(tipJets.thrust() * tipJets.arm() / pitchInertia()) / 400;
        }
        /**
         * Mean boost acceleration, blocks/tick²: the ideal speed gain over the burn (Tsiolkovsky, Δv = w ln(m₀ /
         * (m₀ − propellant))) divided by the burn time; gravity and climb losses are left to the flight law
         * ({@link InterceptorSpec#speed}). 1 block = 1 m and 20 ticks/s: 1 m/s² = 1/400 blocks/tick².
         */
        public double boostAccel() {
            double dv = boost.exhaust() * Math.log(launchMass / (launchMass - boost.propellant()));
            return dv / boost.burn() / 400;
        }
    }

    /**
     * Gas-dynamic tip-over jets: short side nozzles near the nose fed by a gas generator. A jet pushes the nose sideways, its
     * products blowing out the opposite way as a visible puff; the jet on the side away from the turn starts it, the opposite one
     * stops it. Real data for the 9M96 and 48N6 are unpublished beyond "a gas-dynamic system tends the missile toward the target"
     * while it lifts (GlobalSecurity, "S-300PMU2 Favorit"); every number here is (est.).
     *
     * @param thrust one jet's thrust, N (est.: a small solid gas generator, ~3.7 kg/s of products at {@link #exhaust})
     * @param arm the jets' distance ahead of the centre of mass, m (est.: 0.6 m behind the nose tip of a 5.65 m body with its centre
     * of mass mid-length)
     * @param exhaust products' exhaust speed, m/s (est.: a cool gas-generator propellant, about half a rocket motor's)
     */
    public record TipJets(double thrust, double arm, double exhaust) {
        /** Products blown out per second by one jet, kg/s. */
        public double flow() {
            return thrust / exhaust;
        }

        /** Where the jets sit along a body {@code length} long, as a share of half its length ahead of the centre. */
        public double station(double length) {
            return arm / (length / 2);
        }
    }

    /**
     * 9M96 tip-over jets (est., {@link TipJets}): 4.4 kN at 2.2 m ahead of the centre of mass, 1200 m/s products. On the 420 kg, 5.65 m
     * body (I ≈ 1120 kg·m²) that is ~8.7 rad/s², 1.24°/tick²: a 0.2 s pulse gives ~5°/tick, and 90° between the canister and the
     * motor's start (~1.1 s of coast) takes two pulses, a start and a stop, the body turning freely between them.
     */
    static final TipJets M96_JETS = new TipJets(4400, 2.2, 1200);

    /**
     * 9M96E2 (S-400; the S-350's 9M96E is 333 kg, 4.75 m, 900 m/s, 1–40 km, up to 20 km): 420 kg, length 5.65 m
     * (5.35–5.65 across sources), Ø 0.24 m, up to 1000 m/s, engagement zone 1–120 km in range and 5 m–30 km in
     * altitude; cold vertical launch ejects it by gas to ~30 m, then ignition and gas-dynamic turning (Wikipedia
     * “S-350”, “S-400”, Russian “Redut (surface-to-air missile system)”). Load exceeds 20 g at altitudes up to 30
     * km (“about 20 g in 0.025 s” by gas dynamics, Russian Wikipedia citing paralay.com). Warhead: 24 kg,
     * directional with multipoint initiation; explosive mass is unpublished. (est.) ~10 kg explosive (40% of
     * mass, as in fragmentation SAM warheads), ~10 kg TNT, casing and preformed fragments ~14 kg. Fuze: public
     * claim “about 70% direct hits on the target warhead, the rest within several meters”; (est.) 5 m. Engine:
     * single-mode solid rocket motor (dual mode unconfirmed), burns 10–12 s (legion.wplus.net, low confidence);
     * thrust is unpublished. (est.) 15 kg/s at exhaust velocity 2350 m/s (composite propellant, ~240 s), giving
     * 35 kN, 11 s, 165 kg propellant: Tsiolkovsky gives ~1100 m/s without losses. Open data give no sustain mode
     * for the 9M96: game flight accelerates for 1.5 s then burns in a weak 3 kg/s mode, not physical, pending
     * physical flight (air-defense step).
     */
    static final Passport M96 = new Passport(420, 5.65, 0.24, 1000, 20, 1000, 120_000, 5, 30_000,
            new Article.Charge(10, 10, 14, 0.24, 0, 0, true), 5, new Article.SolidMotor(15 * 2350, 2350, 11, 0), new Article.SolidMotor(3 * 2350, 2350, (300 - 30) / 20.0, 0), M96_JETS);

    /**
     * 9M96 SAM missile ({@link #M96}). Game model, not physical (slower than the real one so flight is visible):
     * vertical canister launch as on the S-350 and S-400's 9M96: cold ejection by gas to {@value #EJECT_HEIGHT} m, the motor lit there
     * ({@link #ejectTicks}), then up to 14 blocks/tick (280 m/s) in one and a half
     * seconds of acceleration at game flight scale (real scale: the 9M96's 1000 m/s and 11 s burn) (~12.5 in vertical climb, the rest gained in sustain mode), 15 s flight, ~4 km;
     * speed follows the same powered-flight law as projectiles ({@link #speed}: vertical climb reduces
     * acceleration through altitude/speed exchange). Lateral acceleration 40 g is not physical: open sources give
     * “over 20 g” for 9M96 at altitudes up to 30–35 km (FAS, “S-400 SA-20 Triumf”,
     * https://nuke.fas.org/guide/russia/airdef/s-400.htm); denser air near the ground allows sharper maneuvers.
     * This number is a game limit: at 30 g the missile cannot catch a Shahed already above the SAM at launch and
     * diving at a target behind it ({@code InterceptorFlightTest.catchesDivingTargetOverhead}). The cold ejection replaces the rail
     * (rail ticks 0). Launch exit as in cold-launch footage and its description (“while lifting to such a height a missile is
     * tended toward the target by a gas-dynamic system”, GlobalSecurity, “S-300PMU2 Favorit”,
     * https://www.globalsecurity.org/military/world/russia/s-300pmu2.htm): the missile rises along the canister axis; clear of the
     * canister, the gas-dynamic thrusters tip its nose toward the meeting point (seen from where the motor lights) while it coasts up, the flight path still vertical.
     * The tip-over is the gas-dynamic jets' impulse ({@link #M96_JETS}): a start pulse and a stop pulse, timed as it clears the canister so
     * that the nose arrives as the motor lights (presentation: the footage shows the nose arriving with the motor start; 90° toward a
     * target low on the horizon: two ~0.2 s pulses at 1.24°/tick², a free turn at ~5°/tick between them).
     * From ignition the path follows the nose under the
     * lateral acceleration (at 0.8 blocks/tick it swings onto the nose within a tick or two, a block across), so the trail starts on
     * the course. Under power the nose turns at up to 18°/tick with 4°/tick² (not physical: the real 9M96 builds “about 20 g in
     * 0.025 s” by gas dynamics, ~700°/s at ignition speed; these are the smoothest numbers that still catch a Shahed passing or diving
     * overhead, {@code InterceptorFlightTest}, {@code SamPopUpProbeTest}); above 3 blocks/tick the 40 g lateral acceleration is
     * the tighter limit, at full speed 4°/tick (radius ~200 blocks). Fuze radius is 6 blocks (game value): it passes a Shahed at 2
     * blocks/tick within one tick with margin. Radar range is 3000 blocks, engagement range 1500 (game values,
     * not physical: a real system reaches tens and hundreds of kilometers, beyond game visibility; former world
     * settings {@code radar_range} and {@code engage_range} used these defaults): a Shahed takes over 30 s to
     * reach the SAM from the engagement boundary, an oncoming missile takes 5–6 s.
     */
    public static final InterceptorSpec SAM = new InterceptorSpec(3000, 1500, 0, 90, 0.8, 30, 0.45, 14, 40, 18, 4, 300, 6, 2.0, M96);

    /**
     * Speed after flight tick {@code age} under the powered-flight law ({@link WeaponSpec.Handling#speed}: engine
     * pulls toward maximum speed, climbing reduces speed, descending adds it); {@code climbSine} is the sine of
     * the flight-path angle. Engine is a game model, not physical: during boost the gain is {@link #boostAccel()}
     * per tick, during sustain it is reduced by the sustain/boost thrust ratio from the spec; reaches maximum
     * speed in a tick (relax 1) if the gain allows it. Before the first tick, use launch rail exit speed.
     */
    public double speed(double speed, int age, double climbSine) {
        double boost = boostAccel();
        double accel = age <= boostTicks() ? boost : boost * passport.sustain().thrust() / passport.boost().thrust();
        return WeaponSpec.Handling.speed(speed, maxSpeed(), climbSine, accel, 1);
    }

    /** Cold ejection height, m (9M96 spec text above: "ejects it by gas to ~30 m, then ignition"). */
    public static final double EJECT_HEIGHT = 30;

    /**
     * Ejection speed out of the canister, blocks/tick: unpowered, it rises {@value #EJECT_HEIGHT} m under gravity and lights moving at the
     * launch rail exit speed ({@link #launchSpeed}), so the powered flight goes on from there as before: v₀ = √(v₁² + 2gh) (est.: the gas
     * generator's impulse is unpublished; 29 m/s for 16 m/s at 30 m).
     */
    public double ejectSpeed() {
        return Math.sqrt(launchSpeed * launchSpeed + 2 * Ballistics.GRAVITY * EJECT_HEIGHT);
    }

    /** Ticks from ejection to ignition: (v₀ − v₁)/g, about 27 (1.3 s). */
    public int ejectTicks() {
        return (int) Math.round((ejectSpeed() - launchSpeed) / Ballistics.GRAVITY);
    }

    /** Ticks since ignition at flight age {@code age} (negative while still rising unpowered after the cold ejection). */
    public int litAge(int age) {
        return age - ejectTicks();
    }

    /**
     * Nose turn limit per tick at {@code speed}, °: the body's own rate ({@link #bodyRate}) while slow, else one
     * lateral acceleration ({@link #pathTurnLimit}), so it turns more sharply during boost than at maximum speed.
     * With one angular speed at every speed, a missile leaving the rail toward a target directly overhead would only
     * turn behind it and follow a diving Shahed to the ground.
     */
    public double turnLimit(double speed) {
        return Math.min(bodyRate, pathTurnLimit(speed));
    }

    /**
     * Turn limit of the flight path per tick at {@code speed}, °: the missile has one lateral acceleration (a = v·ω,
     * ω = a / v); under power the path follows the nose within it.
     */
    public double pathTurnLimit(double speed) {
        return Math.toDegrees(lateralG * Ballistics.GRAVITY / Math.max(speed, launchSpeed));
    }

    /** Angular acceleration of a tip-over jet pulse, °/tick² ({@link Passport#tipAccel}): the coasting nose turns only under it. */
    public double tipAccel() {
        return passport.tipAccel();
    }

    /**
     * Turn rate the tip-over jets give the coasting nose to turn {@code angle}° in {@code ticks} ticks from rest to rest, °/tick: a
     * start pulse of τ ticks at full thrust ({@link #tipAccel} α), a free turn at α·τ, and an equal stop pulse, so θ = α·τ·(T − τ),
     * τ = (T − √(T² − 4θ/α)) / 2. A turn the jets cannot finish in time (4θ/α > T²) gets back-to-back pulses, α·T/2, and the motor's
     * control finishes it.
     */
    public double tipRate(double angle, double ticks) {
        double a = tipAccel(), room = ticks * ticks - 4 * angle / a;
        double tau = room <= 0 ? ticks / 2 : (ticks - Math.sqrt(room)) / 2;
        return a * Math.max(tau, 0);
    }

    /**
     * Travel from the rail point (the canister's middle, {@code SamBlockEntity.railPoint}) before the nose may turn,
     * blocks: until the tail leaves the canister mouth.
     */
    public double clearance() {
        return SamBlockEntity.CANISTER_LENGTH / 2 + noseLength;
    }
}
