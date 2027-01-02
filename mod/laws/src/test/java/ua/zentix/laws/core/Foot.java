package ua.zentix.laws.core;

import java.util.*;
import static ua.zentix.laws.plain.PlainFacts.*;
import ua.zentix.laws.run.Run;

/** Whether what a step says of its reach ({@link Step#foot}) is ever too small: scenes drawn by chance, each in four orders against the plain run, falls flown outside. Args: "fuzz" from to; "unjoin", "corner", "bridge": scenes made for it (-Dk1: orders; -Dreal=true: the real laws). */
final class Foot {
    static boolean plain = !Boolean.getBoolean("real");
    static final ua.zentix.laws.run.Answers K = new ua.zentix.laws.run.Answers();
    static Laws laws() { var f = new ua.zentix.laws.plain.PlainFacts(); return new Run(plain ? ua.zentix.laws.plain.Plain.with(f) : ua.zentix.destruction.law.Doors.with(f), 0, Scene.HIGH, K, true); }
    /** two halves broken apart, the far one joined by a player to a third. */
    static Scene bridge(boolean join) {
        Scene s = new Scene("bridge"); s.land(-96, -96, 223, 127);
        s.box(0, 0, 8, 75, 3, 8, BOARDS);         // one long wall, chunks 0..4
        s.box(36, 0, 8, 44, 3, 8, GLASS); s.burst(3, 0, 40, 1, 10, 6);
        s.box(82, 0, 8, 140, 3, 8, BOARDS);        // another building, chunks 5..8
        if (join) for (int x = 76; x <= 81; x++) for (int y = 0; y < 4; y++) s.change(60, x, y, 8, BRICK);
        s.burst(80, 0, 2, 1, 14, 2);               // at the near end
        for (int t = 78; t < 100; t += 2) s.burst(t, 0, 139, 1, 13, .5); // at the far end of the other
        s.until = 120; s.back = 1; return s;
    }
    static Scene corner() {
        Scene s = bridge(true); s.gives.removeIf(g -> g.tick() > 80 || g.tick() == 78 || At.cx(g.mail().chunks()[0]) == 8); for (int x = 129; x <= 140; x++) for (int y = 0; y < 4; y++) s.blocks.remove(At.of(x, y, 8)); s.set(142, 0, 14, FENCE);
        for (int t = 82; t < 100; t += 3) s.burst(t, 0, 143, 0, 15, .02); return s; }
    static Scene unjoin() {
        Scene s = new Scene("unjoin"); s.land(-96, -96, 223, 127);
        s.box(0, 0, 8, 75, 3, 8, BOARDS); s.box(36, 0, 8, 44, 3, 8, GLASS); s.box(96, 0, 8, 130, 3, 8, BOARDS); s.box(1, 0, 8, 5, 3, 8, GLASS);
        for (int x : new int[]{0, 20, 60, 75, 96, 104, 115, 130}) s.box(x, 0, 6, x, 3, 10, BRICK);
        s.burst(3, 0, 40, 1, 10, 6);
        for (int y = 0; y < 4; y++) for (int x = 76; x <= 95; x++) { s.change(60, x, y, 8, BRICK); s.change(82, x, y, 8, AIR); }
        if (Boolean.getBoolean("touched")) s.gives.add(new Scene.Give(82, 0, Run.touched(7000, At.of(76, 0, 8), At.of(81, 3, 8)), 0));
        s.burst(80, 0, 2, 1, 11, 4); s.burst(83, 0, 125, 1, 10, 4); s.until = 120; s.back = 1; return s; }
    static Scene fuzz(long seed) {
        Random r = new Random(seed);
        Scene s = new Scene("fuzz " + seed); s.land(-96, -96, 191, 127);
        int[] of = {BOARDS, BRICK, GLASS, STONE, BOARDS};
        for (int q = 0; q < 6; q++) { boolean a = r.nextBoolean(); int x = r.nextInt(70), z = r.nextInt(50), w = 4 + r.nextInt(40), h = r.nextInt(4);
            if (a) s.box(x, 0, z, x + w, h, z, of[r.nextInt(5)]); else s.box(x, 0, z, x, h, z + w / 2, of[r.nextInt(5)]); }
        for (int q = 0; q < 4; q++) s.set(r.nextInt(90), 0, r.nextInt(60), r.nextInt(3) == 0 ? STORE : FENCE);
        List<Long> at = new ArrayList<>(s.blocks.keySet()); Collections.sort(at);
        for (int q = 0; q < 10; q++) { long p = at.get(r.nextInt(at.size())); int x = At.x(p) + r.nextInt(7) - 3, z = At.z(p) + r.nextInt(7) - 3, t = 3 + r.nextInt(90);
            if (s.blocks.getOrDefault(At.of(x, 0, z), 0L) != 0) continue; s.burst(t, r.nextInt(3) == 0 ? r.nextInt(20) : 0, x, 0, z, .3 + 3 * r.nextDouble()); }
        for (int q = 0; q < 12; q++) { long p = at.get(r.nextInt(at.size())); int t = 3 + r.nextInt(90), n = 1 + r.nextInt(12), v = r.nextInt(4); boolean a = r.nextBoolean();
            for (int k = 0; k < n; k++) { long b = At.of(At.x(p) + (a ? k : 0), At.y(p), At.z(p) + (a ? 0 : k)); s.change(t, At.x(b), At.y(b), At.z(b), v == 0 ? AIR : of[v]); }
            if (v == 0) s.gives.add(new Scene.Give(t, 0, Run.touched(5000 + q, p, At.of(At.x(p) + (a ? n : 0), At.y(p), At.z(p) + (a ? 0 : n))), 0)); }
        Set<Long> dup = new HashSet<>(); s.changes.removeIf(c -> !dup.add(c.at() * 1000003 + c.tick()));
        for (int q = 0; q < 6; q++) { long p = at.get(r.nextInt(at.size())); int t = 3 + r.nextInt(90);
            s.gives.add(new Scene.Give(t, 0, switch (r.nextInt(4)) { case 0 -> Run.shove(6000 + q, At.x(p), At.y(p), At.z(p), 3, 1e4, 0, 2e3); case 1 -> Run.sweep(6000 + q, At.x(p), 1, At.z(p), 12, "wood", 1e4); case 2 -> Run.bored(6000 + q, new long[]{p, At.of(At.x(p), 0, At.z(p))}); default -> Run.knock(6000 + q, p, r.nextInt(6), 1e8, 3e3, 10); }, 0)); }
        s.until = 120; s.back = 1; return s;
    }
    static void diff(String a, String b) { List<String> x = new ArrayList<>(List.of(a.split("[,\n] ?"))), y = new ArrayList<>(List.of(b.split("[,\n] ?"))); List<String> z = new ArrayList<>(x); x.removeAll(new HashSet<>(y)); y.removeAll(new HashSet<>(z)); System.out.println("   here only " + x.size() + " " + x.stream().limit(4).toList() + "; plain only " + y.size() + " " + y.stream().limit(4).toList()); }
    static int viol, runs, faults;
    static String run(Scene s, int k, boolean falls) {
        Engine e = k < 0 ? new Engine(laws(), Wait.Rule.NONE) : new Engine(laws());
        if (k >= 0) { e.chance = new Random(k); e.latest = k % 2 == 1; }
        e.late = true;
        Game g = new Game(s, k < 0 ? Game.Ways.PLAIN : new Game.Ways(k, Integer.getInteger("guards", 3), 3, 0, 0, 1 << 30, true), laws(), e, new Drive());
        g.falls = falls;
        Random r = new Random(k);
        if (k >= 0 && k % 4 > 1) for (int q = 0; q < 100; q++) g.tick();
        while (e.world() < s.until + 20 || !e.written()) { if (e.world() > 1500) { System.out.println("HANGS " + s.name + " " + k + " " + e.doing()); break; } g.tick(); if (k < 0) { do { while (e.work()) { } } while (g.serve()); g.write(); } else for (int q = r.nextInt(12); q > 0 && e.work(); q--) { } }
        g.journal.drop();
        runs++; faults += e.faults; if (e.fault != null && faults < 3) e.fault.printStackTrace(System.out);
        return g.history + " " + g.end();
    }
    public static void main(String[] a) {
        if (a[0].equals("corner") || a[0].equals("unjoin")) { Scene s = a[0].equals("corner") ? corner() : unjoin(); String w = run(s, -1, false); int n = 0; for (int k = Integer.getInteger("k0", 0); k < Integer.getInteger("k1", 12); k++) { if (Boolean.getBoolean("trace")) System.out.println("RUN " + k); String o; try { o = run(s, k, false); } catch (IllegalStateException x) { n++; System.out.println("order " + k + " THROWS " + x.getMessage()); continue; } if (!o.equals(w)) { n++; diff(o, w); } } System.out.println("reach " + ((Run) laws()).range(Run.burst(1, 0, "tnt", .02)) + " of 2 " + ((Run) laws()).range(Run.burst(1, 0, "tnt", 2)) + " corner: other " + n + " violations " + viol + " faults " + faults); return; }
        if (a[0].equals("bridge")) for (boolean j : new boolean[]{false, true}) { Scene s = bridge(j); String w = run(s, -1, false); int n = 0; TreeMap<String,Integer> hh = new TreeMap<>(); for (String l : w.split(", ")) if (l.contains("TAKE")) { String[] q = l.replace("{","").split(" "); hh.merge(String.format("%4s x%3d", q[0], Integer.parseInt(q[1]) / 10 * 10), 1, Integer::sum); } System.out.println(hh); for (int k = 0; k < 12; k++) if (!run(s, k, false).equals(w)) n++; System.out.println("joined " + j + ": other outcome in " + n + " of 12, violations " + viol + " faults " + faults); }
        else { int n = 0, m = 0; for (int t = Integer.parseInt(a[1]); t < Integer.parseInt(a[2]); t++) { Scene s = fuzz(t); String w; while (true) { w = run(s, -1, false); Map<Long, Long> f = new HashMap<>(); for (String l : w.substring(1, w.indexOf('}')).split(", ")) { String[] q = l.split(" "); if (q.length > 3) f.merge(At.of(Integer.parseInt(q[1]), Integer.parseInt(q[2]), Integer.parseInt(q[3])), Long.parseLong(q[0]), Math::min); } if (!s.changes.removeIf(c -> f.getOrDefault(c.at(), Long.MAX_VALUE) <= c.tick())) break; } for (int k = 0; k < 4; k++) { m++; String o = run(s, k, false); if (!o.equals(w)) { n++; if (n < 8) diff(o, w); if (n < 8) System.out.println("NOT SAME fuzz " + t + " order " + k); } } run(s, 9, true); } System.out.println("fuzz: other in " + n + " of " + m + ", violations " + viol + " of " + runs + ", faults " + faults); }
    }
}
