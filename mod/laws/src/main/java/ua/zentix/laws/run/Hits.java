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

    /** It goes whatever holds it: by whose doing, how fast, blocks a tick, or in bits. */
    record Dig(long deed, float vx, float vy, float vz, boolean bits, long body) {}
    final Map<Long, Dig> dug = new HashMap<>();
    /** Of two that take one block the earlier deed has it. */
    void dig(Mails.Dug d, int k) { dug.merge(d.at()[k], new Dig(d.deed(), d.way()[3 * k], d.way()[3 * k + 1], d.way()[3 * k + 2], d.bits()[k], d.body()), (a, b) -> b.deed < a.deed ? b : a); }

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
    Long takes(long at) { Dig d = dug.get(at); if (d != null) return d.deed; Long b = absent.get(at); return b != null ? b : taken.get(at); }

    void blow(Mails.Blow b) { for (long at : b.at()) blows.computeIfAbsent(at, a -> Collections.newSetFromMap(new IdentityHashMap<>())).add(b); }
    void add(long at, Hit h) { on.computeIfAbsent(at, a -> new ArrayList<>()).add(h); }
}
