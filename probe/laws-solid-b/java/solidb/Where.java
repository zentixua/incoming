package solidb;

import static ua.zentix.base.api.Material.*;

import java.util.Locale;
import ua.zentix.base.api.Material;

/** What EXPECTED.md says of places: the share lost of the part that should stand, %; and the memory of a solve. */
final class Where {
    static void far(String what, Site s, double most, int... b) {
        double p = 100. * s.lostIn(b[0], b[1], b[2], b[3], b[4], b[5]) / s.blocksIn(b[0], b[1], b[2], b[3], b[4], b[5]);
        System.out.println(String.format(Locale.ROOT, "%-58s %5.1f %%  at most %3.0f %%  %s", what, p, most, p <= most ? "yes" : "NO"));
    }

    public static void main(String[] a) {
        Site.strength = Double.parseDouble(System.getProperty("strength", "1"));
        System.out.println("at " + Site.strength + " of the strength");
        far("02 cabin without its front: back wall", Homes.cabin().found().take(1, 0, 0, 7, 2, 0).fall(), 0, 0, 0, 6, 8, 2, 6);
        far("04 hall, 1 kg: a corner, 3 x 3", Homes.hall().found().blow(7.5, .5, 7.5, 1).fall(), 0, 0, 0, 0, 2, 3, 2);
        for (Material m : new Material[]{BOARDS, BRICK, MASONRY}) for (double kg : new double[]{1, 3, 8, 19}) {
            Site s = Homes.house(m, m == BRICK ? CONCRETE : m).found().blow(4.5, 1.5, 5.5, kg).fall();
            far("05-07 house of " + m.name() + ", " + (int) kg + " kg: the half without the charge", s, kg == 1 ? 5 : 100, 9, 0, 0, 16, 9, 10);
        }
        far("10 five storeys without a corner's posts: opposite corner", Homes.posts().found().take(0, 0, 0, 5, 2, 5).fall(), 0, 11, 0, 11, 15, 19, 15);
        far("14 bridge without a pier: spans beyond the next", Homes.bridge().found().take(17, 0, 0, 18, 10, 6).fall(), 0, 37, 0, 0, 70, 11, 6);
        far("21 cottage without its front half: back wall", Homes.cottage().found().take(0, 0, 0, 10, 3, 3).fall(), 0, 0, 0, 8, 10, 4, 8);
        far("23 flats without a corner: the far end", Homes.flats(9).found().take(0, 0, 0, 5, 2, 5).fall(), 0, 19, 0, 0, 36, 35, 11);
        for (Site s : new Site[]{Homes.house(BRICK, CONCRETE), Homes.tower(), Homes.posts(), Homes.flats(9)}) {
            s.found();
            System.out.println(s.size() + " blocks: " + Math.round(new Factor(s.s, java.util.stream.IntStream.range(0, s.s.n).toArray()).size * 8 / 1e6) + " MB for a solve of the whole");
        }
    }
}
