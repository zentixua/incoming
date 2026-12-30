package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.MultiBufferSource;
import com.mojang.blaze3d.vertex.PoseStack;
import ua.zentix.base.api.Sightline;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.ShaderPack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.ClientWeaponSpec.At;
import ua.zentix.incoming.client.ClientWeaponSpec.ClientAirframe;
import ua.zentix.incoming.client.ClientWeaponSpec.FarLook;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.layer.HeatPass;
import ua.zentix.base.api.Air;
import ua.zentix.incoming.client.fx.plume.Flame;
import ua.zentix.incoming.client.fx.plume.FlameModel;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.client.fx.plume.TrailModel.Trail;
import ua.zentix.incoming.client.fx.smoke.LaunchJet;
import ua.zentix.incoming.warhead.GroundMaterial;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import ua.zentix.incoming.client.render.FarModels;
import ua.zentix.incoming.client.render.PlumeRenderer;
import ua.zentix.incoming.client.render.ProjectilePose;
import ua.zentix.incoming.client.render.WeaponModels;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.ThrustCurve;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.scene.light.Sight;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Trails of all projectiles and distant projectiles absent on client (entity beyond render distance or flying
 * outside world): path from entity or server packets ({@link FlightTracks}), look from client spec ({@link FarLook}).
 * <ul>
 * <li>Body is the actual model ({@link FarModels}: same as nearby entity, same animations, pose from path) while
 * longer than {@link FarModels#MODEL_FROM} pixels onscreen; smaller becomes a circle of silhouette area at real
 * angular size, below {@link Sight#MIN_PIXELS} spot size a proportionally fainter spot ({@link Sight#body}): same
 * sky coverage; smooth transition between. Own colour under skylight, haze in opacity ({@link Sight}).</li>
 * <li>Plume behind body: the near jet itself ({@code PlumeRenderer#far}, a pixel streak far away), with glare and veil of its light
 * ({@link Sight#light}): nighttime dark-adapted eye glare and veil over kilometres. Missile cruise turbofan and Shahed engine do not
 * glow at night — almost no plume. One plume near and far ({@link Flame} from {@link FlameModel}): entity glare and veil are here
 * too, while this jet from 0.8 render distance replaces the entity's ({@link #flameCore}); otherwise at render edge where entity
 * appears, far plume would vanish entirely while jet there is fogged and lacks glare. Also lights surrounding smoke and
 * trails ({@link FxLights}).</li>
 * <li>Trail is a tube of smoke through nozzle path points ({@link TrailPoints}), shared near and far from launch to
 * trail end (tapers there): width, density, buoyancy and lifetime follow trail law ({@link TrailModel}) from
 * projectile speed when laying the point and air (world wind, stability); drifts with world wind and persists
 * after projectile passes or explodes. Occupies no particle slots: hundreds of salvo missiles do not tear trails.
 * Light uses world light map at point (outside loaded world, open sky). While booster jet strikes ground, the matter engine
 * takes the ground's share of the products ({@link LaunchJet}): of it those ticks' trail points carry only the
 * jet column between nozzle and ground ({@link LaunchJet#column}); after jet leaves ground, column remains as trail.</li>
 * <li>Behind terrain beyond render distance (depth handles nearer occlusion), {@link Sightline} ray every
 * {@link #SIGHT_PERIOD} ticks smoothly fades body and plume.</li>
 * </ul>
 * Frame is O(projectiles + trail points), allocation-free.
 */
public final class FarFlightView {
    /** Terrain ray per projectile every this many ticks. */
    static final int SIGHT_PERIOD = 4;
    /** Terrain occludes source: eye-visible region starts this many blocks above it. */
    static final double HIDDEN = 0.5;
    /** Maximum per-tick visibility change behind terrain. */
    private static final float FADE = 0.25f;
    /** Maximum trail nozzles per flight entity (B-2 has four). */
    static final int MAX_NOZZLES = 4;
    /** Nozzle trail-end positions in frame cache (after point positions). */
    private static final int HEAD = TrailPoints.CAPACITY;
    /**
     * Point wind-drift lag, ticks: products leave jet without wind velocity and acquire it over 0.9/(1 − 0.9)
     * ticks (est.) (smoke-particle acceleration time with 0.9 drag per tick; trail and its volume move alike).
     */
    static final double LAG = 0.9 / (1 - 0.9);
    /** Air for new points and frame (tick takes it from {@link ClientAir}; unit tests supply their own). */
    static Air air = Air.CALM;
    /** Point light outside loaded world is open sky. */
    private static final Light SKY = (x, y, z) -> LightTexture.FULL_SKY;

    private static final List<Far> FARS = new ArrayList<>();
    private static final Map<FlightTrack, Far> BY_TRACK = new IdentityHashMap<>();
    /** Path by point-owner number ({@link TrailPoints#owner}). */
    private static final Int2ObjectMap<Far> BY_OWNER = new Int2ObjectOpenHashMap<>();
    private static final TrailPoints POINTS = new TrailPoints();
    private static int owners;
    /** Path traversal tick (unseen paths are forgotten). */
    private static long pass;
    private static ViewRays viewRays;
    /** Projectiles in flight (far: body and plume; near entity: plume light). */
    private static int active;
    @Nullable
    private static ClientLevel level;
    @Nullable
    private static Sightline.Heights heights;

    // ---------------------------------------------------------------- frame: numbers persist between frames
    private static final double[] POS = new double[3], NOZZLE = new double[3], BACK = new double[3], NOSE = new double[3], OUT = new double[2], LIGHT = new double[5],
            AIM = new double[3], BIRTH = new double[2], LOOK = new double[TrailModel.LOOK], BEND = new double[3];
    /** Trail-bend seed (with point-owner number, unique to each trail). */
    private static final long BENDS = 0x3C6EF372FE94F82AL;
    private static final float[] ANGLES = new float[3];
    /** A distant jet's axes ({@link PlumeRenderer#far}): heading and pitch of the path, as the near model's. */
    private static final Quaternionf ROTATION = new Quaternionf();
    private static final ProjectilePose POSE = new ProjectilePose();
    private static final BlockPos.MutableBlockPos PROBE = new BlockPos.MutableBlockPos();
    /** Trail ends of the frame, from the eye ({@link SmokeTubes.Node}; made on first use), and the frame each was laid in. */
    private static final int ENDS = HEAD + MAX_NOZZLES;
    private static SmokeTubes.Node[] NODES = new SmokeTubes.Node[ENDS];
    private static int[] DRAWN = new int[ENDS];
    /** Point's projectile: its trail's noise seed ({@link SmokeTubes#noiseSeed}). */
    private static int[] EOWNER = new int[ENDS];
    /**
     * The end the trail's open piece starts from at each point ({@link #anchor}): the point itself where it closes a piece, else the
     * piece's start before it.
     */
    private static int[] ANCHOR = new int[ENDS];
    /** The view the last pass was laid for. */
    @Nullable
    private static FarView seen;
    private static int frame;

    // ---------------------------------------------------------------- last-frame summary (describe)
    /** B-2 slot in weapon counts (its bomb has its own weapon). */
    private static final int B2 = WeaponType.values().length, SAM = B2 + 1;
    private static int[] COUNT = new int[SAM + 1];
    private static int flights, points;
    @Nullable
    private static Far nearest;
    private static double nearD, nearT, nearBody, nearBodyAlpha, nearFlame, nearFlameAlpha, nearModel;
    private static boolean nearCoarse;
    /** Plumes in frame (including entities); nearest: range, core share, core pixels and opacity, glare, veil. */
    private static int flames;
    @Nullable
    private static Far flameOf;
    private static double flameD, flameShare, flameCorePx, flameCoreAlpha, flameGlarePx, flameVeilPx;

    private FarFlightView() {}

    /** Packed world light at point ({@code LevelRenderer#getLightColor}). */
    @FunctionalInterface
    interface Light {
        int at(double x, double y, double z);
    }

    /** One projectile path: its trail points, terrain visibility. */
    static final class Far {
        final FlightTrack track;
        final ClientAirframe airframe;
        final FarLook look;
        /** Booster thrust over time ({@code Airframe.thrust}); null — steady-burning engines. */
        @Nullable
        final ThrustCurve thrust;
        final WeaponModels.Look model;
        /** Point owner in {@link TrailPoints}. */
        final int owner;
        long seen;
        /** Path tick up to which points have been laid. */
        long cursor = -1;
        /** Current trails started (one per nozzle); last points, last-point tick and look. */
        boolean started;
        final long[] chain = new long[MAX_NOZZLES];
        long chainTick;
        @Nullable
        Trail style;
        /** Current trails' nozzles; whether from booster. */
        List<At> nozzles = List.of();
        boolean booster;
        /** Unoccluded by terrain: 1 — visible; previous tick, current and target. */
        float visPrev = 1, vis = 1, visTarget = 1;
        /**
         * Unoccluded by blocks within render distance (block ray from eye): depth hides body and plume there, but
         * not glare at eye ({@link FarSprites#light}); beyond render distance — 1.
         */
        float openPrev = 1, open = 1, openTarget = 1;
        boolean sighted;
        /** Secondary-only elapsed-tick sampling; the primary keeps its existing staggered tick law. */
        long viewSight = -SIGHT_PERIOD;
        /** Model uses simplified detail copies (small onscreen; hysteresis prevents threshold flutter). */
        boolean coarse = true;
        /** The jet strikes the ground this path tick. */
        boolean impinging;
        /** Share of this flight's products the ground takes then ({@link LaunchJet#groundShare}), and that ground's height. */
        double share, struck = Double.NaN;
        /** Engine whose jet strikes ground ({@link LaunchJet#column}). */
        @Nullable
        Motor jetMotor;
        /** What that jet strikes, and the dust its column has in the air and {@link #pour} has not laid yet, kg ({@link LaunchJet#columnDust}). */
        GroundMaterial under = GroundMaterial.STONE;
        double dust;
        /**
         * Projectile path length from start to {@link #cursor} tick, m, and bright flame length there (core and
         * afterburning, {@link Flame#flame}; no flame — 0): how far trail points remain in plume
         * ({@link TrailModel#emerged}); in frame, path length up to frame instant.
         */
        double path, flame, framePath;

        Far(FlightTrack track, int owner) {
            this.track = track;
            this.owner = owner;
            // path without weapon is SAM missile
            this.airframe = track.weapon == null ? ClientWeaponSpec.INTERCEPTOR : ClientWeaponSpec.of(track.weapon).airframe(!track.bomber);
            this.look = airframe.far();
            this.thrust = track.weapon == null ? null : track.weapon.spec().airframe().thrust();
            this.model = airframe.model();
            Arrays.fill(chain, TrailPoints.NONE);
        }

        /** Where each nozzle's trail in the volume ends (the last place: a passing one), at which tick, and of how many nozzles ({@link #pour}). */
        final double[][] pour = new double[MAX_NOZZLES + 1][3];
        long poured = Long.MIN_VALUE / 2;
        int pours;

        /** Trails ended: next point starts new ones. */
        void restart() {
            started = false;
            Arrays.fill(chain, TrailPoints.NONE);
        }
    }

    /** Once per client tick after {@code FlightTracks.tick}: new paths, trail points, terrain rays, forgotten paths. */
    static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel lv = mc.level;
        if (lv == null) {
            reset();
            return;
        }
        if (lv != level) {
            reset();
            level = lv;
            heights = FarTerrain.of(lv);
        }
        long now = FlightTracks.now();
        air = ClientAir.now();
        pass++;
        for (FlightTrack track : FlightTracks.all()) see(track);
        // SAM missiles: trail and launch follow same law as projectiles
        for (FlightTrack track : FlightTracks.interceptors()) see(track);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        from = eye;
        double was = cell;
        cell = MatterGame.trailCell();
        // the volume is gone (effects off, the engine stopped): the trail carries what it had
        if (cell == Double.POSITIVE_INFINITY && was != cell) Arrays.fill(POINTS.engine, 0);
        double world = mc.options.getEffectiveRenderDistance() * 16.0;
        // world frozen: projectiles stand still, trails neither grow nor age (same-place points unnecessary)
        boolean frozen = frozen();
        active = 0;
        for (int i = FARS.size() - 1; i >= 0; i--) {
            Far f = FARS.get(i);
            if (f.seen != pass) {
                // path forgotten: after explosion trail fades itself; after all-clear (flight ended without explosion) vanishes immediately
                if (!f.track.isDead()) POINTS.kill(f.owner);
                BY_TRACK.remove(f.track);
                BY_OWNER.remove(f.owner);
                FARS.set(i, FARS.getLast());
                FARS.removeLast();
                continue;
            }
            if (frozen) {
                f.cursor = Math.max(f.cursor, Math.min(f.track.lastTick(), now - 1));
            } else {
                sample(f, Math.min(f.track.lastTick(), now - 1), POINTS, FarFlightView::light, FarFlightView::launch);
                close(f, now);
            }
            sight(f, now, eye, world);
            if (!f.track.isDead()) active++;
        }
        if (frozen) POINTS.hold();
        else POINTS.expire(now - 1);
    }

    /**
     * A jump nobody in this dimension saw ({@code CountedJump}): trails age by it, {@code ticks} real ticks of their motion age;
     * the projectiles' flight is never jumped.
     */
    public static void jump(long ticks) {
        POINTS.age(ticks);
    }

    /** The air was cleared: every trail goes, flights lay theirs on from where they are. */
    public static void clearTrails() {
        POINTS.clear();
    }

    /** Path exists this tick: its look (new path starts this tick). */
    private static void see(FlightTrack track) {
        Far f = BY_TRACK.get(track);
        if (f == null) {
            f = new Far(track, ++owners);
            BY_TRACK.put(track, f);
            BY_OWNER.put(f.owner, f);
            FARS.add(f);
        }
        f.seen = pass;
    }

    /** Path projectile name in scenario line. */
    private static String name(FlightTrack track) {
        return track.weapon == null ? "sam" : track.bomber ? "b2" : track.weapon.getSerializedName();
    }

    /** World frozen ({@code /tick freeze}): entities and particles stand still. */
    private static boolean frozen() {
        ClientLevel lv = level;
        return lv != null && !lv.tickRateManager().runsNormally();
    }

    /** Trail points without world light (unit tests): open sky. */
    static void sample(Far f, long horizon, TrailPoints points) {
        sample(f, horizon, points, SKY, null);
    }

    /** The launch at path tick t (null in unit tests: no world). */
    @FunctionalInterface
    interface Launch {
        void at(Far f, long t, ClientWeaponSpec.Stage stage);
    }

    /**
     * Trail points along path through horizon tick inclusive (this tick's packet may still correct later path),
     * identically for entity and server packets: each nozzle of its phase ({@link ClientAirframe#trailNozzles})
     * every trail-look step. Look or nozzles changed (booster burnt out): trails end with points at change tick,
     * new ones start there too; path discontinuity (history restarted) breaks trails.
     */
    static void sample(Far f, long horizon, TrailPoints points, Light light, @Nullable Launch launch) {
        FlightTrack track = f.track;
        long t = f.cursor + 1, start = (long) Math.ceil(track.start());
        if (start > t) {
            t = start;
            f.restart();
        }
        for (; t <= horizon; t++) {
            FlightPhase phase = FlightPhase.byId(track.phase(t));
            ClientWeaponSpec.Stage stage = f.look.stage(phase, track.phaseAge(t), f.thrust);
            // projectile path and plume this tick: how far trail points remain in fire
            if (track.covers(t)) {
                track.at(t, POS);
                if (t - 1 >= track.start() && track.covers(t - 1)) {
                    track.at(t - 1, NOZZLE);
                    f.path += Math.sqrt(sq(POS[0] - NOZZLE[0]) + sq(POS[1] - NOZZLE[1]) + sq(POS[2] - NOZZLE[2]));
                }
                Flame flame = stage.flame(POS[1], air.sea());
                f.flame = flame == null ? 0 : flame.flame();
            }
            f.impinging = false;
            // the ground takes the jet only during launch (booster burning): cruise jet at a slope is not launch
            if (launch != null && stage.motor() != null && phase.boosterLit()) launch.at(f, t, stage);
            Trail style = laying(stage.trail(), f.style, f.path);
            boolean booster = phase.boosterLit() && f.airframe.boosterNozzle() != null;
            if (style != f.style || style != null && booster != f.booster) {
                if (f.style != null && f.started) {
                    if (t > f.chainTick) put(f, points, t, f.style, light);
                    finish(f, points);
                }
                f.style = style;
                f.booster = booster;
                f.nozzles = style == null ? List.of() : f.airframe.trailNozzles(phase.boosterLit());
                f.restart();
            }
            if (launch != null && style != null) pour(f, t, style, stage);
            if (style != null && (!f.started || t - f.chainTick >= style.step())) put(f, points, t, style, light);
        }
        f.cursor = Math.max(f.cursor, horizon);
    }

    /** Width of a trail in cells of the volume between which it passes from tube to volume, and the age at which it is measured, s (est.). */
    private static final double FEW = 1.2, MANY = 2.5; static final double GROWN = 5;
    private static final double[] WIDE = new double[TrailModel.LOOK];
    /** The eye at this tick, and the volume's largest cell a metre from it, m ({@link MatterGame#trailCell}); infinite: there is no volume. */
    private static Vec3 from = Vec3.ZERO;
    private static double cell = Double.POSITIVE_INFINITY;

    /** Opacity across its middle at that age between which a trail passes to the volume: a fainter one has no body to light and shade, and forty Grads' took a third of the frames (est.). */
    private static final double FAINT = .22, BODY = .32;

    /**
     * The volume's share of the trail laid at {@code p}: all of it where the trail is a few cells wide, none where it is thinner than a cell or lets nearly all
     * that is behind it through.
     */
    private static double share(Trail style, double speed, double[] p) {
        return share(style, speed, p[1], Math.sqrt(sq(p[0] - from.x) + sq(p[1] - from.y) + sq(p[2] - from.z)), cell, air);
    }

    /** The same at the world height {@code y}, {@code far} m from the eye, where the volume's cells are {@code cell} m a metre from it. */
    public static double share(Trail style, double speed, double y, double far, double cell, Air air) {
        if (cell == Double.POSITIVE_INFINITY) return 0;
        double u = air.speed(y), inv = style.inverseSpeed(speed, u);
        TrailModel.look(style, GROWN, inv, 0, u, TrailModel.excess(y, air), TrailModel.riseScale(style, inv, air.brunt()), air.brunt(), air.stability(), WIDE);
        double body = body(WIDE[1]); if (body == 0) return 0;
        double cells = 2.355 * WIDE[4] / Math.max(.5, cell * far);
        return body * smooth((cells - FEW) / (MANY - FEW));
    }

    /**
     * How torn the smoke left to the tube is where the volume has the share {@code engine} of it: the two are one trail, and what is thinned for the other goes in
     * lumps with gaps between them, not as a smooth body that ends beside a torn one. A trail so dense that its rest, of depth {@code left} across, is as
     * thick as others' whole (an ICBM's column) stays whole.
     */
    static double handed(double engine, double left) { return smooth(engine / .6) * (1 - smooth((left / Math.max(1 - engine, .05) - 7) / 7)); }

    static double body(double opacity) { return smooth((opacity - FAINT) / (BODY - FAINT)); }

    private static double smooth(double x) { x = Math.clamp(x, 0, 1); return x * x * (3 - 2 * x); }

    /**
     * The trail of every nozzle into the volume, from where it was last laid to its place at t: the path of a client tick is not its velocity (positions follow the packets, a late one is made up
     * for in the next ticks), and laid by velocity the trail had a hole after every such tick.
     */
    private static void pour(Far f, long t, Trail style, ClientWeaponSpec.Stage stage) {
        if (!f.track.covers(t)) return;
        Motor motor = stage.motor() != null ? stage.motor() : style.motor();
        Vec3 v = f.track.velocity(t), jet = f.track.forward(t).scale(-1);
        boolean on = t > f.poured && t - f.poured <= BRIDGE;
        double speed = v.length() * 20, dt = on ? t - f.poured : 1;
        int n = Math.min(MAX_NOZZLES, f.nozzles.size());
        boolean laying = false;
        for (int k = 0; k < n; k++) {
            f.track.at(t, POS);
            f.track.offset(t, f.nozzles.get(k), POS);
            double[] from = f.pour[on && k < f.pours ? k : MAX_NOZZLES];
            if (!on || k >= f.pours) { from[0] = POS[0] - v.x; from[1] = POS[1] - v.y; from[2] = POS[2] - v.z; }
            double own = share(style, speed, POS), way = Math.sqrt(sq(POS[0] - from[0]) + sq(POS[1] - from[1]) + sq(POS[2] - from[2]));
            if (own > 0 && way > 0) {
                laying = true;
                double g = level == null ? Double.NaN : ground(level, POS[0], POS[2]), inverse = style.inverseSpeed(speed, air.speed(POS[1])), laid = inverse * way * 20 / dt;
                // of what the ground takes, the jet that carries it there hangs in the air when the nozzle is gone
                double kept = f.impinging ? LaunchJet.pointMatter(f.share, f.jetMotor == null ? 0 : LaunchJet.column(f.jetMotor, POS[1] - f.struck, inverse)) : 1;
                MatterGame.trail(motor, POS[0], POS[1], POS[2], new Vec3(POS[0] - from[0], POS[1] - from[1], POS[2] - from[2]), jet, dt / 20, 2 * style.sigma0(), laid * own,
                        kept, g, f.under, f.dust / n, Math.max(0, FlightTracks.now() - t) + (long) dt - 1, f.owner * 31L + t);
            }
            System.arraycopy(POS, 0, f.pour[k], 0, 3);
        }
        if (laying) f.dust = 0;     // a tick that no packet moved it in leaves its dust to the next one
        f.poured = t;
        f.pours = n;
    }

    /** A path with no data for longer than this, ticks, is not bridged. */
    private static final int BRIDGE = 20;

    /**
     * Trail laid by projectile at path length path from start: phase trail (phase), or if previous (laid) follows
     * real burn path ({@link Trail#reach}), retain it while path is shorter than that section (at game speed plume
     * phase ends earlier — smoke without fire afterward, not physical); at real speed, to section end, no farther.
     */
    static Trail laying(@Nullable Trail phase, @Nullable Trail laid, double path) {
        if (phase == null && laid != null && laid.reach() > 0) phase = laid;
        return phase != null && phase.reach() > 0 && path >= phase.reach() ? null : phase;
    }

    /**
     * Path ended (projectile exploded or left view): trails reach its last point and taper there, otherwise
     * trail end would jump back a point step (B-2: 48 blocks). If path resumes, trails resume too.
     */
    private static void close(Far f, long now) {
        FlightTrack track = f.track;
        long last = track.lastTick();
        if (!f.started || f.style == null || track.covers(now - 1) || last > f.cursor) return;
        if (last > f.chainTick) put(f, POINTS, last, f.style, FarFlightView::light);
        finish(f, POINTS);
    }

    /** Current trails end at their last points. */
    private static void finish(Far f, TrailPoints points) {
        for (long c : f.chain) points.finish(c);
    }

    /**
     * The launch at path tick t (booster burning): while the engine's jet hits the ground before its Morton length, the ground's share of
     * the tick's products goes to the matter engine ({@link MatterGame#jet}), and that tick's trail points carry the rest
     * ({@link LaunchJet#pointMatter}). Ground from server chunk in packets ({@link FlightTrack#launchGround}: client
     * lacks distant chunk and not everyone has LOD terrain), otherwise client chunk height map, outside chunks
     * far-view terrain; unknown — none. Nozzle from phase (booster or cruise), jet backward along axis.
     */
    private static void launch(Far f, long t, ClientWeaponSpec.Stage stage) {
        ClientLevel lv = level;
        if (lv == null || !f.track.covers(t)) return;
        f.track.at(t, NOZZLE);
        f.track.offset(t, f.airframe.nozzle(stage), NOZZLE);
        // ground from server chunk (launcher on level ground, same under nozzle), otherwise own terrain
        double ground = f.track.launchGround();
        if (Double.isNaN(ground)) ground = ground(lv, NOZZLE[0], NOZZLE[2]);
        if (Double.isNaN(ground)) return;
        Vec3 fwd = f.track.forward(t);
        // flow at current thrust share (ramp-up, decay to separation)
        Motor motor = stage.flow();
        double share = motor == null ? 0 : LaunchJet.groundShare(motor, NOZZLE[1] - ground, -fwd.y);
        if (!(share > 0)) return;
        BlockPos under = BlockPos.containing(NOZZLE[0], ground - 0.5, NOZZLE[2]);
        GroundMaterial struck = GroundMaterial.of(lv.getBlockState(under));
        // the part of it the trail has in the air under the nozzle (pour) is not at the ground as well
        Trail trail = stage.trail();
        double speed = f.track.velocity(t).length() * 20, inverse = trail == null ? 0 : trail.inverseSpeed(speed, air.speed(NOZZLE[1]));
        double lands = trail == null ? 1 : LaunchJet.lands(LaunchJet.column(motor, NOZZLE[1] - ground, inverse), inverse * speed);
        // nor is its dust: that of the volume's share, for the tube has none
        double own = trail == null ? 0 : share(trail, speed, NOZZLE), column = own > 0 ? LaunchJet.column(motor, NOZZLE[1] - ground, inverse) : 0;
        f.under = struck != null ? struck : GroundMaterial.STONE;
        f.dust += LaunchJet.columnDust(motor, share, column, inverse * speed * own) / 20;
        MatterGame.jet(motor, NOZZLE[0], NOZZLE[1], NOZZLE[2], f.track.velocity(t), fwd.scale(-1), ground, f.under, lands, LaunchJet.lands(column, inverse * speed * own), Math.max(0, FlightTracks.now() - t));
        f.impinging = true;
        f.share = share;
        f.struck = ground;
        f.jetMotor = motor;
    }

    /**
     * A trail point's height above the ground under it at birth ({@code TrailPoints.clearance}, the wander's vertical bound,
     * {@link TrailModel#wander}): the client's terrain; where the client has none (the pad's chunk beyond the render distance,
     * no LOD tiles), a point whose jet strikes the ground takes the ground the jet strikes there
     * (the server's launch ground): unbounded, the oldest pad points bent 9–14 m down into the ground, a hook at the column's
     * foot. Unknown: no bound.
     *
     * @param under       ground under the point (first air), NaN — unknown
     * @param struck      ground the point's jet strikes, NaN — none
     */
    static double clearance(double y, double under, double struck) {
        double g = Double.isNaN(under) ? struck : under;
        return Double.isNaN(g) ? Double.POSITIVE_INFINITY : Math.max(0, y - g);
    }

    /** Ground height (first air) under (x, z): client chunk, otherwise map tiles ({@link FarTerrain}); NaN — unknown. */
    private static double ground(ClientLevel lv, double x, double z) {
        return heights == null ? Double.NaN : heights.at(Mth.floor(x), Mth.floor(z));
    }

    /**
     * Trail points at all nozzles at tick t: trail-law values from projectile speed this tick and air. Invisible
     * point (trail invisible at this speed and height) breaks trail: next visible point starts a new one.
     */
    private static void put(Far f, TrailPoints points, long t, Trail style, Light light) {
        // projectile speed from the track's velocity (FlightTrack): positions per client tick follow packet arrival,
        // so the path's last tick alternates 0.67× and 2× the flight, and with it each point's matter per metre, rise and width
        double speed = f.track.velocity(t).length() * 20;
        for (int k = 0, n = Math.min(MAX_NOZZLES, f.nozzles.size()); k < n; k++) {
            f.track.at(t, POS);
            f.track.offset(t, f.nozzles.get(k), POS);
            double u = air.speed(POS[1]), inv = style.inverseSpeed(speed, u);
            if (TrailModel.laid(speed, u)) TrailModel.birth(style, inv, POS[1], u, air, BIRTH);
            else BIRTH[0] = 0;
            if (BIRTH[0] <= 0) {
                points.finish(f.chain[k]);
                f.chain[k] = TrailPoints.NONE;
                continue;
            }
            double brunt = air.brunt();
            // the heat the ground takes rises there (the matter engine's), not along the trail: the point rises
            // by the share of heat it keeps (on the whole heat a column's base would rise 2–3 times higher than the column laid above
            // it: a fold). not physical (est.): linear in the kept share, the line thermal taken as the whole jet's, its eddies the
            // trail's width mixing what the cloud takes and what stays; an isolated thermal of the kept heat alone (rise ∝ its cube
            // root) puts a fifth of the rise in the first 0.7 % kept, a 35 m step over 7 m of path, a flat funnel on screen
            double kept = f.impinging ? 1 - f.share : 1;
            f.chain[k] = points.add(POS[0], POS[1], POS[2], t, style, light.at(POS[0], POS[1], POS[2]), f.owner, f.chain[k], (float) inv,
                    (float) (BIRTH[0] * 20), (float) (BIRTH[1] * 20), (float) u, (float) TrailModel.excess(POS[1], air),
                    (float) (kept * TrailModel.riseScale(style, inv, brunt)), (float) brunt, (float) air.stability());
            // jet strikes ground: the ground's share is the matter engine's, the trail carries of it only the nozzle's jet column
            int at = TrailPoints.index(f.chain[k]);
            points.ground[at] = f.impinging ? (float) f.share : 0;
            points.column[at] = f.impinging && f.jetMotor != null ? (float) LaunchJet.column(f.jetMotor, 0, inv) : 0;
            points.engine[at] = (float) share(style, speed, POS);
            points.path[TrailPoints.index(f.chain[k])] = f.path;
            ClientLevel lv = level;
            points.clearance[at] = (float) clearance(POS[1], lv == null ? Double.NaN : ground(lv, POS[0], POS[2]),
                    f.impinging ? f.struck : Double.NaN);
        }
        f.chainTick = t;
        f.started = true;
    }

    /**
     * World light at point: client has chunk — like a particle; otherwise open sky. Launch nozzle point may lie
     * in top ground block (ICBM nozzle on launcher one block below its top): inside solid block there is no
     * light, making column base nearly black — take light above it.
     */
    private static int light(double x, double y, double z) {
        ClientLevel lv = level;
        if (lv == null) return LightTexture.FULL_SKY;
        PROBE.set(x, y, z);
        if (!lv.getChunkSource().hasChunk(SectionPos.blockToSectionCoord(PROBE.getX()), SectionPos.blockToSectionCoord(PROBE.getZ()))) {
            return LightTexture.FULL_SKY;
        }
        for (int k = 0; k < 2 && lv.getBlockState(PROBE).isSolidRender(lv, PROBE); k++) PROBE.move(Direction.UP);
        return LevelRenderer.getLightColor(lv, PROBE);
    }

    /**
     * Projectile occlusion: ray every {@link #SIGHT_PERIOD} ticks, terrain beyond render distance, blocks within
     * (for glare); smooth visibility.
     */
    private static void sight(Far f, long now, Vec3 eye, double world) {
        f.visPrev = f.vis;
        f.openPrev = f.open;
        FlightTrack track = f.track;
        if (track.isDead()) return;
        // entity needs ray only for plume glare: no fire in this phase — skip it
        if (!track.fromServer() && !hasFlame(f, now - 1)) {
            f.sighted = false;
            return;
        }
        if (f.sighted && (now + f.owner) % SIGHT_PERIOD != 0 || !track.predict(now - 1, POS)) {
            f.vis += Mth.clamp(f.visTarget - f.vis, -FADE, FADE);
            f.open += Mth.clamp(f.openTarget - f.open, -FADE, FADE);
            return;
        }
        sightRay(f, eye, world);
    }

    private static void sightRay(Far f, Vec3 eye, double world) {
        double dx = POS[0] - eye.x, dz = POS[2] - eye.z;
        boolean inWorld = dx * dx + dz * dz <= world * world;
        boolean hidden = heights != null && !inWorld && Sightline.trace(heights, POS[0], POS[1], POS[2], eye.x, eye.y, eye.z).hidden() > HIDDEN;
        f.visTarget = hidden ? 0 : 1;
        f.openTarget = inWorld && blocked(eye, POS[0], POS[1], POS[2]) ? 0 : 1;
        if (!f.sighted) {
            f.vis = f.visPrev = f.visTarget;
            f.open = f.openPrev = f.openTarget;
        }
        f.sighted = true;
        f.vis += Mth.clamp(f.visTarget - f.vis, -FADE, FADE);
        f.open += Mth.clamp(f.openTarget - f.open, -FADE, FADE);
    }

    /** A feed samples occlusion at its own eye; it does not advance projectile paths. */
    public static void viewEye(Vec3 eye, double world) {
        long now = FlightTracks.now();
        if (FARS.isEmpty() || !viewRays.begin(now)) return;
        int size = FARS.size(), start = viewRays.cursor % size;
        for (int i = 0; i < size; i++) {
            int at = (start + i) % size;
            Far f = FARS.get(at);
            f.visPrev = f.vis;
            f.openPrev = f.open;
            if (f.track.isDead()) continue;
            if (!f.track.fromServer() && !hasFlame(f, now - 1)) {
                f.sighted = false;
                continue;
            }
            // Elapsed ticks, rather than owner parity: a 10 Hz feed can otherwise permanently miss
            // the odd phases of the primary renderer's four-tick stagger.
            if (viewRays.trace(now, f.sighted ? f.viewSight : -SIGHT_PERIOD, SIGHT_PERIOD)) {
                viewRays.cursor = (at + 1) % size;
                f.viewSight = now;
                if (f.track.predict(now - 1, POS)) sightRay(f, eye, world);
            } else {
                f.vis += Mth.clamp(f.visTarget - f.vis, -FADE, FADE);
                f.open += Mth.clamp(f.openTarget - f.open, -FADE, FADE);
            }
        }
    }

    /** Whether projectile has visible burning plume at tick t (at its altitude). */
    private static boolean hasFlame(Far f, long t) {
        f.track.at(t, POS);
        return f.look.stage(FlightPhase.byId(f.track.phase(t)), f.track.phaseAge(t), f.thrust).flame(POS[1], air.sea()) != null;
    }

    /** The eye sees a point: past terrain beyond the {@code world} blocks it has loaded, past blocks within them. */
    static boolean open(Vec3 eye, double x, double y, double z, double world) {
        double dx = x - eye.x, dz = z - eye.z;
        if (dx * dx + dz * dz <= world * world) return !blocked(eye, x, y, z);
        return heights == null || Sightline.trace(heights, x, y, z, eye.x, eye.y, eye.z).hidden() <= HIDDEN;
    }

    /** Client-world blocks occlude point from eye (ray to first block with a visual shape). */
    static boolean blocked(Vec3 eye, double x, double y, double z) {
        ClientLevel level = Minecraft.getInstance().level;
        return level != null && level.clip(new ClipContext(eye, new Vec3(x, y, z), ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                CollisionContext.empty())).getType() != HitResult.Type.MISS;
    }

    /**
     * Body position of projectile {@code id} at tick fraction {@code partial}, where far view draws it
     * ({@link #collect}: path, not latest packet); false — no path or no data for this instant.
     */
    public static boolean drawnAt(java.util.UUID id, float partial, double[] out) {
        FlightTrack track = FlightTracks.get(id);
        if (track == null) return false;
        double t = frameTime(partial);
        return !(track.isDead() && t >= track.deathTick()) && track.predict(t, out);
    }

    /** The far view draws this projectile's body in this frame, whole and alone: its entity, if there is one, does not. */
    public static boolean draws(java.util.UUID id, float partial) {
        FlightTrack track = FlightTracks.get(id);
        return track != null && !track.byEntity() && drawnAt(id, partial, AT);
    }

    private static final double[] AT = new double[3];

    /** Bank of projectile {@code id} there, degrees ({@link #drawnAt}); NaN: not drawn. */
    public static float drawnBank(java.util.UUID id, float partial) {
        if (!drawnAt(id, partial, new double[3])) return Float.NaN;
        float[] angles = new float[3];
        FlightTracks.get(id).angles(frameTime(partial), angles);
        return angles[2];
    }

    /** Frame time for paths: path tick plus fraction (as in {@link #collect}). */
    private static double frameTime(float partial) {
        return FlightTracks.now() - 1 + (frozen() ? 0 : partial);
    }

    /** Collect trails, bodies and plumes for frame; plumes also light frame smoke and trails (lights). */
    static void collect(FarView view, FarSprites out, FxLights lights) {
        lit = 0;
        litEye = 0;
        flights = 0;
        points = 0;
        nearest = null;
        flames = 0;
        flameOf = null;
        Arrays.fill(COUNT, 0);
        double t = frameTime(view.partial());
        Vec3 cam = view.camera();
        // each projectile's path to frame instant: how far its points remain in plume
        for (int k = 0, n = FARS.size(); k < n; k++) {
            Far f = FARS.get(k);
            f.framePath = f.path;
            if (f.flame > 0 && f.track.covers((long) Math.floor(t)) && f.track.predict(t, POS) && f.track.covers(f.cursor)) {
                f.track.at(f.cursor, NOZZLE);
                f.framePath += Math.sqrt(sq(POS[0] - NOZZLE[0]) + sq(POS[1] - NOZZLE[1]) + sq(POS[2] - NOZZLE[2]));
            }
        }
        collectTrails(view, out.quads(), t, POINTS, air);
        for (int k = 0, n = FARS.size(); k < n; k++) {
            Far f = FARS.get(k);
            FlightTrack track = f.track;
            if (track.isDead() && t >= track.deathTick() || track.drilling() || !track.predict(t, POS)) continue;
            ClientWeaponSpec.Stage stage = f.look.stage(FlightPhase.byId(track.phase(t)), track.phaseAge(t), f.thrust);
            // trail along real burn path continues after plume phase — trail still reaches nozzle
            Trail trail = laying(stage.trail(), f.style, f.path);
            if (trail != null && trail == f.style && f.started) {
                // trails reach nozzles: not yet visible there
                for (int j = 0, m = Math.min(MAX_NOZZLES, f.nozzles.size()); j < m; j++) {
                    long c = f.chain[j];
                    if (!POINTS.holds(c) || DRAWN[TrailPoints.index(c)] != frame || POINTS.last[TrailPoints.index(c)]) continue;
                    System.arraycopy(POS, 0, NOZZLE, 0, 3);
                    track.offset(t, f.nozzles.get(j), NOZZLE);
                    int ci = TrailPoints.index(c);
                    // trail matter at nozzle is still plume (projectile without plume: already smoke)
                    TrailModel.look(trail, 0, POINTS.inverse[ci], POINTS.ice[ci] / 20, POINTS.wind[ci], POINTS.excess[ci], POINTS.rise[ci],
                            POINTS.brunt[ci], POINTS.stability[ci], (1 - POINTS.engine[ci]) * TrailModel.emerged(0, f.flame), TrailModel.emerged(0, f.flame), LOOK);
                    node(HEAD + j, LOOK, NOZZLE[0] - cam.x, NOZZLE[1] - cam.y, NOZZLE[2] - cam.z, POINTS.light[ci], view, NOZZLE[0], NOZZLE[1], NOZZLE[2], 0, POINTS.engine[ci]);
                    EOWNER[HEAD + j] = f.owner;
                    if (DRAWN[ANCHOR[ci]] == frame) tube(out.quads(), NODES[ANCHOR[ci]], NODES[HEAD + j], ANCHOR[ci]);
                }
            }
            // entity present: its model draws body, PlumeRenderer plume jet; plume light here
            boolean entity = track.byEntity();
            double dx = POS[0] - cam.x, dy = POS[1] - cam.y, dz = POS[2] - cam.z;
            double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double tr = view.air(d, dy);
            float vis = Mth.lerp(view.partial(), f.visPrev, f.vis);
            // own engine invisible onboard: camera entity not drawn, no jet — no light either
            Flame flame = entity && onboard(track) ? null : stage.flame(POS[1], air.sea());
            double flamePx = 0, flameAlpha = 0;
            if (flame != null && vis > 0) {
                flameAt(track, t, -f.airframe.nozzle(stage).z() + flame.middle(), dx, dy, dz, OUT);
                // core share from body range, like entity renderer jet: together exactly one plume
                double bd = OUT[0], ft = view.air(bd, BACK[1]), core = flameCore(entity, view, d);
                int fc = flame.lightColor();
                float open = Mth.lerp(view.partial(), f.openPrev, f.open);
                double seen = flame.brightness() * view.exposure();
                // the jet itself is the near jet's model at any range (PlumeRenderer), not a disc of its area; the light model gives the
                // glare and veil in the eye
                out.light(BACK[0], BACK[1], BACK[2], flame.lightRadius(), seen * ft, ft, view.pixel(),
                        channel(fc, 0), channel(fc, 1), channel(fc, 2), 0, vis * open, LIGHT);
                if (vis * core > 0) {
                    ClientWeaponSpec.At jet = f.airframe.nozzle(stage);
                    PlumeRenderer.far(flame, (float) jet.y(), (float) jet.z(), (float) (vis * core),
                            ROTATION.rotationYXZ(-ANGLES[0] * Mth.DEG_TO_RAD, ANGLES[1] * Mth.DEG_TO_RAD, 0), POS[0], POS[1], POS[2], view, out);
                }
                // plume lights surrounding smoke and trails like a fireball, whether eye sees it or not
                lights.add(BACK[0], BACK[1], BACK[2], flame.lightRadius(), seen, Math.min(1, seen), channel(fc, 0), channel(fc, 1), channel(fc, 2));
                // also world and eye (HeatPass): no air attenuation to eye — pass computes it
                lit(BACK[0], BACK[1], BACK[2], -NOSE[0], -NOSE[1], -NOSE[2], flame, view.camera(), track.phaseAge(t) / 20,
                        flown(track, t, track.phaseAge(t)));
                flamePx = 2 * LIGHT[0] / (bd * view.pixel());
                flameAlpha = Math.min(1, LIGHT[2]) * vis * core;
                flames++;
                if (flameOf == null || bd < flameD) {
                    flameOf = f;
                    flameD = bd;
                    flameShare = core;
                    flameCorePx = flamePx;
                    flameCoreAlpha = flameAlpha;
                    flameGlarePx = 2 * LIGHT[3] / (bd * view.pixel());
                    flameVeilPx = 2 * LIGHT[4] / (bd * view.pixel());
                }
            }
            // entity body drawn by its model while within its own model render range, and passes to the far view before the edge fog eats it
            if (entity && d < FarView.entityReach(view.far())) {
                // other views and SAM missiles leave the body to the entity
                double size = f.look.size(), share = track.weapon == null || FxViews.secondary() ? 0 : FarView.bodyShare(dx, dy, dz, size, view.world(), ShaderPack.on());
                boolean had = track.tiled(), whole = share >= 1, has = false;
                if (share > 0 && inFrame(view, dx, dy, dz, d, FarModels.TILE_RADIUS * size)) {
                    pose(track, t, false);
                    // while the entity's own body stands there, before it: else its nearer half would hide the tile
                    has = out.model(f.model, POSE, dx, dy, dz, size, view.pixel(), view.up(), (float) (share * tr), had && whole ? 0 : FarModels.TILE_RADIUS * size);
                }
                if (!FxViews.secondary()) track.tiled(whole && has);
                // the atlas is full in this very frame and the entity has left its body out: the dot, and the entity again from the next frame on
                if (!had || has || !whole) continue;
            } else if (!FxViews.secondary()) track.tiled(false);
            if (inPass && inWorld(f, track, d, view.far())) continue;
            double length = f.look.size() / (d * view.pixel());
            double model = modelShare(length);
            if (model > 0 && vis > 0 && inFrame(view, dx, dy, dz, d, FarModels.TILE_RADIUS * f.look.size())) {
                f.coarse = f.coarse ? length < FarModels.FULL_ABOVE : length < FarModels.COARSE_BELOW;
                pose(track, t, f.coarse);
                if (!out.model(f.model, POSE, dx, dy, dz, f.look.size(), view.pixel(), view.up(), (float) (model * vis * tr), 0)) model = 0;
            } else {
                model = 0;
            }
            // an entity that comes now finds the tile there and leaves its body out from its first frame
            if (!entity && !FxViews.secondary()) track.tiled(model >= 1);
            body(f.look.area(), d, view.pixel(), OUT);
            int c = f.look.color();
            float a = (float) (OUT[1] * vis * tr * (1 - model)), lit = view.ambient();
            out.disc(dx, dy, dz, OUT[0], channel(c, 0) * lit, channel(c, 1) * lit, channel(c, 2) * lit, a);
            double bodyPx = 2 * OUT[0] / (d * view.pixel());
            flights++;
            // SAM also has distant path: sustain trail continues beyond entity range.
            COUNT[track.weapon == null ? SAM : track.bomber ? B2 : track.weapon.ordinal()]++;
            if (nearest == null || d < nearD) {
                nearest = f;
                nearD = d;
                nearT = tr;
                nearBody = bodyPx;
                nearBodyAlpha = a;
                nearFlame = flamePx;
                nearFlameAlpha = flameAlpha;
                nearModel = model > 0 ? length : 0;
                nearCoarse = f.coarse;
            }
        }
    }

    /** The game's own pass calls {@link #near} ({@code mixin.client.FlightBodiesMixin}); without it such a body stays a dot. */
    private static boolean inPass;

    /** Body the client has no entity of, too near for a tile: {@link #near} draws it. */
    private static boolean inWorld(Far f, FlightTrack track, double d, double far) {
        return !track.byEntity() && FarModels.tooNear(f.look.size(), d) && d < FarView.entityReach(far);
    }

    /**
     * In the game's own entity pass, after the last entity: bodies of far flights nearer than a tile takes, by the entities' buffers and render types, so
     * a shader pack lights and fogs them as entities. A B-2 is that near within 62 blocks, and beside a camera in the air it is there without an entity
     * until its chunk ticks: a dot of its area stood there.
     */
    public static void near(Vec3 cam, float partial, MultiBufferSource buffers) {
        inPass = true;
        double t = frameTime(partial), far = FarView.depthFar();
        for (int k = 0, n = FARS.size(); k < n; k++) {
            Far f = FARS.get(k);
            FlightTrack track = f.track;
            if (track.isDead() && t >= track.deathTick() || track.drilling() || !track.predict(t, POS)) continue;
            double dx = POS[0] - cam.x, dy = POS[1] - cam.y, dz = POS[2] - cam.z;
            if (!inWorld(f, track, Math.sqrt(dx * dx + dy * dy + dz * dz), far) || onboard(track)) continue;
            pose(track, t, false);
            PoseStack at = new PoseStack();
            at.translate(dx, dy, dz);
            at.mulPose(POSE.rotation(ROTATION));
            f.model.render(POSE, at, NEAR_PARTS.into(buffers, LightTexture.FULL_SKY));
        }
    }

    private static final WeaponModels.Buffers NEAR_PARTS = new WeaponModels.Buffers();

    /** Full trail-point pass into frame quads; without OpenGL, same entry used by screen check. */
    static void collectTrails(FarView view, SmokeTubes.Out out, double t, TrailPoints trail, Air air) {
        if (trail != lawTrail || air != lawAir) {
            Arrays.fill(LAW_T, Double.NaN);
            lawTrail = trail;
            lawAir = air;
        }
        frame++;
        seen = view;
        points = 0;
        Vec3 cam = view.camera();
        for (long s = trail.first(), end = trail.end(); s < end; s++) {
            int i = TrailPoints.index(s);
            Trail style = trail.style[i];
            if (style == null) continue;
            double age = Math.max(0, t - trail.birth[i]);
            if (age >= trail.life[i]) continue;
            double wx, wy, wz;
            if (share && LAW_T[i] == t && LAW_SERIAL[i] == s && LAW_BIRTH[i] == trail.birth[i]) {
                // another view of this frame laid the point's law already ({@link #LAW_T}): the same numbers
                int o = LAW * i;
                wx = LAWS[o];
                wy = LAWS[o + 1];
                wz = LAWS[o + 2];
                LOOK[1] = LAWS[o + 3];
                LOOK[4] = LAWS[o + 4];
                LOOK[5] = LAWS[o + 5];
                LOOK[6] = LAWS[o + 6];
            } else {
                law(trail, s, i, t, age, style, air);
                int o = LAW * i;
                wx = LAWS[o];
                wy = LAWS[o + 1];
                wz = LAWS[o + 2];
            }
            node(i, LOOK, wx - cam.x, wy - cam.y, wz - cam.z, trail.light[i], view, trail.x[i], trail.y[i], trail.z[i], age, trail.engine[i]);
            EOWNER[i] = trail.owner[i];
            points++;
            long p = trail.prev[i];
            int pi = trail.holds(p) ? TrailPoints.index(p) : -1;
            if (pi >= 0 && DRAWN[pi] == frame && DRAWN[ANCHOR[pi]] == frame) {
                if (anchor(trail, pi, i, LOOK[4])) {
                    extend(ANCHOR[pi], i);
                    ANCHOR[i] = i;
                } else {
                    ANCHOR[i] = ANCHOR[pi];
                }
            } else {
                ANCHOR[i] = i;
            }
        }
        finishRuns(out);
    }

    /**
     * Point i's (record number s) law at frame time t, age ticks old, into {@link #LAWS} ({@link #LAW} numbers: its place in the
     * world with rise, drift and bend, then its look's centre opacity, σ, extinction and albedo) and {@link #LOOK}.
     */
    static void law(TrailPoints trail, long s, int i, double t, double age, Trail style, Air air) {
        // point still in plume — its matter glows in it
        Far owner = BY_OWNER.get(trail.owner[i]);
        double smoke = owner == null || owner.track.isDead() ? 1 : TrailModel.emerged(owner.framePath - trail.path[i], owner.flame);
        // the ground's share of its products is the matter engine's; while jet strikes ground, nozzle-to-ground
        // column is jet itself (from current nozzle position); once jet leaves ground, column stays as it was
        if (trail.ground[i] > 0 && owner != null && owner.impinging && owner.jetMotor != null)
            trail.column[i] = (float) LaunchJet.column(owner.jetMotor, owner.framePath - trail.path[i], trail.inverse[i]);
        double mass = smoke * (trail.ground[i] > 0 ? LaunchJet.pointMatter(trail.ground[i], trail.column[i]) : 1);      // the volume has no ice
        TrailModel.look(style, age / 20, trail.inverse[i], trail.ice[i] / 20, trail.wind[i], trail.excess[i], trail.rise[i],
                trail.brunt[i], trail.stability[i], (1 - trail.engine[i]) * mass, mass, LOOK);
        double drift = trail.wind[i] * Math.max(0, age - LAG) / 20;
        // vortices larger than trail bend its axis: averaged Briggs plume is trail spreading plus axis wandering; one axis
        // for every point, one whose jet struck the ground too: an unbent point among bent ones would step the axis by a whole bend, as wide as the tube there
        bend(trail, i, style, age);
        double wx = trail.x[i] + air.wind().x() * drift + BEND[0];
        double wy = trail.y[i] + LOOK[2] + BEND[1];
        double wz = trail.z[i] + air.wind().z() * drift + BEND[2];
        int o = LAW * i;
        LAWS[o] = wx;
        LAWS[o + 1] = wy;
        LAWS[o + 2] = wz;
        LAWS[o + 3] = LOOK[1];
        LAWS[o + 4] = LOOK[4];
        LAWS[o + 5] = LOOK[5];
        LAWS[o + 6] = LOOK[6];
        LAW_T[i] = t;
        LAW_SERIAL[i] = s;
        LAW_BIRTH[i] = trail.birth[i];
    }

    /**
     * Each point's law at a frame time, shared by every view of that frame (the player's and any other world render in it, a camera
     * feed's): its place in the world (rise, drift and bend) and its look's matter, width, depth and albedo, which no eye changes. A
     * view of the same frame time ({@code LAW_T[i] == t}, the same point by its record number and birth) takes them; each view lays
     * its own ends and pieces. Keyed on the point ring and the air they were laid with.
     */
    static final int LAW = 7;

    /** Forget the laws laid outside a frame ({@link #law} called directly, tests): no later view takes them. */
    static void forgetLaws() {
        Arrays.fill(LAW_T, Double.NaN);
    }
    static final double[] LAWS = new double[LAW * TrailPoints.CAPACITY];
    private static final double[] LAW_T = new double[TrailPoints.CAPACITY];
    private static final long[] LAW_SERIAL = new long[TrailPoints.CAPACITY], LAW_BIRTH = new long[TrailPoints.CAPACITY];

    static {
        Arrays.fill(LAW_T, Double.NaN);
    }

    @Nullable
    private static TrailPoints lawTrail;
    @Nullable
    private static Air lawAir;
    /** Views of one frame share the trail law; false — every view works it out (the check that they draw the same, tests). */
    static boolean share = true;

    /** Camera onboard this projectile (first-person view). */
    private static boolean onboard(FlightTrack track) {
        if (ua.zentix.scene.view.FxViews.secondary()) return false;
        Minecraft mc = Minecraft.getInstance();
        Entity camera = mc.getCameraEntity();
        return camera != null && mc.options.getCameraType().isFirstPerson() && camera.getUUID().equals(track.id);
    }

    /** Model pose at t from path (position already in {@link #POS}). */
    private static void pose(FlightTrack track, double t, boolean coarse) {
        ProjectilePose p = POSE;
        p.x = POS[0];
        p.y = POS[1];
        p.z = POS[2];
        track.angles(t, ANGLES);
        p.yaw = ANGLES[0];
        p.pitch = ANGLES[1];
        p.roll = ANGLES[2];
        p.phase = FlightPhase.byId(track.phase(t));
        p.phaseAge = (float) track.phaseAge(t);
        p.age = (float) track.age(t);
        track.aim(t, AIM);
        p.aimX = AIM[0];
        p.aimY = AIM[1];
        p.aimZ = AIM[2];
        p.coarse = coarse;
    }

    /**
     * Frame plumes for world light ({@link #heat}): eye-relative centre, jet axis, centre height above ground,
     * axial path from nozzle exit to ground, seconds burning, straight-line projectile distance from ignition;
     * plume itself.
     */
    private static final int LIT_MAX = 16, LIT_STRIDE = 10;
    private static double[] LIT = new double[LIT_MAX * LIT_STRIDE], LIT_W = new double[LIT_MAX];
    private static Flame[] LIT_FLAME = new Flame[LIT_MAX];
    private static int lit;
    /** Light of all frame plumes at eye. */
    private static double litEye;

    /**
     * Straight-line projectile distance from where current flight phase burned age ticks ago to position at t,
     * blocks; position absent from path memory — infinity (hot jet gas then no shorter than its law).
     */
    private static double flown(FlightTrack track, double t, double age) {
        double from = t - age;
        if (from < track.start() || !track.covers(from) || !track.predict(t, FLOWN_AT)) return Double.POSITIVE_INFINITY;
        double x = FLOWN_AT[0], y = FLOWN_AT[1], z = FLOWN_AT[2];
        track.at(from, FLOWN_AT);
        return Math.sqrt((x - FLOWN_AT[0]) * (x - FLOWN_AT[0]) + (y - FLOWN_AT[1]) * (y - FLOWN_AT[1]) + (z - FLOWN_AT[2]) * (z - FLOWN_AT[2]));
    }

    private static final double[] FLOWN_AT = new double[3];

    /**
     * Plume flame centred at (x, y, z) relative to eye cam, with nozzle jet axis (jx, jy, jz), enters frame world
     * light; burning burn seconds, projectile travelled flown blocks since ignition.
     */
    static void lit(double x, double y, double z, double jx, double jy, double jz, Flame flame, Vec3 cam, double burn, double flown) {
        double lr = flame.lightRadius(), w = flame.brightness() * lr * lr / Math.max(x * x + y * y + z * z, lr * lr);
        // eye gets all plumes; world gets most noticeable at eye (pass takes four)
        litEye += w;
        int slot = lit;
        if (lit >= LIT_MAX) {
            slot = 0;
            for (int i = 1; i < LIT_MAX; i++) if (LIT_W[i] < LIT_W[slot]) slot = i;
            if (w <= LIT_W[slot]) return;
        } else {
            lit++;
        }
        LIT_W[slot] = w;
        ClientLevel lv = level;
        double ground = lv == null ? Double.NaN : ground(lv, x + cam.x, z + cam.z);
        int o = LIT_STRIDE * slot;
        LIT[o] = x;
        LIT[o + 1] = y;
        LIT[o + 2] = z;
        LIT[o + 3] = jx;
        LIT[o + 4] = jy;
        LIT[o + 5] = jz;
        LIT[o + 6] = Double.isNaN(ground) ? lr : Math.max(lr, y + cam.y - ground);
        // where jet axis enters ground: first block below nozzle exit that holds jet (like MOTION_BLOCKING height map:
        // solid or fluid), from blocks down from nozzle, not height map: under canopy or roof it is above nozzle
        double mid = flame.middle(), nx = x - jx * mid + cam.x, ny = y - jy * mid + cam.y, nz = z - jz * mid + cam.z;
        double under = lv == null || jy > -1e-6 ? Double.NaN : floorBelow(lv, nx, ny, nz);
        // deeper uses height map at nozzle (hundreds-of-metres hot-gas jet directed downward even from altitude;
        // ⚠ ground under nozzle, not where inclined axis meets it)
        if (Double.isNaN(under) && lv != null && jy <= -1e-6) under = ground(lv, nx, nz);
        LIT[o + 7] = Double.isNaN(under) ? Double.POSITIVE_INFINITY : Math.max(0, ny - under) / -jy;
        LIT[o + 8] = burn;
        LIT[o + 9] = flown;
        LIT_FLAME[slot] = flame;
    }

    /** Blocks to search down from nozzle for ground under jet. */
    static final int FLOOR_DEPTH = 64;
    private static final BlockPos.MutableBlockPos FLOOR = new BlockPos.MutableBlockPos();

    /**
     * Top of first world block under (x, y, z) that holds jet (solid or fluid); NaN — none within
     * {@link #FLOOR_DEPTH} blocks or no chunk. Nozzle block itself excluded: on ignition nozzle may lie in launcher block.
     */
    static double floorBelow(ClientLevel lv, double x, double y, double z) {
        int bx = Mth.floor(x), by = Mth.floor(y), bz = Mth.floor(z);
        if (lv.getChunkSource().getChunkNow(bx >> 4, bz >> 4) == null) return Double.NaN;
        for (int k = 1; k <= FLOOR_DEPTH && by - k >= lv.getMinBuildHeight(); k++) {
            BlockState st = lv.getBlockState(FLOOR.set(bx, by - k, bz));
            if (Heightmap.Types.MOTION_BLOCKING.isOpaque().test(st)) return by - k + 1;
        }
        return Double.NaN;
    }

    /**
     * Frame plume light on world ({@link HeatPass.Frame#jet}: nozzle-to-Draper-point jet parts) and at next frame's
     * eye ({@link #flamesAtEye}), hot jet gas as shimmer ({@link HeatPass.Frame#exhaust}); air air, 1/block.
     */
    static void heat(HeatPass.Frame heat, double air) {
        for (int i = 0; i < lit; i++) {
            int o = LIT_STRIDE * i;
            // plumes already entered this frame's eye through previous frame ({@link #flamesAtEye})
            heat.jet(LIT[o], LIT[o + 1], LIT[o + 2], LIT[o + 3], LIT[o + 4], LIT[o + 5], LIT_FLAME[i], air, LIT[o + 6], LIT[o + 7]);
            heat.exhaust(LIT[o], LIT[o + 1], LIT[o + 2], LIT[o + 3], LIT[o + 4], LIT[o + 5], LIT_FLAME[i], LIT[o + 7], LIT[o + 8], LIT[o + 9]);
            LIT_FLAME[i] = null;
        }
        flamesAtEye = litEye;
        lit = 0;
        litEye = 0;
    }

    /** Plume light at eye in last collected frame (linear, white wall at noon — 1). */
    private static double flamesAtEye;

    static double flamesAtEye() {
        return flamesAtEye;
    }

    /** Sphere radius r centred at (dx, dy, dz), distance d, at least partly in frame (cone to screen corner). */
    static boolean inFrame(FarView view, double dx, double dy, double dz, double d, double r) {
        double angle = view.edge() + Math.asin(Math.min(1, r / d));
        if (angle >= Math.PI) return true;
        Vector3f f = view.forward();
        return (dx * f.x() + dy * f.y() + dz * f.z()) / d >= Math.cos(angle);
    }

    /**
     * Plume light-core share at distance d: packet path uses all (no jet), entity uses from 0.8 render distance
     * ({@link FarView#farShare}); nearer, core is its jet ({@code PlumeRenderer} fades by same share). Glare and
     * veil at any range: exactly one plume at render edge.
     */
    static double flameCore(boolean entity, FarView view, double d) {
        return entity ? view.farShare(d) : 1;
    }

    /**
     * Plume centre back blocks behind body along nose axis ({@link #BACK}, camera-relative); out[0] its range.
     * Axis follows path yaw and pitch, like nearby model and jet ({@code ProjectilePose#rotation}), not motion:
     * on ignition projectile still stands, so light would lie in body centre.
     */
    private static void flameAt(FlightTrack track, double t, double back, double dx, double dy, double dz, double[] out) {
        track.angles(t, ANGLES);
        double yaw = Math.toRadians(ANGLES[0]), pitch = Math.toRadians(ANGLES[1]);
        double nx = -Math.sin(yaw) * Math.cos(pitch), ny = -Math.sin(pitch), nz = Math.cos(yaw) * Math.cos(pitch);
        NOSE[0] = nx;
        NOSE[1] = ny;
        NOSE[2] = nz;
        BACK[0] = dx - nx * back;
        BACK[1] = dy - ny * back;
        BACK[2] = dz - nz * back;
        out[0] = Math.max(1e-3, Math.sqrt(BACK[0] * BACK[0] + BACK[1] * BACK[1] + BACK[2] * BACK[2]));
    }


    /**
     * Trail end into slot: where it is from the eye, the law's smoke there ({@code look}: width, extinction per metre, below the visibility threshold none, albedo),
     * the world's light, where in the world its matter was born and how long ago, ticks, and the volume's share of the trail there.
     */
    private static void node(int slot, double[] look, double dx, double dy, double dz, int light, FarView view, double x, double y, double z, double ticks, double engine) {
        SmokeTubes.Node n = NODES[slot];
        if (n == null) NODES[slot] = n = new SmokeTubes.Node();
        n.x = dx;
        n.y = dy;
        n.z = dz;
        n.bornX = x;
        n.bornY = y;
        n.bornZ = z;
        n.age = ticks / 20;
        n.light = light;
        SmokeTubes.look(view, n, look[4], look[1] > 0 ? look[5] : 0, 1);
        n.torn = Math.max(n.torn, handed(engine, n.extinction / (Math.sqrt(2 * Math.PI) * n.sigma)));
        // the engine's smoke of the same albedo ({@code fx.smoke.Matter.of}): soot and drops, by what look.csh gives back of them
        double soot = Math.clamp((1 - look[6]) / (1 - ua.zentix.incoming.client.fx.smoke.CloudModel.SOOT_W), 0, 1);
        n.r = (float) (.93 + (.17 - .93) * soot);
        n.g = (float) (.93 + (.16 - .93) * soot);
        n.b = (float) (.93 + (.155 - .93) * soot);
        DRAWN[slot] = frame;
    }

    /** The straight run of trail ({@link #extend}) that ends at a node: where it starts, the node before, in the frame {@code RUN_AT}. */
    private static final int[] RUN = new int[ENDS], RUN_PREV = new int[ENDS], RUN_AT = new int[ENDS];
    private static int[] runEnds = new int[64];
    private static int openRuns;
    /** The frame's runs, from and to, and at each node where the run into it starts and the one out of it ends (−1: none). */
    private static int[] laidA = new int[64], laidB = new int[64];
    private static int laidRuns;
    private static final int[] INTO = new int[ENDS], OUT_OF = new int[ENDS];
    /** False: every node starts a piece of its own (the check that runs look the same). */
    static boolean runs = true;

    /**
     * The trail goes on from node a to node b. Pieces overlap by the width of their smoke, so the longer they are the less of the screen is drawn twice: a
     * piece takes in the next one while the nodes between lie on it to a share of the trail's width that no eye tells ({@link #straight}).
     */
    private static void extend(int a, int b) {
        boolean open = RUN_AT[a] == frame;
        if (open && runs && straight(a, b)) {
            RUN[b] = RUN[a];
        } else {
            if (open) lay(RUN[a], a);
            RUN[b] = a;
        }
        RUN_AT[a] = 0;
        RUN_PREV[b] = a;
        RUN_AT[b] = frame;
        if (openRuns == runEnds.length) runEnds = Arrays.copyOf(runEnds, 2 * runEnds.length);
        runEnds[openRuns++] = b;
    }

    private static void lay(int a, int b) {
        if (laidRuns == laidA.length) {
            laidA = Arrays.copyOf(laidA, 2 * laidRuns);
            laidB = Arrays.copyOf(laidB, 2 * laidRuns);
        }
        laidA[laidRuns] = a;
        laidB[laidRuns++] = b;
    }

    /** The runs nothing goes on from, then all of them into the frame, each knowing its neighbours. */
    private static void finishRuns(SmokeTubes.Out out) {
        for (int k = 0; k < openRuns; k++) {
            int b = runEnds[k];
            if (RUN_AT[b] != frame) continue;
            RUN_AT[b] = 0;
            lay(RUN[b], b);
        }
        openRuns = 0;
        for (int k = 0; k < laidRuns; k++) INTO[laidA[k]] = OUT_OF[laidB[k]] = -1;
        for (int k = 0; k < laidRuns; k++) {
            INTO[laidB[k]] = laidA[k];
            OUT_OF[laidA[k]] = laidB[k];
        }
        for (int k = 0; k < laidRuns; k++) curve(out, laidA[k], laidB[k]);
        laidRuns = 0;
    }

    /**
     * Turn at a node past which its runs are laid along a curve, rad. The smoke rounds a corner by its own width: two runs that meet at this angle draw a bend with
     * a radius of three widths of the trail, sharper ones a corner. And no piece of a curve is shorter than this many sigmas: it would only lie over its neighbours.
     */
    static final double CORNER = Math.toRadians(20);
    private static final double CURVE_PIECE = 1.5;
    private static final int CURVE_MOST = 8;
    private static final double[] WAY_A = new double[3], WAY_B = new double[3];
    private static final SmokeTubes.Node CURVE_A = new SmokeTubes.Node(), CURVE_B = new SmokeTubes.Node();

    /**
     * The run a–b into the frame. Where the trail turns at its ends it follows a curve that leaves each node the way the next run arrives there (Hermite, the
     * tangent through the neighbours): straight runs that meet at an angle showed a far column as a zigzag.
     */
    private static void curve(SmokeTubes.Out out, int a, int b) {
        SmokeTubes.Node p = NODES[a], q = NODES[b];
        double x = q.x - p.x, y = q.y - p.y, z = q.z - p.z, l = Math.sqrt(x * x + y * y + z * z), turn = 2 * Math.max(way(INTO[a], a, b, l, WAY_A), way(a, b, OUT_OF[b], l, WAY_B));
        // a turn too small for the screen has no corner
        int n = turn > CORNER && l > 2 * seen.pixel() * Math.sqrt(p.x * p.x + p.y * p.y + p.z * p.z)
                ? (int) Math.clamp(Math.min(Math.ceil(2 * turn / CORNER), l / (CURVE_PIECE * Math.max(p.sigma, q.sigma))), 1, CURVE_MOST) : 1;
        if (n == 1) {
            tube(out, p, q, a);
            return;
        }
        SmokeTubes.Node from = CURVE_A.copy(p), to = CURVE_B;
        for (int k = 1; k <= n; k++) {
            double t = (double) k / n, u = 1 - t, h1 = u * u * (1 + 2 * t), h2 = t * t * (3 - 2 * t), h3 = t * u * u, h4 = -t * t * u;
            to.between(p, q, t);
            to.x = h1 * p.x + h2 * q.x + h3 * WAY_A[0] + h4 * WAY_B[0];
            to.y = h1 * p.y + h2 * q.y + h3 * WAY_A[1] + h4 * WAY_B[1];
            to.z = h1 * p.z + h2 * q.z + h3 * WAY_A[2] + h4 * WAY_B[2];
            tube(out, from, to, a);
            from.copy(to);
        }
    }

    /**
     * The trail's way at the middle one of three nodes in a row, l long, into {@code out}: half between the runs that meet there (−1: no run there, the way of the one
     * there is). Returns how far it is from the run's own, as it is or as the eye sees it, whichever is more. A hairpin has no way: its runs stay straight.
     */
    private static double way(int before, int at, int after, double l, double[] out) {
        SmokeTubes.Node m = NODES[at], b = before < 0 ? m : NODES[before], c = after < 0 ? m : NODES[after];
        double ix = m.x - b.x, iy = m.y - b.y, iz = m.z - b.z, ox = c.x - m.x, oy = c.y - m.y, oz = c.z - m.z, i = Math.sqrt(ix * ix + iy * iy + iz * iz), o = Math.sqrt(ox * ox + oy * oy + oz * oz);
        if (!(i > 0) || !(o > 0) || ix * ox + iy * oy + iz * oz < -.5 * i * o) {
            // the run's own way
            boolean in = !(o > 0) || i > 0 && Math.abs(i - l) < Math.abs(o - l);
            double k = l / Math.max(in ? i : o, 1e-9);
            out[0] = k * (in ? ix : ox); out[1] = k * (in ? iy : oy); out[2] = k * (in ? iz : oz);
            return 0;
        }
        double x = ix / i + ox / o, y = iy / i + oy / o, z = iz / i + oz / o, w = l / Math.sqrt(x * x + y * y + z * z);
        out[0] = w * x; out[1] = w * y; out[2] = w * z;
        double turn = Math.acos(Math.clamp((ix * ox + iy * oy + iz * oz) / (i * o), -1, 1));
        // the same across the ray to the node
        double d2 = m.x * m.x + m.y * m.y + m.z * m.z, ir = (ix * m.x + iy * m.y + iz * m.z) / d2, or = (ox * m.x + oy * m.y + oz * m.z) / d2;
        ix -= ir * m.x; iy -= ir * m.y; iz -= ir * m.z;
        ox -= or * m.x; oy -= or * m.y; oz -= or * m.z;
        double si = Math.sqrt(ix * ix + iy * iy + iz * iz), so = Math.sqrt(ox * ox + oy * oy + oz * oz);
        // runs along the ray itself lie in one round spot
        if (si > .2 * i && so > .2 * o) turn = Math.max(turn, Math.acos(Math.clamp((ix * ox + iy * oy + iz * oz) / (si * so), -1, 1)));
        return .5 * turn;
    }

    /** Whether the nodes from the start of a's run to a lie on the line from there to b: their place, width and matter. */
    private static boolean straight(int a, int b) {
        SmokeTubes.Node s = NODES[RUN[a]], e = NODES[b];
        double dx = e.x - s.x, dy = e.y - s.y, dz = e.z - s.z, l2 = dx * dx + dy * dy + dz * dz;
        if (!(l2 > 0)) return false;
        // a piece too thin for the half-resolution target holds the tiles of its whole box on the screen at full resolution (HalfPass): so it stays short
        double pixels = seen.pixel() * Math.sqrt(sq(e.x) + sq(e.y) + sq(e.z));
        if (e.sigma < 4 * pixels && l2 > sq(256 * pixels)) return false;
        for (int m = a, n = 0; m != RUN[a]; m = RUN_PREV[m], n++) {
            if (n == RUN_MOST) return false;
            SmokeTubes.Node p = NODES[m];
            double px = p.x - s.x, py = p.y - s.y, pz = p.z - s.z, t = (px * dx + py * dy + pz * dz) / l2;
            if (t <= 0 || t >= 1) return false;
            double off = sq(px - t * dx) + sq(py - t * dy) + sq(pz - t * dz), pixel = seen.pixel() * Math.sqrt(sq(p.x) + sq(p.y) + sq(p.z));
            if (off > Math.max(sq(RUN_OFF * p.sigma), sq(.3 * pixel))) return false;
            if (Math.abs(s.sigma + t * (e.sigma - s.sigma) - p.sigma) > RUN_WIDER * p.sigma) return false;
            if (Math.abs(s.extinction + t * (e.extinction - s.extinction) - p.extinction) > RUN_DENSER * p.extinction) return false;
        }
        return true;
    }

    /** How far off a run's line its nodes may lie, in sigmas of the trail there, and in shares of its width and matter; most nodes in one. */
    private static final double RUN_OFF = .2, RUN_WIDER = .08, RUN_DENSER = .15;
    private static final int RUN_MOST = 12;

    private static void tube(SmokeTubes.Out out, SmokeTubes.Node p, SmokeTubes.Node q, int a) {
        SmokeTubes.piece(seen, out, p, q, SmokeTubes.noiseSeed(EOWNER[a]));
    }

    /**
     * Trail axis bend at point i aged age ticks into {@link #BEND}: interpolate bends computed at knots of the point's age
     * ({@link #knotAfter}, {@link TrailPoints#bend}). {@link TrailModel#wander} is the point's most expensive calculation, while
     * the axis moves on the time of its eddies' turnover (11.7 s and longer) and grows as the square root of age: knots an
     * eighth of the age apart, at most a second, follow it within 3 % of its swing (a knot every tick: 0.6 %, the law's own kinks;
     * FarFlightViewTest.bendKnotsFollowTheLaw)
     * at one call a second for a point older than 8 s, where every tick's call cost a 100-strike raid's launch clouds 1.8 ms of
     * the render thread at the 95th percentile.
     */
    private static void bend(TrailPoints trail, int i, Trail style, double age) {
        int k0 = trail.bendAge[i], o = 6 * i;
        float[] b = trail.bend;
        if (k0 < 0 || age < k0 || age >= knotAfter(k0)) {
            int k1 = k0 < 0 ? -1 : knotAfter(k0);
            if (k1 >= 0 && age >= k1 && age < knotAfter(k1)) {
                // the next interval: its start is the last one's end
                System.arraycopy(b, o + 3, b, o, 3);
                k0 = k1;
            } else {
                k0 = (int) Math.floor(age);
                wanderAt(trail, i, style, k0);
                b[o] = (float) BEND[0];
                b[o + 1] = (float) BEND[1];
                b[o + 2] = (float) BEND[2];
            }
            wanderAt(trail, i, style, knotAfter(k0));
            b[o + 3] = (float) BEND[0];
            b[o + 4] = (float) BEND[1];
            b[o + 5] = (float) BEND[2];
            trail.bendAge[i] = k0;
        }
        double f = (age - k0) / (knotAfter(k0) - k0);
        BEND[0] = b[o] + (b[o + 3] - b[o]) * f;
        BEND[1] = b[o + 1] + (b[o + 4] - b[o + 1]) * f;
        BEND[2] = b[o + 2] + (b[o + 5] - b[o + 2]) * f;
    }

    /** The bend's knot after age k ticks ({@link #bend}): an eighth of the age on, one tick at least, a second at most. */
    static int knotAfter(int k) {
        return k + Math.clamp(k / 8, 1, 20);
    }

    /**
     * Point i's {@link TrailModel#wander} at age ticks into {@link #BEND}, its bends no shorter than the trail's drawn nodes allow
     * ({@link #nodes}).
     */
    private static void wanderAt(TrailPoints trail, int i, Trail style, int age) {
        TrailModel.wander(BENDS ^ trail.owner[i] * 0x9E3779B97F4A7C15L, trail.path[i], age / 20.0, trail.stability[i], trail.wind[i],
                nodes(spacing(trail, i, style), TrailModel.sigma(style, age / 20.0, trail.inverse[i], trail.rise[i], trail.brunt[i],
                        trail.stability[i], trail.wind[i])), trail.clearance[i], BEND);
    }

    /**
     * Distance between the trail's drawn nodes at a point, m: its point spacing, or where pieces span several points the piece
     * ({@link #anchor}: the path grid's step, up to {@link #PIECE_WIDTHS} σ). Bends shorter than a few of these draw the straight
     * pieces between nodes as a zigzag (a 50 m bend on 128 m pieces at an old column's base, 10–110° turns per node).
     */
    static double nodes(double spacing, double sigma) {
        return Math.max(spacing, PIECE_WIDTHS * sigma);
    }

    /** Trail point spacing at point i, m: to previous point in same trail; absent — from laying speed. */
    private static double spacing(TrailPoints trail, int i, Trail style) {
        long p = trail.prev[i];
        if (!trail.holds(p)) return style.step() / (20.0 * trail.inverse[i]);
        int j = TrailPoints.index(p);
        return Math.sqrt(sq(trail.x[i] - trail.x[j]) + sq(trail.y[i] - trail.y[j]) + sq(trail.z[i] - trail.z[j]));
    }

    /**
     * Whether trail point i, after point p, closes a trail piece: it is the trail's last point, or the path from p to i crosses
     * a line of a fixed grid along the projectile's path whose step is about the trail's visible width there ({@link #PIECE_WIDTHS} σ
     * of the law, to the power of two below: a grid of whole steps never slides as the trail ages, and halves its pieces only when
     * the trail has doubled). Pieces shorter than the trail is wide lie over each other many deep and cost a screen each; bends smaller than its width do not show.
     */
    static boolean anchor(TrailPoints trail, int p, int i, double sigma) {
        if (trail.last[i]) return true;
        double step = Math.scalb(1.0, Math.getExponent(Math.max(PIECE_WIDTHS * sigma, 1e-3)));
        return Math.floor(trail.path[i] / step) != Math.floor(trail.path[p] / step);
    }

    /**
     * A trail piece is at least about this many σ of its tube long ({@link #anchor}: the grid step is the power of two at or below
     * it): the tube's visible width, ±2σ. A longer piece draws a booster's curving climb as a straight wedge.
     */
    static final double PIECE_WIDTHS = 4;


    /**
     * Whether the sphere of radius r at (x, y, z), distance d &gt; r from the eye, lies wholly outside the view's cone ({@link #inFrame}
     * without its arcsine): the angle θ from the gaze to the centre less the sphere's angular radius α exceeds the cone's half-angle,
     * cos(θ − α) = cos θ·cos α + sin θ·sin α below cos of it while θ &gt; α.
     */
    static boolean beside(FarView view, double x, double y, double z, double d, double r) {
        double edge = view.edge();
        if (edge >= 0.5 * Math.PI) return false;
        Vector3f f = view.forward();
        double c = (x * f.x() + y * f.y() + z * f.z()) / d, s = Math.sqrt(Math.max(0, 1 - c * c));
        double sa = r / d, ca = Math.sqrt(Math.max(0, 1 - sa * sa));
        if (c >= ca) return false;
        return c * ca + s * sa < Math.cos(edge);
    }

    // ---------------------------------------------------------------- pure visibility geometry (unit tests)

    /**
     * Model share in body look at length pixels: 0 below {@link FarModels#DOT_BELOW} (dot), 1 from
     * {@link FarModels#MODEL_FROM} (model), smooth between; remainder is dot.
     */
    static double modelShare(double length) {
        double k = (length - FarModels.DOT_BELOW) / (FarModels.MODEL_FROM - FarModels.DOT_BELOW);
        k = Math.max(0, Math.min(1, k));
        return k * k * (3 - 2 * k);
    }

    /**
     * Body at range d: circle radius and opacity ({@link Sight#body}) — circle matching mean silhouette
     * {@code area}.
     */
    static void body(double area, double d, double pixel, double[] out) {
        Sight.body(Math.sqrt(area / Math.PI), d, pixel, out);
    }

    private static double sq(double v) {
        return v * v;
    }

    private static float channel(int rgb, int channel) {
        return ((rgb >> (16 - 8 * channel)) & 255) / 255f;
    }

    // ---------------------------------------------------------------- state

    static boolean isEmpty() {
        return active == 0 && POINTS.isEmpty();
    }

    /**
     * Scenario log summary (once per second): distant projectile count and kinds; nearest one's range, air
     * transmittance, body (dot) and plume in pixels with opacity, model pixel length and detail copy, terrain
     * occlusion; trail points in frame.
     * Empty — nothing distant.
     */
    public static String describe() {
        if (isEmpty() || flights == 0 && points == 0 && flames == 0) return "";
        StringBuilder sb = new StringBuilder("projectiles ").append(flights);
        if (flights > 0) {
            sb.append(" (");
            String sep = "";
            for (int i = 0; i < COUNT.length; i++) {
                if (COUNT[i] == 0) continue;
                sb.append(sep).append(i == SAM ? "sam" : i == B2 ? "b2" : WeaponType.byId(i).getSerializedName()).append(' ').append(COUNT[i]);
                sep = ", ";
            }
            sb.append(')');
        }
        Far f = nearest;
        if (f != null) {
            sb.append(String.format(Locale.ROOT, "; nearest %s: %.0f blocks, t %.2f, body %.1f px α %.2f",
                    name(f.track), nearD, nearT, nearBody, nearBodyAlpha));
            if (nearModel > 0) sb.append(String.format(Locale.ROOT, ", model %.1f px (%s)", nearModel, nearCoarse ? "coarse" : "full"));
            if (nearFlame > 0) sb.append(String.format(Locale.ROOT, ", flame light %.1f px α %.2f", nearFlame, nearFlameAlpha));
            if (f.visTarget < 1) sb.append(", behind terrain");
        }
        Far g = flameOf;
        if (g != null) {
            sb.append(String.format(Locale.ROOT, "; flames %d, nearest %s (%s): %.0f blocks, light core %.1f px α %.2f (not drawn: the jet is) share %.2f, glare %.1f px, veil %.1f px",
                    flames, name(g.track), g.track.fromServer() ? "packets" : "entity", flameD, flameCorePx,
                    flameCoreAlpha, flameShare, flameGlarePx, flameVeilPx));
        }
        int sustain = 0, boost = 0, sustainInCone = 0;
        double sustainAlpha = 0;
        for (long serial = POINTS.first(); serial < POINTS.end(); serial++) {
            int i = TrailPoints.index(serial);
            if (DRAWN[i] != frame || POINTS.style[i] == null) continue;
            if (POINTS.style[i].motor() == ClientWeaponSpec.SAM_SUSTAIN) {
                sustain++;
                SmokeTubes.Node e = NODES[i];
                double d = Math.sqrt(sq(e.x) + sq(e.y) + sq(e.z));
                if (seen != null && d > 0 && inFrame(seen, e.x, e.y, e.z, d, 0)) {
                    sustainInCone++;
                    sustainAlpha = Math.max(sustainAlpha, -Math.expm1(-e.extinction / (Math.sqrt(2 * Math.PI) * e.sigma)) * seen.air(d, e.y));
                }
            }
            if (POINTS.style[i].motor() == ClientWeaponSpec.SAM_BOOST) boost++;
        }
        return sb.append("; trail ").append(points).append(" points (SAM boost ").append(boost).append(", sustain ").append(sustain)
                .append(", sustain axis in view cone ").append(sustainInCone).append(String.format(Locale.ROOT, ", alpha max %.3f)", sustainAlpha)).toString();
    }

    /** World exit or dimension change. */
    static void reset() {
        flamesAtEye = 0;
        lit = 0;
        litEye = 0;
        FARS.clear();
        BY_TRACK.clear();
        BY_OWNER.clear();
        POINTS.clear();
        Arrays.fill(LAW_T, Double.NaN);
        active = 0;
        flights = 0;
        points = 0;
        nearest = null;
        flames = 0;
        flameOf = null;
        level = null;
        heights = null;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private final Map<Far, Optics> optics = new IdentityHashMap<>();

        private static final class Optics {
            float visPrev = 1, vis = 1, visTarget = 1, openPrev = 1, open = 1, openTarget = 1;
            boolean sighted, coarse = true;
            long viewSight = -SIGHT_PERIOD;
            double framePath;

            void swap(Far f) {
                float vp = f.visPrev; f.visPrev = visPrev; visPrev = vp;
                float v = f.vis; f.vis = vis; vis = v;
                float vt = f.visTarget; f.visTarget = visTarget; visTarget = vt;
                float op = f.openPrev; f.openPrev = openPrev; openPrev = op;
                float o = f.open; f.open = open; open = o;
                float ot = f.openTarget; f.openTarget = openTarget; openTarget = ot;
                boolean s = f.sighted; f.sighted = sighted; sighted = s;
                long vs = f.viewSight; f.viewSight = viewSight; viewSight = vs;
                boolean c = f.coarse; f.coarse = coarse; coarse = c;
                double p = f.framePath; f.framePath = framePath; framePath = p;
            }
        }
        private SmokeTubes.Node[] NODES = new SmokeTubes.Node[ENDS];
        private int[] DRAWN = new int[ENDS];
        private int[] EOWNER = new int[ENDS];
        private int[] ANCHOR = new int[ENDS];
        private ViewRays viewRays = new ViewRays(FarBlasts.TRACES_PER_TICK, 0);
        private FarView seen;
        private int frame;
        private int[] COUNT = new int[SAM + 1];
        private int flights;
        private int points;
        private Far nearest;
        private double nearD;
        private double nearT;
        private double nearBody;
        private double nearBodyAlpha;
        private double nearFlame;
        private double nearFlameAlpha;
        private double nearModel;
        private boolean nearCoarse;
        private int flames;
        private Far flameOf;
        private double flameD;
        private double flameShare;
        private double flameCorePx;
        private double flameCoreAlpha;
        private double flameGlarePx;
        private double flameVeilPx;
        private double[] LIT = new double[LIT_MAX * LIT_STRIDE];
        private double[] LIT_W = new double[LIT_MAX];
        private Flame[] LIT_FLAME = new Flame[LIT_MAX];
        private int lit;
        private double litEye;
        private double flamesAtEye;

        public void swap() {
            ViewRays oldRays = FarFlightView.viewRays; FarFlightView.viewRays = viewRays; viewRays = oldRays;
            optics.keySet().removeIf(f -> f.seen != pass);
            for (Far f : FARS) optics.computeIfAbsent(f, ignored -> new Optics()).swap(f);
            SmokeTubes.Node[] oldNODES = FarFlightView.NODES; FarFlightView.NODES = NODES; NODES = oldNODES;
            int[] oldDRAWN = FarFlightView.DRAWN; FarFlightView.DRAWN = DRAWN; DRAWN = oldDRAWN;
            int[] oldEOWNER = FarFlightView.EOWNER; FarFlightView.EOWNER = EOWNER; EOWNER = oldEOWNER;
            FarView oldseen = FarFlightView.seen;
            FarFlightView.seen = seen;
            seen = oldseen;
            int[] oldANCHOR = FarFlightView.ANCHOR; FarFlightView.ANCHOR = ANCHOR; ANCHOR = oldANCHOR;
            int oldframe = FarFlightView.frame;
            FarFlightView.frame = frame;
            frame = oldframe;
            int[] oldCOUNT = FarFlightView.COUNT;
            FarFlightView.COUNT = COUNT;
            COUNT = oldCOUNT;
            int oldflights = FarFlightView.flights;
            FarFlightView.flights = flights;
            flights = oldflights;
            int oldpoints = FarFlightView.points;
            FarFlightView.points = points;
            points = oldpoints;
            Far oldnearest = FarFlightView.nearest;
            FarFlightView.nearest = nearest;
            nearest = oldnearest;
            double oldnearD = FarFlightView.nearD;
            FarFlightView.nearD = nearD;
            nearD = oldnearD;
            double oldnearT = FarFlightView.nearT;
            FarFlightView.nearT = nearT;
            nearT = oldnearT;
            double oldnearBody = FarFlightView.nearBody;
            FarFlightView.nearBody = nearBody;
            nearBody = oldnearBody;
            double oldnearBodyAlpha = FarFlightView.nearBodyAlpha;
            FarFlightView.nearBodyAlpha = nearBodyAlpha;
            nearBodyAlpha = oldnearBodyAlpha;
            double oldnearFlame = FarFlightView.nearFlame;
            FarFlightView.nearFlame = nearFlame;
            nearFlame = oldnearFlame;
            double oldnearFlameAlpha = FarFlightView.nearFlameAlpha;
            FarFlightView.nearFlameAlpha = nearFlameAlpha;
            nearFlameAlpha = oldnearFlameAlpha;
            double oldnearModel = FarFlightView.nearModel;
            FarFlightView.nearModel = nearModel;
            nearModel = oldnearModel;
            boolean oldnearCoarse = FarFlightView.nearCoarse;
            FarFlightView.nearCoarse = nearCoarse;
            nearCoarse = oldnearCoarse;
            int oldflames = FarFlightView.flames;
            FarFlightView.flames = flames;
            flames = oldflames;
            Far oldflameOf = FarFlightView.flameOf;
            FarFlightView.flameOf = flameOf;
            flameOf = oldflameOf;
            double oldflameD = FarFlightView.flameD;
            FarFlightView.flameD = flameD;
            flameD = oldflameD;
            double oldflameShare = FarFlightView.flameShare;
            FarFlightView.flameShare = flameShare;
            flameShare = oldflameShare;
            double oldflameCorePx = FarFlightView.flameCorePx;
            FarFlightView.flameCorePx = flameCorePx;
            flameCorePx = oldflameCorePx;
            double oldflameCoreAlpha = FarFlightView.flameCoreAlpha;
            FarFlightView.flameCoreAlpha = flameCoreAlpha;
            flameCoreAlpha = oldflameCoreAlpha;
            double oldflameGlarePx = FarFlightView.flameGlarePx;
            FarFlightView.flameGlarePx = flameGlarePx;
            flameGlarePx = oldflameGlarePx;
            double oldflameVeilPx = FarFlightView.flameVeilPx;
            FarFlightView.flameVeilPx = flameVeilPx;
            flameVeilPx = oldflameVeilPx;
            double[] oldLIT = FarFlightView.LIT;
            FarFlightView.LIT = LIT;
            LIT = oldLIT;
            double[] oldLIT_W = FarFlightView.LIT_W;
            FarFlightView.LIT_W = LIT_W;
            LIT_W = oldLIT_W;
            Flame[] oldLIT_FLAME = FarFlightView.LIT_FLAME;
            FarFlightView.LIT_FLAME = LIT_FLAME;
            LIT_FLAME = oldLIT_FLAME;
            int oldlit = FarFlightView.lit;
            FarFlightView.lit = lit;
            lit = oldlit;
            double oldlitEye = FarFlightView.litEye;
            FarFlightView.litEye = litEye;
            litEye = oldlitEye;
            double oldflamesAtEye = FarFlightView.flamesAtEye;
            FarFlightView.flamesAtEye = flamesAtEye;
            flamesAtEye = oldflamesAtEye;
        }
    }
}
