package ua.zentix.laws.v1;

/** Whose doing it is, through any chain of consequences. Unchangeable. */
public interface Cause {
    static Cause of(String mod) { return Values.cause(mod); }
    Cause by(java.util.UUID player);
    /** What it may not do: "blocks", "creatures", "fire", or any kind a mod names. */
    Cause spares(String kind);
    java.util.UUID id();
    String mod();
    java.util.UUID player();
    boolean may(String kind);
}
