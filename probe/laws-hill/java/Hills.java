package ua.zentix.destruction.law;
import java.util.*;
import java.util.function.*;
/** Lands that are not flat and what stands on them. The house is where the trials of the lead have theirs, from x 0, z 0 on, with its floor at {@link #F}; the land rises along x. */
final class Hills {
    static final int F = 20, WIDE = 44;
    static final Stuff WATER = new Stuff("water", Stuff.Form.VOID, 1000, 1, 0, 0, 0, 0, Cut.EARTH, false, 0, Stuff.Hold.NONE);
    interface Land { int top(int x, int z); }
    record Scene(String land, String where, Town t, List<int[]> house, int[] c, double kg) { String name() { return land + "; " + where; } }

    /** Height of the land, blocks up to there are soil, round a level place of w by d and {@code margin} more. */
    static Land slope(double g, int w, int d, int margin) { return (x, z) -> x >= -margin && x < w + margin && z >= -margin && z < d + margin ? F : F + (int) Math.floor(g * (x - (w - 1) / 2.) + .5); }
    static Land cliff(int from, int down) { return (x, z) -> x < from ? F - down : F; }
    static Land bluff(int from, int up) { return (x, z) -> x >= from ? F + up : F; }
    /** A hill {@code up} high that falls by g to the house from x0 on. */
    static Land brow(int x0, double g, int up) { return (x, z) -> F + Math.max(0, Math.min(up, (int) Math.floor(g * (x - x0) + 1))); }

    static Town land(Land l) { Town t = new Town(); for (int x = -WIDE; x <= WIDE + 12; x++) for (int z = -WIDE; z <= WIDE; z++) { int h = l.top(x, z); if (h > 0) t.box(x, 0, z, x, h - 1, z, Stuffs.SOIL); } return t; }
    /** The blocks of a house put on a land, lifted by {@code up}. */
    static List<int[]> put(Town on, Town house, List<int[]> at, int up) { List<int[]> l = new ArrayList<>(); for (int[] p : at) { on.set(p[0], p[1] + up, p[2], house.at(p[0], p[1], p[2])); l.add(new int[]{p[0], p[1] + up, p[2]}); } return l; }

    /** A house of the hardest stuff there is, 9 by 7 and 3 high inside, a door in the side away from the hill. */
    static Town rigid() { Stuff f = Stuffs.FIRM; return new Town().box(0, 0, 0, 8, 3, 6, f).box(1, 0, 1, 7, 2, 5, Stuff.AIR).box(0, 0, 3, 0, 1, 3, Stuff.AIR); }

    static List<Scene> rigids(double kg) {
        List<Scene> l = new ArrayList<>();
        Town h = rigid();
        List<int[]> at = Trial.blocks(h);
        BiConsumer<String, Supplier<Town>> none = null;
        class Add { void on(String land, Land w, Object... q) { for (int i = 0; i < q.length; i += 2) { Town t = land(w); List<int[]> b = put(t, h, at, F); int[] c = ((int[]) q[i + 1]).clone(); while (t.at(c[0], c[1], c[2]).solid()) c[1]++; while (!t.at(c[0], c[1] - 1, c[2]).solid()) c[1]--; l.add(new Scene(land, (String) q[i], t, b, c, kg)); } } }
        Add a = new Add();
        int[] in = {4, F, 3}, up = {12, F, 3}, down = {-4, F, 3}, side = {4, F, -4};
        a.on("plain", (x, z) -> F, "inside", in, "4 m off", up, "4 m off, at the door", down, "beside", side);
        a.on("slope 1:4", slope(.25, 9, 7, 1), "inside", in, "uphill", up, "downhill", down, "beside", side);
        a.on("slope 1:2", slope(.5, 9, 7, 1), "inside", in, "uphill", up, "downhill", down, "beside", side);
        a.on("slope 1:1", slope(1, 9, 7, 1), "inside", in, "uphill", up, "downhill", down, "beside", side);
        a.on("terrace", slope(.5, 9, 7, 5), "inside", in, "before the bank", new int[]{11, F, 3}, "on the bank", new int[]{15, F, 3}, "at its edge", new int[]{-4, F, 3});
        a.on("cliff edge", cliff(-2, 12), "inside", in, "on top", up, "at the edge", new int[]{-2, F, 3}, "at the foot", new int[]{-5, F, 3});
        a.on("cliff foot", bluff(12, 12), "inside", in, "before the cliff", new int[]{11, F, 3}, "the house between", down, "on the cliff", new int[]{14, F, 3});
        a.on("brow", brow(10, 1, 6), "behind it", new int[]{20, F, 3}, "on it", new int[]{16, F, 3}, "halfway down", new int[]{12, F, 3});
        // added after an examiner had asked for them, so not among the mark's
        a.on("pit", (x, z) -> x >= -3 && x < 12 && z >= -3 && z < 10 ? F : F + 5, "in it", new int[]{-2, F, 3});
        a.on("shaft", (x, z) -> x >= 11 && x <= 13 && z >= 2 && z <= 4 ? F - 8 : F, "at its bottom", new int[]{12, F - 8, 3});
        a.on("ravine", (x, z) -> x >= 12 && z >= 2 && z <= 4 ? F : x >= 11 ? F + 8 : F, "in it", new int[]{16, F, 3});
        // over a cellar cut in the soil, a hole in its lid
        for (int k = 0; k < 2; k++) { Town t = land((x, z) -> F); List<int[]> b = new ArrayList<>(); for (int x = 0; x < 9; x++) for (int z = 0; z < 7; z++) { t.set(x, F - 1, z, Stuffs.FIRM); b.add(new int[]{x, F - 1, z}); } t.box(1, F - 5, 1, 7, F - 2, 5, Stuff.AIR).set(6, F - 1, 4, Stuff.AIR); b.removeIf(p -> p[0] == 6 && p[2] == 4); b.addAll(put(t, h, at, F)); l.add(new Scene("cellar", k == 0 ? "in it" : "over it", t, b, k == 0 ? new int[]{3, F - 5, 3} : new int[]{3, F, 3}, kg)); }
        // on stilts over water two deep
        for (int k = 0; k < 2; k++) { Town t = land((x, z) -> F - 2).box(-WIDE, F - 2, -WIDE, WIDE + 12, F - 1, WIDE, WATER); List<int[]> b = new ArrayList<>(); Town g = new Town(); g.box(0, 5, 0, 8, 5, 6, Stuffs.FIRM); for (int x : new int[]{0, 8}) for (int z : new int[]{0, 6}) g.box(x, 0, z, x, 4, z, Stuffs.FIRM); b.addAll(put(t, g, Trial.blocks(g), F - 2)); b.addAll(put(t, h, at, F + 4)); l.add(new Scene("stilts over water", k == 0 ? "under it" : "beside", t, b, k == 0 ? new int[]{4, F, 3} : new int[]{13, F, 3}, kg)); }
        return l;
    }
}
