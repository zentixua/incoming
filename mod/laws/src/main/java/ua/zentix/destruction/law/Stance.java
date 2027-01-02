package ua.zentix.destruction.law;

/** Where a craft is: own axes to the world's, as its mod says it each tick, with its speed and spin. */
public final class Stance {
    /** Columns: the craft's axes in the world. */
    final double[] r = new double[9];
    /** The own point that lies at {@link #at} in the world. */
    final double[] middle, at, speed = new double[3], spin = new double[3];

    Stance(double[] middle, double[] at) { this.middle = middle; this.at = at; r[0] = r[4] = r[8] = 1; }

    static Stance still() { return new Stance(new double[3], new double[3]); }

    /** @param axes the craft's axes in the world, by columns; speed of the point {@code middle}, m/s; spin, rad/s */
    public static Stance of(double[] middle, double[] at, double[] axes, double[] speed, double[] spin) { Stance p = new Stance(middle, at); System.arraycopy(axes, 0, p.r, 0, 9); System.arraycopy(speed, 0, p.speed, 0, 3); System.arraycopy(spin, 0, p.spin, 0, 3); return p; }

    /** The same, where the craft's own places are counted from elsewhere. */
    Stance moved(double x, double y, double z) { Stance p = new Stance(new double[]{middle[0] + x, middle[1] + y, middle[2] + z}, at.clone()); System.arraycopy(r, 0, p.r, 0, 9); System.arraycopy(speed, 0, p.speed, 0, 3); System.arraycopy(spin, 0, p.spin, 0, 3); return p; }

    /** Turned by so many degrees about an axis of the world, after what it was turned by before. Whole quarters are exact. */
    Stance turn(double degrees, double ax, double ay, double az) {
        double c = degrees % 90 == 0 ? new double[]{1, 0, -1, 0}[Math.floorMod((int) (degrees / 90), 4)] : StrictMath.cos(Math.toRadians(degrees)), s = degrees % 90 == 0 ? new double[]{0, 1, 0, -1}[Math.floorMod((int) (degrees / 90), 4)] : StrictMath.sin(Math.toRadians(degrees)), l = Math.sqrt(ax * ax + ay * ay + az * az);
        ax /= l; ay /= l; az /= l;
        double[] q = {c + ax * ax * (1 - c), ax * ay * (1 - c) - az * s, ax * az * (1 - c) + ay * s, ay * ax * (1 - c) + az * s, c + ay * ay * (1 - c), ay * az * (1 - c) - ax * s, az * ax * (1 - c) - ay * s, az * ay * (1 - c) + ax * s, c + az * az * (1 - c)};
        double[] n = new double[9];
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) for (int k = 0; k < 3; k++) n[3 * i + j] += q[3 * i + k] * r[3 * k + j];
        System.arraycopy(n, 0, r, 0, 9);
        return this;
    }

    Stance moves(double x, double y, double z) { speed[0] = x; speed[1] = y; speed[2] = z; return this; }

    /** So many seconds later, if nothing else is said. */
    Stance later(double t) {
        Stance p = new Stance(middle, new double[]{at[0] + t * speed[0], at[1] + t * speed[1], at[2] + t * speed[2]});
        System.arraycopy(r, 0, p.r, 0, 9);
        System.arraycopy(speed, 0, p.speed, 0, 3);
        System.arraycopy(spin, 0, p.spin, 0, 3);
        double w = Math.sqrt(spin[0] * spin[0] + spin[1] * spin[1] + spin[2] * spin[2]);
        return w * Math.abs(t) < 1e-12 ? p : p.turn(Math.toDegrees(w * t), spin[0], spin[1], spin[2]);
    }

    void world(double x, double y, double z, double[] to) {
        x -= middle[0]; y -= middle[1]; z -= middle[2];
        to[0] = r[0] * x + r[1] * y + r[2] * z + at[0];
        to[1] = r[3] * x + r[4] * y + r[5] * z + at[1];
        to[2] = r[6] * x + r[7] * y + r[8] * z + at[2];
    }
    void own(double x, double y, double z, double[] to) {
        x -= at[0]; y -= at[1]; z -= at[2];
        to[0] = r[0] * x + r[3] * y + r[6] * z + middle[0];
        to[1] = r[1] * x + r[4] * y + r[7] * z + middle[1];
        to[2] = r[2] * x + r[5] * y + r[8] * z + middle[2];
    }
    /** A way, not a place. */
    double[] out(double x, double y, double z) { return new double[]{r[0] * x + r[1] * y + r[2] * z, r[3] * x + r[4] * y + r[5] * z, r[6] * x + r[7] * y + r[8] * z}; }
    double[] in(double x, double y, double z) { return new double[]{r[0] * x + r[3] * y + r[6] * z, r[1] * x + r[4] * y + r[7] * z, r[2] * x + r[5] * y + r[8] * z}; }
    /** How fast a place of the world goes that hangs on it. */
    double[] speed(double x, double y, double z) {
        x -= at[0]; y -= at[1]; z -= at[2];
        return new double[]{speed[0] + spin[1] * z - spin[2] * y, speed[1] + spin[2] * x - spin[0] * z, speed[2] + spin[0] * y - spin[1] * x};
    }
}
