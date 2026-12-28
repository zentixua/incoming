package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.api.Distances;
import ua.zentix.destruction.client.sweep.Share.Grade;

/** A city too large for the card: every house gets its pieces, those close by as fine as ever, bursts one after another too. */
class ShareTest {
    private static final int FACES = 3_600_000, PIECES = 750_000, SLABS = 300_000, BOXES = 32_768;
    /** Pixels of a block a block away, on a screen 1080 lines high. */
    private static final double PIXELS = 771;
    /** What a block of height cost in the city of {@code falls city}, sharp and by the cells that tell the look: faces, pieces, slabs. */
    private static final double[][] COST = {{547, 36, 12.6}, {137, 20, 1.8}, {36, 9, 2}, {1.9, 1.2, .35}, {.6, .3, .13}, {.14, .06, .05}};

    private record House(double away, int high, double rich) {}

    private static Grade screen(double away) {
        int grain = Math.clamp((int) Math.floor(Math.log(Math.max(1, away * 6 / PIXELS)) / Math.log(2)), 0, 4);
        return new Grade(grain, Math.max(0, grain - 2), grain > 0);
    }

    private static int[] takes(House h, Grade g) {
        double[] c = COST[g.flat() ? 1 + g.look() : 0];
        return new int[] {(int) Math.ceil(c[0] * h.high * h.rich), (int) Math.ceil(c[1] * h.high * h.rich), (int) Math.ceil(c[2] * h.high * h.rich), 1};
    }

    /** Chunks round an eye, the tallest on its screen first as the server sends them. {@code dense}: share with a house. */
    private static List<House> city(double from, double to, double dense, long seed) {
        Random r = new Random(seed);
        List<House> out = new ArrayList<>();
        int n = (int) (to / 16);
        for (int x = -n; x <= n; x++) for (int z = -n; z <= n; z++) {
            double away = 16 * Math.hypot(x + .5, z + .5);
            if (away < from || away > to || r.nextDouble() > dense) continue;
            out.add(new House(away, 10 + r.nextInt(30) + (r.nextInt(7) == 0 ? 50 : 0), .4 + 1.2 * r.nextDouble()));
        }
        out.sort(Comparator.comparingDouble(h -> -h.high / h.away));
        return out;
    }

    private static double[] all(List<House> city) {
        double[] todo = new double[Distances.CLASSES];
        for (House h : city) todo[Distances.of(h.away)] += h.high;
        return todo;
    }

    private record Done(List<int[]> took, List<Grade> as, int without) {}

    private static Done cut(Share share, List<House> city, double[] told) {
        double[] todo = told.clone();
        List<int[]> took = new ArrayList<>();
        List<Grade> as = new ArrayList<>();
        int without = 0;
        for (House h : city) {
            Grade screen = screen(h.away);
            for (int down = share.down(h.away, screen, todo, ShareTest::screen); ; down++) {
                Grade g = screen.down(down);
                if (share.take(takes(h, g), g, down, h.away, h.high)) {
                    took.add(takes(h, g));
                    as.add(g);
                    break;
                }
                if (!g.last()) continue;
                without++;
                as.add(null);
                break;
            }
            int c = Distances.of(h.away);
            todo[c] = Math.max(0, todo[c] - h.high);
        }
        return new Done(took, as, without);
    }

    private static Share share() {
        return new Share(FACES, PIECES, SLABS, BOXES);
    }

    /** First come, first served: what a card did with this city before. */
    private static int withoutPieces(List<House> city) {
        long faces = 0;
        int without = 0;
        for (House h : city) {
            int more = takes(h, screen(h.away))[0];
            if (faces + more > FACES) without++;
            else faces += more;
        }
        return without;
    }

    @Test
    void everyHouseOfACityTooLargeHasPieces() {
        List<House> city = city(0, 1500, .25, 3);
        assertTrue(withoutPieces(city) > city.size() / 3, "too large for the card: " + withoutPieces(city) + " of " + city.size());
        Share share = share();
        Done d = cut(share, city, all(city));
        assertEquals(0, d.without, share.toString());
        int near = 0;
        for (int i = 0; i < city.size(); i++) if (city.get(i).away < 180) {
            near++;
            assertEquals(screen(city.get(i).away), d.as.get(i), "at " + city.get(i).away + "; " + share);
        }
        assertTrue(near > 80, "near ones: " + near);
        assertTrue(share.full() > .75, "and the room is used: " + share);
    }

    /** The farther, the coarser, and no chunk far finer than one before it. */
    @Test
    void coarserOnlyWithDistance() {
        List<House> city = city(200, 1500, 1, 4);
        Done d = cut(share(), city, all(city));
        double[] sum = new double[Distances.CLASSES];
        int[] n = new int[Distances.CLASSES];
        for (int i = 0; i < city.size(); i++) {
            sum[Distances.of(city.get(i).away)] += d.as.get(i).look();
            n[Distances.of(city.get(i).away)]++;
        }
        double last = 0;
        for (int c = 0; c < sum.length; c++) if (n[c] > 0) {
            assertTrue(sum[c] / n[c] > last - .3, "class " + c + ": " + sum[c] / n[c] + " after " + last);
            last = sum[c] / n[c];
        }
    }

    /** A small one costs nobody anything. */
    @Test
    void aCityThatFitsIsCutAsTheScreenHasIt() {
        List<House> city = city(0, 500, .1, 5);
        Done d = cut(share(), city, all(city));
        for (int i = 0; i < city.size(); i++) assertEquals(screen(city.get(i).away), d.as.get(i));
    }

    /** An old server, or a player who came to another part of the city meanwhile: nothing is known of what is to come, or it is wrong. */
    @Test
    void withoutAWordFromTheServerEveryHouseHasPiecesToo() {
        List<House> city = city(0, 1500, 1, 6);
        assertEquals(0, cut(share(), city, new double[Distances.CLASSES]).without);
        double[] tenth = all(city);
        for (int i = 0; i < tenth.length; i++) tenth[i] /= 10;
        assertEquals(0, cut(share(), city, tenth).without);
        // the largest part of a city comes near who flies to it
        Share share = share();
        assertEquals(0, cut(share, city(300, 1500, .4, 7), all(city(300, 1500, .4, 7))).without);
        assertEquals(0, cut(share, city(0, 300, .4, 8), all(city(0, 300, .4, 8))).without);
    }

    @Test
    void whatHasFallenLeavesItsRoomToTheNextBurst() {
        List<House> city = city(0, 1500, .25, 9);
        Share share = share();
        List<Grade> first = null;
        for (int burst = 0; burst < 4; burst++) {
            Done d = cut(share, city, all(city));
            assertEquals(0, d.without, "burst " + burst);
            for (int[] t : d.took) share.back(t);
            for (int i = 0; i < 4; i++) assertEquals(0, share.taken(i));
            if (first == null) first = d.as;
            else for (int i = 0; i < city.size(); i++) if (city.get(i).away < 180) assertEquals(first.get(i), d.as.get(i));
        }
        // and one while the pieces of another still stand
        assertEquals(0, cut(share, city, all(city)).without);
        assertEquals(0, cut(share, city, all(city)).without);
    }

    @Test
    void stepsEndWithTheCoarsest() {
        for (double away : new double[] {50, 300, 900, 3000}) assertTrue(screen(away).down(Share.STEPS).last(), "from " + away);
        assertEquals(new Grade(1, 0, true), new Grade(0, 0, false).down(1), "first the pictures go, the windows stay");
    }
}
