package ua.zentix.incoming.client.sound;

import ua.zentix.base.api.Trace;
import ua.zentix.scene.sound.OwnSources;
import ua.zentix.base.api.sound.Outdoor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.Deafness;
import ua.zentix.incoming.client.nuclear.FlashSounds;
import ua.zentix.incoming.client.nuclear.NukePall;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.scene.sound.BlastVoices;
import ua.zentix.scene.sound.Ducking;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelopes;
import ua.zentix.scene.sound.Loud;
import ua.zentix.scene.sound.Loudness;
import ua.zentix.scene.sound.PowerMix;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.scene.sound.SoundPhysicsRates;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.incoming.util.SoundWeather;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import ua.zentix.scene.sound.SoundTrace;

/**
 * Client projectile sound. Each projectile has its own independent set of looping sounds (no shared slots or
 * whistles cutting each other off); {@link EngineSound} computes delay and Doppler.
 * Path comes from {@link FlightTracks}: entity, or server packets while the client has no entity (far away or
 * flying outside the world); the same sound switches between them by UUID. Where sound sinks into background
 * ({@code Hearing}, same calculation as the server), layer volumes are zero: a path sent only for distant visuals
 * occupies no channel.
 * <p>
 * Each tick computes what is heard from each projectile ({@link Emission}) and each layer's volume; only audible
 * layers play (hold an OpenAL channel), at most {@link VoiceBudget#CAP} simultaneously.
 */
public final class ClientSounds {
    /** Nuke channels: four fire-roar loops, wind feeding the fire, tinnitus, two sirens. A front's own ten ({@code NukeSounds.Schedule}) last seconds and come out of the world's reserve, as do the ground's before it ({@code TremorSounds}: five loops, a push, at most 14 crumbs in a mine). */
    static final int NUKE = 4 + 1 + 1 + 2;
    /** What the mod plays beside the shared mix ({@link Ear}). */
    static final BlastVoices.Others OTHERS = new BlastVoices.Others(VoiceBudget.CAP + NUKE, OwnSources.MAX);

    /** Our recordings, channels and law of hearing join the scene's ear. */
    public static void init() {
        Ear.others(OTHERS);
        SoundTrace.of(Incoming.MOD_ID);
        SoundPhysicsRates.ours(Incoming.MOD_ID);
        // engines dip under a loud blast, anyone's
        Ear.loud(DUCK::blast);
        Ear.rumble(ModSounds.BLAST_RUMBLE);
        Envelopes.listen(Stream.of("bomb.impact", "bomb.deep", "bomb.vent", "bomb.cave", "bomb.quake",
                "debris.fall").map(Incoming::id).toList());
        SoundFilters.hearing(new SoundFilters.Hearing() {
            @Override
            public boolean path() {
                return IncomingConfig.CLIENT.soundMuffling.get();
            }

            // distant sounds are duller still in the dust pall after a nuclear wave; of the ears a flash has closed and hurt ones the deeper is heard
            @Override
            public float gain(SoundInstance sound) {
                return FlashSounds.own(sound) ? 1 : Math.min(FlashSounds.gain(sound), Deafness.gain(sound)) * (1 - 0.3f * NukePall.muffle(sound));
            }

            @Override
            public float highs(SoundInstance sound) {
                return FlashSounds.own(sound) ? 1 : Math.min(FlashSounds.highs(sound), Deafness.highs(sound)) * (1 - 0.75f * NukePall.muffle(sound));
            }

            @Override
            public void before(SoundInstance sound) {
                Deafness.before(sound);
            }

            @Override
            public float gain(boolean before) {
                return Math.min(FlashSounds.gain(), Deafness.gain());
            }

            @Override
            public float highs(boolean before) {
                return Math.min(FlashSounds.highs(), Deafness.highs());
            }
        });
    }

    public static void engineLoaded() {
        BlastSounds.engineLoaded();
    }

    private static final Map<UUID, Tracked> TRACKS = new HashMap<>();
    /** Engine mix bus of strike engine layers ({@link #mix}). */
    private static final PowerMix STRIKE_BUS = new PowerMix(), ROCKET_BUS = new PowerMix();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Engines dip under a loud blast. */
    private static final Ducking DUCK = new Ducking(Ducking.ENGINES);
    /** Engine refused a layer a channel (all busy): retry after this many ticks (budget). */
    private static final int RETRY = 10;
    /**
     * Projectile engine fades over this many ticks after the flight's end reaches the ear (a layer without data
     * halves volume per tick), then stops: cutting it at full volume would click; cutting it a tick before the
     * blast front would leave a silent gap before it. Presentation.
     */
    private static final int FADE = 4;

    private ClientSounds() {}

    /** One projectile's sound: path, layers and flight phase already “heard” by the listener (−1 — none yet). */
    private static final class Tracked {
        final FlightTrack track;
        final Occlusion occlusion = new Occlusion();
        final List<Voice> voices;
        /** Has a booster layer: launch one-shots mark phase changes ({@link EngineSound#launchEvents}). */
        final boolean launchEvents;
        int heardPhase = -1;
        /** Projectile sound reached the ear last tick (supersonic: listener is already inside the Mach cone). */
        boolean reached;

        Tracked(FlightTrack track, List<EngineSound.Layer> layers) {
            this.track = track;
            this.voices = layers.stream().map(l -> new Voice(track, occlusion, l)).toList();
            this.launchEvents = layers.contains(EngineSound.Layer.BOOSTER);
        }

        void kill() {
            voices.forEach(Voice::kill);
        }
    }

    /** Projectile sound layer: this tick's state and sound while the layer plays. */
    private static final class Voice {
        final FlightTrack track;
        final Occlusion occlusion;
        final EngineSound.Layer layer;
        /** What is heard from the projectile this tick ({@code null} — no data), and layer volume and pitch. */
        Emission heard;
        EngineSound.Tone tone;
        /** Consecutive ticks the layer has been inaudible. */
        int quiet;
        /** Do not start before this tick: engine refused a channel. */
        long retryAt;
        /** Playing now; {@code null} — holds no channel. */
        EngineSound sound;

        Voice(FlightTrack track, Occlusion occlusion, EngineSound.Layer layer) {
            this.track = track;
            this.occlusion = occlusion;
            this.layer = layer;
        }

        /** What the layer would play alone this tick; its game gain comes from the engine mix ({@link #mixed}). */
        void hear(Emission e) {
            heard = e;
            tone = e == null ? null : layer.tone(track, e);
        }

        /** Weight in its law's engine bus ({@link PowerMix#add}): power × post-mapping factor²; mixed, its share of what is played. */
        double weight;

        /** Game gain {@code gain}: this layer's share of the engine mix, before the channel budget. */
        void mixed(double gain) {
            if (tone != null) tone = tone.mixed(gain);
        }

        /** Play what the mix gave it, × {@code scale} (the bus's share of layers left without a channel). */
        void aim(double scale) {
            if (tone != null && scale != 1) tone = tone.mixed(tone.gain() * scale);
            if (sound != null) sound.aim(heard, tone);
        }

        float gain() {
            return tone == null ? 0 : (float) tone.gain();
        }

        /**
         * Layer plays: sound has not stopped itself and holds an engine channel ({@link #playing}). F3+T and device
         * changes discard all sounds; category slider at zero removes the channel — restart the layer instead of
         * leaving it silent for the rest of the flight.
         */
        boolean live() {
            if (sound != null && (sound.isStopped() || !playing(sound))) kill();
            return sound != null;
        }

        /** Start the layer; engine refused a channel — retry later. */
        void start() {
            SoundManager manager = Minecraft.getInstance().getSoundManager();
            EngineSound s = new EngineSound(track, occlusion, layer);
            s.aim(heard, tone);
            // volume, pitch, position and filter before start: vanilla ticks delayed sound this way before play
            s.tick();
            manager.play(s);
            if (playing(s)) sound = s;
            else retryAt = FlightTracks.now() + RETRY;
            if (sound == null && Trace.on()) Trace.write("flight.sound.refused", heard == null ? null : heard.position(), gain(), 0, "volume asked: %s of %.8s, no channel", layer, track.id);
        }

        void kill() {
            if (sound != null) {
                sound.kill();
                // zero category slider removed the channel: vanilla removes the channel but not the ticking sound (SoundEngine.tickNonPaused),
                // so it would live until engine reset — each move to zero would accumulate one sound per layer
                if (!playing(sound)) Minecraft.getInstance().getSoundManager().soundEngine.tickingSounds.remove(sound);
            }
            sound = null;
        }
    }

    /** Current sound time, client ticks. */
    static double now() {
        return FlightTracks.now();
    }

    /** Once per tick after {@link FlightTracks#tick}: each path's sound layers, volumes, channels. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        BlastSounds.tick();
        Sources.tick();
        if (mc.level == null) {
            reset();
            return;
        }
        // path forgotten or new flight with the same UUID — stop old sound
        Iterator<Tracked> it = TRACKS.values().iterator();
        while (it.hasNext()) {
            Tracked t = it.next();
            if (current(t.track) != t.track) {
                t.kill();
                it.remove();
            }
        }
        // path starts engine sound, not entity: projectiles and SAMs absent on the client too (server packets)
        for (FlightTrack track : FlightTracks.all()) {
            if (!TRACKS.containsKey(track.id)) TRACKS.put(track.id, new Tracked(track, layers(track)));
        }
        for (FlightTrack track : FlightTracks.interceptors()) {
            if (!TRACKS.containsKey(track.id)) TRACKS.put(track.id, new Tracked(track, layers(track)));
        }
        DUCK.tick();
        budget(hear(mc));
    }

    /**
     * Sound holds an engine channel ({@code SoundEngine.instanceToChannel}), not just a start record: {@code isActive}
     * reports “playing” even after a zero category slider removed its channel.
     */
    static boolean playing(SoundInstance s) {
        return Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.containsKey(s);
    }

    /** Engine volume under blasts ({@link Ducking}). */
    static float duck() {
        return DUCK.factor();
    }

    /** What is heard from each projectile this tick: each layer's volume and launch one-shots. */
    private static List<Voice> hear(Minecraft mc) {
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        Entity camera = mc.getCameraEntity();
        Propagation.Weather weather = SoundWeather.of(mc.level);
        List<Voice> voices = new ArrayList<>();
        double tick = now();
        double[] roots = new double[1];
        for (Tracked t : TRACKS.values()) {
            FlightTrack track = t.track;
            // sound has not arrived (or listener outside Mach cone) — no emission time, layers silent
            boolean reached = Acoustics.emissions(track, tick, ear.x, ear.y, ear.z, roots) > 0;
            double te = reached ? roots[0] : Double.NaN;
            if (reached && !t.reached) Booms.reached(track, te, ear, weather);
            t.reached = reached;
            if (track.isDead() && te >= track.deathTick() + FADE) {
                // blast front arrived and engine faded: listener now hears the blast itself
                t.kill();
                continue;
            }
            // no projectile data at this time (exploded or left hearing range) — fade layers without moving source abruptly
            Emission e = track.covers(te) ? Emission.at(track, te, ear, camera != null && camera.getUUID().equals(track.id), weather) : null;
            if (e != null && t.launchEvents && e.phase() != t.heardPhase) {
                EngineSound.launchEvents(track, e, t.heardPhase);
                t.heardPhase = e.phase();
            } else if (e != null && track.weapon == null && e.phase() != t.heardPhase) {
                // SAM: the canister pop and the ignition, each heard if its moment reached the ear (not a missile met mid-flight)
                InterceptorSound.heard(e, t.heardPhase);
                t.heardPhase = e.phase();
            }
            for (Voice v : t.voices) {
                v.hear(e);
                voices.add(v);
            }
        }
        mix(voices);
        return voices;
    }

    /**
     * Engine mix: every audible strike engine layer's real ear power sums and maps once ({@link Loudness.Law#FLIGHT},
     * rocket motors {@link Loudness.Law#ROCKET}), each layer playing its power share ({@link PowerMix}); one projectile alone plays as the law maps it. Mapped layer
     * by layer, a raid's 48 layers summed game powers: 10·lg N dB louder, though the law hears only its fraction of that
     * rise. Masked layers (factor 0) add nothing, as inaudible crater fires. The nuclear strike's ICBM maps alone, as its
     * law was accepted ({@link Loudness.Law#HALF}). The channel budget then plays the loudest shares, and the bus's
     * power left without a channel goes to them ({@link #budget}), as rumble keeps the power of blasts without a voice.
     */
    private static void mix(List<Voice> voices) {
        STRIKE_BUS.clear();
        ROCKET_BUS.clear();
        for (Voice v : voices) {
            EngineSound.Tone t = v.tone;
            PowerMix bus = bus(t);
            v.weight = bus != null && t.factor() > 0 ? bus.add(t.level(), t.factor()) : 0;
        }
        for (Voice v : voices) {
            EngineSound.Tone t = v.tone;
            PowerMix bus = bus(t);
            v.mixed(t == null ? 0 : bus != null ? bus.gain(t.law(), v.weight) : t.gain());
            // from here on its share of what is played: the budget weighs layers of both buses together
            if (v.weight > 0) v.weight = v.tone.gain() * v.tone.gain();
        }
    }

    /** The bus of a layer's law; null: maps alone. */
    private static PowerMix bus(EngineSound.Tone t) {
        return t == null ? null : switch (t.law()) {
            case FLIGHT -> STRIKE_BUS;
            case ROCKET -> ROCKET_BUS;
            default -> null;
        };
    }

    /** Layers selected by {@link VoiceBudget} play: extras release their channels, missing ones start. */
    private static void budget(List<Voice> voices) {
        int n = voices.size();
        float[] gain = new float[n];
        boolean[] live = new boolean[n];
        int[] quiet = new int[n];
        double[] weight = new double[n];
        for (int i = 0; i < n; i++) {
            Voice v = voices.get(i);
            gain[i] = v.gain();
            weight[i] = v.weight;
            live[i] = v.live();
        }
        // audibility is what a layer would play with the bus's power in the layers that can hold a channel
        float[] plays = VoiceBudget.spread(gain, weight, live, VoiceBudget.CAP);
        for (int i = 0; i < n; i++) {
            Voice v = voices.get(i);
            v.quiet = plays[i] >= VoiceBudget.floor(live[i]) ? 0 : v.quiet + 1;
            quiet[i] = v.quiet;
        }
        boolean[] keep = VoiceBudget.select(plays, live, quiet, VoiceBudget.CAP);
        double scale = VoiceBudget.scale(weight, keep);
        if (FlightTracks.now() % 20 == 0 && n > 0 && Trace.on()) VoiceBudget.trace(plays, keep);
        for (int i = 0; i < n; i++) {
            Voice v = voices.get(i);
            v.aim(keep[i] && v.weight > 0 ? scale : 1);
        }
        for (int i = 0; i < n; i++) {
            Voice v = voices.get(i);
            if (live[i]) {
                if (keep[i]) v.sound.keep();
                else v.sound.release();
            } else if (keep[i] && now() >= v.retryAt) {
                v.start();
            }
        }
    }

    /** Projectile sound layers from its entity's client spec (B-2 and its bomb have separate sets); SAM uses its engine. */
    static List<EngineSound.Layer> layers(FlightTrack track) {
        return track.weapon == null ? List.of(EngineSound.Layer.SAM) : ClientWeaponSpec.of(track.weapon).airframe(!track.bomber).layers();
    }

    /** Current path for the same UUID ({@code null} — forgotten): projectile or SAM. */
    private static FlightTrack current(FlightTrack track) {
        return track.weapon == null ? FlightTracks.interceptor(track.id) : FlightTracks.get(track.id);
    }

    /**
     * Currently audible layers: “weapon (path source: e — entity, s — server packets; distance to ear, blocks) layer
     * volume×pitch”, then how many layers hold a channel; for sound debugging in logs.
     */
    public static String describe() {
        StringBuilder sb = new StringBuilder();
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        double[] p = new double[3];
        int live = 0;
        for (Tracked t : TRACKS.values()) {
            StringBuilder layers = new StringBuilder();
            for (Voice v : t.voices) {
                EngineSound s = v.sound;
                if (s == null) continue;
                live++;
                // without the sound the engine substitutes at start (no device), the layer does not play
                // gain relative to reference (Loudness.gain), not file volume: line values do not depend on file mixing
                if (s.getSound() != null && s.loudness() >= VoiceBudget.AUDIBLE) layers.append(String.format(Locale.ROOT, " %s %.2f×%.2f", s.describe(), s.loudness(), s.getPitch()));
            }
            if (layers.isEmpty()) continue;
            t.track.at(t.track.lastTick(), p);
            sb.append(String.format(Locale.ROOT, " %s(%s %.0f)", t.track.weapon == null ? "sam" : t.track.weapon.getSerializedName(), t.track.fromServer() ? "s" : "e",
                    Math.sqrt((p[0] - ear.x) * (p[0] - ear.x) + (p[1] - ear.y) * (p[1] - ear.y) + (p[2] - ear.z) * (p[2] - ear.z)))).append(layers);
        }
        return sb.append(" live=").append(live).toString();
    }

    /** All-clear, replay rewind or world exit: silence everything immediately (including echoes on our own sources). */
    public static void reset() {
        TRACKS.values().forEach(Tracked::kill);
        TRACKS.clear();
        DUCK.reset();
        BlastSounds.reset();
        Sources.reset();
    }

    /** Conventional all-clear: silence cancelled projectiles; remaining ones (nuclear) keep sounding. */
    public static void cancelled(Collection<UUID> projectiles) {
        for (UUID id : projectiles) {
            Tracked t = TRACKS.remove(id);
            if (t != null) t.kill();
        }
    }

    // ---------------------------------------------------------------- one-shots

    /**
     * Sound arriving at the ear “from everywhere at once” — blast-wave impact: volume is independent of distance
     * (set by the caller), but direction is accurate — a point 3 blocks from the ear toward the source.
     * Along the path air absorbs highs; an intervening hill or house muffles ({@link SoundFilters}).
     */
    public static SoundInstance atEar(SoundEvent event, Vec3 source, float volume, float pitch) {
        return atEar(event, source, volume, pitch, SoundSource.AMBIENT);
    }

    /** A launch, like {@link #atEar(SoundEvent, Vec3, float, float)}: near by it is over its file ({@link Loud}), {@code volume} up to {@link Loudness#LIFT}. */
    static void launch(SoundEvent event, Vec3 source, float volume, float pitch) {
        Shot s = (Shot) shot(event, source, volume, pitch, SoundSource.AMBIENT, RANDOM);
        s.most = Loudness.LIFT;
        play(s);
    }

    /**
     * Nuclear impact on the ears: like {@link #atEar}, but controlled by “Master Volume” — it should not get
     * quieter because the player lowered “Ambient”.
     *
     * @return sound handed over
     */
    public static SoundInstance atEarLoud(SoundEvent event, Vec3 source, float volume, float pitch) {
        return atEar(event, source, volume, pitch, SoundSource.MASTER);
    }

    /** Like {@link #atEarLoud(SoundEvent, Vec3, float, float)}, but seed selects recording (terrain echoes repeat it). */
    public static SoundInstance atEarLoud(SoundEvent event, Vec3 source, float volume, float pitch, long seed) {
        SoundInstance s = loudShot(event, source, volume, pitch, seed);
        play(s);
        return s;
    }

    /**
     * Sound {@link #atEarLoud(SoundEvent, Vec3, float, float, long)}, not yet handed to the engine ({@link #start}):
     * anyone awaiting its start sets up waiting before {@code play} (terrain echoes).
     */
    public static SoundInstance loudShot(SoundEvent event, Vec3 source, float volume, float pitch, long seed) {
        return shot(event, source, volume, pitch, SoundSource.MASTER, RandomSource.create(seed));
    }

    /**
     * Sound {@link #atEar(SoundEvent, Vec3, float, float, long)} (seed-selected recording, “Ambient” category), not
     * yet handed to the engine ({@link #start}): anyone awaiting its start sets up waiting before {@code play}.
     */
    public static SoundInstance shot(SoundEvent event, Vec3 source, float volume, float pitch, long seed) {
        return shot(event, source, volume, pitch, SoundSource.AMBIENT, RandomSource.create(seed));
    }

    /** Hand sound to the engine. */
    public static void start(SoundInstance sound) {
        play(sound);
    }

    private static SoundInstance atEar(SoundEvent event, Vec3 source, float volume, float pitch, SoundSource category) {
        return atEar(event, source, volume, pitch, category, RANDOM);
    }

    /**
     * Like {@link #atEar(SoundEvent, Vec3, float, float)}, but seed selects a recording from event variants:
     * perspectives of one blast with the same seed use the same recording (perspective events have equal variant counts).
     */
    public static void atEar(SoundEvent event, Vec3 source, float volume, float pitch, long seed) {
        atEar(event, source, volume, pitch, SoundSource.AMBIENT, RandomSource.create(seed));
    }

    private static SoundInstance atEar(SoundEvent event, Vec3 source, float volume, float pitch, SoundSource category, RandomSource random) {
        SoundInstance s = shot(event, source, volume, pitch, category, random);
        play(s);
        return s;
    }

    private static SoundInstance shot(SoundEvent event, Vec3 source, float volume, float pitch, SoundSource category, RandomSource random) {
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        float open = SoundFilters.open(ear, source.add(0, 1.5, 0));
        float highs = Ear.farAir(ear.distanceTo(source)) * SoundFilters.blockedHighs(open);
        return new Shot(event.getLocation(), category, volume, pitch, random, SoundInstance.Attenuation.NONE, Ear.toward(ear, source), false,
                SoundFilters.blockedGain(open), highs);
    }

    /**
     * Like {@link #atEar(SoundEvent, Vec3, float, float, long)}, but caller supplies the path filter (distant blast:
     * {@link Outdoor} already computed intervening hill, ground, weather): no block ray or own air.
     */
    public static void atEar(SoundEvent event, Vec3 source, float volume, float pitch, long seed, float gain, float highs) {
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        play(new Shot(event.getLocation(), SoundSource.AMBIENT, volume, pitch, RandomSource.create(seed), SoundInstance.Attenuation.NONE,
                Ear.toward(ear, source), false, gain, highs));
    }

    private static void play(SoundInstance sound) {
        Minecraft.getInstance().getSoundManager().play(sound);
    }

    /** One-shot with a path filter (air, barriers). */
    private static final class Shot extends SimpleSoundInstance implements SoundFilters.Muffled, Loud {
        private final float gain, highs;
        private float most = 1;

        Shot(ResourceLocation id, SoundSource category, float volume, float pitch, RandomSource random, Attenuation attenuation, Vec3 at,
             boolean relative, float gain, float highs) {
            super(id, category, volume, pitch, random, false, 0, attenuation, at.x, at.y, at.z, relative);
            this.gain = gain;
            this.highs = highs;
        }

        @Override
        public float most() {
            return most;
        }

        @Override
        public float wide() {
            return Loud.width(volume);
        }

        @Override
        public float lowpassGain() {
            return gain;
        }

        @Override
        public float lowpassHighs() {
            return highs;
        }
    }
}
