package ua.zentix.laws.said;

import ua.zentix.laws.v1.Reading;

import java.util.Map;
import java.util.function.Function;

/** @param more what the world itself knows, asked when it is wanted */
record Read(boolean known, Map<String, Double> numbers, Map<String, String> names, Function<String, Double> more, Function<String, double[]> ways) implements Reading {
    static Read no(String why) { return new Read(false, Map.of(), Map.of("why", why), w -> Double.NaN, w -> null); }
    @Override public double get(String what) { Double v = numbers.get(what); return v != null ? v : more.apply(what); }
    @Override public double[] way(String what) { double[] v = ways.apply(what); return v != null ? v : new double[]{Double.NaN, Double.NaN, Double.NaN}; }
    @Override public String text(String what) { return names.getOrDefault(what, ""); }
}
