package ua.zentix.destruction.run;

import org.joml.Quaternionf;
import org.joml.Vector3f;

/** How a piece goes on when nobody says otherwise: the same sum on the server, which then knows what players see, and on the client. */
final class Flight {
    final Vector3f at = new Vector3f(), speed = new Vector3f(), spin = new Vector3f();
    final Quaternionf turn = new Quaternionf();
    /** Lies on something: no gravity. */
    boolean held;

    void go(float dt) {
        if (!held) speed.y -= Collapse.G * dt;
        at.fma(dt, speed);
        float s = spin.length();
        if (s > 1e-4f) turn.premul(new Quaternionf().rotationAxis(s * dt, spin.x / s, spin.y / s, spin.z / s)).normalize();
        speed.mul(1 - .02f * dt);
        spin.mul(1 - .25f * dt);
    }

    void write(Wire w) {
        w.place(at);
        w.turn(turn);
        w.speed(speed);
        w.speed(spin);
    }

    void read(Wire w) {
        w.place(at, true);
        w.turn(turn, true);
        w.speed(speed, true);
        w.speed(spin, true);
    }
}
