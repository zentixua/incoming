package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.util.*;

/**
 * A player who takes and builds while the event is late, and claims in land that is not in memory. The blocks may end otherwise than on a quicker machine, and the foundation says so; but each chest is there once, in a wall, on the ground or in a pocket,
 * no block of a claim is missing, the engine's picture of the land is the game's, and every kilogram is accounted for. Args: towns from, to, runs each.
 */
final class Hands {
    public static void main(String[] a) {
        int runs = 0, whole = 0, hands = 0, gone = 0, kept = 0;
        for (int t = Integer.parseInt(a[0]); t < Integer.parseInt(a[1]); t++) for (int k = 0; k < Integer.parseInt(a[2]); k++) {
            Scene s = Scene.town(t, 0, 0, true);
            Random r = new Random(t * 100L + k);
            s.changes.clear();
            s.gives.removeIf(g -> Here.what(g.mail()).equals("Light"));
            // claims where land is away
            for (long c : s.away) if (r.nextBoolean()) s.keep(At.cx(c) << 4, At.cz(c) << 4, (At.cx(c) << 4) + 7, (At.cz(c) << 4) + 15);
            Engine e = new Engine(new Here());
            e.chance = new Random(k);
            e.latest = k % 2 == 1;
            Game g = new Game(s, new Game.Ways(k, 15, 15, .05, .05, 30, false), new Here(), e, new Drive());
            long before = g.mass();
            String d = null;
            try {
                while (!g.over()) {
                    g.player(r);
                    g.tick();
                    for (int n = r.nextInt(5); n > 0 && e.work(); n--) { }
                }
            } catch (IllegalStateException x) { d = x.toString(); }
            runs++;
            Runs.End end = Runs.end(g);
            long off = g.mass() - before + e.books.has(Holder.SKY, Holder.KG) + e.books.has(Holder.GIVEN, Holder.KG);
            int missing = g.missing();
            if (d == null && off == 0 && end.whole() && missing == 0) whole++; else System.out.println("   " + s.name + " run " + k + ": " + d + ", mg off " + off + ", books off " + end.off() + ", chests lost " + end.lost() + ", twice " + end.twice() + ", of claims missing " + missing);
            hands += g.hands;
            for (String v : g.history.values()) if (v.startsWith("GONE")) gone++; else if (v.startsWith("KEPT")) kept++;
        }
        System.out.printf("a player at work and claims in land away: all there once in %d of %d runs; %d times a hand was in it, %d writes found the block changed, %d found it kept%n", whole, runs, hands, gone, kept);
    }
}
