package ua.zentix.matter;

import net.minecraft.world.phys.Vec3;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.io.File;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static ua.zentix.matter.LabScenes.f;

/**
 * The age of the smoke on a slow card, in a strong wind that keeps ordinary steps short: a fire and a burst's cloud with the window hidden for {@code gaps=5,37,145} s, or with {@code still=1} the whole client standing, then frames for {@code seconds=8}; a gap of 0 is play without one, {@code bursts=1}: with a burst every so many s.
 * The engine is the real one, the card's and the thread's time are reckoned, so a run hardly depends on the machine: {@code card=.1} ms for a brick in a part of a step (33 ms at 350 bricks, an RTX 3050 laptop at its full clock; with few bricks as much more), {@code game=25} ms a frame for all else that is drawn,
 * {@code thread=10} microseconds for a piece of what prepares a step, {@code hitch=.9}: one frame so many s long after {@code hitches=2.5} s of play; {@code kt=15}: a burst instead of the fire, {@code from=0}: from its flash on, {@code keep=file}: the state at the end, the card's readings waited for. Fails where a step in sight is longer than {@code step=} s (all that a frame begins), where the smoke's own clock is over {@code most=1} s behind the world's a second after the gap or later, a frame is longer than {@code longest=250} ms, or over {@code lost=.05} of the matter is lost or made (a gap of 145 s is crossed with .045 on a quick card too).
 * {@code weighs=1}: the card is given each work of a step by itself and weighs its frames as in the game, so cells, steps and rays give way ({@link MatterCost}), of {@code picture=} ms of the picture its rays; then a line {@code LAG}: seconds of smoke a second of play; fails under {@code rate=} of them in the second half. {@code dist=400}: a burst of {@code kt=} so far off, m.
 * Needs {@code LAB_OPTS="-Dmatter.exact=false -Dlab.hidden=true"}; {@code log=1}: each frame, {@code balance=1}: what each pass makes and loses.
 */
final class LabSlow {
    private LabSlow() {}

    /** A card that does its work in order. The render thread's clock goes on with each look at it, which is once for a piece of its work. */
    private static final class Card implements Load.Card {
        /** What the light of a solution takes beside the works of a step. */
        private static final double LIGHT = Costs.guess(Costs.LIGHT); private static final double STEP; static { double sum = 0; for (int k = 0; k < Costs.LIGHT; k++) sum += Costs.guess(k); STEP = sum; }
        /** Each work of a step is given by itself, as the frames share them out; else a part of a step whole when it is done. */
        boolean works;
        private final MatterEngine engine; private final double ms; private final long thread; private long now = 1, done; private int steps; private double given;
        Card(MatterEngine engine, double ms, long thread) { this.engine = engine; this.ms = ms; this.thread = thread; steps = engine.steps; }
        long look() { return now += thread; }
        void give(double ms) { done = Math.max(done, now) + (long) (ms * 1e6); }
        /** What the engine has sent since. */
        void sent() { if (works) return; if (engine.steps == steps) return; double it = (engine.steps - steps) * engine.bricksInUse() * ms; give(it); given += it; steps = engine.steps; }
        void work(int kind) { if (kind < Costs.LIGHT) part(Costs.guess(kind)); }
        void light() { if (works) part(LIGHT); }
        private void part(double share) { double it = share / STEP * engine.bricksInUse() * ms; give(it); given += it; }
        @Override public long mark() { sent(); return Math.max(done, now); }
        @Override public boolean done(long mark, long ns) { if (mark <= now) return true; now += Math.min(ns, mark - now); return mark <= now; }
        @Override public void drop(long mark) {}
    }

    static void run(File out, Map<String, String> set) throws Exception {
        boolean good = true; LabPlay play = null; float wind = f(set, "wind", 14), bursts = f(set, "bursts", 0); double seconds = f(set, "seconds", 8);
        if (set.containsKey("kt")) { play = LabMushroom.play(set, null, out); play.eye = new Vec3(0, play.eye.y, -f(set, "dist", 400)); play.begin(0, 0, 0); if (!one(play, 0, seconds, set)) System.exit(1); return; }
        for (String gap : set.getOrDefault("gaps", "5,37,145").split(",")) {
            if (play != null) play.matter.reset(); MatterLab lab = new MatterLab(LabScenes.world("strike"), (int) f(set, "slots", 64), out);
            play = play == null ? new LabPlay(lab, new Vec3(0, 6, -90)) : new LabPlay(lab, play.eye, play.matter, play.air); play.air.windX = wind; play.air.windZ = wind / 4; play.air.now = 0; Matter m = play.matter; double away = Double.parseDouble(gap);
            for (int k = 0; k < f(set, "hearths", 1); k++) m.add(LabExamples.oil(1e4, 7 + k), new Vec3(20 * k - 20, 0, 12 * (k % 2)), 0, 0, 7 + k).steady();
            for (int k = 0; k == 0 || bursts > 0 && k * bursts < 4 + away + seconds; k++) {
                double at = k * bursts; int i = k;
                play.at(at, () -> m.add(MatterSource.of(Emitter.steady(new Amounts(900, 900, 200, 0, 0, 15000, 0, 0, 0, 0, 0), 0, .4, Shape.ball(0, 5, 0, 5), Dust.EARTH, .4, 3)), new Vec3(-10 + 14 * (i % 3), 0, 40), 0, at, 3 + i).sudden());
            }
            play.begin(0, 0, 0); good &= one(play, away, seconds, set);
        }
        if (!good) System.exit(1);
    }

    private static boolean one(LabPlay play, double away, double seconds, Map<String, String> set) throws Exception {
        MatterEngine e = play.lab.engine; e.wait = set.containsKey("keep"); Matter m = play.matter; Card card = new Card(e, f(set, "card", .1f), (long) (1000 * f(set, "thread", 10))); double game = f(set, "game", 25), hitch = f(set, "hitch", 0), hitches = f(set, "hitches", 2.5f), step = 0; boolean hitched = false; boolean still = f(set, "still", 0) > 0, log = f(set, "log", 0) > 0;
        // the time before is no part of it: a quick card
        m.load = new Load(card, () -> card.now); m.wall = e.wall = () -> card.now; boolean weighs = card.works = f(set, "weighs", 0) > 0; if (weighs) e.costs.reckons = kind -> {}; play.hide(f(set, "from", 4), 0); m.load.free = false; if (weighs) e.costs.reckons = card::work; double picture_ = f(set, "picture", (float) game / 3); if (f(set, "gap", away > 0 ? 1 : 0) <= 0) m.play(); card.steps = e.steps; m.wall = e.wall = card::look;
        // the smoke's own clock is the engine's time: what is let go is missing there
        double from = play.air.now, had = from - m.start, first = Double.NaN, second = 0, last = 0, most = 0, longest = 0, stood = 0, picture = Double.NaN, since = 0, half = 0; int frames = 0; long zero = card.now; int steps = e.steps; Matter.Hidden hidden = new Matter.Hidden(); hidden.drawn();
        for (long k = 1; k <= Math.round(away * 20); k++) {
            card.now = Math.max(card.now, zero + k * 50_000_000); play.tick(); if (still || !hidden.tick(card.now)) continue;
            play.air.now = from + k / 20.; m.advance(null, play.eye, 0, false); card.sent(); if (log) System.out.printf(Locale.ROOT, "hidden %.2f: %.2f s behind, a step of %.2f, %d bricks %s%n", k / 20., play.air.now - from - (e.end() - had), e.end() - e.time(), e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()));
        }
        int unseen = e.steps - steps; double back = from + Math.max(away, (card.now - zero) / 1e9), t = back;
        Balance balance = set.containsKey("balance") ? new Balance(e) : null;
        while (t < back + seconds) {
            long began = card.now; card.given = 0; double was = e.end(); play.to(t); card.sent(); step = Math.max(step, e.end() - was); MatterCost cost = m.pass.cost(); if (!weighs) cost.last = cost.alone = card.given + game / 3; if (m.due()) { play.lab.shine(List.of()); card.light(); } m.show(); double drawn = game - picture_ + picture_ * cost.rays(); if (weighs) cost.last = cost.alone = card.given + picture_ * cost.rays();
            double late = t - from - (e.end() - had), at = e.picture.at(); if (Double.isNaN(first)) first = late; if (t <= back + 1) second = late; else most = Math.max(most, late); last = late;
            if (Double.isNaN(picture) || at > picture + 1e-4) { picture = at; since = t; } stood = Math.max(stood, t - since);
            // the rest of the frame; one frame at most waits at the card behind it
            long before = card.done; card.give(weighs ? drawn : game); card.now = Math.max(Math.max(card.now + 6_000_000, before), began + 16_666_667); if (hitch > 0 && !hitched && t - back > hitches) { hitched = true; card.now += (long) (hitch * 1e9); } double took = (card.now - began) / 1e9; if (hitch == 0 || took < hitch) longest = Math.max(longest, took * 1000);
            if (weighs) cost.counts(true, cost.last, card.given, Math.min(took * 1000, 100)); if (t <= back + seconds / 2) half = late; frames++;
            if (log) { double[] a = e.totals; System.out.printf(Locale.ROOT, "    soot in the air %.4g, settled %.4g, dispersed %.4g; given %.4g, missing %.3f %%; speed %.0f, broken %d%s%n", a[0], e.settled[0], e.dispersed(0), e.givenThen, 100 * e.missing(0), e.topSpeed, e.broken, e.fault == null ? "" : "; " + e.fault); e.fault = null; }
            if (balance != null) balance.print(String.format(Locale.ROOT, "%.2f", t - back), 6);
            if (log) System.out.printf(Locale.ROOT, "%.2f: %.2f s behind, picture %.2f, frame %.0f ms, steps %.0f ms, a step of %.2f, %d bricks %s%n", t - back, late, t - from - (at - had), took * 1000, card.given, e.end() > was ? e.end() - was : 0, e.bricksInUse(), java.util.Arrays.toString(e.bricksByLevel()) + (weighs ? String.format(Locale.ROOT, " cells x%.2f tight %.2f rays %.2f %s missing %.3f%%", cost.coarser, e.tight(), cost.rays(), cost.rare() ? "rare" : "all", 100 * e.missing(1)) : ""));
            t += took;
        }
        if (set.containsKey("keep")) LabState.save(e, "mushroom@0:0:0", new File(set.get("keep")));
        m.load.close(); m.load = new Load(Load.FENCES, System::nanoTime); m.wall = e.wall = System::nanoTime;
        double lost = Math.max(Math.abs(e.missing(0)), Math.abs(e.missing(1))); boolean good = Math.max(second, most) <= f(set, "most", 1) && longest <= f(set, "longest", 250) && step <= f(set, "step", 1e9f) && lost <= f(set, "lost", .05f) && e.broken == 0 && e.runaway.times == 0 && (!weighs || 1 - (last - half) / (seconds / 2) >= f(set, "rate", 0));
        System.out.printf(Locale.ROOT, "%s: %.0f s %s in %d parts of steps: the smoke is %.2f s behind in the first frame, %.2f a second later, then %.2f at most, %.2f after %.0f s; longest frame %.0f ms, longest advance in a frame %.2f s, the picture stood for %.2f s at most; %d bricks, %.2f %% of the matter not in the account%n", good ? "slow" : "FAILED slow", away, still ? "still" : "hidden", unseen, first, second, most, last, seconds, longest, step, stood, e.bricksInUse(), 100 * lost);
        if (weighs) System.out.printf(Locale.ROOT, "LAG card %.2f ms a brick: %.1f frames a second, %.3f s of smoke a second of play in all, %.3f in the second half, cells x%.2f tight %.2f %s, missing %.3f/%.3f %%%n", f(set, "card", .1f), frames / (t - back), 1 - last / (t - back), 1 - (last - half) / (seconds / 2), m.pass.cost().coarser, e.tight(), m.pass.cost().rare() ? "rare" : "all", 100 * e.missing(0), 100 * e.missing(1));
        if (weighs) System.out.printf(Locale.ROOT, "mean height %.1f m, top %.0f m; %s%n", e.height, e.top, LabOutline.of(e, 0, 0, 0));
        return good;
    }
}
