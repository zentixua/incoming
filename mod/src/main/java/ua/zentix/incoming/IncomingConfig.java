package ua.zentix.incoming;

import java.util.List;
import net.neoforged.neoforge.common.ModConfigSpec;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.util.Checks;

/**
 * Settings. SERVER is stored in the world (serverconfig/incoming-server.toml), CLIENT per player.
 * Settings screen: standard NeoForge (Mods → Incoming → Configure).
 */
public final class IncomingConfig {
    /** Beyond this distance in blocks, the server sends no distant flights or explosions ({@code visibility.far_range} is capped here). */
    public static final int FAR_RANGE_MAX = (int) ua.zentix.base.api.sound.Exposure.FURTHEST;
    public static final Server SERVER;
    public static final ModConfigSpec SERVER_SPEC;
    public static final Client CLIENT;
    public static final ModConfigSpec CLIENT_SPEC;

    static {
        var server = new ModConfigSpec.Builder().configure(Server::new);
        SERVER = server.getLeft();
        SERVER_SPEC = server.getRight();
        var client = new ModConfigSpec.Builder().configure(Client::new);
        CLIENT = client.getLeft();
        CLIENT_SPEC = client.getRight();
    }

    private IncomingConfig() {}

    /** The one name of a choice on every screen, which its tooltip uses too; the file has the constant's. */
    public static net.minecraft.network.chat.Component shown(String key, Enum<?> value) {
        return net.minecraft.network.chat.Component.translatable("incoming.settings." + key + "." + value.name().toLowerCase(java.util.Locale.ROOT));
    }

    /**
     * Distant nuclear-wave speed in {@link ScalePreset#GAME}, as a fraction of sound speed: not physical — the server
     * has more time for ruins, and the rolling wall is visible. As fast as it can be and still be watched as it comes: at 0.35 it crawled
     * beside the wave of Silo S3E09.
     */
    public static final double GAME_WAVE_SPEED = 0.6;
    /** {@link #GAME_WAVE_SPEED} of older versions: configs still holding one move to the new default ({@code ServerConfigMigration}). */
    public static final java.util.Set<Double> OLD_GAME_WAVE_SPEEDS = java.util.Set.of(0.25, 0.35);

    /**
     * Scale preset (a map-scale setting): flight speed, distant nuclear-wave speed and nuclear radii
     * together. Flight uses our own game model with every preset (Artem's decision, 21.10): the scale changes only speeds
     * and heights ({@code strike.FlightScale}, Artem's decision, 22.10), not maneuvers. Everything at the target stays real.
     */
    public enum ScalePreset {
        /**
         * Game: game flight speeds and heights (scale 0), wave {@link #GAME_WAVE_SPEED} — both not physical, so players can
         * see the approach and wave; radii 1 — real life.
         */
        GAME,
        /** Real life: flight scale 1, wave 1, radii 1. */
        REAL,
        /** Values of {@code scale.flight_speed}, {@code nuclear.wave_speed} and {@code nuclear.effects_scale} as set. */
        CUSTOM;

        /** Flight scale: 0 — game speeds and heights, 1 — real; {@code custom} is the setting's value. */
        public double flight(double custom) {
            return switch (this) {
                case GAME -> 0;
                case REAL -> 1;
                case CUSTOM -> custom;
            };
        }

        /** Distant wave speed, fraction of sound speed; {@code custom} is the setting's value. */
        public double wave(double custom) {
            return switch (this) {
                case GAME -> GAME_WAVE_SPEED;
                case REAL -> 1;
                case CUSTOM -> custom;
            };
        }

        /** Nuclear radius scale; {@code custom} is the setting's value. */
        public double radii(double custom) {
            return this == CUSTOM ? custom : 1;
        }
    }

    public static final class Server {
        /** "Speed" on screen; {@link #speed} is its preset. */
        public final ModConfigSpec.EnumValue<ScalePreset> scalePreset;
        /** What a strike leaves; {@link #leaves} is its preset. The switches under it are always what is in effect. */
        public final ModConfigSpec.EnumValue<Aftermath> aftermath;
        public final Preset<ScalePreset> speed;
        public final Preset<Aftermath> leaves;
        public final ModConfigSpec.DoubleValue flightSpeed;
        public final ModConfigSpec.BooleanValue blockDamage;
        public final ModConfigSpec.BooleanValue shatterGlass;
        public final ModConfigSpec.BooleanValue fire;
        public final ModConfigSpec.BooleanValue debrisStay;
        public final ModConfigSpec.BooleanValue collapse;
        public final ModConfigSpec.BooleanValue earlyWarning;
        public final ModConfigSpec.IntValue maxSalvo;
        public final ModConfigSpec.IntValue maxSpread;
        public final ModConfigSpec.IntValue maxActivePerPlayer;
        public final ModConfigSpec.IntValue aimRange;
        public final ModConfigSpec.IntValue mapRange;
        public final ModConfigSpec.BooleanValue designatorForEveryone;
        public final ModConfigSpec.BooleanValue mapPlayers;
        public final ModConfigSpec.BooleanValue sightRules;
        public final ModConfigSpec.IntValue sightMemory;
        public final ModConfigSpec.BooleanValue launchNearPlayer;
        public final ModConfigSpec.IntValue droneFlightTime;
        public final ModConfigSpec.IntValue missileFlightTime;
        public final ModConfigSpec.IntValue bomberFlightTime;
        public final ModConfigSpec.IntValue loiterTime;
        public final ModConfigSpec.BooleanValue carrierNukes;

        public final ModConfigSpec.BooleanValue nukeEnabled;
        public final ModConfigSpec.BooleanValue nukeOpsOnly;
        public final ModConfigSpec.IntValue nukeDefaultYield;
        public final ModConfigSpec.IntValue nukeMaxYield;
        public final ModConfigSpec.DoubleValue nukeEffectsScale;
        public final ModConfigSpec.DoubleValue nukeWaveSpeed;
        public final ModConfigSpec.BooleanValue nukeBlockDamage;
        public final ModConfigSpec.BooleanValue nukeFires;
        public final ModConfigSpec.BooleanValue nukeTreeFall;
        public final ModConfigSpec.BooleanValue nukeCrater;
        public final ModConfigSpec.BooleanValue nukeFallout;
        public final ModConfigSpec.BooleanValue nukeRadiation;
        public final ModConfigSpec.BooleanValue nukeMobRadiation;
        public final ModConfigSpec.BooleanValue nukeBlackRain;
        public final ModConfigSpec.BooleanValue villagersTakeCover;
        public final ModConfigSpec.IntValue nukeFlightTime;
        public final ModConfigSpec.IntValue nukeLaunchPreparation;
        public final ModConfigSpec.BooleanValue nukeFarZone;
        public final ModConfigSpec.IntValue nukeRuinThreads;
        public final ModConfigSpec.IntValue nukeMaxFires;
        public final ModConfigSpec.IntValue nukeWarningRadius;
        public final ModConfigSpec.IntValue nukeSecondKeyDistance;
        public final ModConfigSpec.IntValue nukeSecondKeyWindow;

        public final ModConfigSpec.BooleanValue gridEnabled;
        public final ModConfigSpec.IntValue gridNodeRadius;
        public final ModConfigSpec.IntValue gridMaxRadius;
        public final ModConfigSpec.DoubleValue gridCascadeSpeed;
        public final ModConfigSpec.DoubleValue gridRestoreHours;
        public final ModConfigSpec.IntValue gridRestoreSpread;
        public final ModConfigSpec.BooleanValue gridNuke;
        public final ModConfigSpec.IntValue workBudgetMs;

        public final ModConfigSpec.IntValue farRange;

        public final ModConfigSpec.IntValue samRails;
        public final ModConfigSpec.IntValue samReloadSeconds;

        /** Preset flight scale: 0 — game speeds and heights, 1 — real ({@code strike.FlightScale}). */
        public double flightSpeed() {
            return scalePreset.get().flight(flightSpeed.get());
        }

        /** Preset distant nuclear-wave speed, fraction of sound speed ({@code nuclear.Detonation#wave}). */
        public double waveSpeed() {
            return scalePreset.get().wave(nukeWaveSpeed.get());
        }

        /** Preset nuclear radius scale (1 — real life). */
        public double effectsScale() {
            return scalePreset.get().radii(nukeEffectsScale.get());
        }

        Server(ModConfigSpec.Builder b) {
            b.translation("incoming.config.scale").push("scale");
            scalePreset = b.comment("How fast everything flies. GAME (default): game flight speeds and heights, full nuclear radii, distant nuclear wave at 0.6 of sound speed.",
                            "REAL: reference flight speeds and heights, full nuclear radii and physical wave timing. Flight and air defense use a game model.",
                            "CUSTOM uses flight_speed, nuclear.wave_speed and nuclear.effects_scale as set; effects_scale below 1 shrinks nuclear effects.")
                    .translation("incoming.config.scale_preset").defineEnum("scale_preset", ScalePreset.GAME);
            flightSpeed = b.comment("Works with scale_preset = CUSTOM. Flight speeds and altitudes: 0 is the game values (not true to life: slower",
                            "and lower, so that the approach is seen within a few hundred blocks), 1 is true to life, in between each weapon",
                            "goes the same share of the way on a log scale. Changes cruise and dive speed, route altitude, B-2 release",
                            "altitude, SAM missile speed and the Grad launch speed (a Grad launched from afar starts further away); turns and climb rates stay game values, the flight time",
                            "settings stay, so a faster weapon starts further away.")
                    .translation("incoming.config.flight_speed").defineInRange("flight_speed", 0.0, 0.0, 1.0);
            b.pop();

            b.translation("incoming.config.world").push("world");
            aftermath = b.comment("What strikes leave in this world. FULL (default): everything. NO_RADIATION: no fallout, radiation, radiation sickness of mobs or black rain. NO_DESTRUCTION:",
                            "neither these nor ruins, craters, broken glass, fires, falls, debris or blackout; players and mobs are still hurt. Each sets block_damage, shatter_glass,",
                            "fire, debris_stay and collapse here, block_damage, fires, tree_fall, crater, fallout, radiation, mob_radiation and black_rain in [nuclear], enabled and",
                            "nuke_blackout in [grid]; change one of them, here or in the game, and this becomes CUSTOM by itself.")
                    .translation("incoming.config.aftermath").defineEnum("aftermath", Aftermath.FULL);
            blockDamage = b.comment("Blasts destroy blocks. Off: they still hurt players and mobs. Nuclear strikes use nuclear.block_damage.")
                    .translation("incoming.config.block_damage").define("block_damage", true);
            shatterGlass = b.comment("The blast wave breaks glass beyond the crater wherever outside air reaches it.")
                    .translation("incoming.config.shatter_glass").define("shatter_glass", true);
            fire = b.comment("Conventional blasts and burning debris start fires.")
                    .translation("incoming.config.fire").define("fire", true);
            debrisStay = b.comment("Ground clods stay as blocks on loose ground. Collapse rubble, pieces of broken walls, large airframe parts and burning debris can also remain. Small chips disperse. Off: debris disappears on landing. Fire still needs fuel.")
                    .translation("incoming.config.debris_stay").define("debris_stay", true);
            collapse = b.comment("What a blast leaves without support falls: storeys above blown-out walls and floors, the roof of a cavity above an underground bomb.")
                    .translation("incoming.config.collapse").define("collapse", true);
            earlyWarning = b.comment("An early-warning network exists in this world: warns players of approaching strikes and nuclear launches.",
                            "Off: only the launching player receives flight data; projectiles, their sounds and SAM radar still work.")
                    .translation("incoming.config.early_warning").define("early_warning", true);
            b.pop();

            b.translation("incoming.config.launch").push("launch");
            maxSalvo = b.comment("Largest number of rounds in one salvo.")
                    .translation("incoming.config.max_salvo").defineInRange("max_salvo", 30, 1, Loadout.MAX_COUNT);
            maxSpread = b.comment("Largest salvo spread, blocks.")
                    .translation("incoming.config.max_spread").defineInRange("max_spread", 150, 0, Loadout.MAX_SPREAD);
            maxActivePerPlayer = b.comment("How many rounds one player may have in progress (in flight and not yet fired in salvos) for a new order",
                            "to be accepted; operators are not limited. 0: no limit.")
                    .translation("incoming.config.max_active_per_player").defineInRange("max_active_per_player", 0, 0, 100_000);
            aimRange = b.comment("Designator binoculars range, blocks.")
                    .translation("incoming.config.aim_range").defineInRange("aim_range", 400, 32, 1024);
            mapRange = b.comment("Range of strikes at a place picked on the targeting map, blocks (horizontal distance from the player).",
                            "The server loads the target area and generates it where nobody has been: the larger the range, the more new terrain.")
                    .translation("incoming.config.map_range").defineInRange("map_range", 10_000, 256, 1_000_000);
            designatorForEveryone = b.comment("The designator works for every player, not only operators (default of the permission node incoming.launch).")
                    .translation("incoming.config.designator_for_everyone").define("designator_for_everyone", true);
            mapPlayers = b.comment("The targeting map shows players in the same dimension (within map_range, except invisible players and spectators):",
                            "teammates (/team or a party mod's team) always, others where they were last seen (with sight_rules) or all of them (without).",
                            "Off: the map does not draw them; they stay targets by name in its right-click menu.")
                    .translation("incoming.config.map_players").define("map_players", true);
            sightRules = b.comment("Spotting: the designator strikes another player or aircraft only if the shooter or their side (/team, FTB Teams, OPAC) sees it now or saw it",
                            "within sight_memory, directly or through their projectile camera; one seen earlier is struck at its last known place.",
                            "The map shows others the same way. /incoming from operators and the console ignores these rules.")
                    .translation("incoming.config.sight_rules").define("sight_rules", true);
            sightMemory = b.comment("How many seconds a player and their team remember a spotted player or aircraft.")
                    .translation("incoming.config.sight_memory").defineInRange("sight_memory", 30, 0, 600);
            launchNearPlayer = b.comment("Shaheds, Lancets, Tomahawks and Grad rockets take off from a mobile launcher near the player who launched them (off: they come in from afar).")
                    .translation("incoming.config.launch_near_player").define("launch_near_player", true);
            droneFlightTime = b.comment("Shahed flight from launch to target, seconds: a detour and an attack run from behind (never shorter than the direct path).")
                    .translation("incoming.config.drone_flight_time").defineInRange("drone_flight_time", 50, 5, 600);
            missileFlightTime = b.comment("Tomahawk, Kh-101 and Shahed-238 flight from launch to target, seconds (never shorter than the direct path).")
                    .translation("incoming.config.missile_flight_time").defineInRange("missile_flight_time", 30, 5, 600);
            bomberFlightTime = b.comment("B-2 approach until bomb release, seconds.")
                    .translation("incoming.config.bomber_flight_time").defineInRange("bomber_flight_time", 40, 5, 600);
            loiterTime = b.comment("How long a Lancet circles over the target before diving, seconds (±20% for each one in a salvo).")
                    .translation("incoming.config.loiter_time").defineInRange("loiter_time", 25, 0, 600);
            b.pop();

            b.translation("incoming.config.nuclear").push("nuclear");
            nukeEnabled = b.comment("Nuclear weapons are available: the ICBM, nuclear warheads and /incoming nuke.")
                    .translation("incoming.config.nuke_enabled").define("enabled", true);
            nukeOpsOnly = b.comment("Only operators and the host of a single-player or LAN world launch nuclear strikes (default of the permission node incoming.nuclear). Off: other players need a second key from a player nearby.")
                    .translation("incoming.config.nuke_ops_only").define("ops_only", true);
            nukeDefaultYield = b.comment("Yield of /incoming nuke without a number, kt (15: a small city-sized blast). On the console the yield is entered in whole kt.")
                    .translation("incoming.config.nuke_default_yield").defineInRange("default_yield", 15, 1, Loadout.Nuke.MAX_YIELD);
            nukeMaxYield = b.comment("Largest yield, kt (up to 1000 = 1 Mt). Ruins of large yields need memory and time: at 1 Mt the zone behind the wave is ruined over tens of minutes.")
                    .translation("incoming.config.nuke_max_yield").defineInRange("max_yield", Loadout.Nuke.DEFAULT_MAX_YIELD, 1, Loadout.Nuke.MAX_YIELD);
            nukeEffectsScale = b.comment("Works with scale.scale_preset = CUSTOM. Scale of all radii: 1.0 is true to life (1 block = 1 m); lower for small worlds.")
                    .translation("incoming.config.nuke_effects_scale").defineInRange("effects_scale", 1.0, 0.005, 1.0);
            nukeWaveSpeed = b.comment("Works with scale.scale_preset = CUSTOM. Speed of the blast wave and its dust wall away from the fireball,",
                            "as a share of the speed of sound (1.0 is true to life, 0.6 is the GAME preset). Lower is not true to life: it",
                            "gives the server more time to build ruins ahead of the wave and lets players watch the wall roll in. Near the",
                            "fireball the wave is always true to life; beyond the dust wall only the sound travels on, at the speed of sound.")
                    .translation("incoming.config.nuke_wave_speed").defineInRange("wave_speed", GAME_WAVE_SPEED, 0.15, 1.0);
            nukeBlockDamage = b.comment("The blast wave destroys buildings and trees. Off: no ruins and no crater.")
                    .translation("incoming.config.nuke_block_damage").define("block_damage", true);
            nukeFires = b.comment("The thermal pulse starts fires. With this and block_damage off the flash leaves no trace on the ground either: grass, plants, snow and walls stay as they are.")
                    .translation("incoming.config.nuke_fires").define("fires", true);
            nukeTreeFall = b.comment("Tree trunks fall whole, away from ground zero.")
                    .translation("incoming.config.nuke_tree_fall").define("tree_fall", true);
            nukeCrater = b.comment("A ground burst digs a crater.")
                    .translation("incoming.config.nuke_crater").define("crater", true);
            nukeFallout = b.comment("Radioactive fallout: the trail downwind of a ground burst and what black rain washes down after any burst.")
                    .translation("incoming.config.nuke_fallout").define("fallout", true);
            nukeRadiation = b.comment("Radiation dose and radiation sickness for players.")
                    .translation("incoming.config.nuke_radiation").define("radiation", true);
            nukeMobRadiation = b.comment("Radiation dose and sickness for mobs (except the undead): a dose at the burst and in the fallout trail,",
                            "sickness in the same stages as players. Off: prompt radiation kills mobs at once (from 1000 rem) or takes",
                            "half their health (from 400 rem), and fallout does not affect them.")
                    .translation("incoming.config.nuke_mob_radiation").define("mob_radiation", true);
            nukeBlackRain = b.comment("Black rain: smoke from a nuclear firestorm rains out downwind. It washes a little radioactivity to the ground",
                            "and contaminates skin and clothes until washed off with water. Off: no black rain at all.",
                            "Applies to new detonations.")
                    .translation("incoming.config.nuke_black_rain").define("black_rain", true);
            villagersTakeCover = b.comment("Villagers and wandering traders who see a nuclear flash run to hide in the nearest house and stay there until the blast",
                            "wave has passed and a little longer. Off: they run away from the flash.")
                    .translation("incoming.config.villagers_take_cover").define("villagers_take_cover", true);
            nukeFlightTime = b.comment("ICBM flight from launch to detonation, ticks (about 30 minutes in reality). A non-operator strike takes at least 1800 (90 s of alarm).")
                    .translation("incoming.config.nuke_flight_time").defineInRange("flight_time", 1800, 200, 72_000);
            nukeLaunchPreparation = b.comment("ICBM preparation before lift-off, seconds for each tenfold yield above 15 kt, when the order does not set its own time.",
                            "110: none up to 15 kt, 90 s at 100 kt, 200 s at 1 Mt. The flight comes after it. 0: launch at once at any yield.")
                    .translation("incoming.config.nuke_launch_preparation")
                    .defineInRange("launch_preparation", ua.zentix.incoming.strike.LaunchPreparation.DEFAULT_PER_DECADE, 0, 3600);
            nukeFarZone = b.comment("When players use Distant Horizons: the heavy-damage zone that is not fully generated on disk (the edge of the explored",
                            "world) is generated in the background behind the wave (at most two 5×5 squares at a time), so the ruins are",
                            "visible from afar at once. Off: ruins appear there only when a player gets there.")
                    .comment("Existing final-block chunks throughout the ruin zone are always settled in the background, independently of this setting.")
                    .translation("incoming.config.nuke_far_zone").define("far_zone", true);
            nukeRuinThreads = b.comment("How many background threads build ruin plans (breaks, collapse and fill from chunk snapshots, parsing chunks",
                            "from disk). 0: automatic, all cores but three (server thread, rendering, world I/O and generation;", "on a dedicated server all but two), at least one. The mod adjusts how many of them work",
                            "to the server tick. The server thread only snapshots chunks and places finished ruins.")
                    .translation("incoming.config.nuke_ruin_threads").defineInRange("ruin_threads", 0, 0, 256);
            nukeMaxFires = b.comment("Largest number of fires from one detonation that burn on after the blast wave (the flash also lights the ones the wave blows out).")
                    .translation("incoming.config.nuke_max_fires").defineInRange("fires_per_detonation", 20_000, 0, 100_000);
            nukeWarningRadius = b.comment("Players within this many blocks of the target hear the nuclear alarm.")
                    .translation("incoming.config.nuke_warning_radius").defineInRange("warning_radius", 20_000, 100, 1_000_000);
            nukeSecondKeyDistance = b.comment("A nuclear strike by a non-operator (ops_only = false) needs a second key: another player within this many blocks",
                            "of the launching player presses their Second key. Alone online: no key needed.")
                    .translation("incoming.config.nuke_second_key_distance").defineInRange("second_key_distance", 16, 2, 128);
            nukeSecondKeyWindow = b.comment("How many seconds to wait for the second key; without it there is no launch and the munitions are returned.")
                    .translation("incoming.config.nuke_second_key_window").defineInRange("second_key_window", 30, 5, 300);
            carrierNukes = b.comment("A nuclear warhead on the Tomahawk and the B-2 bomb as well as the ICBM.")
                    .translation("incoming.config.carrier_nukes").define("carrier_nukes", true);
            b.pop();

            b.translation("incoming.config.grid").push("grid");
            gridEnabled = b.comment("Blackout: a strike on a substation cuts power to its area, and electric lights go out district by district.",
                            "Torches, candles, campfires and furnaces keep burning: they are not on the grid.")
                    .translation("incoming.config.grid_enabled").define("enabled", true);
            gridNodeRadius = b.comment("Radius of the area a substation powers, blocks.")
                    .translation("incoming.config.grid_node_radius").defineInRange("node_radius", 512, 16, 4096);
            gridMaxRadius = b.comment("Largest radius of one substation or command outage, blocks. A nuclear strike darkens its whole damage reach (at most 16384 blocks).")
                    .translation("incoming.config.grid_max_radius").defineInRange("max_radius", 4096, 64, 16_384);
            gridCascadeSpeed = b.comment("How fast the outage spreads from the substation across districts, blocks per second.")
                    .translation("incoming.config.grid_cascade_speed").defineInRange("cascade_speed", 60.0, 1.0, 10_000.0);
            gridRestoreHours = b.comment("Game hours until power starts coming back after a substation is knocked out, counted in real time until the strike's cloud stops rising and its crater fuel burns out (0: only with /incoming grid restore); after a nuclear strike power returns by the damage.",
                            "Hours of the world's day: 50 seconds each under a vanilla day, real hours with a mod that makes days 24 hours long; sleep brings power back sooner.")
                    .translation("incoming.config.grid_restore_hours").defineInRange("restore_hours", 18.0, 0.0, 12_096.0);
            gridRestoreSpread = b.comment("How long power takes to return to every district, in random order, counted on the world's day like restore_hours.",
                            "Each unit is 72 seconds of the world's day (90 is 1 h 48 min): one real second under a vanilla day, 72 real seconds with a mod that makes days 24 hours long; sleep brings it sooner.")
                    .translation("incoming.config.grid_restore_spread").defineInRange("restore_spread_seconds", 90, 0, 3600);
            gridNuke = b.comment("Nuclear blackout requires grid.enabled and works without a substation, over the strike's whole damage reach (glass or burns, at most 16384 blocks).")
                    .translation("incoming.config.grid_nuke").define("nuke_blackout", true);
            b.pop();

            b.translation("incoming.config.performance").push("performance");
            workBudgetMs = b.comment("At most how many milliseconds of each tick the server spends on the mod's heavy work in total (5–45):",
                            "strike destruction first, then the nuke (building ruins ahead while an ICBM flies takes at most 4/15 of the",
                            "budget), then blackout lights (at most 2/15; the nuke leaves them that while they have work). The full budget",
                            "comes only from time left free in the tick: a server behind schedule gets 2 ms for each of the three, and",
                            "6 ms more for nuclear ruins in a player's view. More: salvo damage and nuclear ruins appear sooner; less: a",
                            "steadier tick, craters and ruins take longer to finish.")
                    .translation("incoming.config.work_budget").defineInRange("work_ms_per_tick", 30, 5, 45);
            b.pop();

            b.translation("incoming.config.visibility").push("visibility");
            farRange = b.comment("How far players see and hear projectiles in flight (horizontally, at any altitude) and conventional blasts, blocks. Beyond render distance they show",
                            "as a model (a dot when smaller than a couple of pixels), flame, trail, fireball and smoke column; sound arrives with",
                            "the speed-of-sound delay. Haze hides them anyway further out; a lower value sends fewer packets to players.",
                            "A blast is also sent as far as its sound carries on a quiet night, which depends on its charge, up to " + FAR_RANGE_MAX + " blocks.")
                    .translation("incoming.config.far_range").defineInRange("far_range", 8000, 640, FAR_RANGE_MAX);
            b.pop();

            b.translation("incoming.config.air_defense").push("air_defense");
            samRails = b.comment("How many missiles stand on the SAM rails ready to fire.")
                    .translation("incoming.config.sam_rails").defineInRange("rails", 4, 1, 16);
            samReloadSeconds = b.comment("Seconds to put the next missile from the SAM stock on a free rail.")
                    .translation("incoming.config.sam_reload").defineInRange("reload_seconds", 8, 0, 600);
            b.pop();

            speed = new Preset<>(scalePreset, ScalePreset.CUSTOM, true).over(flightSpeed, p -> p.flight(0)).over(nukeWaveSpeed, p -> p.wave(0)).over(nukeEffectsScale, p -> p.radii(0));
            leaves = new Preset<>(aftermath, Aftermath.CUSTOM, false);
            for (var v : List.of(blockDamage, shatterGlass, fire, debrisStay, collapse, nukeBlockDamage, nukeFires, nukeTreeFall, nukeCrater, gridEnabled, gridNuke)) leaves.over(v, a -> a.destruction);
            for (var v : List.of(nukeFallout, nukeRadiation, nukeMobRadiation, nukeBlackRain)) leaves.over(v, a -> a.radiation);
        }
    }

    public static final class Client {
        /** The style: {@link #style} is its preset; nobody else asks it, the settings under it are always what is in effect. */
        public final ModConfigSpec.EnumValue<Atmosphere> atmosphere;
        public final Preset<Atmosphere> style;
        /** The parts of a nuclear flash's scene ({@code NukeMoment}): the dull double blow, deafness until the reveal, the cloud's roar and the hush before the wave, a wide haze. */
        public final ModConfigSpec.BooleanValue flashStrike, flashDeafness, mushroomRoar, wideHaze;
        /** The arm before the eyes, and the eyelids. */
        public final ModConfigSpec.EnumValue<Atmosphere.Length> flashHand, flashEyes;
        public final ModConfigSpec.DoubleValue cameraShake, flash, screenEffects, groundTremor;
        public final ModConfigSpec.BooleanValue nukeTinnitus;
        /** The scene's parts in the order of their page: whether the effect is in the game, so that the screens show the switch. */
        private final java.util.Map<ModConfigSpec.ConfigValue<?>, Boolean> scene = new java.util.LinkedHashMap<>();
        public final ModConfigSpec.BooleanValue hud;
        public final ModConfigSpec.BooleanValue autoCamera;
        public final ModConfigSpec.DoubleValue zoom;
        public final ModConfigSpec.EnumValue<EffectsQuality> effectsQuality;
        public final ModConfigSpec.EnumValue<Glow> glow;
        public final ModConfigSpec.BooleanValue mobFlashPose, mobFlashVoices;
        public final ModConfigSpec.BooleanValue ballShadows;
        public final ModConfigSpec.BooleanValue soundMuffling;
        public final ModConfigSpec.BooleanValue mapPrefetch;
        public final ModConfigSpec.BooleanValue blastEffects;
        public final ModConfigSpec.ConfigValue<List<? extends String>> shownHints;

        /**
         * The one effects setting ({@code ClientConfigMigration} folds the former {@code nuke_dust_quality} and {@code bloom}
         * into it): the volumes' detail (every strike's and detonation's smoke and dust) and the glow around fire ({@code FxBloom.Mode}). OFF hides the strikes'
         * smoke and dust, a nuclear wave's dust and its fires' smoke, and the glow, and draws the rest at LOW, the mushroom cloud with it.
         */
        public enum EffectsQuality implements net.neoforged.neoforge.common.TranslatableEnum {
            OFF, LOW, MEDIUM, HIGH;

            @Override
            public net.minecraft.network.chat.Component getTranslatedName() { return shown("effects_quality", this); }
        }

        /**
         * The glow around fire ({@code FxBloom.Mode}): {@code AUTO} follows the effects quality ({@link #of}); the others
         * are the player's own choice, which a file of the former separate {@code bloom} setting carries over
         * ({@code ClientConfigMigration}).
         */
        public enum Glow implements net.neoforged.neoforge.common.TranslatableEnum {
            AUTO, OFF, FAST, FULL;

            @Override
            public net.minecraft.network.chat.Component getTranslatedName() { return shown("glow", this); }

            /** The glow {@code AUTO} gives at effects quality {@code q}: none at OFF, the finer one at HIGH. */
            public static Glow of(EffectsQuality q) {
                return switch (q) {
                    case OFF -> OFF;
                    case LOW, MEDIUM -> FAST;
                    case HIGH -> FULL;
                };
            }
        }

        Client(ModConfigSpec.Builder b) {
            Atmosphere.Row by = Atmosphere.CINEMA.row;
            atmosphere = b.comment("Style: how strikes are shown and heard to you. CINEMA (default): a nuclear flash with the devices of film. LIFE: as a person standing there would",
                            "have it. SOFT: no white or blurred screen, no blocked or ringing ears, hardly a shake. Each sets the settings below that say so; change one of them, here",
                            "or in the game, and this becomes CUSTOM by itself. The strike, its light on the world and its damage are the same in all.")
                    .translation("incoming.config.atmosphere").defineEnum("atmosphere", Atmosphere.CINEMA);
            // the last word of each: its effect is in the game, so the settings show it; the task that brings the effect turns it to true
            flashStrike = part(b.comment("Set by the style (atmosphere). A dull double blow at a nuclear flash.")
                    .translation("incoming.config.flash_strike").define("flash_strike", by.flashStrike()), true);
            flashDeafness = part(b.comment("Set by the style (atmosphere). Deafness and ringing ears from a nuclear flash until the fireball is revealed.")
                    .translation("incoming.config.flash_deafness").define("flash_deafness", by.flashDeafness()), true);
            mushroomRoar = part(b.comment("Set by the style (atmosphere). The roar of the rising mushroom cloud, until it dies away or the blast wave strikes.")
                    .translation("incoming.config.mushroom_roar").define("mushroom_roar", by.mushroomRoar()), true);
            wideHaze = part(b.comment("Set by the style (atmosphere). A wide haze round a nuclear blast.")
                    .translation("incoming.config.wide_haze").define("wide_haze", by.wideHaze()), false);
            flashHand = part(b.comment("Set by the style (atmosphere). An arm before the eyes at a nuclear flash, your own and that of the players you see: OFF, SHORT (a reflex), LONG (until the fireball is revealed).")
                    .translation("incoming.config.flash_hand").defineEnum("flash_hand", by.flashHand()), true);
            flashEyes = part(b.comment("Set by the style (atmosphere). Your eyes shut at a nuclear flash: OFF, SHORT (a blink), LONG (then a slit until the fireball is revealed).")
                    .translation("incoming.config.flash_eyes").defineEnum("flash_eyes", by.flashEyes()), true);
            cameraShake = b.comment("Set by the style (atmosphere). Camera shake strength (0: off). Aim is never disturbed: only the camera shakes.")
                    .translation("incoming.config.camera_shake").defineInRange("camera_shake", by.cameraShake(), 0.0, 2.0);
            flash = b.comment("Set by the style (atmosphere). Brightness of the on-screen explosion flash and of what a nuclear one leaves in the eyes, blind spots included (0: off).")
                    .translation("incoming.config.flash").defineInRange("flash", by.flash(), 0.0, 1.0);
            screenEffects = b.comment("Set by the style (atmosphere). Strength of the blast concussion on screen (0: off): after a blast wave strong enough to stun, the picture blurs,",
                            "loses colour and darkens at the edges for one to three seconds. Also scaled by the vanilla Distortion Effects option.")
                    .translation("incoming.config.screen_effects").defineInRange("screen_effects", by.screenEffects(), 0.0, 1.0);
            hud = b.comment("Show your projectiles in flight and their time to impact.")
                    .translation("incoming.config.hud").define("hud", true);
            autoCamera = b.comment("The projectile camera turns on by itself at every launch: launch from the side, flight from on board, impact (Shift exits).")
                    .translation("incoming.config.auto_camera").define("auto_camera", false);
            zoom = b.comment("Designator binocular zoom.")
                    .translation("incoming.config.zoom").defineInRange("zoom", 4.0, 1.5, 10.0);
            effectsQuality = b.comment("Detail of the mod's effects: the smoke and dust of every strike, the nuclear fireball, mushroom cloud (with the",
                            "water column of a burst on water), the dust of the blast wave and the smoke of its fires, all drawn",
                            "as volumes, and, while glow is AUTO, the glow around fire, fireballs, flashes and rocket flames. OFF / LOW / MEDIUM / HIGH.",
                            "LOW is lighter on a weak graphics card; HIGH is the finest and its glow is finer close to small flames. Each setting",
                            "lowers its own detail (below LOW too) while the volumes take more graphics card time a frame than the setting",
                            "allows, but not while Flashback exports a video.",
                            "OFF leaves no smoke or dust of strikes but thin trails, and of a nuclear blast no dust wave and no smoke of its fires",
                            "(and it does not muffle sounds), no glow around fire while glow is AUTO. Falling ash and fireballs stay; the nuclear fireball,",
                            "the mushroom cloud and its water column stay at LOW.")
                    .translation("incoming.config.effects_quality").defineEnum(ClientConfigMigration.QUALITY, EffectsQuality.MEDIUM);
            glow = b.comment("The glow around fire, fireballs, flashes and rocket flames. AUTO follows the effects quality (none at OFF, finer",
                            "close to small flames at HIGH); OFF / FAST / FULL set it apart from it.")
                    .translation("incoming.config.glow").defineEnum(ClientConfigMigration.GLOW, Glow.AUTO);
            ballShadows = b.comment("The light of a nuclear fireball casts shadows of the land, houses, trees, mobs and players. Costs a little while a nuclear missile is on its way and its fireball shines, nothing at any other time.")
                    .translation("incoming.config.ball_shadows").define("ball_shadows", true);
            nukeTinnitus = b.comment("Set by the style (atmosphere). Hearing damage from a blast wave strong enough to hurt the ears (from about 0.75 psi): muffled hearing and",
                            "ringing ears that recover in real time during the strike's first minutes, then over game hours; from 5 psi torn eardrums, muffled for game weeks or until you die.")
                    .translation("incoming.config.nuke_tinnitus").define("nuke_tinnitus", by.nukeTinnitus());
            mobFlashPose = b.comment("Villagers, witches, illagers and piglins who see a nuclear flash throw their arms before their faces, animals start, and hidden villagers sit low.")
                    .translation("incoming.config.mob_flash_pose").define("mob_flash_pose", true);
            mobFlashVoices = part(b.comment("Set by the style (atmosphere). Villagers and other mobs gasp at a nuclear flash and call out in fright in its first seconds, a few again when the blast wave comes.")
                    .translation("incoming.config.mob_flash_voices").define("mob_flash_voices", by.mobFlashVoices()), true);
            groundTremor = b.comment("Set by the style (atmosphere). How strongly the ground trembles before a nuclear blast wave comes, against life (1; 0: off): the view, dust trickling",
                            "from roofs and mine ceilings, hopping pebbles, the rumble you hear. The shake of the view also follows camera_shake.")
                    .translation("incoming.config.ground_tremor").defineInRange("ground_tremor", by.groundTremor(), 0.0, 3.0);
            soundMuffling = b.comment("Strike sounds lose high tones with distance and are muffled behind hills and walls, with or without Sound Physics Remastered;",
                            "inside the nuclear dust pall, distant sounds are muffled too.")
                    .translation("incoming.config.sound_muffling").define("sound_muffling", true);
            mapPrefetch = b.comment("Terrain of the targeting map around the player is prepared in advance (from Distant Horizons) while a designator",
                            "is in the inventory or the map was opened in this world, so the map opens instantly.")
                    .translation("incoming.config.map_prefetch").define("map_prefetch", true);
            blastEffects = b.comment("Incoming shows and plays its own strike blasts: flash, fireball, smoke, dust, debris, the blast wave, its sound and echo,",
                            "the jolt and hearing loss, and the bunker bomb's impact, ground tremor, gas vent and collapse. Turning this off hides these",
                            "effects but does not make another mod replace them. Only",
                            "this player's picture and sound change: destruction and damage are the server's. Air defence hits and nuclear",
                            "blasts stay Incoming's.")
                    .translation("incoming.config.blast_effects").define("blast_effects", true);
            shownHints = b.comment("First-use hints this client has already shown or whose action the player has used; clear the list to see them again.")
                    .translation("incoming.config.shown_hints").defineListAllowEmpty("shown_hints", List.of(), () -> "", o -> o instanceof String);
            style = new Preset<>(atmosphere, Atmosphere.CUSTOM, false).over(flashStrike, of(Atmosphere.Row::flashStrike)).over(flashDeafness, of(Atmosphere.Row::flashDeafness))
                    .over(mushroomRoar, of(Atmosphere.Row::mushroomRoar)).over(wideHaze, of(Atmosphere.Row::wideHaze)).over(flashHand, of(Atmosphere.Row::flashHand))
                    .over(flashEyes, of(Atmosphere.Row::flashEyes)).over(cameraShake, of(Atmosphere.Row::cameraShake)).over(flash, of(Atmosphere.Row::flash))
                    .over(screenEffects, of(Atmosphere.Row::screenEffects)).over(nukeTinnitus, of(Atmosphere.Row::nukeTinnitus))
                    .over(mobFlashVoices, of(Atmosphere.Row::mobFlashVoices)).over(groundTremor, of(Atmosphere.Row::groundTremor));
        }

        private static <T> java.util.function.Function<Atmosphere, T> of(java.util.function.Function<Atmosphere.Row, T> part) { return a -> part.apply(a.row); }

        private <V extends ModConfigSpec.ConfigValue<?>> V part(V v, boolean shown) {
            scene.put(v, shown);
            return v;
        }

        /** The scene's switches whose effect is in the game. For work on the screens before that, all: {@link Checks#atmosphereAll}. */
        public List<ModConfigSpec.ConfigValue<?>> scene() { return scene.keySet().stream().filter(v -> !hidden(v)).toList(); }

        /** A switch without its effect yet. */
        public boolean hidden(ModConfigSpec.ConfigValue<?> v) { return Boolean.FALSE.equals(scene.get(v)) && !Checks.atmosphereAll; }
    }
}
