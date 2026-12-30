package ua.zentix.scene.sound;

import com.google.common.base.Suppliers;
import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.openal.ALC10;
import org.lwjgl.openal.ALC11;
import org.slf4j.Logger;
import ua.zentix.base.Base;

/**
 * The one ear of this client: every blast, fall and blow is heard in one mix ({@link Mix}), whoever makes it: the ceiling applies to the sum, and each has
 * its real share of it. They hold no more channels of the game's engine than {@link BlastVoices} allows; when those run out, the quiet ones go on as a rumble
 * round the ear ({@link Rumble}) with the same power. Client thread.
 */
public final class Ear {
    private static final Logger LOG = LogUtils.getLogger();
    /** Do not start a quieter layer (presentation: −46 dB relative to file, not a hearing threshold). */
    public static final float AUDIBLE = 0.005f;
    /** What a blast too quiet for a voice plays as: four loops, all at {@link #RUMBLE_LUFS}. */
    private static Supplier<SoundEvent> low = Suppliers.memoize(() -> SoundEvent.createVariableRangeEvent(Base.id("rumble")));
    /**
     * Rumble-loop loudness, LUFS (maximum momentary) — {@code RUMBLE_LUFS} in {@code build_sounds.py}: at the ceiling
     * of the world's own sounds, {@link Loudness#BLAST_LUFS} − 2.5: a rumble alone under the mix's ceiling keeps to 2.5 dB below it, where voices
     * have it to themselves ({@link BlastVoices}: the loudest never yields).
     */
    public static final double RUMBLE_LUFS = Loudness.CEILING_LUFS;

    private static long ticks;
    private static DoubleConsumer loud = lufs -> {};
    private static final Mix MIX = new Mix();
    private static final Rumble RUMBLE = new Rumble();
    /** Everything else the game plays makes room for a loud blast ({@link Ducking}). */
    private static final Ducking WORLD = new Ducking(Ducking.WORLD);
    /** {@link #WORLD}'s factor, also read on the sound thread. */
    private static volatile float under = 1;
    private static final BlastVoices VOICES = new BlastVoices(RUMBLE);
    private static BlastVoices.Others others = BlastVoices.Others.NONE;
    /** Rumble loops by quarter; null — silent. */
    private static final RumbleLoop[] LOOPS = new RumbleLoop[Rumble.QUADRANTS];
    private static final int[] LOOP_RETRY = new int[Rumble.QUADRANTS];
    /** Static engine channels OpenAL can provide ({@link BlastVoices#reach}). */
    private static int reach = BlastVoices.reach(BlastVoices.MONO, BlastVoices.STEREO, others);
    /** Blasts whose sound has not actually started: shift the mix to the actual start. */
    private static final List<Late> LATE = new ArrayList<>();

    private record Late(Mix.Blast blast, DoubleSupplier seconds) {}

    private Ear() {}

    /** Channels a mod holds for sounds of its own outside the mix. At setup. */
    public static void others(BlastVoices.Others held) {
        others = held;
        VOICES.others(held);
        device(BlastVoices.MONO, BlastVoices.STEREO);
    }

    /** A mod's own rumble, four loops at {@link #RUMBLE_LUFS}: its players' settings of other sound mods name its sounds. At setup. */
    public static void rumble(Supplier<SoundEvent> own) {
        low = own;
    }

    /** A new blast in the mix, from now: add its layers before they play, the very first tick's volume already counts them. */
    public static Mix.Blast blast() {
        return MIX.blast(ticks);
    }

    /** One recording of a blast; {@code seed} picks the variant, as the sound itself does. */
    public static Mix.Layer layer(SoundEvent event, float volume, float pitch, long seed, Mix.Kind kind) {
        return new Mix.Layer(Envelopes.of(event.getLocation()), Envelopes.energy(event, seed), pitch, volume, kind, 0);
    }

    /** A recording of {@code blast} through the air and walls on its way, not yet played ({@link #play}). */
    public static MixedShot shot(SoundEvent event, Vec3 source, float volume, float pitch, long seed, Mix.Blast blast, Mix.Layer layer) {
        Vec3 ear = ear();
        float open = SoundFilters.open(ear, source.add(0, 1.5, 0));
        return shot(event, source, volume, pitch, seed, SoundFilters.blockedGain(open), farAir(ear.distanceTo(source)) * SoundFilters.blockedHighs(open), blast, layer);
    }

    /** As above, but the caller knows the way: {@code gain} and {@code highs} are what it leaves. */
    public static MixedShot shot(SoundEvent event, Vec3 source, float volume, float pitch, long seed, float gain, float highs, Mix.Blast blast, Mix.Layer layer) {
        return new MixedShot(event, SoundSource.AMBIENT, volume, pitch, RandomSource.create(seed), toward(ear(), source), gain, highs, blast::factor, life(layer));
    }

    /** A blast of one recording, played now. */
    public static void play(SoundEvent event, Vec3 source, float volume, float pitch, long seed) {
        Mix.Blast blast = blast();
        Mix.Layer layer = layer(event, volume, pitch, seed, Mix.Kind.APART);
        blast.add(layer);
        play(blast, List.of(shot(event, source, volume, pitch, seed, blast, layer)), source, pitch, false);
    }

    /**
     * One-shots for {@code blast} (its layers already in the mix) use engine voices if slots exist ({@link BlastVoices});
     * otherwise the blast plays in the rumble ({@link Rumble}); sounds refused by the engine also join rumble immediately.
     * {@code before} marks the wave's own sounds: heard by the ear as it was before the wave ({@link SoundFilters.Hearing#before}).
     */
    public static void play(Mix.Blast blast, List<MixedShot> shots, Vec3 pos, float pitch, boolean before) {
        if (shots.isEmpty()) return;
        Vec3 ear = ear();
        MixedShot loud = shots.get(0);
        for (MixedShot s : shots) if (s.volume0() > loud.volume0()) loud = s;
        // behind a barrier, rumble is as muffled as a voice: filter gain enters power, highs enter the loop filter
        float open = loud.lowpassGain();
        int now = soundTick(), yielded = VOICES.yielded;
        BlastVoices.Voice v = VOICES.admit(blast, shots, now, Math.atan2(pos.z - ear.z, pos.x - ear.x), pitch, open * open, loud.lowpassHighs(), free());
        if (v != null) {
            boolean[] took = new boolean[shots.size()];
            for (int i = 0; i < took.length; i++) {
                MixedShot shot = shots.get(i);
                if (before) SoundFilters.before(shot);
                Minecraft.getInstance().getSoundManager().play(shot);
                took[i] = shot.playing();
            }
            VOICES.started(v, took, now);
        }
        // rumble changed: loops start now; a blast without a voice (all or refused sounds) is heard immediately, not at engine tick
        if (v == null || v.fading() || VOICES.yielded != yielded) rumble(true);
    }

    /**
     * Free static engine channels now: what OpenAL provides ({@link #reach}) minus channels it holds (a stopped sound
     * holds its channel until the sound thread returns it to the pool, {@code ChannelHandle.isStopped}).
     */
    private static int free() {
        int held = 0;
        for (var e : Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.entrySet()) {
            if (e.getValue().isStopped()) continue;
            var sound = e.getKey().getSound();
            if (sound == null || !sound.shouldStream()) held++;
        }
        return reach - held;
    }

    /** Sound-engine tick: clock for blast-voice fade and rumble rise ({@link BlastVoices}, {@link Rumble}). */
    private static int soundTick() {
        return Minecraft.getInstance().getSoundManager().soundEngine.tickCount;
    }

    /** The blast is mixed from the moment its sound really started: {@code seconds} after it was asked for, NaN until that is known. */
    public static void late(Mix.Blast blast, DoubleSupplier seconds) {
        LATE.add(new Late(blast, seconds));
    }

    /** A blast's own clock from now on: it goes on while its echoes wait for the sound they answer, however soon its picture ends. */
    public static OwnSources.Clock clock() {
        long born = ticks;
        return partial -> ticks - born + partial;
    }

    /** Told how loud every blast is as it comes to the ear, LUFS: what else sounds may dip under it. At setup. */
    public static void loud(DoubleConsumer to) {
        loud = to;
    }

    /** A blast of {@code lufs} comes to the ear now. */
    public static void comes(double lufs) {
        WORLD.blast(lufs);
        under = WORLD.factor();
        loud.accept(lufs);
    }

    /**
     * What a loud blast leaves of a sound's volume, 1: all. Ordinary sounds of the game and of other mods: ours take their share in the mix, or are left
     * alone; music, records and voices are in no world.
     */
    static float under(SoundInstance sound) {
        if (under == 1 || sound instanceof SoundFilters.Muffled || SoundPhysicsRates.ours(sound.getLocation())) return 1;
        return switch (sound.getSource()) {
            case MASTER, MUSIC, RECORDS, VOICE -> 1;
            default -> under;
        };
    }

    /** Client tick while the game is not paused. */
    public static void tick() {
        WORLD.tick();
        under = WORLD.factor();
        MIX.at(++ticks);
        LATE.removeIf(l -> {
            double s = l.seconds.getAsDouble();
            if (Double.isNaN(s)) return false;
            l.blast.late(20 * s);
            return true;
        });
        VOICES.prune(soundTick());
        // free-channel reserve for near impact: world used it — quietest own voices yield early (channels return after ticks)
        if (VOICES.reserve(soundTick(), free()) > 0) rumble(true);
        rumble(false);
    }

    /** Another world, a rewound replay: silence. */
    public static void reset() {
        MIX.reset();
        WORLD.reset();
        under = 1;
        LATE.clear();
        VOICES.reset();
        RUMBLE.clear();
        BlastEchoes.reset();
        OwnSources.reset();
        for (int q = 0; q < LOOPS.length; q++) {
            if (LOOPS[q] != null) LOOPS[q].end();
            LOOPS[q] = null;
        }
    }

    /** Sound engine reloaded: voice ceiling follows device sources; old channels went away with it. */
    public static void engineLoaded() {
        OwnSources.engineLoaded();
        java.util.Arrays.fill(LOOPS, null);
        RUMBLE.clear();
        int[] ms = deviceSources();
        if (ms == null) return;
        device(ms[0], ms[1]);
        LOG.info("Blast voices: device {} mono + {} stereo sources, {} engine channels reachable, {} for blast sounds", ms[0], ms[1], reach, VOICES.cap());
    }

    private static void device(int mono, int stereo) {
        VOICES.device(mono, stereo);
        reach = BlastVoices.reach(mono, stereo, others);
    }

    /**
     * Device mono and stereo sources ({@code ALC_MONO_SOURCES}, {@code ALC_STEREO_SOURCES}), used by engine to divide
     * channels ({@code Library.getChannelCount}); unspecified by device — engine default, 30 mono; null — no
     * context yet (load event from engine constructor before {@code Library.init}).
     */
    private static int @Nullable [] deviceSources() {
        try {
            long context = ALC10.alcGetCurrentContext(), device = context == 0 ? 0 : ALC10.alcGetContextsDevice(context);
            if (device == 0) return null;
            int size = ALC10.alcGetInteger(device, ALC10.ALC_ATTRIBUTES_SIZE);
            if (size > 0) {
                int[] attrs = new int[size];
                ALC10.alcGetIntegerv(device, ALC10.ALC_ALL_ATTRIBUTES, attrs);
                int mono = -1, stereo = 0;
                for (int i = 0; i + 1 < size && attrs[i] != 0; i += 2) {
                    if (attrs[i] == ALC11.ALC_MONO_SOURCES) mono = attrs[i + 1];
                    else if (attrs[i] == ALC11.ALC_STEREO_SOURCES) stereo = attrs[i + 1];
                }
                if (mono > 0) return new int[]{mono, stereo};
            }
            return new int[]{30, 0};
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("OpenAL device sources unreadable: {}", e.toString());
            return null;
        }
    }

    /**
     * Quarter rumble loops ({@link Rumble}), once per client tick ({@code now} — immediately when rumble changed):
     * start when their members are audible (with power after the voices fade: the loop must play before a fading
     * voice hands it a share), at the volume of that instant; restart a loop the engine does not hold; release after
     * {@link Rumble#HOLD} ticks without playing; do not start while the “Ambient” slider is zero. Audibility is decided
     * by all rumble ({@link Rumble#plays}), not each loop. The loop then takes volume, pitch and highs itself in its
     * engine tick ({@link RumbleLoop}). Each quarter has its own recording variant — different quarters' noise is incoherent.
     */
    private static void rumble(boolean now) {
        Minecraft mc = Minecraft.getInstance();
        boolean ambient = mc.options.getSoundSourceVolume(SoundSource.AMBIENT) > 0;
        RUMBLE.tick(soundTick());
        float total = Rumble.volume(RUMBLE.potentialTotal(), RUMBLE_LUFS);
        for (int q = 0; q < Rumble.QUADRANTS; q++) {
            if (!now && LOOP_RETRY[q] > 0) LOOP_RETRY[q]--;
            boolean keep = now || RUMBLE.keep(q, total);
            RumbleLoop l = LOOPS[q];
            if (l != null && l.playing() && keep) {
                if (now) l.now();
                continue;
            }
            if (l != null) l.end();
            LOOPS[q] = null;
            if (!RUMBLE.plays(q, total) || !ambient || LOOP_RETRY[q] > 0) continue;
            RumbleLoop fresh = new RumbleLoop(q);
            fresh.aim();
            fresh.prime();
            mc.getSoundManager().play(fresh);
            LOOP_RETRY[q] = 20;
            LOOPS[q] = fresh;
        }
    }

    /**
     * Quarter rumble loop: takes volume, pitch and highs in its own sound-engine tick, the same tick in which blast
     * voices fade (voice — {@code MixedShot.tick}, rumble — here, same clock). If computed in the client tick after
     * it, it would lag by a tick and the voice → rumble transition would lose up to 3.5 dB.
     */
    private static final class RumbleLoop extends AmbientLoop implements Loud {
        private final int q;
        /** Owner released it: fade and go away, no longer taking rumble volume. */
        private boolean released;

        RumbleLoop(int q) {
            super(low.get(), SoundSource.AMBIENT, RUMBLE.pitch(q), variant(low.get(), q), 1);
            this.q = q;
        }

        // with the mix's lift, as the voices it takes over from
        @Override
        public float getVolume() {
            return super.getVolume() * Loudness.LIFT;
        }

        @Override
        public float most() {
            return Loudness.LIFT;
        }

        /** Four of them stand round the ear as it is. */
        @Override
        public float wide() {
            return 0;
        }

        /** Volume, pitch and highs from the rumble now. */
        void aim() {
            Vec3 ear = ear();
            double az = Rumble.azimuth(q);
            set(ear, ear.add(Math.cos(az) * 10, 0, Math.sin(az) * 10), Rumble.volume(RUMBLE.power(q), RUMBLE_LUFS), RUMBLE.highs(q), RUMBLE.pitch(q));
        }

        @Override
        public void tick() {
            if (!released) {
                RUMBLE.tick(soundTick());
                aim();
            }
            super.tick();
        }

        @Override
        public void end() {
            released = true;
            super.end();
        }

        /**
         * Set channel volume now without waiting for the engine tick: a blast with no voice at all plays in the
         * rumble from the instant its voice would have played (as the engine sets volume in its tick: × category slider).
         */
        void now() {
            aim();
            prime();
            var h = Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.get(this);
            if (h == null || getSound() == null) return;
            float v = Math.max(0, Math.min(Loudness.LIFT, getVolume() * Minecraft.getInstance().options.getSoundSourceVolume(SoundSource.AMBIENT)));
            h.execute(ch -> ch.setVolume(v));
        }
    }

    /** Seed with which quarter {@code q}'s loop selects its own {@code event} variant (blast rumble, fire roar). */
    public static long variant(SoundEvent event, int q) {
        WeighedSoundEvents w = Minecraft.getInstance().getSoundManager().getSoundEvent(event.getLocation());
        return Quarters.seed(w == null ? 1 : w.getWeight(), q);
    }

    /**
     * Layer sound lifetime, ticks: recording at its pitch plus margin. Mix sounds tick, and a ticking sound whose
     * channel the engine removed without {@code stop} (“Ambient” slider zero) would otherwise stay in its list.
     */
    public static int life(Mix.Layer layer) {
        return (int) Math.ceil(layer.ticks()) + 20;
    }

    /**
     * Blast voices and rumble: channels held (playing/all, ceiling), voices requested from the engine, accepted and
     * refused, blasts sent straight to rumble and those that yielded slots; quarter rumble-loop volumes.
     */
    public static String describe() {
        StringBuilder sb = new StringBuilder(String.format(Locale.ROOT, "voices %d/%d cap %d requested %d started %d refused %d rumble %d yielded %d loops",
                VOICES.steady(), VOICES.channels(), VOICES.cap(), VOICES.requested, VOICES.started, VOICES.refused, VOICES.toRumble, VOICES.yielded));
        for (int q = 0; q < Rumble.QUADRANTS; q++) sb.append(String.format(Locale.ROOT, " %.2f", Rumble.volume(RUMBLE.potential(q), RUMBLE_LUFS)));
        return sb.toString();
    }

    /** Highs of a rumbling recording that air leaves: distant recordings are already muffled, air adds at most −12 dB. */
    public static float farAir(double d) {
        return Math.max(0.25f, SoundFilters.air(d));
    }

    /** Point 3 blocks from the ear toward the source (if closer, the source itself). */
    public static Vec3 toward(Vec3 ear, Vec3 source) {
        Vec3 dir = source.subtract(ear);
        return dir.lengthSqr() < 9 ? source : ear.add(dir.normalize().scale(3));
    }

    /** Where the player hears from: the eye of the picture, a camera's too. */
    public static Vec3 ear() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }
}
