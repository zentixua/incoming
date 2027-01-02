package ua.zentix.incoming.client.fx.smoke;

import java.util.ArrayList;
import java.util.List;
import ua.zentix.incoming.client.LeftWorld;

/**
 * What the matter engine does not hold: trails thinner than its cells (burning pieces, clods, spent boosters: {@link Puffs}) and
 * water that condenses and goes with the pressure (a blast's fog, a vapour collar: {@link Wisps}). Drawn as
 * tubes ({@code far/SmokeTubes}), as the projectiles' trails are.
 */
public final class ThinSmoke {
    static {
        LeftWorld.session(ThinSmoke::reset);
    }

    /** A source of thin smoke: asked every frame at the {@link SmokeClock}'s time. */
    public interface Source {
        /** Its smoke at {@code seconds}; false: exhausted, it leaves. */
        boolean lines(double seconds, Lines out);

        /** Exhausted even without frames ({@link #tick}). */
        boolean ended();

        /** Of its clumps' noise. */
        long seed();
    }

    /** Where a source lays its smoke: lines spread by a Gaussian to all sides ({@code far.SmokeTubes}). Lines that share an end are one trail. */
    public interface Lines {
        /** One end of the next line, to be filled ({@code first}: the end it starts at). */
        End end(boolean first);

        /** The line between the two ends. */
        void line();
    }

    /** An end of a line: its place in the world, m; its width sigma, m; its smoke's extinction per metre, m; where that smoke was born (its place in the clumps' noise), m; its age, s; what it gives back of the light it meets, linear. */
    public static final class End {
        public double x, y, z, sigma, extinction, bornX, bornY, bornZ, age;
        public float r, g, b;

        public End at(double x, double y, double z, double sigma, double extinction, double age) {
            this.x = x; this.y = y; this.z = z; this.sigma = sigma; this.extinction = extinction; this.age = age;
            return this;
        }

        public End born(double x, double y, double z) {
            bornX = x; bornY = y; bornZ = z;
            return this;
        }

        public End gives(float r, float g, float b) {
            this.r = r; this.g = g; this.b = b;
            return this;
        }
    }

    /** What smoke gives back of the light it meets as the matter engine counts it ({@code matter/look.csh}): soot, water; dust of delta-Eddington albedo {@code w}, by the colour of a thick layer of it. */
    static final float SOOT = .16f, WATER = .93f;

    static float gives(float w) {
        double s = Math.sqrt((1 - w) / (1 - w * SmokeOptics.DUST_G)), thick = (1 - s) / (1 + s);
        return (float) Math.max(SOOT, 1.25 * thick / (1 + .25 * thick));
    }

    /** A ball: a line of half its width that holds {@code area} m² of extinction. */
    static void ball(Lines out, double x, double y, double z, double sigma, double area, double age, float r, float g, float b, double bornX, double bornY, double bornZ) {
        if (!(area > 0) || !(sigma > 0)) return;
        double half = .25 * sigma, e = area / (2 * half);
        for (int k = 0; k < 2; k++) {
            double up = k == 0 ? -half : half;
            out.end(k == 0).at(x, y + up, z, sigma, e, age).born(bornX, bornY + up, bornZ).gives(r, g, b);
        }
        out.line();
    }

    private static final List<Source> SOURCES = new ArrayList<>();

    private ThinSmoke() {}

    public static void add(Source s) {
        SOURCES.add(s);
    }

    /** Still drawn (a world change or replay seek clears it). */
    public static boolean holds(Source s) {
        for (Source x : SOURCES) if (x == s) return true;
        return false;
    }

    public static int sources() {
        return SOURCES.size();
    }

    /** Every source to the frame; one that returns false leaves. */
    public static void each(java.util.function.Predicate<Source> draws) {
        SOURCES.removeIf(s -> !draws.test(s));
    }

    /** Client tick (unpaused): exhausted sources leave even when nothing is drawn. */
    public static void tick() {
        SOURCES.removeIf(Source::ended);
    }

    /** World change, replay seek. */
    public static void reset() {
        SOURCES.clear();
        Puffs.forgetTrails();
    }

}
