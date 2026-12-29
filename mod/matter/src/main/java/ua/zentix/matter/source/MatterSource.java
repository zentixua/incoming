package ua.zentix.matter.source;

import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * What one event puts into the air: plain data, a pure function of the event, the same on every client. The engine reads nothing else
 * about the event, neither what it was nor the shape of its cloud.
 *
 * @param emitters causes over time
 * @param wave     what its front lifts from the ground, null for none
 * @param end      age after which nothing more is released, s: worked out here once, whatever is given, since the engine asks it of every
 *                 live event each time one is added. Nothing changes a source, its emitters or its front once made
 */
public record MatterSource(List<Emitter> emitters, @Nullable Front wave, double end) {
    public static final MatterSource NONE = new MatterSource(List.of(), null);
    /**
     * What goes on for long and is told of piece by piece, as a fire's smoke, is told of each piece so long before it begins, s: the flow is solved up to a step before its time ({@code Pairs.lead}), a step takes a tenth, and a user's clock may stand a tick behind. Told of as it
     * began, a piece was not there yet for the step over the seam: a fire gave nothing for a tenth of a second, then twice as much, once a piece.
     */
    public static final double AHEAD = .25;

    public MatterSource {
        emitters = List.copyOf(emitters);
        end = wave == null ? 0 : wave.end();
        for (Emitter e : emitters) end = Math.max(end, e.end());
    }

    public MatterSource(List<Emitter> emitters, @Nullable Front wave) {
        this(emitters, wave, 0);
    }

    public static MatterSource of(Emitter... emitters) {
        return new MatterSource(List.of(emitters), null);
    }

    public static MatterSource of(Collection<Emitter> emitters) {
        return new MatterSource(new ArrayList<>(emitters), null);
    }

    /** The same event over ground soaked by rain ({@link Front#soaked}): what it digs out and breaks was dry inside. */
    public MatterSource soaked() {
        return wave == null ? this : new MatterSource(emitters, wave.soaked());
    }

    /** All the emitters release (the wave's dust depends on the ground it meets: {@link Front#total}). */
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
}
