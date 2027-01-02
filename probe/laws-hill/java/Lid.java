package ua.zentix.destruction.law;
import java.util.*;
/** A house on a lid of soil two thick over a cave 21 by 17 by 4, 19 kg in the house: what of the lid goes, by layer and by question. */
final class Lid {
    public static void main(String[] a) {
        Town t = Hills.land((x, z) -> 20).box(-4, 14, -4, 16, 17, 12, Stuff.AIR);
        List<int[]> b = Hills.put(t, Ruin.HOUSES.get("brick"), Trial.blocks(Ruin.HOUSES.get("brick")), 20), at = Ruin.listed(t, b, a.length > 0 ? Integer.parseInt(a[0]) : 2, 2);
        Stand s = Blown.stand(t, at);
        Blown w = new Blown(t, s, new int[]{3, 20, 4}, 19, 1);
        int p = 0; for (int i = 0; i < s.n; i++) if (w.broken[i] && s.stuff[i].natural()) { p++; }
        s.blow(w.broken, w.px, w.pz);
        int[] l = new int[25]; for (int i = 0; i < s.n; i++) if (!s.here[i] && s.stuff[i].natural()) l[s.y[i]]++;
        System.out.println(p + " by push; gone at 18 and 19: " + l[18] + " " + l[19] + ", by foot " + s.byFoot);
    }
}
