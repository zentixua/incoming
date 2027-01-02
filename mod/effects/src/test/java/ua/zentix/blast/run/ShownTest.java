package ua.zentix.blast.run;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Visibility;
import ua.zentix.base.api.sound.Exposure;
import ua.zentix.base.api.sound.Outdoor;
import ua.zentix.blast.client.BlastMix;
import ua.zentix.blast.law.Fireball;

/** How far an ordinary explosion is told of, and what of it comes to an ear there. */
class ShownTest {
    /** A creeper, one TNT, ten, a hundred. */
    private static final double[] KG = {8.1, 19.2, 192, 1920};

    private static Shown.Seen on(double kg, double away) {
        return new Shown.Seen((float) kg, 0, 0, 1, null, (float) away);
    }

    /** How loud it plays at {@code d} m; {@code z}: longer way over a hill, m; {@code day}: the warm ground bends sound up. */
    private static double volume(double kg, double d, double z, double day) {
        Shown.Seen s = on(kg, 1);
        return Outdoor.volume(Exposure.reach(s.works(kg)), BlastMix.v640(new BlastMix.Charge(kg, s.works(kg), 1)), new Outdoor.Path(d, z, 1, 1.7, 1, 1, day, 0, 0));
    }

    /** All that a quiet night lets hear, and with it all that haze lets see: a thousand metres is no border for any charge. */
    @Test
    void toldAsFarAsItIsHeardOrSeen() {
        for (double kg : KG) {
            double reach = on(kg, 1).reach();
            assertTrue(reach >= 10_000 && reach <= Exposure.FURTHEST, kg + " kg: " + reach);
            // the haze of clear air ends before, and the top of the cloud is a dot there
            assertTrue(reach >= Math.min(Visibility.CLEAR, 512 * Fireball.TOP * Math.pow(kg, .25)), kg + " kg is seen from further than it is told");
        }
    }

    /** The short answer for what is heard at the furthest is that of the law. */
    @Test
    void theShortAnswerIsTheLaws() {
        for (double kg = 1e-4; kg < 1e5; kg *= 1.3) assertEquals(Math.min(Exposure.FURTHEST, Exposure.audible(kg)), Exposure.reach(kg), .01 * Exposure.FURTHEST, kg + " kg");
    }

    /** Rock lets nothing out into the open land; what gets out of a cellar goes as far as so much alone would. */
    @Test
    void aBlastInACaveStaysThere() {
        assertEquals(Outdoor.NEAR, on(1920, 0).reach());
        assertEquals(1, on(1, .6).out());
        assertEquals(Exposure.reach(on(1920, 1).works(1920) * 1e-7), on(1920, 1e-7).reach(), 1);
    }

    /** Nearly two tonnes in a closed cave and a creeper on the grass over it a moment later stay two; and what is shut in is not let out by what it is gathered with. */
    @Test
    void aBlastInTheOpenDoesNotLetOutWhatIsShutIn() {
        assertTrue(!on(1920, 0).like(on(8.1, 1)) && on(19.2, .4).like(on(19.2, 1)));
        Shown.Seen two = on(1920, 0).gathered(on(8.1, .05), 8.1 / 1928.1);
        assertEquals(8.1 * .05, two.kg() * two.out(), .1);
    }

    /** From a hundred metres beyond the near model to ten kilometres: farther, smaller, behind a hill and by day is quieter. */
    @Test
    void quieterByDistanceHillAndDay() {
        StringBuilder all = new StringBuilder("volume at night, by day, by day behind a hill\n");
        for (int i = 0; i < KG.length; i++) {
            double before = 1;
            for (double d : new double[]{1000, 2000, 5000, 10_000}) {
                double night = volume(KG[i], d, 0, 0), noon = volume(KG[i], d, 0, 1), hill = volume(KG[i], d, 5, 1);
                all.append(String.format(java.util.Locale.ROOT, "%6.1f kg %6.0f m  %.3f %.3f %.3f%n", KG[i], d, night, noon, hill));
                assertTrue(night > 0 && night < before && noon <= night && hill < Math.max(noon, 1e-9), all.toString());
                if (i > 0) assertTrue(night > volume(KG[i - 1], d, 0, 0), all.toString());
                before = night;
            }
            assertTrue(volume(KG[i], 2000, 0, 1) > .03, "by day at 2 km: " + all);
        }
        System.out.println(all);
    }

    @Test
    void smokeStandsLongerOfMore() {
        assertTrue(on(19.2, 1).lasts() >= 1200 && on(1920, 1).lasts() == Shown.LASTS, on(19.2, 1).lasts() + ", " + on(1920, 1).lasts());
    }
}
