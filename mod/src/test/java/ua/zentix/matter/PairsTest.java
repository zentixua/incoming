package ua.zentix.matter;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

/** The clock of the two solutions the picture lies between ({@link Pairs}): frames as {@code Matter.advance} and {@code MatterDraw.draw} make them. */
class PairsTest {
    /** Most of the picture's share a frame's solution change may move by itself; how late a solution was at worst, s; what one frame took of a step's works at most; when the first was shown, s; longest time without another solution, s, and from the first of them; what the first frame took. All but the first shown and the gap after half a second: a cloud's first solutions are late. */
    private record Seen(double leap, double late, double most, double first, double gap, double burst, double[] works, double[] lag, int still, double jump) {}

    /** Shares of the passes of a step, as {@code MatterEngine.begin} gives them. */
    private static double[] WORKS = {.14, .11, .11, .1, .16, .15, .17, .06};
    /** The light of a solution, in the frame it is first shown. */
    private static double LIGHT = 0;
    /** How far the solver is behind at first, s. */
    private static double LEFT = 0;

    private static Seen run(double seconds, IntToDoubleFunction frame, IntToDoubleFunction step) { return run(seconds, frame, step, 0); }

    /** {@code prepares}: frames that prepare a step before its first pass, the one it begins in among them; none: that takes no time. */
    private static Seen run(double seconds, IntToDoubleFunction frame, IntToDoubleFunction step, int prepares) {
        double before = 0, credit = 0, moment = 0, seen = 0, jump = 0, end = -LEFT, time = 0, from = Double.NaN, to = 0, begun = 0, length = 0, leap = 0, late = 0, most = 0, first = -1, last = 0, gap = 0, burst = 0, pace = frame.applyAsDouble(0);
        double[] works = new double[(int) Math.ceil(seconds) + 1], lag = new double[works.length];
        int still = 0; boolean slowly = false; int steps = 0, frames = 0, prepare = 0, work = WORKS.length; MatterEngine.Pace spread = new MatterEngine.Pace();
        for (double t = 0; t < seconds; ) {
            double f = frame.applyAsDouble(frames++), took = 0; pace += (f - pace) * .1; boolean single = pace < .05; double lead = Pairs.lead(single, pace, length), behind = Math.max(t + .05 + (single ? Pairs.WORK : 0) - end, 0); boolean eases = Pairs.eases(single, pace, behind); credit = Pairs.credit(credit, f);
            if (Pairs.free(single, prepare > 0 || work < WORKS.length, time != to)) while (Pairs.begins(t, end, lead)) {
                length = single && !eases && behind - .05 > .2 ? Matter.longer(Math.min(t + .05 - end, Matter.SHARED), 5) : single && behind - .05 > .2 ? .1 : step.applyAsDouble(steps); if (eases && !Pairs.affords(credit, f, length)) break; credit = Math.max(credit - length, -.05); steps++; begun = t; end += length;
                if (single) { prepare = prepares; work = 0; before = 0; if (prepares == 0) spread.ready(0); break; }
                time = end;
            }
            if (single && (prepare > 0 || work < WORKS.length)) {
                double share = eases ? Pairs.eased(t, f, begun, length) : Pairs.worked(t, f, begun, end - length); boolean all = !eases && first >= 0 && Pairs.hurries(behind, .05);
                if (prepare > 0 && --prepare == 0) spread.ready(before); before = share;
                if (prepare == 0) {
                    double at = all ? 1 : spread.at(share), done = 0, all_ = LIGHT + java.util.Arrays.stream(WORKS).sum(); for (int i = 0; i < work; i++) done += WORKS[i];
                    while (work < WORKS.length && MatterEngine.Pace.takes(at, done, WORKS[work], all_, work == 0)) { took += WORKS[work]; done += WORKS[work++]; }
                    if (work == WORKS.length) time = end;
                }
            }
            slowly = eases || slowly && moment < t - 1e-6; moment = slowly ? Pairs.shown(moment, t, to, 2 * length, f) : t;
            if (prepare == 0 && work == WORKS.length && Pairs.due(slowly ? moment : t, to, time)) {
                // the pair before had come to its later solution, which is the earlier one now
                if (!Double.isNaN(from)) { if (t > .5) late = Math.max(late, t - to); if (t <= to + f) leap = Math.max(leap, 1 - Pairs.share(from, to, t)); }
                if (first < 0) first = t;
                gap = Math.max(gap, t - last); last = t; from = to; to = time; took += LIGHT;
            }
            if (first >= 0) { double at = Math.max(Math.min(slowly ? moment : t, to + 2 * length), Double.isNaN(from) ? to : from); if (t > .3) { if (at < seen + f / 3) still++; jump = Math.max(jump, (at - seen) / f); } seen = at; }
            if (t > .5) most = Math.max(most, took);
            works[(int) t] += took * length; lag[(int) t] = behind;
            if (t == 0) burst = took;
            t += f;
        }
        return new Seen(leap, late, most, first, Math.max(gap, seconds - last), burst, works, lag, still, jump);
    }

    @Test
    void aSolutionIsThereBeforeItsTime() {
        for (double fps : new double[]{30, 60, 75, 144}) for (double step : new double[]{.05, .1}) {
            Seen s = run(5, i -> 1 / fps, i -> step);
            // the frame that crosses the time takes the next one over: late by less than a frame, and by that only
            assertTrue(s.late < 1 / fps + 1e-6, fps + " fps, step " + step + ": " + s); assertEquals(0, s.leap, 1e-9);
        }
    }

    @Test
    void theFramesShareTheWorks() {
        assertTrue(run(5, i -> 1 / 60., i -> .05).most < .6); assertTrue(run(5, i -> 1 / 144., i -> .05).most < .25);
    }

    /** Where every frame began a step over the last one's works, a raid's smoke stood still, or was never seen. */
    @Test
    void aSolutionIsShownHoweverLongAStepIsPrepared() {
        for (double fps : new double[]{25, 30, 40, 60, 90}) for (int prepares = 1; prepares <= 5; prepares++) {
            Seen s = run(8, i -> 1 / fps, i -> .05, prepares); double least = Math.max(.1, (prepares + 1) / fps);
            assertTrue(s.first >= 0 && s.gap <= least + 1.01 / fps, fps + " fps, " + prepares + " frames: " + s);
        }
    }

    /** No frame takes much more of a step than one of three. */
    @Test
    void aPreparedStepIsSharedToo() {
        for (double fps : new double[]{60, 75, 90, 144}) { Seen s = run(5, i -> 1 / fps, i -> .05, 1); assertTrue(s.most < .56, fps + " fps: " + s); assertTrue(s.late < 1 / fps + 1e-6, fps + " fps: " + s); }
    }

    /** At 30 frames a second one frame of three took a whole step of a tenth, and the two after it none: 40, 22 and 22 ms on the card. */
    @Test
    void longStepsAreSharedBySlowFrames() {
        for (double fps : new double[]{25, 30, 36, 45}) for (int prepares : new int[]{0, 1}) {
            Seen s = run(5, i -> 1 / fps, i -> .1, prepares); assertTrue(s.most < .58, fps + " fps, " + prepares + ": " + s); assertTrue(s.late < 1 / fps + 1e-6, fps + " fps: " + s);
        }
    }

    /** What the first moments left undone does not come at once where frames are long, but the solver is never left behind for good. */
    @Test
    void longFramesMakeUpLittleByLittle() {
        LEFT = .75;
        try {
            for (double fps : new double[]{22, 25, 28, 31, 36}) for (double step : new double[]{.05, .1}) for (int prepares : new int[]{0, 1}) {
                Seen s = run(9, i -> 1 / fps, i -> step, prepares); String is = fps + " fps, steps of " + step + ", " + prepares + ": seconds solved in each " + java.util.Arrays.toString(s.works) + ", behind " + java.util.Arrays.toString(s.lag);
                assertTrue(s.still == 0 && s.jump < 1.6, is + ", frames that stand still " + s.still + ", longest leap in frames " + s.jump);
                for (int k = 0; k < 8; k++) { assertTrue(s.works[k] < 1.3, is); if (k > 0) assertTrue(s.lag[k] < s.lag[k - 1] + .06, is); }
                assertTrue(s.lag[8] < .3, is);
            }
        } finally { LEFT = 0; }
    }

    /** Whatever the works cost on a card, and with the light in the last frame, no frame of three has more than its third and half a work. */
    @Test
    void theFramesOfAStepAreAlike() {
        double[] was = WORKS;
        try {
            for (double[] w : new double[][]{{.10, .08, .08, .06, .12, .11, .16, .05}, {.05, .05, .05, .1, .1, .1, .25, .02}, {.2, .15, .15, .05, .03, .1, .1, .02}}) for (int prepares : new int[]{0, 1}) {
                WORKS = w; LIGHT = 1 - java.util.Arrays.stream(w).sum(); double widest = java.util.Arrays.stream(w).max().orElseThrow();
                Seen s = run(5, i -> 1 / 60., i -> .05, prepares); assertTrue(s.most <= 1 / 3. + widest / 2 + 1e-6, prepares + ": " + s);
            }
        } finally { WORKS = was; LIGHT = 0; }
    }

    /** The plan follows the card: each work's middle time, found from any beginning, whatever single samples say. */
    @Test
    void theCostOfAWorkIsItsUsualTime() {
        Costs c = new Costs(); double guess = c.of(Costs.LIGHT); c.sample(Costs.LIGHT, 80); assertEquals(guess, c.of(Costs.LIGHT), "guesses and times do not mix");
        for (int k = 0; k < Costs.KINDS; k++) if (k != Costs.LIGHT) c.sample(k, 1);
        for (int i = 0; i < 60; i++) c.sample(Costs.LIGHT, i % 9 == 5 ? 60 : 2);
        assertEquals(2, c.of(Costs.LIGHT), .4); assertEquals(1, c.of(Costs.MATTER), 1e-9);
    }

    /** Sooner than when a solution was shown half a step after its own time. */
    @Test
    void aCloudIsSeenAtOnce() { assertTrue(run(1, i -> 1 / 60., i -> .05).first < .05); double half = run(1, i -> 1 / 60., i -> .05, 1).burst; assertTrue(half > .4 && half < .64, "two frames share the first step: " + half); }

    @Test
    void stepsOfEveryLengthFollowEachOther() {
        double[] steps = {.05, .025, .025, .1, .05, .1, .025};
        Seen s = run(5, i -> 1 / 60., i -> steps[i % steps.length]); assertEquals(0, s.leap, 1e-9); assertTrue(s.late < .05, s.toString());
    }

    @Test
    void longFramesTakeWholeSteps() {
        for (double fps : new double[]{8, 12, 19}) { Seen s = run(5, i -> 1 / fps, i -> .05); assertEquals(0, s.leap, 1e-9); assertTrue(s.late <= 1 / fps, fps + " fps: " + s); }
    }

    @Test
    void oneLongFrameIsMadeUpFor() {
        Seen s = run(5, i -> i == 100 ? .3 : 1 / 60., i -> .05); assertEquals(0, s.leap, 1e-9);
    }

    @Test
    void theShareGoesFromTheOneToTheOther() {
        assertEquals(1, Pairs.share(Double.NaN, 3, 2)); assertEquals(0, Pairs.share(1, 2, 1)); assertEquals(.5, Pairs.share(1, 2, 1.5), 1e-9); assertEquals(1, Pairs.share(1, 2, 2.3)); assertEquals(1, Pairs.share(2, 2, 2));
        assertTrue(Pairs.due(0, Double.NaN, 0)); assertFalse(Pairs.due(3, 2, 2)); assertFalse(Pairs.due(1.9, 2, 2.05)); assertTrue(Pairs.due(2, 2, 2.05));
    }

    /** A step is solved before its time: an event whose emitters go by a clock that stands still past the present gives as much in it as in the ones before. */
    @Test
    void aClockThatEndsAtThePresentGoesOn() {
        for (double now : new double[]{.02, 3, 700}) for (double rate : new double[]{1, 72}) {
            java.util.function.DoubleUnaryOperator clock = m -> rate * Math.min(m, now);
            for (double from : new double[]{now - .05, now - .01, now, now + .04, now + .1}) {
                double given = Matter.ahead(clock, from + .05, now) - Matter.ahead(clock, from, now);
                assertEquals(.05 * rate, given, 1e-9 * rate * (1 + now), "from " + from + " at " + now);
            }
        }
        assertEquals(-1, Matter.ahead(m -> Math.min(m, 0), -1, 0), 0, "before it began its clock is asked as it is");
        assertTrue(Double.isNaN(Matter.ahead(m -> Double.NaN, 5, 4)), "a forgotten clock stays forgotten");
    }

    /**
     * Frames longer than a step, as {@code Matter.advance} takes them: {@code parts} of a step, each prepared in pieces of 1 ms for {@code prepares} ms.
     * Shares of the frames that had a new solution to show and how far, s, the last one is behind the end; with a long quiet time before.
     */
    private static double[] slow(double frame, int parts, int prepares) {
        long[] clock = {0}; Works works = new Works(() -> clock[0]); double end = 0, time = 0, to = 0, behind = 0; int shown = 0, frames = 200;
        for (int k = 0; k < frames; k++) {
            double t = k * frame; long opened = clock[0]; behind = Math.max(t - end - frame, 0); double way = Math.min(1 + behind / .05, 2);
            java.util.function.LongSupplier left = () -> (long) (10e6 * way) - (clock[0] - opened); Runnable through = () -> works.go(1, Math.max(left.getAsLong(), 1_000_000), true, w -> w.run().run());
            boolean made = works.busy(); if (made) through.run();
            if (!works.busy()) { time = end; for (int i = 0; i < 3; i++) {
                if (i > 0) { through.run(); if (works.busy()) break; made = true; time = end; }
                if (!Pairs.begins(t, end, 0) || !Pairs.another(made, left.getAsLong(), works.prepared())) break;
                for (int p = 0; p < parts; p++) { for (int j = 0; j < prepares; j++) works.prepare(() -> clock[0] += 1_000_000); for (double w : WORKS) works.add(new Works.Work(0, w, () -> {}, false)); }
                works.begun(LIGHT); end += behind > .2 || Pairs.begins(t, end + .05, 0) ? .1 : .05;
            } }
            through.run(); if (!works.busy()) time = end;
            if (!works.busy() && time != to) { shown++; to = time; }
            clock[0] += 1_000_000;
        }
        return new double[]{shown / (double) frames, frames * frame - to};
    }

    /** A step whose preparation takes more than a slow frame has goes on in the next, all its parts, and what it makes is shown. */
    @Test
    void aSlowFrameLeavesNoStepForGood() {
        for (double frame : new double[]{.055, .06, .1}) for (int parts = 1; parts <= 3; parts++) for (int prepares : new int[]{0, 3, 8, 14}) {
            double[] s = slow(frame, parts, prepares); String is = frame + " s, " + parts + " parts of " + prepares + " ms: shown " + s[0] + ", behind " + s[1];
            if (parts * prepares <= 14) { assertTrue(s[0] > .45, is); assertTrue(s[1] < .45, is); } else assertTrue(s[0] > .15, is);
        }
    }

    /**
     * How fast the matter's clock goes beside the world's, and how far it is behind, s, over {@code seconds} of frames of {@code frame} s as {@code Matter.advance} takes them where they are longer than a step; a step is prepared for
     * {@code prepares} ms, the card takes {@code card} ms a frame, the fastest air crosses five of its cells a second. Nothing young bursts.
     */
    private static double[] clock(double frame, int prepares, double card, double seconds) {
        long[] clock = {0}; Works works = new Works(() -> clock[0]); double end = 0, start = 0, behind = 0, taken = .05; int frames = (int) (seconds / frame);
        for (int k = 1; k <= frames; k++) {
            double now = k * frame; long opened = clock[0]; if (Matter.letGo(now - start - end, frame, Math.min(frame, .25), card, false)) start = Matter.lets(start, now - end, taken);
            behind = Math.max(now - start - end - frame, 0); double late = behind;
            java.util.function.LongSupplier left = () -> Matter.slice(frame, late) - (clock[0] - opened); Runnable through = () -> works.go(1, Math.max(left.getAsLong(), 1_000_000), true, w -> w.run().run());
            boolean made = works.busy(); if (made) through.run();
            if (!works.busy()) for (int i = 0; i < 3; i++) {
                if (i > 0) { through.run(); if (works.busy()) break; made = true; }
                if (!Pairs.begins(now, start + end, 0) || !Pairs.another(made, left.getAsLong(), works.prepared())) break;
                for (int j = 0; j < prepares; j++) works.prepare(() -> clock[0] += 1_000_000); for (double w : WORKS) works.add(new Works.Work(0, w, () -> {}, false)); works.begun(LIGHT);
                end += taken = Matter.longer(now + .05 - start - end, 5);
            }
            through.run(); clock[0] += 1_000_000;
        }
        return new double[]{end / (frames * frame), behind};
    }

    /**
     * What a strike puts into the air lives in real time however slow the game is: where a step was prepared over several frames and brought a tenth of a second all the same, a player at 15 frames a second saw 37 s of
     * smoke in 109 s, and dust stood in an empty place for minutes.
     */
    @Test
    void smokeIsAsOldAsTheClockSaysInASlowGame() {
        for (double frame : new double[]{.055, 1 / 15., .1, .2, .5, 1}) for (int prepares : new int[]{2, 10, 25, 45}) for (double card : new double[]{5, 40}) {
            double[] c = clock(frame, prepares, card, 100); String is = frame + " s a frame, " + prepares + " ms a step, card " + card + " ms: " + c[0] + " of the clock, " + c[1] + " s behind";
            assertTrue(c[0] > .97 && c[0] < 1.01, is); assertTrue(c[1] <= 1 + frame, is);
        }
    }

    /** Two long frames close together while something young bursts on a slow card: what is let go never sets the clock back, or the air runs faster than time. */
    @Test
    void theAirNeverRunsFasterThanTime() {
        for (double frame : new double[]{1 / 15., .1}) for (int g = 20; g <= 60; g += 3) for (int h = 20; h <= 60; h += 3) for (int gap = 1; gap < 5; gap++) {
            double now = 0, start = 0, end = 0, taken = .05, pace = frame, from = 0, was = 0;
            for (int k = 0; k < 90; k++) {
                double f = k == 30 ? g / 100. : k == 30 + gap ? h / 100. : frame; now += f;
                if (Matter.letGo(now - start - end, f, pace, 40, true)) start = Matter.lets(start, now - end, taken);
                pace += (Math.min(f, .25) - pace) * .1; double behind = Math.max(now - start - end - f, 0);
                if (Pairs.begins(now, start + end, 0)) end += taken = behind > .2 ? Matter.longer(now + .05 - start - end, 5) : Pairs.begins(now, start + end + .05, 0) ? .1 : .05;
                if (k == 30 + gap) { from = end; was = now; }
            }
            assertTrue(end - from < now - was + 1, frame + " s a frame, two of " + g + " and " + h + " hundredths: " + (end - from) + " s of air in " + (now - was));
        }
    }

    /** The same where frames share a step's works, with steps that take up to five of them to prepare. */
    @Test
    void smokeIsAsOldAsTheClockSaysWhereAStepTakesManyFrames() {
        for (double frame : new double[]{1 / 60., 1 / 30., 1 / 22.}) for (int prepares = 1; prepares <= 5; prepares++) { double[] lag = run(60, i -> frame, i -> .05, prepares).lag; for (double l : lag) assertTrue(l < 1.3, frame + " s a frame, " + prepares + ": " + java.util.Arrays.toString(lag)); }
    }

    /**
     * A client whose window is hidden for {@code away} s: its loop goes on 15 times a second with the ticks that are due and draws nothing, then frames of 1/60 s again. The fastest air crosses {@code crossed} of its cells a second.
     * How late the solver is in the first frame, s, and how far ahead the older of the last two solutions, before which the picture stands; steps begun in the next half second; the most the air went on in a frame of it, in frames.
     */
    private static double[] hidden(double away, double crossed) {
        Matter.Hidden hidden = new Matter.Hidden(); double end = 0, now = 0, older = 0; long wall = 1_000_000_000L; int ticks = 0; hidden.drawn();
        for (int loop = 1; loop <= away * 15; loop++) {
            wall += 1_000_000_000L / 15; for (; ticks < loop * 20 / 15; ticks++) {
                now = (ticks + 1) / 20.; if (!hidden.tick(wall + ticks)) continue;
                for (int k = 0; k < 6 && Pairs.begins(now, end, Matter.AWAY); k++) { older = end; end += Matter.longer(Math.min(now + Matter.AWAY + .05 - end, .4), crossed); }
            }
        }
        double late = Math.max(now - end, 0); int steps = 0; double from = now, most = 0;
        for (int i = 1; i <= 30; i++) { double t = from + i / 60., was = end; hidden.drawn(); if (Pairs.begins(t, end, .05)) { end += .1; steps++; } most = Math.max(most, (end - was) * 60 / 6); }
        return new double[]{late, steps, most, older - from};
    }

    /** Smoke of a hidden game is as old as the clock when it is looked at again, however long that was: nothing is made up for in sight. It was, ten steps a frame, and the game stuttered for seconds while the smoke ran. */
    @Test
    void aHiddenGameKeepsPace() {
        for (double crossed : new double[]{0, 5, 15}) for (double away : new double[]{5, 30, 60, 180, 3600}) {
            double[] h = hidden(away, crossed); String is = away + " s hidden, " + crossed + " cells a second: " + java.util.Arrays.toString(h);
            assertTrue(h[0] < .11, is); assertTrue(h[1] <= 8, is); assertTrue(h[2] <= 1 + 1e-9, is); assertTrue(h[3] < .16, is);
        }
    }

    /**
     * The same where a step takes {@code spell} s of the clock, the card's or the thread's: five times a second as many begin as are done in {@link Load#FULL}, and none while the last is under way. The most the solver was behind once it goes, and the mean step, s.
     */
    private static double[] weak(double away, double spell, double crossed) {
        double end = 0, done = 0, most = 0; int steps = 0;
        for (double now = .2, last = 0; now < away; last = now, now += .2) {
            if (now < done) continue; double behind = now - end - .2;
            for (int k = 0; k < 6 && done < now + .08 && Pairs.begins(now, end, Matter.AWAY); k++) { double owed = now + Matter.AWAY + .05 - end; end += behind > .2 ? Math.max(owed, .1) : Matter.longer(Math.min(owed, .4), crossed); done = Math.max(now, done) + spell; steps++; }
            if (now > 2) most = Math.max(most, now - end);
        }
        return new double[]{most, end / steps};
    }

    /** On a laptop whose steps took a third of a second each and brought a tenth, 37 s behind another window were 11 s of smoke: what should have gone still stood. */
    @Test
    void aHiddenGameKeepsPaceOnAWeakCard() {
        for (double spell : new double[]{.01, .15, .35, .8}) for (double crossed : new double[]{5, 15, 30}) for (double away : new double[]{5, 37, 145}) {
            double[] w = weak(away, spell, crossed); String is = away + " s hidden, " + spell + " s a step, " + crossed + " cells a second: " + java.util.Arrays.toString(w);
            assertTrue(w[0] <= .21 + spell, is); assertTrue(spell > .1 || w[1] <= .4, is);
        }
    }

    /** A step in sight that takes longer than it brings is as long as it takes: from any delay the solver is at the clock after one, and stays there; at half a second a step and more it is late by what that is over .4 s. */
    @Test
    void aStepAsLongAsItTakesKeepsTheClock() {
        for (double spell : new double[]{.1, .2, .5, 1.2}) { double now = 40, end = 37.5; for (int k = 0; k < 20; k++) { end += Matter.covers(now, end, spell); now += spell; assertTrue(now - end < Math.max(spell - .4, 0) + .05 && end - now < .05, spell + " s a step: " + (now - end) + " s behind after " + k); } }
    }

    /** Long steps in sight are for a while after a time nobody saw: a burst ends that for good, and so does a clock set back in another world. */
    @Test
    void longStepsInSightAreForAWhile() {
        Matter.After a = new Matter.After(); assertFalse(a.now(5)); a.unseen(600); assertTrue(a.now(600)); assertTrue(a.now(609)); assertFalse(a.now(610)); assertFalse(a.now(605), "over is over");
        a.unseen(600); a.met(601, true, 600.9); assertFalse(a.now(601)); assertTrue(a.young(609)); assertFalse(a.young(611));
        // a burst of the hidden time does not end it, whenever it is met; one after it does, though no frame met anything between, for the smoke was gone
        a.clear(); assertFalse(a.young(601)); a.met(600, false, Double.NaN); a.met(601, true, 600.2); assertTrue(a.now(601)); assertFalse(a.young(601)); a.met(601.1, true, 601.05); assertFalse(a.now(601.1)); a.met(602, true, 595); assertTrue(a.young(610), "an older one told later makes it no older");
        a.clear(); a.unseen(700); assertTrue(a.now(701)); assertFalse(a.now(0), "another world"); assertFalse(a.now(701));
    }

    /** A card too slow for all strides of a gap takes fewer and longer ones: the crossing ends within a second or with the step that second ends in, or with as many as 6 s each need where that takes longer, where the clock is. */
    @Test
    void aGapIsCrossedInASecondOnAnyCard() {
        for (double each : new double[]{.004, .04, .15, .4, .9}) for (double gap : new double[]{1.5, 5, 37, 145}) {
            double[] s = Matter.strides(gap); double from = gap, now = gap, end = 0; int done = 0; String is = gap + " s, " + each + " s a step";
            while (done < s.length) { double owed = now + .05 - end; s = Matter.fewer(s, done, now - from, owed, 6); end += s[done] * Matter.stretch(s, done, owed); done++; now += each; }
            assertEquals(now - each + .05, end, 1e-6, is); assertTrue(now - from <= Math.max(Matter.CROSSES_IN + 2 * each, (Math.ceil(gap / 6) + Matter.ENDS + 2) * each), is + ": " + (now - from)); if (each < .03) assertEquals(Matter.strides(gap).length, done, is);
        }
    }

    /** The ticks that a long frame owes come at once before the next: the matter is not moved on in them, or the frame would be longer still. */
    @Test
    void owedTicksAreNoHiddenGame() {
        Matter.Hidden h = new Matter.Hidden(); long t = 1_000_000_000L;
        for (int frame = 0; frame < 20; frame++) { h.drawn(); t += frame % 5 == 4 ? 3_000_000_000L : 400_000_000L; for (int i = 0; i < 10; i++) assertFalse(h.tick(t += 1_000_000)); }
    }

    /** A gap that no tick was run in, as of a client that stood still, takes as many steps however long it was; they come to its end, the last ones short. */
    @Test
    void aGapTakesAsManyStepsHoweverLong() {
        int n = Matter.strides(10).length; assertTrue(n <= 30);
        for (double gap : new double[]{1.5, 5, 30, 60, 180, 3600}) {
            assertTrue(Matter.gap(gap, false)); assertFalse(Matter.gap(gap, true), "what a crossing took is not crossed again"); double[] s = Matter.strides(gap); assertTrue(gap < 10 ? s.length < n : s.length == n); assertEquals(gap, java.util.Arrays.stream(s).sum(), 1e-9); assertTrue(s[s.length - 1] < .01 * gap, gap + " s ends with a step of " + s[s.length - 1]);
        }
        assertFalse(Matter.gap(1, false), "a frame a second takes ordinary steps");
    }

    /** Where the card's time parts the strides into frames, those left are as much longer as the clock went on meanwhile: the last ends where the clock is. */
    @Test
    void stridesInManyFramesEndAtTheClock() {
        for (double frame : new double[]{.02, .09, .35}) for (int each : new int[]{1, 4, 30}) {
            double[] s = Matter.strides(12); double now = 12, end = 0; int done = 0;
            while (done < s.length) { double by = Matter.stretch(s, done, now - end); for (int k = 0; k < each && done < s.length; k++) end += s[done++] * by; if (done == s.length) assertEquals(now, end, 1e-9); now += frame; }
        }
    }

    /** A long step is as long as the time owed, as long as air crosses no more than two cells in it, and never shorter than an ordinary one. */
    @Test
    void aLongStepCrossesTwoCells() {
        assertEquals(.1, Matter.longer(.02, 1), 1e-6); assertEquals(.3, Matter.longer(.3, 1), 1e-9); assertEquals(.4, Matter.longer(3, 1), 1e-9); assertEquals(.2, Matter.longer(3, 10), 1e-9); assertEquals(.1, Matter.longer(3, 100), 1e-6); assertEquals(.4, Matter.longer(3, 0), 1e-9);
    }

    /** Frames of a slow card that each hold a step and last longer than it brings keep the clock in fast air as well, four cells crossed at most; no step is much longer than its frame. By the ordinary length alone the smoke went at .1 s a frame. */
    @Test
    void aStrainedCardKeepsTheClock() {
        for (double pace : new double[]{.11, .15, .2}) for (double swift : new double[]{5, 12, 17}) {
            double now = 3, end = 1; for (; now < 23; now += pace) { double owed = now + .05 - end, step = Math.max(Matter.longer(owed, swift), Matter.strained(owed, pace, 150, swift)); end += step; assertTrue(step <= Math.max(4 / swift, .1) + 1e-6, "cells crossed at " + swift); }
            assertTrue(now - end < 2.1, pace + " s a frame, " + swift + " cells a second: " + (now - end) + " s behind");
        }
        assertEquals(0, Matter.strained(2, .05, 150, 5), "a card that keeps up has ordinary steps"); assertEquals(0, Matter.strained(2, .3, 10, 5), "and so has a slow game on a quick one"); assertEquals(.115 * 1.5, Matter.strained(2, .15, 150, 5), 1e-9);
    }
}
