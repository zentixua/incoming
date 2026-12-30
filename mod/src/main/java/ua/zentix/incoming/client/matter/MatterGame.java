package ua.zentix.incoming.client.matter;

import ua.zentix.base.api.SiteAir;
import ua.zentix.matter.Matter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.base.api.Sightline;
import ua.zentix.blast.client.BlastClient;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarTerrain;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.matter.source.Amounts;
import ua.zentix.incoming.client.matter.source.Breach;
import ua.zentix.incoming.client.matter.source.Buried;
import ua.zentix.incoming.client.matter.source.Burst;
import ua.zentix.incoming.client.matter.source.Charge;
import ua.zentix.incoming.client.matter.source.Collapse;
import ua.zentix.matter.source.Emitter;
import ua.zentix.incoming.client.matter.source.Fires;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Jets;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.NukeBall;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.IcbmArrival;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.scene.Scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import ua.zentix.matter.source.Cause;
import ua.zentix.matter.source.Dust;
import ua.zentix.base.api.DustTop;
import java.util.List;
import java.util.Map;

/**
 * Our events for the matter engine: every strike, buried bomb, collapse, fire, launch and detonation as a source of smoke and dust, and what
 * only we know of it: its fireball's light, the detonation's clock. Render thread.
 */
public final class MatterGame {
    private MatterGame() {}

    static {
        // before the engine's classes read them: the switches by the names they had as ours
        for (String s : new String[]{"exact", "bricks", "clean", "calls", "unmapped"}) {
            String old = System.getProperty("incoming.matter." + s); if (old != null && System.getProperty("matter." + s) == null) System.setProperty("matter." + s, old);
        }
    }

    private static final org.slf4j.Logger LOG = com.mojang.logging.LogUtils.getLogger();
    private static final OurSurroundings OURS = new OurSurroundings();
    public static final Matter MATTER = new Matter(OURS);

    /** The last of the game's loading: the smoke's programs, behind its bar. A driver that meets them anew, after an installation, an update of the mod or its own, needs seconds, which would else stop the picture in the world. */
    public static java.util.concurrent.CompletableFuture<Void> loaded(net.minecraft.server.packs.resources.PreparableReloadListener.PreparationBarrier barrier, net.minecraft.server.packs.resources.ResourceManager resources,
            net.minecraft.util.profiling.ProfilerFiller prepares, net.minecraft.util.profiling.ProfilerFiller applies, java.util.concurrent.Executor background, java.util.concurrent.Executor game) {
        return barrier.wait(net.minecraft.util.Unit.INSTANCE).thenComposeAsync(u -> {
            var all = MATTER.loaded();
            // a driver that knows them needs a second or less, and there is nothing to tell
            java.util.concurrent.CompletableFuture.delayedExecutor(2, java.util.concurrent.TimeUnit.SECONDS, Minecraft.getInstance()).execute(() -> {
                if (all.isDone()) return;
                ua.zentix.incoming.Incoming.LOG.info("The game's loading waits for the smoke's programs, once after an update");
                // the loading screen's font has Latin letters only, and its smallest window room for some 50
                var bar = net.neoforged.fml.loading.progress.StartupNotificationManager.addProgressBar("Incoming: preparing smoke, once after an update", 0); all.thenRun(bar::complete);
            });
            return all;
        }, game);
    }

    /**
     * Effects were OFF as the game loaded, so nothing of the smoke was made, and now they are on: its programs are made behind the game's own loading screen, as at a start. In the world's ticks a driver that
     * holds the thread for each of them would stop the picture for seconds.
     */
    private static void behindScreen() {
        Minecraft mc = Minecraft.getInstance();
        var all = MATTER.loaded();
        // a driver that knows them is done at once, and the screen would stand for its own fading alone
        java.util.concurrent.CompletableFuture.delayedExecutor(300, java.util.concurrent.TimeUnit.MILLISECONDS, mc).execute(() -> {
            if (all.isDone() || mc.getOverlay() != null) return;
            LOG.info("Effects are on: the smoke's programs are made behind the loading screen");
            mc.setOverlay(new net.minecraft.client.gui.screens.LoadingOverlay(mc, new net.minecraft.server.packs.resources.ReloadInstance() {
                @Override public java.util.concurrent.CompletableFuture<?> done() { return all; }
                @Override public float getActualProgress() { return all.isDone() ? 1 : 0; }
            }, failed -> {}, true));
        });
    }

    /** The libraries' parts put their matter into this engine, never into a second one. */
    public static void share() {
        ua.zentix.scene.view.FxViews.keep(ua.zentix.incoming.client.fx.layer.LayerView::new);
        BlastClient.fires(MatterGame::ordinary);
        // trails too thin for the engine
        Scene.cleared(() -> { ua.zentix.incoming.client.fx.smoke.ThinSmoke.reset(); ua.zentix.incoming.client.far.FarFlightView.clearTrails(); });
        Scene.host(new Scene.Host() {
            @Override public Matter matter() { return MATTER; }
            @Override public double now() { return OURS.now(0); }
            @Override public Map<Dust, Scene.Lies> grounds() { return Ground.LIES; }
            @Override public Sightline.Heights heights(ClientLevel level) { return FarTerrain.of(level); }
        });
    }

    /** Seconds in which what is thrown at once leaves. */
    private static final double TICK = .05;
    /** Detonations the engine has already: a sync names them again. */
    private static final Map<Integer, ClientLevel> NUCLEAR = new HashMap<>();
    /** Haze of a detonation's wave and fires: it lasts as long as the detonation is known. */
    /** @param lit the burst's game time where it is the smoke of its fires; never: the dust of its wave */
    private record Haze(int id, Matter.Event event, long lit) {}
    private static final List<Haze> HAZE = new ArrayList<>();
    /** All that detonations gave. */
    private static final List<Matter.Event> DETONATED = new ArrayList<>();
    /** The clouds of detonations something may still come of, by the detonation. */
    private static final Map<Integer, Matter.Event> CLOUDS = new HashMap<>();

    /** Share of detonation {@code id}'s cloud in the picture ({@link Matter.Event#seen}). */
    public static double cloud(int id) { Matter.Event e = CLOUDS.get(id); return e == null ? 1 : e.seen(); }

    /** Whether some detonation's cloud is still on its way through its past, with no ball any more that fills its place. */
    static boolean empty() {
        if (MATTER.failed()) return false;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) if (CLOUDS.get(a.d.id()) instanceof Matter.Event e && e.late() && !NukeBall.fills(a.d, ClientNuclear.age(a.d.id()))) return true;
        return false;
    }

    /** An event at {@code at} over ground of height {@code ground}, {@code late} ticks old already. */
    private static Matter.Event add(Cause cause, MatterSource s, Vec3 at, double ground, long late, long seed) { return add(cause, s, at, ground, late, seed, false); }

    /** {@code kept}: drawn with Effects quality OFF too. */
    private static Matter.Event add(Cause cause, MatterSource s, Vec3 at, double ground, long late, long seed, boolean kept) {
        HAZE.removeIf(h -> { if (ClientNuclear.knows(h.id)) return false; h.event.stop(); return true; });
        double born = (BlastTime.ticks() - late) / 20.; return (kept ? MATTER.keep(s, at, ground, born, seed) : MATTER.add(s, at, ground, born, seed)).by(cause);
    }

    /** A strike's charge goes off at once, lit by its fireball. One the lab can repeat is said in the log; those of a raid are not, nor any the engine does not take. */
    private static void burst(Struck of, CloudModel model, Vec3 at, double ground, long late) {
        struck = BlastTime.ticks() - late; ClientLevel level = Minecraft.getInstance().level;
        of.give((s, where, over, seed, kept) -> add(of.ground() == Ground.WATER ? Cause.WATER : Cause.CHARGE, s, where, over, late, seed), at, ground, model);
        if (MATTER.events().isEmpty() || MATTER.events().size() >= 8 || level == null) return; int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        LOG.info("[matter] in the lab: tools/matter_lab/run.sh strike <out> {}", of.words(at, ground, OurLand.most((dx, dz) -> OurLand.surface(level, x + dx, z + dz)), ua.zentix.base.api.Wind.at(level.getGameTime()), Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()));
    }

    /** Tick of the last strike: a fire that burns beside it is told of from there. */
    private static long struck;

    /** Explosions that are no strikes burn in the same picture as strikes ({@link FarBlasts#ordinary}). */
    public static Matter.Glow ordinary(ClientLevel level, Vec3 at, double kg, double high, boolean water, double age, long seed) {
        return new Struck.Fireball(FarBlasts.ordinary(level, at, kg, high, water, age, seed));
    }

    /** How far the ground at height {@code y} lies open round the place, m ({@link OurLand#open}); under a roof the engine itself looks along the walls. */
    private static double open(Vec3 at, double y) {
        ClientLevel level = Minecraft.getInstance().level; if (level == null) return Double.POSITIVE_INFINITY;
        int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        return OurLand.open((dx, dz) -> { var c = level.getChunkSource().getChunkNow(x + dx >> 4, z + dz >> 4); return c == null ? 0 : DustTop.top(c, x + dx, z + dz) + 1 - y; });
    }

    /** Earth over a buried bomb is turf where grass grows on the land round it: the block under the point is the bomb's own hole. */
    private static Ground over(GroundMaterial material, Vec3 at) {
        Ground g = OurLand.ground(material); ClientLevel level = Minecraft.getInstance().level;
        int x = (int) Math.floor(at.x), z = (int) Math.floor(at.z);
        return material == GroundMaterial.DIRT && level != null && OurLand.grown((dx, dz) -> OurLand.surface(level, x + dx, z + dz) == Ground.TURF) ? Ground.TURF : g;
    }

    /**
     * A charge going off at the point, the ground under it at {@code ground}; {@code axis}: the weapon's way, null unknown;
     * {@code depth}, {@code water}: of the charge under water and of the water, m; {@code model} knows its fireball.
     */
    public static void strike(BlastSource source, CloudModel model, GroundMaterial material, Vec3 at, double ground, @Nullable Vec3 axis, double depth, double water, long late, long seed) {
        Ground g = OurLand.ground(material);
        double born = (BlastTime.ticks() - late) / 20.; boolean few = Struck.few(MATTER, born, at, Minecraft.getInstance().gameRenderer.getMainCamera().getPosition());
        burst(new Struck(source, null, g, at.y - ground, Struck.way(source, axis), few, g == Ground.WATER ? Double.POSITIVE_INFINITY : open(at, ground), depth, water, g != Ground.WATER && soaked(at), seed), model, at, ground, late);
    }

    /** The wave of a charge lifts nothing off ground the rain has soaked. */
    private static boolean soaked(Vec3 at) { ClientLevel level = Minecraft.getInstance().level; return level != null && Scene.soaked(level, at); }

    /**
     * The laws of a cloud and of what a strike throws up, run in the background at world entry: Java runs a method slowly until it has run it many
     * times, and the first strike of a session would stop the picture as it lands.
     */
    public static double warm() {
        double sum = 0; long until = System.nanoTime() + 1_500_000_000L;
        for (int i = 60; i >= 0; i = i > 0 && System.nanoTime() > until ? 0 : i - 1) for (WeaponType w : WeaponType.values()) {
            BlastSource s = BlastSource.of(w, false); if (i > 0) s = new BlastSource(w, s.chargeKg() * (1 + .003 * i), s.fuelKg(), true, false);
            if (!(s.chargeKg() > 0) || s.chargeKg() > 2000) continue;
            CloudModel m = new CloudModel(s, SiteAir.STANDARD);
            Burst.of(new Charge(s.chargeKg(), s.explosive().freeCarbon(), s.fuel(), s.fuelKg()), Ground.TURF, 0, 0, -100, 0, i);
            if (i % 8 == 0) Burst.inWater(new Charge(s.chargeKg(), s.explosive().freeCarbon(), s.fuel(), s.fuelKg()), 2, 20, 0, 0, i % 16 == 0, i);
            sum += m.fireSeconds;
            // the line of the log is said in the frame of the impact
            if (i % 8 == 0) sum += new Struck(s, null, Ground.TURF, 0, Vec3.ZERO, false, 0, 0, 0, false, i).words(Vec3.ZERO, 0, OurLand.most((x, z) -> Ground.TURF), ua.zentix.base.api.Wind.at(i), Vec3.ZERO).length();
        }
        return sum;
    }

    /** A bomb going off under the ground and breaking out of it at {@code top}. */
    public static void buried(BuriedBlast law, BlastSource source, CloudModel model, GroundMaterial material, Vec3 top, long late, long seed) {
        Ground g = over(material, top);
        burst(new Struck(source, law, g, 0, Vec3.ZERO, false, g == Ground.WATER ? Double.POSITIVE_INFINITY : open(top, top.y), 0, 0, g != Ground.WATER && soaked(top), seed), model, top, top.y, late);
    }

    /** The jolt of a bomb the ground held in; its gas and the hollow it leaves are events of their own. */
    public static void jolt(BuriedBlast law, GroundMaterial material, Vec3 top, long late, long seed) {
        add(Cause.CHARGE, Buried.jolt(law, over(material, top), seed), top, top.y, late, seed);
    }

    /** Gas of a bomb held in the ground leaving through its bore, as strong in the air as {@code airKg} TNT. */
    public static void vent(BuriedBlast law, double airKg, double freeCarbon, GroundMaterial material, Vec3 at, double bore, long late, long seed) {
        Ground g = OurLand.ground(material);
        add(g == Ground.WATER ? Cause.WATER : Cause.CHARGE, g == Ground.WATER ? Struck.column(airKg, freeCarbon, seed) : Buried.vented(law, freeCarbon, g, bore, seed), at, at.y, late, seed);
    }

    /** {@code volume} m³ coming down {@code fall} m, in a recording from before the destruction library: what falls in the world gives its dust by its own blows. */
    public static void collapse(GroundMaterial material, Vec3 at, double volume, double fall, long late, long seed) {
        add(Cause.FALL, Collapse.of(OurLand.ground(material), volume, fall, Math.cbrt(3 * volume / (4 * Math.PI)), seed), at, at.y, late, seed);
    }

    /** A body entering the ground through a hole of radius {@code r}. */
    public static void entry(GroundMaterial material, Vec3 at, double volume, double r, long late, long seed) {
        add(Cause.CHARGE, Burst.thrown(OurLand.ground(material), volume, r, seed), at, at.y, late, seed);
    }

    /** {@code seconds} of a fire on the ground, begun {@code late} ticks ago. */
    public static void fire(double watts, double sootPerJoule, double radius, double x, double y, double z, double seconds, long late) {
        Matter.Event e = add(Cause.FIRE, Fires.burning(watts, sootPerJoule, radius, seconds, 7), new Vec3(x, y, z), y, late, 7).piece();
        if (MATTER.exact()) LOG.info("[matter] in the lab beside it: fire {}:{}:{}:{}:{}:{}:{}:{}", e.born() - struck / 20., watts, sootPerJoule, radius, x, y, z, seconds);
    }

    /** A nuclear detonation: its cloud, the haze blanket of its wave and of its fires, by its own clock. */
    public static void nuclear(ClientNuclear.Active a) {
        Detonation d = a.d;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == NUCLEAR.put(d.id(), level)) return;
        long late = a.aged();
        // the sea is known by its height too, where the client has neither chunk nor map of it yet
        Detonated of = new Detonated(d, a.overWater(), a.overWater() ? Ground.WATER : OurLand.surface(level, (int) Math.floor(d.burst().x), (int) Math.floor(d.burst().z)), a.cap());
        // the ball's light by the exposure the ball itself is shown with; the engine multiplies by the view's, which knows nothing of the detonation
        Detonated.Given given = of.give((s, at, ground, seed, kept) -> by(d, add(Cause.BURST, s, at, ground, late, seed, kept)), () -> NukeLight.frameExposure() / Math.max(MatterPass.exposure, 1e-9),
                age -> NukeLight.ceiling(age) / Math.max(MatterPass.exposure, 1e-9), m -> ClientNuclear.strikeAt(d.id(), m), a::overWater);
        CLOUDS.put(d.id(), given.cloud().relieves(() -> NukeBall.fills(d, ClientNuclear.age(d.id()))));
        HAZE.add(new Haze(d.id(), given.wave(), Long.MAX_VALUE)); if (given.fires() != null) HAZE.add(new Haze(d.id(), given.fires(), d.gameTime()));
        if (MATTER.failed()) return;
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        LOG.info("[matter] in the lab: tools/matter_lab/run.sh mushroom <out> {}", of.words(eye));
    }

    /** What a detonation's fires give during the coming seconds ({@link NuclearHaze#columns}, {@link NuclearHaze#whirl}). */
    public static void columns(Detonation d, List<ua.zentix.matter.source.Emitter> fires, long seed) {
        if (!fires.isEmpty()) add(Cause.BURST, MatterSource.of(fires), new Vec3(d.burst().x, d.groundY(), d.burst().z), d.groundY(), 0, seed).wide().vast().piece();
    }

    /** It ages with the detonation, which follows the server's clock. */
    private static Matter.Event by(Detonation d, Matter.Event e) { int id = d.id(); DETONATED.add(e); return e.wide().clock(() -> ClientNuclear.age(id)); }

    private static final List<Matter.Event> BROKEN = new ArrayList<>();
    /** Heaps of broken masonry giving their dust at once, at most: the nearest to the eye. */
    private static final int HEAPS = 256;

    /** Masonry broken by a detonation's wave: {@code kg} of dust from a heap of half-size {@code radius}; times are s of the detonation's age, {@code way}: of the air. */
    public static void breach(ClientNuclear.Active a, net.minecraft.world.level.block.state.BlockState wall, Vec3 at, double kg, double radius, double arrival, double phase, double wayX, double wayZ) {
        Vec3 eye = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        BROKEN.removeIf(e -> !e.live());
        if (BROKEN.size() >= HEAPS) {
            Matter.Event far = Collections.max(BROKEN, Comparator.comparingDouble(e -> e.at().distanceToSqr(eye)));
            if (far.at().distanceToSqr(eye) <= at.distanceToSqr(eye)) return;
            far.stop(); BROKEN.remove(far);
        }
        BROKEN.add(by(a.d, add(Cause.BURST, Breach.of(OurLand.ground(wall), kg, radius, arrival, phase, wayX, wayZ, at.hashCode()), at, at.y, a.aged(), at.hashCode())));
    }

    /** A small billow blown out at once: {@code area} m² of white smoke in a ball of radius {@code r}, leaving at {@code v} m/s. */
    public static void puff(Vec3 at, double area, double r, Vec3 v, long seed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double held = 4 / 3. * Math.PI * r * r * r;
        Amounts a = Amounts.matter(0, 0, 0, area).plus(Amounts.push(held * v.x, held * v.y, held * v.z));
        add(Cause.MOTOR, new MatterSource(List.of(Emitter.steady(a, 0, TICK, Shape.ball(0, 0, 0, r), Ground.STONE.dust, .5, seed)), null), at,
                ua.zentix.incoming.util.Terrain.height(level, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), 0, seed);
    }

    /** Hot smoke off a surface the flash has heated: {@code area} m² of white tar smoke and {@code joules} of heat, given at once over a patch of radius {@code r}. */
    public static void smoulder(Vec3 at, double area, double joules, double r, long seed) {
        add(Cause.BURST, new MatterSource(List.of(Emitter.steady(Amounts.matter(0, 0, 0, area).plus(Amounts.heat(joules)), 0, TICK, Shape.disc(0, 0, 0, r, 1), Ground.STONE.dust, .5, seed)), null), at, at.y, 0, seed).steady();
    }

    /** The same with the share {@code k} of a motor's smoke. */
    private static Amounts smoke(Amounts a, double k) {
        return new Amounts(a.soot() * k, a.fine(), a.coarse(), a.mist() * k, a.grains(), a.heat(), a.gas(), a.pushX(), a.pushY(), a.pushZ(), a.outward());
    }

    /**
     * What a motor's jet does to the ground during one tick; {@code v}: of the nozzle, blocks a tick; {@code late}: ticks since; {@code lands}: share of the
     * motor's smoke going there that the trail has not laid in the air on the way ({@link ua.zentix.incoming.client.fx.smoke.LaunchJet#lands}); the dust it raises, its heat and its push stay whole.
     */
    public static void jet(Motor motor, double x, double y, double z, Vec3 v, Vec3 jet, double ground, GroundMaterial material, double lands, long late) {
        Vec3 at = new Vec3(x, ground, z);
        MatterSource s = Jets.of(motor, List.of(new Jets.Nozzle(0, -v.x, y - v.y - ground, -v.z, jet.x, jet.y, jet.z, 1), new Jets.Nozzle(.05, 0, y - ground, 0, jet.x, jet.y, jet.z, 1)),
                OurLand.ground(material), 0, motor.exitRadius(), 3);
        // the part in the air stays the trail's
        add(Cause.MOTOR, new MatterSource(s.emitters().stream().filter(e -> e.shape(0).kind() == Shape.Kind.DISC).map(e -> new Emitter(smoke(e.total(), lands), e.keys(), e.dust(), e.uneven(), e.seed())).toList(), null), at, ground, late, 3).fades();
    }

    /**
     * A tick of a motor's trail; it gives way to all other matter. {@code way}: of the nozzle meanwhile, blocks, in {@code dt} s; {@code radius}: of the trail
     * leaving the flame, m; {@code laid}: matter a metre against that of the motor at this speed; {@code kept}: share the ground does not take.
     */
    public static void trail(Motor motor, double x, double y, double z, Vec3 way, Vec3 jet, double dt, double radius, double laid, double kept, double ground, long late, long seed) {
        Vec3 at = new Vec3(x, y, z);
        // far over the ground for the law of its share: that share is given here
        MatterSource s = Jets.of(motor, List.of(new Jets.Nozzle(0, -way.x, -way.y, -way.z, jet.x, jet.y, jet.z, 1), new Jets.Nozzle(dt, 0, 0, 0, jet.x, jet.y, jet.z, 1)),
                Ground.STONE, -1e6, radius, seed, jet.y < 0 && y > ground ? (y - ground) / -jet.y : Double.MAX_VALUE);
        List<Emitter> air = s.emitters().stream().filter(e -> e.shape(0).kind() != Shape.Kind.DISC)
                .map(e -> new Emitter(e.total().times(laid * kept), e.keys(), e.dust(), .5, e.seed())).toList();
        if (!air.isEmpty()) add(Cause.MOTOR, new MatterSource(air, null), at, ground, late, seed).aside().fades().steady();
    }

    /** The largest cell of a trail a metre from the eye, m ({@link Matter#cell}). */
    public static double trailCell() { return MATTER.cell(); }

    public static void reset() { NUCLEAR.clear(); DETONATED.clear(); HAZE.clear(); BROKEN.clear(); COMING.clear(); MATTER.reset(); }

    /** The air is {@code ticks} older at once (a client that stood still, a slept night): the matter crosses that by itself, but where the wind has taken all that hung in it out of sight meanwhile the detonations are read again. */
    public static void jump(long ticks) {
        if (MATTER.parts(ticks / 20.)) back();
    }

    /** All begins anew at its present age, the detonations that are known included. */
    static void back() {
        again();
        for (ClientNuclear.Active a : ClientNuclear.detonations()) nuclear(a);
    }

    /** The air anew: the detonations' smoke goes, sources still at work are made again as for a joiner, smoke whose source has ended goes too; the detonations that are left are to be given anew ({@link #nuclear}). */
    public static void again() { MATTER.again(); forget(); }

    private static void forget() { for (Matter.Event e : DETONATED) e.stop(); DETONATED.clear(); HAZE.clear(); BROKEN.clear(); NUCLEAR.clear(); }

    /** The Effects setting was OFF at the last client tick. */
    private static boolean off;

    /** What the detonation at the end of a flight will give at once ({@link #nuclear}). */
    private static List<Matter.Event> coming(ClientLevel level, Detonation d) {
        Ground earth = OurLand.surface(level, (int) Math.floor(d.burst().x), (int) Math.floor(d.burst().z));
        return new Detonated(d, earth == Ground.WATER, earth, Detonated.cap(d)).coming((s, at, ground, seed, kept) -> MATTER.plan(s, at, ground, seed));
    }

    /** The same by the flight that ends in it. */
    private static final Map<IcbmArrival, List<Matter.Event>> COMING = new java.util.IdentityHashMap<>();

    /** Every client tick, paused or not. */
    public static void tick(@Nullable ClientLevel level) {
        NUCLEAR.values().removeIf(l -> l != level);
        if (level != null) {
            if (ClientFlights.near(400)) MATTER.expect();
            var tracks = ClientNuclear.approaches(); double now = tracks.time(1); COMING.keySet().removeIf(p -> tracks.entries().stream().noneMatch(e -> e.head() && e.path == p));
            for (var e : tracks.entries()) if (e.head()) MATTER.expect(COMING.computeIfAbsent(e.path, p -> coming(level, p.geometry())), Math.max(e.path.end() - now, 0) / 20);
        } else COMING.clear();
        MATTER.tick(level); DETONATED.removeIf(e -> !e.live()); CLOUDS.values().removeIf(e -> !e.live()); HAZE.removeIf(h -> { if (ua.zentix.fire.Fires.outSince(level, h.lit)) h.event.stop(); return !h.event.live(); }); BROKEN.removeIf(e -> !e.live());
        // OFF keeps the clouds of detonations and nothing of their waves and fires
        boolean was = off; off = !OURS.on(); if (off != was) { forget(); ClientNuclear.toMatter(); }
        if (was && !off) { ua.zentix.incoming.client.fx.layer.FxLayer.rehearseAnew(); behindScreen(); }
    }

    /** Checks: matter is there and every step of it is taken, however slow: the sandbox moves the game by frames. */
    public static boolean exact() { return MATTER.exact(); }
}
