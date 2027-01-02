package front;

import java.util.Locale;

import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Stuff;

/** A great wave from far off in the same streets: every share in them, summed up in one number. Far <metres>; the same with -Dways=false or the rule has touched it. */
final class Far {
    public static void main(String[] a) {
        Stuff firm = Stuff.of(Material.FIRM, 1);
        int away = Integer.parseInt(a[0]);
        OneFront f = new OneFront(new OneFront.Land() {
            boolean house(int x, int z) { int p = x - away - 27, q = Math.floorMod(z + 9, 18); return p >= 0 && p < 48 && p % 18 < 12 && q >= 3 && q < 15; }
            public Stuff at(int x, int y, int z) { return y < 0 || y < 12 && house(x, z) ? firm : Stuff.AIR; }
            public int top(int x, int z) { return house(x, z) ? 11 : -1; }
            public int low() { return -1; }
            public int high() { return 11; }
        }, 0, 1, 0, OneFront.Wave.tnt(1.5e7), away + 100);
        f.field((x, y, z, r) -> {});
        long all = 7;
        double sum = 0;
        int n = 0;
        for (int x = away - 5; x < away + 95; x++) for (int z = -20; z < 20; z++) for (int y = 0; y < 14; y++, n++) {
            float p = f.share(x, y, z, false), i = f.share(x, y, z, true);
            all = (all * 31 + Float.floatToIntBits(p)) * 31 + Float.floatToIntBits(i);
            sum += i;
        }
        System.out.printf(Locale.ROOT, "%d places, in the mean %.4f of the open push, all of them %x%n", n, sum / n, all);
    }
}
