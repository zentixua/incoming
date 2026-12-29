package ua.zentix.matter;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the detail renews itself ({@link MatterPicture#life}, {@link Turns}): sooner in a violent flow, and never all at once. */
class MatterLifeTest {
    /** The pair that stands in for torn lumps: what deforms fast is renewed before it is hair. Nothing leaps between: a fire at some limit would flicker. */
    @Test
    void aFlowThatDeformsShortensTheLife() {
        assertEquals(3.2, MatterPicture.life(0, 0)); assertEquals(3.2, MatterPicture.life(8, 0));      // mist alone
        assertEquals(.4, MatterPicture.life(16, 9)); assertEquals(.4, MatterPicture.life(31, 12)); assertEquals(.4, MatterPicture.life(500, 1));
        assertTrue(MatterPicture.life(15, 40) >= 1.1);
        for (double v = 0; v < 40; v += .05) { double a = MatterPicture.life(v, 9), b = MatterPicture.life(v + .05, 9); assertTrue(b <= a && b > .9 * a, "at " + v); }
    }

    /**
     * Where bricks ran short a lump fills the view: it may not be exchanged in the blink that a small one takes ({@code run.sh town} shows it). Cells as the settings have them, and twice as coarse, keep their pace, and between nothing leaps.
     */
    @Test
    void aLumpAsWideAsTheViewTurnsSlowly() {
        for (MatterSettings s : new MatterSettings[]{MatterSettings.LOW, MatterSettings.MEDIUM, MatterSettings.HIGH}) assertEquals(1, MatterPicture.calmer(s.angle()));
        assertEquals(1, MatterPicture.calmer(2 * MatterSettings.MEDIUM.angle()), 1e-6);
        // the owner's game: cells 64 times coarser. SPREAD of a turn (node.glsl) lies between the lumps, the rest one lump takes
        Turns t = new Turns(); t.step(.1, .1, MatterPicture.LONG * MatterPicture.calmer(64 * MatterSettings.MEDIUM.angle())); double lump = (1 - .85) / t.rate;
        assertTrue(lump > 2, "a lump of the whole view goes within " + lump + " s");
        for (double a = .001; a < 1; a *= 1.02) { double one = MatterPicture.calmer(a), next = MatterPicture.calmer(1.02 * a); assertTrue(next >= one && next < 1.02 * one, "at " + a); }
    }

    private static Brick brick(int level, int x) { Brick b = new Brick(x, level, x, 0, 0, 1); b.empty = false; return b; }

    /** It goes by the cells there are: smoke a kilometre off, or a stem that keeps its fine cells while all else is short, is not held for the asked ones. */
    @Test
    void thePaceGoesByTheCellsSeen() {
        double asked = 64 * MatterSettings.MEDIUM.angle();
        assertEquals(asked, MatterPicture.seen(new Brick[]{brick(7, 0), null}, asked, 512, 128, 512), 1e-6, "around the eye");
        assertTrue(MatterPicture.seen(new Brick[]{brick(7, 5)}, asked, 0, 0, 0) < .02, "far off"); assertTrue(MatterPicture.seen(new Brick[]{brick(2, 12)}, asked, 0, 0, 0) < .01, "fine cells");
        Brick clear = brick(7, 0); clear.empty = true; assertTrue(MatterPicture.seen(new Brick[]{clear, brick(2, 12)}, asked, 0, 0, 0) < .01, "clear air has no lumps");
        assertEquals(.011, MatterPicture.seen(new Brick[]{brick(7, 0)}, .011, 0, 0, 0), 1e-9, "enough bricks: as ever");
    }

    private static double part(double x) { return Math.clamp(x, 0, 1); }

    /** Frames at 60 a second see each solution {@code late} steps after its time, as the game shows it. The most of a turn one frame made; {@code life} by the time. */
    private static double most(double late, java.util.function.DoubleUnaryOperator life, java.util.function.DoubleSupplier step) {
        Turns t = new Turns(); double time = 0, was = Double.NaN, most = 0, now = 0; { double d = step.getAsDouble(); t.step(d, d, life.applyAsDouble(0)); }
        for (int n = 0; n < 400; n++) {
            double dt = step.getAsDouble(), arrives = time + dt + late * dt;
            for (; now < arrives; now += 1 / 60.) { double s = part(t.second() + t.since(now - time)); if (!Double.isNaN(was)) most = Math.max(most, Math.abs(s - was)); was = s; }
            boolean second = t.ended % 2 == 0; double seen = part(t.second() + t.since(arrives - time));
            if (t.step(dt, dt, life.applyAsDouble(time))) assertEquals(second ? 0 : 1, seen, 1e-4, "a phase that begins again was seen");
            time += dt;
        }
        return most;
    }

    /** Whenever a solution comes, up to a step late, no frame turns more than an even turn does. */
    @Test
    void aSolutionThatComesLateLeapsNowhere() {
        for (double dt : new double[]{.05, 1 / 15., .1, .25, .4}) for (double life : new double[]{.4, 1, 3.2, 32}) for (double late = 0; late <= 1; late += .25) {
            double even = 1 / 60. / Math.max(life / 2 - dt, 2 * dt); assertEquals(even, most(late, x -> life, () -> dt), .02 * even + 1e-6, "step " + dt + ", life " + life + ", late " + late);
        }
    }

    /** All the parts of a cut step are worked in the frames after the whole of it, each after the one before. */
    @Test
    void thePartsOfAStepLeapNowhere() {
        for (double whole : new double[]{.05, .1}) for (int parts = 1; parts <= 6; parts++) for (double life : new double[]{.4, 1, 3.2}) {
            double d = whole / parts, time = 0, now = 0, was = Double.NaN, most = 0; Turns t = new Turns(); t.step(d, whole, life);
            for (int n = 0; n < 600; n++) {
                for (; now < time + whole + d / 2; now += 1 / 60.) { double s = part(t.second() + t.since(now - time)); if (!Double.isNaN(was)) most = Math.max(most, Math.abs(s - was)); was = s; }
                t.step(d, whole, life); time += d;
            }
            assertEquals(1 / 60. / Math.max(life / 2 - whole, 2 * whole), most, .003, "step " + whole + " in " + parts + ", life " + life);
        }
    }

    /** A blast in air that is clean again does not begin at the pace of the calm cloud that was there. */
    @Test
    void aNewCloudHasItsOwnPaceAtOnce() {
        Turns t = new Turns(); for (int i = 0; i < 20; i++) t.step(.05, .05, 3.2); double calm = t.rate; t.clear(); t.step(.05, .05, .4); assertTrue(t.rate > 5 * calm);
    }

    /** A strike beside a calm cloud, and steps cut into parts: the pattern of the calm cloud turns faster, and in no frame leaps. */
    @Test
    void aStrikeBesideACalmCloudDoesNotTurnItAtOnce() {
        for (int seed = 0; seed < 40; seed++) {
            Random r = new Random(seed); double at = 4 + 2 * r.nextDouble();
            assertTrue(most(.5, t -> t > at && t < at + 5 ? .4 : 3.2, () -> .1) < .13); assertTrue(most(.5, t -> t > at && t < at + 5 ? .4 : 3.2, () -> r.nextInt(3) == 0 ? .1 : .1 / (1 + r.nextInt(4))) < .3);
        }
    }

    @Test
    void theSeedsAreWholeAgainWhenTheCountIs() {
        assertEquals(0, 1300 * 5.13 % 13, 1e-6);
        Turns t = new Turns(); t.ended = 2599; t.gone = 1; t.step(.1, .1, 1); assertEquals(0, t.ended);
    }
}
