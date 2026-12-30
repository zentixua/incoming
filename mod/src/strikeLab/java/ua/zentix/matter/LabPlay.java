package ua.zentix.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * The game's {@link Matter} over the lab's land. It is moved as the sandbox moves the game where every step is waited for, a frame a tick, so what an event does here is what it does there: steps, seeds, cells, light.
 * The lab gives only what is the world's: the land, the eye, the wind, a clock that begins at 0.
 */
final class LabPlay {
    /** Where between two ticks the frame of a tick stands. */
    static final double PART = .5;

    /** The game's air: a clock that is set by hand, one wind. */
    static final class Air implements Surroundings {
        double now; float windX, windZ; MatterSettings settings = MatterSettings.MEDIUM;
        /** How high the lowest air is mixed so many s ago. */
        DoubleUnaryOperator stirred = ago -> 0;

        /** The low air of the world's wind, as the game's {@code OurSurroundings}. */
        void wind(ua.zentix.base.api.Wind world) { var low = world.low(); windX = (float) (low.x() * low.speed()); windZ = (float) (low.z() * low.speed()); }

        @Override public double now(float partial) { return now; }
        @Override public Wind wind(ClientLevel level, double ago) { return new Wind(windX, windZ, stirred.applyAsDouble(ago)); }
        @Override public MatterSettings settings() { return settings; }
        @Override public Sky sky(Matter.Frame frame) { throw new UnsupportedOperationException("the lab draws by itself"); }
    }

    private record Tick(long at, Runnable does) {}

    final MatterLab lab; final Air air; final Matter matter; Vec3 eye;
    /** Every tick, before what happens in it. */
    Runnable ticks = () -> {};
    /** The clock's zero, engine time. */
    private double zero;
    private long tick; private final List<Tick> to = new ArrayList<>(); private double shown = Double.NaN; private int drawn; private float @Nullable [] was;

    /** The last frame showed another solution. */
    boolean came;

    LabPlay(MatterLab lab, Vec3 eye) { this(lab, eye, null, new Air()); }

    /** Another play of the one {@link Matter} there may be, after its {@link Matter#reset}; null: the first. */
    LabPlay(MatterLab lab, Vec3 eye, @Nullable Matter of, Air air) {
        if (!Boolean.getBoolean("matter.exact") && !Boolean.getBoolean("lab.hidden")) throw new IllegalStateException("-Dmatter.exact=true is missing (run.sh gives it): without it a step is shared out by the clock on the wall");
        this.lab = lab; this.eye = eye; this.air = air; air.settings = new MatterSettings(lab.engine.grid.slots, air.settings.few(), air.settings.angle(), air.settings.budget()); matter = of == null ? new Matter(air) : of;
    }

    /** What happens at {@code s} of the clock, in the tick that has reached it; at the beginning at once. */
    void at(double s, Runnable does) { to.add(new Tick((long) Math.ceil(s * 20 - 1e-4), does)); }

    /** Begins, the engine's zero at the world's {@code x}, {@code z}; a loaded state goes on, the clock's 0 at {@code zero} of its time. What is told by then ({@link #at}) has happened. */
    void begin(int x, int z, double zero) {
        this.zero = zero; long now = Math.round((lab.engine.time() - zero) * 20); happens(); while (tick < now) tick(); air.now = lab.engine.time() - zero; matter.take(lab.engine, lab.world, x, z);
    }

    /** Begins at a clock of {@code late} s with clean air: a joiner, who is told now of what happened before. */
    void join(double late) { tick = Math.round(late * 20); air.now = late; happens(); matter.take(lab.engine, lab.world, 0, 0); }

    void tick() { tick++; ticks.run(); happens(); }
    private void happens() { for (Tick t : List.copyOf(to)) if (t.at <= tick) { to.remove(t); air.now = t.at / 20.; t.does.run(); } }

    /** The clock, s. */
    double time() { return lab.engine.time() - zero; }

    /** To the frame at {@code t} s of the clock; what it takes of steps is done after it. */
    void to(double t) { while ((tick + 1) / 20. <= t + 1e-9) tick(); air.now = t; matter.advance(null, eye, 0, true); }

    /** The client ticks until {@code t} s of the clock and draws nothing, as with a hidden window; then a frame each 1/60 s for {@code seconds}. How late the solver was in the first, s, and the steps begun in all of those. */
    double[] hide(double t, double seconds) {
        Matter.Hidden hidden = new Matter.Hidden(); long wall = 1; hidden.drawn(); matter.load.free = !Boolean.getBoolean("lab.held");      // the CPU renderer's time says nothing of a card's
        while ((tick + 1) / 20. <= t + 1e-9) { tick(); wall += 50_000_000; if (hidden.tick(wall)) { air.now = tick / 20.; matter.advance(null, eye, 0, false); } }
        air.now = t; double late = air.now - matter.start - lab.engine.end(); double end = lab.engine.end(); int begun = 0;
        for (int i = 1; i <= seconds * 60; i++) { to(t + i / 60.); if (matter.due()) lab.shine(List.of()); matter.show(); if (lab.engine.end() > end) { begun++; end = lab.engine.end(); } }
        return new double[]{late, begun};
    }

    /**
     * The clock leaps to {@code t} s, then a frame each {@code frame} s, kept in {@code shots}, until the picture has come to it. The most parts of steps begun in one frame, the frames that took, and those before the last in which the picture went on;
     * {@code held}: a frame ends by the time it takes here.
     */
    int[] leap(double t, double frame, boolean held, float[] camera, List<BufferedImage> shots) {
        matter.load.free = !held; int most = 0, n = 0, moved = 0; boolean there = false;
        for (double by = t; !there && n < 100; by += frame, n++) { int was = lab.engine.steps; shots.add(frame(by, camera, 1)); most = Math.max(most, lab.engine.steps - was); there = matter.start + lab.engine.picture.to() > by - .3; if (came && !there) moved++; }
        return new int[]{most, n, moved};
    }

    /** Length of a frame, s, where the clock goes by frames and not one in the middle of each tick ({@link #step}); 0: that. */
    double every;
    private long framed;

    /** Frames until one has taken a step; its length, s, 0 when all has thinned away and nothing is to come. */
    float step() {
        double was = lab.engine.time(); long most = tick + 20;
        while (lab.engine.time() == was) {
            if (every > 0) { if (matter.events().isEmpty() && to.isEmpty() && tick > most) { System.out.printf("nothing is left in the air at %.2f s%n", air.now); return 0; } if (!to.isEmpty()) most = tick + 20; else if (tick > most + 100) throw new IllegalStateException("no step at " + air.now); to(++framed * every); if (!Boolean.getBoolean("matter.exact")) { org.lwjgl.opengl.GL11C.glFinish(); if (matter.due()) lab.shine(List.of()); matter.show(); } continue; }
            if (matter.events().isEmpty() && to.isEmpty() && tick > most) { System.out.printf("nothing is left in the air at %.2f s%n", air.now); return 0; }
            if (!to.isEmpty()) most = tick + 20; else if (tick > most) throw new IllegalStateException("no step at " + air.now);
            double at = (tick + PART) / 20; if (at > air.now + 1e-9) to(at); else to(at + .05); }
        return (float) (lab.engine.time() - was);
    }

    /** The part of a tick this frame stands at. */
    double part() { return air.now * 20 - tick; }

    /** A frame of the game at {@code t} s of the clock by a camera (eye, target, field of view, engine places), on those before it; the moment lies between two solutions as in {@link MatterDraw}. */
    BufferedImage frame(double t, float[] camera, float exposure) {
        to(t); MatterEngine e = lab.engine; lab.relight = came = false; if (e.bricksInUse() == 0) return lab.frame(camera, camera, drawn++, 0, true);
        came = matter.due(); if (came) lit(exposure); if (came) lab.shine(lab.lamps); lab.relight = false;
        matter.show(); double now = matter.shownAt(); float moved = Double.isNaN(shown) ? 0 : (float) Math.clamp(now - shown, 0, 1); shown = now;
        BufferedImage i = lab.frame(camera, was, drawn++, moved, true); was = camera; return i;
    }

    /** A step that no frame shows, but the picture knows of it. */
    void unseen() { step(); if (matter.due()) lab.shine(matter.lights(1)); matter.show(); }

    /** The lights among the matter for a still picture. */
    void lit(float exposure) { lab.relight = true; lab.lamps = matter.lights(exposure); }
}
