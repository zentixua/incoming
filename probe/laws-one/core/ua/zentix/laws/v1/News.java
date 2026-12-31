package ua.zentix.laws.v1;

/** One change: what, where, whose, with its numbers ("push" N·s, "pressure" Pa, "bore", "bears") and names ("was", "now", "body"). */
public interface News {
    String what();
    Place at();
    Cause cause();
    double get(String number);
    String text(String name);
}
