package ua.zentix.destruction.run;

import java.util.List;
import java.util.function.IntConsumer;

/** The physics under an event: pieces as rigid bodies among fixed blocks. Made by {@link Physics}; places are from the event's origin. */
public interface Motion {
    /** Is the cell solid. */
    interface Full {
        boolean at(int x, int y, int z);
    }

    /** The cell became solid or free. */
    void changed(int x, int y, int z);

    /** Any cell may have changed. */
    void changed();

    /** What a ball of radius {@code r} touches must stand before the next step. */
    void near(float x, float y, float z, float r);

    /** What the pieces can touch in the next step, of {@code dt} s, must stand before it. */
    void near(List<Piece> all, float dt);

    void add(Piece p);

    void remove(Piece p);

    /** Place, turn and speeds of the bodies into the pieces; {@code then}: told the number of each that has been read, on several threads. */
    void read(List<Piece> all, IntConsumer then);

    /** Gives its body this speed. */
    void speed(Piece p, org.joml.Vector3f v);

    /** Sets a body that is not of the fall where its owner has it, with its speeds; made anew when its shape changed. */
    void put(Hull h);

    /** Its place, turn and speed as the pieces left them. */
    void read(Hull h);

    void remove(Hull h);

    void step(float dt);

    /** What it holds, for the log. */
    String holds();

    /** Frees the native side. */
    void close();
}
