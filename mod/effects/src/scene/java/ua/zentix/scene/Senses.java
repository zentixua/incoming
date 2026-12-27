package ua.zentix.scene;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import ua.zentix.matter.Surroundings.Lamps;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelopes;
import ua.zentix.scene.sound.Mix;
import ua.zentix.scene.sound.MixedShot;
import ua.zentix.scene.sound.SoundFilters;

/** The player's ear, balance and eye, simple for now: sums of what the parts give, dying away. What is heard goes into the one mix ({@link Ear}). */
final class Senses {
    /** @param reach 0: the volumes are what comes to the ear */
    private record Voice(List<Scene.Take> takes, Vec3 at, double reach, long seed, double due) {}
    private record Flash(Vec3 at, double radius, double bright, double seconds, double born) {}

    private static final List<Voice> VOICES = new ArrayList<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    /** Deafness halves in these ticks, a shake in those (est.). */
    private static final double DEAF = 60, SHAKE = 5;
    private static volatile double deaf;
    /** The ear as the last tick left it: the sound of a wave that comes in this one is heard with it, whichever of the two comes first. */
    private static double was;
    /** What was left of the ear for a wave's own sounds; also read on the sound thread. */
    private static final Map<SoundInstance, Float> BEFORE = Collections.synchronizedMap(new WeakHashMap<>());
    private static double shake, clock;
    /** What is on its way belongs to one world. */
    private static WeakReference<Level> world = new WeakReference<>(null);

    private static final RandomSource SEEDS = RandomSource.create();

    private Senses() {}

    /** After a wave of one of the parts every sound is lower and duller for a while; music is in no world and stays. */
    static final SoundFilters.Hearing HEARING = new SoundFilters.Hearing() {
        @Override
        public float gain(SoundInstance sound) {
            if (sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS) return 1;
            Float before = BEFORE.get(sound);
            return before != null ? before : (float) (1 - .9 * deaf);
        }

        @Override
        public float highs(SoundInstance sound) {
            return gain(sound);
        }

        @Override
        public void before(SoundInstance sound) {
            BEFORE.put(sound, gain(true));
        }

        @Override
        public float gain(boolean before) {
            return (float) (1 - .9 * (before ? Math.min(was, deaf) : deaf));
        }

        @Override
        public float highs(boolean before) {
            return gain(before);
        }
    };

    static void sound(List<Scene.Take> takes, Vec3 at, double reach, double in) {
        VOICES.add(new Voice(takes, at, reach, SEEDS.nextLong(), clock + in * 20));
    }

    static void flash(Vec3 at, double radius, double bright, double seconds) {
        FLASHES.add(new Flash(at, radius, bright, seconds, clock));
    }

    static void shake(double dose) {
        shake = Math.max(shake, Mth.clamp(dose, 0, 1));
    }

    static void ear(double dose) {
        deaf = Math.max(deaf, Mth.clamp(dose, 0, 1));
    }

    static void lights(Lamps to) {
        for (Flash f : FLASHES) {
            double left = 1 - (clock - f.born) / 20 / f.seconds;
            // cooling: red outlives blue
            if (left > 0) to.at(f.at.x, f.at.y, f.at.z, f.radius, f.bright * left, f.bright * left * Math.sqrt(left) * .8, f.bright * left * left * .6);
        }
    }

    static void forget() {
        Glow.forget();
        VOICES.clear();
        Ear.reset();
        SoundFilters.restoreLoops();
        FLASHES.clear();
        deaf = was = shake = 0;
    }

    /** Client tick; it stands with the game. */
    static void tick() {
        Scene.ready();
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !world.refersTo(mc.level)) {
            world = new WeakReference<>(mc.level);
            forget();
            if (mc.level == null) return;
        }
        if (mc.isPaused()) return;
        Glow.tick(mc.level, (long) clock);
        clock++;
        Ear.tick();
        deaf = deaf < .001 ? 0 : deaf * Math.pow(.5, 1 / DEAF);
        shake *= Math.pow(.5, 1 / SHAKE);
        FLASHES.removeIf(f -> clock - f.born > f.seconds * 20);
        VOICES.removeIf(v -> {
            if (v.due > clock) return false;
            play(mc, v);
            return true;
        });
        was = deaf;
    }

    private static void play(Minecraft mc, Voice v) {
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double far = eye.distanceTo(v.at), left = v.reach > 0 ? Math.pow(1 - Math.min(1, far / v.reach), 2) : 1;
        List<MixedShot> shots = new ArrayList<>(v.takes.size());
        Mix.Blast blast = null;
        for (Scene.Take t : v.takes) {
            float loud = (float) (t.volume() * left);
            if (loud < .01) continue;
            if (Envelopes.knows(t.sound().getLocation())) {
                if (blast == null) blast = Ear.blast();
                Mix.Layer layer = Ear.layer(t.sound(), loud, t.pitch(), v.seed, t.view() ? Mix.Kind.VIEW : Mix.Kind.APART);
                blast.add(layer);
                shots.add(Ear.shot(t.sound(), v.at, loud, t.pitch(), v.seed, blast, layer));
                continue;
            }
            // a sound of the game: the mix does not know its files. The game's own falloff ends at 16 m, so it is played near, already as quiet as it comes
            Vec3 from = far < 8 ? v.at : eye.add(v.at.subtract(eye).scale(8 / far));
            mc.getSoundManager().play(new SimpleSoundInstance(t.sound().getLocation(), SoundSource.BLOCKS, Math.min(1, loud), t.pitch(), RandomSource.create(v.seed), false, 0,
                    SoundInstance.Attenuation.NONE, from.x, from.y, from.z, false));
        }
        if (blast != null) Ear.play(blast, shots, v.at, v.takes.getFirst().pitch(), true);
    }

    static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (shake < .01) return;
        double t = clock + e.getPartialTick(), much = shake * shake * Minecraft.getInstance().options.screenEffectScale().get();
        e.setPitch((float) (e.getPitch() + much * 4 * Math.sin(t * 2.3)));
        e.setYaw((float) (e.getYaw() + much * 3 * Math.sin(t * 1.9 + 1)));
        e.setRoll((float) (e.getRoll() + much * 5 * Math.sin(t * 1.4 + 2)));
    }
}
