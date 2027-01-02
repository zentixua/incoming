package ua.zentix.laws.core;


import java.util.*;

/**
 * What it brings to let land off waiting by what is read: a great event whose charge takes six seconds to work, a small one so many blocks off and so many ticks later. How late is the small one's first answer, with the leave and without? Land
 * read with the first event to so many blocks round both, or none ahead. Args: how far off, how much later.
 */
final class Leave {
    public static void main(String[] a) throws Exception {
        int off = Integer.parseInt(a[0]), later = Integer.parseInt(a[1]);
        for (int read : new int[]{130, 480}) {
            StringBuilder b = new StringBuilder();
            String end = null;
            for (Wait.Rule rule : new Wait.Rule[]{Wait.Rule.ALL, Wait.Rule.NO_LEAVE}) {
                Scene s = new Scene("two");
                s.land(-Math.max(read, 130), -Math.max(read, 130), off + Math.max(read, 130), Math.max(read, 130));
                s.house(0, 0, 8, 8, 2, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
                s.house(off, 0, 8, 8, 1, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
                s.burst(5, 0, 3, 0, -2, 8);
                s.burst(5 + later, 0, off + 3, 0, -2, 2);
                s.until = 30 + later; s.back = 1;
                long[] late = {-1};
                Engine[] e = {null};
                Laws l = new Watched(q -> { for (Laws.Mail m : q.mail) if (m.getClass().getSimpleName().equals("Burst")) { if (m.deed() == 1000) try { Thread.sleep(6000); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } } },
                    q -> { for (Laws.Mail m : q.mail) if (m.deed() == 1001 && late[0] < 0) late[0] = e[0].world() - q.tick; });
                e[0] = new Engine(l, rule);
                Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, read > 0), l, e[0], new Drive());
                Runs.threads(g, 3, 50_000);
                b.append(rule == Wait.Rule.ALL ? " let off " : ", never let off ").append(late[0]);
                if (end == null) end = g.end(); else if (!end.equals(g.end())) b.append(" NOT THE SAME");
            }
            System.out.printf("%d blocks off and %d ticks later, land %s: the small event's first answer, ticks late:%s%n", off, later, read == 0 ? "read when needed" : "read ahead to " + read + " blocks round", b);
        }
    }
}
