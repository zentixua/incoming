package ua.zentix.incoming.client.nuclear;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SelectMusicEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.moment.FlashLaw;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.scene.sound.AmbientLoop;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.scene.sound.SoundFilters;

/**
 * What is heard of a nuclear flash before its wave (presentation, not physical; the devices of the style CINEMA, each by its own switch): the dull blow with the light, deafness with a
 * ring and a hum in it, the roar of the burning cloud, the hush. When and how much is {@link NukeMoment#weights}, how loud that is {@link FlashLaw}. The wave comes at its own time
 * with its own sounds ({@link NukeSounds}).
 * <p>
 * The deafness is the scene's, no injury: it enters what the world is heard with ({@link SoundFilters.Hearing}, set up by {@code ClientSounds}: the deeper of it and the hurt ear), is
 * never told to the server and never enters the dose of {@link Deafness}. All state is one player's: any number of flashes share the voices. Without a flash nothing runs.
 */
public final class FlashSounds {
    /** The ring at its highest, volume of its recording: 34 dB under the blow. */
    static final float RING = 0.126f;
    /** The blow and the roar, volume of their recordings: the wave stands above both. */
    static final float BLOW = 0.93f, ROAR = 1.05f;
    /** Left in the hush: a breath of air, and the rest of the ring. */
    private static final double BREATH = 0.016, RING_LEFT = 0.3;
    /** Ticks between rays that ask how open the ear is, and before a loop the engine refused is tried again. */
    private static final int LOOK = 4, RETRY = 20;
    /** The scene stands still after this many ticks without a step of its age. */
    private static final int STILL = 3;
    /** The hush lets the world go over this share a tick, or the world would be back a moment before the front. */
    private static final double RELEASE = 0.1;
    /** The game's music stays away for this long after the last scene, ticks: until the ears have come back to themselves; no fixed time, for the game starts a track at the end of it. */
    private static final int UNTIL_MUSIC = 20 * 150, UNTIL_MUSIC_MOST = 20 * 300;
    /** Light at the eye from which the music breaks off. */
    private static final double STARTLED = 0.2;

    private static final FlashLaw.Blows BLOWS = new FlashLaw.Blows();
    /** Flashes whose blow has been. */
    private static final Set<Integer> STRUCK = new HashSet<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final Loop HUM = new Loop(() -> new Head(ModSounds.NUKE_HUM.get(), SoundSource.AMBIENT)), TONE = new Loop(() -> new Head(ModSounds.NUKE_TINNITUS.get(), SoundSource.MASTER)),
            AIR = new Loop(() -> new Head(ModSounds.NUKE_WIND.get(), SoundSource.AMBIENT));
    /** The cloud's roar: its body and the fire in it, a take of each to either side of the cloud's middle, so that it fills its part of the sky. */
    private static final Loop[] CLOUD = {cloud(() -> ModSounds.NUKE_ROAR.get(), 0), cloud(() -> ModSounds.NUKE_ROAR.get(), 1), cloud(() -> ModSounds.NUKE_BURN.get(), 0), cloud(() -> ModSounds.NUKE_BURN.get(), 1)};
    /** Half the angle between the two sides, rad. */
    private static final double WIDE = Math.toRadians(50);

    private static Loop cloud(Supplier<SoundEvent> event, int take) { return new Loop(() -> new Air(event.get(), Quarters.seed(2, take))); }

    /** Sounds of the real wave: neither deafness nor hush stand before them. Weak keys; read on the sound thread too. */
    private static final Map<SoundInstance, Boolean> WAVE = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile long waveAt = Long.MIN_VALUE;
    /** What the world is heard with now; exactly 1 outside the scene. */
    private static volatile float gain = 1, highs = 1;
    private static boolean running;
    private static float ring;
    private static double present, clock = Double.NaN, hush, shelter = Double.NaN, wanted = 1, age = Double.NaN;
    private static int look, still, music;

    private FlashSounds() {}

    /** Client tick, after the detonations' own sounds and {@link Deafness}. */
    static void tick() {
        if (music > 0) music--;
        Moment lead = NukeMoment.lead();
        if (lead == null && !running) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        running = true;
        Weights w = NukeMoment.weights();
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        BLOWS.tick();
        // by the detonations' clock, which a tick moves: the moment's own age moves by frames, and those may take many ticks
        double shown = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) shown += a.ticks(0);
        still = shown == clock ? still + 1 : 0;
        clock = shown;
        age = lead == null ? Double.NaN : lead.age();
        // a held or paused show falls silent; a tick or two without a step is only the clock's
        boolean goes = lead != null && still <= STILL;
        if (goes && lead.felt() >= STARTLED && !lead.met() && IncomingConfig.CLIENT.atmosphere.get() != Atmosphere.SOFT) music = Math.max(music, UNTIL_MUSIC + (int) (Math.floorMod(lead.id() * 0x9E3779B9L, 1000) / 1000.0 * (UNTIL_MUSIC_MOST - UNTIL_MUSIC)));
        if (lead != null) shelter(ear, lead.ball());
        for (Shot s : SHOTS) for (Moment m : NukeMoment.all()) if (m.met() && s.until == m.id()) s.cut(6);
        ears(mc, w, goes);
        roar(ear, goes ? FlashLaw.swell(w.roar(), w.power()) : 0);
        SHOTS.removeIf(s -> s.done(mc));
        if (ClientNuclear.DIAG && mc.level.getGameTime() % 10 == 0) Incoming.LOG.info("flashSounds,{}", describe());
        // its wave has passed and all has died away: nothing runs until the next
        if (lead == null && hush == 0 && gain == 1 && highs == 1 && ring == 0 && SHOTS.isEmpty()) reset();
    }

    /** The blow of each flash just seen: with the frame that shows its white, not a tick later ({@link NukeMoment#frame}). */
    static void frame() {
        Weights w = NukeMoment.weights();
        List<Moment> all = NukeMoment.all();
        for (Moment m : all) {
            if (!STRUCK.add(m.id()) || m.age() > 1 || !IncomingConfig.CLIENT.flashStrike.get()) continue;
            running = true;
            shelter(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), m.ball());
            double wave = m.age() + m.untilWave(), v = FlashLaw.blow(w.power(), m.felt(), all.stream().noneMatch(o -> o.age() > m.age()));
            v = BLOWS.admit(v * FlashLaw.before(wave));
            // felt through walls too, duller
            if (v > 0) shot(m, (float) (BLOW * v * (0.6 + 0.4 * shelter)), (float) (0.15 + 0.85 * shelter), FlashLaw.yields(wave));
        }
    }

    /** Deafness, hush, the hum and the ring. */
    private static void ears(Minecraft mc, Weights w, boolean goes) {
        // while the show stands still ({@code /tick freeze}) the world is heard again: it would seem broken
        present = Math.clamp(goes ? present + 0.34 : present - 0.1, 0, 1);
        double cut = present * w.cutOff();
        hush = Math.max(present * w.hush(), hush - RELEASE);
        float g = FlashLaw.gain(cut, hush), h = FlashLaw.highs(cut, hush);
        boolean was = gain < 1 || highs < 1;
        gain = g;
        highs = h;
        if (was || g < 1 || h < 1) playing(mc);
        if (was && g == 1 && h == 1) SoundFilters.restoreLoops();
        double t = Double.isNaN(age) ? 0 : age;
        AIR.play(Vec3.ZERO, Vec3.ZERO, goes ? BREATH * w.hush() : 0, 0.05f, 1);
        HUM.play(Vec3.ZERO, Vec3.ZERO, goes ? w.cutOff() * FlashLaw.hum(t) : 0, 1, 1);
        float own = goes && IncomingConfig.CLIENT.nukeTinnitus.get() ? (float) (RING * Math.max(w.cutOff() * FlashLaw.ring(t), RING_LEFT * w.hush())) : 0;
        // one ring in the head, the louder: while this one sounds it is the one of an earlier close blast too
        ring = own > 0 ? Math.max(own, Deafness.ringing()) : 0;
        TONE.play(Vec3.ZERO, Vec3.ZERO, ring, 1, FlashLaw.ringPitch(t));
    }

    /** The clouds' roar, {@code roar} of its whole volume. */
    private static void roar(Vec3 ear, double roar) {
        double power = 0, t = 0;
        long seed = 0;
        Vec3 from = Vec3.ZERO;
        if (roar > 0) for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            Detonation d = a.d;
            MushroomModel.Shape s = MushroomModel.shape(a.airSeconds(0), d.yieldKt(), d.hobMetres(), d.surface());
            if (s == null || a.discarded) continue;
            Vec3 way = d.burst().subtract(ear);
            double v = FlashLaw.burns(s.t(), d.hobMetres(), d.yieldKt(), d.surface()) * FlashLaw.looms(d.blocks(s.capR()), d.blocks(s.top()), Math.hypot(way.x, way.z));
            if (v <= 0) continue;
            // the oldest leads the unrest: a second cloud joins it without a jump
            if (a.ticks(0) > t) {
                t = a.ticks(0);
                seed = d.seed();
            }
            power += v * v;
            from = from.add(new Vec3(way.x, d.groundY() + d.blocks(s.capY()) - ear.y, way.z).normalize().scale(v * v));
        }
        double v = power <= 0 ? 0 : ROAR * roar * FlashLaw.roar(power, FlashLaw.unrest(t / 20, seed)) * SoundFilters.blockedGain((float) shelter);
        Vec3 way = from.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : from.normalize();
        for (int i = 0; i < CLOUD.length; i++) CLOUD[i].play(ear, ear.add(way.yRot((float) (i % 2 == 0 ? WIDE : -WIDE)).scale(10)), v, SoundFilters.blockedHighs((float) shelter), 1);
    }

    /** How open the ear is toward the {@code ball}: walls round it, by rays. */
    private static void shelter(Vec3 ear, Vec3 ball) {
        if (look-- <= 0) {
            look = LOOK;
            wanted = SoundFilters.pathEffects() ? SoundFilters.openRays(ear, Math.atan2(ball.z - ear.z, ball.x - ear.x)) : 1;
        }
        shelter = Double.isNaN(shelter) ? wanted : shelter + Math.clamp(wanted - shelter, -0.05, 0.05);
    }

    /**
     * Our own sounds that play once keep the filter they started with ({@link SoundFilters#loops} follows all others): while the ears close and open they are
     * followed here, or a long one would stay clear, or dull to its end.
     */
    private static void playing(Minecraft mc) {
        for (SoundInstance s : mc.getSoundManager().soundEngine.instanceToChannel.keySet()) {
            if (!s.isLooping() && !own(s) && s instanceof SoundFilters.Muffled m) SoundFilters.update(s, m.lowpassGain(), m.lowpassHighs());
        }
    }

    // ---------------------------------------------------------------- the game's music

    /** The game's music breaks off at the flash and stays away until the scene is long over; records in a jukebox play on. */
    public static void music(SelectMusicEvent e) {
        if (music > 0 && IncomingConfig.CLIENT.atmosphere.get() != Atmosphere.SOFT) e.overrideMusic(null);
    }

    // ---------------------------------------------------------------- what the world is heard with

    /** Volume left of {@code sound} by the scene; exactly 1 outside it. Called from the sound thread too. */
    public static float gain(SoundInstance sound) {
        float g = gain;
        return g == 1 || clear(sound) ? 1 : g;
    }

    /** Highs left of it. */
    public static float highs(SoundInstance sound) {
        float h = highs;
        return h == 1 || clear(sound) ? 1 : h;
    }

    /** The same for a source of our own; {@code before}: the wave's own front, whole in the tick it comes. */
    public static float gain(boolean before) { return before && waveAt == ClientNuclear.ticked() ? 1 : gain; }

    public static float highs(boolean before) { return before && waveAt == ClientNuclear.ticked() ? 1 : highs; }

    /** {@code sound} is the real wave's, coming now: whole, whatever the scene has left of the world. */
    static void whole(SoundInstance sound) {
        WAVE.put(sound, true);
        waveAt = ClientNuclear.ticked();
    }

    /** Sounds in the head: neither deafness nor hurt ears nor the dust round the head stand before them. */
    public static boolean own(SoundInstance sound) { return sound instanceof Inner; }

    /** Music and records, as {@link Deafness} leaves them. */
    private static boolean apart(SoundInstance sound) { return sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS; }

    /** The roar's weight has deafness and hush in it already. */
    private static boolean clear(SoundInstance sound) { return own(sound) || apart(sound) || sound instanceof Air || WAVE.containsKey(sound); }

    /** The ring sounding here now, a volume: {@link Deafness} leaves its own to it. */
    static float ringing() { return ring; }

    // ---------------------------------------------------------------- end

    /** Silence at once: the world left, death, another dimension, a replay's seek. */
    static void reset() {
        if (!running) return;
        boolean was = gain < 1 || highs < 1;
        gain = highs = 1;
        if (was) SoundFilters.restoreLoops();
        if (was && Minecraft.getInstance().level != null) playing(Minecraft.getInstance());
        running = false;
        ring = 0;
        hush = 0;
        shelter = Double.NaN;
        wanted = 1;
        age = clock = Double.NaN;
        present = 0;
        still = look = 0;
        BLOWS.clear();
        STRUCK.clear();
        HUM.stop();
        TONE.stop();
        AIR.stop();
        for (Loop l : CLOUD) l.stop();
        for (Shot s : SHOTS) s.cut(3);
        SHOTS.clear();
    }

    /** The world is left: its music is another's. */
    static void leave() {
        reset();
        music = 0;
        WAVE.clear();
    }

    static String describe() {
        return String.format(Locale.ROOT, "gain %.3f highs %.3f hum %.2f ring %.3f roar %.2f hush %.2f shelter %.2f shots %d music %d", gain, highs, HUM.volume(), ring, CLOUD[0].volume(), hush, shelter,
                SHOTS.size(), music);
    }

    // ---------------------------------------------------------------- voices

    /** Sounds the listener's mind always hears. */
    private interface Inner {}

    /** One loop of the scene, whatever the number of flashes: started when it has something to say, let go when it has not. */
    private static final class Loop {
        private final Supplier<AmbientLoop> made;
        @Nullable
        private AmbientLoop sound;
        private int wait;

        Loop(Supplier<AmbientLoop> made) { this.made = made; }

        void play(Vec3 ear, Vec3 toward, double volume, float highs, float pitch) {
            Minecraft mc = Minecraft.getInstance();
            if (wait > 0) wait--;
            if (sound != null && !sound.playing()) {
                forget(mc, sound);
                sound = null;
            }
            if (volume <= 0.0005) {
                stop();
                return;
            }
            if (sound == null) {
                AmbientLoop fresh = made.get();
                if (wait > 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0 || mc.options.getSoundSourceVolume(fresh.getSource()) <= 0) return;
                fresh.set(ear, toward, (float) volume, highs, pitch);
                mc.getSoundManager().play(fresh);
                wait = RETRY;
                sound = fresh;
                return;
            }
            sound.set(ear, toward, (float) volume, highs, pitch);
        }

        void stop() {
            if (sound != null) sound.end();
            sound = null;
        }

        float volume() { return sound == null ? 0 : sound.getVolume(); }
    }

    /** A loop in the head: at the listener, whatever the way it looks and moves. */
    private static final class Head extends AmbientLoop implements Inner {
        Head(SoundEvent event, SoundSource source) {
            super(event, source, 1, 0);
            relative = true;
        }
    }

    /** The cloud's roar, from its side of the sky: follows its weight closely. */
    private static final class Air extends AmbientLoop {
        Air(SoundEvent event, long take) { super(event, SoundSource.AMBIENT, 1, take, 0.1f); }
    }

    /** A slider at zero took the sound's channel: the engine goes on ticking it, silent, until it is taken out by hand. */
    private static void forget(Minecraft mc, SoundInstance sound) { mc.getSoundManager().soundEngine.tickingSounds.remove(sound); }

    private static void shot(Moment m, float volume, float highs, boolean yields) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return;
        Shot s = new Shot(m.ball(), volume, highs, yields ? m.id() : -1);
        mc.getSoundManager().play(s);
        // no channel free: the engine has dropped it
        if (mc.getSoundManager().soundEngine.instanceToChannel.containsKey(s)) SHOTS.add(s);
    }

    /** The blow: once, from the ball's side; ends early, never as if cut, when its switch goes off or the wave takes its place. */
    private static final class Shot extends AbstractTickableSoundInstance implements SoundFilters.Muffled, Inner {
        private final Vec3 ball;
        private final float highs;
        /** The detonation whose wave ends it; -1: none. */
        private final int until;
        private float step;

        Shot(Vec3 ball, float volume, float highs, int until) {
            super(ModSounds.NUKE_STRIKE.get(), SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.ball = ball;
            this.volume = volume;
            this.highs = highs;
            this.until = until;
            attenuation = Attenuation.NONE;
            place();
        }

        private void place() {
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), way = ball.subtract(ear).normalize();
            // felt in the whole head, leaning to its side: from above, or one ear alone would hear it
            Vec3 at = ear.add(way.scale(0.4).add(0, 1, 0).normalize().scale(3));
            x = at.x;
            y = at.y;
            z = at.z;
        }

        /** Fade over this many ticks. */
        void cut(int ticks) {
            if (step == 0) step = volume / ticks;
        }

        @Override
        public void tick() {
            place();
            if (!IncomingConfig.CLIENT.flashStrike.get()) cut(3);
            if (step <= 0) return;
            volume = Math.max(0, volume - step);
            if (volume <= 0.001f) stop();
        }

        boolean done(Minecraft mc) {
            if (!isStopped() && mc.getSoundManager().soundEngine.instanceToChannel.containsKey(this)) return false;
            forget(mc, this);
            return true;
        }

        @Override
        public float lowpassGain() { return 1; }

        @Override
        public float lowpassHighs() { return highs; }
    }
}
