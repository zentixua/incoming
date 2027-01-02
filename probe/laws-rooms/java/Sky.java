package ua.zentix.destruction.law;
import front.OneFront;
import java.util.*;
/** What the front brings where unbroken rock lies between: a cave under ground, a house of rock with the charge in it. It has to be nothing. */
final class Sky {
    static OneFront.Land land(OneFront.Land of, int high) { return new OneFront.Land() { public Stuff at(int x, int y, int z) { return of.at(x, y, z); } public int top(int x, int z) { return of.top(x, z); } public int low() { return of.low(); } public int high() { return high; } }; }
    public static void main(String[] a) {
        Stuff rock = Stuff.of(ua.zentix.base.api.Material.FIRM, 1);
        OneFront.Land cave = new OneFront.Land() { public Stuff at(int x, int y, int z) { int h = y - 9; return h < 0 && !(Math.abs(x) <= 3 && Math.abs(z) <= 3 && h >= -9 && h <= -7) ? rock : Stuff.AIR; } public int top(int x, int z) { return 8; } public int low() { return -6; } public int high() { return 9; } };
        OneFront.Land house = new OneFront.Land() { public Stuff at(int x, int y, int z) { return y < 0 || Math.max(Math.abs(x), Math.abs(z)) == 4 && y <= 4 || y == 4 && Math.max(Math.abs(x), Math.abs(z)) <= 4 ? rock : Stuff.AIR; } public int top(int x, int z) { return Math.max(Math.abs(x), Math.abs(z)) <= 4 ? 4 : -1; } public int low() { return -4; } public int high() { return 5; } };
        for (int reach : new int[]{20}) {
            OneFront f = new OneFront(cave, 0, 0, 0, OneFront.Wave.tnt(64), reach); f.field(null);
            System.out.println("on the ground over a shut cave: " + f.share(2, 9, 0, false) + " of the peak");
            OneFront g = new OneFront(house, 0, 0, 0, OneFront.Wave.tnt(64), reach); g.field(null);
            System.out.println("on the roof of a shut house of rock, and beside it: " + g.share(1, 5, 0, false) + ", " + g.share(7, 0, 0, false));
        }
    }
}
