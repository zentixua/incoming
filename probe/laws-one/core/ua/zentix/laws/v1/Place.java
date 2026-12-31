package ua.zentix.laws.v1;

/** Where: a world by its name, a frame (a moving craft, or null: the world itself), a position in it. */
public interface Place {
    static Place of(String world, double x, double y, double z) { return Values.place(world, null, x, y, z); }
    static Place on(String world, java.util.UUID frame, double x, double y, double z) { return Values.place(world, frame, x, y, z); }
    String world();
    java.util.UUID frame();
    double x();
    double y();
    double z();
}
