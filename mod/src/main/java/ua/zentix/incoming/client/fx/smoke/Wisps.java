package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;

/**
 * Water drops that condense around a thing and go with its pressure: a vapour collar. They are no matter the air carries, so not the
 * matter engine's. Each wisp grows from one size to another over its life where it condensed, and fades in and out; it is a ball of
 * fog ({@link ThinSmoke#fog}) whose centre opacity is the wisp's, of half-size twice σ.
 */
public final class Wisps implements ThinSmoke.Source {
    /** Wisp half-size per σ of its Gaussian: a soft billow's edge at two σ. */
    static final double HALF_PER_SIGMA = 2;
    /** Most centre opacity a wisp is given: an opaque Gaussian centre has no finite depth. */
    static final double MOST_OPACITY = 0.95;

    private record Wisp(double born, double x, double y, double z, double size0, double size1, double life, double fadeIn, double fadeFrom,
                        double opacity) {}

    private final List<Wisp> wisps = new ArrayList<>();
    private final long seed;

    private Wisps(long seed) {
        this.seed = seed;
    }

    /** {@code current} while it still draws, else a new source. */
    public static Wisps shared(Wisps current, long seed) {
        if (current != null && !current.ended() && ThinSmoke.holds(current)) return current;
        Wisps w = new Wisps(seed);
        ThinSmoke.add(w);
        return w;
    }

    /**
     * A wisp at (x, y, z), born now: half-size from {@code size0} to {@code size1} m over {@code life} ticks, of opacity {@code alpha} once
     * grown in over {@code fadeIn} ticks, fading out linearly after the share {@code fadeFrom} of its life.
     */
    public void add(double x, double y, double z, double size0, double size1, double life, double alpha, double fadeIn, double fadeFrom) {
        wisps.add(new Wisp(SmokeClock.seconds(0) * 20, x, y, z, size0, size1, Math.max(1, life), fadeIn, Math.min(fadeFrom, 0.99),
                Math.min(alpha, MOST_OPACITY)));
    }

    @Override
    public boolean draw(double seconds, ThinSmoke.Strips out) {
        double now = seconds * 20;
        wisps.removeIf(w -> now - w.born >= w.life);
        for (Wisp w : wisps) {
            double t = Math.max(now - w.born, 0), u = t / w.life, half = w.size0 + (w.size1 - w.size0) * u;
            double in = w.fadeIn > 0 ? Math.min(1, t / w.fadeIn) : 1, outFade = u < w.fadeFrom ? 1 : (1 - u) / (1 - w.fadeFrom);
            double sigma = half / HALF_PER_SIGMA, tau = Math.max(-Math.log(1 - w.opacity * in * outFade), 0);
            // extinction of a Gaussian ball whose optical depth through its centre is τ: τ·2πσ²
            ThinSmoke.fog(out, w.x, w.y, w.z, sigma, tau * 2 * Math.PI * sigma * sigma, t / 20);
        }
        return !wisps.isEmpty();
    }

    @Override
    public boolean lines(double seconds, ThinSmoke.Lines out) {
        double now = seconds * 20;
        wisps.removeIf(w -> now - w.born >= w.life);
        for (Wisp w : wisps) {
            double t = Math.max(now - w.born, 0), u = t / w.life, sigma = (w.size0 + (w.size1 - w.size0) * u) / HALF_PER_SIGMA;
            double in = w.fadeIn > 0 ? Math.min(1, t / w.fadeIn) : 1, outFade = u < w.fadeFrom ? 1 : (1 - u) / (1 - w.fadeFrom);
            double tau = Math.max(-Math.log(1 - w.opacity * in * outFade), 0);
            // extinction of a Gaussian ball whose optical depth through its centre is τ: τ·2πσ²
            ThinSmoke.ball(out, w.x, w.y, w.z, sigma, tau * 2 * Math.PI * sigma * sigma, t / 20, ThinSmoke.WATER, ThinSmoke.WATER, ThinSmoke.WATER, w.x, w.y, w.z);
        }
        return !wisps.isEmpty();
    }

    @Override
    public boolean ended() {
        return wisps.isEmpty();
    }

    @Override
    public long seed() {
        return seed;
    }
}
