package ua.zentix.laws.here;

import java.util.*;

/** What comes to blocks in one step, by block: pushes on faces, and what another law takes. */
final class Hits {
    /** {@code front}: of a front; else a piece struck it. */
    record Hit(long deed, byte face, double peak, double push, boolean front) {}
    final Map<Long, List<Hit>> on = new HashMap<>();
    /** Burnt through, by the deed that lit it. */
    final Map<Long, Long> taken = new HashMap<>();
    double throwsAt;

    void blow(Mails.Blow b) {
        for (int k = 0; k < b.at().length; k++) add(b.at()[k], new Hit(b.deed(), b.face()[k], b.peak()[k], b.push()[k], true));
        throwsAt = Math.max(throwsAt, b.throwsAt());
    }
    void add(long at, Hit h) { on.computeIfAbsent(at, a -> new ArrayList<>()).add(h); }
}
