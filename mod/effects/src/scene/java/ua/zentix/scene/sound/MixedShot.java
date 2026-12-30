package ua.zentix.scene.sound;

import java.util.function.DoubleSupplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.sounds.ChannelAccess;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Blast one-shot in the mix ({@link Mix}): ticks, and the engine rereads volume each tick — own volume × its
 * blast factor in the mix (this blast's tail yields to the next instead of holding its initial volume).
 * Voice yielded its slot ({@link BlastVoices}) — one full-volume tick, then fades over {@link BlastVoices#FADE}
 * ticks ({@link Rumble#voice}: its power transitions to rumble in those same engine ticks) and goes away.
 */
public final class MixedShot extends AbstractTickableSoundInstance implements SoundFilters.Muffled, BlastVoices.Sound, Loud {
    private final float gain, highs;
    private final DoubleSupplier mix;
    /** Ticks until recording end with margin: sound removes itself afterward. */
    private int life;
    /** Hearing its filter was last set by. */
    private float[] heard;
    /** Engine ticks since voice yielded; −1 — playing. */
    private int fading = -1;

    public MixedShot(SoundEvent event, SoundSource category, float volume, float pitch, RandomSource random, Vec3 at, float gain, float highs,
              DoubleSupplier mix, int life) {
        super(event, category, random);
        this.volume = volume;
        this.pitch = pitch;
        this.attenuation = Attenuation.NONE;
        this.relative = false;
        this.looping = false;
        this.delay = 0;
        this.x = at.x;
        this.y = at.y;
        this.z = at.z;
        this.gain = gain;
        this.highs = highs;
        this.mix = mix;
        this.life = life;
    }

    @Override
    public float getVolume() {
        return super.getVolume() * level() * Loudness.LIFT;
    }

    @Override
    public float most() {
        return Loudness.LIFT;
    }

    /** By its own volume, not the mix's: whether a barrage stands round the ear does not change with each hit. */
    @Override
    public float wide() {
        return Loud.width(Math.min(1, volume) * Loudness.LIFT);
    }

    /** Current volume multiplier: mix × yielded voice fade. */
    public float level() {
        return (float) (mix.getAsDouble() * (fading < 0 ? 1 : Rumble.voice(fading, 0, BlastVoices.FADE)));
    }

    @Override
    public void tick() {
        // engine tick: volume from getVolume, position unchanged; recording ended or voice faded — remove
        if (fading >= 0 && Rumble.voice(++fading, 0, BlastVoices.FADE) <= 0 || --life <= 0) stop();
        else heard = SoundFilters.follow(this, gain, highs, heard);
    }

    @Override
    public void fade() {
        if (fading < 0) fading = 0;
    }

    @Override
    public void cut() {
        stop();
    }

    /** Playing: engine accepted and retained a channel (channel shortage, engine restart, zero category slider). */
    public boolean playing() {
        return !isStopped() && Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.containsKey(this);
    }

    @Override
    public boolean over() {
        return !playing();
    }

    /**
     * Channel still held by engine: a stopped sound holds it until engine stops the channel in its tick and
     * sound thread returns it to the pool ({@code ChannelAccess.ChannelHandle.isStopped}); a sound refused by
     * the engine holds no channel.
     */
    @Override
    public boolean held() {
        ChannelAccess.ChannelHandle h = Minecraft.getInstance().getSoundManager().soundEngine.instanceToChannel.get(this);
        return h != null && !h.isStopped();
    }

    /** Recording volume it was given, before mixing. */
    public float volume0() {
        return volume;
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
