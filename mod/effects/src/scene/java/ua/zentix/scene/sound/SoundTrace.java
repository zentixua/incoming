package ua.zentix.scene.sound;

import com.mojang.blaze3d.audio.Channel;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.sound.PlaySoundSourceEvent;
import net.neoforged.neoforge.client.event.sound.PlayStreamingSourceEvent;
import org.lwjgl.openal.AL10;
import ua.zentix.base.Base;
import ua.zentix.base.api.Trace;

/**
 * What our sounds really play, for a Java recording ({@link Trace}): each as its channel starts, and once a second while it plays, with the volume the sound card has.
 * Most play a few metres from the ear in the direction of what makes them, whatever its distance.
 */
public final class SoundTrace {
    private static final Set<String> OURS = new CopyOnWriteArraySet<>(Set.of(Base.ID));

    private static int ticks;

    private SoundTrace() {}

    /** The sounds of this mod too. */
    public static void of(String namespace) {
        OURS.add(namespace);
    }

    public static void onSound(PlaySoundSourceEvent e) {
        if (Trace.on() && ours(e.getSound())) tell("sound.start", e.getSound(), e.getChannel());
    }

    public static void onStream(PlayStreamingSourceEvent e) {
        if (Trace.on() && ours(e.getSound())) tell("sound.start", e.getSound(), e.getChannel());
    }

    /** Every client tick. */
    public static void tick() {
        if (ticks++ % 20 != 0 || !Trace.on()) return;
        float gain = SoundFilters.hearing(false), highs = SoundFilters.hearingHighs(false);
        if (gain < .999f || highs < .999f) Trace.write("ear.dull", null, gain, highs, "volume, highs left of the world's sounds");
        Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.forEach((s, handle) -> {
            if (ours(s)) handle.execute(c -> tell("sound", s, c));
        });
    }

    private static boolean ours(SoundInstance s) {
        return s instanceof SoundFilters.Muffled || OURS.contains(s.getLocation().getNamespace());
    }

    /** Sound thread: the volume a sound asks for is not read here, for a blast's is worked out by the mix, which is the client thread's. */
    private static void tell(String what, SoundInstance s, Channel c) {
        Vec3 at = new Vec3(s.getX(), s.getY(), s.getZ());
        double away = s.isRelative() ? at.length() : at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        SoundFilters.Muffled way = s instanceof SoundFilters.Muffled m ? m : null;
        Trace.write(what, at, AL10.alGetSourcef(c.source, AL10.AL_GAIN), away, "volume at the card, m to where it plays: %s, way %.2f/%.2f, hearing %.2f/%.2f%s", s.getLocation(),
                way == null ? 1 : way.lowpassGain(), way == null ? 1 : way.lowpassHighs(), SoundFilters.hearingOf(s), SoundFilters.highsOf(s), way == null ? "" : way.law());
    }
}
