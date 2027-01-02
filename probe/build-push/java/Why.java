package ua.zentix.destruction.law;

import java.util.Locale;

/** Where the gas of a far charge takes more than its front: what presses on the roof by time. The open's own wave is taken off later than it comes past the ball of bare ground that was worked, so it counts twice. {@code OPT=-Dreach=9} works that ball as far as the house. */
final class Why {
    public static void main(String[] a) {
        var h = Houses.kinds()[3];
        for (boolean dry : new boolean[]{true, false}) {
            Stand s = new Stand(h.town(), h.at()[0].clone(), h.at()[1].clone(), h.at()[2].clone());
            int roof = 6 * s.at(8, 9, 2) + 2;
            StringBuilder say = new StringBuilder();
            double[] next = {0};
            Blown.TAP.set((now, step, face, p, gas) -> { if (face == roof && now >= next[0] && now > .17 && now < .25) { next[0] = now + .008; say.append(String.format(Locale.ROOT, "  %.3f s: %6.0f Pa, of it gas %6.0f%n", now, p, gas)); } });
            Blown b = new Blown(h.town(), s, new int[]{-75, 1, 5}, 900, 1, true, null, dry);
            Blown.TAP.set(null);
            var l = b.answer();
            System.out.printf("wood, 900 kg at 75 m, %s: %d blocks lost, %d of the roof%n%s", dry ? "front alone" : "with its gas", l.size(), l.stream().filter(g -> !g.fell() && g.y() == 9).count(), say);
        }
    }
}
