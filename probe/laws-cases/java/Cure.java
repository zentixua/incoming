package ua.zentix.destruction.law;

import java.util.*;
import java.util.function.UnaryOperator;
import java.util.stream.*;

/**
 * For each miss: is there one number that brings it into its band, and what does that number then push out of theirs? The numbers are the table's (bending, crushing, the hold of the support law, by stuff or for all) and the solid's own
 * (run.sh makes them variables). Needs KNOBS=1. A miss that no number reaches is the law's, or the plan's.
 */
final class Cure {
    static final double[] BY = {.1, .15, .25, .4, .6, .8, 1.25, 1.6, 2.5, 4, 6, 10};
    record Knob(String name, UnaryOperator<Stuff> as, String field) {}

    static Stuff with(Stuff s, double bend, double crush, double pull) {
        Stuff.Hold h = s.hold();
        return new Stuff(s.name(), s.form(), s.density(), s.thickness(), s.bend() * bend, s.turn(), s.opens(), s.cover(), s.cut(), s.natural(), s.rubble(), new Stuff.Hold(h.weight(), h.shear(), h.pull() * pull, h.crush() * crush, h.stiffUp(), h.stiffSide()));
    }

    static UnaryOperator<Stuff> as(String stuff, int what, double by) {
        Map<Stuff, Stuff> kept = new java.util.concurrent.ConcurrentHashMap<>();
        return s -> s.form() == Stuff.Form.VOID || !stuff.equals("all") && !stuff.equals(s.name()) ? s : kept.computeIfAbsent(s, q -> with(q, what == 0 ? by : 1, what == 1 ? by : 1, what == 2 ? by : 1));
    }

    static void set(String field, double v) { try { var f = Stand.class.getDeclaredField(field); f.setAccessible(true); f.setDouble(null, v); } catch (ReflectiveOperationException e) { throw new IllegalStateException(field, e); } }
    static double get(String field) { try { var f = Stand.class.getDeclaredField(field); f.setAccessible(true); return f.getDouble(null); } catch (ReflectiveOperationException e) { throw new IllegalStateException(field, e); } }

    /** What is in its band: our cases and the twenty, those with a charge left out for time. */
    static Map<String, Boolean> state(UnaryOperator<Stuff> as, Collection<String> only) {
        Map<String, Boolean> m = new java.util.concurrent.ConcurrentSkipListMap<>();
        CASES.parallelStream().filter(c -> !(c.event() instanceof Real.Gift) && (only == null || only.contains(c.id()))).forEach(c -> m.put(c.id(), Exam.judge(c, as).ok()));
        Real.ratios().parallelStream().filter(c -> only == null || only.contains(c.id())).forEach(c -> m.put(c.id(), Exam.judge(c, as).ok()));
        if (only == null) IntStream.range(0, TWENTY.size()).parallel().forEach(i -> {
            Twenty.Case c = TWENTY.get(i);
            if (c.cause().at() != null) return;
            List<int[]> at = AT.get(i);
            Collection<int[]> lost = Door.lost(Exam.of(c.town(), at, as), at, c.cause().take(), null, 0, c.cause().g(), 1);
            boolean ok = true;
            for (Twenty.Band b : c.bands()) {
                long of = at.stream().filter(p -> Twenty.in(b.box(), p) && !(c.cause().take() != null && Twenty.in(c.cause().take(), p))).count(), gone = lost.stream().filter(p -> Twenty.in(b.box(), p)).count();
                double q = of == 0 ? 0 : (double) gone / of;
                ok &= q >= b.low() - 1e-9 && q <= b.high() + 1e-9;
            }
            m.put("t" + c.building() + "." + i, ok);
        });
        return m;
    }

    static final List<Real.Case> CASES = Real.cases();
    static final List<Twenty.Case> TWENTY = Twenty.cases();
    static final List<List<int[]>> AT = TWENTY.stream().map(c -> Trial.blocks(c.town(), -2, 0, -2, 60, 60, 40)).toList();

    /** The whole of it, charges too, with the numbers said: stuff what times, ... */
    static void whole(String[] a) {
        UnaryOperator<Stuff> as = s -> s;
        for (int i = 0; i + 2 < a.length; i += 3) { UnaryOperator<Stuff> was = as, next = as(a[i], List.of("bend", "crush", "reach").indexOf(a[i + 1]), Double.parseDouble(a[i + 2])); as = s -> next.apply(was.apply(s)); }
        UnaryOperator<Stuff> all = as;
        Map<String, Exam.Result> m = Exam.all(all), two = Exam.all(all, Real.again(), Real.ratiosAgain());
        two.values().stream().filter(r -> !r.ok()).forEach(r -> System.out.println(r.line()));
        System.out.println("second sitting " + two.values().stream().filter(Exam.Result::ok).count() + " of " + two.size());
        m.values().stream().filter(r -> !r.ok()).forEach(r -> System.out.println(r.line()));
        System.out.println(String.join(" ", a) + ": " + m.values().stream().filter(Exam.Result::ok).count() + " of " + m.size() + " in their bands");
        // Joined takes its charge out of the same door
        Twenty.judge((t, at, take, charge, kg, g, fine) -> Joined.lost(Exam.of(t, at, all), at, take, charge, kg, g, fine), l -> { if (!l.startsWith("ok")) System.out.println(l); });
    }

    public static void main(String[] a) {
        if (a.length > 0) { whole(a); return; }
        Map<String, Boolean> now = state(null, null);
        Set<String> out = now.entrySet().stream().filter(e -> !e.getValue()).map(Map.Entry::getKey).collect(Collectors.toCollection(TreeSet::new));
        System.out.println("out today: " + out + "; rows with a charge or heat are not asked here: run.sh Cure <stuff> <bend, crush or reach> <times> asks all");
        List<String> names = new ArrayList<>();
        for (String s : new String[]{"brick", "masonry", "concrete", "boards", "log", "all"}) for (String w : new String[]{"bend", "crush", "reach"}) names.add(s + " " + w);
        for (String f : new String[]{"REACH", "MARGIN", "USUAL", "BOTH", "SHEAR", "BRITTLE", "NAILS"}) names.add(f);
        Map<String, List<String>> cures = new TreeMap<>();
        for (String n : names) for (double by : BY) {
            String[] w = n.split(" ");
            UnaryOperator<Stuff> as = w.length == 1 ? null : as(w[0], List.of("bend", "crush", "reach").indexOf(w[1]), by);
            double was = w.length == 1 ? get(n) : 0;
            if (w.length == 1) set(n, was * by);
            Map<String, Boolean> m = state(as, out);
            List<String> cured = m.entrySet().stream().filter(Map.Entry::getValue).map(Map.Entry::getKey).toList();
            if (!cured.isEmpty()) {
                List<String> lost = state(as, null).entrySet().stream().filter(e -> !e.getValue() && now.get(e.getKey())).map(Map.Entry::getKey).toList();
                for (String c : cured) cures.computeIfAbsent(c, q -> new ArrayList<>()).add(String.format(Locale.ROOT, "%s x%.3g%s", n, by, lost.isEmpty() ? " (nothing else goes out of what is asked here)" : " (out: " + String.join(" ", lost) + ")"));
            }
            if (w.length == 1) set(n, was);
        }
        for (String o : out) { System.out.println(o + (cures.containsKey(o) ? ":" : ": no single number")); for (String s : cures.getOrDefault(o, List.of())) System.out.println("    " + s); }
    }
}
