package ua.zentix.incoming.client.fx.smoke;

import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.util.Air;

import java.util.ArrayList;
import java.util.List;

/**
 * Small short billows thrown by a thing, as volume matter ({@code MatterRows}): ground dust kicked up near the eye, a vapour
 * collar, a canister's gas puff. Each wisp moves as the effects particles did (per tick: gravity and the wind's pull added, the
 * velocity scaled by its drag; closed form, so any time can be asked), grows from one size to another over its life and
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

    private record Wisp(int id, double born, double x, double y, double z, double vx, double vy, double vz, double ax, double ay,
                        double az, double drag, double size0, double size1, double life, double delay, double fadeIn, double fadeFrom,
                        double opacity, float r, float g, float b, boolean water, int burst) {}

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

    /** A wisp's motion, size, opacity and colour, as an effects particle's. Velocities in blocks per tick. */
    public static final class Spec {
        private double vx, vy, vz, drag = 1, gravity, wind;
        private double size0 = 1, size1 = 1, alpha = 1, fadeFrom = 0.5;
        private int life = 20, fadeIn, delay;
        private float r = 1, g = 1, b = 1;
        private boolean water;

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

        /** Screen colour of the matter (its albedo follows, {@link SmokeGrid#dustAlbedo}). */
        public Spec color(int rgb) {
            return color((rgb >> 16 & 0xFF) / 255f, (rgb >> 8 & 0xFF) / 255f, (rgb & 0xFF) / 255f);
        }

        public Spec color(float red, float green, float blue) {
            r = red;
            g = green;
            b = blue;
            return this;
        }

        /** Water drops (condensation): the drops' own extinction and white scattering, not dust's. */
        public Spec water() {
            water = true;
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

        /** Blocks per tick² down. */
        public Spec gravity(double gr) {
            gravity = gr;
            return this;
        }

        /** Windage: the air pulls the wisp toward this share of its speed. */
        public Spec wind(double w) {
            wind = w;
            return this;
        }

        /** A wisp of this spec at (x, y, z) in {@code to}, born now, in air {@code air}. */
        public void add(Wisps to, double x, double y, double z, Air air) {
            if (MatterGame.ON && !water) {      // pressure fog comes and goes with the pressure: it is no matter the air carries
                double sigma = (size0 + size1) / 2 / HALF_PER_SIGMA;
                MatterGame.puff(new Vec3(x, y, z), -Math.log(1 - Math.min(alpha, MOST_OPACITY)) * 2 * Math.PI * sigma * sigma, size0, new Vec3(vx, vy, vz).scale(20), to.seed + ++to.nextId);
                return;
            }
            double push = wind == 0 || drag >= 1 ? 0 : air.speed(y) / 20 * wind * (1 - drag) / drag;
            double born = SmokeGrid.seconds(0) * 20;
            to.wisps.add(new Wisp(to.nextId++, born, x, y, z, vx, vy, vz, air.wind().x() * push, -gravity, air.wind().z() * push, drag,
                    size0, size1, life, delay, fadeIn, fadeFrom, Math.min(alpha, MOST_OPACITY), r, g, b, water, to.burst));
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
                out.blob(w.x, w.y, w.z, 0, 0, 0, 0, 0, w.r, w.g, w.b, CloudModel.T_AIR_K, 0);
                continue;
            }
            double u = t / w.life, half = w.size0 + (w.size1 - w.size0) * u;
            double in = w.fadeIn > 0 ? Math.min(1, (t - w.delay) / w.fadeIn) : 1, outFade = u < w.fadeFrom ? 1 : (1 - u) / (1 - w.fadeFrom);
            double sigma = half / HALF_PER_SIGMA, tau = Math.max(-Math.log(1 - w.opacity * in * Math.max(outFade, 0)), 0);
            double mx = moved(w.vx, w.ax, w.drag, t), my = moved(w.vy, w.ay, w.drag, t), mz = moved(w.vz, w.az, w.drag, t);
            // matter of a Gaussian blob whose optical depth through its centre is τ: τ·2πσ² over the mass extinction
            double column = tau * 2 * Math.PI * sigma * sigma;
            float ar = SmokeGrid.dustAlbedo(w.r), ag = SmokeGrid.dustAlbedo(w.g), ab = SmokeGrid.dustAlbedo(w.b);
            if (w.water) out.blob(w.x + mx, w.y + my, w.z + mz, sigma, sigma, 0, 0, column / SmokeGrid.DROP_K, ar, ag, ab, CloudModel.T_AIR_K, 0);
            else out.blob(w.x + mx, w.y + my, w.z + mz, sigma, sigma, 0, column / SmokeGrid.dustK(ar, ag, ab), 0, ar, ag, ab, CloudModel.T_AIR_K, 0);
        }
        return !wisps.isEmpty();
    }

    /**
     * Distance moved in t ticks from velocity v with a constant push a each tick and the velocity scaled by drag d after each
     * step (the particles' tick), in closed form: v·S + a·(t − d·S)/(1 − d), S = (1 − dᵗ)/(1 − d); without drag v·t + a·t(t + 1)/2.
     */
    static double moved(double v, double a, double d, double t) {
        if (d >= 1 - 1e-9) return v * t + a * t * (t + 1) / 2;
        double s = (1 - Math.pow(d, t)) / (1 - d);
        return v * s + a * (t - d * s) / (1 - d);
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
