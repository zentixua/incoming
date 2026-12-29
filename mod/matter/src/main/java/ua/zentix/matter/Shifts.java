package ua.zentix.matter;

import java.util.Arrays;

/**
 * Shifts of the laws too slow to be asked for at every step: each goes about every {@link #EVERY} s, for all the time since it last went, and what it does is a function of that time ({@link Leaving}), so nothing is left out. They go in different
 * steps, or one step would cost as much as all of them. A step as long as that has them all.
 */
final class Shifts {
    /** The slow laws of matter's way along x, y and z ({@code adv_m.csh}, SLOW), which stand for their axes, and the rays from the eye ({@code sheer.csh}). */
    static final int RAYS = 3, MANY = 4;
    /** Time between two turns, s (est.): the fastest of these laws moves a hundredth of a cell in it. */
    static final double EVERY = .4;

    private final double[] since = new double[MANY], waits = new double[MANY]; private final float[] now = new float[MANY];

    Shifts() { anew(); }

    /** The air was clean: the first turns come one after another. */
    void anew() { Arrays.fill(since, 0); Arrays.fill(now, 0); for (int i = 0; i < MANY; i++) waits[i] = EVERY * (i + 1) / MANY; }

    /** For the rehearsal: all go in the next step. */
    void hurry() { Arrays.fill(since, 2 * EVERY); }

    /** A step of {@code dt} s begins. */
    void pass(double dt) {
        int first = -1; double most = -1e-4;
        for (int i = 0; i < MANY; i++) { since[i] += dt; now[i] = 0; if (since[i] - waits[i] > most) { most = since[i] - waits[i]; first = i; } }
        for (int i = 0; i < MANY; i++) if (i == first || since[i] >= 2 * EVERY) { now[i] = (float) since[i]; since[i] = 0; waits[i] = EVERY; }
    }

    /** For how many seconds it goes in this step; 0: another time. */
    float of(int law) { return now[law]; }

    /** It could not go in this step after all: it comes a little later, and the others keep their turns meanwhile. */
    void later(int law) { since[law] += now[law]; now[law] = 0; waits[law] = since[law] + EVERY / MANY; }
}
