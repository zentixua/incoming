package ua.zentix.scene;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ViewportEvent;
import ua.zentix.matter.Surroundings.Lamps;

/** The player's ear, balance and eye, simple for now: sums of what the parts give, dying away. The mod's own mix, echo and deafness move in behind the same calls. */
final class Senses {
    private record Voice(SoundEvent sound, Vec3 at, double reach, float volume, float pitch, double due) {}
    private record Flash(Vec3 at, double radius, double bright, double seconds, double born) {}

    private static final List<Voice> VOICES = new ArrayList<>();
    private static final List<Flash> FLASHES = new ArrayList<>();
    /** Deafness halves in these ticks, a shake in those (est.). */
    private static final double DEAF = 60, SHAKE = 5;
    private static double deaf, shake, clock;
    /** What is on its way belongs to one world. */
    private static WeakReference<Level> world = new WeakReference<>(null);

    private Senses() {}

    static void sound(SoundEvent sound, Vec3 at, double reach, float volume, float pitch, double in) {
        VOICES.add(new Voice(sound, at, reach, volume, pitch, clock + in * 20));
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

    /** Client tick; it stands with the game. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !world.refersTo(mc.level)) {
            world = new WeakReference<>(mc.level);
            Scene.bodies().clear();
            Glow.forget();
            VOICES.clear();
            FLASHES.clear();
            deaf = shake = 0;
            if (mc.level == null) return;
        }
        if (mc.isPaused()) return;
        Glow.tick(mc.level, (long) clock);
        clock++;
        deaf *= Math.pow(.5, 1 / DEAF);
        shake *= Math.pow(.5, 1 / SHAKE);
        FLASHES.removeIf(f -> clock - f.born > f.seconds * 20);
        VOICES.removeIf(v -> {
            if (v.due > clock) return false;
            play(mc, v);
            return true;
        });
    }

    private static void play(Minecraft mc, Voice v) {
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        double far = eye.distanceTo(v.at), loud = v.volume * Math.pow(1 - Math.min(1, far / v.reach), 2) * (1 - .9 * deaf);
        if (loud < .01) return;
        // the game's own falloff ends at 16 m: the voice is played near, in its direction, already as quiet as it comes
        Vec3 from = far < 8 ? v.at : eye.add(v.at.subtract(eye).scale(8 / far));
        mc.getSoundManager().play(new SimpleSoundInstance(v.sound.getLocation(), SoundSource.BLOCKS, (float) Math.min(1, loud), v.pitch, RandomSource.create(), false, 0,
                SoundInstance.Attenuation.NONE, from.x, from.y, from.z, false));
    }

    static void camera(ViewportEvent.ComputeCameraAngles e) {
        if (shake < .01) return;
        double t = clock + e.getPartialTick(), much = shake * shake * Minecraft.getInstance().options.screenEffectScale().get();
        e.setPitch((float) (e.getPitch() + much * 4 * Math.sin(t * 2.3)));
        e.setYaw((float) (e.getYaw() + much * 3 * Math.sin(t * 1.9 + 1)));
        e.setRoll((float) (e.getRoll() + much * 5 * Math.sin(t * 1.4 + 2)));
    }
}
