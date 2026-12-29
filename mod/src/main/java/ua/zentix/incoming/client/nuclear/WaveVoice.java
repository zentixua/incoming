package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.scene.sound.SoundFilters;

import java.util.function.DoubleUnaryOperator;

/**
 * One recording of a nuclear wave at the listener, led while it plays: where it comes from and how loud it is by its own time ({@link WaveShape}),
 * what stands round the ear now (walls, {@link SoundFilters#openToward}), how much of a wave in the air comes in there at all ({@link WaveInside}: nothing in a mine), the ear closing on it ({@link Deafness#before}) and the
 * other waves sounding ({@link WaveCrowd}). A plain one-shot keeps the place, volume and filter it started with.
 */
final class WaveVoice extends AbstractTickableSoundInstance implements SoundFilters.Muffled {
    /** The sound stands this far from the ear, blocks. */
    private static final double AWAY = 3;
    /** The walls round the ear are looked at once in this many ticks, and a change is followed over some. */
    private static final int LOOK = 5;
    private static final float EASE = 0.25f;
    /** Ended by its owner: gone in this many ticks, without a click. */
    private static final int FADE = 5;

    /** Where a sound comes from (unit vector from the ear) at {@code seconds} of its own time. */
    @FunctionalInterface
    interface Way {
        Vec3 at(double seconds);
    }

    private final float whole, gain, highs;
    private final Way way;
    private final DoubleUnaryOperator level;
    private final double life;
    private final boolean walls;
    private float open, openTo;
    /** Share of the wave that comes to the ear's place, followed: who walks out of a mine walks into it. */
    private double inside, insideTo;
    private boolean ground;
    /** Seconds of the recording heard: it plays by the wall clock, ticks may be slower or faster ({@code /tick rate}, a replay). */
    private double heard;
    private int age, ending = -1;

    /**
     * @param volume  volume of the recording at level 1
     * @param highs   highs the way left (hill, shadow)
     * @param way     where it comes from by its time
     * @param level   volume by its time, 0..1
     * @param seconds length of the recording
     */
    WaveVoice(SoundEvent event, long seed, float volume, float pitch, float gain, float highs, Way way, DoubleUnaryOperator level, double seconds) {
        super(event, SoundSource.MASTER, RandomSource.create(seed));
        this.whole = volume;
        this.pitch = pitch;
        this.gain = gain;
        this.highs = highs;
        this.way = way;
        this.level = level;
        this.life = seconds / pitch + 0.2;
        this.walls = SoundFilters.pathEffects();
        attenuation = Attenuation.NONE;
        relative = false;
        looping = false;
        delay = 0;
        lead();
        open = openTo;
        inside = insideTo;
        lead();
    }

    /** It comes through the ground, not the air: a mine hears it too. */
    WaveVoice ground() {
        ground = true;
        inside = insideTo = 1;
        lead();
        return this;
    }

    /** Fades and goes. */
    void end() {
        if (ending < 0) ending = FADE;
    }

    @Override
    public void tick() {
        age++;
        heard += Minecraft.getInstance().getTickTargetMillis(50) / 1000.0;
        if (heard > life || ending == 0) {
            stop();
            return;
        }
        if (ending > 0) ending--;
        lead();
        SoundFilters.update(this, lowpassGain(), lowpassHighs());
    }

    private void lead() {
        double t = heard;
        Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(), dir = way.at(t);
        x = ear.x + AWAY * dir.x;
        y = ear.y + AWAY * dir.y;
        z = ear.z + AWAY * dir.z;
        if (age % LOOK == 0) {
            openTo = walls ? SoundFilters.openToward(ear, Math.atan2(dir.z, dir.x)) : 1;
            insideTo = ground ? 1 : WaveInside.open(ear);
        }
        open += EASE * (openTo - open);
        inside += EASE * (insideTo - inside);
        volume = (float) (whole * inside * level.applyAsDouble(t) * WaveCrowd.factor() * (ending < 0 ? 1 : ending / (double) FADE));
    }

    @Override
    public boolean canStartSilent() {
        return true;
    }

    @Override
    public float lowpassGain() {
        return gain * SoundFilters.blockedGain(open);
    }

    @Override
    public float lowpassHighs() {
        return highs * SoundFilters.blockedHighs(open);
    }
}
