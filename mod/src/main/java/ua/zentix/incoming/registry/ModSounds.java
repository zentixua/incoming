package ua.zentix.incoming.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.sounds.SoundEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ua.zentix.incoming.Incoming;

/** Mod sounds. Files and sounds.json are built by tools/build_sounds.py (recordings: SOUND-CREDITS.md; the rest is synthesized). */
public final class ModSounds {
    public static final DeferredRegister<SoundEvent> REGISTER = DeferredRegister.create(Registries.SOUND_EVENT, Incoming.MOD_ID);

    // Loops: client sets volume, pitch and position each tick (Doppler, sound delay).
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_ENGINE = register("drone.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> DRONE_ENGINE_FAR = register("drone.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHAHED_238_ENGINE = register("shahed_238.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> SHAHED_238_ENGINE_FAR = register("shahed_238.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> KH_101_ENGINE = register("kh_101.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> KH_101_ENGINE_FAR = register("kh_101.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_ENGINE = register("missile.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_ENGINE_REAR = register("missile.engine.rear");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_ENGINE_FAR = register("missile.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_DIVE = register("missile.dive");
    public static final DeferredHolder<SoundEvent, SoundEvent> MISSILE_WHISTLE = register("missile.whistle");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMBER_ENGINE = register("bomber.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMBER_ENGINE_FAR = register("bomber.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_FALL = register("bomb.fall");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_FALL_FAR = register("bomb.fall.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_DRILL = register("bomb.drill");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOSTER_ENGINE = register("booster.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> SIREN = register("siren");

    // One-shots (explosions have multiple sounds.json variants; the game chooses randomly).
    public static final DeferredHolder<SoundEvent, SoundEvent> LAUNCH_BOOSTER = register("launch.booster");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOSTER_SEPARATE = register("booster.separate");
    /** SAM motor loop and launch: recordings of surface-to-air missile launches, not the Shahed booster's. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SAM_ENGINE = register("sam.engine"), SAM_LAUNCH = register("sam.launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_LAUNCH = register("rocket.launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> ROCKET_INCOMING = register("rocket.incoming");
    /** Supersonic projectile N-wave: short (dry crack) and long (double boom). */
    public static final DeferredHolder<SoundEvent, SoundEvent> SONIC_CRACK = register("sonic.crack");
    public static final DeferredHolder<SoundEvent, SoundEvent> SONIC_BOOM = register("sonic.boom");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOITER_ENGINE = register("loiter.engine");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOITER_ENGINE_FAR = register("loiter.engine.far");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOITER_DIVE = register("loiter.dive");
    public static final DeferredHolder<SoundEvent, SoundEvent> LOITER_LAUNCH = register("loiter.launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> DEBRIS_FALL = register("debris.fall");
    /** A single debris piece landing: clod or stone, metal weapon part ({@code client.sound.StrikeClatter}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> DEBRIS_LAND = register("debris.land"), DEBRIS_LAND_METAL = register("debris.land_metal");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLAST_FIRE = register("blast.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> BLAST_RUMBLE = register("blast.rumble");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_IMPACT = register("bomb.impact");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_QUAKE = register("bomb.quake");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_DEEP = register("bomb.deep");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_VENT = register("bomb.vent");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOMB_CAVE = register("bomb.cave");
    public static final DeferredHolder<SoundEvent, SoundEvent> DESIGNATOR_LOCK = register("designator.lock");
    /** Empty event: vanilla explosion must be silent — client plays our sound with distance delay. */
    public static final DeferredHolder<SoundEvent, SoundEvent> SILENT = register("silent");

    // Nuclear strike: client sets volume and timbre from listener pressure at front arrival.
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_ALARM = register("nuke.alarm");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_LAUNCH = register("nuke.launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_BOOM_FAR = register("nuke.boom_far");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_WIND = register("nuke.wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_GLASS = register("nuke.glass");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_TINNITUS = register("nuke.tinnitus");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_RAIN = register("nuke.rain");
    // Aftermath: burning-city rumble, wind into the fire, ruin collapses.
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_FIRE = register("nuke.fire");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_FIRE_WIND = register("nuke.fire_wind");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_COLLAPSE = register("nuke.collapse");
    // A flash before its wave (client/nuclear/FlashSounds): the blow, the stopped ears, returning hearing with the cloud's roar.
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_STRIKE = register("nuke.strike");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_HUM = register("nuke.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_ROAR = register("nuke.roar");
    /** Thin voices that tear off the ring as hearing returns, and their echo. */
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_MELT = register("nuke.melt");
    /** The nuclear wave near, far and from very far ({@code client/nuclear/FrontLaw}). */
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_FRONT_NEAR = register("nuke.front_near");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_FRONT_FAR = register("nuke.front_far");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_FRONT_DULL = register("nuke.front_dull");
    /** The ground before that wave ({@code client/nuclear/TremorSounds}): its rumble, the lowest of it and the body; the straight push and the one overhead in a mine; panes and dishes; grit of a ceiling. */
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_TREMBLE_LOW = register("nuke.tremble_low");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_TREMBLE = register("nuke.tremble");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_PUSH = register("nuke.push");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_PUSH_OVER = register("nuke.push_over");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_RATTLE = register("nuke.rattle");
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_CRUMBS = register("nuke.crumbs");
    /** What comes back after a far wave. */
    public static final DeferredHolder<SoundEvent, SoundEvent> NUKE_THUNDER = register("nuke.thunder");
    public static final DeferredHolder<SoundEvent, SoundEvent> GEIGER_CLICK = register("geiger.click");

    // Blackout: substation failure (bang, arc, fading hum), district lights off/on, substation hum and sparks.
    public static final DeferredHolder<SoundEvent, SoundEvent> GRID_FAIL = register("grid.fail");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRID_POWER_DOWN = register("grid.power_down");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRID_POWER_UP = register("grid.power_up");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRID_HUM = register("grid.hum");
    public static final DeferredHolder<SoundEvent, SoundEvent> GRID_SPARK = register("grid.spark");

    // A villager frightened by a nuclear flash (client.nuclear.FrightVoices): the game's own villager files, named in sounds.json.
    public static final DeferredHolder<SoundEvent, SoundEvent> VILLAGER_GASP = register("villager.gasp");
    public static final DeferredHolder<SoundEvent, SoundEvent> VILLAGER_CRY = register("villager.cry");
    public static final DeferredHolder<SoundEvent, SoundEvent> VILLAGER_MURMUR = register("villager.murmur");

    private ModSounds() {}

    private static DeferredHolder<SoundEvent, SoundEvent> register(String name) {
        return REGISTER.register(name, () -> SoundEvent.createVariableRangeEvent(Incoming.id(name)));
    }
}
