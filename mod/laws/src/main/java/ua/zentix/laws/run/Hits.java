package ua.zentix.laws.run;

import java.util.*;

/** What comes to blocks in one step: bursts by building, blows of what flew by block, and what another law takes. */
final class Hits {
    /** Pa and N·s on a face, by a piece that struck it with that speed, blocks a tick: nothing it breaks loose leaves quicker. */
    record Hit(long deed, byte face, double peak, double push, double speed) {}
    final Map<Long, List<Hit>> on = new HashMap<>();
    /** By each block to whose faces it brings something. */
    final Map<Long, Set<Mails.Blow>> blows = new HashMap<>();
    /** Burnt through, by the deed that lit it. */
    final Map<Long, Long> taken = new HashMap<>();

    /** Crushed by a charge that touched it, by whose. */
    final Map<Long, Long> bored = new HashMap<>();

    /** Gone in this tick by the hands of who says so, and by whose deed: what stood there. */
    final Map<Long, Long> absent = new TreeMap<>(ua.zentix.laws.core.Hangs.ORDER);

    /** Under a rule that is new in this tick, or with more to bear, and by whose deed. */
    final Map<Long, Long> ruled = new TreeMap<>(ua.zentix.laws.core.Hangs.ORDER);

    /** The ground that goes to and fro under these blocks. */
    final Map<Long, List<Mails.Tremor>> shakes = new TreeMap<>(ua.zentix.laws.core.Hangs.ORDER);

    /** Land that comes off, and by whose deed. */
    final Map<Long, Long> shed = new TreeMap<>(ua.zentix.laws.core.Hangs.ORDER);

    /** Of {@link #absent} what another law took or the game took from a building that is shaken: no honest digging. */
    final Set<Long> lost = new HashSet<>();

    /** Of {@link #ruled}, what is asked only because somebody took a block beside it with his hands. */
    final Set<Long> hand = new HashSet<>();
    /** Buildings that have looked at themselves in this step. */
    final Set<Long> looked = new HashSet<>();

    /** What has come to lie on others since they were looked at: they have more to bear. */
    final Set<Long> fresh = new HashSet<>();

    /** By whose doing another law takes that block, or null. */
    Long takes(long at) { Long b = bored.get(at); if (b == null) b = absent.get(at); return b != null ? b : taken.get(at); }

    /** All of those. */
    Set<Long> takes() { if (bored.isEmpty() && taken.isEmpty()) return absent.keySet(); Set<Long> l = new TreeSet<>(ua.zentix.laws.core.Hangs.ORDER); l.addAll(bored.keySet()); l.addAll(absent.keySet()); l.addAll(taken.keySet()); return l; }

    void blow(Mails.Blow b) { for (long at : b.at()) blows.computeIfAbsent(at, a -> Collections.newSetFromMap(new IdentityHashMap<>())).add(b); }
    void add(long at, Hit h) { on.computeIfAbsent(at, a -> new ArrayList<>()).add(h); }
}
