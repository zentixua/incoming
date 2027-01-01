package ua.zentix.laws.here;

import java.util.*;

/** What comes to blocks in one step, by block: pushes on faces, and what another law takes. */
final class Hits {
    /** {@code throwsAt}: of a front, which throws nothing quicker than that, blocks a tick; 0: a piece struck it. */
    record Hit(long deed, byte face, double peak, double push, double throwsAt) { boolean front() { return throwsAt > 0; } }
    final Map<Long, List<Hit>> on = new HashMap<>();
    /** Burnt through, by the deed that lit it. */
    final Map<Long, Long> taken = new HashMap<>();

    void blow(Mails.Blow b) {
        for (int k = 0; k < b.at().length; k++) add(b.at()[k], new Hit(b.deed(), b.face()[k], b.peak()[k], b.push()[k], b.throwsAt()));
    }
    void add(long at, Hit h) { on.computeIfAbsent(at, a -> new ArrayList<>()).add(h); }
}
