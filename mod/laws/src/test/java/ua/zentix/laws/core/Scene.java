package ua.zentix.laws.core;


import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Solvers;

import java.util.*;

import static ua.zentix.laws.plain.PlainFacts.*;

/** A made-up place and what happens there by the tick. Flat ground: soil under y = 0, and nothing gives below that. */
final class Scene {
    static final int HIGH = 24;
    final String name;
    /** What stands where: a block, and above its sixteen bits the number of a chest. */
    final Map<Long, Long> blocks = new HashMap<>();
    final Set<Long> chunks = new TreeSet<>(), away = new TreeSet<>();
    final Set<Long> kept = new HashSet<>();
    /** What is given, in so many ticks ahead; what the game changes. */
    record Give(long tick, long in, Laws.Mail mail, double kg) {}
    record Change(long tick, long at, int to) {}
    final List<Give> gives = new ArrayList<>();
    final List<Change> changes = new ArrayList<>();
    long until = 245, back = 150;
    int chests;
    int dx, dz;

    /** What the scenes are worked by. */
    static Laws laws() { return new ua.zentix.laws.run.Run(ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts()), 0, HIGH, Boolean.getBoolean("anew") ? new ua.zentix.laws.run.Answers() : KNOWN); }
    /** The same, and what comes loose is flown by the game ({@link Game#falls}). */
    static Laws outside() { return new ua.zentix.laws.run.Run(ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts()), 0, HIGH, KNOWN, true); }
    /** All runs share it: they ask the same hundreds of times, and what is taken again is held against all it hangs on. {@code -Danew=true}: each works for itself. */
    static final ua.zentix.laws.run.Answers KNOWN = new ua.zentix.laws.run.Answers();

    /**
     * The same laws for many runs of this one scene, told at once that over its highest block there is nothing: what falls here falls straight down. A charge beside a walk 200 long has the law look down 405 x 405 columns from 200 up, 33 million places:
     * two seconds of a run's three and a half, and an answer that hangs on so many is too large to be kept. Each column is still asked for what lies lower, so the same land is waited for; what comes out is held against {@link #laws()}.
     */
    Laws low() {
        int high = Math.max(blocks.keySet().stream().mapToInt(At::y).max().orElse(0), changes.stream().mapToInt(c -> At.y(c.at)).max().orElse(0));
        Solvers s = ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts());
        return new ua.zentix.laws.run.Run(s.struck((b, gone, came) -> s.struck().begin(new Building(new Under(b.found(), high), b.x(), b.y(), b.z(), b.now()), gone, came)), 0, HIGH, known);
    }
    private final ua.zentix.laws.run.Answers known = new ua.zentix.laws.run.Answers();
    /** Counted from a building's lowest block, which is never under nought: what is over {@code high} here is so in the world too. */
    private record Under(Cells of, int high) implements Cells {
        @Override public Stuff at(int x, int y, int z) { return y > high ? Stuff.AIR : of.at(x, y, z); }
        @Override public double strain(int x, int y, int z) { return of.strain(x, y, z); }
        @Override public boolean loosened(int x, int y, int z) { return of.loosened(x, y, z); }
        @Override public boolean gone(int x, int y, int z) { return of.gone(x, y, z); }
    }

    Scene(String name) { this.name = name; }

    void set(int x, int y, int z, int c) { long at = At.of(x + dx, y, z + dz); blocks.put(at, c == CHEST ? c | (long) ++chests << 16 : c); }
    void box(int x0, int y0, int z0, int x1, int y1, int z1, int c) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, c); }
    void house(int x, int z, int w, int d, int storeys, int wall, int floor) { house(x, 0, z, w, d, storeys, wall, floor); }
    void house(int x, int low, int z, int w, int d, int storeys, int wall, int floor) {
        for (int s = 0; s < storeys; s++) {
            int y = low + 4 * s;
            box(x, y, z, x + w - 1, y + 2, z + d - 1, wall);
            box(x + 1, y, z + 1, x + w - 2, y + 2, z + d - 2, AIR);
            for (int a = x + 2; a < x + w - 2; a += 3) { set(a, y + 1, z, GLASS); set(a, y + 1, z + d - 1, GLASS); }
            box(x, y + 3, z, x + w - 1, y + 3, z + d - 1, floor);
            set(x + 1, y, z + 1, CHEST);
        }
        box(x + w / 2, low, z, x + w / 2, low + 1, z, AIR);
    }
    void burst(long tick, long in, int x, int y, int z, double kg) { gives.add(new Give(tick, in, ua.zentix.laws.run.Run.burst(1000 + gives.size(), At.of(x + dx, y, z + dz), "tnt", kg), kg)); }
    void light(long tick, int x, int y, int z) { gives.add(new Give(tick, 0, ua.zentix.laws.run.Run.light(1000 + gives.size(), At.of(x + dx, y, z + dz)), 0)); }
    void change(long tick, int x, int y, int z, int c) { changes.add(new Change(tick, At.of(x + dx, y, z + dz), c)); }
    void keep(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) kept.add(At.of(x + dx, 0, z + dz)); }
    /** Deeds a claim lets do nothing anywhere. */
    final Set<Long> barred = new HashSet<>();
    boolean keeps(long deed, long at) { return barred.contains(deed) || keeps(at); }
    boolean keeps(long at) { return kept.contains(At.of(At.x(at), 0, At.z(at))); }

    /** The chunks of a box are there; what is not is land the game never made. */
    void land(int x0, int z0, int x1, int z1) { for (int cx = x0 + dx >> 4; cx <= x1 + dx >> 4; cx++) for (int cz = z0 + dz >> 4; cz <= z1 + dz >> 4; cz++) chunks.add(At.chunk(cx, cz)); }
    void away(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) away.add(At.chunk(At.of(x + dx, 0, z + dz))); }

    /** A walk 200 long that one post bears, with a store on its far end that goes off when the walk falls: a slow event at the near end, a quick one just past the far one; between that and the store a pane that either would break. {@code late}: the disk gives the middle of it late. */
    private void walk(int z, boolean late) {
        box(8, 0, z, 8, 5, z, BOARDS);
        box(8, 6, z, 207, 6, z, BOARDS);
        set(207, 7, z, STORE);
        box(212, 0, z - 3, 212, 3, z + 3, GLASS);
        burst(10, 0, 8, 0, z - 2, 4);
        burst(15, 0, 217, 0, z, 1);
        if (late) away(48, z, 159, z);
    }

    /** A store beside a charge, in land that the disk gives late, and a quick event behind it. */
    private void rim() {
        set(-24, 0, -100, STORE);
        away(-32, -110, -17, -90);
        house(-34, -104, 8, 8, 1, BOARDS, BOARDS);
        burst(12, 0, -18, 0, -100, 6);
        burst(14, 0, -36, 0, -100, 1);
    }

    /** A house on fire, a charge in the middle of a slow step, and one just after a block has burnt through. */
    private void fire() {
        house(60, 50, 9, 8, 2, BOARDS, BOARDS);
        light(5, 60, 0, 53);
        light(6, 64, 3, 52);
        burst(57, 0, 58, 1, 53, 2);
        burst(242, 0, 58, 0, 53, 3);
    }

    /** A wall whose pieces fly into the stores of another event, out of reach of the front. */
    private void thrown() {
        box(100, 0, 60, 108, 3, 60, BOARDS);
        for (int x = 100; x <= 108; x++) set(x, 0, 76, STORE);
        house(98, 79, 9, 8, 1, BRICK, BOARDS);
        burst(20, 0, 104, 1, 58, 3);
        burst(75, 0, 102, 0, 90, 2);
    }

    /** A claim over half a house, a charge in it. */
    private void claim() {
        house(150, -84, 10, 9, 2, BOARDS, BOARDS);
        keep(150, -84, 154, -76);
        burst(11, 20, 155, 0, -80, 3);
    }

    /** A house that stays away from memory to the end, a charge beside it. */
    private void away() {
        house(33, -76, 9, 9, 1, BOARDS, BOARDS);
        away(32, -80, 47, -65);
        burst(25, 0, 30, 0, -72, 6);
    }

    /** A small fire elsewhere, whose steps are all there is to wait for; just after each, two charges on one house, two ticks apart: both given after the waiting was last looked at, in land away from memory, where no question to a guard holds the second up. */
    private void after() {
        house(0, 0, 9, 9, 2, BOARDS, BOARDS);
        light(2, 40, 0, 40);
        set(40, 0, 40, LOG);
        away(-16, -16, 15, 15);
        for (int t : new int[]{18, 38, 78, 158}) { burst(t, 0, 4, 0, -1, 2); burst(t + 2, 0, 9, 0, 4, 2); }
    }

    private void changes() {
        for (int k = 0; k < 12; k++) change(3 + 4 * k, 120 + 3 * k, 0, 20 + k, k % 2 == 0 ? BRICK : BOARDS);
        change(9, 9, 0, 9, STONE);
        change(14, 205, 0, 12, BRICK);
    }

    /** One case of the mark alone, or "street": all of them in one place at once. */
    static Scene made(String name, int dx, int dz) {
        Scene s = new Scene(name);
        s.dx = dx; s.dz = dz;
        boolean all = name.equals("street");
        if (all) s.land(-124, -194, 323, 153); else if (name.startsWith("walk")) s.land(-56, -56, 281, 72); else if (name.equals("rim")) s.land(-124, -180, 60, -20); else if (name.equals("fire")) s.land(0, -14, 130, 120); else if (name.equals("thrown")) s.land(30, -4, 180, 153); else if (name.equals("after")) s.land(-64, -64, 79, 79); else if (name.equals("claim")) s.land(86, -148, 223, -12); else s.land(-34, -140, 111, -1);
        if (all || name.equals("walk")) s.walk(8, false);
        if (all || name.equals("walk late")) s.walk(all ? -36 : 8, true);
        if (all || name.equals("rim")) s.rim();
        if (all || name.equals("fire")) { s.fire(); s.until = 245; }
        if (all || name.equals("thrown")) s.thrown();
        if (all || name.equals("claim")) s.claim();
        if (all || name.equals("away")) s.away();
        if (name.equals("after")) s.after();
        if (all) s.changes();
        return s;
    }
    /** So many huts in a square, a charge of a kilogram at each, all in one tick. */
    static Scene many(int n) {
        Scene s = new Scene(n + " events");
        int side = (int) Math.ceil(Math.sqrt(n));
        s.land(-64, -64, side * 24 + 64, side * 24 + 64);
        for (int k = 0; k < n; k++) { int x = k % side * 24, z = k / side * 24; s.house(x, z, 7, 6, 1, BOARDS, BOARDS); s.burst(3, 0, x + 3, 0, z - 2, 1); }
        s.until = 60;
        s.back = 1;
        return s;
    }

    static final String[] CASES = {"walk", "walk late", "rim", "fire", "thrown", "claim", "away", "after"};
    /** Below nought by their number, the cases, and -9 the street; from nought a town. */
    static Scene of(int k, int dx, int dz) { return of(k, dx, dz, true); }
    /** @param away whether some land is away from memory: which, goes by chunks, so a town that is moved has none */
    static Scene of(int k, int dx, int dz, boolean away) { return k >= 0 ? town(k, dx, dz, away) : made(k == -9 ? "street" : CASES[-k - 1], dx, dz); }

    /** A town drawn by chance: houses, stores, charges, fires, claims, land away. */
    static Scene town(long seed, int dx, int dz, boolean away) {
        Random r = new Random(seed);
        Scene s = new Scene("town " + seed);
        s.dx = dx; s.dz = dz;
        int wide = 80;
        s.land(-64, -64, wide + 63, wide + 63);
        List<int[]> at = new ArrayList<>();
        int[] of = {BOARDS, BOARDS, BRICK, STONE, LOG};
        for (int k = 0; k < 60 && at.size() < 7; k++) {
            int w = 5 + r.nextInt(6), d = 5 + r.nextInt(5), x = r.nextInt(wide - w), z = r.nextInt(wide - d);
            if (at.stream().anyMatch(b -> x < b[0] + b[2] + 1 && b[0] < x + w + 1 && z < b[1] + b[3] + 1 && b[1] < z + d + 1)) continue;
            at.add(new int[]{x, z, w, d});
            s.house(x, z, w, d, 1 + r.nextInt(2), of[r.nextInt(of.length)], r.nextInt(3) == 0 ? CONCRETE : BOARDS);
        }
        for (int k = 0; k < 16; k++) { int[] h = at.get(r.nextInt(at.size())); int x = h[0] - 3 + r.nextInt(h[2] + 6), z = h[1] - 3 + r.nextInt(h[3] + 6); if (!s.blocks.containsKey(At.of(x + dx, 0, z + dz))) s.set(x, 0, z, r.nextInt(3) > 0 ? STORE : CHEST); }
        for (int k = 0, n = 4 + r.nextInt(5); k < n; k++) {
            int[] h = at.get(r.nextInt(at.size()));
            int x = h[0] - 4 + r.nextInt(h[2] + 8), z = h[1] - 4 + r.nextInt(h[3] + 8), y = r.nextInt(3);
            if (s.blocks.getOrDefault(At.of(x + dx, y, z + dz), 0L) != 0) y = 12;
            s.burst(2 + r.nextInt(50), r.nextInt(3) == 0 ? r.nextInt(30) : 0, x, y, z, 1 + r.nextInt(12));
        }
        for (int k = 0; k < 3; k++) { int[] h = at.get(r.nextInt(at.size())); s.light(1 + r.nextInt(40), h[0], r.nextInt(3), h[1] + r.nextInt(h[3])); }
        for (int k = 0; k < 2; k++) { int x = r.nextInt(wide), z = r.nextInt(wide); s.keep(x, z, x + 7, z + 7); }
        for (int k = 0; k < 4; k++) { int x = r.nextInt(wide), z = r.nextInt(wide); if (away) s.away(x, z, x, z); }
        // where a claim lies in land away the answer comes late by design: not in this comparison
        s.kept.removeIf(k -> s.away.contains(At.chunk(k)));
        for (int k = 0; k < 25; k++) s.change(1 + r.nextInt(80), r.nextInt(wide), r.nextInt(5), r.nextInt(wide), of[r.nextInt(of.length)]);
        s.changes.removeIf(c -> s.away.contains(At.chunk(c.at)) || s.blocks.getOrDefault(c.at, 0L) >> 16 != 0);
        return s;
    }
}
