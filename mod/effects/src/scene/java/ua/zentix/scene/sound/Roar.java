package ua.zentix.scene.sound;

import com.google.common.base.Suppliers;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.Base;
import ua.zentix.base.api.Shock;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.sound.JetNoise;
import ua.zentix.base.api.sound.Propagation;
import ua.zentix.base.api.sound.SoundWeather;
import ua.zentix.base.api.sound.Spectrum;

/**
 * The roar of gas that leaves through openings: each as loud and as deep as its stream makes it ({@link JetNoise}), by the way to the ear of every other sound of the world. Openings that stand
 * together for the ear are one; the loudest {@link #VOICES} sound. Nothing here knows a cave, a window or a pipe. Client thread.
 */
public final class Roar {
    public static final double SPEED = Shock.SOUND;
    private static final Supplier<SoundEvent> LOOP = Suppliers.memoize(() -> SoundEvent.createVariableRangeEvent(Base.id("gas")));
    /** Channels at once. */
    public static final int VOICES = 3;
    /** Loudness of the recording, LUFS ({@code gas()} in {@code tools/build_sounds.py}), and the pitch it is built for, Hz: a window of a metre that blows at 150 m/s. */
    private static final double FILE_LUFS = Loudness.MOTOR_LUFS, FILE_PITCH = 30;
    /**
     * presentation: how much of the distance between two pitches is played, of its octaves. All but a slit roar with most of their power below what is heard, and what is heard of them is alike in
     * tone: the size of an opening would be told by its loudness alone.
     */
    private static final double PLAYED = .4;
    /** Openings nearer to each other than this share of their way to the ear are one. */
    private static final double TOGETHER = .35;
    /** A tick's share of the way to a new loudness; ticks between two looks at what stands in the way. */
    private static final float SLEW = .35f;
    private static final int LOOKS = 4;

    /** @param then what went through it when it made what is heard now */
    public record Source(Vec3 at, Vent then) {}

    /** What is heard from one side. {@code bands}: power at the ear by octaves, A-weighted. */
    static final class Heard {
        Vec3 at;
        double power, pitch;
        final double[] bands = new double[Propagation.BANDS];

        Heard(Vec3 at) {
            this.at = at;
        }

        void add(Vec3 from, double[] levels, double hz) {
            double p = 0;
            for (int b = 0; b < bands.length; b++) {
                double one = Math.pow(10, levels[b] / 10);
                bands[b] += one;
                p += one;
            }
            power += p;
            double k = p / power;
            at = at.lerp(from, k);
            pitch += (Math.log(hz) - pitch) * k;
        }

        double level() {
            return 10 * Math.log10(Math.max(power, 1e-30));
        }

        double margin(Propagation.Weather w) {
            double[] db = new double[bands.length];
            for (int b = 0; b < db.length; b++) db[b] = 10 * Math.log10(Math.max(bands[b], 1e-30));
            return Propagation.margin(db, w);
        }
    }

    private static final class Voice {
        AmbientLoop loop;
        Vec3 at;
        float open = 1;
        int age;
    }

    private final List<Voice> voices = new ArrayList<>();
    private int ticks;

    /** Who is heard, the loudest first, near ones together. */
    static List<Heard> heard(Vec3 ear, List<Source> all, Propagation.Weather weather) {
        List<Heard> out = new ArrayList<>();
        double[] levels = new double[Propagation.BANDS];
        record One(Source of, double lw) {}
        List<One> loud = new ArrayList<>();
        for (Source s : all) {
            double w = JetNoise.watts(s.then.area(), s.then.speed(), s.then.density());
            if (w > 1e-9) loud.add(new One(s, JetNoise.level(w) - 20 * Math.log10(Math.max(1, ear.distanceTo(s.at)))));
        }
        loud.sort(Comparator.comparingDouble(o -> -o.lw));
        for (One o : loud) {
            Vent v = o.of.then;
            double[] octaves = JetNoise.octaves(v.wide(), v.speed());
            double d = ear.distanceTo(o.of.at), lw = JetNoise.level(JetNoise.watts(v.area(), v.speed(), v.density())) + JetNoise.heard(octaves);
            Propagation.level(lw, Spectrum.of(octaves), new Propagation.Path(d, 1.5 + Math.max(0, o.of.at.y - ear.y), Propagation.EAR, Propagation.MEADOW, weather), levels);
            Heard to = null;
            double near = Double.POSITIVE_INFINITY;
            for (Heard h : out) {
                double apart = h.at.distanceTo(o.of.at) / Math.max(1, d);
                if (apart < near) {
                    near = apart;
                    to = h;
                }
            }
            if (to == null || near > TOGETHER && out.size() < VOICES) out.add(to = new Heard(o.of.at));
            to.add(o.of.at, levels, JetNoise.pitch(v.wide(), v.speed()));
        }
        return out;
    }

    /** How the recording is played for a pitch, Hz. */
    static float pitch(double hz) {
        return (float) Math.clamp(Math.pow(hz / FILE_PITCH, PLAYED), .5, 2);
    }

    static float volume(Heard h, Propagation.Weather w) {
        return Loudness.volume(Loudness.Law.JET.gain(h.level(), h.margin(w)), FILE_LUFS);
    }

    public void tick(ClientLevel level, Vec3 ear, List<Source> all) {
        ticks++;
        if (all.isEmpty() && voices.isEmpty()) return;
        Propagation.Weather weather = SoundWeather.of(level);
        List<Voice> free = new ArrayList<>(voices);
        for (Heard h : heard(ear, all, weather)) {
            float volume = volume(h, weather);
            if (volume < Ear.AUDIBLE) continue;
            Voice v = null;
            for (Voice f : free) if (v == null || f.at.distanceToSqr(h.at) < v.at.distanceToSqr(h.at)) v = f;
            if (v != null && v.at.distanceTo(h.at) > Math.max(4, TOGETHER * ear.distanceTo(h.at)) && voices.size() < VOICES) v = null;
            boolean fresh = v == null;
            if (fresh) voices.add(v = new Voice());
            else free.remove(v);
            v.at = h.at;
            if (fresh || ++v.age % LOOKS == 0) v.open = SoundFilters.open(ear, h.at);
            if (v.loop == null || !v.loop.playing()) {
                if (!fresh && v.age % 10 != 0) continue;
                v.loop = new AmbientLoop(LOOP.get(), SoundSource.AMBIENT, 1, Ear.variant(LOOP.get(), voices.indexOf(v)), SLEW);
                lead(v, h, ear, volume);
                v.loop.prime();
                Minecraft.getInstance().getSoundManager().play(v.loop);
            } else lead(v, h, ear, volume);
        }
        for (Voice v : free) {
            if (v.loop != null) v.loop.end();
            voices.remove(v);
        }
    }

    private static void lead(Voice v, Heard h, Vec3 ear, float volume) {
        double d = ear.distanceTo(h.at);
        v.loop.set(ear, h.at, volume, SoundFilters.air(d), pitch(Math.exp(h.pitch)));
        v.loop.open(v.open);
    }

    public void clear() {
        for (Voice v : voices) if (v.loop != null) v.loop.end();
        voices.clear();
    }

    /** For the log: what sounds. */
    public int sounding() {
        return voices.size();
    }
}
