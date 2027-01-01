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
        c.hear("struck", e -> struck[0]++);
        c.give(Gift.at(p(MX - F, 2.5, MZ), 0, by()).heat(joules), 0);
        for (int i = 0; i < 12; i++) { c.step(); for (int k = 0; k < ears.length; k++) most[k] = Math.max(most[k], Math.abs(c.read(ears[k]).get("pressure"))); }
        say("  %-10s %8.0e J: far focus %.3g Pa, middle %.3g, half way to it %.3g, seven beside it %.3g; told 'struck' %d", oval ? "oval hall" : "open field", joules, most[0], most[1], most[2], most[3], struck[0]);
        return most;
    }

    public static void main(String[] a) {
        say("WHISPER GALLERY");
        for (double j : new double[]{1e-5, 1, 1e4}) { double[] in = run(true, j), out = run(false, j); say("    the far focus hears %.1f times what it does in the open, %.2f times the middle of the hall", in[0] / out[0], in[0] / in[1]); }
    }
}
