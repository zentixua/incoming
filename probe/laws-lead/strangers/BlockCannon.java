import java.util.*;
import ua.zentix.laws.v1.*;

/** Idea 21, a cannon players build of blocks: any barrel, any ball; the mod only lights what lies in the breech. */
public final class BlockCannon {
    static final String W = "overworld";
    static int n;
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static Cause by() { return Cause.of("cannon", new UUID(21, ++n), new UUID(1, 1)); }
    static void say(String s, Object... a) { System.out.printf(Locale.ROOT, s + "%n", a); }

    static void shot(String barrel, int length, String ball, double kg, boolean free) {
        Core c = new Core(W, 64, 20, 24);
        c.box(0, 0, 0, 63, 0, 23, "rock");
        c.box(4, 1, 10, 5 + length, 3, 12, "rock");            // the bed
        c.box(4, 4, 10, 5 + length, 6, 12, barrel);
        c.box(6, 5, 11, 5 + length, 5, 11, null);              // the bore; x = 6 is the breech
        if (ball != null) c.box(7, 5, 11, 7, 5, 11, ball);
        c.box(40, 1, 6, 40, 9, 16, "planks");                  // what is shot at
        Cause who = by();
        int[] wall = {0}, gun = {0}; double[] push = {0}; String[] laid = {""};
        c.hear("broken", e -> { if (e.at().x() >= 39) { wall[0]++; if (e.cause().player() == null) laid[0] += " (wall lost without the player's name)"; } else if (e.at().x() < 6 + length && e.at().y() >= 4) gun[0]++; });
        c.hear("laid", e -> laid[0] += String.format(Locale.ROOT, " %s@%.0f", e.text("now"), e.at().x()));
        if (free && ball != null) c.hold(Rule.at(p(7.5, 5.5, 11.5), 0, who).times("pull", 0).times("shear", 0).sticks());    // a ball is not masonry
        c.give(Gift.at(p(6.5, 5.5, 11.5), 0, who).put("tnt", kg), 0);
        for (int i = 0; i < 120; i++) c.step();
        say("  %s barrel of %d, ball %s%s, %.1f kg: barrel lost %d, wall lost %d; in the bore now '%s'; laid%s", barrel, length, ball, free ? " (no bond)" : "", kg, gun[0], wall[0], c.read(p(7.5, 5.5, 11.5)).text("matter"), laid[0].length() > 120 ? laid[0].substring(0, 120) + "..." : laid[0]);
    }

    public static void main(String[] a) {
        say("CANNON OF BLOCKS");
        for (double kg : new double[]{.1, .5, 2, 8}) { shot("iron", 8, "stone", kg, false); shot("iron", 8, "stone", kg, true); shot("iron", 8, "crate", kg, false); }
        shot("iron", 8, null, 2, false); shot("planks", 8, "stone", 2, true);
    }
}
