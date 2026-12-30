package ua.zentix.destruction.client.sweep;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.destruction.api.Distances;
import ua.zentix.destruction.client.sweep.Share.Grade;

/** A city too large for the card: every house gets its pieces, those close by as fine as ever, bursts one after another too. */
class ShareTest {
    private static final int FACES = 3_600_000, PIECES = 750_000, SLABS = 300_000, BOXES = 32_768;
    /** Pixels of a block a block away, on a screen 1080 lines high. */
    private static final double PIXELS = 771;
    /** What a block of height costs in the city of {@code falls city}: sharp, then by grain and look: faces, pieces, slabs. */
    private static final double[][][] COST = {{{550, 37, 12.7}}, {{133, 23, 1.7}, {34, 12, 1.7}}, {{110, 8.7, .9}, {31, 5.8, .8}, {1.9, 1.35, .38}},
            {{87, 2.2, .32}, {28, 1.75, .3}, {1.3, .66, .18}, {.5, .29, .13}}, {{72, .57, .13}, {25, .5, .12}, {.9, .27, .09}, {.4, .16, .07}, {.14, .06, .05}}};
    /** What it cost before, as one size told how it falls and how it looks. */
    private static final double[][] BEFORE = {{617, 36.5, 12.6}, {66, 16.2, 4.2}, {2.1, 3, .65}, {.54, .44, .18}, {.14, .07, .05}};

    private record House(double away, int high, double rich) {}

    private static Grade screen(double away) {
        int grain = Math.clamp((int) Math.floor(Math.log(Math.max(1, away * 6 / PIXELS)) / Math.log(2)), 0, 4);
        return new Grade(grain, Math.max(0, grain - 2), grain > 0);
    }

    private static int[] takes(House h, Grade g) {
        return takes(h, COST[g.flat() ? g.grain() : 0][g.look()]);
    }

    private static int[] takes(House h, double[] c) {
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
            for (Grade g = share.grade(h.away, screen, todo, ShareTest::screen); ; g = g.down(1)) {
                if (share.take(takes(h, g), g, screen, h.away, h.high)) {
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

    /** First come, first served, the coarser the fuller: what it took before; faces, pieces, slabs, boxes, houses without pieces, and sharp ones. */
    private static long[] before(List<House> city) {
        long[] sum = new long[6];
        for (House h : city) {
            double full = Math.max((double) sum[0] / FACES, Math.max((double) sum[1] / PIECES, (double) sum[2] / SLABS));
            int grain = Math.clamp((int) Math.floor(Math.log(Math.max(1, h.away * 6 / Math.max(.5, 1 - full * full) / PIXELS)) / Math.log(2)), 0, 4);
            int[] more = takes(h, BEFORE[grain]);
            if (sum[0] + more[0] > FACES || sum[1] + more[1] > PIECES || sum[2] + more[2] > SLABS) {
                sum[4]++;
                continue;
            }
            for (int i = 0; i < 4; i++) sum[i] += more[i];
            if (grain == 0) sum[5]++;
        }
        return sum;
    }

    @Tag("manual")
    @Test
    void everyHouseOfACityTooLargeHasPieces() {
        List<House> city = city(0, 1500, 1, 3);
        long[] before = before(city);
        assertTrue(before[4] > city.size() / 3, "too large for the card: " + before[4] + " of " + city.size());
        Share share = share();
        Done d = cut(share, city, all(city));
        assertEquals(0, d.without, share.toString());
        assertTrue(share.taken(1) < 1.5 * before[1], "pieces, each moved every frame: " + share.taken(1) + ", before " + before[1]);
        int near = 0;
        for (int i = 0; i < city.size(); i++) if (city.get(i).away < 60) {
            near++;
            assertEquals(screen(city.get(i).away), d.as.get(i), "at " + city.get(i).away + "; " + share);
        }
        assertTrue(near > 30, "near ones: " + near);
    }

    /** One that fitted costs no more than it did, and near by it is no coarser. */
    @Tag("manual")
    @Test
    void aCityThatFittedCostsNoMore() {
        for (double dense : new double[] {.2, .25, .3}) {
            List<House> city = city(0, 1500, dense, 11);
            long[] before = before(city);
            assertEquals(0, before[4]);
            Share share = share();
            Done d = cut(share, city, all(city));
            assertTrue(share.taken(0) <= before[0] * 1.02 && share.taken(1) <= before[1] * 1.02, dense + ": faces " + share.taken(0) + ", pieces " + share.taken(1) + ", before " + before[0] + ", " + before[1]);
            long sharp = d.as.stream().filter(g -> !g.flat()).count();
            assertTrue(sharp >= .9 * before[5], dense + ": sharp " + sharp + ", before " + before[5]);
        }
    }

    /** The farther, the coarser, and no chunk far finer than one before it. */
    @Tag("manual")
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

    /** A small one costs nobody anything: all of it looks as it did. */
    @Test
    void aSmallCityLooksAsTheScreenHasIt() {
        List<House> city = city(0, 500, .05, 5);
        Done d = cut(share(), city, all(city));
        for (int i = 0; i < city.size(); i++) assertEquals(screen(city.get(i).away).look(), d.as.get(i).look(), "at " + city.get(i).away);
    }

    /** An old server, or a player who came to another part of the city meanwhile: nothing is known of what is to come, or it is wrong. */
    @Tag("manual")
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

    @Tag("manual")
    @Test
    void whatHasFallenLeavesItsRoomToTheNextBurst() {
        List<House> city = city(0, 1500, .25, 9);
        Share share = share();
        List<Grade> first = null;
        for (int burst = 0; burst < 4; burst++) {
            Done d = cut(share, city, all(city));
            assertEquals(0, d.without, "burst " + burst);
            for (int i = 0; i < city.size(); i++) share.back(d.took.get(i), d.as.get(i).flat());
            for (int i = 0; i < 4; i++) assertEquals(0, share.taken(i));
            if (first == null) first = d.as;
            else for (int i = 0; i < city.size(); i++) if (city.get(i).away < 60) assertEquals(first.get(i), d.as.get(i));
        }
        // and one while the pieces of another still stand
        assertEquals(0, cut(share, city, all(city)).without);
        assertEquals(0, cut(share, city, all(city)).without);
    }

    @Test
    void stepsEndWithTheCoarsest() {
        for (double away : new double[] {50, 300, 900, 3000}) assertTrue(screen(away).down(Share.STEPS).last(), "from " + away);
        assertEquals(new Grade(2, 0, true), new Grade(0, 0, false).down(1), "first the pictures go, the windows stay");
    }
}
