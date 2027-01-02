package ua.zentix.laws.v1;

import java.util.*;

/** What the unchangeable things are made of. Not part of the language: open here only because the rough core reads it; the real jar does not export it. */
public final class Values {
    private Values() {}
    public record P(String world, UUID frame, double x, double y, double z) implements Place {}
    public record C(UUID id, String mod, UUID player, Set<String> spared) implements Cause {
        public Cause spares(String k) { Set<String> s = new TreeSet<>(spared); s.add(k); return new C(id, mod, player, s); }
        public boolean may(String k) { return !spared.contains(k); }
    }
    public record G(Place at, double radius, Cause by, Map<String, Double> put, double heat, double light, double[] push, double over) implements Gift {
        public Gift put(String s, double kg) { num(kg); Map<String, Double> m = new TreeMap<>(put); m.merge(s, kg, Double::sum); return new G(at, radius, by, m, heat, light, push, over); }
        public Gift heat(double j) { return new G(at, radius, by, put, heat + num(j), light, push, over); }
        public Gift light(double j) { if (num(j) < 0) throw new IllegalArgumentException("light " + j); return new G(at, radius, by, put, heat, light + num(j), push, over); }
        public Gift push(double x, double y, double z) { return new G(at, radius, by, put, heat, light, new double[]{push[0] + num(x), push[1] + num(y), push[2] + num(z)}, over); }
        public Gift over(double s) { if (num(s) < 0) throw new IllegalArgumentException("seconds " + s); return new G(at, radius, by, put, heat, light, push, s); }
        public Gift steady() { return new G(at, radius, by, put, heat, light, push, Double.POSITIVE_INFINITY); }
    }
    public record R(Place at, double radius, Cause by, Map<String, Double> times, Map<String, double[]> plus, boolean stick, double over) implements Rule {
        public Rule times(String q, double f) { if (!(f >= 0)) throw new IllegalArgumentException(q + " times " + f); Map<String, Double> m = new TreeMap<>(times); m.merge(q, f, (a, b) -> a * b); return new R(at, radius, by, m, plus, stick, over); }
        public Rule plus(String q, double x, double y, double z) { Map<String, double[]> m = new TreeMap<>(plus); m.merge(q, new double[]{num(x), num(y), num(z)}, (a, b) -> new double[]{a[0] + b[0], a[1] + b[1], a[2] + b[2]}); return new R(at, radius, by, times, m, stick, over); }
        public Rule sticks() { return new R(at, radius, by, times, plus, true, over); }
        public Rule over(double s) { if (num(s) < 0) throw new IllegalArgumentException("seconds " + s); return new R(at, radius, by, times, plus, stick, s); }
    }
    static double num(double v) { if (Double.isNaN(v) || Double.isInfinite(v)) throw new IllegalArgumentException("not a number: " + v); return v; }
    static Place place(String w, UUID f, double x, double y, double z) { return new P(Objects.requireNonNull(w), f, num(x), num(y), num(z)); }
    static Cause cause(String mod, UUID id, UUID player) { return new C(Objects.requireNonNull(id), Objects.requireNonNull(mod), player, Set.of()); }
    static double size(double r) { if (num(r) < 0) throw new IllegalArgumentException("radius " + r); return r; }
    static Gift gift(Place p, double r, Cause c) { return new G(p, size(r), c, Map.of(), 0, 0, new double[3], 0); }
    static Rule rule(Place p, double r, Cause c) { return new R(p, size(r), c, Map.of(), Map.of(), false, Double.POSITIVE_INFINITY); }
}
