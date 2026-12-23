package ua.zentix.matter;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;

import java.util.List;

/**
 * A moving solid body that matter does not pass: one box or a few in the body's own frame, m. {@link Matter#add(Solid, Motion)} puts it into the air.
 *
 * @param boxes at most {@link #BOXES}; they may touch and overlap
 */
public record Solid(List<Box> boxes) {
    /** Boxes a body may have. */
    public static final int BOXES = 8;

    /**
     * A box in the body's frame.
     *
     * @param x,y,z             its middle
     * @param halfX,halfY,halfZ half its sizes along its own axes
     * @param turn              of the box in the body's frame
     */
    public record Box(double x, double y, double z, double halfX, double halfY, double halfZ, Quaterniondc turn) {
        public Box {
            if (!(halfX > 0 && halfY > 0 && halfZ > 0)) throw new IllegalArgumentException("a box without a size");
            turn = new Quaterniond(turn);
        }

        public Box(double x, double y, double z, double halfX, double halfY, double halfZ) { this(x, y, z, halfX, halfY, halfZ, new Quaterniond()); }
    }

    public Solid {
        boxes = List.copyOf(boxes);
        if (boxes.isEmpty() || boxes.size() > BOXES) throw new IllegalArgumentException(boxes.size() + " boxes");
    }

    /** One box round the body's middle. */
    public static Solid box(double halfX, double halfY, double halfZ) { return new Solid(List.of(new Box(0, 0, 0, halfX, halfY, halfZ))); }

    /**
     * Where the body is. Asked once a step of the flow for a time up to a step ahead of the clock.
     */
    @FunctionalInterface
    public interface Motion {
        /** Fills in the pose at time {@code t} of the body's clock, or the newest pose known with its own time in {@link Pose#when}. */
        void at(double t, Pose out);
    }

    /** Place, turn and motion of a body at one moment; the engine moves it on by its speed and spin. */
    public static final class Pose {
        /** Time this pose is of, s of the body's clock; set to the time asked for before each question. */
        public double when;
        /** The middle of the body's frame in the world. */
        public double x, y, z;
        /** From the body's frame to the world. */
        public final Quaterniond turn = new Quaterniond();
        /** Speed of that middle, m/s, and spin about it, rad/s round the world's axes. */
        public double vx, vy, vz, wx, wy, wz;

        /** It stands where it is. */
        void still() { vx = vy = vz = wx = wy = wz = 0; }

        /** No point of it, up to {@code far} m from its middle, moves or turns faster than the flow can, whatever is said. */
        void tame(double far) {
            double v = Math.sqrt(vx * vx + vy * vy + vz * vz) / 400, w = Math.sqrt(wx * wx + wy * wy + wz * wz) * far / 400;
            if (v > 1) { vx /= v; vy /= v; vz /= v; } if (w > 1) { wx /= w; wy /= w; wz /= w; }
        }

        /** Every number of it is one. */
        boolean sound() { return Double.isFinite(x + y + z + vx + vy + vz + wx + wy + wz + turn.x + turn.y + turn.z + turn.w); }

        /** The pose at {@code t} if speed and spin stay. */
        Pose on(double t) {
            Pose p = new Pose(); double d = t - when, w = Math.sqrt(wx * wx + wy * wy + wz * wz);
            p.when = t; p.x = x + vx * d; p.y = y + vy * d; p.z = z + vz * d; p.vx = vx; p.vy = vy; p.vz = vz; p.wx = wx; p.wy = wy; p.wz = wz;
            p.turn.set(turn); if (w > 0) p.turn.premul(new Quaterniond().rotationAxis(w * d, wx / w, wy / w, wz / w)); p.turn.normalize();
            return p;
        }
    }
}
