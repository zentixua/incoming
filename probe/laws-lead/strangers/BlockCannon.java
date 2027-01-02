import java.util.*;
import ua.zentix.laws.v1.*;

/** Idea 21, a cannon players build of blocks: any barrel, any ball; the mod only sets off what lies in the breech. */
public final class BlockCannon {
    static final String W = "overworld";
    static int n;
    static Place p(double x, double y, double z) { return Place.of(W, null, x, y, z); }
    static Cause by() { return Cause.of("cannon", new UUID(21, ++n), new UUID(1, 1)); }
    static void say(String s, Object... a) { System.out.printf(Locale.ROOT, s + "%n", a); }
    static final int WALL = 16;

    /** A bed of rock, a barrel round a bore of one block, its breech at x = 6, the ball at 7, a wall at 16. */
    static Core gun(String barrel, int length, String ball, String wall) {
        Core c = new Core(W, 48, 20, 24);
        c.box(0, 0, 0, 47, 0, 23, "rock");
        c.box(4, 1, 10, 5 + length, 3, 12, "rock");
        c.box(4, 4, 10, 5 + length, 6, 12, barrel);
        c.box(6, 5, 11, 5 + length, 5, 11, null);
        c.box(7, 5, 11, 7, 5, 11, ball);
        c.box(WALL, 1, 6, WALL, 9, 16, wall);
        return c;
    }

    /** Powder by the laws alone; push: besides, the ball is given N·s by the mod; blow: the mod also gives them to the wall, said ahead to the moment the ball would come. */
    static void shot(String barrel, String ball, double kg, double push, boolean blow) {
        int length = 3; Core c = gun(barrel, length, ball, "planks"); Cause who = by();
        int[] k = new int[4]; String[] last = {"never laid"};
        c.hear("broken", e -> {
            double x = e.at().x();
            if (x >= WALL && x < WALL + 1) { k[1]++; if (e.cause().player() != null) k[2]++; }
            else if (e.text("was").equals(ball) && !ball.equals(barrel)) k[3]++;
            else if (x < 6 + length) k[0]++;
        });
        c.hear("laid", e -> { if (e.text("now").equals(ball)) last[0] = String.format(Locale.ROOT, "x = %.1f", e.at().x()); });
        if (kg > 0) c.give(Gift.at(p(6.5, 5.5, 11.5), 0, who).put("tnt", kg), 0);
        if (push > 0) c.give(Gift.at(p(7.5, 5.5, 11.5), 0, who).push(push, 0, 0), 0);
        if (blow) { double v = push / (ball.equals("stone") ? 2400 : 300); c.give(Gift.at(p(WALL + .5, 5.5, 11.5), 1, who).push(push, 0, 0), (WALL - 7.5) / v); }
        for (int i = 0; i < 100; i++) c.step();
        say("  %s barrel, %s ball, %.0f kg%s%s: barrel lost %d of its blocks, ball tore loose %d times and lies at %s (from 7.5), wall lost %d (%d in the player's name)", barrel, ball, kg,
            push > 0 ? String.format(Locale.ROOT, ", ball pushed %.0f kN s", push / 1000) : "", blow ? ", the same said to the wall" : "", k[0], k[3], last[0], k[1], k[2]);
    }

    public static void main(String[] a) {
        say("CANNON OF BLOCKS");
        say(" by the laws alone");
        for (double kg : new double[]{2, 4, 6}) shot("iron", "crate", kg, 0, false);
        shot("iron", "stone", 4, 0, false); shot("planks", "crate", 2, 0, false);
        say(" the ball thrown by the mod: does a flying block break what it meets?");
        shot("iron", "stone", 0, 240e3, false); shot("iron", "stone", 0, 960e3, false);
        say(" and the blow given by the mod as well");
        shot("iron", "stone", 0, 24e3, true); shot("iron", "stone", 0, 240e3, true); shot("iron", "crate", 0, 30e3, true); shot("iron", "crate", 0, 3e3, true); shot("iron", "crate", 0, 300, true);
    }
}
