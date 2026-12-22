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

    /**
     * This event met at {@code age}, s, for a client that did not see it begin: what is already out comes at once as one cloud, risen as an
     * isolated thermal of its heat (Scorer, J. Fluid Mech. 2, 1957: w = 1.2·√(g′·r), volume 3·r³, height 4·r, so z² = 5.5·√B·t),
     * the rest as it would have been. Fallen grains stay on the ground.
     */
    public MatterSource aged(double age) {
        if (!(age > 0)) return this;
        Amounts out = released(-1, age);
        List<Emitter> left = new ArrayList<>();
        double soot = out.soot(), fine = out.fine(), mist = out.mist(), heat = Math.max(out.heat(), 0);
        double z = Math.sqrt(5.5 * Math.sqrt(heat) * age), r = Math.max(z / 4, 2), w = z / (2 * age), s = 0.5;
        Ground dust = emitters.isEmpty() ? Ground.SOIL : emitters.getFirst().dust();
        double most = 0;
        for (Emitter e : emitters) {
            Amounts a = e.released(-1, age);
            if (a.fine() + a.coarse() > most) {
                most = a.fine() + a.coarse();
                dust = e.dust();
            }
        }
        double coarse = out.coarse() * Math.exp(-age * Grains.COARSE_SETTLE / Math.max(z, 2));
        if (soot + fine + mist + heat > 0) left.add(Emitter.steady(new Amounts(soot, fine, coarse, mist, 0, heat, 0, 0, 3 * r * r * r * w, 0, 0),
                0, s, Shape.ball(0, z + r, 0, r), dust, 0.6, 1));
        for (Emitter e : emitters) {
            if (e.end() <= age + 1e-3) continue;
            double from = Math.max(e.start(), age), before = e.share(from);
            List<Emitter.Key> keys = new ArrayList<>();
            keys.add(new Emitter.Key(from - age, 0, e.shape(from)));
            for (Emitter.Key k : e.keys()) if (k.age() > from + 1e-6) keys.add(new Emitter.Key(k.age() - age, k == e.keys().getLast() ? 1 : (k.share() - before) / (1 - before), k.shape()));
            left.add(new Emitter(e.total().times(1 - before), keys, e.dust(), e.uneven(), e.seed()));
        }
        return new MatterSource(left, wave);
    }

    /** Age after which nothing more is released, s. */
    public double end() {
        double end = wave == null ? 0 : wave.end();
        for (Emitter e : emitters) end = Math.max(end, e.end());
        return end;
    }
}
