package ua.zentix.laws.trial;

import ua.zentix.laws.core.*;
import ua.zentix.laws.here.*;

import java.util.*;

/**
 * What it brings to let land off waiting by what is read: a great event whose charge takes three seconds to work, a small one so many blocks off and a second later. How late is the small one's first answer, with the leave and without? All land that is there read
 * with the first event, or none ahead. Args: none.
 */
final class Leave {
    public static void main(String[] a) throws Exception {
        for (int off : new int[]{60, 200, 420, 700}) for (boolean first : new boolean[]{true, false}) {
            StringBuilder b = new StringBuilder();
            String end = null;
            for (Wait.Rule rule : new Wait.Rule[]{Wait.Rule.ALL, Wait.Rule.NO_LEAVE}) {
                Scene s = new Scene("two");
                s.land(-500, -130, off + 500, 130);
                s.house(0, 0, 8, 8, 2, Matter.BOARDS, Matter.BOARDS);
                s.house(off, 0, 8, 8, 1, Matter.BOARDS, Matter.BOARDS);
                s.burst(5, 0, 3, 0, -2, 8);
                s.burst(25, 0, off + 3, 0, -2, 2);
                s.until = 60; s.back = 1;
                long[] late = {-1};
                Engine[] e = {null};
                Laws l = new Watched(q -> { for (Laws.Mail m : q.mail) if (Here.what(m).equals("Burst")) { if (m.deed() == 1000) try { Thread.sleep(3000); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } } },
                    q -> { for (Laws.Mail m : q.mail) if (m.deed() == 1001 && late[0] < 0) late[0] = e[0].world() - q.tick; });
                e[0] = new Engine(l, rule);
                Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, first), l, e[0], new Drive());
                Runs.threads(g, 3, 50_000);
                b.append(rule == Wait.Rule.ALL ? " let off " : ", never let off ").append(late[0]);
                if (end == null) end = g.end(); else if (!end.equals(g.end())) b.append(" NOT THE SAME");
            }
            System.out.printf("%d blocks off, land %s: the small event's first answer, ticks late:%s%n", off, first ? "all read ahead" : "read when needed", b);
        }
    }
}
