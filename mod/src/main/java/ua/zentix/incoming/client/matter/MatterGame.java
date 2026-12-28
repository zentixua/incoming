package ua.zentix.incoming.client.matter;

import ua.zentix.base.api.BlackBody;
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
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.IcbmArrival;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.util.Terrain;
import ua.zentix.incoming.warhead.BuriedBlast;
import ua.zentix.incoming.warhead.GroundMaterial;
import ua.zentix.scene.Scene;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import ua.zentix.matter.source.Dust;
import ua.zentix.base.api.DustTop;
import java.util.function.DoubleFunction;
import java.util.function.DoubleUnaryOperator;
import java.util.stream.Collectors;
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

    private static final OurSurroundings OURS = new OurSurroundings();
    public static final Matter MATTER = new Matter(OURS);

    /** The libraries' parts put their matter into this engine, never into a second one. */
    public static void share() {
        ua.zentix.scene.view.FxViews.keep(ua.zentix.incoming.client.fx.layer.LayerView::new);
        BlastClient.fires(MatterGame::ordinary);
        Scene.host(new Scene.Host() {
            @Override public Matter matter() { return MATTER; }
            @Override public double now() { return OURS.now(0); }
            @Override public Map<Dust, Scene.Lies> grounds() { return Ground.LIES; }
            @Override public Sightline.Heights heights(ClientLevel level) { return FarTerrain.of(level); }
        });
    }

    /** Seconds in which what is thrown at once leaves. */
    private static final double TICK = .05;
    /** From here on, or in a raid, a crater's soil goes in fewer streams: a stream is thinner than a cell there. */
    private static final double FAR = 400;
    /** Strikes within the last two seconds that make a raid. */
    private static final int RAID = 6;
    /** Detonations the engine has already: a sync names them again. */
    private static final Map<Integer, ClientLevel> NUCLEAR = new HashMap<>();
    /** Haze of a detonation's wave and fires: it lasts as long as the detonation is known. */
    private record Haze(int id, Matter.Event event) {}
    private static final List<Haze> HAZE = new ArrayList<>();
    /** All that detonations gave. */
    private static final List<Matter.Event> DETONATED = new ArrayList<>();

    /** An event at {@code at} over ground of height {@code ground}, {@code late} ticks old already. */
    private static Matter.Event add(MatterSource s, Vec3 at, double ground, long late, long seed) { return add(s, at, ground, late, seed, false); }

    /** {@code kept}: drawn with Effects quality OFF too. */
    private static Matter.Event add(MatterSource s, Vec3 at, double ground, long late, long seed, boolean kept) {
        HAZE.removeIf(h -> { if (ClientNuclear.knows(h.id)) return false; h.event.stop(); return true; });
        double born = (BlastTime.ticks() - late) / 20.; return kept ? MATTER.keep(s, at, ground, born, seed) : MATTER.add(s, at, ground, born, seed);
    }

    /** A charge that goes off at once, lit by its fireball. */
    private static void burst(Matter.Event e, CloudModel model) { e.sudden().glow(new Fireball(model)); }

    /** Explosions that are no strikes burn in the same picture as strikes ({@link FarBlasts#ordinary}). */
    public static Matter.Glow ordinary(ClientLevel level, Vec3 at, double kg, double high, boolean water, double age, long seed) {
        return new Fireball(FarBlasts.ordinary(level, at, kg, high, water, age, seed));
    }

    private record Fireball(CloudModel model) implements Matter.Glow {
        private static final double[] LIGHT = new double[4];

        @Override public double end() { return model.fireSeconds; }

        @Override
        public void at(double age, double[] out) {
            out[3] = FarBlasts.held(model, age, out); if ((float) out[3] <= 0) return;
            model.emittedLight(age, LIGHT); System.arraycopy(LIGHT, 0, out, 4, 3);
        }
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
        Vec3 v = axis == null || source.weapon() == null || source.fuelKg() <= 0 ? Vec3.ZERO : axis.normalize().scale(source.weapon().spec().airframe().diveSpeed() * 20);
        Charge c = new Charge(source.chargeKg(), source.explosive().freeCarbon(), source.fuel(), source.fuelKg());
        long born = BlastTime.ticks() - late; int raid = 0; for (Matter.Event e : MATTER.events()) { long b = Math.round(e.born() * 20); if (bursts(e.source()) && born >= b && born - b < 40) raid++; }
        boolean few = raid >= RAID || at.distanceTo(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) > FAR;
        if (g == Ground.WATER) burst(add(Burst.inWater(c, depth, water, v.x, v.z, few, seed), new Vec3(at.x, ground, at.z), ground, late, seed), model);
        else burst(add(weather(Burst.of(c, g, at.y - ground, v.x, v.y, v.z, few, open(at, ground), seed), at), at, ground, late, seed), model);
    }

    /** The wave of a charge lifts nothing off ground the rain has soaked. */
    private static MatterSource weather(MatterSource s, Vec3 at) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && Scene.soaked(level, at) ? s.soaked() : s;
    }

    /** A charge has gone off there: it drives a wave over land or throws water up. */
    private static boolean bursts(MatterSource s) {
        return s.wave() != null || s.emitters().stream().anyMatch(e -> e.dust() == Dust.WATER);
    }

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
        }
        return sum;
    }

    /** A bomb going off under the ground and breaking out of it at {@code top}. */
    public static void buried(BuriedBlast law, CloudModel model, double freeCarbon, GroundMaterial material, Vec3 top, double bore, long late, long seed) {
        Ground g = over(material, top);
        burst(add(g == Ground.WATER ? column(law.airCharge(bore), freeCarbon, seed) : weather(Buried.of(law, freeCarbon, g, bore, open(top, top.y), seed), top), top, top.y, late, seed), model);
    }

    /** The jolt of a bomb the ground held in; its gas and the hollow it leaves are events of their own. */
    public static void jolt(BuriedBlast law, GroundMaterial material, Vec3 top, long late, long seed) {
        add(Buried.jolt(law, over(material, top), seed), top, top.y, late, seed);
    }

    /** Water thrown by the part {@code kg} TNT of a bomb's charge that reaches it from the ground below. */
    private static MatterSource column(double kg, double freeCarbon, long seed) { return Burst.inWater(Charge.bare(kg, freeCarbon), 0, Double.POSITIVE_INFINITY, 0, 0, false, seed); }

    /** Gas of a bomb held in the ground leaving through its bore, as strong in the air as {@code airKg} TNT. */
    public static void vent(BuriedBlast law, double airKg, double freeCarbon, GroundMaterial material, Vec3 at, double bore, long late, long seed) {
        Ground g = OurLand.ground(material);
        add(g == Ground.WATER ? column(airKg, freeCarbon, seed) : Buried.vented(law, freeCarbon, g, bore, seed), at, at.y, late, seed);
    }

    /** {@code volume} m³ coming down {@code fall} m; 0: the ground sinking into a hollow of that volume. */
    public static void collapse(GroundMaterial material, Vec3 at, double volume, double fall, long late, long seed) {
        double r = Math.cbrt(3 * volume / (4 * Math.PI));
        add(Collapse.of(OurLand.ground(material), volume, fall > 0 ? fall : r, r, seed), at, at.y, late, seed);
    }

    /** A body entering the ground through a hole of radius {@code r}. */
    public static void entry(GroundMaterial material, Vec3 at, double volume, double r, long late, long seed) {
        add(Burst.thrown(OurLand.ground(material), volume, r, seed), at, at.y, late, seed);
    }

    /** {@code seconds} of a fire on the ground, begun {@code late} ticks ago. */
    public static void fire(double watts, double sootPerJoule, double radius, double x, double y, double z, double seconds, long late) {
        add(Fires.burning(watts, sootPerJoule, radius, seconds, 7), new Vec3(x, y, z), y, late, 7).steady();
    }

    /** A nuclear detonation: its cloud, the haze blanket of its wave and of its fires, by its own clock. */
    public static void nuclear(ClientNuclear.Active a) {
        Detonation d = a.d;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == NUCLEAR.put(d.id(), level)) return;
        Vec3 at = new Vec3(d.burst().x, d.groundY(), d.burst().z); long late = a.aged();
        HAZE.add(new Haze(d.id(), by(d, add(NuclearHaze.wave(d, a.overWater()), at, d.groundY(), late, d.seed())).left(age -> NuclearHaze.left(d, a.overWater(), age))));
        // the cloud goes by the detonation's own clock and size: its law's second is `scale` of ours
        var wind = new ua.zentix.base.api.Wind(d.windDir(), d.windSpeed()).low(); double wx = wind.x() * wind.speed(), wz = wind.z() * wind.speed();
        // the sea is known by its height too, where the client has neither chunk nor map of it yet
        Ground earth = a.overWater() ? Ground.WATER : OurLand.surface(level, (int) Math.floor(at.x), (int) Math.floor(at.z));
        double kt = d.yieldKt(), hob = d.hobMetres(), scale = d.scale(); boolean surface = d.surface(); DoubleFunction<Shape> cap = a.cap(); DoubleFunction<Shape> bell = Mushroom.bell(kt, hob, surface, 1 / scale, cap); DoubleUnaryOperator cell = Mushroom.cell(kt, hob, surface, scale);
        by(d, add(Mushroom.of(kt, hob, surface, scale, 1 / scale, wx, wz, earth), at, d.groundY(), late, d.seed(), true)).vast(cap, cell).vast(bell, cell)
                .thin(age -> Mushroom.fine(kt, hob, surface, scale, cap.apply(age), bell.apply(age))).glow(new Ball(a))
                .hot(age -> Mushroom.hot(age, kt, surface, scale, 1 / scale, cap, bell))
                .skin(age -> Mushroom.skin(MushroomModel.shape(Math.max(age / scale, .05), kt, hob, surface), kt, surface, cap.apply(age), earth == Ground.WATER));
        if (d.fires()) HAZE.add(new Haze(d.id(), by(d, add(NuclearHaze.fires(PallField.parcels(d), d.scale()), at, d.groundY(), late, d.seed())).emitting(m -> ClientNuclear.strikeAt(d.id(), m))));
    }

    /** What a detonation's fires give during the coming seconds ({@link NuclearHaze#columns}, {@link NuclearHaze#whirl}). */
    public static void columns(Detonation d, List<ua.zentix.matter.source.Emitter> fires, long seed) {
        if (!fires.isEmpty()) add(MatterSource.of(fires), new Vec3(d.burst().x, d.groundY(), d.burst().z), d.groundY(), 0, seed).wide().vast().steady();
    }

    /** The light of a detonation's fire on its smoke ({@link Mushroom#shine}). */
    private record Ball(ClientNuclear.Active a) implements Matter.Glow {
        private static final double[] LIGHT = new double[8];
        /** Dimmer than this beside noon white, it lights no smoke that is seen by day or night. */
        private static final double DARK = 1e-4;

        @Override public double end() { return ua.zentix.incoming.nuclear.model.CloudModel.stabilizationSeconds(a.d.yieldKt()) * a.d.scale(); }

        @Override
        public void at(double age, double[] out) {
            Detonation d = a.d; out[3] = 0; MushroomModel.Shape s = MushroomModel.shape(age / d.scale(), d.yieldKt(), d.hobMetres(), d.surface()); if (s == null) return;
            Mushroom.shine(s, d.yieldKt(), d.surface(), a.cap().apply(age), d.scale(), LIGHT);
            if (LIGHT[3] <= 0 || Math.max(LIGHT[4], LIGHT[5]) < DARK) return;
            System.arraycopy(LIGHT, 0, out, 0, 4);
            // by the exposure the ball itself is shown with; the engine multiplies by the view's, which knows nothing of the detonation
            double shown = NukeLight.frameExposure() / Math.max(MatterPass.exposure, 1e-9);
            for (int c = 4; c < 7; c++) out[c] = LIGHT[c] * shown; out[7] = LIGHT[7];
        }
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
        BROKEN.add(by(a.d, add(Breach.of(OurLand.ground(wall), kg, radius, arrival, phase, wayX, wayZ, at.hashCode()), at, at.y, a.aged(), at.hashCode())));
    }

    /** A small billow blown out at once: {@code area} m² of white smoke in a ball of radius {@code r}, leaving at {@code v} m/s. */
    public static void puff(Vec3 at, double area, double r, Vec3 v, long seed) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        double held = 4 / 3. * Math.PI * r * r * r;
        Amounts a = Amounts.matter(0, 0, 0, area).plus(Amounts.push(held * v.x, held * v.y, held * v.z));
        add(new MatterSource(List.of(Emitter.steady(a, 0, TICK, Shape.ball(0, 0, 0, r), Ground.STONE.dust, .5, seed)), null), at,
                ua.zentix.incoming.util.Terrain.height(level, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(at.x), (int) Math.floor(at.z)), 0, seed);
    }

    /** Hot smoke off a surface the flash has heated: {@code area} m² of white tar smoke and {@code joules} of heat, given at once over a patch of radius {@code r}. */
    public static void smoulder(Vec3 at, double area, double joules, double r, long seed) {
        add(new MatterSource(List.of(Emitter.steady(Amounts.matter(0, 0, 0, area).plus(Amounts.heat(joules)), 0, TICK, Shape.disc(0, 0, 0, r, 1), Ground.STONE.dust, .5, seed)), null), at, at.y, 0, seed).steady();
    }

    /** What a motor's jet does to the ground during one tick; {@code v}: of the nozzle, blocks a tick; {@code late}: ticks since. */
    public static void jet(Motor motor, double x, double y, double z, Vec3 v, Vec3 jet, double ground, GroundMaterial material, long late) {
        Vec3 at = new Vec3(x, ground, z);
        MatterSource s = Jets.of(motor, List.of(new Jets.Nozzle(0, -v.x, y - v.y - ground, -v.z, jet.x, jet.y, jet.z, 1), new Jets.Nozzle(.05, 0, y - ground, 0, jet.x, jet.y, jet.z, 1)),
                OurLand.ground(material), 0, motor.exitRadius(), 3);
        // the part in the air stays the trail's
        add(new MatterSource(s.emitters().stream().filter(e -> e.shape(0).kind() == Shape.Kind.DISC).toList(), null), at, ground, late, 3);
    }

    public static void reset() { NUCLEAR.clear(); DETONATED.clear(); HAZE.clear(); BROKEN.clear(); COMING.clear(); MATTER.reset(); }

    /** A jump of the air's clock shorter than this is caught up in place, ticks. */
    private static final long LONG = 1200;

    /** The air is {@code ticks} older at once (a slept night): what hung in it has moved on with the wind unseen. The detonations are read again. */
    public static void jump(long ticks) {
        if (ticks < LONG) return;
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
        Vec3 at = new Vec3(d.burst().x, d.groundY(), d.burst().z); double kt = d.yieldKt(), hob = d.hobMetres(), scale = d.scale(); boolean surface = d.surface();
        var wind = new ua.zentix.base.api.Wind(d.windDir(), d.windSpeed()).low(); double wx = wind.x() * wind.speed(), wz = wind.z() * wind.speed(); Ground earth = OurLand.surface(level, (int) Math.floor(at.x), (int) Math.floor(at.z));
        DoubleFunction<Shape> cap = Mushroom.cap(kt, hob, surface, scale, 1 / scale, wx, wz), bell = Mushroom.bell(kt, hob, surface, 1 / scale, cap); DoubleUnaryOperator cell = Mushroom.cell(kt, hob, surface, scale);
        return List.of(MATTER.plan(Mushroom.of(kt, hob, surface, scale, 1 / scale, wx, wz, earth), at, d.groundY(), d.seed()).vast(cap, cell).vast(bell, cell).thin(age -> Mushroom.fine(kt, hob, surface, scale, cap.apply(age), bell.apply(age))),
                MATTER.plan(NuclearHaze.wave(d, earth == Ground.WATER), at, d.groundY(), d.seed()));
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
        MATTER.tick(level); DETONATED.removeIf(e -> !e.live()); HAZE.removeIf(h -> !h.event.live()); BROKEN.removeIf(e -> !e.live());
        // OFF keeps the clouds of detonations and nothing of their waves and fires
        boolean was = off; off = !OURS.on(); if (off != was) { forget(); ClientNuclear.toMatter(); }
    }

    /** Checks: matter is there and every step of it is taken, however slow: the sandbox moves the game by frames. */
    public static boolean exact() { return MATTER.exact(); }
}
