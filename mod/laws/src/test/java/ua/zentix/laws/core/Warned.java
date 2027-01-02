package ua.zentix.laws.core;

import java.util.Locale;

/**
 * What a warning is worth. A charge beside a house, said so many ticks before it goes off and with the world running by the clock: how long after its tick all that goes in the first four ticks was known, 5 being at once. And the same end as without a warning. Args: kg, warnings in ticks.
 */
final class Warned {
    private static Scene scene(double kg, int in) {
        Scene s = new Scene("warned");
        s.land(-64, -64, 95, 95);
        s.house(0, 0, 11, 9, 2, ua.zentix.laws.plain.PlainFacts.BRICK, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.house(14, 0, 9, 9, 2, ua.zentix.laws.plain.PlainFacts.BOARDS, ua.zentix.laws.plain.PlainFacts.BOARDS);
        s.burst(130 - in, in, 5, 0, 4, kg);
        // somebody builds on one of them meanwhile
        s.change(120, 20, 8, 4, ua.zentix.laws.plain.PlainFacts.BRICK);
        s.until = 260; s.back = 1;
        return s;
    }

    public static void main(String[] a) throws Exception {
        double kg = Double.parseDouble(a[0]);
        Runs.End want = null;
        for (int pass = 0; pass < 2; pass++) for (int k = 1; k < a.length; k++) {
            Scene s = scene(kg, Integer.parseInt(a[k]));
            Laws l = new ua.zentix.laws.run.Run(ua.zentix.destruction.law.Doors.with(new ua.zentix.laws.plain.PlainFacts()), 0, Scene.HIGH);
            Engine e = new Engine(l);
            Game g = new Game(s, new Game.Ways(1, 0, 0, 0, 0, 1 << 30, true), l, e, new Drive());
            long[] most = new long[1];
            Thread t = Thread.ofPlatform().daemon().start(() -> { try { while (true) { long w = e.world(); if (most[0] == 0 && w > 134 && w - e.behind() + 1 > 134) most[0] = w; Thread.sleep(2); } } catch (InterruptedException x) { } });
            Runs.threads(g, 3, 50_000);
            t.interrupt();
            Runs.End end = Runs.end(g);
            if (want == null) want = end;
            if (pass == 1) System.out.printf(Locale.ROOT, "%.0f kg said %s ticks ahead: what breaks in the first four ticks is known at tick %d after it, %s; %s%n", kg, a[k], most[0] - 130, end.against(want) == null ? "the same end" : end.against(want), g.lived());
        }
    }
}
