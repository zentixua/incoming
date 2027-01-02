package ua.zentix.laws.run;

import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.core.At;
import ua.zentix.laws.core.Step;

import java.util.Set;

/** What lies on a block and is none of its building, rubble or what somebody has just put there: it weighs on what bears it. Two numbers a block: kg, and the same in the weights of the support law ({@link Stuff.Hold#weight}). */
final class Loads {
    private Loads() {}

    /** All that lies on it, one on the other; without {@code but}. */
    static void on(Step s, Run by, long at, Set<Long> but, float[] to, int k) {
        double kg = 0, weighs = 0;
        for (int y = At.y(at) + 1; y < by.top; y++) {
            long up = At.of(At.x(at), y, At.z(at));
            if (!s.loose(up)) break;
            if (but.contains(up)) continue;
            Stuff f = by.stuff(s.at(up));
            kg += f.mass();
            weighs += f.hold().weight();
        }
        to[2 * k] = (float) kg;
        to[2 * k + 1] = (float) weighs;
    }

    /** That block, as heavy as it is with it. */
    static Stuff under(Stuff s, float[] on, int k) {
        if (on[2 * k] == 0 || s.mass() <= 0) return s;
        Stuff.Hold h = s.hold();
        return new Stuff(s.name(), s.form(), s.density() * (s.mass() + on[2 * k]) / s.mass(), s.thickness(), s.bend(), s.turn(), s.opens(), s.cover(), s.cut(), s.natural(), s.rubble(),
            new Stuff.Hold(h.weight() + on[2 * k + 1], h.shear(), h.pull(), h.crush(), h.stiffUp(), h.stiffSide()), s.uneven());
    }

    /** The first below it that is no rubble. */
    static long bears(Step s, Run by, long at) {
        int y = At.y(at) - 1;
        while (y >= by.bottom && s.loose(At.of(At.x(at), y, At.z(at)))) y--;
        return At.of(At.x(at), y, At.z(at));
    }
}
