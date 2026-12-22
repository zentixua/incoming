package ua.zentix.incoming.client.fx.smoke;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/**
 * Water drops that condense around a thing and go with its pressure: a vapour collar. They are no matter the air carries, so not the matter
 * engine's. Each wisp moves by its velocity, scaled by its drag every tick (closed form, so any time can be asked), grows from one size to another over its life and
 * fades in and out; its matter is the Gaussian whose centre optical depth is the wisp's opacity, of half-size twice σ.
 * <p>
 * One source holds many bursts ({@link #shared}); in a scattered one each burst ({@link Spec#add} after {@link #burst}) is a part
 * ({@link SmokeGrid.Source#scattered}), its own capsule.
 */
public final class Wisps implements SmokeGrid.Source {
    /** Wisp half-size per σ of its Gaussian: a soft billow's edge at two σ. */
    static final double HALF_PER_SIGMA = 2;
    /** Most centre opacity a wisp is given: an opaque Gaussian centre has no finite depth. */
    static final double MOST_OPACITY = 0.95;
    /** Albedo of the drops: their white on the screen. */
    private static final float SEEN = SmokeGrid.dustAlbedo(0xFC / 255f);

    private record Wisp(int id, double born, double x, double y, double z, double vx, double vy, double vz, double drag, double size0, double size1, double life, double delay, double fadeIn, double fadeFrom,
                        double opacity, int burst) {}

    private final List<Wisp> wisps = new ArrayList<>();
    private int nextId;
    /** The burst the wisps added next belong to ({@link #burst}). */
    private int burst;
    private final long seed;
    private final boolean scattered;

    private Wisps(long seed, boolean scattered) {
        this.seed = seed;
        this.scattered = scattered;
    }

    /**
     * {@code current} while it still draws, else a new source in the grid. {@code scattered}: each burst its own capsule (rare small
     * bursts far apart: collars, canister puffs); else the source's ten capsules in emission order (many bursts near the eye, which
     * as a row per five would take the volumes' near slots from the clouds).
     */
    public static Wisps shared(Wisps current, long seed, boolean scattered) {
        if (current != null && !current.ended() && SmokeGrid.holds(current)) return current;
        Wisps w = new Wisps(seed, scattered);
        SmokeGrid.add(w);
        return w;
    }

    /** The wisps added next are one burst: one capsule. */
    public Wisps burst() {
        burst++;
        return this;
    }

    public static Spec spec() {
        return new Spec();
    }

    /** A wisp's motion, size and opacity. Velocities in blocks per tick. */
    public static final class Spec {
        private double vx, vy, vz, drag = 1;
        private double size0 = 1, size1 = 1, alpha = 1, fadeFrom = 0.5;
        private int life = 20, fadeIn, delay;

        public Spec vel(double x, double y, double z) {
            vx = x;
            vy = y;
            vz = z;
            return this;
        }

        /** Half-size, blocks, at birth and at the end of life. */
        public Spec size(double from, double to) {
            size0 = from;
            size1 = to;
            return this;
        }

        public Spec life(int ticks) {
            life = Math.max(1, ticks);
            return this;
        }

        /** Centre opacity at full strength. */
        public Spec alpha(double a) {
            alpha = a;
            return this;
        }

        /** Ticks to fade in, after {@code after} ticks unseen (moving, counted in its life). */
        public Spec fadeIn(int ticks, int after) {
            fadeIn = Math.max(0, ticks);
            delay = Math.max(0, after);
            return this;
        }

        /** Share of life after which the wisp fades out linearly. */
        public Spec fadeFrom(double f) {
            fadeFrom = Math.min(f, 0.99);
            return this;
        }

        /** Velocity kept per tick. */
        public Spec drag(double d) {
            drag = d;
            return this;
        }

        /** A wisp of this spec at (x, y, z) in {@code to}, born now. */
        public void add(Wisps to, double x, double y, double z) {
            double born = SmokeGrid.seconds(0) * 20;
            to.wisps.add(new Wisp(to.nextId++, born, x, y, z, vx, vy, vz, drag,
                    size0, size1, life, delay, fadeIn, fadeFrom, Math.min(alpha, MOST_OPACITY), to.burst));
        }
    }

    @Override
    public boolean scattered() {
        return scattered;
    }

    @Override
    public boolean emit(double seconds, SmokeGrid.Sink out) {
        double now = seconds * 20;
        wisps.removeIf(w -> now - w.born >= w.life);
        int last = Integer.MIN_VALUE;
        for (Wisp w : wisps) {
            // a burst's wisps are emitted together (added together, kept in order) and are one part however many have ended
            if (w.burst != last) out.part();
            last = w.burst;
            out.slot(w.id);
            double t = Math.max(now - w.born, 0);
            if (t < w.delay) {
                out.blob(w.x, w.y, w.z, 0, 0, 0, 0, 0, SEEN, SEEN, SEEN, CloudModel.T_AIR_K, 0);
                continue;
            }
            double u = t / w.life, half = w.size0 + (w.size1 - w.size0) * u;
            double in = w.fadeIn > 0 ? Math.min(1, (t - w.delay) / w.fadeIn) : 1, outFade = u < w.fadeFrom ? 1 : (1 - u) / (1 - w.fadeFrom);
            double sigma = half / HALF_PER_SIGMA, tau = Math.max(-Math.log(1 - w.opacity * in * Math.max(outFade, 0)), 0);
            double mx = moved(w.vx, w.drag, t), my = moved(w.vy, w.drag, t), mz = moved(w.vz, w.drag, t);
            // matter of a Gaussian blob whose optical depth through its centre is τ: τ·2πσ² over the mass extinction
            double column = tau * 2 * Math.PI * sigma * sigma;
            out.blob(w.x + mx, w.y + my, w.z + mz, sigma, sigma, 0, 0, column / SmokeGrid.DROP_K, SEEN, SEEN, SEEN, CloudModel.T_AIR_K, 0);
        }
        return !wisps.isEmpty();
    }

    /**
     * Distance moved in t ticks from velocity v scaled by drag d after each step (the particles' tick), in closed form:
     * v·(1 − dᵗ)/(1 − d); without drag v·t.
     */
    static double moved(double v, double d, double t) {
        if (d >= 1 - 1e-9) return v * t;
        return v * (1 - Math.pow(d, t)) / (1 - d);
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
