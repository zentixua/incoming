package ua.zentix.incoming.client.far;

import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;

import java.util.Arrays;

/**
 * Trail points: one ring buffer for all projectiles; when full, new point overwrites oldest (oldest trails'
 * tails fade sooner — new ones remain unbroken). A point stores position, birth tick, trail look ({@link Trail}),
 * birth-time trail-law ({@code TrailModel}) values (seconds per trail metre, lifetime, ice lifetime, local wind),
 * world light, owner and previous point in same trail by all-time record number: link valid until that point
 * is overwritten or fades ({@link #holds}). Frame traverses live points once, oldest to newest, laying segment
 * from previous to each: O(points), allocation-free.
 */
final class TrailPoints {
    /** Maximum points across all trails: 40-rocket MLRS pack uses 860 (test), ICBM boost in world ~50. */
    static final int CAPACITY = 16384;
    /** No point. */
    static final long NONE = -1;

    final double[] x = new double[CAPACITY], y = new double[CAPACITY], z = new double[CAPACITY];
    final long[] birth = new long[CAPACITY];
    /** Packed world light at point, as in {@code LevelRenderer#getLightColor}. */
    final int[] light = new int[CAPACITY];
    /** Trail look; null — point absent (faded or removed by all-clear). */
    final Trail[] style = new Trail[CAPACITY];
    final int[] owner = new int[CAPACITY];
    /** Seconds per trail metre ({@code TrailModel.inverseSpeed}): from projectile speed when laying point. */
    final float[] inverse = new float[CAPACITY];
    /** Point visibility and contrail ice lifetime, ticks; wind at its altitude, m/s. */
    final float[] life = new float[CAPACITY], ice = new float[CAPACITY], wind = new float[CAPACITY];
    /**
     * Vapour excess over ice there, kg/m³; buoyancy scale, m, and Brunt–Väisälä frequency, 1/s, at birth
     * ({@code TrailModel.excess}, {@code riseScale}): frame does not recompute them.
     */
    final float[] excess = new float[CAPACITY], rise = new float[CAPACITY], brunt = new float[CAPACITY];
    /** Projectile path length from path start to point birth, m ({@code FarFlightView}: how far point is behind nozzle). */
    final double[] path = new double[CAPACITY];
    /** Point height above ground at birth, m ({@code TrailModel.wander}: vortices do not bend axis into ground); unknown ground — infinity. */
    final float[] clearance = new float[CAPACITY];
    /** Share of the point's matter the volume has ({@code FarFlightView.share}), 0…1; the trail carries the rest. */
    final float[] engine = new float[CAPACITY];
    /**
     * The point's law at two knots of its age ({@code FarFlightView.knotAfter}), between which the frame draws lines: {@link #KNOT} numbers each, the axis's bend (x, y, z), rise, σ, m,
     * extinction per metre of trail, m, and albedo. knotAge is the first knot, ticks (−1 — not computed).
     */
    final int[] knotAge = new int[CAPACITY];
    static final int KNOT = 7;
    final float[] knots = new float[2 * KNOT * CAPACITY];
    /** Stability class at birth: used for lifetime and spreading alike. */
    final float[] stability = new float[CAPACITY];
    /**
     * Matter fraction of a point laid while the jet struck the ground, in the nozzle-to-ground jet column ({@code LaunchJet.column}): while
     * jet strikes ground, from current nozzle position; afterward as it was when jet left ground (this column
     * remains as trail).
     */
    final float[] column = new float[CAPACITY];
    /** Share of a point's products the ground took ({@code LaunchJet.groundShare}); the rest is its trail's. 0: the jet struck none. */
    final float[] ground = new float[CAPACITY];
    /** Previous point record number in same trail, or {@link #NONE}. */
    final long[] prev = new long[CAPACITY];
    /**
     * Point ends trail ({@link #finish}): trail tapers there. Otherwise burnt-out engine's trail end cuts
     * straight across, and overlapping salvo trail ends appear as stripes.
     */
    final boolean[] last = new boolean[CAPACITY];
    /** Next record number. */
    private long next;
    /** Points with lower numbers faded or overwritten. */
    private long first;

    /** Record number's array slot. */
    static int index(long serial) {
        return (int) (serial % CAPACITY);
    }

    /**
     * New trail point: prev is previous point in same trail ({@link #NONE} — trail starts here); trail-law
     * birth values: inverse — seconds per metre, life and ice — ticks, wind — m/s, excess — kg/m³, rise — m,
     * brunt — 1/s, stability — class.
     *
     * @return record number
     */
    long add(double x, double y, double z, long birth, Trail style, int light, int owner, long prev, float inverse, float life, float ice,
             float wind, float excess, float rise, float brunt, float stability) {
        int i = index(next);
        this.stability[i] = stability;
        this.excess[i] = excess;
        this.rise[i] = rise;
        this.brunt[i] = brunt;
        this.inverse[i] = inverse;
        this.life[i] = life;
        this.ice[i] = ice;
        this.wind[i] = wind;
        this.x[i] = x;
        this.y[i] = y;
        this.z[i] = z;
        this.birth[i] = birth;
        this.light[i] = light;
        this.style[i] = style;
        this.owner[i] = owner;
        this.prev[i] = prev;
        column[i] = 0;
        ground[i] = 0;
        clearance[i] = Float.POSITIVE_INFINITY;
        engine[i] = 0;
        knotAge[i] = -1;
        last[i] = false;
        // trail resumed (path present again) — previous end is no longer an end
        if (holds(prev)) last[index(prev)] = false;
        next++;
        first = Math.max(first, next - CAPACITY);
        return next - 1;
    }

    /** Trail ends at this point (engine burnt out, path ended); a following new point clears this. */
    void finish(long serial) {
        if (holds(serial)) last[index(serial)] = true;
    }

    /** Oldest potentially live point (number). */
    long first() {
        return first;
    }

    /** After last recorded point (number). */
    long end() {
        return next;
    }

    /** Point with this number remains in buffer: not overwritten or faded from tail. */
    boolean holds(long serial) {
        return serial >= first && serial < next;
    }

    boolean isEmpty() {
        return first == next;
    }

    /** Trim points faded by now from buffer tail (long and short trails coexist farther in buffer — frame filters them). */
    void expire(double now) {
        while (first < next) {
            int i = index(first);
            if (style[i] != null && now - birth[i] < life[i]) return;
            style[i] = null;
            first++;
        }
    }

    /** World frozen ({@code /tick freeze}) for a tick: live points do not age, like particles. */
    void hold() {
        for (long s = first; s < next; s++) birth[index(s)]++;
    }

    /**
     * A jump nobody in this dimension saw ({@code CountedJump}): every live point is {@code ticks} older (its motion age M), as
     * the air it marks; what the jump leaves past its life fades at the next {@link #expire}.
     */
    void age(long ticks) {
        for (long s = first; s < next; s++) birth[index(s)] -= ticks;
    }

    /** No volume carries a part of any trail any more: each point is whole, and its law is worked out anew. */
    void whole() {
        Arrays.fill(engine, 0);
        Arrays.fill(knotAge, -1);
    }

    /** Projectile trail vanishes immediately (all-clear: flight ended without explosion). */
    void kill(int owner) {
        for (long s = first; s < next; s++) {
            int i = index(s);
            if (this.owner[i] == owner) style[i] = null;
        }
    }

    void clear() {
        Arrays.fill(style, null);
        first = next;
    }
}
