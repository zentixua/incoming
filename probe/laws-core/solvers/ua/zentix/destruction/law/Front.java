package ua.zentix.destruction.law;

import front.OneFront;
import ua.zentix.base.api.Shock;

/** The door to {@link OneFront} as it is: one charge over the land as it stands, what it breaks on its way, and what it brings to a face. */
public final class Front {
    public interface Land { Stuff at(int x, int y, int z); int top(int x, int z); int low(); int high(); }
    public interface Gone { void at(int x, int y, int z); }
    /** What a face gets: Pa, N·s on a square metre, seconds after the burst. */
    public record Brings(double peak, double push, double after) {}

    private static final int[][] D = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    private final OneFront.Wave wave;
    private final OneFront front;
    private final int x, y, z;

    /** Counted from the charge, so that no number of the answer hangs on where in the world it lies. */
    public Front(Land land, int x, int y, int z, double kg, Gone gone) {
        this.x = x; this.y = y; this.z = z;
        wave = OneFront.Wave.tnt(kg);
        front = new OneFront(new OneFront.Land() {
            public Stuff at(int a, int b, int c) { return land.at(a + x, b + y, c + z); }
            public int top(int a, int c) { return land.top(a + x, c + z) - y; }
            public int low() { return land.low() - y; }
            public int high() { return land.high() - y; }
        }, 0, 0, 0, wave, reach(kg));
        front.field((a, b, c, s) -> gone.at(a + x, b + y, c + z));
    }

    public static int reach(double kg) { return OneFront.reach(kg, true); }

    /** Null: next to nothing. */
    public Brings brings(int bx, int by, int bz, int face) {
        int dx = bx + D[face][0] - x, dy = by + D[face][1] - y, dz = bz + D[face][2] - z;
        double r = Math.max(.5, Math.sqrt(dx * dx + dy * dy + dz * dz)), p = wave.peak(r) * front.share(dx, dy, dz, false), i = wave.impulse(r) * front.share(dx, dy, dz, true);
        if (p < 100) return null;
        double on = Break.onFace(p, Math.max(0, -(dx * D[face][0] + dy * D[face][1] + dz * D[face][2]) / r));
        return new Brings(Math.rint(on), Math.rint(i * on / p * 1000) / 1000, arrives(wave, r));
    }

    public static double arrives(double kg, double r) { return arrives(OneFront.Wave.tnt(kg), r); }
    private static double arrives(OneFront.Wave w, double r) { double s = 0; for (double a = .05; a < r; a += .1) s += .1 / Shock.front(w.peak(a)); return Math.rint(s * 1e6) / 1e6; }
}
