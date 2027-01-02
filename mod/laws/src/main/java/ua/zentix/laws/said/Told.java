package ua.zentix.laws.said;

import ua.zentix.laws.v1.*;

import java.util.Map;

record Told(String what, Place at, long tick, Cause cause, Map<String, Double> numbers, Map<String, String> names) implements News {
    @Override public double get(String number) { return numbers.getOrDefault(number, Double.NaN); }
    @Override public String text(String name) { return names.getOrDefault(name, ""); }
}
