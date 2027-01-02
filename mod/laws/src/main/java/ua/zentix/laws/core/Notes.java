package ua.zentix.laws.core;

import java.util.*;

/** What the laws saw of blocks lately, by place. Not for two threads at once. */
final class Notes {
    /** Ticks a note is kept: five minutes, in which a player has walked up to the ruin and asks. Some 150 bytes a note, so a town of 100,000 blocks is 15 MB for that long. */
    private static final int KEPT = 6000;
    private final Map<Long, List<Note>> by = new HashMap<>();
    /** What was met and nobody has been told of yet, kept only while somebody listens; and what went off. */
    private List<Note> met = new ArrayList<>();
    boolean listens;

    void add(List<Note> l) {
        for (Note n : l) {
            // what is asked anew before it came to pass is answered anew
            by.compute(n.at(), (at, o) -> { if (o == null) return List.of(n); List<Note> v = new ArrayList<>(o); v.removeIf(x -> x.tick() >= n.tick() && (x.why() == Note.Why.STRUCK) == (n.why() == Note.Why.STRUCK)); v.add(n); return List.copyOf(v); });
            if (listens && n.why() == Note.Why.STRUCK || n.why() == Note.Why.WENT_OFF) met.add(n);
        }
    }
    List<Note> at(long at) { return by.getOrDefault(at, List.of()); }
    List<Note> met() { List<Note> l = met; if (!l.isEmpty()) met = new ArrayList<>(); return l; }
    void forget(long now) { by.values().removeIf(l -> l.getLast().tick() < now - KEPT); }
}
