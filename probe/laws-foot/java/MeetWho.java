package ua.zentix.destruction.law;

import java.util.*;

/** Which blocks go by the push and which fall after it, as gas and as the wave alone: MeetWho <kg> <m off> [0 wood, 1 brick]. Per part of the house: pushed out / fallen; and of the near wall what each board has had, Pa s. */
final class MeetWho {
    public static void main(String[] a) {
        double kg = Double.parseDouble(a[0]);
        int off = Integer.parseInt(a[1]);
        Town t = Yard.house(a.length > 2 ? Integer.parseInt(a[2]) : 0);
        List<int[]> at = Trial.blocks(t);
        for (int how = 0; how < 2; how++) {
            Stand s = Blown.stand(t, at);
            double[] push = new double[6 * s.n], gas = new double[6 * s.n];
            Blown.TAP.set((now, h, o, p, g) -> { push[o] += Math.max(0, p) * h; gas[o] += g * h; });
            int[] c = {6, 0, -off};
            Blown b = how == 0 ? new Blown(t, s, c, kg, 1, false) : Blown.wave(t, s, c, kg, 1);
            b.on(Double.MAX_VALUE);
            Blown.TAP.remove();
            b.answer();
            Map<String, int[]> by = new TreeMap<>();
            StringBuilder[] l = new StringBuilder[8];
            for (int y = 0; y < 8; y++) l[y] = new StringBuilder();
            for (int i = 0; i < s.n; i++) {
                String k = (s.y[i] % 4 == 3 ? s.y[i] == 7 ? "roof" : "floor" : s.z[i] == 0 ? "near" : s.z[i] == 8 ? "far" : s.x[i] == 0 || s.x[i] == 12 ? "flank" : "inner") + (s.stuff[i].form() == Stuff.Form.PANE ? " panes" : "");
                int[] v = by.computeIfAbsent(k, q -> new int[3]);
                v[0]++; if (b.broken[i]) v[1]++; else if (!s.here[i]) v[2]++;
                if (s.z[i] == 0) l[s.y[i]].append(String.format("%5.0f(%5.0f)%s", push[6 * i + 5], gas[6 * i + 5], b.broken[i] ? "x" : s.here[i] ? " " : "f"));
            }
            System.out.println(how == 0 ? "gas" : "wave");
            by.forEach((k, v) -> System.out.print("  " + k + " " + v[1] + "+" + v[2] + "/" + v[0]));
            System.out.println();
            for (int y = 7; y >= 0; y--) System.out.println("  " + l[y]);
        }
    }
}
