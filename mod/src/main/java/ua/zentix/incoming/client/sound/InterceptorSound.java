package ua.zentix.incoming.client.sound;

import net.minecraft.world.phys.Vec3;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.incoming.defense.InterceptorSpec;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.sound.Noise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.sound.Spectra;
import ua.zentix.incoming.strike.Article;

/**
 * SAM engine uses the same laws as projectile engines ({@link EngineSound}): solid rocket motor sound power is a
 * fraction of jet mechanical power from spec thrust and exhaust velocity ({@link Noise.Rocket}: boost engine
 * during acceleration, sustain afterward); path to ear is {@link Propagation} (spreading, octave air, ground,
 * daytime shadow, background), game volume is {@link Loudness}; audible range follows naturally: while any octave
 * exceeds background. Recordings are its own: a surface-to-air missile's motor ({@code sam.engine}) and launch
 * ({@code sam.launch}), at native speed.
 * <p>
 * Plays as {@link EngineSound.Layer#SAM} in shared engine management ({@link ClientSounds}): path from air-defense
 * tracks ({@link ua.zentix.incoming.client.flight.FlightTracks#interceptors}: entity and server packets), emission
 * time, channels ({@link VoiceBudget}), restart after F3+T and device change, barriers — as for projectiles.
 */
public final class InterceptorSound {
    private static final InterceptorSpec SPEC = InterceptorSpec.SAM;
    /** Boost and sustain engine (game sustain, not physical — {@link InterceptorSpec.Passport#sustain}). */
    static final Noise.Rocket BOOST = rocket(SPEC.passport().boost()), SUSTAIN = rocket(SPEC.passport().sustain());
    /** The pop and the ignition are heard only if their sound reached the ear within this many ticks of them (presentation). */
    static final int IGNITION_HEARD = 10;
    /**
     * presentation: the cold launch's gas pop out of the canister, A-weighted sound power, dBA (est.: louder than the Lancet's 120 dBA
     * pneumatic catapult, {@code WeaponSpec.LOITER_NOISE}: the gas generator throws the 9M96, ~330 kg, out at ~29 m/s, ~140 kJ). Played
     * with the catapult recording ({@code loiter.launch}), a lower voice for the larger tube.
     */
    static final double POP = 130;
    /** Pop recording voice (presentation). */
    static final float POP_VOICE = 0.8f;
    /**
     * Body from spec for the N-wave when missile is supersonic ({@link Booms}: flight scale up to real 9M96 speed).
     * SAM has no airflow layer: recording pitch ({@code reference}) is unnecessary.
     */
    static final Noise.Body BODY = new Noise.Body(SPEC.passport().diameter(), SPEC.passport().length(), Double.NaN, Spectra.BOMB_FALL);

    private InterceptorSound() {}

    private static Noise.Rocket rocket(Article.SolidMotor m) {
        return new Noise.Rocket(m.thrust(), m.exhaust(), Spectra.SAM_ENGINE);
    }

    /** Engine sound power at emission, dB: boost engine during acceleration, sustain afterward; silent before ignition (cold ejection). */
    static double power(Emission e) {
        if (FlightPhase.byId(e.phase()) == FlightPhase.READY) return Noise.SILENT;
        Noise.Rocket motor = FlightPhase.byId(e.phase()).boosterLit() ? BOOST : SUSTAIN;
        return motor.power(FlightPhase.BOOST, e.phaseAge());
    }

    /** Engine volume, pitch and high fraction at the ear from what the listener hears now. */
    static EngineSound.Tone tone(Emission e) {
        double lw = power(e) + e.moving();
        if (lw == Noise.SILENT) return EngineSound.Tone.SILENT;
        Propagation.Path path = e.path(e.distance());
        double[] bands = new double[Propagation.BANDS];
        double level = Propagation.level(lw, Spectra.SAM_ENGINE, path, bands);
        double factor = Loudness.fade(Propagation.margin(bands, e.weather()));
        // Minecraft pitch limit is 0.5…2 (SoundEngine)
        double pitch = Math.max(0.5, Math.min(2, e.doppler()));
        return EngineSound.Tone.of(level, 1, factor, Loudness.Law.FLIGHT, pitch, Emission.highs(lw, Spectra.SAM_ENGINE, path));
    }

    /**
     * A new phase at the ear ({@code prev}: the phase heard before, −1 none). The ejection heard from its start: the canister pop
     * ({@link #POP}). The motor heard from its first ticks (not a missile met mid-flight): the ignition impact, like projectile boosters
     * ({@code EngineSound.launchEvents}): the SAM launch recording ({@code sam.launch}) with volume from full-thrust boost-engine
     * sound power and path to ear.
     */
    static void heard(Emission e, int prev) {
        FlightPhase ph = FlightPhase.byId(e.phase());
        Vec3 at = new Vec3(e.x(), e.y(), e.z());
        if (ph == FlightPhase.READY) {
            if (prev < 0 && e.phaseAge() < IGNITION_HEARD) {
                double[] bands = new double[Propagation.BANDS];
                double level = Propagation.level(POP - Spectra.LOITER_LAUNCH.aWeighting(), Spectra.LOITER_LAUNCH, e.path(e.distance()), bands);
                double v = Loudness.gain(level, Propagation.margin(bands, e.weather()));
                if (v >= VoiceBudget.AUDIBLE) ClientSounds.atEar(ModSounds.LOITER_LAUNCH.get(), at, Loudness.volume(v, Loudness.ENGINE_LUFS), POP_VOICE);
            }
            return;
        }
        if (!ph.boosterLit() || e.phaseAge() >= IGNITION_HEARD) return;
        double[] bands = new double[Propagation.BANDS];
        double level = Propagation.level(BOOST.power(FlightPhase.BOOST, 0), Spectra.SAM_LAUNCH, e.path(e.distance()), bands);
        double v = Loudness.Law.FLIGHT.gain(level, Propagation.margin(bands, e.weather()));
        if (v >= VoiceBudget.AUDIBLE) ClientSounds.launch(ModSounds.SAM_LAUNCH.get(), at, Loudness.motor(v), 1);
    }
}
