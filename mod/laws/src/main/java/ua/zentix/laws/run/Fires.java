package ua.zentix.laws.run;

import ua.zentix.laws.core.*;
import ua.zentix.laws.run.Mails.*;

import java.util.*;

/**
 * Fire, as plain as it can be and still slow: a block burns evenly, and is looked at in steps that grow with its age. Whoever comes to it within a step finds it burnt as far as it is by then, for what it lost is worked up to any tick that is asked.
 */
final class Fires {
    private static final int[] STEPS = {5, 10, 20, 40, 80, 80};
    private static final int WHOLE = Arrays.stream(STEPS).sum();
    private final Step s;
    private final Map<Long, Fire> was = new TreeMap<>(), now = new TreeMap<>();

    private final Run by;
    Fires(Step s, Run by) { this.s = s; this.by = by; for (long c : s.own()) for (Laws.Kept k : s.kept(c)) if (k instanceof Fire f) { was.put(f.at(), f); now.put(f.at(), f); } }

    void light(Light l) {
        int c = s.at(l.at());
        if (!by.burns(c) || now.containsKey(l.at()) || !s.kept(List.of(l.deed()), List.of(l.at())).isEmpty()) return;
        next(new Fire(l.deed(), l.at(), s.tick, 0, 0, s.tick + STEPS[0]));
    }

    private void next(Fire f) { now.put(f.at(), f); s.send(f.bell() - s.tick, new Bell(f.deed(), f.at())); }

    /** Worked up to this tick; what stands there is no wood any more if the game changed it. */
    private Fire to(Fire f) {
        int c = s.at(f.at());
        if (!by.burns(c)) { s.move(f.deed(), Holder.WHOLE, Holder.BLOCKS, Holder.KG, f.burnt()); return null; }
        long mg = Math.min(by.mg(c) * (s.tick - f.since()) / WHOLE, by.mg(c) - f.burnt());
        s.move(f.deed(), Holder.BLOCKS, Holder.SKY, Holder.KG, mg);
        s.move(f.deed(), Holder.FUEL, Holder.SKY, Holder.J, Math.round(by.joules(c, mg) * 100));
        return new Fire(f.deed(), f.at(), s.tick, f.age(), f.burnt() + mg, f.bell());
    }

    void bell(Bell b, Hits hits) {
        Fire f = now.get(b.at());
        if (f == null || f.bell() != s.tick) return;
        f = to(f);
        if (f == null) { now.remove(b.at()); return; }
        if (f.age() == STEPS.length - 1) { now.put(f.at(), f); hits.taken.put(f.at(), f.deed()); return; }
        // it goes upward, as fire does
        long over = At.of(At.x(f.at()), At.y(f.at()) + 1, At.z(f.at()));
        if (f.age() == 2 && by.burns(s.at(over))) s.send(1, new Light(f.deed(), over));
        next(new Fire(f.deed(), f.at(), s.tick, f.age() + 1, f.burnt(), s.tick + STEPS[f.age() + 1]));
    }

    /** This block goes: its fire is out, and so much of it has burnt. */
    long out(long at) {
        Fire f = now.get(at);
        if (f == null) return 0;
        if (f.since() < s.tick) f = to(f);
        now.remove(at);
        return f == null ? 0 : f.burnt();
    }

    void keep() {
        // burnt through, and a guard keeps the block: it is whole, and its fire is out
        now.values().removeIf(f -> { if (f.bell() > s.tick) return false; s.move(f.deed(), Holder.WHOLE, Holder.BLOCKS, Holder.KG, f.burnt()); return true; });
        for (var e : was.entrySet()) if (now.get(e.getKey()) != e.getValue()) s.drop(e.getValue());
        for (var e : now.entrySet()) if (was.get(e.getKey()) != e.getValue()) s.put(e.getValue());
    }
}
