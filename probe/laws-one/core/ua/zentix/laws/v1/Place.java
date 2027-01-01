package ua.zentix.laws.v1;

import java.util.UUID;

/** Where: a world by its name, a frame (anything that moves and has an id: a craft, a creature; its middle is 0, 0, 0; null: the world itself; a ball about it lies in the world where the frame is now and holds for all in it, whatever its frame), a position in it. In a creature's frame 0, 0, 0 with a ball of radius 0 is that creature, and the block it stands in. Two places are equal when all of it is. */
public interface Place {
    /** {@code frame} null: the world itself, said on purpose. */
    static Place of(String world, UUID frame, double x, double y, double z) { return Values.place(world, frame, x, y, z); }
    String world();
    UUID frame();
    double x();
    double y();
    double z();
}
