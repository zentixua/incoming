package ua.zentix.destruction.law;
import java.nio.file.*;
import java.util.*;
import java.util.stream.*;
/** The cases the other roads' authors wrote down before they ran them (theirs/cases), put to any law. Args: law, files. */
final class Theirs {
    public static void main(String[] a) throws Exception {
        Twenty.Law law = (Twenty.Law) Class.forName("ua.zentix.destruction.law." + a[0]).getDeclaredConstructor().newInstance();
        Map<String, Stuff> by = new HashMap<>();
        for (var f : Stuffs.class.getFields()) if (f.get(null) instanceof Stuff s) by.put(s.name(), s);
        for (String file : Arrays.copyOfRange(a, 1, a.length)) {
            List<String> l = Files.readAllLines(Path.of(file));
            List<String> out = IntStream.range(0, l.size() / 2).parallel().mapToObj(k -> {
                String[] h = l.get(2 * k).split("\\|"), c = h[2].split(" ");
                Town t = new Town();
                List<int[]> at = new ArrayList<>();
                for (String s : l.get(2 * k + 1).split(";")) { String[] q = s.split(" "); int[] p = {Integer.parseInt(q[0]), Integer.parseInt(q[1]), Integer.parseInt(q[2])}; t.set(p[0], p[1], p[2], Objects.requireNonNull(by.get(q[3]), q[3])); at.add(p); }
                int[] take = c[0].equals("take") ? ints(c, 1) : null, charge = c[0].equals("charge") ? ints(c, 2) : null;
                long z = System.nanoTime();
                Collection<int[]> lost;
                try { lost = law.lost(t, at, take, charge, charge == null ? 0 : Double.parseDouble(c[1]), c[0].equals("shake") ? Double.parseDouble(c[1]) : 0, 1); } catch (UnsupportedOperationException e) { return "OUT  " + h[1] + ": cannot be said"; }
                boolean ok = true;
                StringBuilder s = new StringBuilder();
                for (String w : h[3].split("/")) {
                    String[] q = w.split(" ");
                    int[] b = ints(Arrays.copyOf(q, 6), 0);
                    double lo = Double.parseDouble(q[6]), hi = Double.parseDouble(q[7]);
                    long of = at.stream().filter(p -> Twenty.in(b, p)).count(), gone = lost.stream().filter(p -> Twenty.in(b, p)).count(), cut = take == null ? 0 : at.stream().filter(p -> Twenty.in(b, p) && Twenty.in(take, p)).count();
                    double r = gone / (double) Math.max(1, of - cut), r2 = gone / (double) Math.max(1, of);
                    boolean in = Math.max(r, r2) >= lo - 1e-9 && Math.min(r, r2) <= hi + 1e-9;
                    ok &= in;
                    s.append(String.format(Locale.ROOT, " | %d of %d = %.1f %% (%.1f to %.1f)%s", gone, of, 100 * r, 100 * lo, 100 * hi, in ? "" : " <-"));
                }
                return String.format(Locale.ROOT, "%s %-60s%s [%.2f s]", ok ? "ok  " : "OUT ", h[1], s, (System.nanoTime() - z) / 1e9);
            }).toList();
            out.forEach(System.out::println);
            System.out.println(Path.of(file).getFileName() + ": " + out.stream().filter(s -> s.startsWith("ok")).count() + " of " + out.size() + " as written down");
        }
    }
    static int[] ints(String[] s, int from) { return Arrays.stream(s, from, s.length).mapToInt(Integer::parseInt).toArray(); }
}
