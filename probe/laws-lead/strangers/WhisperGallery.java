import java.util.*;
import ua.zentix.laws.v1.*;

/** Idea 18, a whispering gallery: an oval hall; what is said in one focus is heard in the other, and not half way. */
public final class WhisperGallery {
    static final String W = "overworld";
    static int n;
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static Cause by() { return Cause.of("gallery", new UUID(18, ++n), null); }
    static void say(String s, Object... a) { System.out.printf(Locale.ROOT, s + "%n", a); }
    static final int NX = 48, NY = 10, NZ = 40;
    static final double MX = 24.5, MZ = 20.5, A = 20, B = 16, F = Math.sqrt(A * A - B * B);   // foci 12 from the middle

    static Core hall(boolean oval) {
        Core c = new Core(W, NX, NY, NZ);
        c.box(0, 0, 0, NX - 1, 0, NZ - 1, "stone");
        if (!oval) return c;
        for (int x = 0; x < NX; x++) for (int z = 0; z < NZ; z++) {
            double e = Math.pow((x + .5 - MX) / A, 2) + Math.pow((z + .5 - MZ) / B, 2);
            c.box(x, 1, z, x, e > 1 ? 4 : 1, z, e > 1 ? "stone" : null);
            c.box(x, 4, z, x, 4, z, "stone");
        }
        return c;
    }

    /** Peaks of |pressure| after every tick, in the far focus and at other places; "struck" for listeners there, in case it tells the peak between ticks. */
    static double[] run(boolean oval, double joules) {
        Core c = hall(oval);
        Place[] ears = {p(MX + F, 2.5, MZ), p(MX, 2.5, MZ), p(MX + F / 2, 2.5, MZ), p(MX + F, 2.5, MZ + 7)};
        double[] most = new double[ears.length]; int[] struck = {0};
        for (Place e : ears) { Core.Body b = new Core.Body(); b.name = "listener"; b.x = e.x(); b.y = 1; b.z = e.z(); c.bodies.add(b); }
        double[] told = {0, 0}; c.hear("struck", e -> { struck[0]++; told[e.at().x() > MX + F - 1 && e.at().z() < MZ + 2 ? 0 : 1] = Math.max(told[e.at().x() > MX + F - 1 && e.at().z() < MZ + 2 ? 0 : 1], e.get("pressure")); });
        c.give(Gift.at(p(MX - F, 2.5, MZ), 0, by()).heat(joules), 0);
        for (int i = 0; i < 12; i++) { c.step(); for (int k = 0; k < ears.length; k++) most[k] = Math.max(most[k], Math.abs(c.read(ears[k]).get("pressure"))); }
        say("  %-10s %8.0e J: far focus %.3g Pa, middle %.3g, half way to it %.3g, seven beside it %.3g; told 'struck' %d, with %.3g Pa at the focus, %.3g at most elsewhere", oval ? "oval hall" : "open field", joules, most[0], most[1], most[2], most[3], struck[0], told[0], told[1]);
        return most;
    }

    /** What the mod must do itself: read the walls and send its own rays, one echo each. Share of all rays that pass within 1.5 m of a place. Nothing of it is the laws' doing. */
    static double rays(Core c, double lx, double lz) {
        int hit = 0, all = 3600;
        for (int k = 0; k < all; k++) {
            double x = MX - F, z = MZ, dx = Math.cos(2 * Math.PI * k / all), dz = Math.sin(2 * Math.PI * k / all); boolean heard = false;
            for (int leg = 0; leg < 2 && !heard; leg++) {
                for (int s = 0; s < 600; s++) {
                    if (wall(c, x + dx * .1, z + dz * .1)) break;
                    x += dx * .1; z += dz * .1;
                    if (Math.hypot(x - lx, z - lz) < 1.5) { heard = true; break; }
                }
                double nx = 0, nz = 0;                                    // blocks are steps: the wall's face is taken over three metres round
                for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) if (i * i + j * j < 12 && wall(c, x + i, z + j)) { nx -= i; nz -= j; }
                double l = Math.hypot(nx, nz); if (l == 0) break;
                double d = (dx * nx + dz * nz) / l; if (d >= 0) break;
                dx -= 2 * d * nx / l; dz -= 2 * d * nz / l;
            }
            if (heard) hit++;
        }
        return 100. * hit / all;
    }
    static boolean wall(Core c, double x, double z) { Reading r = c.read(p(x, 2.5, z)); return r.known() && !r.text("matter").isEmpty(); }

    public static void main(String[] a) {
        say("WHISPER GALLERY");
        say(" by the laws' air: a warm breath in one focus (a whisper is about 1e-5 J)");
        for (double j : new double[]{1e-5, 1, 1e4, 1e6}) { double[] in = run(true, j), out = run(false, j); say("    the far focus hears %.1f times what it does in the open, %.2f times the middle of the hall", in[0] / out[0], in[0] / in[1]); }
        say(" by the mod's own rays over what read() says of the walls (share of the voice within 1.5 m, one echo)");
        for (String k : List.of("oval hall", "open field", "oval hall, a screen before the far focus")) {
            Core c = hall(!k.equals("open field"));
            if (k.contains("screen")) { int x = (int) (MX + F) - 4; c.box(x, 1, 14, x, 3, 27, "stone"); }
            for (int i = 0; i < 2; i++) c.step();
            say("  %s: far focus %.1f %%, middle %.1f %%, seven beside the focus %.1f %%", k, rays(c, MX + F, MZ), rays(c, MX, MZ), rays(c, MX + F, MZ + 7));
        }
    }
}
