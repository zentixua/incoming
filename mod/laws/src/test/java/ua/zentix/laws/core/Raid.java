package ua.zentix.laws.core;

import ua.zentix.laws.plain.PlainFacts;
import ua.zentix.laws.run.*;

import java.util.*;

/**
 * A raid on a village: so many charges of 1 to 19 kg in one tick among 63 houses of two storeys, those of build-burst's hundred. How long after its own moment each block that goes is known to go, and what it costs. Args: charges, workers, ticks said ahead, rounds.
 * The first round is cold, as after the start of a server.
 */
final class Raid {
    private static Scene scene(int charges, int ahead) {
        Scene s = new Scene("raid");
        s.land(-96, -96, 255, 255);
        int[][] of = {{PlainFacts.BOARDS, PlainFacts.BOARDS}, {PlainFacts.BRICK, PlainFacts.CONCRETE}, {PlainFacts.CONCRETE, PlainFacts.BOARDS}};
        for (int i = 0; i < 8; i++) for (int k = 0; k < 8; k++) if (i != 4 || k != 4) {
            int[] m = of[(i * 7 + k * 3) % 3];
            int x = i * 20, z = k * 20;
            for (int q = 0; q < 2; q++) {
                int y = 4 * q;
                s.box(x, y, z, x + 10, y + 2, z + 8, m[0]);
                s.box(x + 1, y, z + 1, x + 9, y + 2, z + 7, PlainFacts.AIR);
                s.box(x, y + 3, z, x + 10, y + 3, z + 8, m[1]);
                for (int g = 2; g < 9; g += 3) { s.set(x + g, y + 1, z, PlainFacts.GLASS); s.set(x + g, y + 1, z + 8, PlainFacts.GLASS); }
            }
            s.box(x + 5, 0, z, x + 5, 1, z, PlainFacts.AIR);
        }
        Random dice = new Random(5);
        for (int n = 0; n < charges; n++) {
            int i = dice.nextInt(8), k = dice.nextInt(8);
            boolean in = n % 10 < 6;
            int x = i * 20 + (in ? 1 + dice.nextInt(9) : 12 + dice.nextInt(7)), y = in ? 4 * dice.nextInt(2) : 0, z = k * 20 + (in ? 1 + dice.nextInt(7) : dice.nextInt(18));
            s.burst(3, ahead, x, y, z, Math.pow(19, dice.nextDouble()));
        }
        s.until = 5; s.back = 1;
        return s;
    }

    public static void main(String[] a) throws Exception {
        int charges = Integer.parseInt(a[0]), workers = Integer.parseInt(a[1]), ahead = Integer.parseInt(a[2]);
        for (int round = 0; round < Integer.parseInt(a[3]); round++) {
            Scene s = scene(charges, ahead);
            Answers known = new Answers();
            List<double[]> late = Collections.synchronizedList(new ArrayList<>());
            long[] zero = new long[1];
            Engine[] e = new Engine[1];
            Watched l = new Watched(new Run(ua.zentix.destruction.law.Doors.with(new PlainFacts()), 0, Scene.HIGH, known, true), q -> { }, q -> {
                // a tick is over in the world by then, or this is a look ahead
                if (q.tick <= e[0].world()) for (Write w : q.writes) late.add(new double[]{Math.max(0, (System.nanoTime() - zero[0]) / 1e9 - (q.tick - 4 - ahead) * .05), Math.hypot(At.x(w.at()) - 85, At.z(w.at()) - 84)});
            });
            e[0] = new Engine(l);
            Game g = new Game(s, new Game.Ways(1, -1, -1, 0, 0, 1 << 30, true), l, e[0], new Drive());
            // the moment at which the charges go off is the end of tick 3 and what was said ahead
            Thread[] t = new Thread[workers];
            boolean[] over = {false};
            for (int k = 0; k < workers; k++) (t[k] = new Thread(() -> { try { while (!over[0]) if (!e[0].work()) e[0].rest(1); } catch (InterruptedException x) { Thread.currentThread().interrupt(); } })).start();
            e[0].eyes(new int[]{85, 84});
            long next = System.nanoTime(), most = 0, told = 0;
            while (e[0].world() < 8 + ahead || !e[0].written()) {
                if (e[0].world() == 3 + ahead) zero[0] = System.nanoTime();
                long z = System.nanoTime(), h = e[0].heldWorld;
                g.tick();
                most = Math.max(most, System.nanoTime() - z);
                told = Math.max(told, e[0].heldWorld - h);
                next += 50_000_000;
                while (next - System.nanoTime() > 1_000_000) { g.serve(); Thread.sleep(1); }
                next = Math.max(next, System.nanoTime() - 50_000_000);
            }
            double last = (System.nanoTime() - zero[0]) / 1e9;
            over[0] = true;
            for (Thread x : t) x.join();
            for (boolean near : new boolean[]{true, false}) {
                double[] v = late.stream().filter(d -> !near || d[1] < 64).mapToDouble(d -> d[0]).sorted().toArray();
                if (v.length > 0) System.out.printf(Locale.ROOT, "  %s: %d blocks, late %.2f s one in five, %.2f in the middle, %.2f nine in ten, %.2f the last%n", near ? "within 64 of the middle" : "all", v.length, v[v.length / 5], v[v.length / 2], v[v.length * 9 / 10], v[v.length - 1]);
            }
            System.out.printf(Locale.ROOT, "%d charges, %d workers, said %d ticks ahead: over after %.1f s; laws %.1f s of threads, of it buildings %.1f in %d questions of %d asked; the account %.2f s; %d steps, %d in vain; the longest tick for us %.1f ms, %.1f of it in the account; faults %d%n",
                charges, workers, ahead, last, l.nanos.get() / 1e9, known.nanos / 1e9, known.worked, known.asked, e[0].held / 1e9, e[0].steps, e[0].vain, most / 1e6, told / 1e6, e[0].faults);
        }
    }
}
