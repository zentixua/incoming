package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL20C;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.slf4j.Logger;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Cause;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;
import java.util.function.Predicate;

/**
 * Smoke, dust and haze carried by a solved flow of air: give it sources ({@link #add}), call {@link #tick} every client tick and {@link #draw} in every
 * view after the world. It has its own place in the world, its clock and the events that feed it. One a client: it reads the blocks of the
 * client's level through one shared reader, so a second one is refused. Render thread.
 */
public final class Matter {
    static final Logger LOG = LogUtils.getLogger();

    final Surroundings around;
    final MatterDraw pass = new MatterDraw(this);

    /** The client's level; null too where there is no client: the lab runs this class without the game. */
    private static @Nullable ClientLevel level() { Minecraft client = Minecraft.getInstance(); return client == null ? null : client.level; }

    /** The client's one. */
    private static @Nullable Matter only;

    /** @throws IllegalStateException there is one already: its events, clock and reading of the blocks are the client's, share it */
    public Matter(Surroundings around) {
        if (only != null) throw new IllegalStateException("a client has one Matter, and that of " + only.around.getClass().getName() + " is there already: add events to it instead of making another for " + around.getClass().getName());
        only = this; this.around = around; ClientGas.land(around);
    }

    /** Seconds of one step of the flow while an event is early; afterwards the air is slow enough for two of them at once. */
    static final float STEP = .05f;
    /** Seconds in which a cloud gets its shape: in double steps from the start it ends 18 % lower, from 2 s on within 1 % (lab, 15 s), and a blast's
     * smoke in a house moves as evenly between frames in them as in short ones ({@code jumps.py}: .080 and .085 of the mean). Gas that is fast for longer, a jet's or a great burst's where most of its cells need it, keeps them longer ({@link MatterEngine#violent}), and a brick with air under a roof for as long as its air is so fast ({@link MatterEngine#rushes}). */
    static final double EARLY = 2, GREAT = 4;

    /** Whether something of this age, s, needs the short steps; {@code fast}: whether its gas still crosses many cells in a step, {@code wave}: when its front has passed the eye. */
    static boolean early(double age, boolean fast, double wave) { return age > -2 * STEP && age < Math.max(fast ? GREAT : EARLY, wave); }
    /** Cells so wide, m, that in a double step young gas crosses no more of them than near gas crosses of its own in a short one: what the eye asks for no finer needs no short steps (est. by the lab: a raid from 2.8 km and a burst from 6 km are the same clouds). 0: short ones at any distance. */
    private static final double CALM = Double.parseDouble(System.getProperty("matter.calm", "8"));

    /**
     * Whether an event is so far off, by the cells it is given there and whatever glass it is seen through, that it needs no short steps, young as it is. {@code cells}: how wide the cells are, m, at a share of the way from the eye to it; {@code away}: that way, m; {@code wave}: its front, if one runs. A front comes to the eye itself, where its dust lies in fine cells:
     * from the last quarter of its way on it has the short steps again.
     */
    static boolean calm(DoubleUnaryOperator cells, double away, @Nullable Front wave, double age) {
        if (CALM <= 0 || cells.applyAsDouble(1) < CALM) return false;
        return wave == null || wave.outer() < .75 * away || age < wave.arrivalAt(.75 * away) && cells.applyAsDouble(.25) >= CALM;
    }
    /** In a far building too, whose room may keep smaller cells ({@link Rooms}): its air goes up to twice as fast, but no soot is made (.1 %) and as much comes out as in short steps, within a tenth (lab, {@code walls eye=2800}, houses of 5 to 20 m). */
    private boolean calm(Event s, double age, Vec3 eye) {
        return calm(part -> { Vec3 at = eye.lerp(s.at, part); return engine.cell((float) (at.x - originX), (float) at.y, (float) (at.z - originZ)); }, Math.hypot(s.at.x - eye.x, s.at.z - eye.z), s.source.wave(), age);
    }

    /**
     * Seconds of one step while a sudden event inside a building throws its matter. In a room of 9 m a whole step takes more out of a cell than it
     * holds, and the solver makes up the difference: 12 % too much soot for a small burst, 26 % for a large one; in halves all stay within 0.6 % (lab,
     * scene cell).
     */
    static float indoors(double age) { return age > -STEP && age < BIRTH ? STEP / 2 : STEP; }
    /** Age by which a sudden throw has slowed down, s. */
    private static final double BIRTH = .3;
    /** Steps a frame may take. */
    private static final int MOST = 3;
    /** A cloud older than this is not brought back for a joiner, s. */
    private static final double PAST = 600;
    /** What an event this late or less has missed, s, comes out at once. Matter much older has another place by now. */
    private static final double LATE = 2;
    /** The engine was given a new beginning, and no step since. */
    private boolean unbegun;
    /** The past of the events a joiner got is still being run through. */
    private boolean past;
    boolean past() { return past; }
    /** It is shown as it goes ({@link #opens}). */
    private boolean open;
    /** Share of the matter shown: 0 while the past runs, then all of it, or up over a second ({@link #atOnce}). */
    float shown;
    private double lastNow;
    /** Seconds since the frame before. */
    private double frame;
    /** A clock of frames is off by parts of a millisecond, another part each run, and a burst that began so much later is another cloud within a second. Where every step is waited for the ages are whole: the game then makes the same matter in every run, and the lab the game's. */
    private static double even(double age) { return EXACT ? Math.rint(age * 200) / 200 : age; }
    /** Checks: every step is taken and waited for, however slow the frame. */
    private static final boolean EXACT = Boolean.getBoolean("matter.exact");

    /**
     * A source at a place. What it is beyond that is said right after {@link Matter#add}, before the next frame.
     */
    public final class Event {
        /**
         * How long before it begins a piece has to be known, s: the flow is solved up to a step before its time ({@code Pairs.lead}), a step takes a tenth, and a user's clock may stand a tick behind. Told of as it
         * began, a piece was not there yet for the step over the seam: a fire gave nothing for a tenth of a second, then twice as much, once a piece.
         */
        static final double AHEAD = .25;
        private final MatterSource source; private final Vec3 at; private final double ground; private double born; private final long seed; private final @Nullable ClientLevel level = level();
        /** Age now, s, where the event has a clock of its own; NaN when it has forgotten it. */
        private @Nullable DoubleSupplier clock;
        /** What its clock said last, s, and the air's then; NaN: not asked yet. */
        private double told = Double.NaN, toldAt;
        private @Nullable DoubleUnaryOperator burning;
        private @Nullable DoubleFunction<Front> left;
        private Glow[] glow = {};
        private final List<Round> round = new ArrayList<>(2); private @Nullable DoubleFunction<float[]> thin, skin, hot;
        private boolean sudden, steady, wide, vast, aside, fades, kept, live;
        private @Nullable Cause cause;
        /** Age up to which its matter was given, s; NaN before the first step. */
        private double given = Double.NaN;
        /** Age up to which it gave before its place was full and it waited, s; NaN: it never was. */
        private double filled = Double.NaN;
        /** Where its cloud was at the last step, by the world: middle and radius; null: it has none. */
        private double @org.jetbrains.annotations.Nullable [] place;
        /** Seconds until it begins, as {@link Matter#expect(List, double)} said last. */
        private double in;
        /** Age at which it could have begun, but a step already had enough to do; NaN: it did not wait. */
        private double due = Double.NaN;
        /** Frames of a great burst until its first matter is seen, for the log; -1: it was told. */
        private int unseen;
        /** Engine time at the end of the step that first gave its matter; NaN: none has. */
        private double shows = Double.NaN;
        /** Whether it was new when a frame met it first: who sees it burst is no joiner. Null: none has yet. */
        private @Nullable Boolean fresh;

        /**
         * A great burst that has given nothing yet goes before all others and waits for none. With its flash hundreds of fires begin; in a session's first burst the first of them took the time there is
         * to begin any, for its code ran for the first time, and the burst's own dust came after all theirs, seconds late.
         */
        boolean leads() { return vast && !steady && Double.isNaN(given); }

        private @Nullable Object wave;
        /** What its wave took of the dust that lies on the ground once. */
        private Swept.@Nullable Share took;
        private @Nullable BooleanSupplier stands;
        /** The clock at its first step, and how late that came, s, at most 1; 0 where a past ran unseen. */
        private double begun, lag;
        /** It goes on with others like it ({@link #piece}). */
        private boolean breath;
        /** Gas shut in by the walls round it, m³. */
        private double pent;
        /** Walls round it and the air's clock when they were counted, s. */
        private int walls; private double counted = Double.NaN;
        /** A place under what it has over it, found with the walls; null: it stands in the open. */
        private double @Nullable [] under;
        /** Times its room was looked for ({@link Matter#rooms}). */
        private int roomed;

        private Event(MatterSource source, Vec3 at, double ground, double born, long seed) { this.source = source; this.at = at; this.ground = ground; this.born = born; this.seed = seed; }

        /**
         * It ages by a clock of its own, s; NaN: the clock has forgotten it. It is still let go by {@link Surroundings#now}, ten minutes past its
         * source's end: a slower clock needs {@link #emitting} or {@link #left} as well.
         */
        public Event clock(DoubleSupplier age) { clock = age; return this; }

        /** Its emitters go by another clock than its age: theirs at an age, s. They still give as much a second of the air's time. */
        public Event emitting(DoubleUnaryOperator byAge) { burning = byAge; return this; }

        /** What is left at an age of its front, for who meets it when the front is over; null: nothing. */
        public Event left(DoubleFunction<@Nullable Front> byAge) { left = byAge; return this; }

        /** It gives light. */
        public Event glow(@Nullable Glow... lights) { glow = java.util.Arrays.stream(lights).filter(java.util.Objects::nonNull).toArray(Glow[]::new); return this; }

        /** It throws its matter within tenths of a second: in a room its steps are halved. */
        public Event sudden() { sudden = true; return this; }

        /** It bursts nothing, as a breath of a fire: its cloud has its shape, and its beginning asks for no short steps. */
        public Event steady() { steady = true; return this; }

        /**
         * A piece of what goes on for long and is told of piece by piece, each as the one before ends, as a fire's smoke: {@link #steady}, and it begins {@link #AHEAD} later than it is told of. By the air's clock, not one of its own.
         */
        public Event piece() { born += AHEAD; breath = true; return steady(); }

        /** Its matter is born over a stretch of land: the walls round its middle do not hold it. */
        public Event wide() { wide = true; return this; }

        /** Its cloud grows kilometres high: the engine takes its coarsest cells to it. */
        public Event vast() { vast = true; return this; }

        /**
         * The same, and it is a round body, a ball at an age, blocks from its place (radius 0: not there): no cells there finer than {@code cell} of its radius of the moment, m, or it falls
         * apart; {@code grown}: how far its fire is out at an age, 0 to 1: then its eddies take the place of its great lobes ({@link MatterEngine#great}) and it draws out the gas under it ({@link MatterEngine#draws}). Called again, one more body.
         */
        public Event vast(DoubleFunction<Shape> body, DoubleUnaryOperator cell, DoubleUnaryOperator grown) { vast = true; round.add(new Round(body, cell, grown)); return this; }
        /** Its cells give way to all other matter's: they have a share of the bricks ({@link MatterEngine#ASIDE}), and a small one as soon as others need theirs. */
        public Event aside() { aside = true; return this; }
        /** Nobody looks at its cloud for long: once old and alone in the air it has fewer bricks ({@link MatterEngine#resting}). */
        public Event fades() { fades = true; return this; }

        /** Where at an age it needs finer cells than the eye's distance asks for ({@link MatterEngine#thin}), blocks from its place. */
        public Event thin(DoubleFunction<float[]> thin) { this.thin = thin; return this; }

        /**
         * Its skin at an age while it is young ({@link MatterEngine#skin}): middle from its place and radius across, blocks, tint, how young. A picture has three, the youngest.
         */
        public Event skin(DoubleFunction<float[]> byAge) { skin = byAge; return this; }

        /** Its bodies of shining gas at an age ({@link MatterEngine#hot}): seven numbers each, the middle from its place; empty: none. A picture has four, the hottest. */
        public Event hot(DoubleFunction<float[]> byAge) { hot = byAge; return this; }

        /**
         * Its cloud is looked for: {@code stands}: whether something of its user's is seen in its place until it is shown ({@link #seen}). A past that is done fades in over that, however short it was; and where nothing stands there (any more) a past that
         * takes long is shown as it goes ({@link Matter#opens}).
         */
        public Event relieves(BooleanSupplier stands) { this.stands = stands; return this; }

        /**
         * Share of its cloud in the picture, 0 to 1: none before its first step and while a past runs unseen, all of it once nothing more may come. One that began late in air that was seen already comes up
         * for as long as it was late, so that what stood in for it has the time to go.
         */
        public double seen() { return !live ? 1 : Double.isNaN(given) || past && !open ? 0 : Math.min(shown, up(lastNow - begun, lag)); }

        /** Whether its cloud is not yet as old as it should be: it has not begun, or its past runs. */
        public boolean late() { return live && (Double.isNaN(given) || past); }

        /** Gives nothing more. What is in the air, and a front on its way, go on. */
        public void stop() { drop(e -> e == this); }

        /** Whether something may still come of it. */
        public boolean live() { return live; }

        /** What it comes of: every giver of the mods and libraries says it. */
        public Event by(Cause cause) { this.cause = cause; return this; }

        /** Null: nobody has said, as in a lab. */
        public @Nullable Cause cause() { return cause; }

        public MatterSource source() { return source; }
        public Vec3 at() { return at; }
        /** The air's clock at its beginning, s. */
        public double born() { return born; }

        /** Nothing more comes of it once the matter up to age {@code age} is given. */
        private boolean over(double age) { return !((burning == null ? age : burning.applyAsDouble(age)) <= source.end()) && !shines(age); }

        private boolean shines(double age) { for (Glow g : glow) if (age < g.end()) return true; return false; }

        /** Age up to which its matter was taken out of the world ({@link Surroundings#cleared}), at {@code now}: nothing of before is given again. 0: none was. */
        private double cleared(double now) { return Matter.cleared(age(now, now), around.cleared()); }

        /** Age at {@code t} of the air's clock, which stands at {@code now}, s. */
        private double age(double t, double now) { double own = clock == null ? Double.NaN : clock.getAsDouble(); double age = Double.isNaN(own) ? t - born : own - (now - t); return t == now ? age : even(age); }
    }

    /**
     * An event's other clock at {@code age} of it, which is {@code now}. A step is solved before its time comes, and a clock knows nothing past the present (one may
     * stand still there): from now on it goes as it went in the last second.
     */
    static double ahead(DoubleUnaryOperator clock, double age, double now) {
        if (age <= now || now <= 0) return clock.applyAsDouble(age);
        double at = clock.applyAsDouble(now), last = Math.min(now, 1); return at + (at - clock.applyAsDouble(now - last)) / last * (age - now);
    }

    /** A solid in the air ({@link Matter#add(Solid, Solid.Motion)}) until {@link #stop}, or {@link #vanish} where no blocks take its place. */
    public final class Body {
        private final Solid solid; private final Solid.Motion motion; private final double born = around.now(0); private final @Nullable ClientLevel level = level();
        private @Nullable DoubleSupplier clock;
        private Bodies.@Nullable Held held;
        private boolean live, stopping;
        /** Where it was when it was stopped, in the world. */
        private @Nullable Solid.Pose last;

        private Body(Solid solid, Solid.Motion motion) { this.solid = solid; this.motion = motion; }

        /** It moves by a clock of its own, s; NaN: the clock has forgotten it, and it goes on by the air's. */
        public Body clock(DoubleSupplier time) { clock = time; return this; }

        /**
         * It moves no more: blocks stand in its place now. Its {@link Solid.Motion} is asked a last time; the air stays shut there until the blocks
         * changed by now are read, a second at most.
         */
        public void stop() {
            if (!live || stopping) return;
            stopping = true; double now = around.now(0); last = pose(now, now); last.still();
        }

        /** It is gone and no blocks stand in its place, as a piece that breaks in the air: the next step's air goes through there. Also after {@link #stop}, which then waits no longer, and from its own {@link Solid.Motion}. */
        public void vanish() { leave(b -> b == this); }

        /** Whether it still stands in the air's way. */
        public boolean live() { return live; }
        public Solid solid() { return solid; }

        /** Its pose at {@code t} of the air's clock, which stands at {@code now}, s; {@code when} by the air's clock. */
        private Solid.Pose pose(double t, double now) {
            double own = clock == null ? Double.NaN : clock.getAsDouble(), asked = Double.isNaN(own) ? t : own - (now - t); Solid.Pose p = new Solid.Pose(); p.when = asked;
            motion.at(asked, p); double old = Math.clamp(asked - p.when, -GUESS, GUESS); p.when = asked - old; p = p.on(asked); p.when = t; return p;
        }
    }

    /** A pose older or newer than this is not moved on by its speed any farther, s. */
    private static final double GUESS = .5;

    /** A ball of light among the matter. */
    public interface Glow {
        /** Age after which it is dark, s. */
        double end();

        /** Its state at an age: middle east of the event, over its ground and south of it, radius, m (0: dark), red, green, blue ({@link Surroundings#lights}), and the share of that light its own smoke keeps in: a core that shows only from within lights no dust far away; how far it is a core that a cap has rolled round, 0 to 1, then how far that has gone out to the eye, 1 to 2. */
        void at(double age, double[] out);
    }

    /**
     * Flames in the frame, laid among the matter: what stands before them hides them, what is behind shows through as far as they let it, and the sun's
     * shadow does not darken them.
     *
     * @param light   texture: their light in display values, multiplied by their cover, and the cover
     * @param further texture, RGBA8: the same of flames behind those, with air between
     * @param at      texture, RGBA16F: metres from the eye and cover of the first, of the second
     * @param behind  texture: as {@link Frame#distance}, with nothing of them in it
     */
    public record Shine(int light, int further, int at, int behind) {}

    /** One view about to be drawn.
     *
     * @param own      the player's view, which moves the matter on; others look on
     * @param camera   projection times view
     * @param exposure the eye's adaptation, for lights among the matter; the sun and the sky come adapted
     * @param distance texture: metres to the world behind each pixel, of the nearest see-through surface in green; negative: this view has no matter
     * @param glass    texture: light and transmittance of that surface; 0: the frame has none
     * @param among    texture: clouds in the frame that are not the engine's, light in display values and transmittance; 0: none
     * @param places   where at most four of those stand, eight numbers each ({@code PLACES} in composite.csh), the rest 0
     * @param shine    flames in the frame, null: none
     * @param fog      the world's fog where it is thick (water, lava, Nether, blindness): start and end, m, 1 for an upright drum; end 0: none
     * @param edge     the same of the fog that only closes the edge of the drawn land, which has the sky's colour there; end 0: none, or not known
     */
    public record Frame(ClientLevel level, Vec3 eye, float partial, Matrix4f camera, int width, int height, boolean own, double exposure, int distance, int glass, int among, float[] places, @Nullable Shine shine, float[] fog, float[] edge) {}

    /** The matter in front of a depth, for who draws after it ({@code matter_front.glsl}): share shown, the volume, the picture, and where
     * clouds, panes or flames stand among the matter the light the picture has there, its own with theirs. */
    public record Seen(float shown, int front, int picture, int others) {}

    /** The game loads: the driver may begin with the programs, which takes one that has never met them longer than a player needs to his first burst. With the user's
     * matter switched off ({@link Surroundings#on}) too: what is kept for him is drawn by the same programs. Render thread. */
    public void load() { pass.load(); }

    /** The game's own loading is over: done once the programs are there, a minute later at most, and never with an exception. A driver that knows them is done before. Render thread. */
    public java.util.concurrent.CompletableFuture<Void> loaded() { return pass.loaded(); }

    private final List<Event> events = new ArrayList<>();
    /** What the waves of this world have taken; it outlives the engine. */
    private final Swept swept = new Swept();
    @Nullable MatterEngine engine;
    /** The setting's when the engine was made; a new one is taken when the air is clean. */
    private int bricks, room;        // as the settings ask, and as many as the card has memory for: asked before the first volume of an engine is made, and again once all of it was freed (0)
    private @Nullable WorldBlocks blocks;
    private @Nullable ClientLevel world;
    int originX, originZ;
    /** Air clock at the engine's time 0, s. */
    double start;
    /** Nothing was left to happen after the last step: the clock may start again at the next event. */
    private boolean idle = true;

    /** A source at a place, now. */
    public Event add(MatterSource source, Vec3 at) { return add(source, at, at.y, around.now(0), 0); }

    /** A source at {@code at} over ground of height {@code ground} (NaN: not known, as under what flies far off), begun when the air's clock stood at {@code born}, s; {@code seed}: of its front's unevenness. */
    public Event add(MatterSource source, Vec3 at, double ground, double born, long seed) { return add(source, at, ground, born, seed, false); }

    /** The same for a source that is seen where the user has switched the rest off too ({@link Surroundings#on}). */
    public Event keep(MatterSource source, Vec3 at, double ground, double born, long seed) { return add(source, at, ground, born, seed, true); }

    private Event add(MatterSource source, Vec3 at, double ground, double born, long seed, boolean kept) {
        Event e = new Event(source, at, ground, born, seed); e.kept = kept;
        if (off && !kept || pass.failed() || source.emitters().isEmpty() && source.wave() == null) return e;
        // frames may not be drawn for long: what is over by now is not kept for them; what has a course of its own only its user can tell
        double now = around.now(0); drop(o -> o.burning == null && o.left == null && now - o.born > o.source.end() + PAST);
        if (!pass.ready() || EXACT) MatterWarm.stop(); else MatterWarm.end();
        ClientGas.datum(e.level, ground); e.live = true; events.add(e); meets(source);
        return e;
    }

    private final List<Body> bodies = new ArrayList<>();

    /**
     * A solid that matter does not pass: it pushes the air aside where it goes and draws it in behind. Add it in the tick its blocks go: they stand until the change is
     * read, so its place is never open. Where no matter is it costs only the question where it is; of very many the {@link Bodies#MOST} that look largest count.
     */
    public Body add(Solid solid, Solid.Motion motion) {
        Body b = new Body(solid, motion); if (off || pass.failed()) return b;
        b.live = true; bodies.add(b); return b;
    }

    private void leave(Predicate<Body> which) { bodies.removeIf(b -> { if (!which.test(b)) return false; b.live = false; return true; }); }

    /** The solids at engine time {@code to}, the end of the coming step. */
    private void solids(double now, double to) {
        if (bodies.isEmpty()) { engine.solids(new ArrayList<>()); return; }
        leave(b -> b.held != null && b.held.gone); List<Bodies.Held> at = new ArrayList<>(); double t = start + to;
        for (Body b : List.copyOf(bodies)) {        // a motion that is asked may find its body gone, or make others
            // what it did before it was made nobody knows: a joiner's past runs without it; an engine behind the clock has it standing where it began, for the blocks it was are read already
            if (t < b.born && past) continue;
            Solid.Pose p = b.last == null ? b.pose(Math.max(t, b.born), now) : b.last.on(b.last.when); if (!b.live) continue; if (t < b.born) p.still();
            p.x -= originX; p.z -= originZ; p.when = to; if (!p.sound()) continue; p.tame(Bodies.far(b.solid));
            if (b.held == null) b.held = new Bodies.Held(b.solid, p); else b.held.pose = p;
            if (b.stopping && Double.isNaN(b.held.stopped)) b.held.stopped = engine.end();
            at.add(b.held);
        }
        engine.solids(at);
    }

    private void drop(Predicate<Event> which) { events.removeIf(e -> { if (!which.test(e)) return false; e.live = false; return true; }); }

    /** The events something may still come of. */
    public Collection<Event> events() { return Collections.unmodifiableList(events); }

    /**
     * For the lab: goes on in an engine that is there already, over these blocks. One that holds matter is as old as the clock: what its events gave up to now is in it, and a front comes back as for
     * a joiner; one that holds none begins with its first event.
     */
    void take(MatterEngine e, WorldBlocks over, int x, int z) {
        placed = true; engine = e; blocks = over; bricks = room = e.grid.slots; begun.made(false); originX = x; originZ = z; if (e.time() <= 0) return;
        double now = around.now(0); start = now - e.end(); idle = false; shown = 1; lastNow = now; Event first = null;
        for (Event s : events) { double age = s.age(now, now); if (first == null || s.born < first.born) first = s; if (age <= 0) continue;
            s.given = even(age); Front wave = s.source.wave(); if (wave != null && age < wave.end()) s.wave = engine.wave(wave, (float) (s.at.x - originX), (float) (s.at.z - originZ), age, s.seed); }
        if (first != null) { Surroundings.Wind w = around.wind(null, now - first.born); engine.gusts.begin(first.seed, originX, originZ, now - first.born, w.x(), w.z()); }
    }

    /** The lab said where the engine's zero is: it does not follow the eye. */
    private boolean placed;

    /** Another world, or none: nothing carries over. */
    public void reset() { drop(e -> true); leave(b -> true); shown = 1; world = null; swept.forget(); free("reset"); }

    /** Begins anew at the present age of every event, as for a joiner: the air's clock has jumped, what hung in the air has moved on unseen. */
    public void again() {
        if (engine != null && around.watched()) around.told("begins anew", events.size(), engine.bricksInUse(), "events, bricks let go");
        if (engine != null) { engine.close(); engine = null; }
        anew(); idle = true; past = false; retell();
    }

    /** Every event begins anew, and what its wave took lies there again until then. */
    private void retell() { for (Event s : events) { s.given = s.due = s.filled = Double.NaN; s.wave = null; if (s.took != null) s.took.back(); s.took = null; s.pent = 0; s.counted = Double.NaN; s.roomed = 0; } }

    /** For its wave, whose event was {@code age} s old at {@code t} of the air's clock; null: it takes nothing that lies there once. */
    private Swept.@Nullable Share takes(Event s, Front wave, double age, double t) { return wave.sweeps() ? s.took = swept.share(t - age, originX, originZ) : null; }

    /** The engine's time begins again: bodies that only waited for their blocks are gone. */
    private void anew() { over = NONE; after.clear(); slips = working = false; lagging = 0; spell = 0; load.close(); leave(b -> b.stopping); for (Body b : bodies) b.held = null; grown.clear(); rooms.clear(); }

    /** Where the wind of the last {@code age} s took what hung in the air, m. */
    private Vec3 carried(ClientLevel level, double age) {
        double x = 0, z = 0; int n = (int) Math.ceil(age / 30);
        for (int i = 0; i < n; i++) { Surroundings.Wind w = around.wind(level, (i + .5) * age / n); x += w.x() * age / n; z += w.z() * age / n; }
        return new Vec3(x, 0, z);
    }

    /** Frees all the engine holds, on the card and off it; the next event makes it anew. */
    private void free(String why) {
        boolean kept = engine != null || pass.holds(); long held = MatterGl.held();
        if (engine != null) { engine.close(); engine = null; }
        MatterGl.unstock(); room = 0; MatterWarm.stop(); anew(); blocks = null; idle = true; waited = 0; past = false; ClientGas.close(); pass.release();
        if (kept) LOG.info("[matter] {}: {} MB freed, {} bytes held", why, held >> 20, MatterGl.held());
        if (kept && around.watched()) around.told("reset", held >> 20, 0, "MB freed: " + why);
    }

    /** Seconds of clean air after which nothing of the engine is kept: the next event then makes it anew, a hitch no series of them should pay for each time. */
    private static final long CLEAN = Long.getLong("matter.clean", 180) * 1_000_000_000L;
    private final Idle clean = new Idle();

    /** How long something was held for nobody: not since the machine's start, which the clock counts from, or what is made ahead of the first event would go at once. */
    static final class Idle {
        private long since;

        /** Whether what is held goes: {@code held} and not {@code used} for {@link #CLEAN}. */
        boolean over(boolean used, boolean held, long now) { if (used || !held) since = now; return now - since > CLEAN; }
    }

    /** An event is known to come, by {@link System#nanoTime}: {@link #expect}. */
    private long expected; private boolean expects;
    /** The card had no memory for that in this world: only an event tries again. */
    private boolean barred;

    /** An event will come within seconds: the engine's memory is made for it now, a piece a tick. In the burst's own frame the driver takes 15 to 100 ms for it. Said again every tick until it comes. */
    public void expect() { expects = true; expected = System.nanoTime(); }

    /**
     * The same of events whose beginning is known: {@code coming} ({@link #plan}) begin in {@code in} s. Their first half second has its bricks when they come, and what is there then is as coarse as the bricks
     * allow; whatever is in the air meanwhile, and however many are to come. Said again every tick. What nobody knew of does the same in its own steps.
     */
    public void expect(List<Event> coming, double in) { expect(); for (Event s : coming) { s.in = in; comes.add(s); meets(s.source); } }

    /** An event that is not there yet, for {@link #expect(List, double)}: as {@link #add} would make it, or, {@code kept}, {@link #keep}. */
    public Event plan(MatterSource source, Vec3 at, double ground, long seed, boolean kept) { Event e = new Event(source, at, ground, 0, seed); e.kept = kept; return e; }

    /** Events that are expected, as told in this tick. */
    private final List<Event> comes = new ArrayList<>();
    /** Those bricks are made for, the engine they are made in, and where the eye was; {@code ready}: all are there, and no step goes that would let them go. */
    private List<Event> near = List.of(); private @Nullable MatterEngine nearIn; private Vec3 seenFrom = Vec3.ZERO; private boolean ready;

    /** What it gives within so many seconds has its bricks beforehand: the steps after have the time to make theirs. */
    private static final float AHEAD = .5f;

    /** The engine made ahead has the memory of its first steps too. */
    private boolean ample = true;

    /** One piece more of an engine for the event to come. */
    private void ahead() {
        if (!MatterWarm.over() || !MatterWarm.anew()) return;
        MatterCalls.begin(); int program = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM); GlKeep keep = new GlKeep(); keep.clear();
        try {
            if (engine != null && idle && events.isEmpty() && room == 0) { room(); if (room != engine.grid.slots) { engine.close(); engine = null; anew(); } }
            if (engine != null && ample) { look(); return; }
            if (engine != null) { ample = engine.stock() && pass.sight(); return; }
            if (room == 0 || bricks != asked()) room();
            if (MatterEngine.stock(room, 1) && pass.stock(1)) { blocks = new GameBlocks(EXACT); engine = new MatterEngine(room, blocks); idle = true; past = false; ample = false; begun.made(true); LOG.info("[matter] made ahead of an event: {} bricks", room); }
        } catch (RuntimeException | OutOfMemoryError x) { LOG.warn("[matter] nothing is made ahead", x); barred = true; free("not made ahead"); MatterGl.freeMemory(); }        // the event itself tries again, and says what is wrong
        finally { keep.restore(); GL20C.glUseProgram(program); MatterCalls.mark("ahead"); MatterCalls.end(l -> LOG.info("[matter] ahead: {}", l)); }
    }

    /** The ground of the events to come, and bricks for those that are near. While steps go on they make those themselves. */
    private void look() {
        // it has come, and its first step is not taken yet: what was made for it waits for that
        if (idle && !events.isEmpty()) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition(); List<Event> now = new ArrayList<>(); comes.sort(java.util.Comparator.comparingDouble(s -> s.in));
        // a brick costs the card at every step: where none goes it costs nothing. One that was near stays so a while longer, for what a brick takes is measured anew
        for (Event s : comes) if (idle || s.in < engine.leads() * (near.contains(s) ? 1.5 : 1)) now.add(s);
        boolean other = nearIn != engine || !now.equals(near) || engine.unsaid();
        if (idle) {
            // the cells go by the distance from the eye, and their places by the origin: those made from another one go before the blocks are asked from the new one
            boolean moved = originX != origin(eye.x) || originZ != origin(eye.z); Vec3 at = comes.isEmpty() ? eye : comes.getFirst().at;
            if (other || moved || eye.distanceTo(seenFrom) > .1 * eye.distanceTo(at) + 8) { engine.clear(); other = true; seenFrom = eye; ready = false; }
            if (moved) engine.grid.forget();
            originX = origin(eye.x); originZ = origin(eye.z);
            if (other) { engine.law.finest = pass.cost().rare() ? 1 : 0; engine.law.few = MatterMemory.few(around.settings().few(), engine.grid.slots, bricks); engine.law.angle = pass.cost().angle(); engine.eye((float) (eye.x - originX), (float) eye.y, (float) (eye.z - originZ)); }
        }
        if (!comes.isEmpty()) {
            long until = System.nanoTime() + LOOKS; if (idle) blocks.expects(comes.getFirst().ground); blocks.frame(world, originX, originZ, eye);
            for (Event s : comes) if (s.vast) blocks.await(s.at.x - originX, s.at.z - originZ, () -> System.nanoTime() > until);
            blocks.read();
        }
        if (other) { near = now; nearIn = engine; tell(); }
        if (!idle) ready = false;
        if (!idle || near.isEmpty() || ready || !engine.ahead()) return;
        ready = true; LOG.info("[matter] ready ahead of a burst: {} bricks {}, cells {} times coarser", engine.bricksInUse(), java.util.Arrays.toString(engine.bricksByLevel()), engine.tight());
    }

    /** Tells the engine what the events that are near give within {@link #AHEAD}, moment by moment, in its coordinates. */
    private void tell() {
        List<MatterEngine.Moment> all = new ArrayList<>(); float[] ages = {0, .1f, .25f, AHEAD};
        if (!near.isEmpty()) for (int k = 0; k < 3; k++) {
            float a = ages[k], b = ages[k + 1]; List<Release> of = new ArrayList<>(); float[] whole = new float[5 * near.stream().mapToInt(s -> s.round.size()).sum()]; int n = 0;
            for (Event s : near) {
                for (Emitter e : s.source.emitters()) for (float t : k < 2 ? new float[] {a} : new float[] {a, b - STEP}) { Release r = Release.of(e, s.at.x - originX, s.at.y, s.at.z - originZ, t, t + STEP); if (r != null) of.add(r); }
                for (Round r : s.round) if (round(s, r, b, whole, n)) n += 5;
            }
            all.add(new MatterEngine.Moment(a, b, of, Arrays.copyOf(whole, n), thin(near, b, b)));
        }
        engine.soon(all, w -> { for (Event s : near) if (s.source.wave() != null) w.expect(s.source.wave(), (float) (s.at.x - originX), (float) (s.at.z - originZ), s.seed); }, near.stream().anyMatch(s -> s.vast));
    }

    /** What a tick gives to that, ns. */
    private static final long LOOKS = 2_000_000;

    /** Height a great front's dust rests on at a place of the world, that of the low ground round it: hills higher than its layer stand out of it; NaN: no front has come near. */
    public double level(double x, double z) { return engine == null ? Double.NaN : engine.level((float) (x - originX), (float) (z - originZ)); }

    static int origin(double eye) { return (int) Math.floor(eye / 1024) * 1024; }

    /** The player wanted no matter at the last client tick. */
    private boolean off;
    private final Watched watched = new Watched();

    /** Every client tick, paused or not: another world's matter goes at once, all of it once the air has been clean for {@link #CLEAN}. */
    public void tick(@Nullable ClientLevel level) {
        if (world != null && world != level) leave(level);
        drop(s -> s.level != level); leave(b -> b.level != level || b.stopping && !any());
        boolean was = off; off = !around.on(); if (off) { drop(s -> !s.kept); leave(b -> true); comes.removeIf(s -> !s.kept); }
        if (off != was) { again(); free("the effects are switched " + (off ? "off" : "on")); }      // what hangs in the air is of both kinds: the events that are left give theirs anew, at the detail that is asked now
        boolean none = off && !any() && comes.isEmpty(); if (!none) { pass.prepare(); if (pass.ready() && !EXACT && engine == null) { if (events.isEmpty()) MatterWarm.rehearse(level, around); } else MatterWarm.stop(); } else MatterWarm.stop();
        if (none) free("nothing is seen with the effects off");
        expects &= System.nanoTime() - expected < 2_000_000_000L; if (expects && !barred && !none && level != null && !around.waits() && (engine != null && ample ? !comes.isEmpty() && !past : events.isEmpty()) && pass.ready() && !EXACT && around.live()) { world = level; ahead(); }
        if (comes.isEmpty() && !near.isEmpty() && !(idle && !events.isEmpty())) { near = List.of(); if (engine != null && nearIn == engine) { if (idle) engine.clear(); else tell(); } nearIn = null; }
        comes.clear(); watched.tick(this);
        // the camera moves with the frames only: here the eye is the player's own
        if (level == null || EXACT || !around.live() || !wants()) hidden.drawn(); else if (hidden.tick(System.nanoTime())) { var eye = Minecraft.getInstance().getCameraEntity(); if (eye != null && eye.level() == level) pass.unseen(level, eye.getEyePosition()); }
        if (clean.over(any() || expects, engine != null || pass.holds() || MatterGl.stocked(), System.nanoTime())) free("clean air");
    }

    private final Hidden hidden = new Hidden();

    /**
     * Whether the client ticks without drawing: a hidden window, or one drawn once a second. The clock goes on there, so the matter goes on in the ticks, as in a game of four frames a second, and
     * who looks again finds it as old as the clock. The ticks a long frame owes come in one bunch before the next: those are no such time.
     */
    static final class Hidden {
        /** Ticks apart by at least this much, ns, tell that nothing is drawn, and how many of them. */
        private static final long APART = 40_000_000; private static final int LEAST = 4;
        private long last; private int alone;

        /** A client tick; whether the matter goes on in it. */
        boolean tick(long now) { if (now - last > APART) alone++; last = now; if (alone <= LEAST) return false; alone = 1; return true; }

        void drawn() { alone = 0; }
    }

    /** The player is in another world, null: in none; the old one's matter stays there. */
    private void leave(@Nullable ClientLevel to) { free("another world"); swept.forget(); world = to; barred = false; }

    /** Time of the matter as the frame shows it, s: the air's clock, which stands still with the world. */
    double shownAt() { return start - stood + engine.picture.at(); }
    /** So long in all the engine's time stood still while the air's went on ({@link #apart}), s: to the picture nothing happened then. */
    private double stood;

    /** Checks: matter is there and every step of it is taken, however slow: the sandbox moves the game by frames. */
    public boolean exact() { return EXACT && any(); }

    /** Age of the youngest event, s; without one, for ever. */
    double youngest() { double t = start + engine.end(), young = Double.POSITIVE_INFINITY; for (Event s : events) young = Math.min(young, s.age(t, t)); return young; }

    /** Whether there is anything to draw. */
    public boolean wants() { return !pass.failed() && any(); }

    /** Whether the engine cannot run here, or not now ({@link Surroundings.Failure#RESTS}). */
    public boolean failed() { return pass.failed(); }

    /** The largest cell a metre from the eye of matter that gives way ({@link Event#aside}) now, m; infinite where the engine cannot run, not yet, or the effects are off. Checks make the engine without waiting for its programs: there it runs before they are ready. */
    public double cell() { return !pass.ready() && !EXACT || pass.failed() || off ? Double.POSITIVE_INFINITY : pass.cost().angle() * (engine == null ? 1 : engine.tight(true)); }

    /** For measurements: the card's time of the last measured frame and how much larger than set its cells are; "failed", "idle". */
    public String describe() {
        return failed() ? "failed" : !any() ? "idle" : String.format(java.util.Locale.ROOT, "gpu %.2f ms, cells × %.2f", pass.cost().last, pass.cost().coarser);
    }

    /** The player's view. */
    public MatterView view() { return pass.own; }

    /** Moves the matter to the frame's moment, if it is the player's, and lays it over the frame that is bound. All of GL is left as it was. */
    public void draw(MatterView view, Frame frame) { pass.draw(view, frame); }

    /** The player's view is drawn in this frame, whether there is matter in it or not: say so in every one, or the client is taken for one whose window is hidden. */
    public void drawn() { hidden.drawn(); pass.rests(); }

    private int asked() { return Integer.getInteger("matter.bricks", around.settings().bricks()); }

    /** A front that throws has been met in this session: each engine from then on leaves its grains their memory. A player who never sees one keeps those bricks. */
    private boolean grains;
    /** The size asked for last: what was made ahead for another one goes, but only once the card has been asked, which may tell of freed memory late. */
    private int fitted;

    /** An engine at work stays as large as it is: the next one, or this one when it rests, is fitted anew, and what was made ahead for the old size goes. */
    private void meets(MatterSource source) { if (!grains && source.wave() != null && source.wave().throwing()) { grains = true; room = 0; } }

    /** What the matter holds itself is free for it. An engine made anew keeps the count: a driver may give back later what the last one freed, and would tell of too little. */
    private void room() {
        bricks = asked(); if (Minecraft.getInstance() == null) { room = bricks; return; } var window = Minecraft.getInstance().getMainRenderTarget(); long free = EXACT || Integer.getInteger("matter.bricks") != null ? -1 : MatterMemory.free(); if (free >= 0) free += MatterGl.held();
        room = MatterMemory.fit(bricks, free, (long) window.width * window.height, grains ? Grains.memory() : 0); if (fitted != room) MatterGl.unstock(); fitted = room; LOG.info("[matter] {} bricks of {}; free on the card: {}", room, bricks, free < 0 ? "not known" : free / 1_000_000 + " MB");
    }

    /** What the view's last frame shows of the matter; null: none. */
    public @Nullable Seen seen(MatterView view) { return view.drawn && wants() && view.screen != null ? new Seen(shown, view.screen.front(), view.screen.picture, view.screen.others) : null; }

    boolean any() { return !events.isEmpty() || engine != null && !idle && (engine.bricksInUse() > 0 || engine.busy()); }

    private final double[] light = new double[9];

    /** Balls of light at engine places. */
    List<MatterPicture.Ball> lights(double exposure) {
        List<MatterPicture.Ball> out = new ArrayList<>();
        for (Event s : events) {
            double t = start + engine.time(), age = s.clock == null ? t - s.born : s.age(t, around.now(0));
            if (age >= 0) for (Glow g : s.glow) {
                light[7] = light[8] = 0; g.at(age, light); float r = (float) light[3]; if (r <= 0) continue;
                out.add(new MatterPicture.Ball((float) (s.at.x + light[0] - originX), (float) (s.ground + light[1]), (float) (s.at.z + light[2] - originZ), r, (float) (light[4] * exposure), (float) (light[5] * exposure), (float) (light[6] * exposure), (float) light[7], (float) light[8]));
            }
        }
        around.lights((x, y, z, r, red, green, blue) -> out.add(new MatterPicture.Ball((float) (x - originX), (float) y, (float) (z - originZ), (float) r, (float) (red * exposure), (float) (green * exposure), (float) (blue * exposure))));
        return out;
    }

    /** How long the first matter waits for the ground round the eye, s, and since when it does; 0: it does not. */
    private static final double PATIENCE = 10;
    private double waited;

    private static boolean loaded(ClientLevel level, Vec3 eye) {
        int x = (int) Math.floor(eye.x) >> 4, z = (int) Math.floor(eye.z) >> 4, r = Math.max(1, Math.min(4, Minecraft.getInstance().options.getEffectiveRenderDistance() - 1));
        for (int i = -r; i <= r; i += r) for (int j = -r; j <= r; j += r) if (level.getChunkSource().getChunkNow(x + i, z + j) == null) return false;
        return true;
    }

    /** Seconds in which a cloud finds its height. Its rise depends on the size of the cells (2 m instead of 1: 18 % higher after 30 s) for as long as it goes on. With this
     * much of a joiner's past computed as the client that saw it did, its middle keeps the live height within .2 % to 300 s (with 30 s: 3 % too high at 60 s),
     * and it takes the card no longer than coarse cells, whose bricks are nearly as many. */
    static final double YOUNG = 90;

    /** A round body of an event at an age, the finest cells for its radius, and how far its fire is out. */
    private record Round(DoubleFunction<Shape> body, DoubleUnaryOperator cell, DoubleUnaryOperator grown) {}

    /**
     * presentation: of the way its gas is drawn out ({@link MatterEngine#draws}) a cloud goes this share as its fire goes out, the rest so many times later: on film of Fizeau (11 kt) the stem is one column with
     * faint strands at 13 to 16 s, plain ones by 19 s.
     */
    private static final double DRAWN_AT_ONCE = .4, DRAWS = 1.5;

    /** The round bodies in the air ({@link MatterEngine#whole}, {@link MatterEngine#rolls}), the first of each event before the others: the engine moves only so many; and the ground under them in the step of {@code step} s. */
    private void whole(double t, double now, float step) {
        List<Event> in = events.stream().filter(s -> !s.round.isEmpty() && s.age(t, now) + STEP > 0).toList(); int most = in.stream().mapToInt(s -> s.round.size()).max().orElse(0), n = 0; float[] all = new float[5 * most * in.size()], rolls = new float[4 * most * in.size()], parts = new float[most * in.size()], turns = new float[most * in.size()], swirls = new float[most * in.size()], risen = new float[most * in.size()], draws = new float[most * in.size()]; double[] over = new double[most * in.size()];
        for (int k = 0; k < most; k++) for (Event s : in) {
            if (k >= s.round.size()) continue;
            Round r = s.round.get(k); double age = s.age(t, now); if (!round(s, r, age, all, 5 * n)) continue;
            over[n] = s.ground; float grown = (float) r.grown.applyAsDouble(age); draws[n] = (float) (DRAWN_AT_ONCE * grown + (1 - DRAWN_AT_ONCE) * r.grown.applyAsDouble(age / DRAWS)); parts[n] = MatterEngine.great(r.body, age, grown); risen[n] = (float) MatterEngine.risen(r.body, age); swirls[n] = grown; turns[n] = (Double.hashCode(s.at.x * 31 + s.at.z + k) & 0xffff) * 1e-4f; MatterEngine.rolls(r.body, age, rolls, 4 * n++);
        }
        engine.whole = Arrays.copyOf(all, 5 * n); engine.rolls = Arrays.copyOf(rolls, 4 * n); engine.lobes = Arrays.copyOf(parts, n); engine.turns = Arrays.copyOf(turns, n); engine.swirls = Arrays.copyOf(swirls, n); engine.risen = Arrays.copyOf(risen, n); engine.draws = Arrays.copyOf(draws, n); engine.grounds = new float[n]; for (int i = 0; i < n; i++) engine.grounds[i] = (float) over[i];
        // else the wind's ground is the last one's that gives, whoever waits; what gives way changes nothing under other smoke
        double last = engine.law.ground; boolean alone = engine.alone(); for (Event s : events) if (!Double.isNaN(s.ground) && (alone || !s.aside) && s.age(t, now) + step > 0 && !(s.age(t, now) + step <= s.given)) last = s.ground;
        engine.law.ground = (float) ground(engine.rolls, over, last);
    }

    /**
     * The one ground height the engine has for all the air: that of the last cloud that rises, by {@code rolls} and the ground {@code over} which each stands, of those the engine moves; none rises: {@code last}. The air drawn into its stem comes in along that
     * ground ({@code low} of force.csh): by the height of whatever gave last, a wall that fell or a charge on a hill, a third of it was gone at once ({@code run.sh grounds}). Of two that rise over different ground the first has the other's.
     */
    static double ground(float[] rolls, double[] over, double last) {
        for (int i = 0; i < Math.min(rolls.length / 4, MatterEngine.MOVED); i++) if (rolls[4 * i + 1] > 0) last = over[i];
        return last;
    }

    /** A round body at an age, as {@link MatterEngine#whole} has it; false: it is not there. */
    private boolean round(Event s, Round r, double age, float[] to, int i) {
        Shape b = r.body.apply(age); if (b.radius() <= 0) return false;
        to[i] = (float) (s.at.x + b.x() - originX); to[i + 1] = (float) (s.at.y + b.y()); to[i + 2] = (float) (s.at.z + b.z() - originZ); to[i + 3] = (float) b.radius(); to[i + 4] = (float) r.cell.applyAsDouble(b.radius()); return true;
    }

    /** The hottest bodies among the events in the air. */
    private void hot(double t, double now) {
        List<float[]> all = new ArrayList<>(); java.util.Arrays.fill(engine.hot, 0);
        for (Event s : events) {
            if (s.hot == null || s.age(t, now) < 0) continue;
            float[] of = s.hot.apply(s.age(t, now));
            for (int i = 0; i < of.length; i += 7) if (of[i + 3] > 0) all.add(new float[]{of[i] + (float) (s.at.x - originX), of[i + 1] + (float) s.at.y, of[i + 2] + (float) (s.at.z - originZ), of[i + 3], of[i + 4], of[i + 5], of[i + 6]});
        }
        all.sort((a, b) -> Float.compare(b[4], a[4]));
        for (int i = 0; i < Math.min(all.size(), engine.hot.length / 7); i++) System.arraycopy(all.get(i), 0, engine.hot, 7 * i, 7);
    }

    /** Clouds in the air whose events are over: middle, radius across and the height of the cap's underside, by the world. */
    private final List<double[]> grown = new ArrayList<>();

    /** Height of a cap's underside over that of its middle: by the law of the cloud .75 to .78 at any yield and age, and the smoke hangs somewhat lower. */
    private static final double UNDER = .68;

    /** The youngest clouds among the events in the air, their place and their skin. */
    private void skin(double t, double now) {
        List<float[]> all = new ArrayList<>(); java.util.Arrays.fill(engine.skin, 0);
        for (Event s : events) {
            if (s.skin == null || s.age(t, now) < 0) continue;
            float[] one = s.skin.apply(s.age(t, now)).clone(); if (one[3] <= 0) continue;     // grown it has a place still: what is brown beside it is a wave's dust, in it is its own
            double under = s.at.y + UNDER * one[1]; one[1] *= MatterEngine.FOOT; s.place = new double[]{s.at.x + one[0], s.at.y + one[1], s.at.z + one[2], one[3], under};
            one[0] += (float) (s.at.x - originX); one[1] += (float) s.at.y; one[2] += (float) (s.at.z - originZ); one = java.util.Arrays.copyOf(one, MatterEngine.SKIN); one[8] = (float) under; all.add(one);
        }
        for (double[] p : grown) all.addFirst(new float[]{(float) (p[0] - originX), (float) p[1], (float) (p[2] - originZ), (float) p[3], 1, 1, 1, 0, (float) p[4]});
        java.util.Collections.reverse(all); all.sort((a, b) -> Float.compare(b[7], a[7]));      // of two as young the later one: the first has the lumps of a young cloud (march.csh, great)
        for (int i = 0; i < Math.min(all.size(), engine.skin.length / MatterEngine.SKIN); i++) System.arraycopy(all.get(i), 0, engine.skin, MatterEngine.SKIN * i, MatterEngine.SKIN);
    }

    /** The places of the events in the air that need finer cells ({@link MatterEngine#thin}). */
    private float[] thin(List<Event> of, double t, double now) {
        float[] all = {};
        for (Event s : of) {
            if (s.thin == null || s.age(t, now) + STEP <= 0) continue;
            float[] of6 = s.thin.apply(s.age(t, now)), one = new float[of6.length / 6 * MatterEngine.THIN];
            for (int i = 0, k = 0; i < of6.length; i += 6, k += MatterEngine.THIN) { System.arraycopy(of6, i, one, k, 6); one[k] += (float) (s.at.x - originX); one[k + 1] += (float) (s.at.z - originZ); one[k + 2] += (float) s.at.y; one[k + 3] += (float) s.at.y; one[k + 6] = (float) s.age(t, now); }
            int n = all.length; all = Arrays.copyOf(all, n + one.length); System.arraycopy(one, 0, all, n, one.length);
        }
        return all;
    }

    static boolean young(double age) { return age > -2 * STEP && age < YOUNG; }

    /** Fine steps of an unseen past must run this many times faster than the clock, and no longer than this, s. */
    private static final double PACE = 3, LONGEST = 10;

    /** Whether fine steps are worth it after {@code spent} s of the clock brought the past {@code gained} s on. The first seconds, with the steps of a frame still growing, tell the pace. */
    static boolean keepsUp(double spent, double gained) { return spent < 3 || spent < LONGEST && gained >= PACE * spent; }

    /** Whether a past is let go: after half a minute it still comes on hardly faster than the clock, and no cloud would ever be shown. */
    static boolean hopeless(double spent, double gained) { return spent > 30 && gained < 2 * spent; }

    /** The card's time, ms, that the steps of a frame of live matter may take by what the last one took: where {@code GpuWatch} steps in. */
    private static final double SLOW = 250;
    /** Steps in a frame of the past at most; the card's time holds them ({@link Load}). */
    private static final int FAST = 10;
    /** What the card is given in a frame, and the clock the thread's work of a step is held to; the lab has a card and a clock of its own ({@code LabSlow}). */
    Load load = new Load(Load.FENCES, System::nanoTime); java.util.function.LongSupplier wall = System::nanoTime;

    /** Every event begins anew in a new engine. */
    private void afresh() {
        engine.close(); engine = null; anew(); begun.afresh(); retell();
    }

    /** The clock when the unseen past began, and the engine's time then; {@code rough}: fine steps were given up for it; {@code caught}: it is as old as the world. */
    private double pastSince, pastFrom;
    /** The clock when it was first begun, however often it had to begin again. */
    private double pastFirst;
    private boolean rough, caught;

    /** The last step had no place for some of the events. */
    private boolean waiting;

    /** Whether an event that gives {@code more} sources still goes into a step that has {@code taken} of {@code places}. */
    static boolean fits(int taken, int more, int places) { return more == 0 || taken == 0 && places > 0 || taken + more <= places; }

    /**
     * How long walls once counted are taken to stand, s; round a source in a building not before the age {@code BREAK}: its own event breaks them. Walls fall and are seldom built, so one in the open is asked again after {@code OPEN}.
     * Counting them for each of a raid's hundreds at every step took 5 to 20 ms.
     */
    private static final double STAND = .5, OPEN = 3, BREAK = 2;

    /** Walls round an event of age {@code age} at {@code t} of the engine's clock. */
    private int walls(Event s, double age, double t) {
        boolean in = s.walls >= MatterBlocks.INSIDE;
        if (age < BREAK && in || !(t - s.counted < (in ? STAND : OPEN)) || t < s.counted) { s.walls = blocks.walls(s.at.x - originX, s.at.y, s.at.z - originZ);
            s.counted = world != null && world.getChunkSource().getChunkNow((int) Math.floor(s.at.x) >> 4, (int) Math.floor(s.at.z) >> 4) == null ? Double.NaN : t;       // walls that are not there yet count for this step only
            s.under = s.wide || s.vast ? null : blocks.covered(s.at.x - originX, s.at.y, s.at.z - originZ, s.walls);
        }
        return s.walls;
    }

    /** Where it stands under ground or a roof ({@link MatterBlocks#covered}); null: in the open. */
    private double @Nullable [] covered(Event s, double age, double t) { walls(s, age, t); return s.under; }

    /** Height its wave comes from where it has a roof over it ({@link Waves.Wave#from}): the land over a cave gives no dust to a blast in it. */
    private double from(Event s, double age, double t) { return covered(s, age, t) != null ? blocks.above(s.at.x - originX, s.at.y, s.at.z - originZ) : Double.NaN; }

    /** What the gas of the step at hand takes of the openings. */
    private final Vents vents = new Vents();

    /** How an event stands among its walls: in the open they are looked for near by, for great bursts are seen over hills; under a roof as far as all it will give reaches, from its first step on. */
    private Release.Room lies(Event s, double age, double t) {
        boolean under = covered(s, age, t) != null;
        return new Release.Room(under ? Math.max(s.walls, MatterBlocks.INSIDE) : s.walls, under ? Release.far(s.source.released(0, s.source.end()).gas()) : MatterBlocks.HALL, s.breath, s.aside, s.steady ? Float.POSITIVE_INFINITY : (float) age);
    }

    final Rooms rooms = new Rooms();

    /** Looks for the room an event gives its matter in ({@link Rooms}); where no chunk is held yet there is nothing to look at. */
    private void room(Event s, double age, double t) {
        if (s.wide || s.vast || s.aside || s.source.emitters().isEmpty() || world != null && world.getChunkSource().getChunkNow((int) Math.floor(s.at.x) >> 4, (int) Math.floor(s.at.z) >> 4) == null) return;
        boolean anew = s.roomed++ > 0; double[] under = covered(s, age, t); if (under != null) rooms.add(blocks, under[0], under[1], under[2], t, anew);
    }

    /** The rooms that hold matter keep cells their walls hold. A burst's are looked at again once it has broken what it breaks; a raid's hundreds take turns. */
    private void rooms(double t, double now, Vec3 eye, List<Release> in, double dt) {
        long began = wall.getAsLong();
        for (Event s : events) {
            double age = s.age(t, now); if (Double.isNaN(s.given) || age > s.source.end() || s.roomed > (s.sudden && age >= 1 ? 1 : 0)) continue;
            if (!EXACT && !past && wall.getAsLong() - began > SLICE / 2) break; room(s, age, t);
        }
        rooms.given(in, dt); engine.rooms = rooms.now(blocks, r -> engine.holds(r) || engine.waits(r), engine.vast ? engine::shows : null, t, eye.x - originX, eye.y, eye.z - originZ, engine.grid.slots); engine.beyond = rooms.beyond; MatterCalls.mark("rooms");
    }

    /** It stands in a building. */
    private boolean inside(Event s, double age, double t) { return walls(s, age, t) >= MatterBlocks.INSIDE; }

    /**
     * Whether an event first met at {@code age} in an unseen past should have given matter longer ago than {@link #LATE}, so that this past has to be run again with it. Its age alone does not say so: walls that a great burst's wave breaks far off go by the burst's
     * clock, are told of as the wave comes to them and begin only then. Each such word that came meanwhile threw away all of the past there was ({@code run.sh joined}). {@code other}: its emitters go by another clock.
     */
    static boolean missed(MatterSource source, boolean other, double age) {
        double begins = source.wave() != null || other ? 0 : source.emitters().stream().mapToDouble(Emitter::start).min().orElse(0); return age - begins > LATE;
    }

    /** Whether a past that took {@code spent} s, with all that was run again, is shown at once when it is done: who has just come sees the cloud as it stands. After a longer look at an empty sky it fades in, over a second. */
    static boolean atOnce(double spent) { return spent < 3; }

    /**
     * Whether a past that has run for {@code spent} s is shown as it goes: its cloud is looked for, and nothing stands in its place. It is younger than it should be and grows faster, but there; a slow card that takes
     * half a minute left the sky empty for as long. A quick one is not shown growing: it is there whole in a moment.
     */
    static boolean opens(double spent, boolean empty) { return empty && spent > 1; }

    /** Share shown of a cloud {@code since} s after its first step, which came {@code late} s after its birth. */
    static double up(double since, double late) { return late <= 0 ? 1 : Math.clamp(since / late, 0, 1); }

    /** Age up to which an event of {@code age} gives nothing any more, for the air was cleared {@code ago} s ago. One that had hardly begun then gives all of it: a clock of ticks does not tell it from one that began right after. */
    static double cleared(double age, double ago) { return age - ago > FRESH ? age - ago : 0; }
    private static final double FRESH = .25;

    /** Age from which an event first met at {@code age} gives its matter, s. */
    static double from(double age) { return age > LATE ? age : 0; }

    /**
     * Frames a new engine has had: its memory is made in the first, what the sky needs is read in the second, its first step comes in the third. All in
     * one frame would stop the picture just as something bursts; the matter follows its own clock and misses nothing. Checks and films do not wait, and
     * neither does an engine made afresh within an unseen past: what that past was judged by holds for the one frame only.
     */
    static final class Start {
        private int frames; private boolean afresh;

        /** The next engine takes the place of one closed in an unseen past. */
        void afresh() { afresh = true; }

        /** An engine was made; whether its first step has to wait. */
        boolean made(boolean live) { frames = live && !afresh ? 0 : 2; afresh = false; return frames == 0; }

        /** One frame more; whether the first step still has to wait. */
        boolean waits() { return frames < 2 && ++frames < 2; }

        boolean sky() { return frames == 1; }
    }

    private final Start begun = new Start();

    /** What a frame gives to preparing a step, ns, and 1 ms more to the blocks; up to twice that while the matter falls behind. No frame may be more than 8 ms longer by the engine. */
    private static final long SLICE = 2_500_000;
    /** The same in a frame of over {@link #STEP} s, ns: it takes whole steps, but a first look at a house of many bricks in one of them would make the next as long. */
    private static final long LONG = 10_000_000;

    /**
     * The same in the second after a great burst, ns, with what the blocks and the passes take 8 ms a frame. Its first steps read the ground of hundreds of bricks; when that took .4 s of the thread the cloud stood still for a second
     * and more, then came at once.
     */
    private static final long BLIND = 7_000_000;

    /**
     * Until the first matter of a great burst is seen, and while its flash is white, a longer frame gives a third of itself, up to 20 ms: the work is the same, only sooner. By the frame alone it came after so many frames, not seconds, and those
     * of a session's first burst are the longest, for all the game's code for it runs for the first time. It is the thread's time to prepare a step; how many steps the card is given {@link Load} alone decides.
     */
    static long blind(boolean awaited, double frame) { return awaited ? Math.clamp((long) (frame / 3 * 1e9), BLIND, 20_000_000) : BLIND; }
    private long blind = BLIND;
    /** So long, s: the flash hides the ground for .44 s (15 kt from 740 m) to .57 s (100 kt from 1.8 km). Past it the frames of a town are the slowest, and nothing more may be laid on them. */
    private static final double WHITE = .6;

    /** Volumes made in a frame, the last of which took {@code ns}: as many a second as at 60 frames in it. */
    static int volumes(long ns) { return Math.clamp(VOLUMES * ns * 60 / 1_000_000_000, VOLUMES, 100); }

    /** Whether a great burst's flash fills the picture. */
    private boolean blinds(double now) { return since(now, 1); }

    /** Whether a great burst began less than {@code within} s ago; a fire storm's smoke is as vast but comes anew every other second, and is none. */
    private boolean since(double now, double within) { return events.stream().anyMatch(s -> s.vast && !s.steady && s.age(now, now) >= 0 && s.age(now, now) < within); }

    /** After a great burst the frames are slow for the whole game has work, for so long, s: then a slow frame gives no more than {@link #BLIND} once its first matter is seen, or the matter makes them slower still. */
    private static final double BUSY = 3;
    private boolean busy;

    /** Time a slow frame still has for preparing, ns: as {@link #SLICE}, up to twice {@link #LONG} while the matter falls behind. */
    private long left(long opened) { return (busy ? blind : slice(rested ? 0 : frame, behind)) - (wall.getAsLong() - opened); }

    /** That, ns, in a frame of {@code frame} s: of one over a quarter of a second, as of a window without the focus that is drawn once a second, a fifth. */
    static long slice(double frame, double behind) { return frame > .25 ? (long) (2e8 * Math.min(frame, 1)) : (long) (LONG * Math.min(1 + behind / STEP, 2)); }

    /** Goes on with the step in a slow frame: its passes all at once, but what prepares them only while the frame has time. Where steps are as long as they take the parts of one need not come in one frame either. */
    private void through(long opened) { if (!full) engine.through(Math.max(left(opened), 1_000_000), () -> !slips || !(full = !load.more(opened))); }
    /** The card has this frame's share of such a step. */
    private boolean full;

    /** Volumes of a new engine that a frame makes: the first matter comes some five frames later instead of stopping one for all of them. */
    private static final int VOLUMES = 4;
    private long stocking, stocked, viewing;

    /** How far the matter is behind the moment shown, s, more than the step under way, or than a slow frame's own time. */
    double behind;
    /** What the solver may go on by while it makes up slowly, s ({@link Pairs#credit}). */
    private double credit;
    /** Behind by more, s, the steps are twice as long. */
    private static final double LAG = .2;
    /** The card's time for a frame, ms, over which steps that catch up would make slow frames slower still. */
    private static final double HEAVY = 20;

    /** Whether the time the matter is {@code late}, s, in a frame of {@code frame} s is let go: a card or a thread that is too slow for it is not made slower. While something {@code young} bursts and frames of {@code pace} s are slow by the card's own doing that is
     * soon, for two steps in each to catch up make them longer, and the matter later. Only the air's motion is lost: what the events give goes by the clock. With nothing young one long step makes up for it all ({@link #longer}). A leap of the clock is crossed ({@link #gap}). */
    static boolean letGo(double late, double frame, double pace, double card, boolean young) { return late > 1 + 1.5 * frame || young && pace >= STEP && card > HEAVY && late > pace + 1.5 * LAG; }

    /** Where the engine's zero goes when time is let go, from {@code start}, {@code present}: where it would stand were nothing late. As far as the picture goes on by itself, and never back, or the air would run faster than time. */
    static double lets(double start, double present, double taken) { return Math.max(start, present - 2 * taken); }

    /** Whether what the matter owes comes of a time nobody saw: for {@link #LASTS} s after a hidden time or a gap steps may be as long as they take ({@link #covers}), until something bursts in sight. A burst's first seconds and all other play have ordinary steps, or its look changes. */
    static final class After {
        static final double LASTS = 10;
        private double from = Double.NaN, burst = Double.NaN, hid = Double.NaN;
        /** Between two rounds of a hidden client, s, and a little: what burst no later after the last of them did so unseen. */
        private static final double ROUND = .3;

        /** Nobody saw the matter until {@code now}. */
        void unseen(double now) { from = now; }
        /** The matter is moved on in a frame that is {@code drawn}, or in a tick that nobody sees; {@code bursts}: when the youngest of what is met for the first time burst, NaN: nothing did. */
        void met(double now, boolean drawn, double bursts) {
            if (!drawn) from = hid = now; else if (!Double.isNaN(bursts) && !(bursts <= hid + ROUND && now >= hid)) { over(); burst = young(now) ? Math.max(burst, bursts) : bursts; }
        }
        /** Whether something burst in sight so short a time ago that its cloud, whose event may be over, has its look still to come. */
        boolean young(double now) { return now >= burst && now < burst + LASTS; }
        void over() { from = Double.NaN; }
        /** All begins anew. */
        void clear() { over(); burst = hid = Double.NaN; }
        /** The clock may have been set back, in another world. */
        boolean now(double now) { if (!(now >= from && now < from + LASTS)) over(); return !Double.isNaN(from); }
    }
    private final After after = new After();
    /** For the lab: what was before is no hidden time. */
    void play() { after.over(); }

    /**
     * Length, s, of a step from {@code end} on where a step takes {@code spell} s of the clock and ordinary ones bring less than that: up to the moment at which it will be done, {@link #LONGEST_STEP} ahead at most: a stall of the thread says nothing of the next step, and what begins meanwhile waits for its end. A step costs about the same however long it is, so whatever the card and the thread are the matter is about one step late at most, and what it was late before goes as the picture comes up to the clock ({@link Pairs#shown}). Its cells are as wide as the
     * wind needs for it ({@link MatterEngine#crosses}), as in a gap; what they lose is seen less than smoke in slow motion, which stood for minutes after it should have gone.
     */
    static double covers(double now, double end, double spell) { return Math.max(now + Math.clamp(spell, STEP, LONGEST_STEP) - end, 2 * STEP); }

    /** Ordinary steps do not keep up; steps in a row that began late and brought less than they took; the finest level of cells for such steps. */
    private boolean slips; private int lagging, wide;
    /** The least the solver was behind since it is, s, and the clock then: ordinary steps that bring it no nearer for a second only hold the delay. */
    private double least, leastAt;
    /** What the last step took from its beginning until all of it was given to the card, s, one long frame of the game's not counted for its own, and whether that is still going on. */
    private double spell; private boolean working;

    /** The longest step, s, and the cells of its own the fastest air may cross in one: to two of them the transport is as exact as in short ones ({@code docs/design/matter-engine.md}, section 1). */
    static final double LONGEST_STEP = .4; private static final double CROSSES = 2;

    /** The longest where the frames share its works, s: a new solution comes no later than they show it by themselves. */
    static final double SHARED = .25;

    /** Length of a step, s, that makes up for {@code owed} s, where the fastest air crosses {@code crossed} of its cells a second. */
    static double longer(double owed, double crossed) { return Math.clamp(owed, 2 * STEP, Math.max(2 * STEP, Math.min(LONGEST_STEP, CROSSES / Math.max(crossed, 1e-9)))); }

    /** Nothing was in the air until this frame: the time since the last one tells nothing. */
    private boolean rested;
    private static final double[] NONE = {};

    /**
     * Whether the clock went on by so much, {@code leap} s, since the matter was last moved on that this is crossed in {@link #strides} instead of ordinary steps. Never where the last frame did ({@code crossed}): on a card that takes a second for it the leap is that frame's own, and one would follow
     * another for ever. Nor what the matter fell behind by itself: that is a card too slow for it ({@link #letGo}).
     */
    static boolean gap(double leap, boolean crossed) { return leap > 1 && !crossed; }
    private boolean crossed;
    /** The gap being crossed: its strides, how many of them are done, and the clock as it began. What a frame may give the card ({@link Load}) ends before they do on most: they go on in the next, and the picture stands meanwhile, for time made up is never seen. */
    private double[] over = NONE; private int across, strides; private double crossing;
    /** So long, s, a gap is crossed at most, and the last of its steps: a card that cannot do them all by then takes fewer, each as much longer ({@link #fewer}). */
    static final double CROSSES_IN = 1;
    /** A burst in sight is young: a gap is crossed in all its strides, each whole in its frame, for so long, s, at most; the rest is let go. */
    private boolean plain; private static final double PLAIN_IN = 3;

    /** What the lengths of the strides from {@code from} on are multiplied by, so that they end where the clock is by now, {@code owed} s ahead. */
    static double stretch(double[] all, int from, double owed) { double left = 0; for (int i = from; i < all.length; i++) left += all[i]; return owed / left; }

    /** Whether the wind takes all there is in the air farther in {@code seconds} s than its widest cells can follow in {@link #strides}, kilometres off: it is out of sight then, and who looks has the last minutes of what still gives ({@link #again}). */
    public boolean parts(double seconds) { ClientLevel level = level(); if (level == null) return false; Surroundings.Wind w = around.wind(level, 0); return Math.hypot(w.x(), w.z()) * MatterEngine.ALOFT * seconds > MatterEngine.follows(engine == null ? MatterGrid.SHALLOW : engine.grid.deep); }

    /** Steps of one length in a gap, at most (of {@link #LONGEST_STEP} in a short one), and those after them, each half as long as the one before: what is young at its end, near its source, has fine cells again. */
    static final int EVEN = 24, ENDS = 5;

    /** Lengths, s, of the steps that cross a gap of {@code owed} s, over 1 s: an ordinary one, in which the air learns how long the next is, then as many for any gap of 10 s and more. */
    static double[] strides(double owed) {
        int even = (int) Math.clamp(Math.ceil(owed / LONGEST_STEP), 1, EVEN); double[] all = new double[1 + even + ENDS]; all[0] = 2 * STEP; double sum = even + 1 - Math.pow(.5, ENDS);
        for (int i = 1; i < all.length; i++) all[i] = (owed - all[0]) / sum * Math.pow(.5, Math.max(i - even, 0));
        return all;
    }

    /** The strides of a gap after {@code done} of them took {@code spent} s: the same where the rest will be done in time too, else as many of them as will be, and one at least; the last ones are short here too. {@code owed}: what they are to bring, s; {@code longest}: how long one may be, s ({@link MatterEngine#longest}), whatever
     * time that takes: of strides that the wind crosses its widest cells in smoke is made, a quarter of all in five of them for 37 s. */
    static double[] fewer(double[] all, int done, double spent, double owed, double longest) {
        int left = all.length - done, may = done == 0 ? left : (int) Math.max(done * (CROSSES_IN - spent) / Math.max(spent, 1e-3), Math.ceil(owed / longest) + (owed > longest ? ENDS : 0)); if (left <= may) return all;
        int ends = Math.min(may / 2, ENDS), even = may - ends; double sum = even + 1 - Math.pow(.5, ends); double[] now = Arrays.copyOf(all, done + may);
        for (int i = 0; i < may; i++) now[done + i] = owed / sum * Math.pow(.5, Math.max(i - even + 1, 0));
        return now;
    }

    /** Length of the last step looked at, s. */
    private float taken = STEP;
    /** Checks: every ordinary step is so long, s, whatever is in the air; 0: as this class says. */
    float held;

    /** The air's time at which the step under way was begun; the moment of this frame, engine time. */
    private double begunAt, moment;
    /** The moment shown is behind the clock and comes up to it little by little. */
    private boolean slowly;
    /** The last solution that was shown before a gap or a hidden time, engine time: nobody sees the picture go on from there. It did, a little faster than time, on a card that was late as the window came back, and the solver waited for it to come through all of that time. */
    private double before = Double.NaN;

    /** Whether the solver's solution is to be shown from now on. */
    boolean due() { return over == NONE && !engine.busy() && (past && engine.time() != engine.picture.to() || Pairs.due(moment, engine.picture.to(), engine.time())); }

    /** Sets the picture to this frame's moment. Where the next solution is late the last one goes on with its velocity. */
    void show() { double to = engine.picture.to(); engine.picture.at(past ? to : Math.min(moment, to + 2 * taken)); }

    /** What a frame takes of late, s: one long frame of the game's does not make the engine do all at once in it as well. */
    private double pace;

    /** Whether this frame is the one for the sky. */
    boolean readsSky() { return begun.sky(); }

    /** Nothing moves: no event gives anything and no air is held. What the last event gave moves on after it, until it has thinned away. */
    static boolean rests(boolean over, boolean engine, boolean idle) { return over && (!engine || idle); }

    /** So far, blocks, that nothing there is seen, and that the engine must not reckon from it. */
    static boolean far(double x, double z) { return Math.max(Math.abs(x), Math.abs(z)) > 65536; }

    /** An event's place in a step, the least first: a great burst that {@code leads}, then who is owed most. */
    static double turn(boolean leads, double given, double due, double age) { return leads ? Double.NEGATIVE_INFINITY : Double.isNaN(given) ? Double.isNaN(due) ? 0 : due - age : given - age; }

    /** Whether an event begins only with a later step, {@code before} others and {@code ns} after the first of them. */
    static boolean waits(boolean leads, int before, long ns) { return !leads && before > 0 && ns > SLICE; }

    /** Counts the frames of the bursts, and whether each was there from its beginning. */
    private void meet(double now, boolean drawn) {
        double bursts = Double.NaN;
        for (Event s : events) { double age = s.age(now, now); if (s.fresh == null && !s.steady && !(now - age <= bursts)) bursts = now - age; if (s.fresh == null && !(s.fresh = age < 1)) s.unseen = -1; if (drawn && s.unseen >= 0 && s.vast && age >= 0) s.unseen++; }
        after.met(now, drawn, bursts);
    }

    /**
     * Whether matter whose oldest event is {@code late} s old at its first step is run up to now unseen, as for a joiner. Not what burst before the player's eyes ({@code seen}): a game that stood still for
     * a second hid the dust of its first great burst for many more. So much is given at once ({@link #LATE}).
     */
    static boolean past(double late, boolean seen) { return late > (seen ? LATE : 1); }

    /** Tells the log how long a great burst had no matter to show: the first one of a session must not have it later than the next, and only a real card says whether it does. */
    private void showed(double now) {
        if (EXACT || past || !engine.picture.lit()) return;
        for (Event s : events) {
            if (s.unseen < 0 || !s.vast || s.steady || !(engine.picture.to() >= s.shows - 1e-3)) continue;
            double age = s.age(now, now);
            LOG.info("[matter] the first matter of a great burst is seen {} s after it, in frame {}; its step was prepared in {} ms", Math.round(age * 100) / 100., s.unseen, Math.round(engine.prepared() / 1e6)); s.unseen = -1;
        }
    }

    /** Seconds the matter is solved ahead at least where no frame is drawn, about as long as until it goes on again ({@link Hidden}): the first frame drawn after it finds its solution there. Not much more, for the picture knows the last two solutions only, and before the first of them it stands. */
    static final double AWAY = .15;
    /** It went on unseen since the last frame: that one's length tells nothing of how fast the game draws. */
    private boolean away;

    /** So often, each time within half a minute of the last, the smoke begins anew for a card that lost its memory. */
    static final int OFTEN = 3; private int losses; private long lostAt;

    /** The engine is never set farther ahead of the clock than this, s: a burst's clock that had gone on a frame before the air's would else hold it there for as long. */
    private static final double LEADS = 1;

    /**
     * How much more of the air's time has gone by since the last frame, s, than of the youngest great burst's, which has a clock of its own. By so much the engine's time stands still: it is the burst's. A client that stood still is told at once how long, but the burst comes up to that
     * little by little. The engine crossed those seconds with a burst that had not begun yet by its own clock, nothing held its hot gas to its law, and it shot up as a column out of the ball ({@code run.sh clocks}).
     */
    private double apart(double now) {
        double least = Double.POSITIVE_INFINITY, by = 0;
        for (Event s : events) {
            double own = s.clock == null ? Double.NaN : s.clock.getAsDouble(); if (s.vast && !Double.isNaN(s.given) && !Double.isNaN(own) && !Double.isNaN(s.told) && own < least) { least = own; by = now - s.toldAt - (own - s.told); }
            s.told = own; s.toldAt = now;
        }
        return by;
    }

    /** Brings the matter to this frame's moment, or, not {@code seen}, to a tick's of a client that draws none. */
    void advance(ClientLevel level, Vec3 eye, float partial, boolean seen) {
        if (world != level) {      // another dimension: its matter stays there
            leave(level);
            if (events.isEmpty()) return;
        }
        // the card lost its memory: what still burns gives its smoke again from the next frame on, what is over is gone. The pictures of the frames before are spoilt as well
        if (engine != null && engine.lost) {
            long at = System.nanoTime(); losses = at - lostAt < 30_000_000_000L ? losses + 1 : 1; lostAt = at; LOG.warn("{}", engine.spoilt);
            if (losses > OFTEN) { MatterEngine.unmarked = true; LOG.warn("[matter] spoilt {} times in a row: this is no accident, what the card gives back is not judged any more", losses); }
            pass.release(); again(); return;
        }
        if (engine != null && engine.spoilt != null) { LOG.warn("{}", engine.spoilt); engine.spoilt = null; }
        // a leap across the world: the origin stays while matter is there, and so far from it a float has steps of centimetres
        if (engine != null && !idle && far(eye.x - originX, eye.z - originZ)) { drop(s -> far(s.at.x - eye.x, s.at.z - eye.z)); again(); }
        double now = around.now(partial), apart = apart(now); if (engine != null && !idle) { double by = Math.min(apart, Math.max(now + LEADS - start - engine.end(), 0)); start += by; stood += by; lastNow += Math.max(by, 0); } swept.at(now); meet(now, seen);
        // a joiner's events come over many ticks: one that should have given its matter before the unseen past has got to begins that past again
        if (past && engine != null && events.stream().anyMatch(s -> Double.isNaN(s.given) && missed(s.source, s.burning != null, s.age(start + engine.end(), now)))) {
            LOG.info("[matter] the past of a cloud begins again at {} s of it: an older event has come", Math.round((engine.end() - pastFrom) * 10) / 10.); afresh();
        }
        // one that never catches up is let go: the events give what is left of them, as one met late does
        if (past && now - lastNow > 1) { pastSince += now - lastNow; pastFirst += now - lastNow; }       // a leap of the clock is no time that this past took
        double spent = now - pastSince, gained = engine == null ? 0 : engine.end() - pastFrom; boolean gone = seen && past && engine != null && !EXACT && hopeless(spent, gained);
        if (gone && around.watched()) around.told("past let go", gained, spent, "s of it, in s");
        if (gone) { LOG.warn("[matter] the past of a cloud is let go: {} s of it in {} s", Math.round(gained), Math.round(spent)); past = false; afresh(); }
        // a joiner's events come before the ground round it does, and the last of them after the first
        if (engine == null && !gone && (around.waits() || events.stream().anyMatch(s -> s.age(now, now) > 1) && !loaded(level, eye))) { if (waited == 0) waited = now; if (now - waited < PATIENCE) return; }
        if (engine != null) waited = 0;       // the frames until there is one do not begin the wait anew
        if (events.isEmpty()) waited = 0;
        if (rests(events.isEmpty(), engine != null, idle)) return;
        // before the first matter of a session every program has run, a few a frame: all in the first frame of an event would hold it for seconds
        if (engine == null && !EXACT && around.live()) {
            if (!pass.ready()) { pass.prepare(); return; }
            if (MatterWarm.waits(level, around)) return;
        } else if (engine == null) MatterWarm.stop();
        // never while an event waits for its first matter (a fall, a delay): it would wait for ever
        rested = engine == null || idle;
        if (rested) {
            if (engine != null && (room == 0 || bricks != asked())) { boolean set = bricks != asked(); room(); if (set || room != engine.grid.slots) { engine.close(); engine = null; anew(); } }
            boolean moved = !placed && (originX != origin(eye.x) || originZ != origin(eye.z)); if (moved) { originX = origin(eye.x); originZ = origin(eye.z); }
            if (moved && engine != null) { engine.clear(); near = List.of(); }
            if (engine == null && !EXACT && around.live() && !begun.afresh) {
                // where frames are long the smoke would come late: the rest at once
                long t = System.nanoTime(); int some = volumes(t - stocked); if (t - stocked > 2_000_000_000 || bricks != asked()) { stocking = t; viewing = 0; some = VOLUMES; } stocked = t;      // not since one given up, or the rehearsal's
                if (room == 0 || bricks != asked()) room();
                boolean all = MatterEngine.stock(room, t - stocking > 100_000_000 ? 100 : some);
                // the pictures after the volumes, by a clock of their own: at 30 frames a second the volumes alone take all of the first
                if (all && viewing == 0) { viewing = t; all = false; } else if (all) all = pass.stock(t - viewing > 100_000_000 ? 100 : some);
                MatterCalls.mark("stock"); if (!all) return;
            }
            if (engine == null) { blocks = new GameBlocks(EXACT); if (room == 0 || bricks != asked()) room(); engine = new MatterEngine(room, blocks); engine.wait = EXACT; idle = true; if (begun.made(!EXACT && around.live())) { past = false; return; } }
            else if (begun.waits()) return;
            double first = now;
            long seed = 0; for (Event s : events) { double born = now - s.age(now, now) + s.cleared(now); if (born <= first) { first = born; seed = s.seed; } }
            if (gone) first = now;
            // a past begun again keeps what it has learned of the card
            if (!past) { rough = open = false; pastFirst = now; }
            start = Math.max(first, now - PAST) - engine.end(); past = past(now - first, events.stream().allMatch(s -> Boolean.TRUE.equals(s.fresh))); caught = false; engine.picture.rest(engine.end());
            pastSince = now; pastFrom = engine.end(); spent = gained = 0; unbegun = true; for (Event s : events) s.shows = Double.NaN;
            Surroundings.Wind w = around.wind(level, now - first); engine.gusts.begin(seed, originX, originZ, start + engine.end() - first, w.x(), w.z());
        }
        // the card is still at what it was given long ago: more of it would only come on top. In sight it is made up for or let go like any a slow card loses; a leap, and what goes by unseen, is a gap to cross later
        if (!EXACT && !rested && !load.takes(seen, pace)) { if (past || seen && !gap(now - lastNow, false)) lastNow = now; return; }
        full = false; long opened = wall.getAsLong(); MatterCalls.mark(null); blocks.frame(level, originX, originZ, eye); MatterCalls.mark("blocks");
        engine.eye((float) (eye.x - originX), (float) eye.y, (float) (eye.z - originZ));
        // a joiner's past runs unseen, a few steps a frame
        if (past && !EXACT && !rough && !keepsUp(spent, gained)) { rough = true; LOG.info("[matter] the past of a cloud goes on in coarse cells: {} s of it in {} s", Math.round(gained * 10) / 10., Math.round(spent * 10) / 10.); }
        boolean was = open; open = past && (open || opens(now - pastFirst, events.stream().anyMatch(s -> s.stands != null && !Double.isNaN(s.given) && !s.stands.getAsBoolean())));
        if (open && !was) LOG.info("[matter] the past of a cloud is shown as it goes: {} s of it in {} s", Math.round(gained * 10) / 10., Math.round((now - pastFirst) * 10) / 10.);
        float was_ = shown;
        // judged at the end of a frame: at its beginning a slow client's past is always a frame behind
        if (past && caught) { past = false; if (!open && atOnce(now - pastFirst) && events.stream().noneMatch(s -> s.stands != null && s.stands.getAsBoolean())) shown = 1; }
        if (rested || over != NONE && !engine.busy() && now + STEP - start <= engine.end()) { over = NONE; engine.then = 0; }
        if (over == NONE && !past && !rested && engine.bricksInUse() > 0 && gap(now - lastNow, crossed)) { over = strides(now + STEP - start - engine.end()); strides = over.length; across = 0; crossing = now;
            // a burst's own long frame is a gap too: its next seconds are in sight
            plain = seen && after.young(now); if (!plain) after.unseen(now); }
        if (over != NONE && plain && !EXACT && now - crossing > PLAIN_IN) { over = NONE; engine.then = 0; start = lets(start, now - engine.end(), STEP); }
        if (over != NONE && !plain && !EXACT && across < over.length) over = fewer(over, across, now - crossing, now + STEP - start - engine.end(), engine.longest());
        boolean crosses = crossed = over != NONE; double stretch = crosses && across < over.length ? stretch(over, across, now + STEP - start - engine.end()) : 1;
        // and not before the first step: that one would have to lay all the way the front has gone since, in many times the bricks, and the dust would come later still
        boolean after = this.after.now(now), slipped = slips; if (past || EXACT || crosses || rested || seen && away) { slips = false; lagging = 0; } else if (!after) slips = false;
        if (seen && !past && !EXACT && !crosses && !unbegun && letGo(now - start - engine.end(), now - lastNow, pace, pass.cost().alone, events.stream().anyMatch(s -> !s.steady && early(s.age(now, now), false, 0)))) {
            if (after) slips = true; else start = lets(start, now - engine.end(), taken);      // never back; as far as the picture went on without a new solution ({@link #show}), or it would jump back
        }
        engine.law.few = MatterMemory.few(around.settings().few(), engine.grid.slots, bricks); engine.law.angle = pass.cost().angle(); pass.cost().asides = engine.asides(); pass.cost().spare = engine.spare(); pass.cost().scarce = engine.tight() > 1; engine.dear = (float) pass.cost().aside; engine.cells = (float) pass.cost().coarser; int most = past ? FAST : seen ? MOST : 2 * MOST; float step;
        frame = Math.max(0, now - lastNow); shown = past ? 0 : Math.min(1, shown + (float) frame); lastNow = now;
        long began = wall.getAsLong();
        if (past && open) shown = Math.min(1, was_ + (float) frame);
        step = taken;
        // one step at a time, and none while the last is on its way, or its preparation and its passes would come all in this frame; slow frames have to
        if (seen && !away) pace += (Math.min(frame, .25) - pace) * .1; away = !seen; boolean single = seen && !EXACT && !past && pace < STEP; double lead = seen ? Pairs.lead(single, pace, taken) : AWAY, late = Math.max(now + STEP + (single ? Pairs.WORK : 0) - start - engine.end(), 0); behind = Math.max(late - STEP - (single ? 0 : frame), 0);
        if (!seen && !past && !EXACT && !crosses && behind > LAG) slips = true; if (behind <= LAG || slips || !after) { least = Double.POSITIVE_INFINITY; leastAt = now; } else if (behind < least) { least = behind; leastAt = now; } else if (!past && !EXACT && !crosses && !unbegun && now - leastAt > 1) slips = true;
        boolean eases = !slips && (!crosses || plain) && Pairs.eases(single, pace, late); credit = Pairs.credit(credit, frame); busy = since(now, BUSY); blind = blind(since(now, WHITE) && events.stream().anyMatch(s -> s.vast && !s.steady && s.unseen > 0), rested ? 0 : frame); boolean whole = !single && !EXACT && !past; boolean made = whole && (!crosses || plain) && engine.busy(); if (made) through(opened);
        // a solution that waits for its time is still in the solver's volumes
        int stepped = engine.steps; if (crosses) { if (plain) engine.work(1); engine.wait = true; if (across > 0 && !plain) engine.parts(() -> load.more(began)); else { engine.work(1); stepped = engine.steps; } made = false; behind = 0; }
        if (crosses ? plain || !engine.busy() && (across == 0 || load.more(began)) : (whole ? !engine.busy() : Pairs.free(single, engine.busy(), engine.bricksInUse() > 0 && engine.time() != engine.picture.to()))) for (int k = crosses ? across : 0; !crosses || k < over.length; k++) {
            if (whole && !crosses && k > 0) { through(opened); if (engine.busy() || !seen && !load.more(began)) break; made = true; }
            double t = start + engine.end(); boolean coarse = past && (rough || events.stream().noneMatch(s -> young(s.age(t, now))));
            // a step goes no farther than the air crosses in its smallest cells: a few of those round the eye alone kept the steps short where the card can pay for few
            int finest = coarse ? 2 : pass.cost().rare() ? 1 : 0; engine.law.finest = slips ? Math.max(finest, wide) : finest; boolean violent = engine.violent(2 * STEP);
            // a client that cannot prepare so many steps takes longer ones: smoke in slow motion would be worse, and so would longer frames
            java.util.function.Predicate<Event> young = s -> !s.steady && early(s.age(t, now), violent, s.wave == null || s.source.wave() == null ? 0 : s.source.wave().passes(Math.hypot(s.at.x - eye.x, s.at.z - eye.z)));
            boolean rushes = engine.rushes(2 * STEP), bursts = rushes || events.stream().anyMatch(young), early = rushes || bursts && events.stream().anyMatch(s -> young.test(s) && !calm(s, s.age(t, now), eye));
            step = coarse || !past && !EXACT && behind > LAG || !early ? 2 * STEP : STEP;
            if (step == STEP) for (Event s : events) if (s.sudden && indoors(s.age(t, now)) < step && !calm(s, s.age(t, now), eye) && inside(s, s.age(t, now), t)) step = STEP / 2;
            if (step == STEP && !past && pass.cost().rare()) step = 2 * STEP;
            // two that a slow frame owes come as one: only the last is seen, and where the card makes the frames long two of them would make the next as long
            if (whole && step == STEP && Pairs.begins(now, t + STEP, 0)) step = 2 * STEP;
            // more than that as one too: a step costs the same however long it is, and smoke that is late hangs in the air for longer than it should. A burst's first moments only where they are late already
            if (!EXACT && step == 2 * STEP && events.stream().noneMatch(s -> s.sudden && s.age(t, now) < EARLY) && !past && (single ? !eases && behind > LAG : !bursts || behind > LAG)) step = (float) longer(Math.min(now + (seen ? STEP : AWAY + STEP) - t, single ? SHARED : LONGEST_STEP), engine.carries());
            if (held > 0) step = held;
            // ordinary steps that take longer than they bring never make up for what they owe, whatever takes the time: the card, or the thread that prepares them
            if (!past && !EXACT && !crosses && !unbegun && Pairs.begins(now, t, lead)) {
                if (k == 0) lagging = after && behind > LAG && step < spell ? lagging + 1 : 0; slips |= lagging > 1; double all = seen ? covers(slowly ? Math.min(start + moment, now) : now, t, spell) : now + AWAY + STEP - t;
                if (slips && seen && (all <= 2 * STEP + 1e-6 || all <= step && engine.crosses(all) <= finest)) slips = false;
                if (slips) { step = (float) Math.max(step, all); wide = Math.max(engine.crosses(step), Math.min(wide, engine.crosses(1.3 * step))); engine.law.finest = Math.max(finest, wide); } else wide = 0;
            }
            if (crosses) { step = (float) (over[k] * stretch); engine.then = (float) (over[Math.min(k + 1, over.length - 1)] * stretch); engine.law.finest = Math.max(engine.law.finest, engine.crosses(step)); }
            else if (k > 0 && !EXACT && (!past && seen && (k + 1) * pass.cost().last > SLOW || wall.getAsLong() - began > Load.FULL * 1e6)) break;
            if (!crosses && (!EXACT && k >= most || !Pairs.begins(now, t, lead) || whole && !Pairs.another(made, left(opened), engine.prepared()) || eases && !Pairs.affords(credit, frame, step))) break;
            credit = Math.max(credit - step, -STEP);
            MatterCalls.mark("pace"); List<Release> in = new ArrayList<>();
            // the wind of that moment: a joiner's past had its own
            Surroundings.Wind w = around.wind(level, Math.max(now - t, 0));
            engine.vast = events.stream().anyMatch(s -> s.vast && s.age(t, now) + STEP > 0); whole(t, now, step); engine.thin = thin(events, t, now); skin(t, now); hot(t, now); engine.law.windX = (float) w.x(); engine.law.windZ = (float) w.z(); engine.law.stirred = (float) w.stirred();
            // of very many the engine may have no place for all: who had to wait goes first, and gives at once what it owes
            List<Event> all = events; if (waiting || events.stream().anyMatch(Event::leads)) { all = new ArrayList<>(events); all.sort(java.util.Comparator.comparingDouble(s -> turn(s.leads(), s.given, s.due, s.age(t, now)))); }
            vents.clear(); int places = engine.places(), fresh = 0; waiting = false; long first = 0;
            for (Event s : all) {
                double age = s.age(t, now), until = age + step;
                if (until <= 0) continue;
                if (Double.isNaN(s.given)) {
                    // where many begin at once, what surrounds each takes its time: some begin a step later, and give at once what they owe
                    if (first == 0) first = wall.getAsLong();
                    if (!EXACT && !past && waits(s.leads(), fresh++, wall.getAsLong() - first)) { if (Double.isNaN(s.due)) s.due = age; waiting = true; continue; }
                    MatterCalls.mark("events"); double met = Double.isNaN(s.due) ? age : Math.min(s.due, age); double swept = s.cleared(now); s.given = Math.max(past && !missed(s.source, s.burning != null, met) ? 0 : from(met), swept); s.begun = now; s.lag = past ? 0 : Math.clamp(s.age(now, now), 0, 1); blocks.stands(s.at.x - originX, s.at.y, s.at.z - originZ, s.ground); MatterCalls.mark("stands"); room(s, age, t); MatterCalls.mark("rooms");
                    Front wave = s.source.wave(); Vec3 way = Vec3.ZERO;
                    if (wave != null && met >= wave.end()) { if (wave.sweeps() && (s.wide || !inside(s, age, t))) takes(s, wave, age, t).unseen(wave, s.at.x - originX, from(s, age, t), s.at.z - originZ); wave = s.left == null || swept > 0 ? null : s.left.apply(met); if (wave != null && !wave.gives(Front.SEEN)) wave = null; if (wave != null) way = carried(level, met); }
                    if (wave != null && (s.wide || !inside(s, age, t))) s.wave = engine.wave(wave, (float) (s.at.x + way.x - originX), from(s, age, t), (float) (s.at.z + way.z - originZ), s.given, s.seed, takes(s, wave, age, t));
                }
                // the server breaks the walls some ticks after the burst: then the wave is out, and what it has missed comes at once
                else if (s.wave == null && !s.wide && s.source.wave() != null && age < Math.min(LATE, s.source.wave().end()) && !inside(s, age, t)) s.wave = engine.wave(s.source.wave(), (float) (s.at.x - originX), from(s, age, t), (float) (s.at.z - originZ), 0, s.seed, takes(s, s.source.wave(), age, t));
                // neither a clock that waits for the server nor a stall of the game loses or repeats anything
                if (until <= s.given) { if (s.wave != null) engine.wave(s.wave, s.given, step); continue; }
                // what is born over a stretch of land is not held by one house; all else stays on its side of the walls
                // a burst begins with a whole step: begun in the middle of one, beside other smoke, its first gas came over the step's whole length, threw half as hard, and a Grad lay as a heap
                double reached = until; if (s.sudden && s.given == 0) until = Math.max(until, step);
                double x = s.at.x - originX, z = s.at.z - originZ; List<Release> of = new ArrayList<>();
                for (Emitter e : s.source.emitters()) {
                    Release r = s.burning == null ? Release.of(e, x, s.at.y, z, s.given, until) : Release.of(e, x, s.at.y, z, ahead(s.burning, s.given, s.age(now, now)), ahead(s.burning, until, s.age(now, now)), until - s.given);
                    if (r == null) continue;
                    if (s.aside) r = r.giving(); of.add(s.steady ? r.aged() : r.aged((float) age));
                }
                if (s.wave != null) engine.wave(s.wave, reached, step);
                // before its walls have gone there is no place for a great burst: it waits as one for which the step has none, and then gives at once what it owes
                double room = !s.sudden || s.wide || of.isEmpty() ? 1 : Release.room(blocks, x, s.at.y, z, s.source.released(0, until));
                if (room < 1) { if (age < Release.OPENS) continue; if (Double.isNaN(s.filled)) s.filled = s.given; Amounts ever = s.source.released(0, s.source.end()); double held = Release.rest(Release.room(blocks, x, s.at.y, z, ever), ever, s.source.released(0, s.filled)); of.replaceAll(r -> r.times(held)); }
                if (!fits(in.size(), of.size(), places)) { waiting = true; continue; }
                if (!s.wide) { MatterCalls.mark("events"); if (!of.isEmpty() || s.pent > Release.NONE) s.pent = Release.indoors(of, blocks, lies(s, age, t), x, s.at.y, z, s.pent, step, vents); MatterCalls.mark("indoors"); }
                if (!of.isEmpty() || s.wave != null) engine.gave(s.fades);
                in.addAll(of);
                s.given = until;
            }
            long before = EXACT ? System.nanoTime() : 0;
            rooms(t, now, eye, in, step); MatterCalls.mark("events"); solids(now, engine.end() + step); begunAt = now; working = true; engine.begin(step, in); unbegun = false; for (Event s : events) if (s.vast && Double.isNaN(s.shows) && s.given > 0) s.shows = engine.end(); if (engine.handed()) pass.cost().hand(); MatterCalls.mark("begin"); if (EXACT || past || crosses && plain) engine.work(1); else if (crosses) engine.parts(() -> load.more(began)); if (crosses) across = k + 1;
            if (!EXACT && (past || crosses && across < over.length) && (engine.busy() || !load.more(began))) break;
            if (single && !crosses) break;
            if (EXACT) { org.lwjgl.opengl.GL11.glFinish(); LOG.info("[matter] step to {} of {}: events {}, the first {} s old, {} ms, bricks {}, cells kept {} times coarser over {}, aside {}, speed {}, of matter {}, divergence {}, broken {}", engine.end(), now - start, events.size(), events.isEmpty() ? "-" : (float) events.getFirst().age(t, now), (System.nanoTime() - before) / 1_000_000, java.util.Arrays.toString(engine.bricksByLevel()), engine.tight(), engine.law.angle, engine.giving(), engine.topSpeed, engine.race, engine.worstDivergence, engine.broken); }
        }
        if (crosses) { boolean done = across == over.length && !engine.busy(); if (around.watched()) around.told(done ? "gap crossed" : "gap goes on", Arrays.stream(over).sum(), engine.steps - stepped, "s the clock leapt, steps in this frame"); engine.wait = EXACT; if (!engine.busy()) { engine.law.finest = pass.cost().rare() ? 1 : 0; engine.then = 0; } if (done) { over = NONE; slips = !plain && across < strides; } }
        if (over == NONE) taken = step; caught = now - start - engine.end() < 3 * STEP;
        MatterCalls.mark(null); blocks.read(); MatterCalls.mark("blocks");
        // blocks that went since the step began may be read before its later parts: the bodies they are now stand there from then on
        if (!past && bodies.stream().anyMatch(b -> b.held == null)) solids(now, engine.end());
        // the works of a step are shared by the frames until the next one is due; the matter moves on with its velocity meanwhile
        if (crosses && !plain) engine.slice = 0; else if (whole) through(opened); else {
            engine.slice = single ? Math.max((blinds(now) ? blind : (long) Math.min(SLICE * (1 + behind / STEP), 2 * SLICE)) + 1_000_000 - (wall.getAsLong() - opened), 1_000_000) : 0; engine.work(eases ? Pairs.eased(now, frame, begunAt, taken) : single && slips ? 2 * (now + frame - begunAt) / taken : single ? Pairs.worked(now, frame, begunAt, start + engine.end() - step) : 1); engine.slice = 0;
        }
        // a cloud's first step is late by nature: whole in the burst's own frame it would hold that up
        if (single && !eases && !slips && (!crosses || plain) && engine.picture.lit() && !engine.preparing() && Pairs.hurries(late, STEP)) engine.work(1);
        if (working && !engine.busy()) { spell = now - begunAt + Math.min(frame, 1.5 * pace); working = false; }
        if (!EXACT) load.sent();
        if (seen) showed(now);
        if (over != NONE) return;
        double real = now - start; if (crosses && !plain || !seen) { before = engine.picture.to(); slowly = false; } else slowly = !EXACT && !past && (eases || slips && !slipped || slowly);
        moment = slowly ? Pairs.shown(moment, real, engine.picture.to() == before ? Double.NaN : engine.picture.to(), 2 * taken, frame) : real; slowly &= eases || moment < real - 1e-6;
        if (!past) drop(s -> !Double.isNaN(s.given) && s.over(s.given) && s.pent <= Release.NONE && (s.place == null || grown.add(s.place)));      // the past may begin again
        idle = events.isEmpty() && engine.bricksInUse() == 0 && !engine.busy();
        if (idle) { grown.clear(); rooms.clear(); engine.unroom(); engine.picture.grains.close(); blocks.clean(); engine.grid.forget(); ClientGas.close(); }       // no frame comes to free the blocks it read
    }
}
