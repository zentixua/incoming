package ua.zentix.destruction.law;
import java.util.*;
/** What one block of land is worth in charge, where a house over a cellar leaps: lost, and how many others than at the first weight, by weight, without the block and with it. Args: land, house, where, x z dy of the block (1 put, 0 taken), from kg, to kg. */
final class Limit {
    public static void main(String[] a) {
        Ruin.Scene s = Ruin.scenes(List.of(a[1]), 2, 3).stream().filter(q -> q.land().equals(a[0]) && q.where().equals(a[2])).findFirst().orElseThrow();
        int x = Integer.parseInt(a[3]), z = Integer.parseInt(a[4]), dy = Integer.parseInt(a[5]), top = Ruin.F + 30;
        while (!s.t().at(x, top, z).natural()) top--;
        int y = top + dy;
        Cells t = (p, q, r) -> p == x && q == y && r == z ? dy == 1 ? Stuffs.SOIL : Stuff.AIR : s.t().at(p, q, r);
        List<int[]> at = s.at().stream().filter(p -> !(p[0] == x && p[1] == y && p[2] == z)).toList();
        Set<Long> first = null;
        double lo = Double.parseDouble(a[6]), hi = Double.parseDouble(a[7]);
        for (int i = 0; i <= 12; i++) {
            double kg = lo + (hi - lo) * i / 12;
            Set<Long> n = Ruin.lost(s.t(), s.at(), s.c(), kg), w = Ruin.lost(t, at, s.c(), kg);
            if (first == null) first = n;
            System.out.printf(Locale.ROOT, "%.3f kg: %d lost (%d others than the first), with the block %d (%d; %d others than without)%n", kg, n.size(), Mark.apart(first, n), w.size(), Mark.apart(first, w), Mark.apart(n, w));
        }
    }
}
