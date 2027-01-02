package ua.zentix.destruction.law;
import java.util.*;
import java.util.stream.*;
/** With -Dgreat: 50 to 450 kg, 12 to 40 blocks off and on a roof. How large a ball of bare ground has to be worked, in the charge's size: T2's scenes of a seed and houses 3 to 9 blocks off, each size against the largest. Args: seed, largest, sizes... */
final class Balls {
    public static void main(String[] a) {
        boolean great = Boolean.getBoolean("great");
        double least = great ? 50 : 1, most = great ? 9 : 19;
        List<Mark.Scene> sc = great ? new ArrayList<>() : new ArrayList<>(Mark.scenes(Long.decode("0x" + a[0])));
        if (great) for (Object[] h : Home.OF) { Town t = (Town) h[1]; List<int[]> at = Trial.blocks(t); for (int y : new int[]{10, 16}) sc.add(new Mark.Scene(h[0] + ", " + y + " up", t, at, at.size(), new int[]{8, y, 5}, new int[]{17, 11})); }
        for (Stuff w : new Stuff[]{Stuffs.BOARDS, Stuffs.BRICK}) for (int off : great ? new int[]{12, 24, 40} : new int[]{3, 6, 9}) { Town t = Twenty.village(w, w); List<int[]> at = Trial.blocks(t); sc.add(new Mark.Scene(w.name() + ", " + off + " off", t, at, at.size(), new int[]{5, 0, -off}, new int[]{11, 9})); }
        int n = Integer.getInteger("charges", 10);
        double d = Math.log(most) / n;
        List<List<Set<Long>>> r = new ArrayList<>();
        for (int q = 1; q < a.length; q++) { Blown.REACH = Double.parseDouble(a[q]); r.add(IntStream.range(0, sc.size() * n).parallel().mapToObj(i -> Mark.keys(Joined.lost(sc.get(i / n).town(), sc.get(i / n).at(), null, sc.get(i / n).charge(), least * Math.pow(most, (i % n + .5) / n), 0, 1))).toList()); }
        for (int q = 1; q < r.size(); q++) {
            double sum = 0, worst = 0;
            int live = 0, differ = 0;
            String where = "";
            for (int s = 0; s < sc.size(); s++) {
                List<Set<Long>> x = r.get(0).subList(s * n, s * n + n), y = r.get(q).subList(s * n, s * n + n);
                double k = Mark.K(x), e = 0;
                for (int i = 0; i < n; i++) { e += Mark.D(x.get(i), y.get(i)); if (!x.get(i).equals(y.get(i))) differ++; }
                if (k < Math.max(40, sc.get(s).n() / 20.)) continue;
                live++;
                e *= 100 * d / k;
                sum += e;
                if (e > worst) { worst = e; where = sc.get(s).name(); }
            }
            System.out.printf(Locale.ROOT, "ball of %s sizes against %s: %.2f %% of charge in the mean of %d live scenes, worst %.1f (%s); %d of %d runs not the same blocks%n", a[q + 1], a[1], sum / live, live, worst, where, differ, sc.size() * n);
        }
        for (int q = 1; q < a.length; q++) for (int s = sc.size() - 6; s < sc.size(); s++) { int f = s, g = q; System.out.println("  " + a[q] + ": " + sc.get(s).name() + " " + r.get(g - 1).subList(f * n, f * n + n).stream().map(Set::size).toList()); }
    }
}
