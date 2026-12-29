package ua.zentix.incoming.strike;

import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.LauncherRack;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.guidance.BombDrop;
import ua.zentix.incoming.guidance.FlightController;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.StandardAtmosphere;

import java.util.SplittableRandom;
import java.util.function.Supplier;

/**
 * Weapon spec: everything distinguishing weapon types in one description per type ({@link WeaponType#spec()}).
 * Launch, explosion, siren, hearing, launcher, projectiles read values here rather than keeping copies and
 * weapon-type {@code switch} statements. Client portion (sound layers, models) is {@code
 * client.ClientWeaponSpec}; server loads no client classes.
 * <p>
 * Guidance laws ({@code guidance/}) and entity flight phases live elsewhere: spec supplies speeds, turn limits,
 * heights; they decide how to fly.
 *
 * @param siren target warning type
 * @param sirenSeconds seconds before impact when target “sees” projectile and warning starts (ICBM uses its own
 * countdown)
 * @param salvo launch gaps and designator defaults on weapon selection
 * @param warhead nuclear warhead: always, optional, never
 * @param launch launch method ({@link StrikeService#launch})
 * @param route target path: flight time, final straight leg, launcher standoff
 * @param tracking whether follows a moving target sighted by player ({@code target.Target.Sighted})
 * @param rack launcher rack near shooter; null means no player-side launcher start
 * @param blast ground explosion kind: client visuals and debris ({@code Warheads})
 * @param penetrates strikes at point depth (bomb seeks cave beneath target), rather than surface
 * @param confirmPitch designator click pitch on accepted launch
 * @param airframe weapon flight entity (B-2 bomber itself)
 * @param payload second flight entity: carrier-released bomb; null if absent
 * @param munition item launch deducts from shooter inventory ({@link Munitions})
 * @param ascent thrust/mass rocket-stage boost (ICBM); null if absent
 * @param decoys flares dropped near the target against interceptors; null if absent
 */
public record WeaponSpec(WeaponType.SirenKind siren, int sirenSeconds, Salvo salvo, Warhead warhead,
                         Launch launch, Route route, Tracking tracking, @Nullable LauncherRack rack,
                         Blast blast, boolean penetrates, float confirmPitch, Airframe airframe, @Nullable Airframe payload,
                         Munition munition, @Nullable Ascent ascent, @Nullable Decoys decoys) {
    /** Weapon without decoys. */
    public WeaponSpec(WeaponType.SirenKind siren, int sirenSeconds, Salvo salvo, Warhead warhead, Launch launch, Route route, Tracking tracking,
                      @Nullable LauncherRack rack, Blast blast, boolean penetrates, float confirmPitch, Airframe airframe, @Nullable Airframe payload,
                      Munition munition, @Nullable Ascent ascent) {
        this(siren, sirenSeconds, salvo, warhead, launch, route, tracking, rack, blast, penetrates, confirmPitch, airframe, payload, munition, ascent, null);
    }

    /** How weapon launches. */
    public enum Launch {
        /** Shahed/cruise missile: nearby launcher with detour route, otherwise distant approach. */
        GUIDED,
        /** MLRS rocket from rack tube, ballistic. */
        ROCKET,
        /** Catapult loitering munition: straight to target, orbit above it. */
        LOITER,
        /** B-2 approaches from afar and drops bomb. */
        BOMBER,
        /** ICBM: scheduled nuclear strike ({@code NuclearStrikes}). */
        ICBM
    }

    /**
     * How weapon strikes a moving entity/craft selected while visible ({@code target.Target.Sighted}).
     * Unrestricted orders (console, command block, game master, operator command) unaffected: projectile follows
     * target there.
     */
    public enum Tracking {
        /**
         * Follows target while operator holds it in this projectile camera frame ({@link CameraLink}); otherwise
         * flies to last-seen position. One operator camera means one guided projectile.
         */
        CAMERA,
        /** Strikes target's order-time position without following. */
        POINT
    }

    /**
     * Salvo.
     *
     * @param gapMin launch gap ticks, from
     * @param gapMax to
     * @param count designator salvo count on weapon selection instead of single shot (1 keeps current)
     * @param spread minimum spread, blocks
     * @param lanes salvo route lanes ({@link Lanes}); {@link Lanes#NONE} means weapon has no route
     */
    public record Salvo(int gapMin, int gapMax, int count, int spread, Lanes lanes) {
        static Salvo gaps(int gapMin, int gapMax) {
            return new Salvo(gapMin, gapMax, 1, 0, Lanes.NONE);
        }

        /** This salvo with route lanes. */
        Salvo inLanes(double halfWidth, double exit, double converge) {
            return new Salvo(gapMin, gapMax, count, spread, new Lanes(halfWidth, exit, converge));
        }
    }

    /**
     * Salvo route lanes (game model, not physical): one salvo flies as a wave rather than a thread on one path;
     * each has a lateral lane beside launch-generated/operator route ({@code guidance.Route#inLane}). Enter over
     * {@code exit} path blocks from route start; converge toward own aim point over final {@code converge}
     * blocks. Width is comparable to neighboring projectile spacing (salvo gap × cruise speed), making a wave in
     * sky rather than a chain; projectiles enter SAM area from different sides and over different terrain folds.
     * Lane entry spans several turn radii; convergence spans spec final straight leg, preserving target approach
     * and accuracy ({@link Route#miss}). Lengths grow with cruise ({@link Airframe#stretch}), like projectile
     * spacing.
     *
     * @param halfWidth maximum lane offset on either side of path, blocks
     * @param exit path blocks from route start to enter lane
     * @param converge path blocks before target over which lanes converge
     */
    public record Lanes(double halfWidth, double exit, double converge) {
        public static final Lanes NONE = new Lanes(0, 0, 0);

        /** Same lanes with lengths × {@code k}. */
        public Lanes scaled(double k) {
            return k == 1 ? this : new Lanes(halfWidth * k, exit * k, converge * k);
        }

        /**
         * Lateral shift of projectile {@code round} (0-based launch order) of {@code total} salvo rounds, blocks
         * (sign gives side, like {@code side} in {@code guidance.Route#plan}): across path, {@code total} equal
         * lanes of width 2·{@code halfWidth}/{@code total}, one each, in salvo-seed-shuffled order (otherwise
         * first projectiles would come from one edge, turning wave into diagonal chain). Within lane, seeded
         * position in middle half, so neighbors stay at least half a lane apart. Same seed, same lanes.
         * One-projectile salvo follows path itself.
         */
        public double offset(long seed, int round, int total) {
            if (total <= 1 || halfWidth <= 0 || round < 0 || round >= total) return 0;
            int[] order = new int[total];
            for (int i = 0; i < total; i++) order[i] = i;
            SplittableRandom shuffle = new SplittableRandom(seed);
            for (int i = total - 1; i > 0; i--) {
                int j = shuffle.nextInt(i + 1);
                int t = order[i];
                order[i] = order[j];
                order[j] = t;
            }
            double u = new SplittableRandom(seed ^ (round + 1) * 0x9E3779B97F4A7C15L).nextDouble();
            return halfWidth * (2 * (order[round] + 0.25 + 0.5 * u) / total - 1);
        }
    }

    /**
     * Nuclear warhead.
     *
     * @param always always nuclear (ICBM munition already nuclear)
     * @param optional may replace conventional warhead ({@code Loadout.Nuke#onCarrier}: missile, B-2 bomb);
     * launch also deducts nuclear warhead ({@link Munitions#warhead()}, shared item for all carriers)
     * @param chooseBurst air/surface burst choice (bomb detonates underground, no choice)
     */
    public record Warhead(boolean always, boolean optional, boolean chooseBurst) {
        static final Warhead CONVENTIONAL = new Warhead(false, false, false);
    }

    /**
     * Munition deducted from shooter inventory ({@link Munitions}), one item per projectile or pack.
     *
     * @param item item supplier: spec does not touch registry until queried
     * @param rounds projectiles per item; above one means a pack opened/spent round by round
     */
    public record Munition(Supplier<? extends Item> item, int rounds) {
        static Munition single(Supplier<? extends Item> item) {
            return new Munition(item, 1);
        }
    }

    /**
     * Decoy flares (game rule, not physical: neither seekers nor flares are modelled). While the weapon is between {@code from} and
     * {@code to} blocks of its target it drops a pair of flares every {@code gap} ticks, and an interceptor that comes within
     * {@code lure} blocks of it then goes for a flare instead; each weapon fools this way {@code fooled} interceptors, the next
     * one is not fooled. No die roll, as everywhere in air defense ({@code defense.Interceptor}).
     *
     * @param from horizontal distance to the target where dropping starts, blocks
     * @param to where it ends, blocks
     * @param gap ticks between pairs
     * @param lure distance within which a flare draws an interceptor away, blocks
     * @param fooled interceptors one weapon fools
     */
    public record Decoys(double from, double to, int gap, double lure, int fooled) {
        /** Flares are dropped at {@code horizontal} blocks from the target. */
        public boolean dropping(double horizontal) {
            return horizontal <= from && horizontal >= to;
        }
    }

    /** Warhead ground explosion: client visuals ({@code S2C.Blast}) and effects beyond main detonation. */
    public enum Blast {
        /** Shahed explosion: main detonation and fireball. */
        DRONE,
        /** Cruise missile explosion: own client visuals and debris. */
        MISSILE,
        /** MLRS rocket explosion. */
        ROCKET,
        /** No warhead ground explosion: bomb underground ({@code BunkerBlast}), ICBM nuclear detonation. */
        NONE
    }

    /**
     * Path to target.
     *
     * Speed-derived lengths (leg, standoff) are game values at flight scale 0; scaled values via spec ({@link
     * WeaponSpec#finalLeg}, {@link WeaponSpec#standoff}); waypoint leads follow from the airframe ({@code guidance.Route#update}).
     *
     * @param flightSeconds launch-to-target seconds (world setting): route length = speed × time; null means
     * flight time follows range
     * @param gameFinalLeg final straight leg, blocks (B-2 release range at game altitude: release angle to point,
     * {@code entity.BomberEntity#releaseLine})
     * @param gameStandoff without nearby shooter, launcher stands this far from target along approach direction
     * @param error guidance error: per-axis miss standard deviation, blocks; each launch aims at randomly shifted
     * target (satellite navigation, altitude release); 0 exact
     * @param reach operator route reach ({@link Waypoints}): path from operator through points to target no
     * longer than this, blocks; 0 means no operator waypoints
     */
    public record Route(@Nullable Supplier<ModConfigSpec.IntValue> flightSeconds, double gameFinalLeg, double gameStandoff,
                        double error, double reach) {
        /** Configured flight time, seconds. */
        public int seconds() {
            return flightSeconds == null ? 0 : flightSeconds.get().get();
        }

        /** Flies operator waypoints ({@link Waypoints}). */
        public boolean waypoints() {
            return reach > 0;
        }

        /** This launch's miss ({@link #error}): horizontal offset. */
        public Vec3 miss(RandomSource random) {
            return error > 0 ? new Vec3(random.nextGaussian() * error, 0, random.nextGaussian() * error) : Vec3.ZERO;
        }
    }

    /**
     * Launcher start: burn on rail, booster duration, acceleration, and nose pitch by boost end.
     *
     * @param ignitionTicks booster burns while projectile stationary
     * @param boostTicks booster burn after launch rail exit
     * @param boostAccel speed gain per tick, blocks/tick²
     * @param railTicks first boost ticks holding rail angle
     * @param boostEndPitch pitch at boost end (°, < 0 nose up)
     */
    public record LaunchProfile(int ignitionTicks, int boostTicks, double boostAccel, int railTicks, float boostEndPitch) {
        /**
         * Boost tick {@code tick} (1 through {@code boostTicks}): thrust rises gradually, first ticks barely
         * slide off rail; after launch rail exit, nose moves toward boost-end pitch (a booster's pitch program, slewed
         * at up to 1.2°/tick: {@code FlightController#slewPitch}; the airframe law takes over at the same turn). Same law for flying
         * projectile and sector check ({@code LaunchSite.clearAhead}).
         *
         * @return speed after tick
         */
        public double boost(FlightController flight, double speed, int tick) {
            if (tick > railTicks) flight.slewToPitch(boostEndPitch, 0.06, speed, 1.2, 0.12);
            return speed + boostAccel * Math.min(1, (tick + 1) / 6.0);
        }
    }

    /**
     * Vertical-launch solid stage boost: constant thrust, mass declines with propellant burn, so acceleration
     * rises: a(t) = T / (m₀ − ṁ·t) − g, ṁ = propellant / burn time. Ignores air drag and altitude thrust
     * increase; subtracts full g as for vertical ascent: the path stays within 25° of vertical to burnout, error under
     * 4% of acceleration. No public pitch program: strictly axial until {@code pitchOverTick} (tail clears silo),
     * a kick toward the target heading to {@code climbPitch}, then a gravity turn ({@link #pathAngles}).
     *
     * @param thrust thrust, N
     * @param launchMass rocket launch mass, kg
     * @param propellant stage propellant, kg
     * @param burnSeconds stage burn time, s
     * @param pitchOverTick tick when nose starts tilting toward target heading
     * @param climbPitch ascent angle above horizon after the kick, °
     */
    public record Ascent(double thrust, double launchMass, double propellant, double burnSeconds, int pitchOverTick, float climbPitch) {
        /** Gravitational acceleration, m/s². */
        static final double G = 9.81;

        /** Propellant flow, kg/s. */
        public double flow() {
            return propellant / burnSeconds;
        }

        /** Exhaust velocity T / ṁ, m/s. */
        public double exhaust() {
            return thrust / flow();
        }

        /** Net axial acceleration {@code seconds} s after launch, m/s² (after burnout, use end value). */
        public double accel(double seconds) {
            double t = Math.min(Math.max(seconds, 0), burnSeconds);
            return thrust / (launchMass - propellant / burnSeconds * t) - G;
        }

        /**
         * Speed after boost tick {@code tick} (1 is first after launch), blocks/tick: gain from tick-start
         * acceleration, m/s² × 0.05² (block = meter, tick = 0.05 s).
         */
        public double step(double speed, int tick) {
            return speed + accel((tick - 1) / 20.0) / 400;
        }

        /** Burn time, ticks. */
        public int burnTicks() {
            return (int) Math.round(burnSeconds * 20);
        }

        /**
         * Real flight path angle above the horizon at each tick 0…{@link #burnTicks}, °: 90 until {@code pitchOverTick},
         * {@code climbPitch} after the kick, then a zero-lift gravity turn: gravity bends the path by dγ/dt = −g·cos γ / v
         * at the real speed ({@link #step}, uncapped). Minuteman III first stage: 85° → ~65° at burnout.
         */
        public float[] pathAngles() {
            float[] out = new float[burnTicks() + 1];
            double v = 0, gamma = Math.toRadians(climbPitch);
            for (int tick = 0; tick < out.length; tick++) {
                if (tick > 0) v = step(v, tick);
                if (tick <= pitchOverTick) {
                    out[tick] = 90;
                    continue;
                }
                gamma -= G * Math.cos(gamma) / Math.max(v * 20, 1) / 20;
                out[tick] = (float) Math.toDegrees(gamma);
            }
            return out;
        }
    }

    /**
     * Airframe: values distinguishing projectile entities.
     *
     * Speeds, heights, turns, acceleration here are game values, not physical: flight is our own game model
     * (Artem, 21.10), slower/lower than real so approach is visible over hundreds of game blocks; real values in
     * article {@link Article#real}. World flight scale ({@link FlightScale}, Artem, 22.10) takes speeds/heights
     * toward real ({@link #cruiseSpeed()}, {@link #diveSpeed()}, {@link #cruiseHeight()}, drag {@link #drag()});
     * speed-derived lengths (range, approach strip, attack geometry) grow with cruise ({@link #stretch});
     * turns/climb remain game-based. Terrain lookahead ({@link #reliefLookahead}) does not grow: climb angle same
     * at any speed, so path to clear a hill is unchanged.
     *
     * @param entity entity type supplier: spec touches registry only when queried
     * @param gameCruise cruise speed, blocks/tick (game, not physical), for approach time
     * @param gameDive maximum speed (cruise if no dive), blocks/tick (game, not physical): neither dive nor
     * altitude/speed exchange ({@link #airspeed}) exceeds it
     * @param handling powered-projectile turns, climb, acceleration ({@link Handling}); null if no
     * engine/controls
     * @param gameHeight cruise height, blocks (game, not physical): above launch/target for Shahed, target orbit
     * for Lancet, terrain-hugging for missile, release point for B-2
     * @param clearance minimum terrain clearance on materialization
     * @param reliefSeconds terrain sensor reach, seconds of flight at cruise ({@link #reliefLookahead}; {@code
     * guidance.Autopilot.reliefAhead}: climb slope for Shahed/missile, straight heading without slope for Lancet); 0 none
     * @param noseLength half body length, center to nose, blocks
     * @param health damage before shot down; 0 invulnerable
     * @param gameRange range, blocks, if not assigned by flight plan ({@code guidance.Mission})
     * @param reachPad proximity fuze range margin beyond per-tick step, blocks
     * @param launchProfile launcher start; null if none (or own launch like MLRS)
     * @param gameVisibleLeg final blocks flown in-world when player at target ({@link FlightTickets#approach}); 0
     * target area only
     * @param impactAngle the attack's arrival angle below the horizon, degrees: the dive is committed at the top of a
     * climb, where an arc at the dive load turns the path onto the line through the target at this angle ({@link
     * #attack}, {@code guidance.MissileAutopilot}); 0 means no pop-up attack
     * @param noise noise sources: engines, body, launch ({@link Noise}); audible range via {@link Hearing}
     * @param radar how SAM sees/engages it ({@code defense.Radar})
     * @param article real article specifications: mass, dimensions, engines, real speeds, impact conditions,
     * warhead
     * @param ballistic unpowered flight: gravity, drag, wind ({@link Ballistic}); null means powered
     */
    public record Airframe(Supplier<EntityType<? extends StrikeProjectile>> entity, double gameCruise, double gameDive,
                           @Nullable Handling handling, double gameHeight, double clearance, double reliefSeconds, double noseLength,
                           float health, double gameRange, double reachPad, @Nullable LaunchProfile launchProfile, double gameVisibleLeg,
                           double impactAngle, Noise noise, Signature radar, Article article, @Nullable Ballistic ballistic) {
        /**
         * Launch-booster thrust over time ({@link ThrustCurve}: flame, light, launch cloud, sound); null if no
         * jettisoned-booster launcher start.
         */
        @Nullable
        public ThrustCurve thrust() {
            return launchProfile == null || article.booster() == null ? null : ThrustCurve.of(launchProfile, article.booster());
        }

        /** Cruise speed on world flight scale, blocks/tick ({@link #cruiseSpeed(double)}). */
        public double cruiseSpeed() {
            return cruiseSpeed(FlightScale.x());
        }

        /** Cruise speed at {@code x}, blocks/tick: game to real ({@link Article.Envelope#cruise}). */
        public double cruiseSpeed(double x) {
            return FlightScale.blend(gameCruise, article.real().cruise() / 20, x);
        }

        /** Maximum speed on world flight scale, blocks/tick ({@link #diveSpeed(double)}). */
        public double diveSpeed() {
            return diveSpeed(FlightScale.x());
        }

        /** Maximum speed at {@code x}, blocks/tick: game to real dive ({@link Article.Envelope#dive}). */
        public double diveSpeed(double x) {
            return FlightScale.blend(gameDive, article.real().dive() / 20, x);
        }

        /** Cruise height on world flight scale, blocks ({@link #cruiseHeight(double)}). */
        public double cruiseHeight() {
            return cruiseHeight(FlightScale.x());
        }

        /**
         * Cruise height at {@code x}, blocks: game to real ({@link Article.Envelope#altitude}: Shahed 2 km,
         * missile 40 m, Lancet 700 m, B-2 release 12 km); absent means game height.
         */
        public double cruiseHeight(double x) {
            return FlightScale.blend(gameHeight, article.real().altitude(), x);
        }

        /** Loiter circle on world flight scale ({@link #orbitRadius(double, double, double)}). */
        public double orbitRadius(double targetSpeed, double spread) {
            return orbitRadius(FlightScale.x(), targetSpeed, spread);
        }

        /**
         * Loiter circle radius at {@code x} about a target moving at {@code targetSpeed} blocks/tick, blocks, for a
         * munition at salvo share {@code spread} (1 to 1 + {@link Loiter#orbitSpread}). A loitering munition circles at
         * a comfortable load, (v + u)²/(g·n_l) at {@link Loiter#loiterLoad}, within two limits: the circle stays in the
         * target area's ticking chunks ({@link FlightTickets#tickingReach} less the orbit's {@code Orbit.TOLERANCE}),
         * and the target stays at least {@link Loiter#divePitch} below the circle at loiter height, so the dive starts
         * steep. The salvo's circles spread inward from there; never tighter than the airframe holds about that target
         * ({@link Handling#orbitHold}), which wins over both limits around a fast target.
         */
        public double orbitRadius(double x, double targetSpeed, double spread) {
            Loiter l = handling.loiter();
            double v = cruiseSpeed(x), w = v + targetSpeed;
            double comfort = w * w / (Ballistics.GRAVITY * l.loiterLoad());
            double area = FlightTickets.tickingReach(FlightTickets.LOITER_DISTANCE) - ua.zentix.incoming.guidance.Orbit.TOLERANCE;
            double steep = cruiseHeight(x) / Math.tan(Math.toRadians(l.divePitch()));
            return Math.max(handling.orbitHold(v, targetSpeed), Math.min(comfort, Math.min(area, steep)) / spread);
        }

        /**
         * Cruise speed at {@code x} divided by game cruise: speed-derived lengths with game turns/time (turn
         * radius v/ω, distance over time) grow equally. At 0 exactly 1.
         */
        public double stretch(double x) {
            return x == 0 ? 1 : cruiseSpeed(x) / gameCruise;
        }

        /** Range on world flight scale, blocks: same ticks at cruise. */
        public double range() {
            return gameRange * stretch(FlightScale.x());
        }

        /** In-world approach strip on world flight scale, blocks ({@link #visibleLeg(double)}). */
        public double visibleLeg() {
            return visibleLeg(FlightScale.x());
        }

        /**
         * In-world approach strip at {@code x}, blocks: same approach ticks. It holds the missile's dive (pushover and
         * the dive arc); the pull-up starts further out, beyond any view, and is flown off-world by the same autopilot.
         */
        public double visibleLeg(double x) {
            return gameVisibleLeg * stretch(x);
        }

        /** Attack geometry on world flight scale ({@link #attack(double)}). */
        public Attack attack() {
            return attack(FlightScale.x());
        }

        /**
         * Attack geometry at {@code x}, from the airframe at that scale's speeds ({@link Attack}): the turn circle
         * cancels an attack only beyond the dive envelope's own turn radius at cruise speed, which the dive still swings
         * onto; a pop-up ({@link #impactAngle}) starts where a pull-up
         * to the climb angle and the dive from it reach the target ({@link #popUpRange}).
         */
        public Attack attack(double x) {
            if (handling == null) return Attack.NONE;
            double v = cruiseSpeed(x);
            Envelope dive = handling.dive();
            boolean popUp = impactAngle > 0;
            return new Attack(dive.radius(v), popUp ? popUpRange(x) : 0, v * dive.delay(dive.accel()), dive.radius(popUp ? diveSpeed(x) : v), v);
        }

        /**
         * Horizontal distance from the target where the pop-up starts at {@code x}, blocks: the pull-up arc to the climb
         * angle γ at the sustained load (R·sin γ, rising R·(1 − cos γ)) after the response delay, then the climb to the
         * dive's commit point. From there an arc at the dive load and dive speed (radius R_d) turns the path from γ up to
         * the arrival angle ι down, R_d·(sin ι + sin γ) forward and R_d·(cos γ − cos ι) down, onto the line through the
         * target at ι; the line keeps the last {@code FlightController#NAVIGATION} response lags of travel, where
         * proportional navigation finishes the dive.
         */
        public double popUpRange(double x) {
            double v = cruiseSpeed(x), vd = diveSpeed(x);
            Envelope cruise = handling.cruise(), dive = handling.dive();
            double gamma = Math.toRadians(handling.climbAngle()), iota = Math.toRadians(impactAngle);
            double r = cruise.radius(v), rd = dive.radius(vd);
            double line = ua.zentix.incoming.guidance.FlightController.NAVIGATION * vd * dive.lag();
            double commitX = line * Math.cos(iota) + rd * (Math.sin(iota) + Math.sin(gamma));
            double commitH = line * Math.sin(iota) + rd * (Math.cos(gamma) - Math.cos(iota));
            double climb = Math.max(0, commitH - cruiseHeight(x) - r * (1 - Math.cos(gamma))) / Math.tan(gamma);
            double delay = v * (cruise.delay(cruise.accel()) + cruise.lag() * ua.zentix.incoming.guidance.FlightController.PATH);
            return delay + r * Math.sin(gamma) + climb + commitX;
        }

        /**
         * Its time to impact is its autopilot flown ahead ({@code guidance.MissileForecast}), not the route's straight legs at cruise: a
         * pop-up attacker, or a turn circle of the size of a route leg (Shahed-238), where one more loop doubles the flight.
         */
        public boolean flownAhead() {
            return impactAngle > 0 || handling != null && handling.loiter() == null && handling.bombing() == null && handling.radius(gameCruise) > LEG;
        }

        /** Turn radius from which straight legs misjudge a flight, blocks: a route's final leg begins at 300 (Shahed-136). */
        private static final double LEG = 300;

        /** Terrain sensor reach on world flight scale, blocks: {@link #reliefSeconds} at cruise. */
        public double reliefLookahead() {
            return reliefSeconds * 20 * cruiseSpeed();
        }

        /**
         * Unpowered drag on world flight scale ({@link #drag(double)}); null means powered.
         */
        @Nullable
        public Ballistics.Drag drag() {
            return drag(FlightScale.x());
        }

        /**
         * Drag at {@code x}: coefficient blends game ({@link Ballistic#drag}) to real article ρ₀·C<sub>d</sub>A /
         * 2m (dry mass: Grad after burnout, bomb); f(M) curve in same proportion. Without Mach drag, scale-1 game
         * trajectory would not become real: Grad too far, bomb faster than spec. null means powered.
         */
        @Nullable
        public Ballistics.Drag drag(double x) {
            if (ballistic == null) return null;
            double real = StandardAtmosphere.density(0) * article.cda() / (2 * article.dryMass());
            return new Ballistics.Drag(FlightScale.blend(ballistic.drag(), real, x), x);
        }

        /** Sustained turn radius at {@code speed} blocks/tick ({@link Handling#radius}); 0 unguided. */
        public double turnRadius(double speed) {
            return handling == null ? 0 : handling.radius(speed);
        }

        /**
         * Post-tick speed ({@link Handling#speed}): engine pulls toward {@code target}, altitude exchanged for
         * speed; capped at {@link #diveSpeed}.
         *
         * @param climbSine sine of flight-path angle to horizon this tick (> 0 up)
         */
        public double airspeed(double speed, double target, double climbSine) {
            return Math.min(diveSpeed(), handling.speed(speed, target, climbSine));
        }
    }

    /**
     * One flight phase's airframe limits in per-tick units, derived from {@link Handling} ({@code
     * guidance.FlightController}, {@code docs/design/flight-control.md}).
     *
     * @param accel manoeuvre acceleration limit, blocks/tick² (load factor × g): turn rate a/v, radius v²/a
     * @param roll roll rate limit, °/tick: how fast the bank (and so the horizontal turn) builds and eases
     * @param lag airframe response time constant, ticks: commanded acceleration and bank are reached as a
     * first-order lag
     * @param steering how the airframe turns sideways ({@link Steering})
     * @param rollOnset how fast the roll itself takes up and loses its rate, °/tick² ({@link Handling#rollOnset}); infinite: at once
     */
    public record Envelope(double accel, double roll, double lag, double jerk, Steering steering, double floor, double rollOnset) {
        /**
         * Roll of the next tick, °/tick, from the present one {@code rolling} toward a bank {@code left}° away: within the roll rate,
         * changing by at most {@link #rollOnset} and no faster than it can still be stopped at that rate, so the bank grows from nothing
         * and settles without passing its mark (r + (r − α) + … = r²/2α + r/2 ≤ what is left).
         */
        public double rollToward(double rolling, double left) {
            double want = Mth.clamp(left, -roll, roll);
            if (Double.isInfinite(rollOnset)) return want;
            double stop = rollOnset * (Math.sqrt(0.25 + 2 * Math.abs(left) / rollOnset) - 0.5);
            return rolling + Mth.clamp(Mth.clamp(want, -stop, stop) - rolling, -rollOnset, rollOnset);
        }

        /** Mean delay of the turn behind its command, ticks: the response and the roll's own spin-up; the heading loop runs slower than it. */
        public double turnLag() {
            return lag + roll / (2 * rollOnset);
        }

        /**
         * Acceleration after one tick of response from {@code current} toward {@code command}, blocks/tick²: the
         * first-order lag ({@link #follow}), changing by at most {@link #jerk} a tick (the load onset rate,
         * {@link Handling#loadRate}). The pitch rate a / v then changes by at most jerk / v a tick: the nose takes up a
         * new load smoothly instead of stepping a share of it in the first tick.
         */
        public double respond(double current, double command) {
            return current + Mth.clamp((command - current) * follow(), -jerk, jerk);
        }

        /**
         * Mean delay of the response to a step of {@code change} blocks/tick² in the command, ticks: the area between
         * command and response over the step. Within the onset rate's reach (change ≤ jerk·τ) the plain lag τ; above
         * it the ramp first, change / (2·jerk) + jerk·τ² / (2·change) (continuous at change = jerk·τ). Every distance
         * the law counts "one response on" (turn onset, waypoint lead, dive deadline, pop-up delay) takes this.
         */
        public double delay(double change) {
            double c = Math.abs(change), knee = jerk * lag;
            if (!(c > knee)) return lag;
            return c / (2 * jerk) + jerk * lag * lag / (2 * c);
        }

        /**
         * Path the present acceleration {@code current} still turns while it eases to zero, in ticks of its present
         * rate: the lag's (1 − f)/f, behind a ramp at {@link #jerk} where the lag would ease faster than that.
         */
        public double coast(double current) {
            double c = Math.abs(current), f = follow(), knee = jerk / f, tail = (1 - f) / f;
            if (!(c > knee)) return tail;
            return ((c * c - knee * knee) / (2 * jerk) + knee * tail) / c;
        }

        /**
         * Largest nose-down (pushing) acceleration in the pitch plane at pitch {@code pitch}° (> 0 nose down),
         * blocks/tick²: the load limit, and for a bank-to-turn cruise envelope the push that keeps the lift at
         * {@link #floor} of g·cos γ ({@link Handling#liftFloor}). NaN floor: a skid-to-turn airframe or a dive
         * ({@link Handling#dive}) pushes with the whole load.
         */
        public double push(double pitch) {
            if (Double.isNaN(floor)) return accel;
            return Math.min(accel, (1 - floor) * ua.zentix.incoming.guidance.Ballistics.GRAVITY * Math.cos(Math.toRadians(pitch)));
        }

        /** Share of the remaining difference to the command closed in one tick by a first-order lag of {@link #lag}. */
        public double follow() {
            return 1 - Math.exp(-1 / lag);
        }

        /** Turn radius at {@code speed} blocks/tick, blocks: v² / a. */
        public double radius(double speed) {
            return speed * speed / accel;
        }

        /** Bank of the sustained level turn, degrees: tan φ = a / g (coordinated turn); none for a skid-to-turn airframe. */
        public double bank() {
            if (steering == Steering.SKID) return 0;
            return Math.toDegrees(Math.atan(accel / ua.zentix.incoming.guidance.Ballistics.GRAVITY));
        }

        /**
         * Path flown at {@code speed} before a turn has built up, blocks: the response lag plus half the roll-in to the
         * sustained bank (the turn grows over the roll-in, so on average half of it is still straight).
         */
        public double onset(double speed) {
            return onset(speed, 0);
        }

        /**
         * {@link #onset(double)} for a craft whose turn built up is that of a level turn banked {@code bank}° into it
         * ({@code FlightController.turnBank}; negative: turning the other way):
         * the heading the roll-in from φ to the sustained bank Φ at the roll rate p loses against an instant turn,
         * (Φ − φ)² / (2pΦ), and the response's share of what is left to roll, {@link #delay}(a)·(Φ − φ)/Φ; none at the sustained bank. A
         * skid-to-turn airframe rolls nothing: the lateral acceleration builds with the response alone, v·{@link #delay}(a).
         */
        public double onset(double speed, double bank) {
            double response = delay(accel);
            if (steering == Steering.SKID) return speed * response;
            double full = bank(), left = Math.max(0, full - bank);
            return speed * (left * left / (2 * roll * full) + (response + roll / (2 * rollOnset)) * left / full);
        }

        /** Fastest turn of the path at {@code speed}, °/tick: a / v. */
        public double rate(double speed) {
            return Math.toDegrees(accel / Math.max(speed, MIN_SPEED));
        }
    }

    /**
     * How an airframe gets its lateral acceleration (Arrow, "Status and Concerns for Bank-to-Turn Control of Tactical
     * Missiles", J. Guidance, Control, and Dynamics 8(2), 1985).
     */
    public enum Steering {
        /**
         * Bank-to-turn: a winged airframe rolls its lift onto the acceleration commanded, tan φ = a_lat / (g·cos γ
         * − a_n) in the flight-path frame within ±90° (BTT-90), and turns with what that roll gives,
         * (g·cos γ − a_n)·tan φ. A level turn banks atan(a/g); a pull or a push alone rolls nothing; in cruise the push
         * keeps the lift positive ({@link Handling#liftFloor}), so the roll never meets the lift's zero; the dive steers
         * skid-to-turn ({@link Handling#dive}) (Shahed, cruise missile, B-2).
         */
        BANK,
        /**
         * Skid-to-turn: lateral acceleration without rolling, the roll easing level at the roll rate: a cruciform
         * airframe on its side wings (Lancet), and every airframe's dive ({@link Handling#dive}).
         */
        SKID
    }

    /** Speed below which turn rates stop growing as a / v, blocks/tick: a craft barely moving off its rail. */
    public static final double MIN_SPEED = 0.2;

    /**
     * Guided airframe ({@code docs/design/flight-control.md}, Artem 05.12: the trajectory follows from the airframe's
     * properties): one law for Shahed, missile, Lancet and B-2 (guidance asks for an acceleration, the airframe
     * limits it; turn rate a/v, radius v²/a, roll by {@link Steering}), so a speed change alone re-derives every turn,
     * pull-up, lead and margin. Smooth speed, turns, climb: no instantaneous turns or speed jumps.
     *
     * @param load sustained manoeuvre load factor, g: route turns, terrain following, pop-up
     * @param diveLoad terminal manoeuvre load factor, g: the dive at the target
     * @param steering how the airframe turns sideways ({@link Steering})
     * @param liftFloor share of g·cos γ the lift keeps in cruise, at most (1 − share)·g·cos γ of push (bank-to-turn;
     * NaN: no push limit, skid-to-turn): winged airframes push far less than they pull, so terrain following keeps
     * positive lift and the roll that carries a turn stays within ±90° (est.)
     * @param rollRate roll rate, °/s: the bank (bank-to-turn airframe) builds at most this fast, and the heading turns
     * no faster about a near-vertical path (every airframe)
     * @param rollOnset how fast the roll takes up its rate, °/s² ({@link Envelope#rollToward}): a large airframe has inertia about its
     * long axis; NaN: at once (a small one, within a tick or two)
     * @param response airframe and autopilot response time constant τ, s ({@link Envelope#lag}); the guidance loops
     * run a fixed multiple of it slower ({@code guidance.FlightController})
     * @param loadRate load onset rate, g/s (the g-onset rate of aviation): the load builds at most this fast
     * ({@link Envelope#jerk}), so the pitch and turn rates change by at most loadRate·g / v per second; NaN: the
     * response time alone bounds it
     * @param climbAngle maximum climb angle, ° (climb rate: v · sin angle)
     * @param descentAngle maximum route descent angle, °
     * @param accel maximum engine speed gain, blocks/tick²
     * @param relax fraction of desired-speed difference closed by engine/drag each tick (1/tick): below desired,
     * engine raises speed no faster than {@code accel}; above, drag removes excess
     */
    public record Handling(double load, double diveLoad, Steering steering, double liftFloor, double rollRate, double rollOnset, double response,
                           double loadRate, double climbAngle, double descentAngle, double accel, double relax, @Nullable Loiter loiter,
                           @Nullable Bombing bombing) {
        public Handling(double load, double diveLoad, Steering steering, double liftFloor, double rollRate, double response,
                        double loadRate, double climbAngle, double descentAngle, double accel, double relax) {
            this(load, diveLoad, steering, liftFloor, rollRate, Double.NaN, response, loadRate, climbAngle, descentAngle, accel, relax, null, null);
        }

        /** Route, terrain-following and pop-up limits ({@link #load}; the push within {@link #liftFloor}). */
        public Envelope cruise() {
            return envelope(load, liftFloor);
        }

        /**
         * Dive limits ({@link #diveLoad}): the commanded pushover into the dive takes the whole load, pushing as well
         * as pulling, and the dive steers skid-to-turn: its pushover and its near-zero-g line take the lift through
         * zero, where a roll onto the lift line would swing up to ±90° for a hair of turn or hold the turn while it
         * rolls round, so the wings roll level and the small terminal corrections take lateral acceleration directly
         * (the hybrid of bank-to-turn cruise and skid-to-turn homing).
         */
        public Envelope dive() {
            return envelope(diveLoad, Steering.SKID, Double.NaN);
        }

        private Envelope envelope(double n, double floor) {
            return envelope(n, steering, floor);
        }

        private Envelope envelope(double n, Steering steering, double floor) {
            double g = ua.zentix.incoming.guidance.Ballistics.GRAVITY;
            double jerk = Double.isNaN(loadRate) ? Double.POSITIVE_INFINITY : loadRate * g / 20;
            double onset = Double.isNaN(rollOnset) ? Double.POSITIVE_INFINITY : rollOnset / 400;
            return new Envelope(n * g, rollRate / 20, response * 20, jerk, steering, floor, onset);
        }

        /** A bomber's turn away from its target ({@link Bombing#egressLoad}): the same airframe, not pressed to its limit. */
        public Envelope departure() {
            return envelope(bombing.egressLoad(), liftFloor);
        }

        /** Sustained turn radius at {@code speed} blocks/tick, blocks: v² / (n·g). */
        public double radius(double speed) {
            return cruise().radius(speed);
        }

        /**
         * Tightest loiter circle the airframe holds about a target moving at {@code targetSpeed} blocks/tick: the circle
         * about a moving centre asks up to (v + u)² / r downwind, so (v + u)² / a, times {@link Loiter#orbitMargin}.
         * Smaller, it drifts off the circle by the difference. The circle flown: {@link Airframe#orbitRadius}.
         */
        public double orbitHold(double speed, double targetSpeed) {
            return loiter.orbitMargin() * radius(speed + targetSpeed);
        }

        /**
         * Altitude/speed exchange, game coefficient, not physical: Δv = −{@value} · g · sin γ per tick (γ
         * flight-path angle). Energy conservation would give 1 · g; game speeds and engine recovering in a second
         * or two hide this, so exchange is 2.5 times stronger: Shahed loses ~13% climbing at 15°, accelerates
         * twice as fast diving as by engine alone.
         */
        public static final double TRADE = 2.5;

        /**
         * Post-tick speed: engine/drag pull toward {@code target} (up no faster than {@link #accel}), climb
         * reduces speed, descent adds ({@link #TRADE}); speed then returns naturally to desired.
         *
         * @param climbSine sine of flight-path angle to horizon (> 0 up)
         */
        public double speed(double speed, double target, double climbSine) {
            return speed(speed, target, climbSine, accel, relax);
        }

        /**
         * Same law with engine {@code accel} (maximum gain per tick) and {@code relax} (desired-speed difference
         * fraction per tick): shared by all powered flight, including SAM missile ({@code
         * defense.InterceptorSpec}).
         */
        public static double speed(double speed, double target, double climbSine, double accel, double relax) {
            double engine = (target - speed) * relax;
            return Math.max(0, speed + Math.min(accel, engine) - TRADE * ua.zentix.incoming.guidance.Ballistics.GRAVITY * climbSine);
        }
    }

    /**
     * Loiter and attack settings, in blocks, ticks and degrees. Gameplay tuning, not real flight physics.
     * Variation is uniform: minimum + spread * random. Turns follow the airframe ({@link Handling}).
     *
     * @param orbitMargin orbit radius over the tightest circle about the target ({@link Handling#orbitHold}): the
     *                    heading field's convergence turns on top of the circle, so a circle flown at the full load
     *                    leaves nothing for it (est.)
     * @param orbitSpread salvo spread of the orbit radius: each munition flies the circle divided by 1 to 1 + spread,
     *                    so a salvo's circles do not lie on one line
     * @param loiterLoad  comfortable loiter load, g: the circle a loitering munition flies when nothing limits it
     *                    ({@link Airframe#orbitRadius}); 0.58 g, what a 30° level bank carries (est.: a loiter well
     *                    inside the load limit)
     */
    public record Loiter(double orbitMargin, double orbitSpread, double loiterLoad, double strikeNow, int diveTicks, double missedBy,
                         double variationMin, double variationSpread, double launchClearance, double terrainClearance,
                         int climbTicks, double immediateDivePitch, double immediateDivePad, double divePitch) {}

    /**
     * Bomber release ETA and departure, in blocks, ticks and degrees (gameplay tuning, not real physics); its pitch
     * and heading follow the shared laws ({@link Handling}).
     *
     * @param egressLoad      load of the departure turn, g: nothing presses the B-2 there, unlike on the way in, where the load sets how
     *                        near a target it can still turn onto
     * @param egressPull      load of the pull into the departure climb, g: it comes out of the same load, and a harder one leaves the turn
     *                        waiting with the wings half over until the climb is reached
     * @param egressTurnTicks the departure turn: for this many ticks after release the heading is commanded
     *                        {@code egressYawLead}° past the present one, to the break side
     * @param turnClearance   on the final leg the heading loop lets go this far before the release point
     */
    public record Bombing(int fallTicks, int egressTicks, double egressLoad, double egressPull, int egressTurnTicks, double egressYawLead, double turnClearance) {}

    /**
     * Unguided rocket timing and off-world trajectory limits. Gameplay tuning, not real motor/flight physics.
     * Times are ticks, distances are blocks; rateSlew is the maximum time-rate change per tick while awaiting terrain.
     */
    public record RocketFlight(int burnTicks, int ignitionTicks, int minFlight, double stretchTicks, double rateSlew,
                               double holdOff, int overshootTicks, double belowImpact) {}

    /**
     * Unpowered flight ({@code guidance.Ballistics}): Grad after burnout, falling bomb. Real gravity, quadratic
     * air-relative drag (world wind, {@code Air}) with standard-atmosphere altitude density; coefficient is
     * game-based, not physical: real article coefficient (ρ₀·C<sub>d</sub>A / 2m, {@link Article}) is barely
     * visible at game speeds/ranges; similarity-scaled coefficient (game/real length scale) would restrict Grad
     * to a few kilometers and cause wind drift of tens of percent. Chosen to make trajectory legible (descent
     * steeper than ascent, wind drift) without exhausting game range.
     *
     * @param drag sea-level drag coefficient, 1/block: acceleration = drag · ρ/ρ₀ · |v|·v (v air-relative,
     * blocks/tick); terminal fall speed √(g/drag)
     * @param spreadAngle launch rail exit direction standard deviation, ° (game salvo dispersion)
     * @param spreadSpeed launch rail exit speed standard deviation, fraction
     */
    public record Ballistic(double drag, double spreadAngle, double spreadSpeed, @Nullable RocketFlight rocket) {
        public Ballistic(double drag, double spreadAngle, double spreadSpeed) {
            this(drag, spreadAngle, spreadSpeed, null);
        }

        /**
         * Wind drift unknown to fire solution (stronger aloft than at ground), fraction of range (upper
         * estimate).
         */
        static final double UNKNOWN_WIND = 0.01;

        /**
         * Impact-point per-axis standard deviation at {@code range} blocks, upper estimate: exit direction/speed
         * spread (high-arc range varies by roughly speed fraction) plus wind drift ({@link #UNKNOWN_WIND}); at
         * least one block, 0 no spread.
         */
        public double sigma(double range) {
            return spreadAngle == 0 && spreadSpeed == 0 ? 0 : Math.max(1, range * (Math.toRadians(spreadAngle) + spreadSpeed + UNKNOWN_WIND));
        }
    }

    /**
     * Projectile on SAM radar ({@code defense.Radar}): visibility range and whether worth a missile.
     *
     * @param visibility fraction of radar range: 1 full, 0.15 low-signature B-2 close only; terrain-hugging
     * cruise missile/small Lancet seen closer than Shahed
     * @param intercept SAM spends interceptor: Shahed, missile, Lancet, B-2. ICBM not a SAM target: mod air
     * defense counters site strikes; ICBM interception is another system. Unguided Grad rocket not worth a
     * missile, falling bomb too late
     */
    public record Signature(double visibility, boolean intercept) {}

    /**
     * Guided-projectile attack geometry, derived from the airframe ({@link Airframe#attack}).
     *
     * @param reattackMin within this horizontal range, turning-circle condition does not cancel attack: the dive
     * envelope's turn at cruise speed swings onto the point (v²/a_dive)
     * @param terminalRange the pop-up starts this far from the target (0 none): {@link Airframe#popUpRange}; a closer
     * approach climbs at once
     * @param diveLead travel at cruise speed before a dive from cruise takes its whole load, blocks: one response
     * ({@link Envelope#delay}) of the dive envelope; a dive not yet committed reaches a point only from beyond it
     * ({@code guidance.Autopilot#diveReaches})
     * @param diveRadius radius of the arc the dive pulls down on, blocks: at cruise speed for a dive from cruise (its
     * speed builds slowly through the arc), at dive speed for a pop-up attack (within a few ticks of the commit)
     * @param speed cruise speed the others are given at, blocks/tick ({@link #at})
     */
    public record Attack(double reattackMin, double terminalRange, double diveLead, double diveRadius, double speed) {
        public static final Attack NONE = new Attack(0, 0, 0, 0, 0);

        /** The same for an attack begun at {@code v}, faster than cruise: off a dive just cancelled the next one is as wide. */
        public Attack at(double v) {
            if (popsUp() || speed <= 0 || v <= speed) return this;
            double k = v / speed;
            return new Attack(reattackMin * k * k, terminalRange, diveLead * k, diveRadius * k * k, v);
        }

        /** The attack is a pop-up planned to reach the target from afar, not a dive straight from cruise (Shahed). */
        public boolean popsUp() {
            return terminalRange > 0;
        }

        /**
         * Horizontal range within which the turn circle does not cancel the attack: {@link #reattackMin}, where the dive's
         * own turn swings onto the point; none for a pop-up not begun ({@code committed} false), which turns onto the
         * target on its cruise circle first.
         */
        public double swing(boolean committed) {
            return popsUp() && !committed ? 0 : reattackMin;
        }

        /**
         * Horizontal range within which an attack not yet committed asks whether its dive reaches the target: a dive from
         * cruise as it comes within reach of its swing, a pop-up at any range (it may stand high over the target).
         */
        public double asks() {
            return popsUp() ? Double.POSITIVE_INFINITY : reattackMin + diveLead;
        }
    }

    /** Final straight target leg on world flight scale, blocks ({@link #finalLeg(double)}). */
    public double finalLeg() {
        return finalLeg(FlightScale.x());
    }

    /**
     * Final straight leg at {@code x}, blocks: grows with cruise ({@link Airframe#stretch}), and holds a right-angle turn
     * onto it ({@link #capture(double)}) plus a pop-up attack ({@link Attack#terminalRange}); a sharper turn onto it
     * leaves the pop-up shorter. B-2 release range follows altitude ({@code
     * entity.BomberEntity#releaseLine}).
     */
    public double finalLeg(double x) {
        double attack = airframe.attack(x).terminalRange();
        double room = attack > 0 ? attack + capture(x) : 0;
        return Math.max(route.gameFinalLeg() * airframe.stretch(x), room);
    }

    /** Waypoint lead of a right-angle turn on world flight scale, blocks ({@link #capture(double)}). */
    public double capture() {
        return capture(FlightScale.x());
    }

    /**
     * Waypoint lead of a right-angle turn at {@code x}, blocks: it begins one turn radius plus the roll-in before the
     * point ({@code guidance.Route#lead}); the reference distance for passing a point; 0 unguided.
     */
    public double capture(double x) {
        Handling h = airframe.handling();
        if (h == null) return 0;
        double v = airframe.cruiseSpeed(x);
        return h.radius(v) + h.cruise().onset(v);
    }

    /** Launcher standoff without nearby shooter on world flight scale, blocks ({@link #standoff(double)}). */
    public double standoff() {
        return standoff(FlightScale.x());
    }

    /**
     * Launcher standoff without nearby shooter at {@code x}, blocks. Guided weapons cover same time, growing with
     * cruise. Unguided rack rocket (Grad) scales launch rail exit speed (spec cruise is launch rail exit speed):
     * place rack at its trajectory range for rack angle/speed ({@link #reach}), in same proportion to game
     * standoff; at 1, real 680 m/s launch rail exit, like 9M22U at ~20 km.
     */
    public double standoff(double x) {
        if (x == 0) return route.gameStandoff();
        double k = airframe.ballistic() != null && rack != null ? reach(x) / reach(0) : airframe.stretch(x);
        return route.gameStandoff() * k;
    }

    /**
     * Unpowered trajectory range on flat sea-level ground at rack angle, exit speed, and drag for {@code x},
     * blocks, without wind.
     */
    private double reach(double x) {
        double v = airframe.cruiseSpeed(x), el = Math.toRadians(rack.elevation());
        Vec3 from = new Vec3(0, Air.SEA, 0);
        Ballistics.Path path = Ballistics.fly(from, new Vec3(v * Math.cos(el), v * Math.sin(el), 0), airframe.drag(x), Ballistics.Wind.CALM,
                Air.SEA - 1, REACH_TICKS);
        double k = path.landing(Air.SEA);
        return Double.isNaN(k) ? path.at(path.ticks()).x : path.at(k).x;
    }

    /** {@link #reach} calculation limit, ticks: 5 minutes, longer than any Grad trajectory (real 77 s). */
    private static final int REACH_TICKS = 6000;

    /** Ticks before impact when target warning starts. */
    public int sirenLead() {
        return sirenSeconds * 20;
    }

    /** Flight entity striking target: B-2 bomb, otherwise craft itself. */
    public Airframe striker() {
        return payload != null ? payload : airframe;
    }

    /**
     * Ground explosion TNT-equivalent charge, kg, from striking article warhead ({@link Article.Charge#tnt}):
     * wave pressure shatters glass ({@code Warheads}), also sets client explosion visuals/sound; 0 means no
     * ground explosion ({@link Blast#NONE}: bomb underground, ICBM nuclear).
     */
    public double charge() {
        return blast == Blast.NONE ? 0 : warheadTnt();
    }

    /** Striking article's conventional TNT-equivalent charge, kg; 0 absent (ICBM nuclear). */
    public double warheadTnt() {
        Article.Charge w = striker().article().warhead();
        return w == null ? 0 : w.tnt();
    }

    /** Striking article's impact fuze function time, s ({@link Article.Charge#fuze}); 0 without a conventional warhead. */
    public double fuze() {
        Article.Charge w = striker().article().warhead();
        return w == null ? 0 : w.fuze();
    }

    /**
     * Tank fuel at impact, kg ({@link Article#fuelAtImpact}): burns in explosion fireball (client visuals/sound).
     * Data, not flight logic: flight does not read it.
     */
    public double fuelAtImpact() {
        return striker().article().fuelAtImpact();
    }

    /**
     * Tank contents from article cruise engine: a jet's kerosene or JP-10 ({@code JP10}: one burning law for both), piston
     * propeller Shahed gasoline; no impact fuel means none.
     */
    public ua.zentix.incoming.nuclear.model.FuelPool.Fuel fuel() {
        Article a = striker().article();
        if (a.fuelAtImpact() <= 0) return ua.zentix.incoming.nuclear.model.FuelPool.Fuel.NONE;
        return a.sustainer() instanceof Article.Turbofan ? ua.zentix.incoming.nuclear.model.FuelPool.Fuel.JP10
                : ua.zentix.incoming.nuclear.model.FuelPool.Fuel.PETROL;
    }

    /**
     * Fuel remaining in ground-impact crater and burning out there ({@link
     * ua.zentix.incoming.nuclear.model.FuelPool}): shared law for server block fire and client smoke/sound.
     */
    public ua.zentix.incoming.nuclear.model.FuelPool pool() {
        return ua.zentix.incoming.nuclear.model.FuelPool.of(fuel(), fuelAtImpact(), charge());
    }

    /**
     * Same fuel spread over {@code lit} cells (smaller than law area means thicker layer, longer/weaker burn,
     * {@link ua.zentix.incoming.nuclear.model.FuelPool#spread}), shared by server/client.
     */
    public ua.zentix.incoming.nuclear.model.FuelPool pool(int lit) {
        var law = pool();
        return law.spread(lit, law.cells());
    }

    /**
     * Salvo lanes on world flight scale ({@link Lanes}): lengths grow with cruise like projectile spacing; entry and
     * convergence are never shorter than the S-turn a lane shift needs ({@link #shift}), and convergence holds the attack
     * ({@link Attack#terminalRange}).
     */
    public Lanes lanes() {
        double x = FlightScale.x();
        Lanes l = salvo.lanes().scaled(airframe.stretch(x));
        if (l.halfWidth() <= 0 || airframe.handling() == null) return l;
        double shift = shift(l.halfWidth(), x);
        return new Lanes(l.halfWidth(), Math.max(l.exit(), shift), Math.max(Math.max(l.converge(), shift), airframe.attack(x).terminalRange()));
    }

    /**
     * Path an S-turn needs to move {@code offset} blocks sideways at {@code x}: two opposite arcs at the turn radius of
     * {@link ua.zentix.incoming.guidance.Autopilot#PULL_SHARE} of the sustained load (a gentle shift, the rest of the
     * load free), each turning α with 2ρ(1 − cos α) = offset, together 2ρ·sin α long.
     */
    double shift(double offset, double x) {
        double rho = airframe.turnRadius(airframe.cruiseSpeed(x)) / ua.zentix.incoming.guidance.Autopilot.PULL_SHARE;
        double cos = Math.max(-1, 1 - offset / (2 * rho));
        return 2 * rho * Math.sqrt(1 - cos * cos);
    }

    /** Salvo launch gap, ticks. */
    public int salvoGap(RandomSource random) {
        return salvo.gapMin() + random.nextInt(salvo.gapMax() - salvo.gapMin() + 1);
    }

    // ---- article engines ({@link Article}): one value for server, sound ({@link Noise}), client plumes
    // ({@code client.ClientWeaponSpec}); (est.) marks a law-derived estimate from other values, with a range.

    /**
     * Shahed MD-550 copies Limbach L550E: two-stroke flat-four, 548 cm³, 37 kW (50 hp) at 7500 rpm (Wikipedia
     * “Limbach L550E”), direct-shaft two-blade pusher; cruise propeller efficiency 0.7 (est.) (0.6–0.75);
     * specific fuel consumption 0.45 kg/(kW·h) for this two-stroke class (est.) (0.4–0.5: article unpublished),
     * giving 4.6 g/s gasoline.
     */
    public static final Article.Propeller DRONE_PISTON = new Article.Propeller(37_000, 7500, 2, 0.7, 37_000 * 0.45 / 3.6e6);

    /**
     * Shahed booster (jettisoned solid motor under tail): ~2–3 s burn (launch videos, Militarnyi), thrust is
     * unpublished. (est.) 4.2 kN (3–6 kN), ~215 kg including booster to ~35 m/s in 2.5 s at 15°; exhaust 2100 m/s
     * (small solid motor ~215 s specific impulse); whole booster ~15 kg (est.).
     */
    public static final Article.SolidMotor DRONE_BOOSTER = new Article.SolidMotor(4200, 2100, 2.5, 15);

    /**
     * Tomahawk Williams F107-WR-402 cruise turbofan: 3.1 kN (700 lb), specific consumption 0.683 lb/(lb·h)
     * (Wikipedia “Williams F107”), giving 0.060 kg/s; airflow is unpublished. (est.) 6.1 kg/s at ~510 m/s jet
     * (bypass ratio ~1, thrust ≈ flow × jet).
     */
    public static final Article.Turbofan MISSILE_TURBOFAN = new Article.Turbofan(1, 3100, 6.1, 510, 3100 / Article.G * 0.683 / 3600);

    /**
     * Kh-101 cruise turbofan TRDD-50A: 450 kgf = 4.41 kN (Wikipedia “Kh-101”); air flow and consumption are unpublished:
     * (est.) 9.2 kg/s at ~480 m/s jet; 0.71 kg/(kgf·h) of the 2.44 kN that hold 200 m/s, 0.049 kg/s.
     */
    public static final Article.Turbofan KH_101_TURBOFAN = new Article.Turbofan(1, 4413, 9.2, 480, 2440 / Article.G * 0.71 / 3600);

    /**
     * Tomahawk Atlantic Research Mk 106 booster: 26.7 kN for 12 s (designation-systems.net, “Raytheon BGM-109
     * Tomahawk”); exhaust ~2350 m/s (est.) (composite propellant ~240 s specific impulse), 136 kg propellant; the
     * whole booster ~270 kg (est.) (1.6 t with vs 1.3 t without, Wikipedia “Tomahawk (missile)”).
     */
    public static final Article.SolidMotor MISSILE_BOOSTER = new Article.SolidMotor(26_700, 2350, 12, 270);

    /**
     * B-2: four F118-GE-100 turbofans, 77 kN each (17300 lb, Wikipedia “Northrop B-2 Spirit”); static airflow
     * ~135 kg/s, jet ~570 m/s (est.) (bypass 0.76, thrust ≈ flow × jet); cruise kerosene ~0.25 kg/s each (est.).
     */
    public static final Article.Turbofan BOMBER_TURBOFANS = new Article.Turbofan(4, 77_000, 135, 570, 0.25);

    /**
     * Grad 9M22U motor: 20.45 kg of double-base propellant, 39.7 kN·s in 2.0 s (EDePro, "MLRS G-2000 122mm" data sheet,
     * column 9M22U/M-21OF, https://www.edepro.com/pdf/G_2000_datasheet-1.pdf; the same mass and impulse in Yugoimport's
     * "122 mm, GRAD 20 km GPS guidance"): 19.85 kN, exhaust 1941 m/s.
     */
    public static final Article.SolidMotor ROCKET_MOTOR = new Article.SolidMotor(39_700 / 2.0, 39_700 / 20.45, 2, 0);

    /**
     * Lancet-3: electric two-blade pusher motor; power is unpublished. (est.) drag at 110 km/h ~0.5 kW, shaft
     * ~0.8 kW at propeller efficiency ~0.65; ~9000 rpm (est.) (~0.36 m propeller tips at 0.5 M). The battery
     * supplies power, so there is no fuel flow.
     */
    public static final Article.Propeller LOITER_MOTOR = new Article.Propeller(800, 9000, 2, 0.65, 0);

    /**
     * Shahed-238 turbojet: Tolou-10/13, an unlicensed copy of the PBS TJ100/TJ150 (CSIS Missile Threat, "Shahed-238";
     * Russian builds use a Telefly JT80, unpublished). TJ100: 1250 N, at most 128 kg/h of kerosene (PBS brochure, PBS
     * TJ100 listing); air flow is unpublished: (est.) 2.0 kg/s at ~620 m/s jet (thrust = flow × jet, no bypass).
     */
    public static final Article.Turbofan SHAHED_238_TURBOJET = new Article.Turbofan(1, 1250, 2.0, 620, 128.0 / 3600);

    /**
     * Shahed-238 booster: a solid booster on a stationary rail (CSIS Missile Threat), otherwise unpublished; the Shahed-136's
     * ({@link #DRONE_BOOSTER}) grown with the launch mass (est.): 6.2 kN for the same 2.5 s, whole booster ~22 kg.
     */
    public static final Article.SolidMotor SHAHED_238_BOOSTER = new Article.SolidMotor(6200, 2100, 2.5, 22);

    /** Minuteman III first-stage boost ({@link Ascent}; values/sources in {@link #NUKE}). */
    static final Ascent ICBM_ASCENT = new Ascent(903_700, 36_030, 20_780, 61, 60, 85);

    // ---- real article specifications ({@link Article}); game speeds/heights in {@link Airframe} are not physical.

    /**
     * Instantaneous impact fuze function time, s (est.): Grad's MRV-U in its instantaneous setting "O" functions faster
     * than its shortest delay setting, 0.001–0.005 s (Arcus JSC, "Fuze MRV-U", https://arcus.bg/?p=22311); taken as
     * half of it. Shahed-136 and Lancet contact fuzes are unpublished and use the same value; Tomahawk's WDU-36/B fuze
     * setting is unpublished, and its general-purpose fuze family offers an instantaneous setting beside 10–60 ms delays
     * (FMU-139: Fighter Pilot Podcast, "Understanding the FMU-139"): the instantaneous one, as for every warhead here.
     * No superquick function time is published for any of them (US M739/M557 manuals give only "superquick"). The time
     * runs from the moment the fuze itself meets matter: at the nose tip for a nose fuze, at the charge for a fuze in the
     * warhead, which never meets what the airframe ahead of it pierced ({@link Article.Charge#tipFuze}, {@code
     * warhead.ContactPath}). Where a warhead goes off in a house therefore follows from what the nose pierces (Young),
     * not from this time: the charge moves 4–17 cm meanwhile.
     */
    static final double CONTACT_FUZE = 0.0005;

    /**
     * Shahed-136 nose tip to the front of its charge, m (est.): the 0.4 m warhead casing sits in the nose of the 0.5 m
     * fuselage behind a composite fairing; 40 kg of explosive in a 0.38 m bore is about 0.22 m long, and the charge
     * centre is some 0.3–0.5 m behind the tip.
     * Its contact fuze is unpublished: taken in the warhead, so the fairing crushes or pierces first.
     */
    static final double DRONE_NOSE = 0.3;

    /**
     * Tomahawk Block IV nose tip to the front of its WDU-36/B charge, m (est.): the guidance section (seeker, radar
     * altimeter, DSMAC camera) fills the forward body ahead of the warhead section; 120 kg of PBXN-107 in a 0.45 m bore
     * is about 0.47 m long. The fuze sits in the warhead (est.).
     */
    static final double MISSILE_NOSE = 1.2;

    /**
     * Grad 9M22U nose tip to the front of its charge, m (est.): the MRV-U nose fuze is screwed into the warhead's nose
     * and senses impact at the tip; the explosive starts behind the fuze body, about 0.1 m.
     */
    static final double ROCKET_NOSE = 0.1;

    /**
     * Lancet-3 nose tip to the front of its charge, m (est.): the optical seeker fills the nose ahead of the warhead.
     * Its contact fuze is unpublished: taken in the warhead.
     */
    static final double LOITER_NOSE = 0.25;


    /**
     * Shahed-136: 200 kg (Geran-2 up to 240), length 3.5 m, span 2.5 m, maximum ~185 km/h = 51 m/s at full power
     * (Wikipedia “HESA Shahed 136”); body Ø ~0.5 m (est.) (from photos). Launch fuel (est.) ~50 kg (30–70; 71 l
     * tank stated only for 90 kg warhead variant). Open data conflict: full-power 50 kg lasts ~550 km (4.6 g/s);
     * claimed 2000–2500 km requires triple fuel or low-throttle flight. Flight step (S2) derives range from
     * consumption; unspecified here. CdA 0.3 m² (est.) (0.27–0.34: 37 kW × 0.7 propeller at sea-level 51 m/s).
     * Altitude since 2025: cruise 1.5–2.8 km, dive from 2–2.5 km; claimed 60–4000 m (Defence Intelligence of
     * Ukraine, Euromaidan Press 06.2025 analyses, Gwara Media); use 2000 m. Dive (est.) vertical ~105 m/s, 60°
     * impact ~99 m/s (propeller thrust, weight, drag balance, {@code WeaponSpecTest}). Warhead 50 kg (estimates
     * 30–50; later Gerans 90, Wikipedia, ISIS): Artem chose original Shahed with 50 kg TNT. Explosive fraction
     * unpublished; (est.) ~40 kg explosive × 1.25, ~10 kg casing, warhead casing Ø ~0.4 m (est.) (in 0.5 m
     * fuselage nose). Impact fuel (est.) 30 kg gasoline (10–50, by path traveled).
     */
    static final Article DRONE_ARTICLE = new Article(150, 200, 3.5, 0.5, 2.5, 0.3, DRONE_PISTON, DRONE_BOOSTER,
            new Article.Envelope(51.4, 105, 2000), new Article.Impact(99, 60), new Article.Charge(50, 40, 10, 0.4, CONTACT_FUZE, DRONE_NOSE, false), 30, null);

    /**
     * Shahed-238: length 3.5 m, span 3 m, 250–370 kg at launch, up to 600 km/h, ceiling 9 km, payload 50 kg (CSIS Missile
     * Threat, "Shahed-238"); taken 300 kg, dry 225 kg (est.), cruise 550 km/h = 153 m/s (Ukrainian intelligence for the
     * Tolou engine: 550–600), route at 3 km (est.). Body Ø ~0.5 m (est., from photographs). CdA 0.087 m² (est.): full
     * thrust holds the cruise at sea level. Dive (est.) with the engine idling: weight alone against drag, vertical
     * 235 m/s, 60° 219 m/s. Warhead: the Shahed-136's 50 kg ({@link #DRONE_ARTICLE}). Impact fuel (est.) 40 kg.
     */
    static final Article SHAHED_238_ARTICLE = new Article(225, 300, 3.5, 0.5, 3, 0.087, SHAHED_238_TURBOJET, SHAHED_238_BOOSTER,
            new Article.Envelope(153, 235, 3000), new Article.Impact(219, 60), new Article.Charge(50, 40, 10, 0.4, CONTACT_FUZE, DRONE_NOSE, false), 40, null);

    /**
     * BGM-109 Tomahawk Block IV: 1.3 t without booster, 5.56 m, Ø 0.52 m, span 2.67 m, M0.74 ≈ 250 m/s (880
     * km/h), terrain-hugging 30–50 m (Wikipedia “Tomahawk (missile)”, designation-systems.net). Fuel (TH-dimer
     * like JP-10) unpublished; (est.) ~385 kg (1600 km × 0.060 kg/s ÷ 250 m/s). CdA 0.078 m² (est.) (3.1 kN
     * thrust equals drag at sea-level 250 m/s). WDU-36/B warhead 310 kg (designation-systems 340), including 120
     * kg PBXN-107 (Wikipedia citing PEO U&W): Artem, 18.10 chose ~150 kg TNT (est.) (PBXN-107 relative strength
     * ~1.25); casing ~190 kg steel, Ø ~0.5 m (est.) (inside 0.52 m missile body). Terminal popup/dive or
     * straight; angle unpublished, (est.) 45° at cruise speed. Impact fuel (est.) 275 kg (200–350, hundreds of kg
     * and fireball size).
     */
    static final Article MISSILE_ARTICLE = new Article(925, 1310, 5.56, 0.52, 2.67, 0.078, MISSILE_TURBOFAN, MISSILE_BOOSTER,
            new Article.Envelope(250, 250, 40), new Article.Impact(250, 45), new Article.Charge(150, 120, 190, 0.5, CONTACT_FUZE, MISSILE_NOSE, false), 275, null);

    /**
     * Kh-101 nose tip to the front of its charge, m (est.): the guidance section fills the longer nose ahead of the warhead, as in
     * the Tomahawk ({@link #MISSILE_NOSE}).
     */
    static final double KH_101_NOSE = 1.5;

    /**
     * Kh-101: 2.2–2.4 t, length 7.45 m, cruise 700–720 km/h = 200 m/s, at most 970 km/h = 269 m/s, 30–70 m above the ground,
     * range ~3500 km, warhead 400 kg (Wikipedia “Kh-101”), body 0.74 m wide (Znanie.wiki “Х-101”: 74 cm); span ~3 m (est.,
     * from photographs). Fuel ~1000 kg (est.: 3500 km at {@link #KH_101_TURBOFAN} needs ~860). CdA 0.10 m² (est.): full thrust holds
     * the top speed. Explosive fraction unpublished: (est.) 200 kg × 1.25 = 250 kg TNT, casing 200 kg of Ø ~0.6 m. Impact (est.) 45° at
     * top speed; impact fuel (est.) 400 kg.
     */
    static final Article KH_101_ARTICLE = new Article(1400, 2400, 7.45, 0.74, 3, 0.0995, KH_101_TURBOFAN, null,
            new Article.Envelope(200, 269, 50), new Article.Impact(269, 45), new Article.Charge(250, 200, 200, 0.6, CONTACT_FUZE, KH_101_NOSE, false), 400, null);

    /**
     * B-2 Spirit: empty 71.7 t, takeoff up to 170.6 t, length 21 m, height 5.2 m, span 52.4 m, cruise M0.85 (~250
     * m/s at 12 km), ceiling 15.2 km (Wikipedia “Northrop B-2 Spirit”); release height (est.) 12 km
     * (high-altitude bomber 9–12 km). CdA (est.) ~4 m² (flying-wing C<sub>d0</sub> ~0.008 over 478 m²). The
     * bomber does not strike directly; its bomb does.
     */
    static final Article BOMBER_ARTICLE = new Article(71_700, 170_600, 21, 5.2, 52.4, 4, BOMBER_TURBOFANS, null,
            new Article.Envelope(250, 250, 12_000), null, null, 0, null);

    /** GBU-57 ogive nose, calibers (est.) ({@link #BOMB_ARTICLE}). */
    static final double BOMB_NOSE_CRH = 6;

    /**
     * GBU-57A/B MOP: 30000 lb class (13.6 t; BLU-127 casing with explosive 12304 kg), 6.2 × 0.8 m, explosive 2423
     * kg: 2082 kg AFX-757, 341 kg PBXN-114 (Wikipedia “GBU-57A/B MOP” citing DTRA). TNT equivalent (est.)
     * explosive mass (AFX-757 relative strength unpublished), casing ~9.9 t steel. Release/impact unpublished;
     * (est.) from 12 km at 250 m/s with C<sub>d</sub> 0.3 (0.2–0.35, CdA 0.15 m²), falls ~50 s, strikes at 511
     * m/s (506–522), 64° (point mass in standard atmosphere, {@code WeaponSpecTest}). No fuel. Nose (est.)
     * {@value #BOMB_NOSE_CRH}-caliber ogive (Young nose coefficient N ≈ 0.99; nose geometry unpublished,
     * penetrating bodies 6–9 calibers); at 511 m/s gives MOP 8.4–9.3 m rock penetration (S ≈ 0.84).
     */
    static final Article BOMB_ARTICLE = new Article(13_600, 13_600, 6.2, 0.8, 0.8, 0.15, null, null,
            new Article.Envelope(250, 511, 12_000), new Article.Impact(511, 64), new Article.Charge(2423, 2423, 9_900, 0.8, 0, 0, true), 0,
            new Article.Penetrator(BOMB_NOSE_CRH));

    /**
     * LGM-30G Minuteman III: 36030 kg, 18.2 × 1.67 m (USAF Fact Sheet); mod models only first stage ({@link
     * #ICBM_ASCENT}), mass without its propellant 15250 kg. CdA (est.) 0.66 m² (C<sub>d</sub> ~0.3 over 2.19 m²).
     * First-stage burnout (est.) ~1680 m/s (Tsiolkovsky minus gravity, no drag). Warhead reentry (est.) ~7.2 km/s
     * at 22.5° to horizon (minimum energy over ~10000 km: γ = (180° − 90°)/4, v from Kepler); Wikipedia “LGM-30
     * Minuteman” states terminal 7.83 km/s. Nuclear warhead, no conventional.
     */
    static final Article ICBM_ARTICLE = new Article(ICBM_ASCENT.launchMass() - ICBM_ASCENT.propellant(), ICBM_ASCENT.launchMass(), 18.2, 1.67, 1.67, 0.66, null, null,
            new Article.Envelope(1680, 7200, 0), new Article.Impact(7200, 22.5), null, 0, null);

    /**
     * Grad 9M22U: 66.6 kg, 2.87 m, 122 mm, range 5–20.38 km, ~690 m/s (Wikipedia “BM-21 Grad”); motor {@link
     * #ROCKET_MOTOR}. Subsonic CdA (est.) 0.0034 m² (C<sub>d</sub> 0.29); with {@link Article#machFactor} curve,
     * maximum range 20.1 km at 53°, burnout 680 m/s, flight 76 s, apogee 7.0 km, impact 335 m/s at 62° ({@code
     * WeaponSpecTest}; the motor's data sheet: 20 km, 690.6 m/s, 76 s, 7.1 km). Warhead 18.4 kg, including 6.4 kg explosive (Wikipedia, Russian “Grad (MLRS)”); TNT
     * equals explosive mass (as before), casing 12 kg, Ø 122 mm caliber.
     */
    static final Article ROCKET_ARTICLE = new Article(46.15, 66.6, 2.87, 0.122, 0.122, 0.0034, null, ROCKET_MOTOR,
            new Article.Envelope(680, 680, 0), new Article.Impact(335, 62), new Article.Charge(6.4, 6.4, 12, 0.122, CONTACT_FUZE, ROCKET_NOSE, true), 0, null);

    /**
     * Lancet-3: 12 kg, warhead 3 kg, 80–110 km/h, dive up to ~300 km/h from 600–800 m (Wikipedia “ZALA Lancet”,
     * Army Recognition); length 1.65 m (source); Ø ~0.2, span ~1.2 m (est.) (from model). CdA (est.) 0.028 m²
     * (vertical dive 300 km/h at 12 kg). Impact (est.) 70° at ~82 m/s (weight/thrust/drag balance, {@code
     * WeaponSpecTest}). Warhead explosive fraction unpublished; (est.) ~2.3 kg explosive × 1.3 = 3 kg TNT, casing
     * 0.7 kg, Ø ~0.12 m (est.) (inside 0.2 m body). No fuel (battery).
     */
    static final Article LOITER_ARTICLE = new Article(12, 12, 1.65, 0.2, 1.2, 0.028, LOITER_MOTOR, null,
            new Article.Envelope(30.6, 83, 700), new Article.Impact(82, 70), new Article.Charge(3, 2.3, 0.7, 0.12, CONTACT_FUZE, LOITER_NOSE, false), 0, null);

    // ---- sound specs ({@link Noise}): source laws from engine values above; (est.) marks a class-based estimate.

    /**
     * Open exhaust over a silencer, whole propeller aircraft, dB: Fournier RF4D (Limbach L1700, MT propeller),
     * ICAO Annex 16 Chapter 6 overflight at 300 m, 61.8 dB(A) without silencer (record C4575) against 57.2 dB(A) with
     * silencer FBW (record C4573), TCDSN EASA.A.348. The propeller stays, so the airframe gains far less than the
     * exhaust alone. Shahed MD-550 has short open pipes (wreckage photos).
     */
    static final double OPEN_EXHAUST = 61.8 - 57.2;

    /**
     * Shahed class reference: DG-500M motor glider, Rotax 535 C two-stroke with silencer, 44 kW takeoff and maximum
     * continuous power (DG-500M flight manual), MT 158 R 125-1A propeller: ICAO Annex 16 Chapter 6 overflight at
     * 300 m (1000 ft), 61.5 dB(A) (TCDSN EASA.A.233, record C2986). The loudest of the certified 30–45 kW two-stroke
     * motor gliders with silencers (EASA.A.067, EASA.A.239: 51.8–61.5 dB(A)): Shahed's direct-drive propeller turns
     * faster than their geared ones. Chapter 6 flies level at maximum continuous power over a microphone 1.2 m above
     * flat ground (14 CFR 36 Appendix F); grass ground is assumed (est.). Power inverted through mod propagation law
     * ({@link Noise#fromMeasured}).
     */
    static final double REF_DBA = 61.5, REF_M = 300, REF_MIC = 1.2, REF_W = 44_000;

    /** Shahed launcher start (game, not physical): ignition, {@link #DRONE_BOOSTER} acceleration. */
    static final LaunchProfile DRONE_LAUNCH = new LaunchProfile(8, 38, 0.075, 8, -9);
    /** Tomahawk launcher start (game, not physical): ignition, {@link #MISSILE_BOOSTER} acceleration. */
    static final LaunchProfile MISSILE_LAUNCH = new LaunchProfile(6, 40, 0.09, 8, -14);

    /**
     * Shahed ({@link #DRONE_PISTON}): blades 250 Hz, shaft 125 Hz; sound nominal at cruise 185 km/h = 51 m/s
     * (Wikipedia “HESA Shahed 136”). Loudness by class ({@link #REF_DBA}) plus open exhaust ({@link #OPEN_EXHAUST}).
     * Reality check: Operational Command “South” (23.10.2022): the engine is heard up to 7–8 km; Zvook acoustic
     * sensors detect it at 3–5 km (CEO, Espreso 31.07.2024); model night/noon ranges in {@code HearingTest}. Static
     * full throttle 0.8 nominal RPM, dive spinup capped at 1.1 (est.). Body from {@link #DRONE_ARTICLE}; airflow
     * recording at its cruise. Booster separation ~125 dBA (est.).
     */
    static final Noise DRONE_NOISE = new Noise(
            new Noise.Propeller(DRONE_PISTON.power(), DRONE_PISTON.rpm(), DRONE_PISTON.blades(), DRONE_ARTICLE.real().cruise(), 0.8, 1.1,
                    Noise.fromMeasured(REF_DBA, Spectra.DRONE_ENGINE, new Propagation.Path(REF_M, REF_M, REF_MIC, Propagation.MEADOW,
                            Propagation.Weather.NOON)) + WeaponSpec.OPEN_EXHAUST, REF_W, Spectra.DRONE_ENGINE),
            new Noise.Rocket(DRONE_BOOSTER.thrust(), DRONE_BOOSTER.exhaust(), Spectra.BOOSTER_ENGINE, ThrustCurve.of(DRONE_LAUNCH, DRONE_BOOSTER)),
            new Noise.Body(DRONE_ARTICLE.diameter(), DRONE_ARTICLE.length(), DRONE_ARTICLE.real().cruise(), Spectra.BOMB_FALL), Double.NaN, Double.NaN, 125);

    /**
     * Small-turbofan reference: Cessna CitationJet (525), two Williams FJ44-1A of 8.45 kN (1900 lbf, Wikipedia
     * “Williams FJ44”), approach: 81.7 dB(A) (FAA AC 36-3H Change 1, Appendix 1, approach, flaps 35). Measured
     * 2000 m before the threshold on the 3° glide slope, 120 m overhead (14 CFR 36 Appendix C position); engines at
     * approach thrust, 30 % of rated (ICAO Annex 16 Volume II landing-and-take-off cycle, approach mode; applied to
     * this aircraft, est.). Gear and flaps are out, so this is an upper bound for its engines.
     */
    static final double JET_REF_DBA = 81.7, JET_REF_M = 120, JET_REF_MIC = 1.2, JET_REF_THRUST = 2 * 8450, JET_REF_SHARE = 0.3;

    /**
     * Tomahawk wing area, m²: 2.67 m span (article) × 0.23 m chord (est., from photographs of the deployed
     * wings).
     */
    static final double MISSILE_WING_AREA = 2.67 * 0.23;

    /**
     * Tomahawk ({@link #MISSILE_TURBOFAN}, {@link #MISSILE_BOOSTER}): spoolup from 0.55 idle over 2.5 s (est.);
     * full static thrust holds its real cruise ({@link #MISSILE_ARTICLE} CdA). Engine level from the small-turbofan
     * reference ({@link #JET_REF_DBA}), inverted through the mod's propagation law, scaled by thrust at equal throttle
     * (sound a fixed share of mechanical power) and from approach RPM (thrust ∝ RPM²) to full: +30·lg(1/√0.3).
     * Airflow: clean-wing trailing-edge noise ({@link Noise.Body}, Fink), played by the client airflow layers.
     * Reality check: Zvook acoustic sensors detect jet engines (cruise missiles, aircraft) at 5–7 km (CEO, Espreso
     * 31.07.2024); model ranges in {@code HearingTest}.
     */
    static final Noise MISSILE_NOISE = new Noise(
            new Noise.Jet(MISSILE_TURBOFAN.thrust(), MISSILE_TURBOFAN.jet(), MISSILE_TURBOFAN.count(), 0.55, 50,
                    MISSILE_ARTICLE.real().cruise(),
                    Noise.fromMeasured(JET_REF_DBA, Spectra.MISSILE_ENGINE_REAR, new Propagation.Path(JET_REF_M, JET_REF_M, JET_REF_MIC, Propagation.MEADOW,
                            Propagation.Weather.NOON)) + 10 * Math.log10(MISSILE_TURBOFAN.thrust() / JET_REF_THRUST) - 15 * Math.log10(JET_REF_SHARE),
                    Spectra.MISSILE_ENGINE_REAR),
            new Noise.Rocket(MISSILE_BOOSTER.thrust(), MISSILE_BOOSTER.exhaust(), Spectra.BOOSTER_ENGINE, ThrustCurve.of(MISSILE_LAUNCH, MISSILE_BOOSTER)),
            new Noise.Body(MISSILE_ARTICLE.diameter(), MISSILE_ARTICLE.length(), MISSILE_ARTICLE.real().cruise(), Spectra.BOMB_FALL,
                    MISSILE_ARTICLE.span(), MISSILE_WING_AREA), Double.NaN, Double.NaN, 125);

    /**
     * Kh-101 ({@link #KH_101_TURBOFAN}): level from the small-turbofan reference like the Tomahawk's ({@link #MISSILE_NOISE}), by thrust;
     * its own recording: the low droning of an open fan pod under the tail, not the Tomahawk's whine. Full thrust holds its real top speed.
     */
    static final Noise KH_101_NOISE = new Noise(
            new Noise.Jet(KH_101_TURBOFAN.thrust(), KH_101_TURBOFAN.jet(), KH_101_TURBOFAN.count(), 0.55, 50, KH_101_ARTICLE.real().dive(),
                    Noise.fromMeasured(JET_REF_DBA, Spectra.KH_101_ENGINE, new Propagation.Path(JET_REF_M, JET_REF_M, JET_REF_MIC, Propagation.MEADOW,
                            Propagation.Weather.NOON)) + 10 * Math.log10(KH_101_TURBOFAN.thrust() / JET_REF_THRUST) - 15 * Math.log10(JET_REF_SHARE),
                    Spectra.KH_101_ENGINE),
            null,
            new Noise.Body(KH_101_ARTICLE.diameter(), KH_101_ARTICLE.length(), KH_101_ARTICLE.real().cruise(), Spectra.BOMB_FALL,
                    KH_101_ARTICLE.span(), 3 * 0.35), Double.NaN, Double.NaN, Double.NaN);

    /** Shahed-238 launcher start (game, not physical): the Shahed-136's with a stronger booster ({@link #SHAHED_238_BOOSTER}). */
    static final LaunchProfile SHAHED_238_LAUNCH = new LaunchProfile(8, 38, 0.1, 8, -11);

    /**
     * Shahed-238 ({@link #SHAHED_238_TURBOJET}): idle 0.45, spools up over 3 s of the climb (est.): the whistle rises with it.
     * Level from the small-turbofan reference as for the Tomahawk ({@link #JET_REF_DBA}), scaled by mechanical jet power
     * (thrust × jet speed: no bypass air slows and hides the jet, so per newton it is louder). Full thrust holds its real
     * top speed, 600 km/h. Body from {@link #SHAHED_238_ARTICLE}.
     */
    static final Noise SHAHED_238_NOISE = new Noise(
            new Noise.Jet(SHAHED_238_TURBOJET.thrust(), SHAHED_238_TURBOJET.jet(), SHAHED_238_TURBOJET.count(), 0.45, 60, 600 / 3.6,
                    Noise.fromMeasured(JET_REF_DBA, Spectra.SHAHED_238_ENGINE, new Propagation.Path(JET_REF_M, JET_REF_M, JET_REF_MIC, Propagation.MEADOW,
                            Propagation.Weather.NOON)) + 10 * Math.log10(SHAHED_238_TURBOJET.thrust() * SHAHED_238_TURBOJET.jet() / (JET_REF_THRUST * MISSILE_TURBOFAN.jet()))
                            - 15 * Math.log10(JET_REF_SHARE),
                    Spectra.SHAHED_238_ENGINE),
            new Noise.Rocket(SHAHED_238_BOOSTER.thrust(), SHAHED_238_BOOSTER.exhaust(), Spectra.BOOSTER_ENGINE, ThrustCurve.of(SHAHED_238_LAUNCH, SHAHED_238_BOOSTER)),
            new Noise.Body(SHAHED_238_ARTICLE.diameter(), SHAHED_238_ARTICLE.length(), SHAHED_238_ARTICLE.real().cruise(), Spectra.BOMB_FALL), Double.NaN, Double.NaN, 125);

    /** B-2 ({@link #BOMBER_TURBOFANS}): static thrust, upper estimate (engines shielded at altitude). */
    static final Noise BOMBER_NOISE = new Noise(new Noise.Jet(BOMBER_TURBOFANS.thrust(), BOMBER_TURBOFANS.jet(), BOMBER_TURBOFANS.count(), 0.55, 50,
            BOMBER_ARTICLE.real().cruise(), Double.NaN, Spectra.BOMBER_ENGINE), null, null, Double.NaN, Double.NaN, Double.NaN);

    /**
     * GBU-57 MOP: 6.2 × 0.8 m (Wikipedia); fall recording is KC-135 wind (~230 m/s) (est.). Rock drilling ~125 dBA
     * (est.) (stronger than heavy jackhammer).
     */
    static final Noise BOMB_NOISE = new Noise(null, null, new Noise.Body(BOMB_ARTICLE.diameter(), BOMB_ARTICLE.length(), 230, Spectra.BOMB_FALL), 125, Double.NaN, Double.NaN);

    /**
     * ICBM first stage ({@link #ICBM_ASCENT}): exhaust 903700 · 61 s / 20780 kg = 2653 m/s; body 1.67 × 18.2 m
     * (USAF).
     */
    static final Noise ICBM_NOISE = new Noise(null, new Noise.Rocket(ICBM_ASCENT.thrust(), ICBM_ASCENT.exhaust(), Spectra.BOOSTER_ENGINE),
            new Noise.Body(ICBM_ARTICLE.diameter(), ICBM_ARTICLE.length(), 500, Spectra.BOMB_FALL), Double.NaN, Double.NaN, Double.NaN);

    /**
     * Grad ({@link #ROCKET_MOTOR}): 122 mm × 2.87 m (Wikipedia “BM-21 Grad”); howl recording is incoming mortar
     * (~150 m/s) (est.).
     */
    static final Noise ROCKET_NOISE = new Noise(null, new Noise.Rocket(ROCKET_MOTOR.thrust(), ROCKET_MOTOR.exhaust(), Spectra.BOOSTER_ENGINE),
            new Noise.Body(ROCKET_ARTICLE.diameter(), ROCKET_ARTICLE.length(), 150, Spectra.ROCKET_INCOMING), Double.NaN, Double.NaN, Double.NaN);

    /**
     * Lancet-3 ({@link #LOITER_MOTOR}): 110 km/h = 30.6 m/s (Wikipedia “ZALA Lancet”); blades ~300 Hz.
     * Class-based loudness: hobby to heavy multicopters, hover sound power 72.8–97.5 dB (eight-type measurements,
     * Korea); ~0.8 kW near upper end, 95 dBA (est.). Catapult 0.85 nominal RPM, dive spinup to 1.15 (est.). Body
     * ~0.2 × 1.65 m (est.); dive sound: a jet airflow loop (KC-135 wind noise) as the flow of a ~40 m/s pass (est.). Catapult ~120 dBA (est.).
     */
    static final Noise LOITER_NOISE = new Noise(new Noise.Propeller(LOITER_MOTOR.power(), LOITER_MOTOR.rpm(), LOITER_MOTOR.blades(), LOITER_ARTICLE.real().cruise(), 0.85, 1.15,
            95, 800, Spectra.LOITER_ENGINE), null, new Noise.Body(LOITER_ARTICLE.diameter(), LOITER_ARTICLE.length(), 40, Spectra.LOITER_DIVE), Double.NaN, 120, Double.NaN);

    // ---- our own game flight model ({@link Handling}, {@link Ballistic}): game values, not physical.

    /**
     * Shahed: 2 g sustained (est.: no load factor of the Shahed-136 is published; a propeller delta-wing cruise drone),
     * the 128-block turn at 50 m/s, banked up to atan 2 = 63°; 11.9 g in the dive (game value, not physical); rolls at
     * 190°/s (its turn builds in under half a second); response 0.15 s; load onset 25 g/s (est.: its whole dive load
     * builds in half a second, the nose pitching in at up to 280 °/s² at cruise speed where the lag alone steps by 0.28 of
     * the load in the first tick; slower onsets overshoot dives committed late, coming on course near the aim); climbs up to 15°. Engine recovers speed over ~20 ticks (0.05 fraction/tick: the climb speed loss is a look, ~13 % at 15°,
     * {@link Handling#TRADE}), acceleration capped at 0.057 blocks/tick².
     */
    static final Handling DRONE_HANDLING = new Handling(2, 11.9, Steering.BANK, 0.5, 190, 0.15, 25, 15, 12, 0.057, 0.05);

    /**
     * Shahed-238: the Shahed-136's delta, strengthened for its speed (est.: no load factor is published): 4 g sustained, so at
     * three times the speed it still turns 4.5 times wider (~575 blocks); 14 g in the dive (game value, not physical); roll,
     * response and load onset of the Shahed-136 ({@link #DRONE_HANDLING}). It climbs at up to 10° and pushes down to a quarter of its
     * weight in lift (est.): levelling off at this speed takes a wide arc, and from the Shahed-136's 15° at half its weight it overshot
     * its height by 120 blocks. The turbojet adds up to 0.08 blocks/tick² (game, not physical): it gathers speed over some three seconds
     * of the climb, and slowly enough in a dive that the arc planned at cruise speed still holds.
     */
    static final Handling SHAHED_238_HANDLING = new Handling(4, 14, Steering.BANK, 0.25, 190, 0.15, 25, 10, 12, 0.08, 0.05);

    /**
     * Cruise missile: 4.5 g sustained, 10 g in the dive (chosen game values: no load factor of a Tomahawk or Kh-101 is
     * published; turn radius ~580 blocks at 160 m/s, bank up to 77°); rolls at 90°/s, response 0.15 s (est.); climb
     * up to 20° (also popup); turbine accelerates up to 0.4 blocks/tick².
     */
    static final Handling MISSILE_HANDLING = new Handling(4.5, 10, Steering.BANK, 0.5, 90, 0.15, Double.NaN, 20, 12, 0.4, 0.2775);

    /**
     * Lancet: 3 g sustained (est.: no load factor of the Lancet-3 is published), the 35-block turn at 32 m/s; 22.8 g in
     * the dive (game value, not physical), its sharp correction at 80 m/s; skid-to-turn: the Lancet-3's tandem X-wings
     * are a cruciform airframe that takes lateral load without rolling ({@link Steering#SKID}); rolls about a
     * near-vertical path at 400°/s, response 0.1 s (est.: the dive corrects at camera rate, a small airframe).
     */
    static final Handling LOITER_HANDLING = new Handling(3, 22.8, Steering.SKID, Double.NaN, 400, Double.NaN, 0.1, Double.NaN, 15, 12, 0.1, 0.08,
            new Loiter(1.2, 0.25, 0.58, 140, 25, 20, 0.8, 0.4, 30, 15, 40, 30, 15, 40), null);

    /**
     * B-2. On the way in 8.55 g, the 690-block turn at 240 m/s (game value, not physical: a real B-2 turns far wider; at 1.2 g a target given
     * late would need a turn of 4900 blocks). Away from the target nothing presses it: 1.2 g sideways, 1.6 g in all, a bank of 50° at most
     * (est.: no load or bank limit of the B-2 is published). Rolls at up to 40°/s, taken up over a second (est.: no roll rate of the B-2 is
     * published; NASA TN D-5957, 1970, transports in cruise: pilots call 20°/s satisfactory and about 40°/s best); response 0.25 s; climbs and
     * descends at up to 6° (a heavy bomber's level change and departure climb, est.); heavy, slow speed change.
     */
    static final Handling BOMBER_HANDLING = new Handling(8.55, 8.55, Steering.BANK, 0.5, 40, 40, 0.25, Double.NaN, 6, 6, 0.02, 0.02, null,
            new Bombing(20, 400, 1.2, 0.3, 200, 20, 40));

    /**
     * GBU-57 fall ({@link #BOMB_ARTICLE}): game drag, sea-level terminal speed √(g/drag) ≈ 11 blocks/tick;
     * inherits B-2 speed ({@link #BOMBER_SPEED}) and slows toward terminal by ground. No spread: guided bomb.
     */
    static final Ballistic BOMB_FALL = new Ballistic(2e-4, 0, 0);
    /**
     * Bomb sea-level terminal speed √(g/drag), blocks/tick ({@link #BOMB_FALL}): its range.
     */
    static final double BOMB_TERMINAL = Math.sqrt(ua.zentix.incoming.guidance.Ballistics.GRAVITY / BOMB_FALL.drag());
    /**
     * B-2 speed, blocks/tick (game, not physical), also bomb release speed: released bomb retains carrier
     * velocity. Cannot go faster: drag exceeds gravity; fall slows it toward {@link #BOMB_TERMINAL}.
     */
    static final double BOMBER_SPEED = 12;

    /**
     * 9M22U post-burnout flight ({@link #ROCKET_ARTICLE}): game drag; at 50° launch rail exit over 600 blocks,
     * 4.0 blocks/tick instead of drag-free 3.9 and 51° impact; 2 km, 7.7 instead of 7.1, 54°; 10 km, 24 instead
     * of 16, 65° (stronger drag would require 76 blocks/tick at 10 km). Ordered fire solution knows only ground
     * wind, stronger aloft, drifting salvo downwind. Exit dispersion game-based (not physical): direction
     * standard deviation 0.4°, speed 0.5%, at 600 blocks ~1% range, as before (9M22U maximum range: 1/130 range,
     * 1/200 direction, Wikipedia Russian “Grad (MLRS)”).
     */
    static final Ballistic ROCKET_FLIGHT = new Ballistic(1e-4, 0.4, 0.005, new RocketFlight(40, 3, 50, 100, 0.05, 64, 200, 64));

    /**
     * Shahed-136 kamikaze drone ({@link #DRONE_ARTICLE}). Game: 50 m/s (2.5 blocks/tick, 180 km/h, near real 185;
     * the slowest weapon already crosses a 12-chunk view in ~4 s, so it needs no slowdown), cruise 45 blocks above
     * terrain (not physical), dive acceleration to 3.5 blocks/tick (not physical, real ~105 m/s; the dive keeps its
     * 1.4 ratio to cruise). Booster burns ~2 s (real ~2.5 s), then drops. Warhead 50 kg
     * TNT. Operator waypoints up to 30 km (~10 minutes), triple default
     * designator map. Satellite/inertial navigation: per-axis miss standard deviation 3 blocks (mean ~3.5 from
     * target). Salvo wave ({@link Lanes}, game, not physical): lanes up to ±32 blocks (route spacing 50–100),
     * entry over 100 blocks, convergence over final 300.
     */
    public static final WeaponSpec DRONE = new WeaponSpec(WeaponType.SirenKind.AIR_RAID, 25, Salvo.gaps(20, 40).inLanes(32, 100, 300), Warhead.CONVENTIONAL,
            Launch.GUIDED,
            new Route(() -> IncomingConfig.SERVER.droneFlightTime, 300, 0, 3, 30_000), Tracking.CAMERA, LauncherRack.DRONE, Blast.DRONE, false, 0.6f,
            new Airframe(() -> ModEntities.DRONE.get(), 2.5, 3.5, DRONE_HANDLING, 45, 20, 5.12, 1.83, 12, 900 * 2.5, 4.3,
                    DRONE_LAUNCH, 0, 0,
                    DRONE_NOISE, new Signature(1.0, true), DRONE_ARTICLE, null),
            null, Munition.single(() -> ModItems.SHAHED.get()), null);

    /**
     * Shahed-238 jet drone ({@link #SHAHED_238_ARTICLE}). Game: 150 m/s (7.5 blocks/tick, near real 153), three times the
     * Shahed-136, so a SAM has a third of the time; cruise 135 blocks above launch and target (not physical), three times
     * the Shahed-136's as its speed is: the dive's wide arc then keeps the same seconds to find a clear line; dive to 8.5 blocks/tick (not physical). The last 480 blocks fly in
     * the world, as the cruise missile's do. Flight time is the fast weapons' setting ({@code missile_flight_time}). Same
     * rack, warhead, guidance error and camera guidance as the Shahed-136. Salvo wave ({@link Lanes}, game, not
     * physical): ±64 blocks, entry over 300, convergence over the final leg.
     */
    public static final WeaponSpec SHAHED_238 = new WeaponSpec(WeaponType.SirenKind.AIR_RAID, 15, Salvo.gaps(20, 40).inLanes(64, 300, 600), Warhead.CONVENTIONAL,
            Launch.GUIDED,
            new Route(() -> IncomingConfig.SERVER.missileFlightTime, 1300, 0, 3, 30_000), Tracking.CAMERA, LauncherRack.DRONE, Blast.DRONE, false, 0.6f,
            new Airframe(() -> ModEntities.SHAHED_238.get(), 7.5, 8.5, SHAHED_238_HANDLING, 135, 20, 3.2, 1.75, 12, 900 * 7.5, 6.3,
                    SHAHED_238_LAUNCH, 480, 0,
                    SHAHED_238_NOISE, new Signature(1.0, true), SHAHED_238_ARTICLE, null),
            null, Munition.single(() -> ModItems.SHAHED_238.get()), null);

    /**
     * Cruise missile arrival angle, degrees below the horizon (chosen game value: no Tomahawk terminal dive angle is
     * published; a pop-up and dive is its terminal manoeuvre): a building whose top is seen from the aim at up to this
     * angle does not take the hit.
     */
    static final double MISSILE_IMPACT = 60;

    /**
     * Tomahawk cruise missile ({@link #MISSILE_ARTICLE}). Game (not physical): 160 m/s (8 blocks/tick, ≈580 km/h,
     * real 250), slower so the approach stays visible (the 512-block in-world leg takes ~3 s) and a SAM still meets
     * it inside its 1500-block engagement range (~9 s), yet three times the Shahed so it reads as a jet;
     * terrain-hugging 12 blocks, popup/dive to 10 blocks/tick, arriving {@link #MISSILE_IMPACT}° down. Turns keep their radii ({@link #MISSILE_HANDLING}), so route and attack
     * geometry are in blocks; the in-world leg and range are in flight time. Booster brings speed to
     * ~3.4, below cruise; turbine accelerates afterward without downward jump. Final 512 blocks in-world, beyond
     * 12-chunk render distance, making approach visible from its edge even with lower simulation distance.
     * Warhead ~150 kg TNT (WDU-36/B). Operator route up to 30 km (~3 minutes). More
     * accurate than Shahed (terrain/camera matching on approach): per-axis miss standard deviation 1.5 blocks.
     * Salvo wave ({@link Lanes}, game, not physical): lanes ±96 blocks (spacing 120–240), entry over 300 (point
     * capture radius 120), convergence over final 500-block leg.
     */
    public static final WeaponSpec MISSILE = new WeaponSpec(WeaponType.SirenKind.MISSILE, 15, Salvo.gaps(15, 30).inLanes(96, 300, 500), new Warhead(false, true, true),
            Launch.GUIDED,
            new Route(() -> IncomingConfig.SERVER.missileFlightTime, 500, 0, 1.5, 30_000), Tracking.POINT, LauncherRack.MISSILE, Blast.MISSILE, false, 0.5f,
            new Airframe(() -> ModEntities.CRUISE_MISSILE.get(), 8, 10, MISSILE_HANDLING, 12, 12, 3.2, 2.96, 8, 700 * 8, 6.5,
                    MISSILE_LAUNCH, 512, MISSILE_IMPACT,
                    MISSILE_NOISE, new Signature(0.7, true), MISSILE_ARTICLE, null),
            null, Munition.single(() -> ModItems.CRUISE_MISSILE.get()), null);

    /**
     * Kh-101 air-launched cruise missile ({@link #KH_101_ARTICLE}). Game (not physical): the Tomahawk's speeds, turns and attack ({@link
     * #MISSILE}, {@link #MISSILE_HANDLING}: 160 m/s, pop-up, dive at 200 m/s), 16 blocks above the terrain. No launcher: a
     * carrier nobody sees releases it beyond the loaded world ({@code entity.CruiseMissileEntity#RELEASE_ABOVE}), where it unfolds its wings
     * and lowers its engine; an ordered launch site only gives the side it comes from, as for the B-2. Operator route up to 60 km,
     * twice the Tomahawk's. Warhead 250 kg TNT. Per-axis miss standard deviation 2 blocks (est.). {@link Decoys Decoy flares} (not
     * physical) from 1200 to 150 blocks from the target: the first interceptor goes for a flare, the second does not. No nuclear
     * warhead: the nuclear Kh-102 is another missile, the Tomahawk stays the one that carries it.
     */
    public static final WeaponSpec KH_101 = new WeaponSpec(WeaponType.SirenKind.MISSILE, 15, Salvo.gaps(15, 30).inLanes(96, 300, 500), Warhead.CONVENTIONAL,
            Launch.GUIDED,
            new Route(() -> IncomingConfig.SERVER.missileFlightTime, 500, 0, 2, 60_000), Tracking.POINT, null, Blast.MISSILE, false, 0.5f,
            new Airframe(() -> ModEntities.KH_101.get(), 8, 10, MISSILE_HANDLING, 16, 12, 3.2, 3.73, 10, 1400 * 8, 6.5,
                    null, 512, MISSILE_IMPACT,
                    KH_101_NOISE, new Signature(0.7, true), KH_101_ARTICLE, null),
            null, Munition.single(() -> ModItems.KH_101.get()), null, new Decoys(1200, 150, 8, 80, 1));

    /**
     * B-2 ({@link #BOMBER_ARTICLE}) and GBU-57 ({@link #BOMB_ARTICLE}). Game (not physical): +170 altitude over
     * bomb impact (real ~12 km), 12 blocks/tick, turn radius ~690 ({@link #BOMBER_HANDLING}), release ~145 blocks before target;
     * bunker-buster penetrates and detonates underground. Satellite guidance: per-axis miss standard deviation
     * 1.5 blocks. Bomb has no fuel.
     */
    public static final WeaponSpec BUNKER = new WeaponSpec(WeaponType.SirenKind.AIR_RAID, 20, Salvo.gaps(60, 80), new Warhead(false, true, false),
            Launch.BOMBER,
            new Route(() -> IncomingConfig.SERVER.bomberFlightTime, 145, 0, 1.5, 30_000), Tracking.POINT, null, Blast.NONE, true, 0.5f,
            new Airframe(() -> ModEntities.BOMBER.get(), BOMBER_SPEED, BOMBER_SPEED, BOMBER_HANDLING, 170, 30, 0, 8.5, 0, 120 * BOMBER_SPEED, 0, null, 0, 0,
                    BOMBER_NOISE, new Signature(0.15, true), BOMBER_ARTICLE, null),
            new Airframe(() -> ModEntities.BUNKER_BUSTER.get(), BOMBER_SPEED, Math.max(BOMBER_SPEED, BOMB_TERMINAL), null, 0, 12, 0, BombDrop.NOSE, 0, 300 * BOMB_TERMINAL,
                    BombDrop.REACH_PAD, null, 0, 0,
                    BOMB_NOISE, new Signature(0.1, false), BOMB_ARTICLE, BOMB_FALL),
            Munition.single(() -> ModItems.BUNKER_BUSTER.get()), null);

    /**
     * Nuclear ICBM ({@link #ICBM_ARTICLE}): boost only (25 blocks/tick limit, not physical); strike is {@code
     * NuclearStrikes} timer. Boost is LGM-30G Minuteman III first stage ({@link #ICBM_ASCENT}): launch mass 36030
     * kg (79432 lb), first-stage thrust 203158 lb (903.7 kN), USAF Fact Sheet “LGM-30G Minuteman III”
     * (https://www.af.mil/About-Us/Fact-Sheets/Display/Article/104466/lgm-30g-minuteman-iii/); first-stage
     * propellant 20780 kg over 61 s (S. Fetter, “A Ballistic Missile Primer”, Minuteman first-stage table, same
     * stage in Minuteman III, https://gotech.spp.umd.edu/sites/default/files/2019-08/1990-MissilePrimer.pdf).
     * Liftoff 1.56 g, at 10 s 1.82 g: 165 m/s, ~810 m axially. Strictly vertical 3 s (tail clears 25-block silo
     * at ~1.8 s), then a kick toward target heading to 85° above horizon and a gravity turn to ~65° at burnout (61 s).
     * The whole burn is shown (flying outside the world once it leaves the ticking chunks): at the 25 blocks/tick
     * game limit it ends ~22 km up and ~8 km downrange (real ~39 km, ~15 km). Then the scheduled strike flies on.
     * Nuclear detonation (kiloton yield {@code Loadout.Nuke}). No miss: real ICBM miss is hundreds of meters, immaterial with nuclear charge; exact
     * marker detonation matches siren/warning. No impact fuel (warhead).
     */
    public static final WeaponSpec NUKE = new WeaponSpec(WeaponType.SirenKind.NUCLEAR, 0, Salvo.gaps(200, 300), new Warhead(true, false, true),
            Launch.ICBM,
            new Route(null, 0, 0, 0, 0), Tracking.POINT, null, Blast.NONE, false, 0.5f,
            new Airframe(() -> ModEntities.ICBM.get(), 25, 25, null, 0, 12, 0, 9, 0, ICBM_ASCENT.burnTicks() * 25, 0, null, 0, 0,
                    ICBM_NOISE, new Signature(1.0, false), ICBM_ARTICLE, null),
            null, Munition.single(() -> ModItems.ICBM.get()), ICBM_ASCENT);

    /**
     * BM-21 Grad MLRS, 9M22U rocket ({@link #ROCKET_ARTICLE}): unguided ballistic rockets from 40 tubes,
     * half-second launch sequence; no single fire, designator defaults to 12 over 15-block spread. Without nearby
     * shooter, rack 600 blocks from target (game, not physical: real range 5–20.4 km). Game dispersion, not
     * physical: per-axis standard deviation 1% range; 9M22U maximum range 1/130 range, 1/200 direction (Wikipedia
     * Russian “Grad (MLRS)”), no public short-range tables. Charge 6.4 kg explosive.
     * Munition pack covers all 40 tubes (BM-21 reload); salvo spends rounds individually. No impact fuel: motor
     * burns out a second or two after launch rail exit.
     */
    public static final WeaponSpec ROCKET = new WeaponSpec(WeaponType.SirenKind.MISSILE, 8, new Salvo(8, 12, 12, 15, Lanes.NONE), Warhead.CONVENTIONAL,
            Launch.ROCKET,
            new Route(null, 0, 600, 0, 0), Tracking.POINT, LauncherRack.ROCKET, Blast.ROCKET, false, 0.5f,
            new Airframe(() -> ModEntities.ROCKET.get(), 4, 4, null, 0, 4, 0, 1.45, 2, 2400 * 4, 1.5, null, 0, 0,
                    ROCKET_NOISE, new Signature(1.0, false), ROCKET_ARTICLE, ROCKET_FLIGHT),
            null, new Munition(() -> ModItems.GRAD_ROCKETS.get(), LauncherRack.ROCKET.slots()), null);

    /**
     * Lancet-3 loitering munition ({@link #LOITER_ARTICLE}). Game (not physical): ≈115 km/h, catapult
     * (half-second impulse, no flame) to target, orbit 45 blocks above it (real 600–800 m), dive acceleration to
     * 4 blocks/tick; without nearby shooter, afar from 500 blocks. Warhead 3 kg. Operator
     * route up to 15 km (~8 minutes): short-range weapon, half Shahed reach. Camera guidance (operator/own): no
     * miss. No fuel, electric battery motor. Salvo wave ({@link Lanes}, game, not physical): lanes ±32 blocks
     * (spacing 64–96), entry 80, convergence to orbit 150; no lane on direct path shorter than 230 (from arming
     * gate for catapult).
     */
    public static final WeaponSpec LOITER = new WeaponSpec(WeaponType.SirenKind.AIR_RAID, 20, Salvo.gaps(40, 60).inLanes(32, 80, 150), Warhead.CONVENTIONAL,
            Launch.LOITER,
            new Route(null, 0, 500, 0, 15_000), Tracking.CAMERA, LauncherRack.LOITER, Blast.DRONE, false, 0.5f,
            new Airframe(() -> ModEntities.LOITER.get(), 1.6, 4.0, LOITER_HANDLING, 45, 25, 35 / 32.0, 0.87, 4, 2400 * 1.6, 3.0,
                    new LaunchProfile(4, 10, 0.16, 4, -8), 0, 0,
                    LOITER_NOISE, new Signature(0.5, true), LOITER_ARTICLE, null),
            null, Munition.single(() -> ModItems.LANCET.get()), null);
}
