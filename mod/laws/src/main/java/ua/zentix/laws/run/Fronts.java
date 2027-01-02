package ua.zentix.laws.run;

import ua.zentix.laws.core.Laws;
import ua.zentix.laws.core.View;
import ua.zentix.laws.seam.Front;

import java.util.*;
import java.util.function.Supplier;

/**
 * Fronts run lately: what was foreseen asks for the same one again, and so does a step that was begun anew. Each is named by its burst, what guards keep of its land, that land itself ({@link View}) as high and as far as it was looked at, and the rules that hold in its tick. It may be lost at any moment: it saves time and never changes an answer.
 */
final class Fronts {
    /** One of 19 kg holds some 4 MB. */
    private static final int MOST = 16;

    private record Name(long at, String substance, double kg, Set<Long> firm, List<View> land, int low, int high, int far, List<Laws.Mail> rules) {}
    private final LinkedHashMap<Name, Front.Field> of = new LinkedHashMap<>(16, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Name, Front.Field> e) { return size() > MOST; }
    };

    Front.Field run(Mails.Burst b, Set<Long> firm, List<View> land, int low, int high, int far, List<Laws.Mail> rules, Supplier<Front.Field> front) {
        Name n = new Name(b.at(), b.substance(), b.kg(), firm, land, low, high, far, rules);
        synchronized (this) { Front.Field f = of.get(n); if (f != null) return f; }
        Front.Field f = front.get();
        synchronized (this) { of.put(n, f); }
        return f;
    }

    synchronized void forget() { of.clear(); }
}
