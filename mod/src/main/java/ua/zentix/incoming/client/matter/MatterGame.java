package ua.zentix.incoming.client.matter;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.matter.source.Breach;
import ua.zentix.incoming.client.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Buried;
import ua.zentix.incoming.client.matter.blocks.ClientGas;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Collapse;
import ua.zentix.incoming.client.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.GroundWave;
import ua.zentix.incoming.client.matter.source.Jets;
import ua.zentix.incoming.client.matter.source.MatterSource;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.client.matter.source.Shape;
import ua.zentix.incoming.client.matter.source.WaterBurst;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.util.Wind;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleFunction;
import java.util.function.DoubleSupplier;
import java.util.function.DoubleUnaryOperator;

/**
 * The engine in the game: its place in the world, its clock and the events that feed it. It draws the
 * smoke and dust of every conventional event, and of a detonation the ground dust of its wave, its breaches and the haze of its fire zone.
 * Render thread.
 */
public final class MatterGame {
    private MatterGame() {}

    /** Seconds of one step of the flow while a strike is early; afterwards the air is slow enough for two of them at once. */
    static final float STEP = .05f;
    /** Seconds in which a cloud gets its shape: in double steps from the start it ends 18 % lower, from 2 s on within 1 % (lab, 15 s); from here on
     * a double step does not show between frames beside the cloud either. */
    static final double EARLY = 4;

    /** Whether something of this age, s, needs the short steps; {@code wave}: when its blast wave ends. */
    static boolean early(double age, double wave) { return age > -2 * STEP && age < Math.max(EARLY, wave); }
    /**
     * Seconds of one step while a strike inside a building throws its matter. In a room of 9 m a whole step takes more out of a cell than it
     * holds, and the solver makes up the difference: 12 % too much soot for Grad, 26 % for a Shahed-136; in halves all stay within 0.6 % (lab,
     * scene cell).
     */
    static float indoors(double age) { return age > -STEP && age < BIRTH ? STEP / 2 : STEP; }
    /** Age by which the throw of a charge has slowed down, s. */
    private static final double BIRTH = .3;
    /** Steps a frame may take before the clock lets the past go. */
    private static final int MOST = 3;
    /** A cloud older than this is not brought back for a joiner, s. */
    private static final double PAST = 600;
    /** What an event this late or less has missed, s, comes out at once: a crater's whole throw. Matter much older has another place by now. */
    private static final double LATE = 2;
    /** The past of the events a joiner got is still being run through. */
    private static boolean past;
    static boolean past() { return past; }
    /** World wind near the ground over the wind of its height (est.). */
    private static final double WIND = .45;
    /** Share of the matter shown: 0 while the past runs, then up over a second. */
    static float shown;
    private static double lastNow;
    /** Seconds since the frame before. */
    private static double frame;
    /** Checks: every step is taken and waited for, however slow the frame. */
    private static final boolean EXACT = Boolean.getBoolean("incoming.matter.exact");

    private static final class Strike {
        final MatterSource source; final @Nullable CloudModel model; final Vec3 at; final double ground; final long born, seed; final ClientLevel level = Minecraft.getInstance().level;
        /** Age now, s, where the event has a clock of its own (a detonation's follows the server's); NaN when it has forgotten it. */
        @Nullable DoubleSupplier clock;
        /** The detonation whose clock it is. */
        int detonation;
        /** The fires' own clock by that age, s (they burn by the world's day); null: the same. */
        @Nullable DoubleUnaryOperator burning;
        /** What is left at an age of a wave nobody here saw; null: nothing. */
        @Nullable DoubleFunction<GroundWave> left;
        /** Age up to which its matter was given, s; NaN before the first step. */
        double given = Double.NaN;
        @Nullable Object wave;
        /** Gas shut in by the walls round it, m³. */
        double pent;
        /** Dust of masonry a wave broke. */
        boolean breach;
        Strike(MatterSource source, @Nullable CloudModel model, Vec3 at, double ground, long born, long seed) { this.source = source; this.model = model; this.at = at; this.ground = ground; this.born = born; this.seed = seed; }

        void by(int id) { detonation = id; clock = () -> ClientNuclear.age(id); }

        /** Nothing more comes of it once the matter up to age {@code age} is given. */
        boolean over(double age) { return !((burning == null ? age : burning.applyAsDouble(age)) <= source.end()) && !(model != null && age < model.fireSeconds); }

        /** Age at {@code t} of the air's clock, which stands at {@code now}, s. */
        double age(double t, double now) { double own = clock == null ? Double.NaN : clock.getAsDouble(); return Double.isNaN(own) ? t - born / 20. : own - (now - t); }
    }

    /** From here on, or in a raid, a crater's soil goes in fewer streams: a stream is thinner than a cell there. */
    private static final double FAR = 400;
    /** Strikes within the last two seconds that make a raid. */
    private static final int RAID = 6;

    private static final List<Strike> STRIKES = new ArrayList<>();
    /** Detonations the engine has already: a sync names them again. */
    private static final Map<Integer, ClientLevel> NUCLEAR = new HashMap<>();
    static @Nullable MatterEngine engine;
    /** The setting's when the engine was made; a new one is taken when the air is clean. */
    private static int bricks;
    private static @Nullable GameBlocks blocks;
    private static @Nullable ClientLevel world;
    static int originX, originZ;
    /** Air clock at the engine's time 0, s. */
    private static double start;
    /** Nothing was left to happen after the last step: the clock may start again at the next event. */
    private static boolean idle = true;

    private static void add(MatterSource s, Vec3 at, double ground, long late, long seed) { add(s, null, at, ground, late, seed); }

    /** An event at {@code at} over ground of height {@code ground}, {@code late} ticks old already; {@code model} knows its fireball, null: none. */
    private static void add(MatterSource s, @Nullable CloudModel model, Vec3 at, double ground, long late, long seed) {
        if (wasNone || MatterPass.failed() || s.emitters().isEmpty() && s.wave() == null) return;
        // frames may not be drawn for long: what is over by now is not kept for them
        double now = BlastTime.ticks() / 20.; STRIKES.removeIf(o -> o.burning == null && o.left == null ? now - o.born / 20. > o.source.end() + PAST : !ClientNuclear.knows(o.detonation));
        ClientGas.datum(ground);
        STRIKES.add(new Strike(s, model, at, ground, BlastTime.ticks() - late, seed));
    }

    /** The ground's kind: turf where the client sees grass on it. */
    private static Ground ground(GroundMaterial material, Vec3 at, double y) {
        Ground g = GameBlocks.kind(material); ClientLevel level = Minecraft.getInstance().level;
        return g == Ground.SOIL && level != null && GameBlocks.kind(level.getBlockState(BlockPos.containing(at.x, y - .5, at.z))) == Ground.TURF ? Ground.TURF : g;
    }

    /**
     * A charge going off at the point, the ground under it at {@code ground}; {@code axis}: the weapon's way, null unknown;
     * {@code depth}, {@code water}: of the charge under water and of the water, m; {@code model} knows its fireball.
     */
    public static void strike(BlastSource source, CloudModel model, GroundMaterial material, Vec3 at, double ground, @Nullable Vec3 axis, double depth, double water, long late, long seed) {
        Ground g = ground(material, at, ground);
        Vec3 v = axis == null || source.weapon() == null || source.fuelKg() <= 0 ? Vec3.ZERO : axis.normalize().scale(source.weapon().spec().airframe().diveSpeed() * 20);
        Charge c = new Charge(source.chargeKg(), source.explosive().freeCarbon(), source.fuel(), source.fuelKg());
        long born = BlastTime.ticks() - late; int raid = 0; for (Strike s : STRIKES) if (s.source.wave() != null && born >= s.born && born - s.born < 40) raid++;
        boolean few = raid >= RAID || at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > FAR;
        if (g == Ground.WATER) add(WaterBurst.of(c, depth, water, v.x, v.z, seed), model, new Vec3(at.x, ground, at.z), ground, late, seed);
        else add(Burst.of(c, g, at.y - ground, v.x, v.y, v.z, few, seed), model, at, ground, late, seed);
    }

    /** A bomb going off under the ground and breaking out of it at {@code top}. */
    public static void buried(BuriedBlast law, CloudModel model, double freeCarbon, GroundMaterial material, Vec3 top, double bore, long late, long seed) {
        Ground g = ground(material, top, top.y);
        add(g == Ground.WATER ? column(law.airCharge(bore), freeCarbon, seed) : Buried.of(law, freeCarbon, g, bore, seed), model, top, top.y, late, seed);
    }

    /** The jolt of a bomb the ground held in; its gas and the hollow it leaves are events of their own. */
    public static void jolt(BuriedBlast law, GroundMaterial material, Vec3 top, long late, long seed) {
        add(Buried.jolt(law, ground(material, top, top.y), seed), top, top.y, late, seed);
    }

    /** Water thrown by the part {@code kg} TNT of a bomb's charge that reaches it from the ground below. */
    private static MatterSource column(double kg, double freeCarbon, long seed) { return WaterBurst.of(Charge.bare(kg, freeCarbon), 0, 0, 0, 0, seed); }

    /** Gas of a bomb held in the ground leaving through its bore, as strong in the air as {@code airKg} TNT. */
    public static void vent(BuriedBlast law, double airKg, double freeCarbon, GroundMaterial material, Vec3 at, double bore, long late, long seed) {
        Ground g = ground(material, at, at.y);
        add(g == Ground.WATER ? column(airKg, freeCarbon, seed) : Buried.vented(law, freeCarbon, g, bore, seed), at, at.y, late, seed);
    }

    /** {@code volume} m³ coming down {@code fall} m; 0: the ground sinking into a hollow of that volume. */
    public static void collapse(GroundMaterial material, Vec3 at, double volume, double fall, long late, long seed) {
        double r = Math.cbrt(3 * volume / (4 * Math.PI));
        add(Collapse.of(ground(material, at, at.y), volume, fall > 0 ? fall : r, r, seed), at, at.y, late, seed);
    }

    /** A body entering the ground through a hole of radius {@code r}. */
    public static void entry(GroundMaterial material, Vec3 at, double volume, double r, long late, long seed) {
        add(Burst.thrown(ground(material, at, at.y), volume, r, seed), at, at.y, late, seed);
    }

    /** {@code seconds} of a fire on the ground, begun {@code late} ticks ago. */
    public static void fire(double watts, double sootPerJoule, double radius, double x, double y, double z, double seconds, long late) {
        add(Fires.burning(watts, sootPerJoule, radius, seconds, 7), new Vec3(x, y, z), y, late, 7);
    }

    /** A nuclear detonation: the haze blanket of its wave and of its fires, by its own clock. The mushroom is not the engine's yet. */
    public static void nuclear(ClientNuclear.Active a) {
        Detonation d = a.d;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == NUCLEAR.put(d.id(), level)) return;
        Vec3 at = new Vec3(d.burst().x, d.groundY(), d.burst().z); long late = a.aged();
        int before = STRIKES.size(); add(NuclearHaze.wave(d), at, d.groundY(), late, d.seed());
        if (STRIKES.size() > before) { STRIKES.getLast().by(d.id()); STRIKES.getLast().left = age -> NuclearHaze.left(d, age); }
        if (!d.fires()) return;
        before = STRIKES.size(); add(NuclearHaze.fires(PallField.parcels(d), d.scale()), at, d.groundY(), late, d.seed());
        if (STRIKES.size() > before) { STRIKES.getLast().by(d.id()); STRIKES.getLast().burning = m -> ClientNuclear.strikeAt(d.id(), m); }
    }

    /** Heaps of broken masonry giving their dust at once, at most: the nearest to the eye. */
    private static final int HEAPS = 256;

    /** Masonry broken by a detonation's wave: {@code kg} of dust from a heap of half-size {@code radius}; times are s of the detonation's age, {@code way}: of the air. */
    public static void breach(ClientNuclear.Active a, net.minecraft.world.level.block.state.BlockState wall, Vec3 at, double kg, double radius, double arrival, double phase, double wayX, double wayZ) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        List<Strike> heaps = STRIKES.stream().filter(s -> s.breach).toList();
        if (heaps.size() >= HEAPS) {
            Strike far = java.util.Collections.max(heaps, java.util.Comparator.comparingDouble(s -> s.at.distanceToSqr(eye)));
            if (far.at.distanceToSqr(eye) <= at.distanceToSqr(eye)) return;
            STRIKES.remove(far);
        }
        int before = STRIKES.size();
        add(Breach.of(GameBlocks.kind(wall), kg, radius, arrival, phase, wayX, wayZ, at.hashCode()), at, at.y, a.aged(), at.hashCode());
        if (STRIKES.size() > before) { STRIKES.getLast().by(a.d.id()); STRIKES.getLast().breach = true; }
    }

    /** A small billow blown out at once: {@code area} m² of white smoke in a ball of radius {@code r}, leaving at {@code v} m/s. */
    public static void puff(Vec3 at, double area, double r, Vec3 v, long seed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double held = 4 / 3. * Math.PI * r * r * r;
        Amounts a = Amounts.matter(0, 0, 0, area).plus(Amounts.push(held * v.x, held * v.y, held * v.z));
        add(new MatterSource(List.of(Emitter.steady(a, 0, STEP, Shape.ball(0, 0, 0, r), Ground.STONE, .5, seed)), null), at,
                ua.zentix.incoming.util.Terrain.height(level, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), 0, seed);
    }

    /** Hot smoke off a surface the flash has heated: {@code area} m² of white tar smoke and {@code joules} of heat, given at once over a patch of radius {@code r}. */
    public static void smoulder(Vec3 at, double area, double joules, double r, long seed) {
        add(new MatterSource(List.of(Emitter.steady(Amounts.matter(0, 0, 0, area).plus(Amounts.heat(joules)), 0, STEP, Shape.disc(0, 0, 0, r, 1), Ground.STONE, .5, seed)), null), at, at.y, 0, seed);
    }

    /** What a motor's jet does to the ground during one tick; {@code v}: of the nozzle, blocks a tick; {@code late}: ticks since. */
    public static void jet(Motor motor, double x, double y, double z, Vec3 v, Vec3 jet, double ground, GroundMaterial material, long late) {
        Vec3 at = new Vec3(x, ground, z);
        MatterSource s = Jets.of(motor, List.of(new Jets.Nozzle(0, -v.x, y - v.y - ground, -v.z, jet.x, jet.y, jet.z, 1), new Jets.Nozzle(.05, 0, y - ground, 0, jet.x, jet.y, jet.z, 1)),
                ground(material, at, ground), 0, motor.exitRadius(), 3);
        // the part in the air stays the trail's
        add(new MatterSource(s.emitters().stream().filter(e -> e.shape(0).kind() == Shape.Kind.DISC).toList(), null), at, ground, late, 3);
    }

    public static void reset() {
        STRIKES.clear(); NUCLEAR.clear(); shown = 1; world = null; free("reset");
    }

    /** A jump of the air's clock shorter than this is caught up in place, ticks. */
    private static final long LONG = 1200;

    /** The air is {@code ticks} older at once (a slept night): what hung in it has moved on with the wind unseen. */
    public static void jump(long ticks) { if (ticks >= LONG) again(); }

    /** Begins anew at the present age of every event, as for a joiner. */
    private static void again() {
        if (engine != null) { engine.close(); engine = null; }
        idle = true; past = false; STRIKES.removeIf(s -> s.clock != null); NUCLEAR.clear();
        for (Strike s : STRIKES) { s.given = Double.NaN; s.wave = null; s.pent = 0; }
        for (ClientNuclear.Active a : ClientNuclear.detonations()) nuclear(a);
    }

    /** Where the wind of the last {@code age} s took what hung in the air, m. */
    private static Vec3 carried(ClientLevel level, double age) {
        double x = 0, z = 0; int n = (int) Math.ceil(age / 30);
        for (int i = 0; i < n; i++) { Wind w = Wind.at(level.getGameTime() - Math.round((i + .5) * age / n * 20)); double way = w.speed() * WIND * age / n; x += w.x() * way; z += w.z() * way; }
        return new Vec3(x, 0, z);
    }

    /** Frees all the engine holds, on the card and off it; the next event makes it anew. */
    private static void free(String why) {
        boolean kept = engine != null || MatterPass.holds(); long held = MatterGl.held();
        if (engine != null) { engine.close(); engine = null; }
        blocks = null; idle = true; waited = 0; past = false; ClientGas.close(); MatterPass.release();
        if (kept) ua.zentix.incoming.Incoming.LOG.info("[matter] {}: {} MB freed, {} bytes held", why, held >> 20, MatterGl.held());
    }

    /** Seconds of clean air after which nothing of the engine is kept: the next strike then makes it anew, a hitch no salvo should pay for each round. */
    private static final long CLEAN = Long.getLong("incoming.matter.clean", 180) * 1_000_000_000L;
    private static long cleanSince;
    /** The Effects setting was OFF at the last client tick. */
    private static boolean wasNone;

    /** Every client tick, paused or not: another world's matter goes at once, all of it once the air has been clean for {@link #CLEAN}. */
    public static void tick(@Nullable ClientLevel level) {
        if (world != null && world != level) leave(level);
        STRIKES.removeIf(s -> s.level != level); NUCLEAR.values().removeIf(l -> l != level);
        boolean off = none(); if (!off) MatterPass.prepare();
        boolean back = wasNone && !off; wasNone = off;
        if (off) { STRIKES.clear(); NUCLEAR.clear(); free("effects quality is off"); } else if (back) ClientNuclear.toMatter();
        long now = System.nanoTime();
        if (wants()) cleanSince = now;
        else if ((engine != null || MatterPass.holds()) && now - cleanSince > CLEAN) free("clean air");
    }

    /** The player is in another world, null: in none; the old one's matter stays there. */
    private static void leave(@Nullable ClientLevel to) { free("another world"); world = to; }

    /** Time of the matter as the frame shows it, s: the air's clock, which stands still with the world. */
    static double shownAt() { return start + engine.time() + engine.picture.since(); }

    /** Checks: matter is there and every step of it is taken, however slow: the sandbox moves the game by frames. */
    public static boolean exact() { return EXACT && wants(); }

    /** The player wants no smoke and dust. */
    private static boolean none() { return IncomingConfig.CLIENT.effectsQuality.get() == IncomingConfig.Client.EffectsQuality.OFF; }

    /** Age of the youngest event, s; without one, for ever. */
    static double youngest() { double t = start + engine.end(), young = Double.POSITIVE_INFINITY; for (Strike s : STRIKES) young = Math.min(young, s.age(t, t)); return young; }

    static boolean wants() { return !STRIKES.isEmpty() || engine != null && engine.bricksInUse() > 0; }

    private static final double[] LIGHT = new double[4], AT = new double[3];

    /** Fireballs and flames that light the matter: a white wall at noon is 1. */
    static List<MatterPicture.Ball> lights(double exposure) {
        List<MatterPicture.Ball> out = new ArrayList<>();
        for (Strike s : STRIKES) {
            double age = start + engine.time() - s.born / 20.;
            if (s.model == null || age < 0) continue;
            float r = (float) ua.zentix.incoming.client.far.FarBlasts.held(s.model, age, AT); if (r <= 0) continue;
            s.model.emittedLight(age, LIGHT);
            out.add(new MatterPicture.Ball((float) (s.at.x + AT[0] - originX), (float) (s.ground + AT[1]), (float) (s.at.z + AT[2] - originZ), r, (float) (LIGHT[0] * exposure), (float) (LIGHT[1] * exposure), (float) (LIGHT[2] * exposure)));
        }
        ua.zentix.incoming.client.fx.FireSmoke.flames((x, y, z, r, red, green, blue) -> out.add(new MatterPicture.Ball((float) (x - originX), (float) y, (float) (z - originZ), (float) r, (float) (red * exposure), (float) (green * exposure), (float) (blue * exposure))));
        return out;
    }

    /** How long the first matter waits for the ground round the eye, s, and since when it does; 0: it does not. */
    private static final double PATIENCE = 10;
    private static double waited;

    private static boolean around(ClientLevel level, Vec3 eye) {
        int x = (int) Math.floor(eye.x) >> 4, z = (int) Math.floor(eye.z) >> 4, r = Math.max(1, Math.min(4, Minecraft.getInstance().options.getEffectiveRenderDistance() - 1));
        for (int i = -r; i <= r; i += r) for (int j = -r; j <= r; j += r) if (level.getChunkSource().getChunkNow(x + i, z + j) == null) return false;
        return true;
    }

    /** Seconds in which a cloud finds its height. Its rise depends on the size of the cells (2 m instead of 1: 18 % higher after 30 s) for as long as it goes on. With this
     * much of a joiner's past computed as the client that saw it did, its middle keeps the live height within .2 % to 300 s (with 30 s: 3 % too high at 60 s),
     * and it takes the card no longer than coarse cells, whose bricks are nearly as many. */
    static final double YOUNG = 90;

    static boolean young(double age) { return age > -2 * STEP && age < YOUNG; }

    /** Fine steps of an unseen past must run this many times faster than the clock, and no longer than this, s. */
    private static final double PACE = 3, LONGEST = 10;

    /** Whether fine steps are worth it after {@code spent} s of the clock brought the past {@code gained} s on. The first seconds, with the steps of a frame still growing, tell the pace. */
    static boolean keepsUp(double spent, double gained) { return spent < 3 || spent < LONGEST && gained >= PACE * spent; }

    /** Whether a past is let go: after half a minute it still comes on hardly faster than the clock, and no cloud would ever be shown. */
    static boolean hopeless(double spent, double gained) { return spent > 30 && gained < 2 * spent; }

    /** The card's time for a frame, ms: that long, a frame of the past gets fewer steps, below half of it one more; a frame of the live matter
     * takes a second step up to {@code SLOW}. On a slow card a frame of ten steps took minutes; 250 ms is where {@code GpuWatch} steps in. */
    private static final double FULL = 80, SLOW = 250;
    private static final int FAST = 10;
    /** Steps the next frame of the past may take. */
    private static int steps = 1;

    /** Steps a frame of the past may take after frames of {@code before} of them took the card {@code ms}; 0: not measured yet. */
    static int steps(int before, double ms) { return ms <= 0 ? before : ms > FULL ? Math.max(before / 2, 1) : ms < FULL / 2 ? Math.min(before + 1, FAST) : before; }

    /** Every event begins anew in a new engine. */
    private static void afresh() {
        engine.close(); engine = null; for (Strike s : STRIKES) { s.given = Double.NaN; s.wave = null; s.pent = 0; }
    }

    /** The clock when the unseen past began, and the engine's time then; {@code rough}: fine steps were given up for it; {@code caught}: it is as old as the world. */
    private static double pastSince, pastFrom;
    private static boolean rough, caught;

    /** The last step had no place for some of the strikes. */
    private static boolean waiting;

    /** Whether a strike that gives {@code more} sources still goes into a step that has {@code taken} of {@code places}. */
    static boolean fits(int taken, int more, int places) { return more == 0 || taken == 0 && places > 0 || taken + more <= places; }

    /** It stands in a building. */
    private static boolean inside(Strike s) { return blocks.walls(s.at.x - originX, s.at.y, s.at.z - originZ) >= MatterBlocks.INSIDE; }

    /** Age from which an event first met at {@code age} gives its matter, s. */
    static double from(double age) { return age > LATE ? age : 0; }

    /** Brings the matter to this frame's moment. */
    static void advance(ClientLevel level, Vec3 eye, float partial) {
        if (world != level) {      // another dimension: its matter stays there
            leave(level);
            if (STRIKES.isEmpty()) return;
        }
        double now = TickTime.at(BlastTime.ticks(), partial) / 20;
        // a joiner's events come over many ticks: one older than the unseen past has got to begins that past again
        if (past && engine != null && STRIKES.stream().anyMatch(s -> Double.isNaN(s.given) && s.age(start + engine.end(), now) > LATE)) {
            afresh();
        }
        // one that never catches up is let go: the events give what is left of them, as one met late does
        double spent = now - pastSince, gained = engine == null ? 0 : engine.end() - pastFrom; boolean gone = past && engine != null && !EXACT && hopeless(spent, gained);
        if (gone) { ua.zentix.incoming.Incoming.LOG.warn("[matter] the past of a cloud is let go: {} s of it in {} s", Math.round(gained), Math.round(spent)); past = false; afresh(); }
        // a joiner's events come before the ground round it does, and the last of them after the first
        if (engine == null && !gone && (ua.zentix.incoming.client.far.ClientStrikeClouds.waits() || STRIKES.stream().anyMatch(s -> s.age(now, now) > 1) && !around(level, eye))) { if (waited == 0) waited = now; if (now - waited < PATIENCE) return; }
        waited = 0;
        // never while an event waits for its first matter (a fall, a delay): it would wait for ever
        if (engine == null || idle) {
            if (engine != null && bricks != Integer.getInteger("incoming.matter.bricks", MatterCost.Level.now().bricks())) { engine.close(); engine = null; }
            originX = (int) Math.floor(eye.x / 1024) * 1024; originZ = (int) Math.floor(eye.z / 1024) * 1024;
            if (engine == null) { blocks = new GameBlocks(EXACT); bricks = Integer.getInteger("incoming.matter.bricks", MatterCost.Level.now().bricks()); engine = new MatterEngine(bricks, blocks); engine.wait = EXACT; }
            double first = now;
            for (Strike s : STRIKES) first = Math.min(first, now - s.age(now, now));
            if (gone) first = now;
            // a past begun again keeps what it has learned of the card
            if (!past) { rough = false; steps = 1; MatterPass.cost().last = 0; }
            start = Math.max(first, now - PAST) - engine.end(); past = now - first > 1; caught = false;
            pastSince = now; pastFrom = engine.end(); spent = gained = 0;
        }
        MatterCalls.mark(null); blocks.frame(level, originX, originZ, eye); MatterCalls.mark("blocks");
        engine.eye((float) (eye.x - originX), (float) eye.y, (float) (eye.z - originZ));
        // a joiner's past runs unseen, a few steps a frame; a stall of the game is let go instead
        if (past && !EXACT && !rough && !keepsUp(spent, gained)) { rough = true; ua.zentix.incoming.Incoming.LOG.info("[matter] the past of a cloud goes on in coarse cells: {} s of it in {} s", Math.round(gained * 10) / 10., Math.round(spent * 10) / 10.); }
        // judged at the end of a frame: at its beginning a slow client's past is always a frame behind
        if (past && caught) past = false;
        if (!past && now - start - engine.end() > 1 && !EXACT) start = now - engine.end() - STEP;
        engine.law.few = MatterCost.Level.now().few(); engine.law.angle = MatterPass.cost().angle(MatterCost.Level.now()); steps = steps(steps, MatterPass.cost().last); int most = past ? steps : MOST; float step;
        frame = Math.max(0, now - lastNow); shown = past ? 0 : Math.min(1, shown + (float) frame); lastNow = now;
        long began = System.nanoTime(); boolean slow = !EXACT && !past && MatterPass.cost().last > SLOW;
        for (int k = 0; ; k++) {
            double t = start + engine.end(); boolean coarse = past && (rough || STRIKES.stream().noneMatch(s -> young(s.age(t, now))));
            engine.law.finest = coarse ? 2 : 0;
            step = coarse || STRIKES.stream().noneMatch(s -> early(s.age(t, now), s.wave == null || s.source.wave() == null ? 0 : s.source.wave().end())) ? 2 * STEP : STEP;
            if (step == STEP) for (Strike s : STRIKES) if (s.model != null && s.clock == null && indoors(s.age(t, now)) < step && inside(s)) step = STEP / 2;
            if (k > 0 && (slow || !EXACT && System.nanoTime() - began > FULL * 1e6)) break;
            if (!EXACT && k >= most || t + step > now + 1e-6) break;
            List<Release> in = new ArrayList<>();
            // the wind of that moment: a joiner's past had its own
            Wind w = Wind.at(level.getGameTime() - Math.round((now - t) * 20));
            engine.law.windX = (float) (w.x() * w.speed() * WIND); engine.law.windZ = (float) (w.z() * w.speed() * WIND);
            // the wind's ground is the last one's that gives, whoever waits
            for (Strike s : STRIKES) { double until = s.age(t, now) + step; if (until > 0 && !(until <= s.given)) engine.law.ground = (float) s.ground; }
            // in a raid the engine may have no place for them all: who had to wait goes first, and gives at once what it owes
            List<Strike> all = STRIKES; if (waiting) { all = new ArrayList<>(STRIKES); all.sort(java.util.Comparator.comparingDouble(s -> Double.isNaN(s.given) ? 0 : s.given - s.age(t, now))); }
            int places = engine.places(); waiting = false;
            for (Strike s : all) {
                double age = s.age(t, now), until = age + step;
                if (until <= 0) continue;
                if (Double.isNaN(s.given)) {
                    s.given = from(age); blocks.stands(s.at.x - originX, s.at.y, s.at.z - originZ, s.ground);
                    GroundWave wave = s.source.wave(); Vec3 way = Vec3.ZERO;
                    if (wave != null && age >= wave.end()) { wave = s.left == null ? null : s.left.apply(age); if (wave != null && !wave.gives(Waves.SEEN)) wave = null; if (wave != null) way = carried(level, age); }
                    if (wave != null && (s.clock != null || !inside(s))) s.wave = engine.wave(wave, (float) (s.at.x + way.x - originX), (float) (s.at.z + way.z - originZ), s.given, s.seed);
                }
                // the server breaks the walls some ticks after the burst: then the wave is out, and what it has missed comes at once
                else if (s.wave == null && s.clock == null && s.source.wave() != null && age < Math.min(LATE, s.source.wave().end()) && !inside(s)) s.wave = engine.wave(s.source.wave(), (float) (s.at.x - originX), (float) (s.at.z - originZ), 0, s.seed);
                // neither a clock that waits for the server nor a stall of the game loses or repeats anything
                if (until <= s.given) { if (s.wave != null) engine.wave(s.wave, s.given, step); continue; }
                // a detonation's matter is born over kilometres, by its own laws; what a strike throws stays on its side of the walls
                double x = s.at.x - originX, z = s.at.z - originZ; List<Release> of = new ArrayList<>();
                for (Emitter e : s.source.emitters()) {
                    Release r = s.burning == null ? Release.of(e, x, s.at.y, z, s.given, until) : Release.of(e, x, s.at.y, z, s.burning.applyAsDouble(s.given), s.burning.applyAsDouble(until), until - s.given);
                    if (r != null) of.add(r);
                }
                if (s.wave != null) engine.wave(s.wave, until, step);
                if (!fits(in.size(), of.size(), places)) { waiting = true; continue; }
                if (s.clock == null) s.pent = Release.indoors(of, blocks, x, s.at.y, z, s.pent);
                in.addAll(of);
                s.given = until;
            }
            long before = EXACT ? System.nanoTime() : 0;
            engine.begin(step, in); if (EXACT || past) engine.work(1);
            if (EXACT) { org.lwjgl.opengl.GL11.glFinish(); ua.zentix.incoming.Incoming.LOG.info("[matter] step to {} of {}: {} ms, {} bricks", engine.end(), now - start, (System.nanoTime() - before) / 1_000_000, engine.bricksInUse()); }
        }
        caught = now - start - engine.end() < 3 * STEP;
        MatterCalls.mark(null); blocks.read(); MatterCalls.mark("blocks");
        // the works of a step are shared by the frames until the next one is due; the matter moves on with its velocity meanwhile
        engine.work((now - start - engine.end() + frame) / step);
        engine.picture.since(past ? 0 : (float) Math.clamp(now - start - engine.time(), 0, 2 * step));
        if (!past) STRIKES.removeIf(s -> !Double.isNaN(s.given) && s.over(s.given));      // the past may begin again
        idle = STRIKES.isEmpty() && engine.bricksInUse() == 0;
        if (idle) { blocks.clean(); engine.grid.forget(); ClientGas.close(); }       // no frame comes to free the blocks it read
    }
}
