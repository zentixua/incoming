package ua.zentix.incoming.client.sound;

import ua.zentix.base.api.Shock;
import ua.zentix.blast.client.BlastMix;
import ua.zentix.blast.client.BlastSound;
import ua.zentix.scene.sound.BlastEchoes;
import ua.zentix.scene.sound.OwnSources;
import ua.zentix.scene.sound.TerrainEcho;
import ua.zentix.scene.sound.EchoMix;
import ua.zentix.base.api.sound.BlastPulse;
import ua.zentix.base.api.sound.Outdoor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.scene.sound.MixedShot;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.AmbientLoop;
import ua.zentix.scene.sound.BlastVoices;
import ua.zentix.scene.sound.Envelope;
import ua.zentix.scene.sound.Mix;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.scene.sound.Rumble;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.util.SoundWeather;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.fx.BlastHit;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.nuclear.Deafness;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.HearingModel;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.incoming.warhead.BunkerImpact;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.client.far.FarBlasts;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * What a blast sounds like at different distances — {@code client.fx.BlastEffects} draws the visuals; its recordings are chosen here.
 * Everything arrives with the front; we set volume ourselves instead of vanilla attenuation; charge comes from the
 * weapon spec ({@link BlastSource}).
 * <ul>
 * <li>closer than {@link Outdoor#NEAR} blocks — perspectives of one recording based on pressure and air at the ear,
 * pitch and duration from charge ({@link BlastMix}), with a low “chest hit”; the impact at the ear where near fades
 * is a model track on our own source ({@link BlastPulse}); terrain echoes are {@link BlastEchoes}; air and barriers
 * muffle highs ({@link SoundFilters});</li>
 * <li>farther — the far perspective via the {@link Outdoor} propagation model ({@link #far}); audible range comes
 * from charge ({@link HearingModel#audibleRangeM}).</li>
 * </ul>
 * The blast seed selects the recording variant ({@code S2C.Blast} packet): each blast sounds different, while its
 * perspectives are one recording. Projectile engines dip under a loud blast ({@link Ducking}). All blast sounds
 * (perspectives, chest hit, impact at the ear, echoes, bomb sounds) go into the one mix of the scene ({@link Ear}).
 */
public final class BlastSounds {
    /**
     * Bomb recording loudness, LUFS (maximum momentary, 0.4 s window; measurement of files built by
     * {@code tools/build_sounds.py}, {@code bunker()}): played by pressure at the ear, like blast perspectives
     * ({@link BlastMix}). For an underground blast, use the louder of two variants: it never plays quieter than required.
     */
    static final double IMPACT_LUFS = -6.4, DEEP_LUFS = -7.7, VENT_LUFS = -11.2, CAVE_LUFS = -9.3, QUAKE_LUFS = -7.7;
    /** Seed for sounds without their own seed (bomb). */
    private static final RandomSource SEEDS = RandomSource.create();

    private static final List<CraterFire> FIRES = new ArrayList<>();
    /** Crater-fire roar summed by quarters around the ear ({@link Quarters}), one loop per quarter, not per fire. */
    private static final Quarters FIRE = new Quarters();
    /** Fire barrier rays follow a tick budget, not every fire every tick ({@link FireRays}). */
    private static final FireRays FIRE_RAYS = new FireRays();
    private static final AmbientLoop[] FIRE_LOOPS = new AmbientLoop[Quarters.N];
    private static final int[] FIRE_RETRY = new int[Quarters.N], FIRE_QUIET = new int[Quarters.N];
    private BlastSounds() {}

    /**
     * Audible blast range under normal conditions (R0 in {@link Outdoor}), blocks: from charge, but no farther than
     * the server sends blasts ({@link IncomingConfig#FAR_RANGE_MAX}).
     */
    public static double range(BlastSource s) {
        return Math.min(IncomingConfig.FAR_RANGE_MAX, HearingModel.audibleRangeM(s.chargeKg()));
    }

    /** The blast as the library's ear takes it; one on the ground gives back its wave. */
    public static BlastMix.Charge charge(BlastSource s) {
        return new BlastMix.Charge(s.chargeKg(), s.surface() ? Shock.GROUND * s.chargeKg() : s.chargeKg(), 1);
    }

    /**
     * Blast beyond {@link Outdoor#NEAR} ({@link BlastSound#far}); for a bomb, a dull thud from underground.
     *
     * @param s      what exploded
     * @param hs     source height above ground, blocks
     * @param ground ground at the blast
     * @param d      distance to the ear, blocks
     * @param z      path difference over the terrain edge, blocks (0 — line of sight)
     * @param seed   blast seed
     * @return what arrived (for the log); {@code null} — no world
     */
    public static Outdoor.@Nullable Heard far(BlastSource s, Vec3 pos, double hs, GroundMaterial ground, double d, double z, long seed) {
        Outdoor.Path way = BlastSound.way(d, z, hs, ground.porosity);
        if (way == null) return null;
        return s.underground() ? BlastSound.far(ModSounds.BOMB_DEEP.get(), atNear(s, DEEP_LUFS), 1, range(s), pos, way, seed) : BlastSound.far(charge(s), pos, way, seed);
    }

    /** {@code SCENARIO blast-sound} line: last conventional blast at the ear and its echoes; empty — no blasts yet. */
    public static String describe() {
        String last = BlastSound.describe();
        return last.isEmpty() ? "" : last + "; " + BlastHit.describe();
    }

    /** Client tick. */
    static void tick() {
        FIRE.clear();
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) FIRES.clear();
        if (!FIRES.isEmpty()) {
            Vec3 ear = ear();
            Propagation.Weather weather = SoundWeather.of(level);
            FIRES.removeIf(fire -> !fire.tick(level, ear, weather));
            FIRE_RAYS.tick(FIRES, ear, SoundFilters.WORLD, FIRE);
        }
        fireLoops();
        StrikeClatter.tick();
    }

    /**
     * Quarter fire-roar loops, once per tick: the fires' summed ear power maps once and each quarter plays its share, highs are
     * power-weighted means; all quarters with a share of the audible sum play ({@link Quarters#plays}: threshold on
     * the sum, not the loop); restart a loop the engine does not hold (every {@code 20} ticks); release after one
     * second without playing; do not start while the “Ambient” slider is zero. Each quarter has its own `blast.fire`
     * variant — loop sounds are incoherent and their powers add as {@link Quarters} computes.
     */
    private static void fireLoops() {
        Minecraft mc = Minecraft.getInstance();
        boolean ambient = mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0;
        Vec3 ear = ear();
        for (int q = 0; q < Quarters.N; q++) {
            if (FIRE_RETRY[q] > 0) FIRE_RETRY[q]--;
            float v = FIRE.volume(q, Sources.BLAST_FIRE.law(), Sources.BLAST_FIRE.fileLufs());
            boolean plays = FIRE.plays(q);
            FIRE_QUIET[q] = plays ? 0 : FIRE_QUIET[q] + 1;
            double az = Quarters.azimuth(q);
            Vec3 toward = ear.add(Math.cos(az) * 10, 0, Math.sin(az) * 10);
            AmbientLoop l = FIRE_LOOPS[q];
            if (l != null && l.playing() && FIRE_QUIET[q] <= Rumble.HOLD) {
                l.set(ear, toward, v, FIRE.highs(q), 1);
                continue;
            }
            if (l != null) l.end();
            FIRE_LOOPS[q] = null;
            if (!plays || !ambient || FIRE_RETRY[q] > 0) continue;
            AmbientLoop fresh = new AmbientLoop(ModSounds.BLAST_FIRE.get(), SoundSource.AMBIENT, 1, Ear.variant(ModSounds.BLAST_FIRE.get(), q));
            fresh.set(ear, toward, v, FIRE.highs(q), 1);
            mc.getSoundManager().play(fresh);
            FIRE_RETRY[q] = 20;
            FIRE_LOOPS[q] = fresh;
        }
    }

    /** Sound engine reloaded: old channels went away with it. */
    static void engineLoaded() {
        java.util.Arrays.fill(FIRE_LOOPS, null);
    }

    /** All-clear, replay rewind, world exit: forget pending echoes ({@link OwnSources#reset} removes their voices). */
    static void reset() {
        StrikeClatter.reset();
        BlastSound.reset();
        Ear.reset();
        FIRES.clear();
        FIRE.clear();
        for (int q = 0; q < FIRE_LOOPS.length; q++) {
            if (FIRE_LOOPS[q] != null) FIRE_LOOPS[q].end();
            FIRE_LOOPS[q] = null;
        }
    }

    /**
     * Bomb exploded underground without breaking through: above ground, the charge fraction that escaped into air
     * ({@code s.chargeKg()}, {@code warhead.BuriedBlast#airShare}) is heard as a dull thud (recording without highs:
     * ground absorbed them), volume from its pressure at the ear. For an underground listener, a rumble within the
     * ground at the same volume.
     *
     * @param underground listener is underground too
     */
    public static void buried(BlastSource s, Vec3 pos, boolean underground) {
        double pa = BlastMix.pressure(charge(s), ear().distanceTo(pos));
        float v = byPressure(pa, underground ? CAVE_LUFS : DEEP_LUFS);
        if (v < Ear.AUDIBLE) return;
        Ear.comes(BlastMix.loudness(pa));
        SoundEvent event = underground ? ModSounds.BOMB_CAVE.get() : ModSounds.BOMB_DEEP.get();
        bomb(event, pos, v, 1);
    }

    /**
     * Bomb entered ground ({@code tntKg} — impact energy, kg TNT, {@code warhead.BunkerImpact}): dull impact with volume
     * from the pressure of the energy fraction sent into air. No crack: the supersonic bomb's N-wave plays during
     * flight ({@link Booms}).
     */
    public static void bunkerImpact(Vec3 pos, double tntKg) {
        float v = byPressure(BlastMix.pressure(charge(BlastSource.air(BunkerImpact.airTnt(tntKg))), ear().distanceTo(pos)), IMPACT_LUFS);
        if (v >= Ear.AUDIBLE) bomb(ModSounds.BOMB_IMPACT.get(), pos, v, 1);
    }

    /** Blast gases escaped through the borehole: vent roar, volume from pressure of charge fraction {@code airKg} released into air. */
    public static void vent(Vec3 pos, double airKg) {
        float v = byPressure(BlastMix.pressure(charge(BlastSource.air(airKg)), ear().distanceTo(pos)), VENT_LUFS);
        if (v >= Ear.AUDIBLE) bomb(ModSounds.BOMB_VENT.get(), pos, v, 1);
    }

    /**
     * Roof above a cavity collapsed ({@code tntKg} — falling rock energy, kg TNT): collapse rumble, volume from the
     * pressure of the fraction sent into air (as for bomb ground impact, {@link BunkerImpact#airTnt}).
     */
    public static void collapse(Vec3 pos, double tntKg) {
        float v = byPressure(BlastMix.pressure(charge(BlastSource.air(BunkerImpact.airTnt(tntKg))), ear().distanceTo(pos)), QUAKE_LUFS);
        if (v >= Ear.AUDIBLE) bomb(ModSounds.BOMB_QUAKE.get(), pos, v, 0.8f);
    }

    /**
     * Volume of a {@code fileLufs} bomb recording for pressure {@code pa} at the ear, before the mix
     * ({@link BlastMix#loudness}): over 1 above the ceiling, like blast layers ({@link BlastMix#at}); the mix factor
     * brings it under.
     */
    static float byPressure(double pa, double fileLufs) {
        return BlastMix.uncapped(BlastMix.loudness(pa) - fileLufs);
    }

    /** Playback volume of a {@code fileLufs} recording for blast {@code s} at the near model's edge ({@link Outdoor#NEAR}). */
    static float atNear(BlastSource s, double fileLufs) {
        return BlastMix.gain(BlastMix.loudness(BlastMix.pressure(charge(s), Outdoor.NEAR)) - fileLufs);
    }

    private static Vec3 ear() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    /** Ground jolt at the listener from the old sourceless packet (old Flashback recordings): full strength. */
    public static void quake() {
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        bomb(ModSounds.BOMB_QUAKE.get(), ear.add(0, -4, 0), 1, 1);
    }

    /**
     * Specific acoustic impedance of air ρ₀c₀, Pa·s/m (1.204 kg/m³ × 343 m/s at 20 °C, table value 413): a flat
     * surface moving at speed v radiates pressure ρ₀c₀·v.
     */
    static final double AIR_IMPEDANCE = ua.zentix.base.api.sound.Air.DENSITY * BlastModel.SOUND_SPEED;

    /**
     * Ground rumble when a ground wave with peak velocity {@code ppvMps}, m/s, reaches the feet: pressure ρ₀c₀·v at
     * the ground under the ear (the surroundings move in phase — radiator much larger than wavelength; (est.)
     * radiation coefficient 1, lower for a tens-of-metres wave on soft ground), volume from pressure at the ear as for blasts.
     */
    public static void quake(double ppvMps) {
        float v = byPressure(rumblePa(ppvMps), QUAKE_LUFS);
        if (v < Ear.AUDIBLE) return;
        Vec3 ear = ear();
        bomb(ModSounds.BOMB_QUAKE.get(), ear.add(0, -4, 0), v, 1);
    }

    /** Ground-rumble pressure, Pa, for ground velocity {@code ppvMps}, m/s. */
    static double rumblePa(double ppvMps) {
        return AIR_IMPEDANCE * Math.max(0, ppvMps);
    }

    /** Bomb sound joins the blast mix as its own blast (each arrival is separate). */
    private static void bomb(SoundEvent event, Vec3 pos, float volume, float pitch) {
        Ear.play(event, pos, volume, pitch, SEEDS.nextLong());
    }

    /**
     * Crater ejecta falls back: {@code kg} of ground from {@code height} m — fall sound power from falling energy
     * ({@link Sources#fall}), audible range from the path to the ear ({@link Sources}).
     */
    public static void debris(Vec3 pos, double kg, double height, float pitch) {
        Sources.play(ModSounds.DEBRIS_FALL.get(), pos, Sources.EJECTA.power(Sources.fall(kg, height, EJECTA_FALL_S, Spectra.DEBRIS_FALL)), pitch,
                BlastSounds::oneShot);
    }

    /**
     * Blast one-shot arriving at the ear with {@code volume} (ejecta fall: volume from source law, {@link Sources})
     * joins the blast mix as its own blast with a budgeted voice ({@link BlastVoices}): in a raid each crater's fall
     * is a separate 2–9 s sound, and bypassing the budget, 300 Shaheds held ~150 channels with it, leaving none for
     * the near impact.
     */
    private static void oneShot(SoundEvent event, Vec3 at, float volume, float pitch) {
        Ear.play(event, at, volume, pitch, SEEDS.nextLong());
    }

    /** Ejecta fall window, s: mean fall power is mgh over this time (est.) (ejecta falls over 1–3 s). */
    static final double EJECTA_FALL_S = 2;

    /** A jump nobody in this dimension saw ({@code CountedJump}): every crater fire's fuel is {@code ticks} older. */
    public static void jump(long ticks) {
        for (CraterFire f : FIRES) f.age(ticks);
    }

    /**
     * Fuel fire in a crater (fire on server blocks, {@code age} ticks since impact): recording loops at native speed;
     * heat release, duration and position come from fuel {@code burn} (flowed or buried — the roar follows it).
     */
    public static void fire(ua.zentix.incoming.client.fx.FuelBurn burn, int age) {
        ClientLevel world = Minecraft.getInstance().level;
        if (world != null && burn.law().watts() > 0) FIRES.add(new CraterFire(burn, world, age));
    }
}
