package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.IncomingConfig.Client.Drama;
import ua.zentix.incoming.client.nuclear.drama.DramaLaw;
import ua.zentix.incoming.client.nuclear.drama.DramaRow;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.scene.sound.AmbientLoop;
import ua.zentix.scene.sound.Quarters;
import ua.zentix.scene.sound.SoundFilters;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * The dramatic mode of a nuclear burst (presentation, not physical; {@code dramatic_mode}, off by default): the strike comes with the flash, the ears go
 * dull as under water and ring, then the burning cloud is heard from afar and the air of the passing wave. The clock of it is {@link DramaRow}, the
 * loudness {@link DramaLaw}; the real wave comes at its own time with its own sound ({@link NukeSounds}).
 * <p>
 * The dullness is the show's, no injury: it enters what the world is heard with ({@link SoundFilters.Hearing}, set up by {@code ClientSounds}: the deeper of it and the hurt ear), is never told
 * to the server and never enters the dose of {@link Deafness}. What belongs to the ear runs on client ticks; what belongs to the cloud and the wave runs on
 * the detonation's own age and falls silent while that stands still. All state is one player's: any number of bursts share the voices.
 */
public final class NukeDrama {
    /** The ring at its highest: 34 dB under the strike, by the loudness of both files. */
    static final float RING = 0.126f;
    /** Ticks between rays that ask how open the ear is, and before a loop the engine refused is tried again. */
    private static final int LOOK = 4, RETRY = 20;
    /** The show stands still after this many ticks without a step of its age. */
    private static final int STILL = 3;

    private static final DramaRow ROW = new DramaRow();
    private static final DramaLaw.Strikes STRIKES = new DramaLaw.Strikes(), PUSHES = new DramaLaw.Strikes();
    /** What each detonation's front and cloud did last tick. */
    private static final Map<ClientNuclear.Active, Watch> WATCHED = new IdentityHashMap<>();
    private static final List<Shot> SHOTS = new ArrayList<>();
    private static final Loop HUM = new Loop(() -> new Head(ModSounds.DRAMA_HUM.get(), SoundSource.AMBIENT)), TONE = new Loop(() -> new Head(ModSounds.NUKE_TINNITUS.get(), SoundSource.MASTER)),
            RUSH = new Loop(() -> new Rush(ModSounds.DRAMA_RUSH.get()));
    /** The cloud's roar: its body and the fire in it, a take of each to either side of the cloud's middle, so that it fills its part of the sky. */
    private static final Loop[] ROAR = {roar(() -> ModSounds.DRAMA_ROAR.get(), 0), roar(() -> ModSounds.DRAMA_ROAR.get(), 1), roar(() -> ModSounds.DRAMA_FIRE.get(), 0), roar(() -> ModSounds.DRAMA_FIRE.get(), 1)};
    /** Half the angle between the two sides, rad. */
    private static final double WIDE = Math.toRadians(50);

    private static Loop roar(Supplier<SoundEvent> event, int take) {
        return new Loop(() -> new Air(event.get(), Quarters.seed(2, take), 0.06f));
    }

    /** Sounds of the real wave, heard through the show's dullness whole. Weak keys; read on the sound thread too. */
    private static final Map<SoundInstance, Boolean> WAVE = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile long waveAt = Long.MIN_VALUE;
    /** What the world is heard with now; exactly 1 outside the show. */
    private static volatile float gain = 1, highs = 1;
    private static boolean running;
    private static float ring;
    /** Seconds since the roar was let in, and how open the ear is to it. */
    private static double roared, shelter = 1, unlit = 1;
    private static int look;
    private static long seed;

    private NukeDrama() {}

    /** One detonation as the ear follows it. */
    private static final class Watch {
        double age = Double.NaN, late = Double.NaN;
        int still;
    }

    // ---------------------------------------------------------------- the flash

    /** A live detonation has just flashed: {@code ClientNuclear.detonation}, in the tick of its white. */
    static void detonation(ClientNuclear.Active a) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !on()) return;
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        Detonation d = a.d;
        double open = d.fluence(ear), light = NukeLight.sample(mc.level, a, ear, 0).fluence();
        double v = DramaLaw.strike(light), wave = d.arrivalTicks(ear.distanceTo(d.burst())) / 20;
        if (v <= 0) return;
        running = true;
        ROW.flash(v, wave);
        double in = open <= 0 ? 0 : light / open, volume = STRIKES.admit(v * DramaLaw.before(wave) * DramaLaw.strikeWalls(in));
        if (ClientNuclear.DIAG) Incoming.LOG.info("nukeDrama,flash,{}", String.format(Locale.ROOT, "light %.3f of %.3f strength %.2f wave %.1f s strike %.2f", light, open, v, wave, volume));
        if (volume > 0 && Drama.STRIKE.on())
            shot(ModSounds.DRAMA_STRIKE.get(), Drama.STRIKE, d.burst(), volume, DramaLaw.strikeHighs(in), DramaLaw.yields(wave) ? a : null);
    }

    static boolean on() {
        return IncomingConfig.CLIENT.dramaticMode.get();
    }

    // ---------------------------------------------------------------- the tick

    /** Client tick, after the detonations' own sounds and {@link Deafness}. */
    static void tick() {
        if (!on()) {
            if (running) reset();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !running && ClientNuclear.detonations().isEmpty()) return;
        running = true;
        STRIKES.tick();
        PUSHES.tick();
        Vec3 ear = mc.gameRenderer.getMainCamera().getPosition();
        air(level, ear);
        ROW.tick();
        ears();
        SHOTS.removeIf(s -> s.done(mc));
        // the last burst is forgotten and its show over: nothing runs until the next
        if (ClientNuclear.detonations().isEmpty() && !ROW.any() && SHOTS.isEmpty()) reset();
        if (ClientNuclear.DIAG && level.getGameTime() % 10 == 0) Incoming.LOG.info("nukeDrama,{}", describe());
    }

    /** The clouds' roar and the waves' passing. */
    private static void air(ClientLevel level, Vec3 ear) {
        List<ClientNuclear.Active> all = ClientNuclear.detonations();
        WATCHED.keySet().removeIf(a -> !all.contains(a));
        double power = 0, loudest = 0;
        Vec3 from = Vec3.ZERO, passing = null;
        DramaLaw.Air rush = null;
        for (ClientNuclear.Active a : all) {
            // a replay is being sought: its old position rings no more
            if (a.discarded) continue;
            Watch w = WATCHED.computeIfAbsent(a, k -> new Watch());
            double age = a.ticks(0);
            w.still = age == w.age ? w.still + 1 : 0;
            w.age = age;
            // a held or paused show falls silent; a tick or two without a step is only the clock's
            if (w.still > STILL) continue;
            Detonation d = a.d;
            Vec3 way = d.burst().subtract(ear);
            double dist = way.length();
            MushroomModel.Shape s = MushroomModel.shape(a.airSeconds(0), d.yieldKt(), d.hobMetres(), d.surface());
            if (s != null) {
                double v = DramaLaw.burns(s.t(), d.hobMetres(), d.yieldKt(), d.surface())
                        * DramaLaw.looms(d.blocks(s.capR()), d.blocks(s.top()), Math.hypot(way.x, way.z));
                if (v > 0 && power == 0 && roared == 0) seed = d.seed();
                power += v * v;
                from = from.add(new Vec3(way.x, d.groundY() + d.blocks(s.capY()) - ear.y, way.z).normalize().scale(v * v));
            }
            if (!a.live) continue;
            double late = (age - d.arrivalTicks(dist)) / 20;
            // the front crossed the ear by itself: a camera set down behind it meets nothing
            boolean met = w.late < 0 && late >= 0 && late - w.late < 0.5;
            w.late = late;
            double turn = DramaLaw.turn(d.positivePhaseSeconds(ear) * d.scale());
            DramaLaw.Air now = DramaLaw.rush(late, turn);
            if (!met && now.volume() <= 0) continue;
            double strength = DramaLaw.wind(d.blastWind(ear));
            if (met) wave(a, d, ear, strength);
            // near the burst the rising rush would lie under the strike itself
            double v = strength * now.volume() * (late < 0 ? DramaRow.smooth(1, 3, d.arrivalTicks(dist) / 20) : 1);
            if (v <= loudest) continue;
            loudest = v;
            rush = new DramaLaw.Air(v, now.highs());
            // the nearest point of the front, on the ground: comes from the burst, passes below, goes on behind
            Vec3 flat = new Vec3(way.x, 0, way.z).normalize();
            double off = Math.clamp(-late * 60, -40, 40);
            passing = ear.add(flat.scale(late > turn ? -8 : off)).add(0, -5, 0);
        }
        shelter(level, ear, from);
        double clear = ROW.open(Drama.EARS.on());
        boolean roars = power > 1e-5 && clear > 0;
        roared = roars ? roared + 0.05 : power > 1e-5 && roared > 0 ? roared : 0;
        double v = roars && Drama.ROAR.on() ? DramaLaw.roar(power, DramaLaw.unrest(roared, seed)) * clear * unlit : 0;
        Vec3 way = from.lengthSqr() < 1e-9 ? new Vec3(0, 1, 0) : from.normalize();
        float gain = SoundFilters.blockedGain((float) shelter), high = SoundFilters.blockedHighs((float) shelter);
        for (int i = 0; i < ROAR.length; i++) ROAR[i].play(ear, ear.add(way.yRot((float) (i % 2 == 0 ? WIDE : -WIDE)).scale(10)), v * gain, high, 1);
        boolean air = rush != null && Drama.WAVE.on();
        RUSH.play(ear, passing == null ? ear : passing, air ? rush.volume() * SoundFilters.blockedGain((float) shelter) * unlit : 0, air ? (float) rush.highs() * high : 1, 1);
    }

    /** The front has reached the ear: the strike makes way for it, the air gives its push, the ears stop for a moment. */
    private static void wave(ClientNuclear.Active a, Detonation d, Vec3 ear, double strength) {
        for (Shot s : SHOTS) if (s.until == a) s.cut(6);
        ROW.cover(strength * unlit);
        double v = strength * unlit * (0.4 + 0.6 * shelter);
        v = PUSHES.admit(v);
        if (v > 0 && Drama.WAVE.on()) shot(ModSounds.DRAMA_PUSH.get(), Drama.WAVE, d.burst(), v, 1, null);
        if (ClientNuclear.DIAG) Incoming.LOG.info("nukeDrama,wave,{}", String.format(Locale.ROOT, "at %.2f s strength %.2f", a.ticks(0) / 20, strength));
    }

    /** How open the ear is toward the clouds: walls round it by rays, and the sky's own reach, none of which gets deep underground. */
    private static void shelter(ClientLevel level, Vec3 ear, Vec3 from) {
        if (look-- <= 0) {
            look = LOOK;
            want = SoundFilters.pathEffects() && from.lengthSqr() > 1e-9 ? SoundFilters.openRays(ear, Math.atan2(from.z, from.x)) : 1;
            wantLit = level.dimensionType().hasSkyLight() ? DramaRow.smooth(0, 8, level.getBrightness(LightLayer.SKY, BlockPos.containing(ear))) : 1;
        }
        shelter += Math.clamp(want - shelter, -0.05, 0.05);
        unlit += Math.clamp(wantLit - unlit, -0.05, 0.05);
    }

    private static double want = 1, wantLit = 1;

    /** The dullness, its hum and the ring. */
    private static void ears() {
        boolean dull = Drama.EARS.on();
        float g = dull ? ROW.gain() : 1, h = dull ? ROW.highs() : 1;
        boolean was = gain < 1 || highs < 1;
        gain = g;
        highs = h;
        if (was || g < 1 || h < 1) shots(Minecraft.getInstance());
        if (was && g == 1 && h == 1) SoundFilters.restoreLoops();
        HUM.play(Vec3.ZERO, Vec3.ZERO, dull ? ROW.hum() : 0, 1, 1);
        float v = Drama.RINGING.on() ? RING * ROW.ring() : 0;
        // one ring in the head, the louder: while the show runs it sounds the real one of a close blast too, and nothing changes voices in the quiet
        ring = Drama.RINGING.on() ? Math.max(v, Deafness.ringing()) : 0;
        TONE.play(Vec3.ZERO, Vec3.ZERO, ring, 1, ROW.ringPitch());
    }

    /**
     * Sounds that play once keep the filter they started with ({@link SoundFilters}: loops alone are followed): while the ears go dull and come back they are
     * followed here, or a long one would stay clear, or dull to its end. With Sound Physics Remastered only ours: the filter it gave the others is not known.
     */
    private static void shots(Minecraft mc) {
        boolean physics = ModList.get().isLoaded("sound_physics_remastered");
        for (SoundInstance s : mc.getSoundManager().soundEngine.instanceToChannel.keySet()) {
            if (s.isLooping() || own(s)) continue;
            if (s instanceof SoundFilters.Muffled m) SoundFilters.update(s, m.lowpassGain(), m.lowpassHighs());
            else if (!physics && !apart(s)) SoundFilters.update(s, 1, 1);
        }
    }

    // ---------------------------------------------------------------- what the world is heard with

    /** Volume left of {@code sound} by the show; exactly 1 outside it. Called from the sound thread too. */
    public static float gain(SoundInstance sound) {
        float g = gain;
        return g == 1 || clear(sound) ? 1 : g;
    }

    /** Highs left of it. */
    public static float highs(SoundInstance sound) {
        float h = highs;
        return h == 1 || clear(sound) ? 1 : h;
    }

    /** The same for a source of our own; {@code before}: the wave's own blow, whole in the tick it comes. */
    public static float gain(boolean before) {
        return before && waveAt == ClientNuclear.ticked() ? 1 : gain;
    }

    public static float highs(boolean before) {
        return before && waveAt == ClientNuclear.ticked() ? 1 : highs;
    }

    /** {@code sound} is the real wave's, coming now: it strikes through the show's dullness. */
    static void whole(SoundInstance sound) {
        if (!running) return;
        WAVE.put(sound, true);
        waveAt = ClientNuclear.ticked();
    }

    /** Sounds in the head or of the show itself: neither its dullness nor hurt ears nor the dust round the head stand before them. */
    public static boolean own(SoundInstance sound) {
        return sound instanceof Inner;
    }

    /** Music and records, as {@link Deafness} leaves them. */
    private static boolean apart(SoundInstance sound) {
        return sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS;
    }

    private static boolean clear(SoundInstance sound) {
        return own(sound) || apart(sound) || sound instanceof Rush || WAVE.containsKey(sound);
    }

    /** The ring the show sounds now, a volume: {@link Deafness} leaves the real one to it. */
    static float ringing() {
        return ring;
    }

    // ---------------------------------------------------------------- end

    /** Silence at once: the world left, death, another dimension, a replay's seek, the mode switched off. */
    static void reset() {
        if (!running) return;
        if (gain < 1 || highs < 1) SoundFilters.restoreLoops();
        boolean was = gain < 1 || highs < 1;
        gain = highs = 1;
        if (was && Minecraft.getInstance().level != null) shots(Minecraft.getInstance());
        running = false;
        ring = 0;
        roared = 0;
        shelter = unlit = want = wantLit = 1;
        ROW.clear();
        STRIKES.clear();
        PUSHES.clear();
        WATCHED.clear();
        WAVE.clear();
        for (Loop l : List.of(HUM, TONE, RUSH)) l.stop();
        for (Loop l : ROAR) l.stop();
        for (Shot s : SHOTS) s.cut(3);
        SHOTS.clear();
    }

    static String describe() {
        return String.format(Locale.ROOT, "gain %.3f highs %.3f hum %.2f ring %.3f x%.3f roar %.2f rush %.2f open %.2f shelter %.2f lit %.2f shots %d", gain, highs, ROW.hum(), ring, ROW.ringPitch(),
                ROAR[0].volume(), RUSH.volume(), ROW.open(true), shelter, unlit, SHOTS.size());
    }

    // ---------------------------------------------------------------- voices

    /** Sounds the show's ears always hear. */
    private interface Inner {}

    /** One loop of the show, whatever the number of bursts: started when it has something to say, let go when it has not. */
    private static final class Loop {
        private final Supplier<AmbientLoop> made;
        @Nullable
        private AmbientLoop sound;
        private int wait;

        Loop(Supplier<AmbientLoop> made) {
            this.made = made;
        }

        void play(Vec3 ear, Vec3 toward, double volume, float highs, float pitch) {
            Minecraft mc = Minecraft.getInstance();
            if (wait > 0) wait--;
            if (sound != null && !sound.playing()) {
                forget(mc, sound);
                sound = null;
            }
            if (volume <= 0.0005) {
                if (sound != null) sound.end();
                sound = null;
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

        float volume() {
            return sound == null ? 0 : sound.getVolume();
        }
    }

    /** A loop in the head: at the listener, whatever the way it looks and moves. */
    private static final class Head extends AmbientLoop implements Inner {
        Head(SoundEvent event, SoundSource source) {
            super(event, source, 1, 0);
            relative = true;
        }
    }

    /** The cloud's roar, from its side of the sky. */
    private static class Air extends AmbientLoop {
        Air(SoundEvent event, long take, float slew) {
            super(event, SoundSource.AMBIENT, 1, take, slew);
        }
    }

    /** Air of the passing wave: follows its law closely. */
    private static final class Rush extends Air {
        Rush(SoundEvent event) {
            super(event, 0, 0.2f);
        }
    }

    /** A slider at zero took the sound's channel: the engine goes on ticking it, silent, until it is taken out by hand. */
    private static void forget(Minecraft mc, SoundInstance sound) {
        mc.getSoundManager().soundEngine.tickingSounds.remove(sound);
    }

    private static void shot(SoundEvent event, Drama effect, Vec3 source, double volume, double highs, @Nullable Object until) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.getSoundSourceVolume(SoundSource.AMBIENT) <= 0 || mc.options.getSoundSourceVolume(SoundSource.MASTER) <= 0) return;
        Shot s = new Shot(event, effect, source, (float) volume, (float) highs, until);
        mc.getSoundManager().play(s);
        // no channel free: the engine has dropped it
        if (mc.getSoundManager().soundEngine.instanceToChannel.containsKey(s)) SHOTS.add(s);
    }

    /** The strike or the push: once, from the burst's side; ends early, never as if cut, when its switch goes off or the real wave takes its place. */
    private static final class Shot extends AbstractTickableSoundInstance implements SoundFilters.Muffled, Inner {
        private final Drama effect;
        private final Vec3 burst;
        private final float highs;
        @Nullable
        private final Object until;
        private float step;

        Shot(SoundEvent event, Drama effect, Vec3 burst, float volume, float highs, @Nullable Object until) {
            super(event, SoundSource.AMBIENT, SoundInstance.createUnseededRandom());
            this.effect = effect;
            this.burst = burst;
            this.volume = volume;
            this.highs = highs;
            this.until = until;
            attenuation = Attenuation.NONE;
            place();
        }

        private void place() {
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), way = burst.subtract(ear).normalize();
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
            if (!effect.on()) cut(3);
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
        public float lowpassGain() {
            return 1;
        }

        @Override
        public float lowpassHighs() {
            return highs;
        }
    }
}
