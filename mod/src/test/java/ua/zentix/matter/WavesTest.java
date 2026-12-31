package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WavesTest {
    /** A nuclear front asks for the short steps until it has passed the eye, not while the ground it warmed gives its heat for a minute more. */
    @Test
    void aFrontAsksForShortStepsUntilItHasPassedTheEye() {
        double[] nothing = {0, 0, 0}, warm = {1, 1, 0};
        Front law = new Front(new double[]{100, 1100, 8100}, new double[]{0, 2, 22}, new double[]{.5, 1, 2}, nothing, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        assertEquals(62, law.end(), 1e-9);
        assertEquals(.5, law.passes(0), 1e-9); assertEquals(1.75, law.passes(600), 1e-9); assertEquals(13.5, law.passes(4600), 1e-9); assertEquals(24, law.passes(20_000), 1e-9);
        assertTrue(Matter.early(5, true, law.passes(4600))); assertFalse(Matter.early(5, true, law.passes(600))); assertTrue(Matter.early(3, true, law.passes(600))); assertFalse(Matter.early(3, false, 0));
    }

    /** The bricks a throwing front asks for reach as high as the dust it is given in the shaders, or the ridges' tops are cut off. */
    @Test
    void roomReachesAsHighAsTheDust() throws Exception {
        String text;
        try (var in = MatterEngine.class.getResourceAsStream("/assets/matter/shaders/waves.glsl")) { text = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8); }
        assertTrue(text.contains("const float STANDS = " + MatterEngine.STANDS + ";"));
    }

    /** The level of a place is made of ground that is read before the front comes there: changed under the bank, it would lift it. Only close round the burst it is mended later. */
    @Test
    void theLevelIsWholeBeforeTheFrontComes() {
        double[] r = {0, 1000, 6000}, comes = {0, 4, 29}, one = {1, 1, 1}, none = {0, 0, 0}, top = {20, 20, 20}; double[][] row = {one}; Front law = new Front(r, comes, one, top, List.of(Dust.SAND), row, row, row, none, 1);
        Waves.Wave w = new Waves.Wave(law, 0, 0, 0, 0, .6f, 1, 0, Waves.LARGE); w.over = true; int n = w.side / w.piece; double[] read = new double[n * n]; for (Waves.Piece p : w.pieces) read[p.j() / w.piece * n + p.i() / w.piece] = p.from();
        int far = w.waits(); double latest = 0, last = 0; for (Waves.Piece p : w.pieces) { assertTrue(p.from() >= last, "in the front's order"); last = p.from(); }
        for (Waves.Piece p : w.pieces) {
            double x = Math.max(Math.max(p.i() * w.cell - w.outer, w.outer - (p.i() + w.piece) * w.cell), 0), z = Math.max(Math.max(p.j() * w.cell - w.outer, w.outer - (p.j() + w.piece) * w.cell), 0), near = Math.hypot(x, z); if (near < 900) continue; int i = p.i() / w.piece, j = p.j() / w.piece;
            for (int b = Math.max(j - far, 0); b <= Math.min(j + far, n - 1); b++) for (int a = Math.max(i - far, 0); a <= Math.min(i + far, n - 1); a++) latest = Math.max(latest, read[b * n + a] - law.arrivalAt(near));
        }
        assertTrue(latest <= 0, "read " + latest + " s after the front has come");
    }

    /** What the shaders are given of the law ready reckoned is what they reckoned at every asking; and an eye that stands on the burst's own point divides by nothing. */
    @Test
    void whatIsTheSameForAPictureIsReckonedOnce() {
        float[] c = Waves.scales(new float[]{10, 20, 1500, 250, 20, 64, 0, 1500, 76, 1}, 10, 1920);
        assertArrayEquals(new float[]{.8f, 1.25f, (float) Math.sqrt(76), 4, (float) (1 / (Math.sqrt(76) * Math.sqrt(2))), (float) (2 * Math.sqrt(76)), 0, 1, 1900, .004f}, c, 1e-5f);
        assertEquals(1, Waves.scales(new float[]{0, 0, 1500, 250, 20, 64, 0, 1500, 12, 1}, 0, 1900)[3], "the lumps of a small burst are not smaller for it");
        for (float v : Waves.scales(new float[]{0, 0, 1500, 250, 20, 64, 0, 1500, 19, 1}, 0, 0)) assertTrue(Float.isFinite(v));
    }

    /** The bank is drawn as long as its front comes and goes by an eye; then the law lets go without a leap, and the picture has the cheap march again. For an eye the front never reaches it is drawn to the end. */
    @Test
    void theLawLetsGoOnceTheFrontHasGoneOverTheEye() {
        double[] r = {0, 1000, 5000}, none = {0, 0, 0}, comes = {0, 4, 24}, blows = {1, 1, 1}; double[][] row = {blows};
        Front law = new Front(r, comes, blows, blows, List.of(Dust.SAND), row, row, row, none, 1);
        assertEquals(4, law.arrivalAt(1000), 1e-9); assertEquals(14, law.arrivalAt(3000), 1e-9); assertEquals(24, law.arrivalAt(9000), 1e-9);
        assertEquals(1, Waves.holds(law, 1000, 0)); assertEquals(1, Waves.holds(law, 1000, 7), "still by the eye"); assertEquals(0, Waves.holds(law, 1000, 10)); assertEquals(1, Waves.holds(law, 6000, 23.9f));
        float was = 1; for (double age = 7; age < 10; age += .05) { float now = Waves.holds(law, 1000, age); assertTrue(now <= was && was - now < .03, "no leap: " + age); was = now; }
        // an eye high over the dust sees it go: four times as slowly, and no later begun
        was = 1; for (double age = 7; age < 20; age += .05) { float now = Waves.holds(law, 1000, age, 1); assertTrue(now <= was && was - now < .0075, "too fast from above: " + age); assertTrue(now >= Waves.holds(law, 1000, age)); was = now; } assertEquals(0, was, 1e-3);
        assertEquals(0, Waves.aloft(81.6, 65, 19)); assertEquals(1, Waves.aloft(130, 65, 8)); assertEquals(0, Waves.aloft(Double.NaN, 65, 8));
        assertEquals(0, Waves.aloft(500, 65, 19), "by a high crest the matter's own dust is thick enough, from any height"); assertEquals(0, Waves.aloft(73, 65, 8), "in the dust"); was = 0; for (double y = 70; y < 90; y += .25) { float now = (float) Waves.aloft(y, 65, 8); assertTrue(now >= was && now - was < .05, "leaps at " + y); was = now; }
        int n = 64; float[] flat = new float[n * n], floor = new float[n * n], hills = new float[n * n]; for (int k = 0; k < n * n; k++) { floor[k] = k / n == 5 ? 60 : 4; hills[k] = (float) (20 + 40 * Math.sin(k % n / 1.5) * Math.cos(k / n / 1.4)); }
        assertEquals(1, Waves.gentle(floor, flat, n, 30, 32, 32, 11), "gentle land, a ridge far off"); assertEquals(0, Waves.gentle(hills, flat, n, 30, 32, 32, 11), "between hills the matter's own dust is drawn");
        was = 0; for (double z = 5.5; z < 30; z += .05) { float now = (float) Waves.gentle(floor, flat, n, 30, 32, z, 11); assertTrue(z == 5.5 || Math.abs(now - was) < .05, "leaps at " + z); was = now; }
    }

    /** On a map of another scale and over wet ground a front throws the air as fast; one that only lifts dust throws none. */
    @Test
    void aFrontThrowsAsFastAtAnyScaleAndInRain() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}, fast = {50, 40}; double[][] row = {one};
        Front throwing = new Front(r, none, one, one, List.of(Dust.SAND), row, row, row, none, 1).thrown(fast, fast), still = new Front(r, none, one, one, List.of(Dust.SAND), row, row, row, none, 1);
        for (Front f : List.of(throwing, throwing.scaled(.1, at -> at), throwing.soaked())) { assertTrue(f.throwing()); assertEquals(50, f.ahead()[0]); assertEquals(40, f.up()[1]); }
        assertFalse(still.throwing()); assertFalse(still.scaled(.1, at -> at).throwing());
    }

    /** More kinds of ground than the shader's table holds: the nearest one of the same behaviour stands in. */
    @Test
    void aFullTableOfGroundKindsTakesTheNearest() {
        List<Dust> met = new ArrayList<>(); for (int i = 0; i < 15; i++) { assertEquals(i, Waves.place(met, Dust.SAND)); met.add(Dust.of("grey " + i, .07 * i, .07 * i, .07 * i)); }
        met.add(Dust.WATER);
        assertEquals(10, Waves.place(met, Dust.of("another grey", .71, .71, .71)));
        assertEquals(15, Waves.place(met, new Dust("sea", .5f, .5f, true, false, 1)));
    }

    /** A house 10 m wide in a cell of 36 m of grass gives the dust of its own ground, wherever in the cell it stands. */
    @Test
    void aHouseGivesTheDustOfItsOwnGround() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}, town = {9, 9}; double[][] nothing = {none, none};
        Front law = new Front(r, none, one, one, List.of(Dust.SAND, Dust.EARTH), new double[][]{none, town}, nothing, nothing, none, 1);
        for (float off : new float[]{0, 12}) {
            Waves.Patch p = Waves.patch(new MatterBlocks() {
                private boolean house(float x, float z) { return Math.abs(x - off) <= 5 && Math.abs(z) <= 5; }
                @Override public float height(float x, float z) { return house(x, z) ? 74 : 64; }
                @Override public Dust kind(float x, float z) { return house(x, z) ? Dust.EARTH : Dust.SAND; }
                @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
                @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
                @Override public boolean full(int x, int y, int z) { return false; }
            }, law, 0, 0, 36, 50);
            assertEquals(9. * 100 / (36 * 36), p.fine(), .4, "house " + off + " m off"); assertEquals(Dust.EARTH, p.kind());
            assertEquals(64 + 10. * 100 / (36 * 36), p.height(), 1); assertEquals(p.height(), p.low(), "a house is no tower");
        }
        assertEquals(Dust.GREY, law.of(List.of(Dust.SAND, Dust.GREY)).scaled(.5, at -> at).dust(Dust.EARTH)); assertEquals(Dust.SNOW, law.dust(Dust.SNOW));
    }

    /** At the foot of a tower the dust was born at the height of its cell's mean, tens of metres over a square left bare. */
    @Test
    void aTowerDoesNotRaiseTheGroundBesideIt() {
        double[] r = {0, 100}, none = {0, 0}, one = {1, 1}; double[][] nothing = {none}; Front law = new Front(r, none, one, one, List.of(Dust.SAND), new double[][]{one}, nothing, nothing, none, 1);
        for (float wide : new float[]{12, 30}) {
            Waves.Patch p = Waves.patch(new MatterBlocks() {
                @Override public float height(float x, float z) { return Math.abs(x) <= .5f * wide ? 164 : 64; }
                @Override public Dust kind(float x, float z) { return Dust.SAND; }
                @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
                @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer out) { return true; }
                @Override public boolean full(int x, int y, int z) { return false; }
            }, law, 0, 0, 40, 50);
            if (wide < 20) { assertTrue(p.height() < 64 + 12, "lifted to " + p.height()); assertEquals(p.height(), p.low(), 12); } else assertEquals(64, p.low(), "the square before a tower that fills the cell");
        }
    }

    @Test
    void whoStandsInThrownDustGetsFineCells() {
        assertTrue(MatterEngine.finest(28, 200, true) > 2, "lobes from afar");
        assertTrue(MatterEngine.finest(28, 5, true) < .5, "at the eye");
        assertEquals(MatterEngine.finest(1, 0, false), MatterEngine.finest(0, 0, false), "a veil without depth");
    }

    /** The height at which the dust round the eye ends is that of its own place: it does not sink as the front runs off, does not go by a front that has not come, and lets go slowly. */
    @Test
    void theDustEndsByItsOwnPlacesCrest() {
        Front law = new Front(new double[]{100, 1100, 4100, 5100}, new double[]{0, 2, 17, 22}, new double[]{0, 0, 0, 0}, new double[]{50, 40, 10, 0}, List.of(), new double[0][], new double[0][], new double[0][], new double[]{1, 1, 1, 0}, 60);
        double comes = law.passes(1900), there = Waves.tops(law, comes, 1900); assertEquals(32, there, 1e-6);
        assertEquals(0, Waves.tops(law, law.passes(950), 1900), "not near yet"); assertEquals(there, Waves.tops(law, comes + 7, 1900), 1e-9, "the front is far off by now, and lower");
        double was = there; for (double t = comes + 7; t < comes + 60; t += .05) { double now = Waves.tops(law, t, 1900); assertTrue(now >= was && now < 1.02 * was + 1e-9, "lets go in one frame"); was = now; } assertTrue(was > 1e4, "never lets go");
        assertTrue(Waves.tops(law, 20, 9000) > 0, "past its last place it has the last crest");
    }

    /** The grains by the eye wake as the front comes near it and not before, nor for one that ends short of it; else they would cost their memory and passes for every far burst. */
    @Test
    void theGrainsWakeWhenTheFrontIsNear() {
        double[] warm = {1, 1, 0}, top = {25, 25, 25};
        Front law = new Front(new double[]{100, 1100, 4100}, new double[]{0, 2, 17}, new double[]{0, 0, 0}, top, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        double comes = law.passes(1900); assertEquals(6, comes, 1e-6);
        assertEquals(0, Waves.crest(law, comes - 3, 1900, 350)); assertEquals(0, Waves.crest(law, comes + 3, 1900, 350)); assertEquals(0, Waves.crest(law, 17, 5000, 350), "it never comes there");
        assertEquals(25, Waves.crest(law, comes, 1900, 350), 1e-9); assertEquals(25, Waves.crest(law, comes - 1, 1900, 350), 1e-9, "from some way off on");
        // where the wind blows long, a great burst or far off, they wake by its coming all the same: by its end the ring had passed them asleep
        Front great = new Front(new double[]{100, 1100, 4100}, new double[]{0, 2, 17}, new double[]{4, 4, 4}, top, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        assertEquals(25, Waves.crest(great, 6, 1900, 350), 1e-9); assertEquals(25, Waves.crest(great, 9.9, 1900, 350), 1e-9, "till it has blown out");
    }

    /** A server that sets the game's time back holds the burst's clock for a step or more; a front of speed nothing has no drawn face. */
    @Test
    void aHeldClockDoesNotTakeTheFaceAway() {
        assertEquals(1, Waves.pace(0)); assertEquals(1, Waves.pace(.01)); assertEquals(.9, Waves.pace(.9)); assertEquals(2, Waves.pace(2));
    }

    /** The whole lattice of grains is walked while the ring is in it and in no other step; a moment missed at either end would leave a strip of ground without grains. */
    @Test
    void theRingIsLookedForWhileItIsThere() {
        double[] warm = {1, 1, 0}, top = {25, 25, 25};
        Front law = new Front(new double[]{100, 1100, 4100}, new double[]{0, 2, 17}, new double[]{1, 1, 1}, top, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        // it comes to 1550 m at 4.25 s and to 2350 m at 8.25 s
        assertFalse(Waves.over(law, 4.1, 4.2, 1950, 400)); assertTrue(Waves.over(law, 4.2, 4.3, 1950, 400)); assertTrue(Waves.over(law, 6, 6.05, 1950, 400));
        assertTrue(Waves.over(law, 8.4, 8.45, 1950, 400), "the ring's own breadth"); assertFalse(Waves.over(law, 8.7, 8.8, 1950, 400)); assertFalse(Waves.over(law, 16, 17, 6000, 400), "it ends before");
        assertTrue(Waves.over(law, 0, .05, 50, 400), "over the burst itself");
    }

    /** The dust an earlier front has left lies ahead of a later one: cleared as the later one's own, the land stood bare for half a second between two bursts. */
    @Test
    void aFrontThatHasGoneByLeavesItsDustToTheNext() {
        double[] one = {1, 1, 1};
        Front law = new Front(new double[]{100, 1100, 4100}, new double[]{0, 2, 17}, one, one, List.of(), new double[0][], new double[0][], new double[0][], one, 60);
        double gone = law.passes(1950); assertTrue(Waves.trod(law, 1950, gone + .1)); assertFalse(Waves.trod(law, 1950, gone - .1), "still on its way: ahead of it the land is clear"); assertFalse(Waves.trod(law, 5000, 30), "it never came so far");
    }

    /** A front's dust ends over its crest, by the land it lies on and not by one height for all there is round the eye: on hills that went up and down in steps as the eye walked. */
    @Test
    void theDustEndsOverTheLandItLiesOn() {
        float[] there = MatterEngine.ceiling(25); assertEquals(25, there[0], 1e-3); assertTrue(there[1] > there[0] && there[1] < 1.5 * 25);
    }

    /** One front has the drawn roll: the one about to reach the eye keeps it when another burst goes off, or its dark face would turn into a pale band in a frame. */
    @Test
    void theFrontAboutToComeKeepsTheRollWhenAnotherIsBorn() {
        double[] nothing = {0, 0, 0}, warm = {1, 1, 0};
        Front law = new Front(new double[]{100, 1000, 4000}, new double[]{0, 2, 17}, new double[]{.5, .5, .5}, nothing, List.of(), new double[0][], new double[0][], new double[0][], warm, 60);
        assertTrue(Waves.away(law, 1900, 4.3) < Waves.away(law, 2250, .1)); assertTrue(Waves.away(law, 1900, 12) > Waves.away(law, 2250, 7), "gone by long ago");
    }

    /** Out over the sea a front keeps the dust of its shore for a way, then is spray; a lake it crosses as earth; from the sea it comes ashore as spray and is of earth within some tens of metres. */
    @Test
    void theWallGoesOverIntoSprayFarFromAShoreAndBackOnLand() {
        double[] r = {1, 6000}, none = {0, 0}, one = {1, 1}; Front dust = new Front(r, none, one, one, List.of(Dust.EARTH), new double[][]{one}, new double[][]{none}, new double[][]{none}, none, 1);
        // to the east land to 300 m and the sea after it; to the west a lake 500 m wide in the land
        MatterBlocks out = new MatterBlocks() {
            @Override public float height(float x, float z) { return 64; }
            @Override public Dust kind(float x, float z) { return x > 300 || x < -300 && x > -800 ? Dust.WATER : Dust.EARTH; }
            @Override public boolean full(int x, int y, int z) { return y < 64; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer to) { return true; }
        };
        Waves.Wave w = new Waves.Wave(dust.over(new Front.Water(Dust.WATER, Dust.WATER, one, 600, false)), 0, 0, 0, 0, 0, 1, 0, 128); w.over = true; w.cross(out, 3000);
        assertEquals(0, w.open(250, 0), 0); assertEquals(0, w.open(850, 0), .02); assertTrue(w.open(1200, 0) > .3 && w.open(1200, 0) < .7); assertEquals(1, w.open(1700, 0), .01);
        for (int x = 0; x < 2500; x += 20) assertEquals(0, w.open(-x, 0), .01, x + " m over the lake's side");
        MatterBlocks in = new MatterBlocks() {
            @Override public float height(float x, float z) { return 64; }
            @Override public Dust kind(float x, float z) { return x > 500 ? Dust.EARTH : Dust.WATER; }
            @Override public boolean full(int x, int y, int z) { return y < 64; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer to) { return true; }
        };
        Waves.Wave s = new Waves.Wave(dust.over(new Front.Water(Dust.WATER, Dust.WATER, one, 600, true)), 0, 0, 0, 0, 0, 1, 0, 128); s.over = true; s.cross(in, 3000);
        assertEquals(1, s.open(20, 0), 0); assertEquals(1, s.open(460, 0), .01); assertEquals(0, s.open(600, 0), .01);
        assertTrue(dust.over(new Front.Water(Dust.WATER, Dust.WATER, one, 600, true)).scaled(.1, at -> at).water().keeps() < 61);
    }

    /** Ground nobody knows is neither land nor sea: a wave from the open sea stays white over it, its cells with the wall, and turns to earth on the land the player has round them. */
    @Test
    void overUnknownGroundTheWallGoesOnAsItWas() {
        double[] r = {1, 6000}, none = {0, 0}, one = {1, 1}, spray = {.5, .5}; Front law = new Front(r, none, one, one, List.of(Dust.EARTH), new double[][]{one}, new double[][]{none}, new double[][]{none}, none, 1);
        // blocks within 190 m of a player 900 m out, who stands on a coast 700 m from the burst; beyond them all is taken for earth
        MatterBlocks b = new MatterBlocks() {
            @Override public float height(float x, float z) { return 64; }
            @Override public boolean known(float x, float z) { return Math.max(Math.abs(x - 900), Math.abs(z)) < 230; }
            @Override public Dust kind(float x, float z) { return known(x, z) && x < 700 ? Dust.WATER : Dust.EARTH; }
            @Override public boolean full(int x, int y, int z) { return y < 64; }
            @Override public boolean solid(int level, int bx, int by, int bz) { return false; }
            @Override public boolean fill(int level, int bx, int by, int bz, java.nio.ByteBuffer to) { return true; }
        };
        for (boolean sea : new boolean[]{true, false}) {
            Front over = law.over(new Front.Water(Dust.WATER, Dust.WATER, spray, 600, sea)); Waves.Wave w = new Waves.Wave(over, 0, 0, 0, 0, 0, 1, 0, 128); w.over = true; w.cross(b, 3000);
            for (int x = 0; x < 650; x += 50) assertEquals(sea ? 1 : 0, w.open(x, 0), .01, x + " m");
            for (int x = 800; x < 2500; x += 50) assertEquals(0, w.open(x, 0), .01, x + " m");
            Waves.Patch p = Waves.patch(b, over, 0, Double.NaN, 0, null, 400, 0, 20, 400, w.open(400, 0));
            assertEquals(sea ? Dust.WATER : Dust.EARTH, p.kind()); assertEquals(sea ? .5 : 1, p.fine(), .02);
        }
    }
}
