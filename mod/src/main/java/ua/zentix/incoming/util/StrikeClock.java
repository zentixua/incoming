package ua.zentix.incoming.util;

import ua.zentix.base.api.WorldClock;

/**
 * A strike's two ages ({@code docs/design/time.md} §8.3, rules 1, 5, 7), pure arithmetic shared by the server and clients.
 * <ul>
 *     <li><b>Motion age M</b> ({@link #motion}): real time since the strike plus every jump counted in its dimension since
 *     ({@link WorldClock#counted}). What the strike put into the air lives on it.</li>
 *     <li><b>Strike clock S</b> ({@link #strike}): M during the show; after it, the world's rate joined by a rate blend,
 *     dS/dt = 1 + (k − 1)·u, u a smoothstep of r / {@link #RAMP_S} (presentation: no visible jump in fire or smoke), r the
 *     real seconds since the show's end and k the world's rate without jumps ({@link WorldClock#rateClock}), plus counted
 *     jumps. It never runs faster than k, never catches up the show, and S ≥ M always. What stays in place lives on it.</li>
 * </ul>
 * All from server anchors: the counted jumps at the strike, and at the show's end its real age, the clock without jumps
 * and the counted jumps; the clock without jumps once the blend is over ({@link #rateAtRamp}, so a later change of k
 * never moves the past). The show ends at its own length or at the first counted jump, whichever comes first
 * ({@link #end}).
 *
 * @param jumpsAtStrike counted jumps in the dimension at the strike, world-clock ticks
 * @param endAge        real ticks from the strike to the show's end; {@link #RUNNING} — the show runs
 * @param rateAtEnd     clock without jumps at the show's end, world-clock ticks
 * @param jumpsAtEnd    counted jumps at the show's end, world-clock ticks
 * @param rateAtRamp    clock without jumps {@link #RAMP_S} after the show's end; NaN — not reached or not recorded
 */
public record StrikeClock(double jumpsAtStrike, long endAge, double rateAtEnd, double jumpsAtEnd, double rateAtRamp) {
    /** Real seconds over which the strike clock joins the world's rate after the show (presentation). */
    public static final double RAMP_S = 60;
    /** {@link #RAMP_S} in game ticks. */
    public static final long RAMP_TICKS = (long) (RAMP_S * 20);
    /** {@link #endAge} of a show that still runs. */
    public static final long RUNNING = -1;
    private static final double S = WorldClock.SECONDS_PER_TICK;

    /** A strike's clock as the strike happens: counted jumps {@code jumps} so far, its show running. */
    public static StrikeClock start(double jumps) {
        return new StrikeClock(jumps, RUNNING, Double.NaN, Double.NaN, Double.NaN);
    }

    public boolean ended() {
        return endAge >= 0;
    }

    /** The show ended {@code age} real ticks after the strike, with clock without jumps {@code rate} and counted jumps {@code jumps}. */
    public StrikeClock end(long age, double rate, double jumps) {
        return new StrikeClock(jumpsAtStrike, Math.max(0, age), rate, jumps, Double.NaN);
    }

    /** The blend is due to be recorded at real age {@code age}: the show ended at least {@link #RAMP_TICKS} ago, not recorded. */
    public boolean rampDue(long age) {
        return ended() && Double.isNaN(rateAtRamp) && age - endAge >= RAMP_TICKS;
    }

    /**
     * The blend's end recorded at real age {@code age} with clock without jumps {@code rate}: exact on time; late (a save
     * from before the anchor), as if the world's rate had been even since the show's end.
     */
    public StrikeClock ramp(long age, double rate) {
        double since = Math.max(RAMP_TICKS, age - endAge);
        return new StrikeClock(jumpsAtStrike, endAge, rateAtEnd, jumpsAtEnd, rateAtEnd + (rate - rateAtEnd) * RAMP_TICKS / since);
    }

    /** Motion age M, seconds, at real age {@code ageTicks} (ticks since the strike) with counted jumps {@code jumps}. */
    public double motion(double ageTicks, double jumps) {
        return Math.max(0, ageTicks) / 20 + Math.max(0, jumps - jumpsAtStrike) * S;
    }

    /**
     * Strike clock S, seconds, at real age {@code ageTicks} with clock without jumps {@code rate} and counted jumps
     * {@code jumps} (all at that moment).
     */
    public double strike(double ageTicks, double rate, double jumps) {
        if (!ended() || ageTicks <= endAge) return motion(ageTicks, jumps);
        double atEnd = motion(endAge, jumpsAtEnd);
        double r = (ageTicks - endAge) / 20;
        double world = Math.max(r, (rate - rateAtEnd) * S);
        double ramp = Double.isNaN(rateAtRamp) ? Double.NaN : Math.max(RAMP_S, (rateAtRamp - rateAtEnd) * S);
        return atEnd + blend(r, world, ramp) + Math.max(0, jumps - jumpsAtEnd) * S;
    }

    /**
     * Strike clock S, seconds, at the moment the motion age was {@code m} seconds (now or earlier): the fire's state that smoke
     * leaving it then carried ({@code nuclear/model/SmokeParcels}). From the anchors and the present reading alone, so the
     * server and every client get the same answer without a history: through the show S = M; after it the clock without jumps
     * is taken as running evenly between the known readings (the show's end, the blend's end, now: exact for a steady day), and
     * the counted jumps since the show's end as the newest stretch of M (S and M advance together across a jump). Limit: the
     * anchors carry no jump times, so real time after such a jump is read at the real rate, not k (8 h slept, then 1000 s
     * awake on a vanilla day: those 1000 s of smoke read S up to 71 000 s too young); it matters only while fires still smoke
     * after a counted jump, which itself ends the show and moves S on by hours.
     *
     * @param ageNow  real ticks since the strike now
     * @param rateNow clock without jumps now, world-clock ticks
     * @param jumpsNow counted jumps now, world-clock ticks
     */
    public double strikeAtMotion(double m, double ageNow, double rateNow, double jumpsNow) {
        double now = motion(ageNow, jumpsNow);
        if (m >= now) return strike(ageNow, rateNow, jumpsNow);
        if (!ended() || m <= motion(endAge, jumpsAtEnd)) return m;
        double jumped = Math.max(0, jumpsNow - jumpsAtEnd) * S;
        if (m >= now - jumped) return strike(ageNow, rateNow, jumpsNow) - (now - m);
        double r = m - motion(endAge, jumpsAtEnd), rNow = (ageNow - endAge) / 20.0;
        return strike(endAge + r * 20, rateAt(r, rNow, rateNow), jumpsAtEnd);
    }

    /** Clock without jumps {@code r} real seconds after the show's end, even between the known readings (end, blend's end, now). */
    private double rateAt(double r, double rNow, double rateNow) {
        if (!Double.isNaN(rateAtRamp) && rNow > RAMP_S) {
            if (r <= RAMP_S) return rateAtEnd + (rateAtRamp - rateAtEnd) * r / RAMP_S;
            return rateAtRamp + (rateNow - rateAtRamp) * (r - RAMP_S) / (rNow - RAMP_S);
        }
        return rNow <= 0 ? rateAtEnd : rateAtEnd + (rateNow - rateAtEnd) * Math.min(r / rNow, 1);
    }

    /**
     * Strike-clock seconds since the show's end: ∫ 1 + (k − 1)·u dr with u = smoothstep(r / {@link #RAMP_S}), from the world
     * seconds {@code world} since the end (rate alone, at least {@code r}) and at the blend's end {@code atRamp} (NaN —
     * unknown: an even rate since the end). For a constant k: r + (k − 1)·∫u. Limit: inside the blend's minute it weighs
     * the world time so far as if k had been constant, so a change of k there (a day mod reconfigured within that minute)
     * can run S faster than the new k for the rest of the minute, and a step under an hour falling inside it counts at
     * the blend's weight then; after the minute every world second counts whole.
     */
    public static double blend(double r, double world, double atRamp) {
        if (r <= 0) return 0;
        world = Math.max(world, r);
        if (r <= RAMP_S) {
            // ∫0^r u = r·(x² − x³/2), x = r / RAMP_S: the world's share of each second grows smoothly from 0 to 1
            double x = r / RAMP_S;
            return r + (world - r) * (x * x - x * x * x / 2);
        }
        double w60 = Double.isNaN(atRamp) ? world * RAMP_S / r : atRamp;
        w60 = Math.min(Math.max(w60, RAMP_S), world);
        return RAMP_S + (w60 - RAMP_S) / 2 + (world - w60);
    }
}
