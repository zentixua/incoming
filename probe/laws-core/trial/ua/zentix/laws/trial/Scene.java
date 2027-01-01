package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.util.*;

import static ua.zentix.laws.here.Matter.*;

/** A made-up place and what happens there by the tick. Flat ground at y = 0, nothing stored of it. */
final class Scene {
    static final int HIGH = 24;
    final String name;
    /** What stands where: a block, and above its sixteen bits the number of a chest. */
    final Map<Long, Long> blocks = new HashMap<>();
    final Set<Long> chunks = new TreeSet<>(), away = new TreeSet<>();
    final Set<Long> kept = new HashSet<>();
    /** What is given, in so many ticks ahead; what the game changes. */
    record Give(long tick, long in, Laws.Mail mail) {}
    record Change(long tick, long at, short to) {}
    final List<Give> gives = new ArrayList<>();
    final List<Change> changes = new ArrayList<>();
    long until = 245, back = 150;
    int chests;
    int dx, dz;

    Scene(String name) { this.name = name; }

    void set(int x, int y, int z, short c) { long at = At.of(x + dx, y, z + dz); blocks.put(at, c == CHEST ? c | (long) ++chests << 16 : c); }
    void box(int x0, int y0, int z0, int x1, int y1, int z1, short c) { for (int x = x0; x <= x1; x++) for (int y = y0; y <= y1; y++) for (int z = z0; z <= z1; z++) set(x, y, z, c); }
    void house(int x, int z, int w, int d, int storeys, short wall, short floor) {
        for (int s = 0; s < storeys; s++) {
            int y = 4 * s;
            box(x, y, z, x + w - 1, y + 2, z + d - 1, wall);
            box(x + 1, y, z + 1, x + w - 2, y + 2, z + d - 2, AIR);
            for (int a = x + 2; a < x + w - 2; a += 3) { set(a, y + 1, z, GLASS); set(a, y + 1, z + d - 1, GLASS); }
            box(x, y + 3, z, x + w - 1, y + 3, z + d - 1, floor);
            set(x + 1, y, z + 1, CHEST);
        }
        box(x + w / 2, 0, z, x + w / 2, 1, z, AIR);
    }
    void burst(long tick, long in, int x, int y, int z, double kg) { gives.add(new Give(tick, in, Here.burst(1000 + gives.size(), At.of(x + dx, y, z + dz), kg))); }
    void light(long tick, int x, int y, int z) { gives.add(new Give(tick, 0, Here.light(1000 + gives.size(), At.of(x + dx, y, z + dz)))); }
    void change(long tick, int x, int y, int z, short c) { changes.add(new Change(tick, At.of(x + dx, y, z + dz), c)); }
    void keep(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) kept.add(At.of(x + dx, 0, z + dz)); }
    boolean keeps(long at) { return kept.contains(At.of(At.x(at), 0, At.z(at))); }

    /** The chunks of a box are there; what is not is land the game never made. */
    void land(int x0, int z0, int x1, int z1) { for (int cx = x0 + dx >> 4; cx <= x1 + dx >> 4; cx++) for (int cz = z0 + dz >> 4; cz <= z1 + dz >> 4; cz++) chunks.add(At.chunk(cx, cz)); }
    void away(int x0, int z0, int x1, int z1) { for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) away.add(At.chunk(At.of(x + dx, 0, z + dz))); }

    /**
     * Made by hand, each of the cases of the mark in it once. A slow event at the near end of a walk 200 long that one post bears, a quick one at its far end; a store beside a charge, in land that the disk gives late, and a quick event behind it;
     * a house on fire and a charge in the middle of a slow step; a charge behind a wall, whose pieces come to another event's stores; claims; land that stays away till the end.
     */
    static Scene street(int dx, int dz) {
        Scene s = new Scene("street");
        s.dx = dx; s.dz = dz;
        s.land(-124, -194, 323, 153);
        // the walk
        s.box(8, 0, 8, 8, 5, 8, BOARDS);
        s.box(8, 6, 8, 207, 6, 8, BOARDS);
        s.house(209, 4, 8, 9, 1, BOARDS, BOARDS);
        s.burst(10, 0, 8, 0, 6, 4);
        s.burst(15, 0, 206, 4, 10, 2);
        s.away(96, 8, 96, 8);
        // the store at the rim
        s.set(-24, 0, -100, STORE);
        s.away(-32, -110, -17, -90);
        s.house(-46, -104, 8, 8, 2, BRICK, BOARDS);
        s.burst(12, 0, -14, 0, -100, 6);
        s.burst(17, 0, -43, 0, -93, 1);
        // fire, and a charge in the middle of its step
        s.house(60, 50, 9, 8, 2, BOARDS, BOARDS);
        s.light(5, 60, 0, 53);
        s.light(6, 64, 3, 52);
        s.burst(57, 0, 58, 1, 53, 2);
        s.burst(242, 0, 58, 5, 54, 3);
        // a wall whose pieces fly into the stores of another event
        s.box(100, 0, 60, 108, 3, 60, BOARDS);
        for (int x = 96; x <= 112; x += 1) s.box(x, 0, 76, x, 1, 76, STORE);
        s.house(98, 79, 9, 8, 1, BRICK, BOARDS);
        s.burst(20, 0, 104, 1, 58, 3);
        s.burst(75, 0, 102, 0, 90, 2);
        // a claim over half a house, a charge in it
        s.house(150, -60, 10, 9, 2, BOARDS, BOARDS);
        s.keep(150, -60, 154, -52);
        s.burst(11, 20, 155, 0, -56, 3);
        // land away to the end, a charge beside it
        s.house(33, -60, 9, 9, 1, BRICK, BOARDS);
        s.away(32, -64, 47, -49);
        s.burst(25, 0, 30, 0, -56, 5);
        for (int k = 0; k < 12; k++) s.change(3 + 4 * k, 120 + 3 * k, 0, 20 + k, k % 2 == 0 ? BRICK : BOARDS);
        s.change(9, 9, 0, 9, STONE);
        s.change(14, 205, 0, 12, BRICK);
        return s;
    }

    /** A town drawn by chance: houses, stores, charges, fires, claims, land away. */
    static Scene town(long seed, int dx, int dz) {
        Random r = new Random(seed);
        Scene s = new Scene("town " + seed);
        s.dx = dx; s.dz = dz;
        int wide = 80;
        s.land(-64, -64, wide + 63, wide + 63);
        List<int[]> at = new ArrayList<>();
        short[] of = {BOARDS, BOARDS, BRICK, STONE, LOG};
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
        for (int k = 0; k < 4; k++) { int x = r.nextInt(wide), z = r.nextInt(wide); s.away(x, z, x, z); }
        // where a claim lies in land away the answer comes late by design: not in this comparison
        s.kept.removeIf(k -> s.away.contains(At.chunk(k)));
        for (int k = 0; k < 25; k++) s.change(1 + r.nextInt(80), r.nextInt(wide), r.nextInt(5), r.nextInt(wide), of[r.nextInt(of.length)]);
        s.changes.removeIf(c -> s.away.contains(At.chunk(c.at)) || s.blocks.getOrDefault(c.at, 0L) >> 16 != 0);
        return s;
    }
}
