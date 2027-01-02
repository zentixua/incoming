package front;

import java.util.Arrays;
import java.util.Locale;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/** What the front costs, ms: the median of forty runs after twenty-five to warm up, and the quarters. */
final class Time {
    interface Solid { boolean at(int x, int y, int z); }
    record Place(String name, Solid solid, int top, int kg, int reach) {}

    static double one(Place p) {
        Stuff firm = Stuff.of(Material.FIRM, 1);
        long began = System.nanoTime();
        new OneFront(new OneFront.Land() {
            public Stuff at(int x, int y, int z) { return p.solid.at(x, y, z) ? firm : Stuff.AIR; }
            public int top(int x, int z) { return p.top; }
            public int low() { return -5; }
            public int high() { return p.top; }
        }, 0, 0, 0, OneFront.Wave.tnt(p.kg), p.reach).field((x, y, z, r) -> {});
        return (System.nanoTime() - began) / 1e6;
    }

    public static void main(String[] a) {
        Place[] places = {
            new Place("open ground", (x, y, z) -> y < 0, -1, 38, 48),
            new Place("open ground, 64", (x, y, z) -> y < 0, -1, 100, 64),
            new Place("house 9 x 4 x 9 in the open", (x, y, z) -> { int w = Math.max(Math.abs(x), Math.abs(z)); return y < 0 || y <= 4 && w <= 5 && (y == 4 || w == 5 && !(z == 0 && y < 2)); }, 4, 38, 48),
            new Place("tunnel 3 wide under rock", (x, y, z) -> !(y >= -1 && y <= 1 && (Math.abs(z) <= 1 || Math.abs(x - 20) <= 1)), 20, 19, 48),
            new Place("street 7 wide", (x, y, z) -> y < 0 || y < 9 && Math.abs(z) > 3 && Math.abs(z) < 9, 8, 38, 48),
            new Place("grid of tunnels", (x, y, z) -> !(y >= -1 && y <= 1 && (Math.floorMod(z + 1, 8) < 3 || Math.floorMod(x + 1, 8) < 3)), 20, 19, 48),
            new Place("town of houses 12 high, 1 t", (x, y, z) -> y < 0 || y < 12 && Town.house(x, z), 11, 1800, 64)};
        for (Place p : places) {
            double[] t = new double[40];
            for (int k = 0; k < 25; k++) one(p);
            for (int k = 0; k < t.length; k++) t[k] = one(p);
            Arrays.sort(t);
            System.out.printf(Locale.ROOT, "%-28s %.1f ms (%.1f to %.1f)%n", p.name, t[20], t[10], t[30]);
        }
    }
}
