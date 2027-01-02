import java.util.*;
import ua.zentix.laws.v1.*;

/** Idea 8, a hydraulic press: a pump on a narrow cylinder, a wide platen, a work piece on it under an iron head. */
public final class HydraulicPress {
    static final String W = "overworld";
    static int n;
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static Cause by() { return Cause.of("press", new UUID(8, ++n), null); }
    static void say(String s, Object... a) { System.out.printf(Locale.ROOT, s + "%n", a); }

    /** An iron block 13 x 13 with a pump room of one block, a pipe and a wide room of 3 x 3; its lid is the platen, the piece stands on it, the head is above. */
    static Core frame(String piece, boolean lid) {
        Core c = new Core(W, 24, 16, 24);
        c.box(0, 0, 0, 23, 0, 23, "rock");
        c.box(4, 1, 4, 16, 3, 16, "iron");
        c.box(6, 2, 10, 6, 2, 10, null);           // the narrow cylinder
        c.box(7, 2, 10, 8, 2, 10, null);           // the pipe
        c.box(9, 2, 9, 11, 2, 11, null);           // the wide cylinder
        if (!lid) c.box(9, 3, 9, 11, 3, 11, null);
        c.box(10, 4, 10, 10, 4, 10, piece);
        c.box(7, 1, 7, 7, 5, 7, "iron"); c.box(13, 1, 13, 13, 5, 13, "iron");
        c.box(7, 5, 7, 13, 5, 13, "iron");         // the head, on two posts
        return c;
    }

    /** What the idea asks: only the pump is worked; the laws carry the pressure and drive the platen against the piece. bears: what is left of the platen's hold on its frame, 1 as built. */
    static void pure(String piece, boolean slides, double bears) {
        Core c = frame(piece, true);
        Map<String, Integer> news = new TreeMap<>();
        for (String w : List.of("broken", "laid")) c.hear(w, e -> news.merge(w + " " + e.text("was") + e.text("now"), 1, Integer::sum));
        for (int x = 9; x < 12; x++) for (int z = 9; z < 12; z++) {             // nine rules: a ball over all nine would hold for the piece too
            Rule r = Rule.at(p(x + .5, 3.5, z + .5), 0, by()).sticks();
            if (slides) c.hold(r.times("pull", 0).times("shear", 0)); else if (bears < 1) c.hold(r.times("bears", bears));
        }
        c.give(Gift.at(p(6.5, 2.5, 10.5), 0, by()).put("oxygen", 20).over(4));
        double most = 0;
        for (int i = 0; i < 160; i++) { c.step(); most = Math.max(most, c.read(p(10.5, 2.5, 10.5)).get("pressure")); }
        say("  pump only, %s, platen %s: %.0f kPa = %.0f kN up (the platen weighs 690); piece now '%s', its \"load\" %.2f; news %s", piece,
            slides ? "without pull and shear" : bears < 1 ? "with bears x " + bears : "as built", most / 1000, most * 9 / 1000, c.read(p(10.5, 4.5, 10.5)).text("matter"), c.read(p(10.5, 4.5, 10.5)).get("load"), news);
    }

    /** What a mod can do today: read the pressure the laws carried, multiply by the platen itself, and push the piece with it. */
    static void mod(String piece, double kg, boolean act) {
        Core c = frame(piece, true);
        List<String> news = new ArrayList<>();
        c.hear("broken", e -> news.add(String.format(Locale.ROOT, "%s at y=%d by %s, bore %.0f kPa of %.0f", e.text("was"), (int) e.at().y(), e.cause().mod(), e.get("bore") / 1000, e.get("bears") / 1000)));
        Deed pump = c.give(Gift.at(p(6.5, 2.5, 10.5), 0, by()).put("oxygen", kg).over(4));
        Cause ram = by(); Deed push = null; double most = 0;
        for (int i = 0; i < 160 && news.isEmpty(); i++) {
            c.step();
            double pa = c.read(p(10.5, 2.5, 10.5)).get("pressure"); most = Math.max(most, pa);
            if (!act || !(pa > 0)) continue;
            Gift g = Gift.at(p(10.5, 4.5, 10.5), 0, ram).push(0, pa * 9, 0).steady();       // N: pressure x nine blocks of platen
            if (push == null) push = c.give(g, 0); else push.change(g);
        }
        say("  %s, %.2f kg pumped%s: %.1f kPa in both cylinders, %.1f kN at the pump's one block, %.1f kN on the piece; %s", piece, pump.moved("oxygen"), act ? "" : ", ram not connected", most / 1000, most / 1000, most * 9 / 1000, news.isEmpty() ? "piece whole" : news.toString());
    }

    public static void main(String[] a) {
        say("HYDRAULIC PRESS");
        pure("crate", false, 1); pure("crate", true, 1); pure("glass", true, 1); pure("glass", false, .05);
        mod("crate", .002, true); mod("crate", 1, true); mod("crate", 1, false); mod("iron", 1, true); mod("stone", 1, true); mod("iron", 20, true);
    }
}
