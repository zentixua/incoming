package ua.zentix.incoming.client.matter.source;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * What one event puts into the air: plain data, a pure function of the event, the same on every client. The engine reads nothing else
 * about the event, no weapon and no shape of a cloud.
 *
 * @param emitters causes over time
 * @param wave     what its blast wave lifts from the ground, null for none
 */
public record MatterSource(List<Emitter> emitters, @Nullable GroundWave wave) {
    public static final MatterSource NONE = new MatterSource(List.of(), null);

    public MatterSource {
        emitters = List.copyOf(emitters);
    }

    static MatterSource of(Collection<Emitter> emitters) {
        return new MatterSource(new ArrayList<>(emitters), null);
    }

    /** All the emitters release (the wave's dust depends on the ground it meets: {@link GroundWave#total}). */
    public Amounts total() {
        Amounts sum = Amounts.NONE;
        for (Emitter e : emitters) sum = sum.plus(e.total());
        return sum;
    }

    /** Released by the emitters from age {@code from} to {@code until}, s. */
    public Amounts released(double from, double until) {
        Amounts sum = Amounts.NONE;
        for (Emitter e : emitters) sum = sum.plus(e.released(from, until));
        return sum;
    }

    /** Age after which nothing more is released, s. */
    public double end() {
        double end = wave == null ? 0 : wave.end();
        for (Emitter e : emitters) end = Math.max(end, e.end());
        return end;
    }
}
