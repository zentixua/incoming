package ua.zentix.destruction.law;

import java.util.*;

/** Counter-examples of the reviewer who tried to refute the trial: run.sh counter <part>. */
final class Counter {
    static void say(String f, Object... a) { System.out.printf(Locale.ROOT, f + "%n", a); }
    static Set<List<Integer>> fellB(Town t, List<int[]> at, List<int[]> take, double fine) {
        Solid s = new Solid(t, at, 1);
        s.solve(fine); s.prove(Trial.MARGIN);
        for (int[] b : take) s.take(s.at(b[0], b[1], b[2]));
        Set<List<Integer>> o = new HashSet<>();
        for (int i : s.run(fine)) o.add(List.of(s.x[i], s.y[i], s.z[i]));
        if (s.unsettled) System.out.print("[unsettled]");
        return o;
    }
    static void inv(Town t, List<int[]> take, String name, double str, double tough, double fine) {
        List<int[]> at = Trial.blocks(t);
        Solid.strength = str; Solid.tough = tough;
        Set<List<Integer>> plain = fellB(t, at, take, fine);
        StringBuilder r = new StringBuilder(String.format(Locale.ROOT, "%s x%.2f tough %.2f fine %.0e: %d of %d |order", name, str, tough, fine, plain.size(), at.size() - take.size()));
        int same = 0;
        for (int k = 0; k < 3; k++) { List<int[]> p = new ArrayList<>(at); Collections.shuffle(p, new Random(k)); var f = fellB(t, p, take, fine); if (f.equals(plain)) same++; r.append(" " + f.size()); }
        r.append(" same " + same + "/3 |turned"); same = 0;
        for (int h = 1; h < 8; h++) { int w = h; Town u = new Town(); for (int[] b : at) { int[] v = Trial.turned(b, h); u.set(v[0], v[1], v[2], t.at(b[0], b[1], b[2])); }
            var f = fellB(u, at.stream().map(b -> Trial.turned(b, w)).toList(), take.stream().map(b -> Trial.turned(b, w)).toList(), fine);
            Set<List<Integer>> want = new HashSet<>(); for (var l : plain) want.add(Trial.list(Trial.turned(new int[]{l.get(0), l.get(1), l.get(2)}, h)));
            if (f.equals(want)) same++; r.append(" " + f.size()); }
        r.append(" same " + same + "/7 |moved"); same = 0;
        for (int h = 1; h < 4; h++) { int d = h; Town u = new Town(); for (int[] b : at) u.set(b[0] + h, b[1], b[2] + h, t.at(b[0], b[1], b[2]));
            var f = fellB(u, at.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), take.stream().map(b -> new int[]{b[0] + d, b[1], b[2] + d}).toList(), fine);
            Set<List<Integer>> want = new HashSet<>(); for (var l : plain) want.add(List.of(l.get(0) + h, l.get(1), l.get(2) + h));
            if (f.equals(want)) same++; r.append(" " + f.size()); }
        say("%s same %d/3", r, same);
        Solid.strength = Solid.tough = 1;
    }
    public static void main(String[] a) throws Exception {
        long t0 = System.nanoTime();
        switch (a[0]) {
            case "inv" -> {
                double fine = Double.parseDouble(a[1]), str = Double.parseDouble(a[2]), tough = Double.parseDouble(a[3]);
                Town s = Trial.storeys(0);
                if (a[4].equals("corner")) inv(s, Trial.blocks(s, 0, 0, 0, 5, 3, 5), "corner", str, tough, fine);
                if (a[4].equals("one")) inv(s, Trial.blocks(s, 0, 0, 0, 5, 3, 0), "2 posts", str, tough, fine);
                if (a[4].equals("bridge")) { Town b = Buildings.bridge(); inv(b, Trial.blocks(b, 17, 0, 0, 18, 10, 6), "bridge", str, tough, fine); }
                if (a[4].equals("cottage")) { Town b = Buildings.cottage(); inv(b, Trial.blocks(b, 0, 0, 0, 10, 1, 4), "cottage", str, tough, fine); }
            }
            case "hang" -> {
                Town t = new Town().box(10, 20, 10, 25, 20, 25, Stuffs.CONCRETE).box(10, 21, 10, 25, 24, 10, Stuffs.BRICK).box(10, 21, 25, 25, 24, 25, Stuffs.BRICK).box(10, 25, 10, 25, 25, 25, Stuffs.BOARDS);
                List<int[]> at = Trial.blocks(t);
                Set<String> holds = new TreeSet<>();
                for (int k = 0; k < 6; k++) { List<int[]> p = new ArrayList<>(at); if (k > 0) Collections.shuffle(p, new Random(k)); Solid s = new Solid(t, p, 1);
                    StringBuilder r = new StringBuilder("order " + k + " holds " + s.hung + ":"); for (int e = s.faces; e < s.g.m; e++) { int i = s.g.a[e]; r.append(" " + s.x[i] + "," + s.y[i] + "," + s.z[i]); }
                    // mine the first hold of order 0
                    r.append(" mine 17,20,17: " + fellB(t, p, List.of(new int[]{17, 20, 17}), 1e-6).size() + " mine 18,20,18: " + fellB(t, p, List.of(new int[]{18, 20, 18}), 1e-6).size());
                    say("%s", r); }
                for (int d = 0; d < 17; d += 4) { int m = d; Town u = new Town(); List<int[]> q = new ArrayList<>(); for (int[] b : at) { q.add(new int[]{b[0] + d, b[1], b[2]}); u.set(b[0] + d, b[1], b[2], t.at(b[0], b[1], b[2])); }
                    say("moved %d: holds %d", d, new Solid(u, q, 1).hung); }
            }
            case "corner" -> {
                Town s = Trial.storeys(0); var at = Trial.blocks(s); var take = Trial.blocks(s, 0, 0, 0, 5, 3, 5);
                for (double w : new double[]{.9, Double.parseDouble(a[1])}) { StringBuilder r = new StringBuilder("tough " + a[2] + " worstFirst " + w); Solid.worstFirst = w; Solid.tough = Double.parseDouble(a[2]);
                    for (double k : new double[]{.15, .2, .25, .3, .35, .4, .5, .7}) { Solid.strength = k; r.append(String.format(Locale.ROOT, " x%.2f:%d", k, fellB(s, at, take, 1e-4).size())); } say("%s", r); }
            }
            case "near" -> {
                Town b = Buildings.bridge(), f = Trial.storeys(0), m = Trial.storeys(1);
                Object[][] all = {{"storeys, a corner post block", f, new int[]{0, 1, 0}}, {"storeys, an inner post block", f, new int[]{5, 1, 5}}, {"storeys, edge post 3rd floor", f, new int[]{5, 11, 0}}, {"plain span 21 pier-less deck end block", Trial.span(10, false), new int[]{1, 6, 2}}, {"flats, foot block", Buildings.flats(), new int[]{0, 0, 0}},{"cottage foot", Buildings.cottage(), new int[]{0, 0, 0}},
                   {"mast 24 on a ledge: arm 20", new Town().box(0,0,0,4,30,4,Stuffs.BRICK).box(5,25,2,24,25,2,Stuffs.BRICK).box(5,24,2,24,24,2,Stuffs.BRICK), new int[]{5,25,2}}};
                for (Object[] o : all) for (int r : new int[]{6, 10, 16}) { Town t = (Town) o[1]; int[] c = (int[]) o[2]; var at = Trial.blocks(t); Solid s = new Solid(t, at, 1); s.solve(1e-7); int i = s.at(c[0], c[1], c[2]); if (i < 0) { say("%s none", o[0]); continue; } s.take(i);
                    double[] got = s.near(c[0], c[1], c[2], r, 1e-6), w = new double[6]; double[] p = new double[s.faces]; double pw = s.worst(); for (int e = 0; e < s.faces; e++) if (s.on[e]) { double[] h = s.shares(e, w); p[e] = Math.max(0, Math.max(h[0], Math.max(h[1], h[2]))); }
                    s.solve(1e-7); double most = 0, tr = 0; for (int e = 0; e < s.faces; e++) if (s.on[e]) { double[] h = s.shares(e, w); double v = Math.max(0, Math.max(h[0], Math.max(h[1], h[2]))); if (Math.abs(v - p[e]) > most) { most = Math.abs(v - p[e]); tr = v; } }
                    say("%-34s n %d r %2d (%.0f blocks): off by %.4f (true there %.3f), worst near %.3f true %.3f, border %.2f", o[0], s.n, r, got[0], most, tr, pw, s.worst(), got[1]); }
            }
            case "wild" -> {
                Stuff c = Stuffs.CONCRETE, b = Stuffs.BRICK, w = Stuffs.BOARDS; Town cone = new Town(); for (int y = 0; y < 14; y++) cone.box(20 - y, y, 20 - y, 20 + y, y, 20 + y, b);
                Object[][] all = {{"plaza", new Town().box(20, 0, 20, 20, 9, 20, c).box(0, 10, 0, 40, 10, 40, c), new int[]{20, 10, 20}}, {"roof on 4 corners", new Town().box(0, 0, 0, 0, 5, 0, w).box(40, 0, 0, 40, 5, 0, w).box(0, 0, 40, 0, 5, 40, w).box(40, 0, 40, 40, 5, 40, w).box(0, 6, 0, 40, 6, 40, w), new int[]{0, 6, 0}}, {"pyramid", cone, new int[]{20, 1, 20}}, {"tower on post", new Town().box(4, 0, 4, 4, 5, 4, c).box(0, 6, 0, 8, 125, 8, b).box(1, 7, 1, 7, 124, 7, Stuff.AIR), new int[]{4, 6, 4}}, {"arm", new Town().box(0, 0, 0, 4, 30, 4, b).box(5, 25, 2, 34, 25, 2, b), new int[]{4, 25, 2}}};
                for (Object[] o : all) { Town t = (Town) o[1]; int[] q = (int[]) o[2]; var at = Trial.blocks(t, 0, 0, 0, 80, 130, 45); int n = 0, A = 0, B = 0; StringBuilder r = new StringBuilder();
                    for (int[] p : at) { if (Math.abs(p[0] - q[0]) > 1 || Math.abs(p[2] - q[2]) > 1 || p[1] != q[1] || p[0] == q[0] && p[2] == q[2]) continue; n++; int x = Trial.falls(t, at, 0, List.of(p)), y = Trial.falls(t, at, 1, List.of(p)); r.append(" " + x + "/" + y); if (x > 8) A++; if (y > 8) B++; }
                    say("%s %d blocks: mine one of the %d round the hold: A >8 fall %d, B %d; A/B%s", o[0], at.size(), n, A, B, r); }
            }
            case "mined" -> {
                Object[][] all = {{"hut", Trial.hut()}, {"brick", new Town().house(0, 0, 8, 8, 5, Stuffs.BRICK, Stuffs.CONCRETE)}, {"cottage", Buildings.cottage()}, {"tower", Buildings.tower()}};
                for (Object[] o : all) { Town t = (Town) o[1]; var at = Trial.blocks(t); List<int[]> foot = new ArrayList<>(); for (int[] b : at) if (b[1] == 0) foot.add(b);
                    double mx = foot.stream().mapToInt(b -> b[0]).average().orElse(0), mz = foot.stream().mapToInt(b -> b[2]).average().orElse(0); foot.sort(Comparator.comparingDouble(b -> Math.atan2(b[2] - mz, b[0] - mx)));
                    Frame f = Frame.around(t, new int[]{foot.get(0)[0]}, new int[]{0}, new int[]{foot.get(0)[2]}, 1, 64); int one = -1, k = 0, fe = 0;
                    for (; k < foot.size() && one < 0; k++) { int[] b = foot.get(k); f.remove(b[0], b[1], b[2]); for (int s = 0; s < 600 && !f.quiet(); s++) f.step(1 / 60.0); fe = f.loose.stream().mapToInt(l -> l.nodes().length).sum() + f.crushed.size(); if (fe > 0) one = k + 1; }
                    int all1 = -1; for (k = 1; k <= foot.size() && all1 < 0; k++) if (Trial.falls(t, at, 1, foot.subList(0, k)) > 0) all1 = k;
                    say("%s: A, one Frame kept, block by block: at %d (%d fell); B, all at once from the proven house: at %d", o[0], one, fe, all1); }
            }
            case "reach" -> {
                for (Stuff m : new Stuff[]{Stuffs.BRICK, Stuffs.BOARDS, Stuffs.CONCRETE, Stuffs.LOG}) { StringBuilder r = new StringBuilder(m.name() + " mass " + m.mass() + " brick " + Stuffs.BRICK.mass());
                    // bare arm out of a pier: built complete, held by a post at its end that is then taken
                    for (int law = 0; law < 3; law++) { int last = 0; for (int l = 2; l < 40; l++) { Town t = new Town().box(-3, 0, -2, 0, 9, 2, Stuffs.CONCRETE).box(1, 9, 0, l, 9, 0, m).box(l + 1, 0, 0, l + 1, 9, 0, m); List<int[]> at = Trial.blocks(t), take = Trial.blocks(t, l + 1, 0, 0, l + 1, 9, 0);
                            int fell; if (law == 0) fell = Trial.falls(t, at, 0, take); else { Solid s = new Solid(t, at, 1); if (law == 2) for (int i = 0; i < s.n; i++) if (s.y[i] == 9 && s.x[i] > 0) s.f[6 * i + 1] -= Stuffs.BRICK.mass() * 9.81; s.solve(1e-5); s.prove(Trial.MARGIN); for (int[] p : take) s.take(s.at(p[0], p[1], p[2])); fell = s.run(1e-5).size(); }
                            if (fell > 0) break; last = l; } r.append(law == 0 ? " | A longest arm " : law == 1 ? " | B own weight " : " | B with a brick on each ").append(last); } say("%s", r); }
                for (int ribs = 0; ribs < 2; ribs++) { StringBuilder r = new StringBuilder("bridge " + (ribs == 0 ? "plain" : "ribs") + " B with a brick's weight on each deck block, survives:"); int last = 0; for (int h = 3; h < 20; h++) { Town t = Trial.span(h, ribs == 1); var at = Trial.blocks(t); Solid s = new Solid(t, at, 1); for (int i = 0; i < s.n; i++) if (s.y[i] == 6 + ribs) s.f[6 * i + 1] -= Stuffs.BRICK.mass() * 9.81; s.solve(1e-5); s.prove(Trial.MARGIN); for (int[] p : Trial.blocks(t, h + 1, 0, 0, h + 1, 5, 4)) s.take(s.at(p[0], p[1], p[2])); if (s.run(1e-5).size() > 0) break; last = 2 * h + 1; } say("%s %d", r, last); }
            }
            case "brace" -> {
                for (int how = 0; how < 3; how++) { Town t = Trial.storeys(how); var at = Trial.blocks(t); StringBuilder r = new StringBuilder("how " + how); for (double[] d : new double[][]{{1, 0}, {-1, 0}, {0, 1}}) { double[] b = Trial.bears(t, at, 1, 20, Trial.quake(d[0], d[1])); r.append(String.format(Locale.ROOT, " (%.0f,%.0f): %.2f / %.2f", d[0], d[1], b[0], b[1])); } say("%s", r); }
            }
            case "house" -> {
                Town t = new Town().box(10, 20, 10, 25, 20, 25, Stuffs.CONCRETE).box(10, 21, 10, 25, 24, 10, Stuffs.BRICK).box(10, 21, 25, 25, 24, 25, Stuffs.BRICK).box(10, 25, 10, 25, 25, 25, Stuffs.BOARDS);
                List<int[]> at = Trial.blocks(t, 0, 0, 0, 80, 130, 45);
                for (int k = 0; k < 30; k++) { int[] m = at.get((int) (Break.hash(k, 3, 9) * at.size())); int f = Trial.falls(t, at, 1, List.of(m)); if (f > 8) say("random %d mined %s: %d fell", k, Arrays.toString(m), f); }
                Solid s = new Solid(t, at, 1); StringBuilder r = new StringBuilder("holds:"); List<int[]> hs = new ArrayList<>(); for (int e = s.faces; e < s.g.m; e++) { int i = s.g.a[e]; hs.add(new int[]{s.x[i], s.y[i], s.z[i]}); } 
                for (int k = 0; k < 5; k++) { List<int[]> p = new ArrayList<>(at); if (k > 0) Collections.shuffle(p, new Random(k)); r = new StringBuilder("order " + k + " mine each hold of order 0:"); for (int[] h : hs) r.append(" " + Arrays.toString(h) + "=" + fellB(t, p, List.of(h), 1e-6).size()); say("%s", r); }
            }
            case "group" -> {
                Town s = Trial.storeys(0); var at = Trial.blocks(s); var take = Trial.blocks(s, 0, 0, 0, 5, 3, 5); Town b = Buildings.bridge(); var bt = Trial.blocks(b); var bk = Trial.blocks(b, 17, 0, 0, 18, 10, 6);
                Solid.tough = Double.parseDouble(a[1]);
                for (double w : new double[]{.8, .85, .9, .95, .99}) { StringBuilder r = new StringBuilder("tough " + a[1] + " group " + w + " corner"); Solid.worstFirst = w; for (double k : new double[]{.3, .5}) { Solid.strength = k; r.append(String.format(Locale.ROOT, " x%.2f:%d", k, fellB(s, at, take, 1e-4).size())); }
                    r.append(" | bridge pier"); for (double k : new double[]{.3, .5, 1}) { Solid.strength = k; r.append(String.format(Locale.ROOT, " x%.2f:%d", k, fellB(b, bt, bk, 1e-4).size())); } say("%s", r); }
            }
            case "store" -> {
                int one = 0, need = 0, joints = 0; try (var l = java.nio.file.Files.list(java.nio.file.Path.of("build/in"))) { for (var p : l.sorted().toList()) { var o = Trial.read(p); if (o.at().size() < 60) continue; Solid s = new Solid(o.town(), o.at(), 1); s.solve(1e-4); one += s.prove(Trial.MARGIN); joints += s.faces; for (int e = 0; e < s.faces; e++) if (s.proven[0][e] != 1 || s.proven[1][e] != 1 || s.proven[2][e] != 1) need++; } }
                say("joints %d, past their strength %d, whose proof is raised at margin 1.5: %d", joints, one, need);
            }
            case "break" -> {
                Town wall = new Town().box(0, 0, 0, 12, 5, 0, Stuffs.BRICK), rib = new Town().box(0, 0, 0, 12, 5, 0, Stuffs.BRICK); for (int x = 0; x <= 12; x += 4) for (int k = 1; k <= 2; k++) rib.box(x, 0, k, x, 5 - k, k, Stuffs.BRICK);
                for (Town t : new Town[]{wall, rib}) for (int[] d : new int[][]{{0, 1}, {0, -1}, {1, 0}}) { double lo = 0, hi = 1e7; for (int k = 0; k < 50; k++) { double m = (lo + hi) / 2; boolean any = false; for (int x = 0; x < 13; x++) for (int y = 0; y < 6; y++) any |= Break.breaks(Break.ask(t, x, y, 0, m, m * 2, d[0], 0, d[1])); if (any) hi = m; else lo = m; } say("%s wall, wave along x %d z %d, 2 s long: first block breaks at %.1f kN/m2 incident", t == wall ? "free" : "ribbed", d[0], d[1], hi / 1000); }
            }
        }
        say("(%.0f s)", (System.nanoTime() - t0) / 1e9);
    }
}
