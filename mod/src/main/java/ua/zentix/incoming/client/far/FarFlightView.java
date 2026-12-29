package ua.zentix.incoming.client.far;

import ua.zentix.base.api.Sightline;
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
 * ribbons ({@link FxLights}).</li>
 * <li>Trail is a ribbon through nozzle path points ({@link TrailPoints}), shared near and far from launch to
 * trail end (tapers there): width, density, buoyancy and lifetime follow trail law ({@link TrailModel}) from
 * projectile speed when laying the point and air (world wind, stability); drifts with world wind and persists
 * after projectile passes or explodes. Occupies no particle slots: hundreds of salvo missiles do not tear trails.
 * Light uses world light map at point (outside loaded world, open sky). While booster jet strikes ground, the matter engine
 * takes the ground's share of the products ({@link LaunchJet}): of it those ticks' ribbon points carry only the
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
    /** Nozzle ribbon-end positions in frame cache (after point positions). */
    private static final int HEAD = TrailPoints.CAPACITY;
    /**
     * Point wind-drift lag, ticks: products leave jet without wind velocity and acquire it over 0.9/(1 − 0.9)
     * ticks (est.) (smoke-particle acceleration time with 0.9 drag per tick; ribbon and its volume move alike).
     */
    static final double LAG = 0.9 / (1 - 0.9);
    /** The farthest along the path a point's place is counted from, m: a capsule's pattern turns about that point as the eye moves. */
    static final double NEAR = 64;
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
    /**
     * Ribbon ends in frame ({@link FarSprites.End}, camera-relative; made on first use); ribbon cross vector (shared at segment
     * joints); frame numbers in which end and cross vector were computed.
     */
    private static final int ENDS = HEAD + MAX_NOZZLES;
    private static FarSprites.End[] END = new FarSprites.End[ENDS];
    private static float[] NX = new float[ENDS], NY = new float[ENDS], NZ = new float[ENDS];
    private static int[] DRAWN = new int[ENDS], ACROSS = new int[ENDS];
    /** Point's projectile: its trail's noise seed ({@code SmokeRibbons.noiseSeed}). */
    private static int[] EOWNER = new int[ENDS];
    /**
     * The end the ribbon's open piece starts from at each point ({@link #anchor}): the point itself where it closes a piece, else the
     * piece's start before it.
     */
    private static int[] ANCHOR = new int[ENDS];
    /** Frame look belongs to segments ({@link #segment}). */
    @Nullable
    private static FarView seen;
    private static final float[] JOINT = new float[3];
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
        /** The trail point the next ones' places are counted from ({@code TrailPoints.atX}), and the path there. */
        final double[] near = new double[3];
        double nearPath = Double.NaN;
        long seen;
        /** Path tick up to which points have been laid. */
        long cursor = -1;
        /** Current ribbons started (one per nozzle); last points, last-point tick and look. */
        boolean started;
        final long[] chain = new long[MAX_NOZZLES];
        long chainTick;
        @Nullable
        Trail style;
        /** Current ribbons' nozzles; whether from booster. */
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

        /** Ribbons ended: next point starts new ones. */
        void restart() {
            nearPath = Double.NaN;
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
        // the volume is gone (effects off, the engine stopped): the ribbon carries what it had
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
     * every trail-look step. Look or nozzles changed (booster burnt out): ribbons end with points at change tick,
     * new ones start there too; path discontinuity (history restarted) breaks ribbons.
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

    /** Width of a trail in cells of the volume between which it passes from ribbon to volume, and the age at which it is measured, s (est.). */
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
        if (cell == Double.POSITIVE_INFINITY || SmokeTubes.alone) return 0;
        double u = air.speed(p[1]), inv = style.inverseSpeed(speed, u);
        TrailModel.look(style, GROWN, inv, 0, u, TrailModel.excess(p[1], air), TrailModel.riseScale(style, inv, air.brunt()), air.brunt(), air.stability(), WIDE);
        double body = body(WIDE[1]); if (body == 0) return 0;
        double cells = 2.355 * WIDE[4] / Math.max(.5, cell * Math.sqrt(sq(p[0] - from.x) + sq(p[1] - from.y) + sq(p[2] - from.z)));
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
        for (int k = 0; k < n; k++) {
            f.track.at(t, POS);
            f.track.offset(t, f.nozzles.get(k), POS);
            double[] from = f.pour[on && k < f.pours ? k : MAX_NOZZLES];
            if (!on || k >= f.pours) { from[0] = POS[0] - v.x; from[1] = POS[1] - v.y; from[2] = POS[2] - v.z; }
            double own = share(style, speed, POS), way = Math.sqrt(sq(POS[0] - from[0]) + sq(POS[1] - from[1]) + sq(POS[2] - from[2]));
            if (own > 0 && way > 0) {
                double g = level == null ? Double.NaN : ground(level, POS[0], POS[2]), inverse = style.inverseSpeed(speed, air.speed(POS[1])), laid = inverse * way * 20 / dt;
                // of what the ground takes, the jet that carries it there hangs in the air when the nozzle is gone
                double kept = f.impinging ? LaunchJet.pointMatter(f.share, f.jetMotor == null ? 0 : LaunchJet.column(f.jetMotor, POS[1] - f.struck, inverse)) : 1;
                MatterGame.trail(motor, POS[0], POS[1], POS[2], new Vec3(POS[0] - from[0], POS[1] - from[1], POS[2] - from[2]), jet, dt / 20, 2 * style.sigma0(), laid * own,
                        kept, g, Math.max(0, FlightTracks.now() - t) + (long) dt - 1, f.owner * 31L + t);
            }
            System.arraycopy(POS, 0, f.pour[k], 0, 3);
        }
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
     * Path ended (projectile exploded or left view): ribbons reach its last point and taper there, otherwise
     * trail end would jump back a point step (B-2: 48 blocks). If path resumes, ribbons resume too.
     */
    private static void close(Far f, long now) {
        FlightTrack track = f.track;
        long last = track.lastTick();
        if (!f.started || f.style == null || track.covers(now - 1) || last > f.cursor) return;
        if (last > f.chainTick) put(f, POINTS, last, f.style, FarFlightView::light);
        finish(f, POINTS);
    }

    /** Current ribbons end at their last points. */
    private static void finish(Far f, TrailPoints points) {
        for (long c : f.chain) points.finish(c);
    }

    /**
     * The launch at path tick t (booster burning): while the engine's jet hits the ground before its Morton length, the ground's share of
     * the tick's products goes to the matter engine ({@link MatterGame#jet}), and that tick's ribbon points carry the rest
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
        MatterGame.jet(motor, NOZZLE[0], NOZZLE[1], NOZZLE[2], f.track.velocity(t), fwd.scale(-1), ground, struck != null ? struck : GroundMaterial.STONE, Math.max(0, FlightTracks.now() - t));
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
     * Ribbon points at all nozzles at tick t: trail-law values from projectile speed this tick and air. Invisible
     * point (trail invisible at this speed and height) breaks ribbon: next visible point starts a new one.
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
            // jet strikes ground: the ground's share is the matter engine's, the ribbon carries of it only the nozzle's jet column
            int at = TrailPoints.index(f.chain[k]);
            points.ground[at] = f.impinging ? (float) f.share : 0;
            points.column[at] = f.impinging && f.jetMotor != null ? (float) LaunchJet.column(f.jetMotor, 0, inv) : 0;
            points.engine[at] = (float) share(style, speed, POS);
            points.path[TrailPoints.index(f.chain[k])] = f.path;
            if (!(f.path - f.nearPath < NEAR)) {
                f.nearPath = f.path;
                System.arraycopy(POS, 0, f.near, 0, 3);
            }
            points.atX[at] = (float) (POS[0] - f.near[0]);
            points.atY[at] = (float) (POS[1] - f.near[1]);
            points.atZ[at] = (float) (POS[2] - f.near[2]);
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

    /** Frame time for paths: path tick plus fraction (as in {@link #collect}). */
    private static double frameTime(float partial) {
        return FlightTracks.now() - 1 + (frozen() ? 0 : partial);
    }

    /** Collect trails, bodies and plumes for frame; plumes also light frame smoke and ribbons (lights). */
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
        collectTrails(view, out, t, POINTS, air);
        for (int k = 0, n = FARS.size(); k < n; k++) {
            Far f = FARS.get(k);
            FlightTrack track = f.track;
            if (track.isDead() && t >= track.deathTick() || track.drilling() || !track.predict(t, POS)) continue;
            ClientWeaponSpec.Stage stage = f.look.stage(FlightPhase.byId(track.phase(t)), track.phaseAge(t), f.thrust);
            // trail along real burn path continues after plume phase — ribbon still reaches nozzle
            Trail trail = laying(stage.trail(), f.style, f.path);
            if (trail != null && trail == f.style && f.started) {
                // ribbons reach nozzles: not yet visible there
                for (int j = 0, m = Math.min(MAX_NOZZLES, f.nozzles.size()); j < m; j++) {
                    long c = f.chain[j];
                    if (!POINTS.holds(c) || DRAWN[TrailPoints.index(c)] != frame || POINTS.last[TrailPoints.index(c)]) continue;
                    System.arraycopy(POS, 0, NOZZLE, 0, 3);
                    track.offset(t, f.nozzles.get(j), NOZZLE);
                    int ci = TrailPoints.index(c);
                    // trail matter at nozzle is still plume (projectile without plume: already smoke)
                    TrailModel.look(trail, 0, POINTS.inverse[ci], POINTS.ice[ci] / 20, POINTS.wind[ci], POINTS.excess[ci], POINTS.rise[ci],
                            POINTS.brunt[ci], POINTS.stability[ci], (1 - POINTS.engine[ci]) * TrailModel.emerged(0, f.flame), TrailModel.emerged(0, f.flame), LOOK);
                    end(LOOK, NOZZLE[0] - cam.x, NOZZLE[1] - cam.y, NOZZLE[2] - cam.z, POINTS.light[ci], view, HEAD + j, f.framePath, 0);
                    if (SmokeTubes.on) {
                        node(HEAD + j, POINTS.engine[ci], NOZZLE[0], NOZZLE[1], NOZZLE[2], 0);
                        EOWNER[HEAD + j] = f.owner;
                        if (DRAWN[ANCHOR[ci]] == frame) tube(out.quads(), NODES[ANCHOR[ci]], NODES[HEAD + j], ANCHOR[ci]);
                    } else if (DRAWN[ANCHOR[ci]] == frame) segment(out, ANCHOR[ci], HEAD + j);
                }
            }
            // entity present: its model draws body, PlumeRenderer plume jet; plume light here
            boolean entity = !track.fromServer();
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
                // plume lights surrounding smoke and ribbons like a fireball, whether eye sees it or not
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
            // entity body drawn by its model while within its own model render range
            if (entity && d < FarView.entityReach(view.far())) continue;
            double length = f.look.size() / (d * view.pixel());
            double model = modelShare(length);
            if (model > 0 && vis > 0 && inFrame(view, dx, dy, dz, d, FarModels.TILE_RADIUS * f.look.size())) {
                f.coarse = f.coarse ? length < FarModels.FULL_ABOVE : length < FarModels.COARSE_BELOW;
                pose(track, t, f.coarse);
                if (!out.model(f.model, POSE, dx, dy, dz, f.look.size(), view.pixel(), view.up(), (float) (model * vis * tr))) model = 0;
            } else {
                model = 0;
            }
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
        // head pieces wait for no further piece
        flush(out);
    }

    /** Full trail-point pass into frame quads; without OpenGL, same entry used by screen check. */
    static void collectTrails(FarView view, SmokeRibbons.Out out, double t, TrailPoints trail, Air air) {
        if (trail != lawTrail || air != lawAir) {
            Arrays.fill(LAW_T, Double.NaN);
            lawTrail = trail;
            lawAir = air;
        }
        boolean tubes = SmokeTubes.on && out.quads() != null;
        frame++;
        seen = view;
        points = 0;
        skipped = 0;
        laid = 0;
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
            end(LOOK, wx - cam.x, wy - cam.y, wz - cam.z, trail.light[i], view, i, trail.path[i], age);
            END[i].atX = trail.atX[i];
            END[i].atY = trail.atY[i];
            END[i].atZ = trail.atZ[i];
            EOWNER[i] = trail.owner[i];
            if (tubes) node(i, trail.engine[i], trail.x[i], trail.y[i], trail.z[i], age);
            points++;
            long p = trail.prev[i];
            int pi = trail.holds(p) ? TrailPoints.index(p) : -1;
            if (pi >= 0 && DRAWN[pi] == frame && DRAWN[ANCHOR[pi]] == frame) {
                if (anchor(trail, pi, i, LOOK[4]) && (trail.last[i] || tubes || wide(END[ANCHOR[pi]], END[i]))) {
                    if (tubes) {
                        extend(ANCHOR[pi], i);
                        ANCHOR[i] = i;
                        continue;
                    }
                    if (START[ANCHOR[pi]] == frame) {
                        END[ANCHOR[pi]].tip = true;
                        cap(out, ANCHOR[pi], i, true);
                    }
                    // the last point of a trail: its piece drawn now, a tube's end beyond it
                    if (trail.last[i]) END[i].tip = true;
                    segment(out, ANCHOR[pi], i);
                    if (trail.last[i]) {
                        settle(out, i);
                        cap(out, i, ANCHOR[pi], false);
                    }
                    ANCHOR[i] = i;
                } else {
                    ANCHOR[i] = ANCHOR[pi];
                }
            } else {
                ANCHOR[i] = i;
                START[i] = frame;
            }
        }
        if (tubes) finishRuns(out);
        flush(out);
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
     * Ribbon end into frame cache slot ({@link FarSprites.Ribbons#end}): position (camera-relative), the law's tube (σ, extinction per
     * metre; below the visibility threshold none), its colour per opacity ({@code Smoke.perOpacity} of its albedo and depth), the
     * air's share to the eye, world light, place along the projectile's path, m, and age, ticks.
     */
    private static void end(double[] look, double dx, double dy, double dz, int light, FarView view, int slot, double along, double ticks) {
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz), sigma = look[4], e = look[1] > 0 ? look[5] : 0;
        FarSprites.End end = END[slot];
        if (end == null) END[slot] = end = new FarSprites.End();
        // the colour and the air's share only for an end a drawn piece takes ({@link #optics}): most of a raid's points lie off the frame
        FarSprites.Ribbons.end(end, dx, dy, dz, sigma, e, 0, 0, 0, 0, light, along, ticks, view.pixel());
        OPT_D[slot] = d;
        OPT_DY[slot] = dy;
        OPT_ALBEDO[slot] = look[6];
        OPT_TAU[slot] = sigma > 0 ? look[5] / (Math.sqrt(2 * Math.PI) * sigma) : 0;
        OPTICS[slot] = frame;
        HALF[slot] = end.half();
        // the smoke's albedo after delta-Eddington (its sun shade, FarSprites.End#albedo)
        double fw = ua.zentix.incoming.client.fx.plume.Smoke.ASYMMETRY * ua.zentix.incoming.client.fx.plume.Smoke.ASYMMETRY;
        end.albedo = (float) ((1 - fw) * look[6] / (1 - fw * look[6]));
        DRAWN[slot] = frame;
        if (!cull) optics(slot);
    }

    private static final SmokeTubes.Node[] NODES = new SmokeTubes.Node[ENDS];

    /** End {@code slot} as a tube's ({@link SmokeTubes}), its matter born at (x, y, z), {@code ticks} old; {@code engine}: the volume's share of the trail there. */
    private static void node(int slot, double engine, double x, double y, double z, double ticks) {
        SmokeTubes.Node n = NODES[slot];
        if (n == null) NODES[slot] = n = new SmokeTubes.Node();
        FarSprites.End e = END[slot];
        n.x = e.x;
        n.y = e.y;
        n.z = e.z;
        n.bornX = x;
        n.bornY = y;
        n.bornZ = z;
        n.sigma = e.sigma;
        n.extinction = e.tau * Math.sqrt(2 * Math.PI) * e.sigma;
        n.torn = Math.max(e.sparse, handed(engine, n.extinction / (Math.sqrt(2 * Math.PI) * n.sigma)));
        n.age = ticks / 20;
        n.light = e.light;
        // the engine's smoke of the same albedo ({@code fx.smoke.Matter.of}): soot and drops, by what look.csh gives back of them
        double soot = Math.clamp((1 - OPT_ALBEDO[slot]) / (1 - ua.zentix.incoming.client.fx.smoke.CloudModel.SOOT_W), 0, 1);
        n.r = (float) (.93 + (.17 - .93) * soot);
        n.g = (float) (.93 + (.16 - .93) * soot);
        n.b = (float) (.93 + (.155 - .93) * soot);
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
    private static void finishRuns(SmokeRibbons.Out out) {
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
        for (int k = 0; k < laidRuns; k++) curve(out.quads(), laidA[k], laidB[k]);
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
        SmokeTubes.piece(seen, out, p, q, SmokeRibbons.noiseSeed(EOWNER[a]));
    }

    /** End slot's colour per opacity and the air's share to the eye ({@link #end}), once a piece that may draw takes it. */
    private static void optics(int slot) {
        if (OPTICS[slot] != frame) return;
        OPTICS[slot] = 0;
        FarSprites.End end = END[slot];
        float c = FarSprites.Ribbons.colour(OPT_ALBEDO[slot], OPT_TAU[slot]);
        end.r = c;
        end.g = c;
        end.b = c;
        end.share = (float) seen.air(OPT_D[slot], OPT_DY[slot]);
    }

    /** {@link #optics}' inputs by end slot (frame {@link #OPTICS}: not yet taken), and each end's half-width ({@link #unseen}). */
    private static double[] OPT_D = new double[ENDS], OPT_DY = new double[ENDS], OPT_ALBEDO = new double[ENDS], OPT_TAU = new double[ENDS],
            HALF = new double[ENDS];
    private static int[] OPTICS = new int[ENDS];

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
     * Point i's {@link TrailModel#wander} at age ticks into {@link #BEND}, its bends no shorter than the ribbon's drawn nodes allow
     * ({@link #nodes}).
     */
    private static void wanderAt(TrailPoints trail, int i, Trail style, int age) {
        TrailModel.wander(BENDS ^ trail.owner[i] * 0x9E3779B97F4A7C15L, trail.path[i], age / 20.0, trail.stability[i], trail.wind[i],
                nodes(spacing(trail, i, style), TrailModel.sigma(style, age / 20.0, trail.inverse[i], trail.rise[i], trail.brunt[i],
                        trail.stability[i], trail.wind[i])), trail.clearance[i], BEND);
    }

    /**
     * Distance between the ribbon's drawn nodes at a point, m: its point spacing, or where pieces span several points the piece
     * ({@link #anchor}: the path grid's step, up to {@link #PIECE_WIDTHS} σ). Bends shorter than a few of these draw the straight
     * pieces between nodes as a zigzag (a 50 m bend on 128 m pieces at an old column's base, 10–110° turns per node).
     */
    static double nodes(double spacing, double sigma) {
        return Math.max(spacing, PIECE_WIDTHS * sigma);
    }

    /** Ribbon point spacing at point i, m: to previous point in same ribbon; absent — from laying speed. */
    private static double spacing(TrailPoints trail, int i, Trail style) {
        long p = trail.prev[i];
        if (!trail.holds(p)) return style.step() / (20.0 * trail.inverse[i]);
        int j = TrailPoints.index(p);
        return Math.sqrt(sq(trail.x[i] - trail.x[j]) + sq(trail.y[i] - trail.y[j]) + sq(trail.z[i] - trail.z[j]));
    }

    /**
     * Whether trail point i, after point p, closes a ribbon piece: it is the trail's last point, or the path from p to i crosses
     * a line of a fixed grid along the projectile's path whose step is about the trail's visible width there ({@link #PIECE_WIDTHS} σ
     * of the law, to the power of two below: a grid of whole steps never slides as the trail ages, and halves its pieces only when
     * the trail has doubled; {@link #wide} may still pass over a grid point for a frame as the drawn ends rise and drift, a shift
     * of a few pixels against strips tens of pixels wide). A piece shorter than its own width (3–5σ each side) is a sliver across the trail, and at a bend or the
     * launcher, where points lie metres apart, such slivers fan out from one point; bends smaller than the trail's width do not
     * show.
     */
    static boolean anchor(TrailPoints trail, int p, int i, double sigma) {
        if (trail.last[i]) return true;
        double step = Math.scalb(1.0, Math.getExponent(Math.max(PIECE_WIDTHS * sigma, 1e-3)));
        return Math.floor(trail.path[i] / step) != Math.floor(trail.path[p] / step);
    }

    /**
     * Whether the drawn piece from end a to end b is at least half as long as its strip is wide ({@link FarSprites.End#half}, the
     * larger end): the path grid ({@link #anchor}) measures the flight's path, while the drawn ends lie where rise, drift and bends
     * carry them, and a trail's first piece runs only to the next grid line; near the eye a thick young trail would otherwise lay
     * pieces of a few metres under strips 30–70 m wide, slivers whose ends' across lines cross into folds and straight cuts.
     */
    static boolean wide(FarSprites.End a, FarSprites.End b) {
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
        return Math.sqrt(dx * dx + dy * dy + dz * dz) >= Math.max(a.half(), b.half());
    }

    /**
     * A ribbon piece is at least about this many σ of its tube long ({@link #anchor}: the grid step is the power of two at or below
     * it): the tube's visible width, ±2σ. A longer piece draws a booster's curving climb as a straight wedge.
     */
    static final double PIECE_WIDTHS = 4;

    /** Frame in which each point started its trail's drawn part ({@link #cap}). */
    private static int[] START = new int[ENDS];

    /**
     * A drawn end of the trail at end s, its piece running to end b, as a tube's end ({@code SmokeRibbons.taper}: its depth falls along
     * it as across it): {@code start} — the trail's old end, laid before s; otherwise its last point, laid after s. A depth cut
     * straight across the strip's full width reads as a flat slab at the launcher; the last point's depth set to nothing tapers
     * over whatever its last piece measures, metres across a 40 m wide trail: a spike.
     */
    private static void cap(SmokeRibbons.Out out, int s, int b, boolean start) {
        FarView view = seen;
        FarSprites.End a = END[s], to = END[b];
        double dx = a.x - to.x, dy = a.y - to.y, dz = a.z - to.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (view == null || !(d > 1e-6)) return;
        double share = FarSprites.RibbonShape.shareAt(view.far(), a, to);
        // an end off the frame lays nothing: a trail's last end leaves nothing for others, its first one only the across vector its
        // first piece starts with, worked out if that piece is drawn (capNow)
        if (cull && unseenPiece(view, s, s)) {
            skipped++;
            if (!start) return;
            CAP[s] = frame;
            CAP_U[3 * s] = dx / d;
            CAP_U[3 * s + 1] = dy / d;
            CAP_U[3 * s + 2] = dz / d;
            CAP_SHARE[s] = share;
            CAP_OUT[s] = out;
            return;
        }
        laid++;
        optics(s);
        if (!start) {
            resolve(s);
            if (ACROSS[s] != frame) return;
            JOINT[0] = NX[s];
            JOINT[1] = NY[s];
            JOINT[2] = NZ[s];
        }
        lay(out, s, dx / d, dy / d, dz / d, start, share);
    }

    /** A trail end's tube end at s along the unit (ux, uy, uz) ({@link #cap}); a first end keeps its across vector for its piece. */
    private static void lay(SmokeRibbons.Out out, int s, double ux, double uy, double uz, boolean start, double share) {
        SmokeRibbons.taper(seen, out, END[s], ux, uy, uz, start, share, SmokeRibbons.noiseSeed(EOWNER[s]), JOINT);
        if (start && !Float.isNaN(JOINT[0])) {
            NX[s] = JOINT[0];
            NY[s] = JOINT[1];
            NZ[s] = JOINT[2];
            ACROSS[s] = frame;
        }
    }

    /** The first end {@link #cap} skipped at s, laid now: its first piece is drawn and takes its across vector. */
    private static void capNow(int s) {
        if (CAP[s] != frame) return;
        CAP[s] = 0;
        SmokeRibbons.Out out = CAP_OUT[s];
        CAP_OUT[s] = null;
        optics(s);
        lay(out, s, CAP_U[3 * s], CAP_U[3 * s + 1], CAP_U[3 * s + 2], true, CAP_SHARE[s]);
    }

    /** {@link #cap}'s skipped first ends: frame, direction, strip share and the frame's output. */
    private static int[] CAP = new int[ENDS];
    private static double[] CAP_U = new double[3 * ENDS], CAP_SHARE = new double[ENDS];
    private static SmokeRibbons.Out[] CAP_OUT = new SmokeRibbons.Out[ENDS];

    /**
     * Ribbon piece between frame-cache ends a and b ({@code SmokeRibbons.ribbon}: into the frame's plan and fill budget), drawn once the
     * piece out of b is known or the frame's trails are done ({@link #flush}): at a node both pieces take the bisector of their own
     * across vectors (a mitre, {@link #join}), so a bend skews neither. With the previous piece's own across vector at the joint,
     * a 44° bend skews the next piece, as long as the strip is wide, into a triangle across the trail whose overlap with its
     * neighbour draws a bright needle.
     */
    private static void segment(SmokeRibbons.Out out, int a, int b) {
        if (seen == null) return;
        if (PEND_AT[a] == frame && PEND[a] >= 0) join(out, PEND[a], a, b);
        PEND[b] = a;
        PEND_AT[b] = frame;
        if (pendings == PENDING.length) PENDING = java.util.Arrays.copyOf(PENDING, 2 * PENDING.length);
        PENDING[pendings++] = b;
    }

    /**
     * Node a between the waiting piece p–a and the new piece a–b: a mitre ({@link #mitre}), but at a hairpin each piece ends there
     * as a tube does.
     */
    private static void join(SmokeRibbons.Out out, int p, int a, int b) {
        FarSprites.End e0 = END[p], e1 = END[a], e2 = END[b];
        PEND[a] = -1;
        if (cull && unseen(seen, p, a) && unseen(seen, a, b)) {
            // neither piece can draw, nor the hairpin's tube ends at a: the node is worked out only if the piece a–b is (rejoin)
            skipped++;
            DEFER[a] = frame;
            DEFER_FROM[a] = p;
            REJOIN[a] = frame;
            REJOIN_P[a] = p;
            REJOIN_B[a] = b;
            REJOIN_TIP[a] = e2.tip;
            return;
        }
        if (mitre(e0, e1, e2)) {
            e1.strip = (float) Math.min(FarSprites.RibbonShape.stripShare(seen.far(), e0, e1),
                    FarSprites.RibbonShape.stripShare(seen.far(), e1, e2));
            draw(out, p, a);
            return;
        }
        double l1 = Math.sqrt(sq(e1.x - e0.x) + sq(e1.y - e0.y) + sq(e1.z - e0.z)), l2 = Math.sqrt(sq(e2.x - e1.x) + sq(e2.y - e1.y) + sq(e2.z - e1.z));
        e1.tip = true;
        draw(out, p, a);
        resolve(a);
        optics(a);
        if (l1 > 1e-6 && ACROSS[a] == frame) {
            JOINT[0] = NX[a];
            JOINT[1] = NY[a];
            JOINT[2] = NZ[a];
            SmokeRibbons.taper(seen, out, e1, (e1.x - e0.x) / l1, (e1.y - e0.y) / l1, (e1.z - e0.z) / l1, false,
                    FarSprites.RibbonShape.shareAt(seen.far(), e1, e0), SmokeRibbons.noiseSeed(EOWNER[a]), JOINT);
        }
        ACROSS[a] = 0;
        if (l2 > 1e-6) {
            SmokeRibbons.taper(seen, out, e1, (e1.x - e2.x) / l2, (e1.y - e2.y) / l2, (e1.z - e2.z) / l2, true,
                    FarSprites.RibbonShape.shareAt(seen.far(), e1, e2), SmokeRibbons.noiseSeed(EOWNER[a]), JOINT);
            if (!Float.isNaN(JOINT[0])) {
                NX[a] = JOINT[0];
                NY[a] = JOINT[1];
                NZ[a] = JOINT[2];
                ACROSS[a] = frame;
            }
        }
    }

    /**
     * Mitres node e1 between pieces e0–e1 and e1–e2 ({@link FarSprites.End#miterX}): both take the bisector of their across vectors
     * and the trail's mean direction for their shading; the side inside a sharp turn is shortened so neither piece's inner side
     * folds (each end takes at most {@link #FOLD} of its length), as a bent tube's inner side crowds (pieces ending apart cross at a
     * booster's turn to cruise and draw two layers shaded apart: thin straight lines across the trail). False — a hairpin
     * ({@link #HAIRPIN}).
     */
    static boolean mitre(FarSprites.End e0, FarSprites.End e1, FarSprites.End e2) {
        double[] n1 = N1, n2 = N2;
        double l1 = across(e0, e1, n1), l2 = across(e1, e2, n2), c = n1[0] * n2[0] + n1[1] * n2[1] + n1[2] * n2[2];
        if (!(c > HAIRPIN && l1 > 1e-6 && l2 > 1e-6)) return false;
        double mx = n1[0] + n2[0], my = n1[1] + n2[1], mz = n1[2] + n2[2], m = Math.sqrt(mx * mx + my * my + mz * mz);
        mx /= m;
        my /= m;
        mz /= m;
        double half = mx * n1[0] + my * n1[1] + mz * n1[2], sin = Math.sqrt(Math.max(0, 1 - half * half));
        // as wide across each piece as elsewhere, the outer corner bevelled past a right angle
        double scale = Math.min(1 / half, MITER_MAX);
        e1.miterX = (float) (mx * scale);
        e1.miterY = (float) (my * scale);
        e1.miterZ = (float) (mz * scale);
        // the side inside the turn (the trail turns toward it) keeps what leaves each piece's inner side at least half its length
        double t1x = (e1.x - e0.x) / l1, t1y = (e1.y - e0.y) / l1, t1z = (e1.z - e0.z) / l1;
        double t2x = (e2.x - e1.x) / l2, t2y = (e2.y - e1.y) / l2, t2z = (e2.z - e1.z) / l2;
        double toward = (t2x - t1x) * mx + (t2y - t1y) * my + (t2z - t1z) * mz, reach = e1.half() * scale;
        // each piece's length as the eye sees it, across the ray to the node: a piece seen nearly along itself is a sliver on
        // screen however long it is, and its ends' edges turning by the bend cross inside the strip unless its inner side is that
        // short (a quad whose end edges cross is a bow-tie, drawn twice: a needle across the column); never 0, which means no
        // shortening at all
        double keep = sin > 1e-9 && reach > 0 ? Math.clamp(FOLD * Math.min(seenLength(e1, t1x, t1y, t1z, l1), seenLength(e1, t2x, t2y, t2z, l2))
                / (sin * reach), 1e-3, 1) : 1;
        e1.miterIn = keep < 1 ? (float) (toward >= 0 ? keep : -keep) : 0;
        double tx = t1x + t2x, ty = t1y + t2y, tz = t1z + t2z, tl = Math.sqrt(tx * tx + ty * ty + tz * tz);
        if (tl > 1e-9) {
            e1.tanX = (float) (tx / tl);
            e1.tanY = (float) (ty / tl);
            e1.tanZ = (float) (tz / tl);
        }
        return true;
    }

    /** Length l of a piece along the unit direction t as seen from the eye at node e: its part across the ray to e. */
    static double seenLength(FarSprites.End e, double tx, double ty, double tz, double l) {
        double r = Math.sqrt(e.x * e.x + e.y * e.y + e.z * e.z);
        if (!(r > 1e-9)) return l;
        double along = (tx * e.x + ty * e.y + tz * e.z) / r;
        return l * Math.sqrt(Math.max(0, 1 - along * along));
    }

    /** Least cosine between two pieces' across vectors that a mitre joins; a sharper turn (a hairpin) ends both as tubes do. */
    static final double HAIRPIN = -0.5;
    /** Most a mitred node widens its edge, ×: past a right angle the outer corner is bevelled. */
    static final double MITER_MAX = Math.sqrt(2);

    /** {@link #mitre}'s scratch (the render thread). */
    private static final double[] N1 = new double[3], N2 = new double[3];

    /**
     * Share of a piece's seen length a mitre's inner side may take at each end ({@link #mitre}): a piece turning the same way at
     * both ends gives its inner side to both, so the two leave it a fifth: at half each the end edges meet at its far end and
     * perspective crosses them ({@code RibbonMitreTest.noMitredPieceTwistsAtAnySlant}).
     */
    static final double FOLD = 0.4;

    /** The piece a–b's own across vector (its direction × the ray to its middle, unit) into n; its length, m (0 — none). */
    private static double across(FarSprites.End a, FarSprites.End b, double[] n) {
        double tx = b.x - a.x, ty = b.y - a.y, tz = b.z - a.z, mx = 0.5 * (a.x + b.x), my = 0.5 * (a.y + b.y), mz = 0.5 * (a.z + b.z);
        double x = ty * mz - tz * my, y = tz * mx - tx * mz, z = tx * my - ty * mx, l = Math.sqrt(x * x + y * y + z * z);
        if (l < 1e-12) return 0;
        n[0] = x / l;
        n[1] = y / l;
        n[2] = z / l;
        return Math.sqrt(tx * tx + ty * ty + tz * tz);
    }


    /** The piece waiting into b, if any, drawn now (its across vector at b its own). */
    private static void settle(SmokeRibbons.Out out, int b) {
        if (PEND_AT[b] != frame || PEND[b] < 0) return;
        int a = PEND[b];
        PEND[b] = -1;
        draw(out, a, b);
    }

    /** Every piece still waiting ({@link #segment}). */
    private static void flush(SmokeRibbons.Out out) {
        for (int k = 0; k < pendings; k++) settle(out, PENDING[k]);
        pendings = 0;
    }

    /**
     * Ribbon piece a–b now: its across vector at a shared with the piece before it, b's saved for the piece after it. A piece that
     * cannot reach the frame ({@link #unseen}) is only noted ({@link #DEFER}): it would lay nothing, and what it leaves at b for its
     * neighbours is worked out only if one of them is drawn ({@link #resolve}).
     */
    private static void draw(SmokeRibbons.Out out, int a, int b) {
        FarView view = seen;
        if (view == null) return;
        if (cull && unseen(view, a, b)) {
            skipped++;
            DEFER[b] = frame;
            DEFER_FROM[b] = a;
            return;
        }
        laid++;
        capNow(a);
        resolve(a);
        optics(a);
        optics(b);
        JOINT[0] = ACROSS[a] == frame ? NX[a] : Float.NaN;
        JOINT[1] = NY[a];
        JOINT[2] = NZ[a];
        if (!curve(view, out, END[a], END[b], SmokeRibbons.noiseSeed(EOWNER[a]), JOINT)) return;
        NX[b] = JOINT[0];
        NY[b] = JOINT[1];
        NZ[b] = JOINT[2];
        ACROSS[b] = frame;
    }

    /**
     * The piece a–b laid along the trail's axis through its nodes ({@code SmokeRibbons.ribbon}): where the axis turns at its ends
     * (a mitred node's mean direction, {@link FarSprites.End#tanX}) the piece is a cubic Hermite curve with those directions at its
     * ends, drawn as mitred sub-pieces each turning on the screen no more than {@link #CURVE_TURN}; else one straight piece. Straight pieces
     * between nodes put the turn of a meander all at the node, a corner as wide as the strip (a far column drawn by ~20 pieces
     * turns 40–57° at its sharpest nodes: a zigzag). A piece widening more than {@link #CURVE_WIDEN} is split the same way
     * along its straight chord. Returns whether the last sub-piece laid a strip; joint as there.
     */
    static boolean curve(FarView view, SmokeRibbons.Out out, FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
        double cx = b.x - a.x, cy = b.y - a.y, cz = b.z - a.z, l = Math.sqrt(cx * cx + cy * cy + cz * cz);
        // sub-pieces take σ linear along: the first of n widens 1 + (ratio − 1)/n
        double ha = a.half(), hb = b.half(), wide = ha > 0 && hb > 0 ? (Math.max(ha, hb) / Math.min(ha, hb) - 1) / (CURVE_WIDEN - 1) : 0;
        if (!(l > 1e-6) || (Float.isNaN(a.tanX) && Float.isNaN(b.tanX) && wide <= 1)) return SmokeRibbons.ribbon(view, out, a, b, seed, joint);
        // splitting shapes the strip only: a piece seen along itself is its end-on capsule whole (its nodes still meet their
        // neighbours' curves along the tangents)
        if (FarSprites.RibbonShape.stripShare(view.far(), a, b) <= CURVE_STRIP) {
            tangentJoint(a);
            tangentJoint(b);
            return SmokeRibbons.ribbon(view, out, a, b, seed, joint);
        }
        cx /= l;
        cy /= l;
        cz /= l;
        double ax = Float.isNaN(a.tanX) ? cx : a.tanX, ay = Float.isNaN(a.tanX) ? cy : a.tanY, az = Float.isNaN(a.tanX) ? cz : a.tanZ;
        double bx = Float.isNaN(b.tanX) ? cx : b.tanX, by = Float.isNaN(b.tanX) ? cy : b.tanY, bz = Float.isNaN(b.tanX) ? cz : b.tanZ;
        // the turn the eye sees at each end: the directions across the view ray there (a turn along the ray shows as none; a piece
        // climbing away from the eye shows its turn as many times larger)
        double ca = seenTurnCos(a, ax, ay, az, cx, cy, cz), cb = seenTurnCos(b, bx, by, bz, cx, cy, cz);
        // both under half the step: no sub-piece for the turn (most nodes; no arc cosine)
        double turn = ca >= HALF_TURN_COS && cb >= HALF_TURN_COS ? 0 : Math.acos(ca) + Math.acos(cb);
        int n = Math.min(CURVE_PIECES, (int) Math.ceil(Math.max(turn / CURVE_TURN, wide) - 1e-9));
        if (n <= 1) return SmokeRibbons.ribbon(view, out, a, b, seed, joint);
        // the curve meets its nodes along their tangents: no chord corner there to widen (a straight neighbour turns at most its own
        // CURVE_TURN share there, under 1 % of width)
        tangentJoint(a);
        tangentJoint(b);
        // the piece's strip and end-on shares at its ends, as unsplit (End#strip, else its own): its end-on share is one capsule over
        // the piece, laid as the unsplit piece lays it; the sub-pieces lay the strip alone at these shares, linear along (each one's
        // own share by its short chord made every sub-piece of a partly end-on piece a capsule of its own: a curved piece laid
        // up to CURVE_PIECES capsules, each 2 BLOB_RAMP_PIECES + 1 quads, for the one piece's end-on matter)
        double far = view.far(), chord = FarSprites.RibbonShape.stripShare(far, a, b);
        double sa = Float.isNaN(a.strip) ? chord : a.strip, sb = Float.isNaN(b.strip) ? chord : b.strip;
        if (sa < 1 || sb < 1) {
            CAPSULE_A.copy(a).lays = FarSprites.End.CAPSULE;
            CAPSULE_B.copy(b).lays = FarSprites.End.BOTH;
            CAPSULE_JOINT[0] = Float.NaN;
            SmokeRibbons.ribbon(view, out, CAPSULE_A, CAPSULE_B, seed, CAPSULE_JOINT);
        }
        FarSprites.End[] sub = SUB;
        sub[0] = SUB_ENDS[0].copy(a);
        sub[0].strip = (float) sa;
        sub[n] = SUB_ENDS[n].copy(b);
        sub[n].strip = (float) sb;
        for (int k = 1; k < n; k++) hermite(SUB_ENDS[k], a, b, (double) k / n, l, ax, ay, az, bx, by, bz);
        for (int k = 1; k < n; k++) sub[k] = SUB_ENDS[k];
        // every sub-node carries its share, mitred or not (a hairpin's): with strip shares at both ends and no mitre a piece
        // reads as a tube's drawn end (RibbonShape#set), which lays no disc; a STRIP sub-piece lays none either way
        for (int k = 1; k < n; k++) {
            FarSprites.End e = sub[k];
            mitre(sub[k - 1], e, sub[k + 1]);
            e.strip = (float) (sa + (sb - sa) * k / n);
        }
        for (int k = 0; k < n; k++) sub[k].lays = FarSprites.End.STRIP;
        boolean strip = false;
        for (int k = 0; k < n; k++) strip = SmokeRibbons.ribbon(view, out, sub[k], sub[k + 1], seed, joint);
        // the share the piece arrives at b with, for the next piece's elbow (SmokeRibbons.Draw#elbow)
        b.arrive = sub[n].arrive;
        return strip;
    }

    /**
     * A mitred node joined along its tangent: its across vector unit; its inner side stays as short as the mitre made it, shared by
     * both pieces: a trail turning on screen tighter than its half-width crowds its inner side along the curve too, and a curve's end
     * sub-piece at full inner width would twist into a bow-tie, a needle across the column.
     */
    private static void tangentJoint(FarSprites.End e) {
        if (Float.isNaN(e.miterX)) return;
        double m = Math.sqrt((double) e.miterX * e.miterX + (double) e.miterY * e.miterY + (double) e.miterZ * e.miterZ);
        if (m > 1e-9) {
            e.miterX /= (float) m;
            e.miterY /= (float) m;
            e.miterZ /= (float) m;
        }
    }

    /** Cosine of the angle on the screen at end e between the directions t and c (unit, in the world): both across the ray to e. */
    private static double seenTurnCos(FarSprites.End e, double tx, double ty, double tz, double cx, double cy, double cz) {
        double l = Math.sqrt(e.x * e.x + e.y * e.y + e.z * e.z);
        if (!(l > 1e-9)) return 1;
        double rx = e.x / l, ry = e.y / l, rz = e.z / l, t = tx * rx + ty * ry + tz * rz, c = cx * rx + cy * ry + cz * rz;
        tx -= t * rx;
        ty -= t * ry;
        tz -= t * rz;
        cx -= c * rx;
        cy -= c * ry;
        cz -= c * rz;
        double d = Math.sqrt((tx * tx + ty * ty + tz * tz) * (cx * cx + cy * cy + cz * cz));
        return d > 1e-12 ? Math.clamp((tx * cx + ty * cy + tz * cz) / d, -1, 1) : 1;
    }

    /** Point s (0…1) of {@link #curve}'s Hermite curve from a to b (chord l, unit end directions), its look between theirs. */
    private static void hermite(FarSprites.End into, FarSprites.End a, FarSprites.End b, double s, double l,
                                double ax, double ay, double az, double bx, double by, double bz) {
        double s2 = s * s, s3 = s2 * s, h00 = 2 * s3 - 3 * s2 + 1, h10 = s3 - 2 * s2 + s, h01 = -2 * s3 + 3 * s2, h11 = s3 - s2;
        into.copy(s < 0.5 ? a : b);
        into.x = h00 * a.x + h01 * b.x + l * (h10 * ax + h11 * bx);
        into.y = h00 * a.y + h01 * b.y + l * (h10 * ay + h11 * by);
        into.z = h00 * a.z + h01 * b.z + l * (h10 * az + h11 * bz);
        double r = 1 - s;
        into.sigma = r * a.sigma + s * b.sigma;
        into.tau = r * a.tau + s * b.tau;
        into.share = (float) (r * a.share + s * b.share);
        into.r = (float) (r * a.r + s * b.r);
        into.g = (float) (r * a.g + s * b.g);
        into.b = (float) (r * a.b + s * b.b);
        into.albedo = (float) (r * a.albedo + s * b.albedo);
        into.along = r * a.along + s * b.along;
        into.ticks = r * a.ticks + s * b.ticks;
        into.sparse = r * a.sparse + s * b.sparse;
        into.width = r * a.width + s * b.width;
        into.miterX = into.tanX = Float.NaN;
        into.miterIn = 0;
        into.strip = into.arrive = Float.NaN;
        into.tip = false;
    }

    /** Most a {@link #curve} sub-piece turns from the next, radians: below this a corner on the drawn axis does not show. */
    static final double CURVE_TURN = Math.toRadians(8);
    /**
     * Most a {@link #curve} sub-piece's strip widens from end to end. The strip's quad is projective across
     * ({@code FarSprites.ribbon}: its ends at depths ∝ 1/half-width), so every other value it carries (the distance for the soft
     * edge at the world, the place along for the noise, the light) is interpolated by width, not by distance: mid-piece it is
     * off by (r − 1)/(r + 1) of its change along the piece at a ratio r. At 1.15, 7 %; the {@link #CURVE_PIECES} cap holds it to
     * a 2.2× widening (the root's first sub-piece: 1.23, 10 %; a sub-piece 100 → 300 m away reads 158 m mid-piece for 150).
     */
    static final double CURVE_WIDEN = 1.15;
    private static final double HALF_TURN_COS = Math.cos(CURVE_TURN / 2);
    /** Strip share at or below which a {@link #curve} piece is not split (its strip is under the 2 % contrast threshold to a depth of 20). */
    static final double CURVE_STRIP = 0.001;
    /** Most sub-pieces of one {@link #curve} piece (a sharper turn keeps its rest at the nodes). */
    static final int CURVE_PIECES = 8;
    /** {@link #curve}'s nodes (the render thread). */
    private static final FarSprites.End[] SUB = new FarSprites.End[CURVE_PIECES + 1], SUB_ENDS = new FarSprites.End[CURVE_PIECES + 1];
    /** {@link #curve}'s capsule ends and joint (the render thread). */
    private static final FarSprites.End CAPSULE_A = new FarSprites.End(), CAPSULE_B = new FarSprites.End();
    private static final float[] CAPSULE_JOINT = new float[3];

    static {
        for (int k = 0; k < SUB_ENDS.length; k++) SUB_ENDS[k] = new FarSprites.End();
    }

    /**
     * Off-screen pieces are skipped ({@link #draw}); false draws every piece (the check that the frame stays the same,
     * {@code TrailCullTest}).
     */
    static boolean cull = true;
    /** Pieces and trail ends skipped and laid in the last trail pass (tests). */
    static int skipped, laid;
    /** The piece into each end that {@link #draw} skipped this frame ({@code DEFER[b] == frame}), from {@code DEFER_FROM[b]}. */
    private static int[] DEFER = new int[ENDS], DEFER_FROM = new int[ENDS];
    /** {@link #resolve}'s strip outline: the piece's own, apart from the frame's plan. */
    private static final FarSprites.RibbonShape RESOLVE = new FarSprites.RibbonShape();
    private static final float[] RESOLVE_JOINT = new float[3];

    /**
     * What the skipped piece into end b leaves there for its neighbours, as {@code SmokeRibbons.ribbon} leaves it: the strip share it
     * arrives with ({@link FarSprites.End#arrive}, an elbow's) and, if it lays a strip, its across vector at b. Neither depends on the
     * across vector it starts with ({@link FarSprites.RibbonShape#set} takes that only for its first edge), so no chain of skipped
     * pieces is walked back.
     */
    private static void resolve(int b) {
        if (DEFER[b] != frame) return;
        DEFER[b] = 0;
        FarView view = seen;
        rejoin(DEFER_FROM[b]);
        optics(DEFER_FROM[b]);
        optics(b);
        FarSprites.End a = END[DEFER_FROM[b]], e = END[b];
        org.joml.Vector3f f = view.forward();
        RESOLVE_JOINT[0] = Float.NaN;
        boolean strip = RESOLVE.set(view.far(), f.x, f.y, f.z, a, e, RESOLVE_JOINT);
        e.arrive = RESOLVE.shareB;
        if (!strip) return;
        NX[b] = RESOLVE.nx;
        NY[b] = RESOLVE.ny;
        NZ[b] = RESOLVE.nz;
        ACROSS[b] = frame;
    }

    /**
     * Whether nothing of the piece a–b can reach the frame or the eye: its strip and end disc ({@link FarSprites.RibbonShape#fill}),
     * an elbow's tube ends at a ({@code SmokeRibbons.taper}) and its veil around the eye. Each lies within {@link #REACH} of the
     * piece's ends (corners within √2 of the strip's half-width at a mitre, the disc's square within √2 of {@link FarSprites#GLOW}
     * half-depth widths, an end's nodes within its half-width), and the move nearer ({@code FarDraw.fold}) scales a place along its
     * own ray: the sphere around them outside the view's cone ({@link #inFrame}, the frame's diagonal) lays nothing. With the eye
     * at least that sphere's diameter from its centre every place in it is farther from the eye than any half-width there, so no
     * veil ({@code RibbonShape.inside}).
     */
    private static boolean unseen(FarView view, int i, int j) {
        // one piece runs into each end a frame: its answer is kept for the node's join and the piece's draw
        if (UNSEEN_AT[j] == frame && UNSEEN_FROM[j] == i) return UNSEEN[j];
        boolean unseen = unseenPiece(view, i, j);
        UNSEEN_AT[j] = frame;
        UNSEEN_FROM[j] = i;
        UNSEEN[j] = unseen;
        return unseen;
    }

    /** {@link #unseen}'s cache by the piece's end b: frame, start, answer. */
    private static int[] UNSEEN_AT = new int[ENDS], UNSEEN_FROM = new int[ENDS];
    private static boolean[] UNSEEN = new boolean[ENDS];

    /**
     * A node {@link #join} left unworked ({@code REJOIN[a] == frame}: both its pieces off the frame), between the ends
     * {@code REJOIN_P[a]} and {@code REJOIN_B[a]}, and the far end's tip flag then (a hairpin there sets it later).
     */
    private static int[] REJOIN = new int[ENDS], REJOIN_P = new int[ENDS], REJOIN_B = new int[ENDS];
    private static boolean[] REJOIN_TIP = new boolean[ENDS];

    /**
     * The node a as {@link #join} would have left it (its mitre and strip share, or a hairpin's tip), once the skipped piece out of
     * it is resolved for a drawn neighbour ({@link #resolve}): the piece's outline takes both its ends' nodes.
     */
    private static void rejoin(int a) {
        if (REJOIN[a] != frame) return;
        REJOIN[a] = 0;
        FarSprites.End e0 = END[REJOIN_P[a]], e1 = END[a], e2 = END[REJOIN_B[a]];
        boolean tip = e2.tip;
        e2.tip = REJOIN_TIP[a];
        if (mitre(e0, e1, e2)) {
            e1.strip = (float) Math.min(FarSprites.RibbonShape.stripShare(seen.far(), e0, e1), FarSprites.RibbonShape.stripShare(seen.far(), e1, e2));
        } else {
            e1.tip = true;
        }
        e2.tip = tip;
    }

    private static boolean unseenPiece(FarView view, int i, int j) {
        FarSprites.End a = END[i], b = END[j];
        double ha = HALF[i], hb = HALF[j], m = Math.max(REACH * ha + 5 * a.sigma, REACH * hb + 5 * b.sigma);
        if (!(m >= 0) || Math.max(ha, hb) > 0.4 * view.far()) return false;
        double mx = 0.5 * (a.x + b.x), my = 0.5 * (a.y + b.y), mz = 0.5 * (a.z + b.z), d = Math.sqrt(mx * mx + my * my + mz * mz);
        double r = 0.5 * Math.sqrt(sq(b.x - a.x) + sq(b.y - a.y) + sq(b.z - a.z)) + m;
        return d >= 2 * r && beside(view, mx, my, mz, d, 1.01 * r + 1e-3);
    }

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

    /** {@link #unseen}'s margin around a piece's ends, half-widths (strip corners √2, an elbow's end and its piece's corners 1 + √2). */
    static final double REACH = 3;

    /** The piece waiting into each end for the piece out of it ({@link #segment}): its start, in frame {@link #PEND_AT}. */
    private static int[] PEND = new int[ENDS], PEND_AT = new int[ENDS], PENDING = new int[64];
    private static int pendings;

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
                FarSprites.End e = END[i];
                double d = Math.sqrt(sq(e.x) + sq(e.y) + sq(e.z));
                if (seen != null && d > 0 && inFrame(seen, e.x, e.y, e.z, d, 0)) {
                    sustainInCone++;
                    optics(i);
                    sustainAlpha = Math.max(sustainAlpha, e.alpha());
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
        private float[] NX = new float[ENDS];
        private float[] NY = new float[ENDS];
        private float[] NZ = new float[ENDS];
        private int[] DRAWN = new int[ENDS];
        private int[] ACROSS = new int[ENDS];
        private int[] EOWNER = new int[ENDS];
        private int[] ANCHOR = new int[ENDS];
        private int[] START = new int[ENDS];
        private int[] PEND = new int[ENDS];
        private int[] PEND_AT = new int[ENDS];
        private int[] DEFER = new int[ENDS];
        private int[] DEFER_FROM = new int[ENDS];
        private double[] OPT_D = new double[ENDS], OPT_DY = new double[ENDS], OPT_ALBEDO = new double[ENDS], OPT_TAU = new double[ENDS],
                HALF = new double[ENDS];
        private int[] OPTICS = new int[ENDS];
        private int[] UNSEEN_AT = new int[ENDS], UNSEEN_FROM = new int[ENDS], REJOIN = new int[ENDS], REJOIN_P = new int[ENDS], REJOIN_B = new int[ENDS];
        private boolean[] UNSEEN = new boolean[ENDS], REJOIN_TIP = new boolean[ENDS];
        private int[] CAP = new int[ENDS];
        private double[] CAP_U = new double[3 * ENDS], CAP_SHARE = new double[ENDS];
        private SmokeRibbons.Out[] CAP_OUT = new SmokeRibbons.Out[ENDS];
        private ViewRays viewRays = new ViewRays(FarBlasts.TRACES_PER_TICK, 0);
        private FarView seen;
        private FarSprites.End[] END = new FarSprites.End[ENDS];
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
            float[] oldNX = FarFlightView.NX; FarFlightView.NX = NX; NX = oldNX;
            float[] oldNY = FarFlightView.NY; FarFlightView.NY = NY; NY = oldNY;
            float[] oldNZ = FarFlightView.NZ; FarFlightView.NZ = NZ; NZ = oldNZ;
            int[] oldDRAWN = FarFlightView.DRAWN; FarFlightView.DRAWN = DRAWN; DRAWN = oldDRAWN;
            int[] oldACROSS = FarFlightView.ACROSS; FarFlightView.ACROSS = ACROSS; ACROSS = oldACROSS;
            int[] oldEOWNER = FarFlightView.EOWNER; FarFlightView.EOWNER = EOWNER; EOWNER = oldEOWNER;
            FarView oldseen = FarFlightView.seen;
            FarFlightView.seen = seen;
            seen = oldseen;
            FarSprites.End[] oldEND = FarFlightView.END; FarFlightView.END = END; END = oldEND;
            int[] oldANCHOR = FarFlightView.ANCHOR; FarFlightView.ANCHOR = ANCHOR; ANCHOR = oldANCHOR;
            int[] oldSTART = FarFlightView.START; FarFlightView.START = START; START = oldSTART;
            int[] oldPEND = FarFlightView.PEND; FarFlightView.PEND = PEND; PEND = oldPEND;
            int[] oldPEND_AT = FarFlightView.PEND_AT; FarFlightView.PEND_AT = PEND_AT; PEND_AT = oldPEND_AT;
            int[] oldDEFER = FarFlightView.DEFER; FarFlightView.DEFER = DEFER; DEFER = oldDEFER;
            int[] oldDEFER_FROM = FarFlightView.DEFER_FROM; FarFlightView.DEFER_FROM = DEFER_FROM; DEFER_FROM = oldDEFER_FROM;
            double[] oldOPT_D = FarFlightView.OPT_D; FarFlightView.OPT_D = OPT_D; OPT_D = oldOPT_D;
            double[] oldOPT_DY = FarFlightView.OPT_DY; FarFlightView.OPT_DY = OPT_DY; OPT_DY = oldOPT_DY;
            double[] oldOPT_ALBEDO = FarFlightView.OPT_ALBEDO; FarFlightView.OPT_ALBEDO = OPT_ALBEDO; OPT_ALBEDO = oldOPT_ALBEDO;
            double[] oldOPT_TAU = FarFlightView.OPT_TAU; FarFlightView.OPT_TAU = OPT_TAU; OPT_TAU = oldOPT_TAU;
            double[] oldHALF = FarFlightView.HALF; FarFlightView.HALF = HALF; HALF = oldHALF;
            int[] oldOPTICS = FarFlightView.OPTICS; FarFlightView.OPTICS = OPTICS; OPTICS = oldOPTICS;
            int[] oldUNSEEN_AT = FarFlightView.UNSEEN_AT; FarFlightView.UNSEEN_AT = UNSEEN_AT; UNSEEN_AT = oldUNSEEN_AT;
            int[] oldUNSEEN_FROM = FarFlightView.UNSEEN_FROM; FarFlightView.UNSEEN_FROM = UNSEEN_FROM; UNSEEN_FROM = oldUNSEEN_FROM;
            boolean[] oldUNSEEN = FarFlightView.UNSEEN; FarFlightView.UNSEEN = UNSEEN; UNSEEN = oldUNSEEN;
            int[] oldREJOIN = FarFlightView.REJOIN; FarFlightView.REJOIN = REJOIN; REJOIN = oldREJOIN;
            int[] oldREJOIN_P = FarFlightView.REJOIN_P; FarFlightView.REJOIN_P = REJOIN_P; REJOIN_P = oldREJOIN_P;
            int[] oldREJOIN_B = FarFlightView.REJOIN_B; FarFlightView.REJOIN_B = REJOIN_B; REJOIN_B = oldREJOIN_B;
            boolean[] oldREJOIN_TIP = FarFlightView.REJOIN_TIP; FarFlightView.REJOIN_TIP = REJOIN_TIP; REJOIN_TIP = oldREJOIN_TIP;
            int[] oldCAP = FarFlightView.CAP; FarFlightView.CAP = CAP; CAP = oldCAP;
            double[] oldCAP_U = FarFlightView.CAP_U; FarFlightView.CAP_U = CAP_U; CAP_U = oldCAP_U;
            double[] oldCAP_SHARE = FarFlightView.CAP_SHARE; FarFlightView.CAP_SHARE = CAP_SHARE; CAP_SHARE = oldCAP_SHARE;
            SmokeRibbons.Out[] oldCAP_OUT = FarFlightView.CAP_OUT; FarFlightView.CAP_OUT = CAP_OUT; CAP_OUT = oldCAP_OUT;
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
