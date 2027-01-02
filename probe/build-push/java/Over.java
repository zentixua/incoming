package ua.zentix.destruction.law;

import ua.zentix.laws.seam.Front;
import ua.zentix.laws.seam.Building;
import ua.zentix.laws.seam.Solid;

import java.util.*;

/** TNT beyond 4 of its sizes, small charges beside a house and great ones over a hall: blocks lost by the wave, by the front asked at once, by the law with the gas; and the push on a face in the middle against what the front says. */
final class Over {
    static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    static void say(Houses.Kind h, double kg, int x, int y, int z) {
        Front.Curve c = Doors.tnt(kg);
        Front.Field f = Far.field(h, x, y, z, c);
        List<Solid.Press> p = new ArrayList<>();
        int[][] at = h.at();
        for (int i = 0; i < at[0].length; i++) for (int k = 0; k < 6; k++) {
            if (h.town().at(at[0][i] + D[k][0], at[1][i] + D[k][1], at[2][i] + D[k][2]).solid()) continue;
            Front.Brings g = f.brings(at[0][i], at[1][i], at[2][i], k);
            if (g != null && g.peak() > 0) p.add(new Solid.Press(i, k, g.peak(), g.push()));
        }
        int n = at[0].length, front = 0;
        for (Solid.Goes g : new Doors.TheSolid().ask(new Building(h.town(), at[0], at[1], at[2]), new boolean[n], new boolean[n], p).goes()) if (g != Solid.Goes.STANDS) front++;
        int gas = new Blown(h.town(), new Stand(h.town(), at[0].clone(), at[1].clone(), at[2].clone()), new int[]{x, y, z}, kg, 1, true, null, false).answer().size();
        Stand s = new Stand(h.town(), at[0].clone(), at[1].clone(), at[2].clone());
        boolean up = y > h.high();
        int i = up ? s.at(h.wide() / 2, h.high() - 1, h.deep() / 2) : s.at(0, 1, 2), face = 6 * i + (up ? 2 : 1);
        double[] had = new double[2];
        Blown.TAP.set((now, step, o, q, g) -> { if (o == face) { had[0] += Math.max(0, q) * step; had[1] = Math.max(had[1], q); } });
        int wash = Far.wash(h, x, y, z, c, 1).size();
        Blown.TAP.set(null);
        Front.Brings g = f.brings(at[0][i], at[1][i], at[2][i], face % 6);
        System.out.printf(Locale.ROOT, "%-16s %5.1f kg at %d,%d,%d: wave %4d, front at once %4d, gas %4d of %d; on the face %.0f of %.0f Pa s, %.1f of %.1f kPa, phase %.1f ms%n", h.name(), kg, x, y, z, wash, front, gas, n, had[0], g.push(), had[1] / 1e3, g.peak() / 1e3, 1000 * g.lasts());
    }
    static Houses.Kind hall(int wide) {
        Stuff k = Stuffs.BRICK, b = Stuffs.BOARDS;
        Town t = new Town().box(0, 0, 0, wide - 1, 4, wide - 1, k).box(1, 0, 1, wide - 2, 4, wide - 2, Stuff.AIR).box(0, 5, 0, wide - 1, 5, wide - 1, b);
        for (int x = 5; x < wide - 1; x += 5) t.box(x, 0, 1, x, 4, wide - 2, k).box(x, 0, 5, x, 1, 5, Stuff.AIR);
        return Houses.kind("hall " + wide, t);
    }
    public static void main(String[] a) {
        for (int wide : new int[]{11, 31}) for (double[] q : new double[][]{{200, 45}, {900, 45}, {200, 60}}) say(hall(wide), q[0], wide / 2, (int) q[1], wide / 2);
        for (double[] q : new double[][]{{.5, 4}, {1, 5}, {2, 6}, {4, 7}, {10, 9}, {19, 11}, {19, 14}, {50, 15}, {180, 23}, {180, 30}}) say(Houses.kinds()[3], q[0], -(int) q[1], 1, 5);
    }
}
