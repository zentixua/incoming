package ua.zentix.incoming.client.far;

import ua.zentix.base.api.SiteAir;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.client.fx.smoke.SmokeOptics;
import ua.zentix.incoming.client.fx.smoke.ThinSmoke;
import ua.zentix.scene.view.SceneDepth;

/**
 * The effects layer's smoke ribbons and the veil around the eye, planned per frame: projectile trails ({@code FarFlightView}) and
 * thin smoke (debris trails, spent boosters, a blast's fog: {@link ThinSmoke}) as ribbons ({@link #ribbon}, {@link #taper},
 * {@link #strip}) within the fill budget ({@link #FILL_BUDGET}), and the matter of tubes around the eye as one screen grid
 * ({@link Veil}). A trail is thinner than a cell of the matter engine; every other smoke and dust is the engine's
 * ({@code client/matter}).
 */
public final class SmokeRibbons {
    /** Where veils and ribbons go as squares (frame of the layer — {@link FarSprites}; checks — their own sink). */
    interface Out {
        /** Veil of the substance at the eye on screen ({@link Veil}) with world light `light` (packed). */
        void veil(Veil veil, int light);

        /** A trail piece as a smoke strip ({@link FarSprites#ribbon}); joint — across at a in, at b out. */
        boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint);

        /** Where tubes go ({@link SmokeTubes}); null: ribbons only (tests, a plan). */
        @Nullable
        default ua.zentix.incoming.client.fx.layer.FxQuads quads() {
            return null;
        }
    }

    /**
     * How many screens the ribbons can cover per frame (the sum of their screen areas, with overlap) for any number of
     * trails: what is seen through smoke is the thickness along the view ray, Στ, not the number of layers. Over budget,
     * the least visible pieces fade into the veil around the eye ({@code Draw.fit}): 300 standing trails 30 m long would
     * otherwise flood 29.5 screens. ⚠ The number is an estimate: ~0.3 ms of GPU time per screen (RTX 4060, 2560×1600),
     * 16 screens ≈ 4.8 ms.
     */
    static final double FILL_BUDGET = 16;
    /** Budget the frame is built to ({@link #FILL_BUDGET}; checks compare with the frame without a budget). */
    static double budget = FILL_BUDGET;
    /**
     * A coarser veil merge level of the previous frame is kept while the finer one's count stays above this share of
     * {@link #VEIL_MAX} ({@code Draw.veilMerge}): no merge pass on and off at the boundary.
     */
    static final double HYSTERESIS = 0.8;
    /**
     * Pieces selected by {@code Draw.fit} fade into the veil from this fraction of cumulative budget fill. Presentation: a
     * 15% band keeps the transition continuous.
     */
    static final double FIT_FADE = 0.85;
    /**
     * Veil Gaussians — no more than (thickness along each ray from each of the 13×13 vertices through each: ~0.3 ms of
     * CPU for 48); more — nearby ones merge.
     */
    static final int VEIL_MAX = 48;
    /**
     * Narrowest width of the veil's matter along a ray, blocks ({@link Veil#width}): above the 1/16 packing step; a
     * narrower Gaussian is a sheet at its middle either way.
     */
    static final double VEIL_SCALE_MIN = 0.1;
    /** Numbers per waiting ribbon piece ({@code Draw.holdRibbon}): two ends, seed, across at a (3), context, fill, visibility. */
    static final int RIBBON_FIELDS = 2 * FarSprites.Ribbons.FIELDS + 7;
    /**
     * Screen share under a square with half-sizes {@code radius} across and {@code tall} up (m, facing the camera) with
     * a center (px, py, pz) from the eye, cropped by the frame: the frame is 16:9 with half-diagonal
     * {@link FarView#edge} (⚠ aspect ratio — estimate; for the budget).
     */
    static double cover(FarView view, double px, double py, double pz, double radius, double tall) {
        org.joml.Vector3f f = view.forward(), l = view.left(), u = view.up();
        double depth = px * f.x + py * f.y + pz * f.z;
        double diag = Math.tan(Math.min(view.edge(), 1.5)), w = diag * 16 / Math.sqrt(337), h = diag * 9 / Math.sqrt(337);
        // behind the eye — not on screen; at the eye plane — projection from depth to centimeters (cropped by the
        // frame)
        if (depth <= 0) return 0;
        double r = radius / Math.max(depth, 0.05), t = tall / Math.max(depth, 0.05);
        double cu = (px * l.x + py * l.y + pz * l.z) / depth, cv = (px * u.x + py * u.y + pz * u.z) / depth;
        double x0 = Math.max(-w, cu - r), x1 = Math.min(w, cu + r), y0 = Math.max(-h, cv - t), y1 = Math.min(h, cv + t);
        if (x1 <= x0 || y1 <= y0) return 0;
        // the GPU fills the whole square of the puff (transparent corners too), not the circle inside it
        return Math.min(1, (x1 - x0) * (y1 - y0) / (4 * w * h));
    }

    /**
     * Screens a box of half-sizes a and b (m) facing the eye at (x, y, z) fills, its square around the centre's place on screen
     * (half-size the larger over the depth); −1 when that square is not wholly in front of the eye and in the frame.
     */
    static double boxFill(FarView view, double x, double y, double z, double a, double b) {
        org.joml.Vector3f f = view.forward(), l = view.left(), u = view.up();
        double depth = x * f.x + y * f.y + z * f.z, d = Math.sqrt(x * x + y * y + z * z), r = Math.max(a, b) * d / Math.max(depth * depth, 1e-18);
        double diag = Math.tan(Math.min(view.edge(), 1.5)), w = diag * 16 / Math.sqrt(337), h = diag * 9 / Math.sqrt(337);
        if (depth < NEAR_CLIP + Math.max(a, b)) return -1;
        double su = (x * l.x + y * l.y + z * l.z) / depth, sv = (x * u.x + y * u.y + z * u.z) / depth;
        if (Math.abs(su) + r > w || Math.abs(sv) + r > h) return -1;
        // on the frame's tangent plane a face-on box off the axis stretches by d/depth
        return 4 * a * b * d / (depth * depth * depth) / (4 * w * h);
    }

    /**
     * Screen share under a flat polygon with vertices xyz (from the eye, in order, convex or a blob's outline): clipped by the near plane
     * and by the frame ({@link #cover}: 16:9 with a half-diagonal {@link FarView#edge}); the projected area — from the
     * vertices themselves. A square facing the camera — the same rectangle as for {@link #cover}; a lying puff and a
     * ribbon strip on screen — a trapezoid; the near edge which for dust at an angle is several times larger than at
     * the depth of the middle.
     */
    static double polygonFill(FarView view, double[] xyz) {
        org.joml.Vector3f f = view.forward(), l = view.left(), u = view.up();
        double diag = Math.tan(Math.min(view.edge(), 1.5)), w = diag * 16 / Math.sqrt(337), h = diag * 9 / Math.sqrt(337);
        int n = xyz.length / 3;
        // wholly in front of the near plane and inside the frame (most pieces): the clipping keeps it whole
        double whole = 0;
        boolean inside = true;
        for (int i = 0; i < n && inside; i++) {
            int j = (i + 1) % n;
            double za = xyz[3 * i] * f.x + xyz[3 * i + 1] * f.y + xyz[3 * i + 2] * f.z, zb = xyz[3 * j] * f.x + xyz[3 * j + 1] * f.y + xyz[3 * j + 2] * f.z;
            if (za < NEAR_CLIP || zb < NEAR_CLIP) {
                inside = false;
                break;
            }
            double ua = (xyz[3 * i] * l.x + xyz[3 * i + 1] * l.y + xyz[3 * i + 2] * l.z) / za, va = (xyz[3 * i] * u.x + xyz[3 * i + 1] * u.y + xyz[3 * i + 2] * u.z) / za;
            double ub = (xyz[3 * j] * l.x + xyz[3 * j + 1] * l.y + xyz[3 * j + 2] * l.z) / zb, vb = (xyz[3 * j] * u.x + xyz[3 * j + 1] * u.y + xyz[3 * j + 2] * u.z) / zb;
            inside = Math.abs(ua) <= w && Math.abs(va) <= h;
            whole += ua * vb - ub * va;
        }
        if (inside) return Math.min(1, Math.abs(whole) * 0.5 / (4 * w * h));
        PolygonScratch scratch = POLYGONS.get();
        scratch.reserve(32 * n + 5);
        double[] a = scratch.a, b = scratch.b;
        // in eye axes: (left, up, depth); clipping by the near plane
        int m = 0;
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            double ax = xyz[3 * i], ay = xyz[3 * i + 1], az = xyz[3 * i + 2], bx = xyz[3 * j], by = xyz[3 * j + 1], bz = xyz[3 * j + 2];
            double ua = ax * l.x + ay * l.y + az * l.z, va = ax * u.x + ay * u.y + az * u.z, za = ax * f.x + ay * f.y + az * f.z;
            double ub = bx * l.x + by * l.y + bz * l.z, vb = bx * u.x + by * u.y + bz * u.z, zb = bx * f.x + by * f.y + bz * f.z;
            if (za >= NEAR_CLIP) {
                a[3 * m] = ua / za;
                a[3 * m + 1] = va / za;
                m++;
            }
            if (za >= NEAR_CLIP != zb >= NEAR_CLIP) {
                double t = (NEAR_CLIP - za) / (zb - za);
                a[3 * m] = (ua + (ub - ua) * t) / NEAR_CLIP;
                a[3 * m + 1] = (va + (vb - va) * t) / NEAR_CLIP;
                m++;
            }
        }
        // clipping by the frame: four half-planes
        for (int edge = 0; edge < 4 && m > 0; edge++) {
            int k = 0;
            for (int i = 0; i < m; i++) {
                int j = (i + 1) % m;
                double pa = inside(edge, a[3 * i], a[3 * i + 1], w, h), pb = inside(edge, a[3 * j], a[3 * j + 1], w, h);
                if (pa >= 0) {
                    b[3 * k] = a[3 * i];
                    b[3 * k + 1] = a[3 * i + 1];
                    k++;
                }
                if (pa >= 0 != pb >= 0) {
                    double t = pa / (pa - pb);
                    b[3 * k] = a[3 * i] + (a[3 * j] - a[3 * i]) * t;
                    b[3 * k + 1] = a[3 * i + 1] + (a[3 * j + 1] - a[3 * i + 1]) * t;
                    k++;
                }
            }
            double[] swap = a;
            a = b;
            b = swap;
            m = k;
        }
        double area = 0;
        for (int i = 0; i < m; i++) {
            int j = (i + 1) % m;
            area += a[3 * i] * a[3 * j + 1] - a[3 * j] * a[3 * i + 1];
        }
        return Math.min(1, Math.abs(area) * 0.5 / (4 * w * h));
    }

    /**
     * A convex polygon gains at most one vertex at each of the five clipping planes; a capsule's outline ({@code blobFill}), not
     * convex where its width bends, can double at each: 32 times its vertices.
     */
    private static final class PolygonScratch {
        double[] a = new double[48], b = new double[48];

        void reserve(int vertices) {
            if (3 * vertices > a.length) {
                a = new double[3 * vertices];
                b = new double[3 * vertices];
            }
        }
    }

    private static final ThreadLocal<PolygonScratch> POLYGONS = ThreadLocal.withInitial(PolygonScratch::new);

    /** Near clipping plane of the polygon, blocks (for layer squares — 0.05 blocks, {@link #cover}). */
    private static final double NEAR_CLIP = 0.05;

    /**
     * Signed: whether point (u, v) is inside the frame's half-plane edge ±w, ±h (0 — right, 1 — left, 2 — top, 3 —
     * bottom).
     */
    private static double inside(int edge, double u, double v, double w, double h) {
        return switch (edge) {
            case 0 -> w - u;
            case 1 -> u + w;
            case 2 -> h - v;
            default -> v + h;
        };
    }

    /** The frame's pending cloud puffs before {@code Draw.thin}, and the share of their contribution its soft cap faded out. */
    private static int lastHeld;

    /**
     * The render thread fills one instance with the frame's ribbons ({@link #ribbon}). With a {@link Planner} the other
     * instance meanwhile plans the previous frame off the client thread, and each frame draws the last completed plan at its
     * own eye ({@link #flush}); without one the filled instance plans and draws at once.
     */
    private static Draw fill = new Draw(), job = new Draw();
    /** Client thread only: the replayed plan's veil, merged and laid at the current eye. */
    private static Draw VEIL = new Draw();
    /**
     * The plan being made off the client thread, and the last completed one (drawn every frame until the next
     * completes).
     */
    private static Recording planned = new Recording(), shown = new Recording();
    @Nullable
    private static Planner planner;
    private static boolean running;
    /** Where the last frame drew: a frame without smoke inputs still draws the last plan. */
    @Nullable
    private static FarView lastView;
    @Nullable
    private static Out lastOut;
    /** Longest wait for the previous plan; past it the frame draws the plan before it and skips its own. */
    static final long WAIT_NANOS = 3_000_000;

    private SmokeRibbons() {}

    /** The strips' joint and ends ({@link #strip}), one source at a time. */
    private static final StripJoint JOINT = new StripJoint();
    private static final FarSprites.End END_A = new FarSprites.End(), END_B = new FarSprites.End();

    /** The frame's thin smoke ({@link ThinSmoke}: trails of debris, fog of a blast and a vapour collar) into this frame's ribbons. */
    static void collect(FarView view, FarSprites out) {
        // a frame without smoke inputs still draws the last plan at its own eye
        lastView = view;
        lastOut = out;
        double seconds = SmokeClock.seconds(view.partial());
        ThinSmoke.each(s -> draw(s, seconds, view, out));
    }

    /** One source's strips into this frame's ribbons; false: exhausted. */
    static boolean draw(ThinSmoke.Source s, double seconds, FarView view, Out out) {
        int seed = noiseSeed(s.seed());
        JOINT.reset();
        return s.draw(seconds, (ax, ay, az, sigmaA, sootA, dustA, bx, by, bz, sigmaB, sootB, dustB, r, g, b, alongA, alongB, ageA, ageB) ->
                strip(view, out, ax, ay, az, sigmaA, sootA, dustA, bx, by, bz, sigmaB, sootB, dustB, r, g, b, 1, alongA, alongB, ageA, ageB, seed,
                        JOINT, END_A, END_B));
    }

    /**
     * Trails of a strike's burning pieces, {@code puffs} long together, of the {@code n}-th age, heat and way to the eye, planned and laid into {@code out}
     * ({@code StrikeRehearsal}). On the client thread, whose caches they use.
     */
    static void warm(FarView view, int puffs, int n, Out out) {
        Draw into = new Draw();
        FarSprites.End a = new FarSprites.End(), b = new FarSprites.End();
        StripJoint joint = new StripJoint();
        double far = 8 + 23 * (n % 6), hot = 2e4 * (1 << n % 7), old = 0.1 * Math.pow(1.35, n % 14);
        Vec3 at = view.camera().add(view.forward().x() * far, view.forward().y() * far, view.forward().z() * far);
        ua.zentix.incoming.client.fx.smoke.Puffs p = new ua.zentix.incoming.client.fx.smoke.Puffs(
                SiteAir.STANDARD, 0.5f, 0.5f, 0.5f, 1);
        for (int i = 0; i < puffs; i++) p.add(i % 3, at.x + i % 3 * 5, at.y + 0.3 * i, at.z + 0.7 * i, 0.05 * i, hot, 600 + 100 * (n % 5), 0.2, 1e-3, n % 3 * 1e-3, 3000, Double.NaN);
        p.draw(0.05 * puffs + old, (ax, ay, az, sigmaA, sootA, dustA, bx, by, bz, sigmaB, sootB, dustB, r, g, bl, alongA, alongB, ageA, ageB) ->
                strip(into, view, out, ax, ay, az, sigmaA, sootA, dustA, bx, by, bz, sigmaB, sootB, dustB, r, g, bl, 1, alongA, alongB, ageA, ageB, 1, joint, a, b));
        p.end();
        // the way of a frame: planned, then drawn from the plan
        Recording plan = new Recording();
        into.seal(plan);
        into.flush();
        if (plan.fits(view)) plan.replay(view, out, new Draw());
    }

    /**
     * Plan the frame off the client thread (null: plan and draw on the caller's thread, as unit tests do). Waits for
     * the running plan before switching.
     */
    static void planner(@Nullable Planner next) {
        if (planner == next) return;
        stop();
        planner = next;
    }

    /** Planner of the client: one named daemon thread, started with its first plan. */
    static Planner worker() {
        return new Worker("Incoming Smoke");
    }

    /**
     * The frame's waiting ribbons (budget {@link #FILL_BUDGET}) and the veil — into the frame. Called once all the frame's
     * sources were handed out and the projectiles' trails laid ({@code FarFlightView}).
     * <p>
     * With a planner, the frame draws the last completed plan at its own eye: ribbons and the veil are built here, on the
     * client thread, from the plan's world-anchored pieces; then this frame's inputs go to the planner. The plan lags one
     * frame. If the previous plan is not done within {@link #WAIT_NANOS}, the frame draws the plan before it again and
     * drops its own inputs.
     */
    static void flush() {
        Planner p = planner;
        if (p == null) {
            fill.flush();
            report(fill, fill);
            return;
        }
        FarView view = fill.frameView();
        Out out = fill.frameOut();
        if (view != null) {
            lastView = view;
            lastOut = out;
        }
        boolean ready = !running || p.await(WAIT_NANOS);
        if (running && ready) collect();
        if (lastView != null && !(shown.fits(lastView) && shown.trim(lastView, budget))) {
            // The last plan was made for another projection (zoom), far from this eye, or a fast turn brings more of it
            // onto the screen than the budget's fading share: this frame is planned now and drawn at once, as inline
            // planning would.
            boolean drained = !running || p.await(ZOOM_WAIT_NANOS);
            if (running && drained) collect();
            shown.clear();
            if (view == null || !drained) {
                fill.forget();
                fill.veilClear();
                return;
            }
            start(p);
            if (p.await(ZOOM_WAIT_NANOS)) {
                collect();
                shown.trim(lastView, budget);
                shown.replay(lastView, lastOut, VEIL);
            }
            return;
        }
        if (lastView != null && lastOut != null) shown.replay(lastView, lastOut, VEIL);
        if (!ready) {
            fill.forget();
            fill.veilClear();
            return;
        }
        start(p);
    }

    /**
     * Longest wait on the client thread for a plan after a projection change or jump (one slow frame): a plan running
     * longer leaves this frame without ribbons, and the next frames draw the plan once it is done (10 s waits froze the
     * frame on a stalled planner, release audit #886). World exit drains through {@link Planner#stop}.
     */
    static final long ZOOM_WAIT_NANOS = 50_000_000L;

    /** The finished plan becomes the drawn one. */
    private static void collect() {
        running = false;
        Recording made = job.record;
        job.record = null;
        if (made != null && made.complete) {
            planned = shown;
            shown = made;
            report(job, VEIL);
            lastPlanNanos = made.nanos;
        }
    }

    /** This frame's inputs go to the planner. */
    private static void start(Planner p) {
        fill.seal(planned);
        Draw idle = job;
        job = fill;
        fill = idle;
        fill.forget();
        fill.veilClear();
        running = true;
        p.start(job.task);
    }

    /**
     * Storage for this frame's camera vectors ({@link FarRenderer#view}): the filling Draw's own, which no plan reads
     * until it is sealed; the Camera's vectors are live until the next frame, and a fresh copy every frame would be
     * garbage.
     */
    static org.joml.Vector3f[] cameraBasis() {
        return fill.basis;
    }

    /** Statistics of the last plan (description lines, tests). */
    private static double lastFill, lastFloor, lastRaw;
    private static int lastVeils, lastItems, lastRibbons;
    private static long lastPlanNanos;

    /** Time of the last completed plan on the planner's thread, ms; 0 — planned inline. */
    static double lastPlanMillis() {
        return planner == null ? 0 : lastPlanNanos / 1e6;
    }

    private static void report(Draw d, Draw veil) {
        lastFill = d.lastFill;
        lastFloor = d.lastFloor;
        lastRaw = d.lastRaw;
        lastItems = d.lastItems;
        lastRibbons = d.lastRibbons;
        lastVeils = veil.lastVeils;
    }

    /** Fill of the last frame by ribbons, in screens (measured; description lines). */
    static double lastFill() {
        return lastFill;
    }

    /** The last frame's ribbons that stayed as squares, in screens: not above the budget. */
    static double lastFloor() {
        return lastFloor;
    }

    /** The last frame's ribbons before the budget ({@link #lastFloor} — after), in screens. */
    static double lastRaw() {
        return lastRaw;
    }

    private static final double[] NO_VEIL = new double[0];
    /** The last filled veil's Gaussians ({@link Veil#describe}): a copy, formatted only when the shot log asks. */
    private static volatile double[] lastVeilGaussians = NO_VEIL;

    /**
     * The frame's veil Gaussians for the shot log (centre from the eye, σh, σv, extinction of the mass m², drawn share,
     * colour): the transmittance along any ray inside the matter follows from them.
     */
    public static String lastVeilGaussians() {
        double[] gs = lastVeilGaussians;
        int count = gs.length / VEIL_FIELDS;
        StringBuilder b = new StringBuilder().append(count);
        for (int c = 0; c < count; c++) {
            int o = c * VEIL_FIELDS;
            b.append(String.format(java.util.Locale.ROOT, " [%.2f %.2f %.2f %.2f %.2f %.4g %.3f %.3f %.3f %.3f]", gs[o], gs[o + 1], gs[o + 2], gs[o + 3],
                    gs[o + 4], gs[o + 5], gs[o + 9], gs[o + 6], gs[o + 7], gs[o + 8]));
        }
        return b.toString();
    }

    /** No veil this frame: the shot log lists none. */
    static void noVeilGaussians() {
        lastVeilGaussians = NO_VEIL;
    }

    static int lastVeils() {
        return lastVeils;
    }

    /** Ribbon pieces of the last frame drawn at least in part as squares. */
    static int lastItems() {
        return lastItems;
    }

    /** Ribbon pieces the last frame's plan took. */
    static int lastRibbons() {
        return lastRibbons;
    }

    /** Veil merge level anew (checks that build frames with different budgets in a row). */
    static void resetBudget() {
        for (Draw d : new Draw[]{fill, job}) d.veilLevel = 0;
        VEIL.veilLevel = 0;
    }

    /**
     * Leaving the world, change of dimension: waiting ribbons, plan, veil — anew; the running plan is drained first.
     */
    static void reset() {
        noVeilGaussians();
        stop();
        for (Draw d : new Draw[]{fill, job}) {
            d.forget();
            d.veilClear();
        }
        VEIL.veilClear();
        planned.clear();
        shown.clear();
        lastView = null;
        lastOut = null;
        resetBudget();
    }

    /** Waits for the running plan and drops it: its sources and views may belong to a world being left. */
    private static void stop() {
        if (planner != null) planner.stop();
        if (running) {
            running = false;
            job.record = null;
            job.forget();
            job.veilClear();
        }
    }


    /**
     * Runs a frame's plan off the caller's thread, one at a time ({@link #flush}). {@link #start} and {@link #await}
     * order memory: the plan sees everything the client thread wrote before starting it, and the client thread sees the
     * whole plan after {@link #await} returns true.
     */
    interface Planner {
        /** Start the plan (the previous one is done). */
        void start(Runnable plan);

        /** Wait at most nanos for the started plan; true when it is done. */
        boolean await(long nanos);

        /** Wait for the started plan, then release the thread (a later {@link #start} starts it again). */
        void stop();
    }

    /**
     * One named daemon thread, started by the first plan and released by {@link #stop}; a failing plan is dropped, not
     * drawn.
     */
    static final class Worker implements Planner {
        private final String name;
        private final Object lock = new Object();
        @Nullable
        private Thread thread;
        @Nullable
        private Runnable task;
        private boolean busy;
        private boolean warned;

        Worker(String name) {
            this.name = name;
        }

        @Override
        public void start(Runnable plan) {
            synchronized (lock) {
                task = plan;
                busy = true;
                if (thread == null) {
                    Thread t = new Thread(this::loop, name);
                    t.setDaemon(true);
                    thread = t;
                    t.start();
                }
                lock.notifyAll();
            }
        }

        private void loop() {
            Thread self = Thread.currentThread();
            while (true) {
                Runnable plan;
                synchronized (lock) {
                    while (task == null && thread == self) {
                        try {
                            lock.wait();
                        } catch (InterruptedException e) {
                            return;
                        }
                    }
                    if (thread != self) return;
                    plan = task;
                    task = null;
                }
                try {
                    plan.run();
                } catch (Throwable t) {
                    if (!warned) {
                        warned = true;
                        ua.zentix.incoming.Incoming.LOG.error("Smoke plan failed; the frame keeps the previous plan", t);
                    }
                } finally {
                    synchronized (lock) {
                        busy = false;
                        lock.notifyAll();
                    }
                }
            }
        }

        @Override
        public boolean await(long nanos) {
            synchronized (lock) {
                long end = System.nanoTime() + nanos;
                while (busy) {
                    long left = end - System.nanoTime();
                    if (left <= 0) return false;
                    try {
                        lock.wait(left / 1_000_000, (int) (left % 1_000_000));
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        return false;
                    }
                }
                return true;
            }
        }

        @Override
        public void stop() {
            Thread t;
            boolean interrupted = false;
            synchronized (lock) {
                while (busy) {
                    try {
                        lock.wait();
                    } catch (InterruptedException e) {
                        interrupted = true;
                    }
                }
                t = thread;
                thread = null;
                task = null;
                lock.notifyAll();
            }
            // idle and told to leave: it ends at once
            if (t != null) {
                try {
                    t.join(1000);
                } catch (InterruptedException e) {
                    interrupted = true;
                }
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    /**
     * A plan made off the client thread: its ribbon pieces relative to the planning eye, and its veil Gaussians.
     * {@link #replay} anchors them at the current eye, so ribbons and the veil face the current camera; the plan's choices
     * (budget) are the previous frame's.
     */
    static final class Recording implements Out {
        /**
         * Largest relative change of the pixel angle and frame half-diagonal, and eye step (m), a plan is drawn across.
         */
        static final double PROJECTION = 0.03, STEP = 1;
        private static final int RIBBON_DATA = 2 * FarSprites.Ribbons.FIELDS + 4;
        /** Ribbon pieces' ends, seed and across at a ({@link #RIBBON_DATA} numbers each). */
        private double[] ribbonData = new double[16 * RIBBON_DATA];
        /** Per piece: its visible opacity, the order {@code Draw.fit} keeps pieces in ({@link #rank} when recorded). */
        private float[] ranks = new float[16];
        private int count;
        private double[] veils = new double[8 * VEIL_FIELDS];
        private int veilCount;
        private double ex, ey, ez, pixel, edge;
        private float fx, fy, fz;
        private boolean anchored;
        /** Visible opacity of the piece recorded next. */
        float rank;
        /** Per piece: fill at the drawn view, the keep order, and whether this frame leaves it out ({@link #trim}). */
        private double[] fills = new double[16];
        private long[] order = new long[16];
        private boolean[] left = new boolean[16];
        /** Pieces the next replay leaves out ({@link #trim}). */
        int trimmed;
        private final FarSprites.RibbonShape shape = new FarSprites.RibbonShape();
        private final FarSprites.End endA = new FarSprites.End(), endB = new FarSprites.End();
        /**
         * Set by the plan when it finished; an unfinished or failed plan is not drawn. Its time on the planner's
         * thread.
         */
        volatile boolean complete;
        long nanos;
        private final float[] joint = new float[3];

        void clear() {
            count = veilCount = trimmed = 0;
            anchored = complete = false;
        }

        void anchor(FarView view) {
            Vec3 eye = view.camera();
            ex = eye.x;
            ey = eye.y;
            ez = eye.z;
            pixel = view.pixel();
            edge = view.edge();
            org.joml.Vector3f f = view.forward();
            fx = f.x;
            fy = f.y;
            fz = f.z;
            anchored = true;
        }

        /**
         * Chooses what of the plan the next {@link #replay} at view leaves out so that it fills at most budget screens;
         * false if that would be more than the budget's fading share. At the view it was planned for the plan keeps the
         * budget; at another one a turn brings pieces planned beside the old frame onto the screen (a 30° turn showed 20.2
         * screens of a 13.3-screen plan). Each recorded piece is measured on this screen by the plan's law; in the order
         * {@code Draw.fit} keeps pieces (most visible first) each stays if its fill still fits. Up to 1 − {@link #FIT_FADE}
         * of the budget over, what goes is what {@code fit} fades into the veil anyway, for one frame; more, and the frame
         * is planned for this view.
         */
        boolean trim(FarView view, double budget) {
            trimmed = 0;
            if (!anchored) return true;
            Vec3 eye = view.camera();
            org.joml.Vector3f f = view.forward();
            if (eye.x == ex && eye.y == ey && eye.z == ez && f.x == fx && f.y == fy && f.z == fz && view.pixel() == pixel && view.edge() == edge)
                return true;
            double ox = ex - eye.x, oy = ey - eye.y, oz = ez - eye.z, total = 0;
            for (int k = 0; k < count; k++) {
                readRibbon(k, ox, oy, oz);
                boolean strip = shape.set(view.far(), f.x, f.y, f.z, endA, endB, joint);
                fills[k] = shape.fill(view, strip);
                total += fills[k];
            }
            if (total <= budget) return true;
            if (total > (2 - FIT_FADE) * budget) return false;
            for (int k = 0; k < count; k++) order[k] = (long) Float.floatToIntBits(2 - ranks[k]) << 32 | k;
            java.util.Arrays.sort(order, 0, count);
            double sum = 0;
            for (int k = 0; k < count; k++) {
                int i = (int) order[k];
                left[i] = sum + fills[i] > budget;
                if (left[i]) trimmed++;
                else sum += fills[i];
            }
            return true;
        }

        /**
         * Whether this plan may be drawn at view: the same projection within {@link #PROJECTION} and an eye within
         * {@link #STEP}. Fill on screen grows as the inverse square of the pixel angle (a 4× zoom: 13 → 121 screens)
         * and as the eye nears a piece; beyond these limits {@link #trim} would leave out much of the frame.
         */
        boolean fits(FarView view) {
            if (!anchored) return true;
            Vec3 eye = view.camera();
            double dx = eye.x - ex, dy = eye.y - ey, dz = eye.z - ez;
            return Math.abs(view.pixel() / pixel - 1) <= PROJECTION && Math.abs(view.edge() / edge - 1) <= PROJECTION
                    && dx * dx + dy * dy + dz * dz <= STEP * STEP;
        }

        @Override
        public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
            if (count == ranks.length) {
                ranks = java.util.Arrays.copyOf(ranks, 2 * count);
                fills = new double[2 * count];
                order = new long[2 * count];
                left = new boolean[2 * count];
            }
            if ((count + 1) * RIBBON_DATA > ribbonData.length) ribbonData = java.util.Arrays.copyOf(ribbonData, 2 * ribbonData.length);
            ranks[count] = rank;
            int r = count++ * RIBBON_DATA, n = FarSprites.Ribbons.FIELDS;
            FarSprites.Ribbons.write(a, ribbonData, r);
            FarSprites.Ribbons.write(b, ribbonData, r + n);
            ribbonData[r + 2 * n] = seed;
            ribbonData[r + 2 * n + 1] = joint[0];
            ribbonData[r + 2 * n + 2] = joint[1];
            ribbonData[r + 2 * n + 3] = joint[2];
            return true;
        }

        /** Recorded piece r into {@link #endA}, {@link #endB} and {@link #joint}, moved by the eye's step; its seed. */
        private int readRibbon(int r, double ox, double oy, double oz) {
            int o = r * RIBBON_DATA, n = FarSprites.Ribbons.FIELDS;
            FarSprites.Ribbons.read(endA, ribbonData, o, ox, oy, oz, 1);
            FarSprites.Ribbons.read(endB, ribbonData, o + n, ox, oy, oz, 1);
            joint[0] = (float) ribbonData[o + 2 * n + 1];
            joint[1] = (float) ribbonData[o + 2 * n + 2];
            joint[2] = (float) ribbonData[o + 2 * n + 3];
            return (int) ribbonData[o + 2 * n];
        }

        /** The plan's veil is laid on the client thread ({@link #replay}). */
        @Override
        public void veil(Veil veil, int light) {
            throw new IllegalStateException("veil is laid at replay");
        }

        /** The plan's veil Gaussians, relative to the planning eye. */
        void veil(double[] gaussians, int n) {
            if (veils.length < n * VEIL_FIELDS) veils = new double[Math.max(n, 2 * veils.length / VEIL_FIELDS) * VEIL_FIELDS];
            System.arraycopy(gaussians, 0, veils, 0, n * VEIL_FIELDS);
            veilCount = n;
        }

        /**
         * Draw at the eye of view into out: positions move by the eye's step since planning, geometry faces this
         * camera, and what {@link #trim} chose for this view is left out.
         */
        void replay(FarView view, Out out, Draw veil) {
            if (!anchored) return;
            Vec3 cam = view.camera();
            double ox = ex - cam.x, oy = ey - cam.y, oz = ez - cam.z;
            for (int k = 0; k < count; k++) {
                if (trimmed > 0 && left[k]) continue;
                int seed = readRibbon(k, ox, oy, oz);
                out.ribbon(endA, endB, seed, joint);
            }
            veil.lay(view, out, veils, veilCount, ox, oy, oz);
        }
    }


    /**
     * A piece of a trail or a source's smoke strip — into the wait for the frame: the ribbon fills the screen
     * ({@link FarSprites.RibbonShape#fill}: a strip by its own vertices, the disc of the end, a veil “eye in the tube”), and its
     * fill is in the plan and the budget ({@link Draw#fit}: what does not fit is not drawn, the least visible first): 300
     * standing trails 30 m long would otherwise flood 29.5 screens of a 16-screen budget. Returns whether the strip lies; joint —
     * as with {@link Out#ribbon} (across at b).
     */
    static boolean ribbon(FarView view, Out out, FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
        return fill.holdRibbon(view, out, a, b, seed, joint);
    }

    /** A tube's drawn end at s ({@link Draw#taper}) into the frame's plan, as {@link #ribbon}. */
    static void taper(FarView view, Out out, FarSprites.End s, double ux, double uy, double uz, boolean leading, double share, int seed,
                      float[] joint) {
        fill.taper(view, out, s, ux, uy, uz, leading, share, seed, joint);
    }

    /**
     * A smoke source's strip piece (debris smoke, a spent booster, a plume with the volume off) between world cross-section centres
     * a and b, each with section σ, m, soot and dust per metre of axis, kg/m, dust albedo ω' by channel (after delta-Eddington,
     * {@link SmokeOptics#dustAlbedo}), the share of it that is smoke (not the fire body), places along the matter, m, and ages, s;
     * noise seed; joint and the ends' storage as for {@link #ribbon}. Optics as the trail's ({@code TrailModel}): soot at the law's
     * extinction ({@code CloudModel.SOOT_K}, as the clouds' volume), dust at {@link SmokeOptics#dustK}; colour per opacity of the
     * mixture by channel ({@code Smoke.perOpacity} in delta-Eddington terms). False — the piece lays no strip.
     */
    static boolean strip(FarView view, Out out, double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by,
                         double bz, double sb, double sootB, double dustB, float wr, float wg, float wb, double smoke, double alongA, double alongB,
                         double ageA, double ageB, int seed, StripJoint joint, FarSprites.End a, FarSprites.End b) {
        return strip(fill, view, out, ax, ay, az, sa, sootA, dustA, bx, by, bz, sb, sootB, dustB, wr, wg, wb, smoke, alongA, alongB, ageA, ageB, seed, joint, a, b);
    }

    private static boolean strip(Draw into, FarView view, Out out, double ax, double ay, double az, double sa, double sootA, double dustA, double bx,
                                 double by, double bz, double sb, double sootB, double dustB, float wr, float wg, float wb, double smoke, double alongA,
                                 double alongB, double ageA, double ageB, int seed, StripJoint joint, FarSprites.End a, FarSprites.End b) {
        float[] across = joint.from(ax, ay, az);
        joint.to(bx, by, bz);
        if (!(sootA + sootB + dustA + dustB > 0) || !(sa > 0) || !(sb > 0)) {
            across[0] = Float.NaN;
            return false;
        }
        Vec3 cam = view.camera();
        stripEnd(view, joint, a, ax - cam.x, ay - cam.y, az - cam.z, sa, sootA, dustA, wr, wg, wb, smoke, alongA, ageA);
        stripEnd(view, joint, b, bx - cam.x, by - cam.y, bz - cam.z, sb, sootB, dustB, wr, wg, wb, smoke, alongB, ageB);
        if (into.holdRibbon(view, out, a, b, seed, across)) return true;
        across[0] = Float.NaN;
        return false;
    }

    /**
     * The across vector a source's strip pieces share at their joints ({@link #strip}): kept only from a piece whose end b is the
     * next piece's end a. A source lays several runs (breaks, lone puffs, the trails of a strike's burning drops), and a run's
     * first piece took the last run's across vector, its first edge skewed or collapsed to a triangle.
     */
    static final class StripJoint {
        final float[] across = {Float.NaN, 0, 0};
        private double x = Double.NaN, y, z;
        /**
         * The last end's light ({@link #stripEnd}): its colour per opacity and the air before it, and what they follow from. The next
         * piece of the run starts from the same end, and the two depend on nothing else: half of a frame's exponents.
         */
        @Nullable
        private FarView seen;
        private double ex, ey, ez, sigma, soot, dust, air;
        private float wr, wg, wb, r, g, b;

        /** The across vector for a piece starting at (ax, ay, az): none unless the last piece ended there. */
        float[] from(double ax, double ay, double az) {
            if (ax != x || ay != y || az != z) across[0] = Float.NaN;
            return across;
        }

        void to(double bx, double by, double bz) {
            x = bx;
            y = by;
            z = bz;
        }

        void reset() {
            across[0] = Float.NaN;
            x = Double.NaN;
            seen = null;
        }
    }

    /** One end of {@link #strip}. */
    private static void stripEnd(FarView view, StripJoint last, FarSprites.End e, double x, double y, double z, double sigma, double soot, double dust, float wr,
                                 float wg, float wb, double smoke, double along, double age) {
        double kd = SmokeOptics.dustK(wr, wg, wb), es = SmokeOptics.SOOT_K * soot, ed = kd * dust, scaled = es + ed;
        double ext = CloudModel.SOOT_K * soot + kd * dust, d = Math.sqrt(x * x + y * y + z * z);
        double g = scaled > 0 ? (es * SmokeOptics.SOOT_G + ed * SmokeOptics.DUST_G) / scaled : SmokeOptics.DUST_G;
        double tau = scaled / (Math.sqrt(2 * Math.PI) * sigma);
        if (last.seen != view || last.ex != x || last.ey != y || last.ez != z || last.sigma != sigma || last.soot != soot || last.dust != dust
                || last.wr != wr || last.wg != wg || last.wb != wb) {
            last.seen = view;
            last.ex = x;
            last.ey = y;
            last.ez = z;
            last.sigma = sigma;
            last.soot = soot;
            last.dust = dust;
            last.wr = wr;
            last.wg = wg;
            last.wb = wb;
            last.r = channel(es, ed, wr, g, tau);
            last.g = wg == wr ? last.r : channel(es, ed, wg, g, tau);
            last.b = wb == wg ? last.g : channel(es, ed, wb, g, tau);
            last.air = view.air(d, y);
        }
        FarSprites.Ribbons.end(e, x, y, z, sigma, ext, last.r, last.g, last.b, smoke * last.air, OPEN_SKY, along, 20 * age, view.pixel());
        // the mixture's albedo after delta-Eddington, its green channel (the sun's shade, FarSprites.End#albedo)
        e.albedo = (float) (scaled > 0 ? (es * SmokeOptics.SOOT_W + ed * wg) / scaled : wg);
    }

    /** Screen colour per opacity of one channel of a soot and dust mixture ({@link #stripEnd}). */
    private static float channel(double es, double ed, float dustW, double g, double tau) {
        double w = es + ed > 0 ? (es * SmokeOptics.SOOT_W + ed * dustW) / (es + ed) : dustW;
        return (float) Math.pow(ua.zentix.incoming.client.fx.plume.Smoke.perOpacity(w, g, tau), 1 / 2.2);
    }

    /** Noise seed 0…255 of a strip from a stable identity (projectile, source seed). */
    static int noiseSeed(long id) {
        return (int) (mix(id) >>> 56);
    }


    /** The frame's ribbon pieces and veil: waiting, planned within the budget, drawn. */
    private static final class Draw {
        private final Runnable task = () -> {
            long start = System.nanoTime();
            flush();
            this.record.nanos = System.nanoTime() - start;
            this.record.complete = true;
        };
        /** Non-null while this instance plans a frame for the planner: its draw calls and veil go there. */
        @Nullable
        Recording record;
        /** Camera vectors of the frame this instance fills ({@link #cameraBasis}). */
        final org.joml.Vector3f[] basis = {new org.joml.Vector3f(), new org.joml.Vector3f(), new org.joml.Vector3f()};
        /** Looks and sinks of ribbons (in the game all of the frame's ribbons are the same). */
        private FarView[] ribbonView = new FarView[4];
        private Out[] ribbonOut = new Out[4];
        private int ribbonContexts;
        /** Ribbons of the frame waiting for the plan: {@link #RIBBON_FIELDS} numbers each. */
        private double[] ribbons = new double[16 * RIBBON_FIELDS];
        private int ribbonCount;
        private final FarSprites.RibbonShape shape = new FarSprites.RibbonShape();
        private final float[] ribbonJoint = new float[3];
        private final FarSprites.End ribbonA = new FarSprites.End(), ribbonB = new FarSprites.End();
        /** Per waiting piece: the share of its matter {@link #fit} fades into the veil (1 — not drawn as a ribbon). */
        private double[] faded = new double[16];
        /** Budget selection order ({@link #fit}). */
        private long[] order = new long[16];
        private final Cells cells = new Cells();
        /**
         * Veil of the frame: substance Gaussians at the eye ({@link #VEIL_FIELDS} numbers per Gaussian); the thickness
         * along rays is computed by {@link #veilFlush}.
         */
        private double[] veils = new double[8 * VEIL_FIELDS];
        private boolean[] veilGone = new boolean[8];
        private int veilCount, veilLevel;
        @Nullable
        private Out veilOut;
        private FarView veilView;
        private final Veil veil = new Veil();
        /**
         * Measurement of the last frame: fill by ribbons, in screens, after the budget and before it; veil Gaussians; pieces
         * drawn at least in part; pieces planned.
         */
        double lastFill, lastFloor, lastRaw;
        int lastVeils, lastItems, lastRibbons;

        /**
         * Frame: waiting ribbon pieces draw within {@link #FILL_BUDGET}, regardless of their count. Each piece's fill is its
         * own ({@code FarSprites.RibbonShape#fill}); past {@link #FIT_FADE} of the budget the least visible fade into the
         * veil around the eye ({@link #fit}), so the fill limit holds by construction.
         */
        void flush() {
            if (faded.length < ribbonCount) faded = new double[2 * ribbonCount];
            java.util.Arrays.fill(faded, 0, ribbonCount, 0);
            int n = FarSprites.Ribbons.FIELDS;
            double raw = 0;
            for (int k = 0; k < ribbonCount; k++) raw += ribbons[k * RIBBON_FIELDS + 2 * n + 5];
            lastRaw = raw;
            double budget = SmokeRibbons.budget, floor = raw;
            if (floor > FIT_FADE * budget) floor = fit(budget);
            drawRibbons();
            double drawn = 0;
            int items = 0;
            for (int k = 0; k < ribbonCount; k++) {
                if (faded[k] >= 1) continue;
                drawn += ribbons[k * RIBBON_FIELDS + 2 * n + 5];
                items++;
            }
            lastFill = drawn;
            lastFloor = floor;
            lastItems = items;
            lastRibbons = ribbonCount;
            forget();
            veilFlush();
        }

        /**
         * Pieces by visible opacity, most visible first, keep their fill while it fits the budget; the rest enter the
         * near-eye veil with the same optical depth along rays and are not drawn as ribbons. Pieces selected in the last 15 %
         * of the budget ({@link #FIT_FADE}) fade into the veil smoothly, without a jump at the threshold. Returns the fill of
         * the kept pieces.
         */
        private double fit(double budget) {
            int n = FarSprites.Ribbons.FIELDS, m = 0;
            for (int k = 0; k < ribbonCount; k++) {
                if (m == order.length) order = java.util.Arrays.copyOf(order, 2 * m);
                // by visible opacity from larger to smaller: key — 2 − visible (positive floats sort as integers)
                order[m++] = (long) Float.floatToIntBits((float) (2 - ribbons[k * RIBBON_FIELDS + 2 * n + 6])) << 32 | k;
            }
            java.util.Arrays.sort(order, 0, m);
            double sum = 0;
            int cut = 0;
            while (cut < m && sum + fillOf((int) order[cut]) <= budget) sum += fillOf((int) order[cut++]);
            double acc = 0;
            for (int i = 0; i < m; i++) {
                int k = (int) order[i];
                if (i >= cut) {
                    faded[k] = 1;
                    continue;
                }
                acc += fillOf(k);
                faded[k] = smoothstep(FIT_FADE * budget, budget, acc);
            }
            return sum;
        }

        private double fillOf(int k) {
            return ribbons[k * RIBBON_FIELDS + 2 * FarSprites.Ribbons.FIELDS + 5];
        }

        /**
         * Ribbons that stayed within the budget — into the frame in order (across at a — as the previous piece of the
         * same ribbon gave it), the budget's fading share off their opacity; that share of their matter goes to the veil
         * ({@link #fit}): turned away, a piece's matter would vanish, and the view's turn changes what fits.
         */
        private void drawRibbons() {
            int n = FarSprites.Ribbons.FIELDS;
            for (int k = 0; k < ribbonCount; k++) {
                int o = k * RIBBON_FIELDS;
                if (faded[k] > 0) {
                    int c = (int) ribbons[o + 2 * n + 4];
                    FarSprites.Ribbons.read(ribbonA, ribbons, o, 0, 0, 0, 1);
                    FarSprites.Ribbons.read(ribbonB, ribbons, o + n, 0, 0, 0, 1);
                    veilPiece(ribbonOut[c], ribbonView[c], ribbonA, ribbonB, faded[k], 4);
                }
                if (faded[k] >= 1) continue;
                double keep = 1 - faded[k];
                if (record != null) record.rank = (float) ribbons[o + 2 * n + 6];
                ribbonJoint[0] = (float) ribbons[o + 2 * n + 1];
                ribbonJoint[1] = (float) ribbons[o + 2 * n + 2];
                ribbonJoint[2] = (float) ribbons[o + 2 * n + 3];
                FarSprites.Ribbons.read(ribbonA, ribbons, o, 0, 0, 0, keep);
                FarSprites.Ribbons.read(ribbonB, ribbons, o + n, 0, 0, 0, keep);
                ribbonOut[(int) ribbons[o + 2 * n + 4]].ribbon(ribbonA, ribbonB, (int) ribbons[o + 2 * n], ribbonJoint);
            }
        }

        /** Waiting ribbons and their views — anew (end of frame, leaving the world). */
        void forget() {
            ribbonContexts = ribbonCount = 0;
            java.util.Arrays.fill(ribbonView, null);
            java.util.Arrays.fill(ribbonOut, null);
        }

        /** View and receiver of this frame's inputs (all share them in the game); null — no inputs. */
        @Nullable
        FarView frameView() {
            return ribbonContexts > 0 ? ribbonView[0] : null;
        }

        @Nullable
        Out frameOut() {
            return ribbonContexts > 0 ? ribbonOut[0] : null;
        }

        /** The frame's inputs are complete: the plan's draw calls go to rec, anchored at this frame's eye. */
        void seal(Recording rec) {
            rec.clear();
            FarView v = frameView();
            if (v != null) rec.anchor(v);
            record = rec;
            for (int c = 0; c < ribbonContexts; c++) ribbonOut[c] = rec;
        }

        /** Look and sink of the frame's ribbons (in the game all are the same): number. */
        private int context(FarView view, Out out) {
            if (ribbonContexts == 0 || ribbonView[ribbonContexts - 1] != view || ribbonOut[ribbonContexts - 1] != out) {
                if (ribbonContexts == ribbonView.length) {
                    ribbonView = java.util.Arrays.copyOf(ribbonView, 2 * ribbonContexts);
                    ribbonOut = java.util.Arrays.copyOf(ribbonOut, 2 * ribbonContexts);
                }
                ribbonView[ribbonContexts] = view;
                ribbonOut[ribbonContexts] = out;
                ribbonContexts++;
            }
            return ribbonContexts - 1;
        }

        /** A ribbon piece — into the wait for the frame ({@link SmokeRibbons#ribbon}). */
        boolean holdRibbon(FarView view, Out out, FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
            FarSprites.RibbonShape q = shape;
            org.joml.Vector3f f = view.forward();
            float jx = joint[0], jy = joint[1], jz = joint[2];
            boolean strip = q.set(view.far(), f.x, f.y, f.z, a, b, joint), broke = q.broke;
            float shareA = q.shareA;
            b.arrive = q.shareB;
            // the matter around the eye goes to the veil; a curved piece's sub-pieces (End#lays) hand over their strip's share, its
            // capsule its end-on share, each by its own inside, so what the frame draws and the veil sum to the piece's matter
            if (q.inside > 0) veilPiece(out, view, a, b, q.inside * veiled(view, a, b), AROUND_EYE);
            double fill = q.fill(view, strip);
            if (fill > 0) {
                if ((ribbonCount + 1) * RIBBON_FIELDS > ribbons.length) ribbons = java.util.Arrays.copyOf(ribbons, 2 * ribbons.length);
                int o = ribbonCount++ * RIBBON_FIELDS, n = FarSprites.Ribbons.FIELDS;
                FarSprites.Ribbons.write(a, ribbons, o);
                FarSprites.Ribbons.write(b, ribbons, o + n);
                ribbons[o + 2 * n] = seed;
                ribbons[o + 2 * n + 1] = joint[0];
                ribbons[o + 2 * n + 2] = joint[1];
                ribbons[o + 2 * n + 3] = joint[2];
                ribbons[o + 2 * n + 4] = context(view, out);
                ribbons[o + 2 * n + 5] = fill;
                ribbons[o + 2 * n + 6] = q.shown(a, b);
            }
            if (strip) {
                joint[0] = q.nx;
                joint[1] = q.ny;
                joint[2] = q.nz;
            } else if (q.cap) joint[0] = Float.NaN;
            if (broke && !tapering) elbow(view, out, a, b, seed, jx, jy, jz, a.arrive, shareA);
            return strip;
        }

        /**
         * The share of a piece's matter it lays ({@link FarSprites.End#lays}): a curved piece's sub-piece its strip, the mean of its
         * nodes' shares; its capsule the rest, at the piece's shares as {@code FarFlightView.curve} sets them; a whole piece all.
         */
        private static double veiled(FarView view, FarSprites.End a, FarSprites.End b) {
            if (a.lays == FarSprites.End.STRIP) return Math.clamp(0.5 * (a.strip + b.strip), 0, 1);
            if (a.lays != FarSprites.End.CAPSULE) return 1;
            double chord = Float.isNaN(a.strip) || Float.isNaN(b.strip) ? FarSprites.RibbonShape.stripShare(view.far(), a, b) : 0;
            double sa = Float.isNaN(a.strip) ? chord : a.strip, sb = Float.isNaN(b.strip) ? chord : b.strip;
            return Math.clamp(1 - 0.5 * (sa + sb), 0, 1);
        }

        /**
         * A bend too sharp for the pieces to share their across vector at end a ({@code RibbonShape.broke}): each piece ends there
         * as a trail's end does ({@link #taper}), the previous one on along its own direction (across the ray: the node × its
         * across vector (px, py, pz), which is the previous piece's direction × the ray, normalised), this one back from b (cut
         * straight across their full widths, the two pieces meet at the turn of a booster's climb as a hard-edged wedge); each end
         * keeps its piece's strip share at a: the previous one's {@code before} (the share it arrived with, {@link FarSprites.End#arrive}),
         * this one's {@code share}.
         */
        private void elbow(FarView view, Out out, FarSprites.End a, FarSprites.End b, int seed, float px, float py, float pz, float before,
                           float share) {
            double ex = a.y * pz - a.z * py, ey = a.z * px - a.x * pz, ez = a.x * py - a.y * px, el = Math.sqrt(ex * ex + ey * ey + ez * ez);
            if (el > 1e-9) {
                elbowJoint[0] = px;
                elbowJoint[1] = py;
                elbowJoint[2] = pz;
                taper(view, out, a, ex / el, ey / el, ez / el, false, before, seed, elbowJoint);
            }
            double dx = a.x - b.x, dy = a.y - b.y, dz = a.z - b.z, d = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d > 1e-9) taper(view, out, a, dx / d, dy / d, dz / d, true, share, seed, elbowJoint);
        }

        /**
         * A tube's drawn end at end s, outward along the unit (ux, uy, uz) ({@link RibbonNoise#END_PIECES}): {@code leading} — the
         * trail runs on from s and its end lies before it (laid outer node first; joint out — the across vector at s for the piece
         * after it), else the trail ran into s (joint in — the across vector at s). The end is the tube's rounded end, whose outline
         * from any side is a half disc across the view ray: its nodes lie across the ray through s, along the tube's direction on
         * screen (laid along the tube itself, a piece seen nearly end-on squeezes its end into a band as wide as the tube and a few
         * pixels long, a flat sheet cut straight across). Every node takes {@code share}, the strip share of the piece the end closes
         * at s ({@code NaN} — each piece its own; {@link FarSprites.End#strip}): with the end's own, its strip meets the piece at a
         * different depth along a straight line across the full width.
         */
        void taper(FarView view, Out out, FarSprites.End s, double ux, double uy, double uz, boolean leading, double share, int seed,
                   float[] joint) {
            // the tube's own direction, as its pieces run (from the outer node in when leading): the end is lit as the tube
            float tx = (float) (leading ? -ux : ux), ty = (float) (leading ? -uy : uy), tz = (float) (leading ? -uz : uz);
            double rl = Math.sqrt(s.x * s.x + s.y * s.y + s.z * s.z);
            if (rl > 1e-9) {
                double rx = s.x / rl, ry = s.y / rl, rz = s.z / rl, along = ux * rx + uy * ry + uz * rz;
                double qx = ux - along * rx, qy = uy - along * ry, qz = uz - along * rz, ql = Math.sqrt(qx * qx + qy * qy + qz * qz);
                // exactly end-on the direction across the ray is undefined; the end is then the piece's disc
                if (ql > 1e-3) {
                    ux = qx / ql;
                    uy = qy / ql;
                    uz = qz / ql;
                }
            }
            boolean outer = tapering;
            tapering = true;
            try {
                taperNodes(view, out, s, ux, uy, uz, leading, (float) share, tx, ty, tz, seed, joint);
            } finally {
                tapering = outer;
            }
        }

        private void taperNodes(FarView view, Out out, FarSprites.End s, double ux, double uy, double uz, boolean leading, float share,
                                float tx, float ty, float tz, int seed, float[] joint) {
            double tau = s.tau, sigma = s.sigma;
            if (leading) joint[0] = Float.NaN;
            FarSprites.End at = taperS;
            at.copy(s);
            at.strip = share;
            at.tanX = tx;
            at.tanY = ty;
            at.tanZ = tz;
            FarSprites.End prev = leading ? endNode(taperA, at, RibbonNoise.END_PIECES, tau, sigma, ux, uy, uz, -1) : at;
            for (int i = 1; i <= RibbonNoise.END_PIECES; i++) {
                int k = leading ? RibbonNoise.END_PIECES - i : i;
                FarSprites.End next = k == 0 ? at : endNode(prev == taperA ? taperB : taperA, at, k, tau, sigma, ux, uy, uz, leading ? -1 : 1);
                holdRibbon(view, out, prev, next, seed, joint);
                prev = next;
            }
        }

        /**
         * Node k of {@link #taper}'s end from s (its strip share and tube direction the end's): moved k·step along u, its depth the
         * end's share, its place along moved ({@code sign}).
         */
        private static FarSprites.End endNode(FarSprites.End into, FarSprites.End s, int k, double tau, double sigma, double ux, double uy, double uz,
                                              int sign) {
            double x = RibbonNoise.endAt(k, tau) * sigma;
            into.copy(s);
            into.x += ux * x;
            into.y += uy * x;
            into.z += uz * x;
            into.tau = tau * RibbonNoise.endShare(k, tau);
            into.along += sign * x;
            into.atX += ux * x;
            into.atY += uy * x;
            into.atZ += uz * x;
            into.miterX = Float.NaN;
            into.miterIn = 0;
            return into;
        }

        /** {@link #taper}'s nodes and {@link #elbow}'s joint (client thread, the filling Draw). */
        private final FarSprites.End taperA = new FarSprites.End(), taperB = new FarSprites.End(), taperS = new FarSprites.End();
        private final float[] elbowJoint = new float[3];
        /**
         * Inside {@link #taper}: an end's pieces never elbow (they share its scratch nodes, and a cap shares its piece's across
         * vector); a bend in a cap's piece is drawn as is.
         */
        private boolean tapering;

        /** Veil Gaussians of a ribbon piece around the eye, most ({@link #veilPiece}; {@link #VEIL_MAX} merges beyond). */
        static final int AROUND_EYE = 32;

        /**
         * The share {@code inside} of a ribbon piece's matter around the eye ({@code FarSprites.RibbonShape#inside}) into the frame's
         * veil, ray by ray ({@link #veilAdd}): Gaussians of the tube's σ no farther apart than σ along the piece, each holding its
         * stretch of the axis (∫τ across · length). One quad of the whole tube's thickness laid an even pall over the frame, also
         * where the rays pass beside the tube (a SAM trail drifting through the camera, {@code EyeInSmokeTest}).
         */
        private void veilPiece(Out out, FarView view, FarSprites.End a, FarSprites.End b, double inside, int most) {
            double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
            double sigma = 0.5 * (a.sigma + b.sigma), across = Math.sqrt(2 * Math.PI) * 0.5 * (a.tau * a.sigma + b.tau * b.sigma);
            if (!(sigma > 0) || !(across > 0)) return;
            // at most `most` a piece: around the eye one a σ of a long piece (an ICBM's 100 m pieces at four are beads 25 m
            // apart along the gaze), far away four (a thin piece the budget turned away is haze); each as wide as its stretch needs
            int n = Math.clamp((long) Math.ceil(len / sigma), 1, most);
            double share = inside * 0.5 * (a.share + b.share), wide = Math.sqrt(sigma * sigma + sq(len / n) / 12);
            for (int k = 0; k < n; k++) {
                double u = (k + 0.5) / n;
                veilAdd(out, view, a.x + dx * u, a.y + dy * u, a.z + dz * u, wide, wide, across * len / n, a.r, a.g, a.b, share);
            }
        }

        /**
         * Substance Gaussian at the eye — into the frame's veil: center (px, py, pz) from the eye, σ horizontally and
         * vertically, attenuation of the whole mass ext (m²), color of the thick layer (r, g, b), share share (how many
         * of its puffs melted). A Gaussian that along no ray reaches {@link #VEIL_MIN} is not used: thickness along a
         * ray from the eye — not more than the thickness through the middle along the thinnest axis, ext/(2π·σh·min(σh,
         * σv)).
         */
        boolean veilAdd(Out out, FarView view, double px, double py, double pz, double sh, double sv, double ext, float r, float g, float b,
                        double share) {
            if (!(share > 0) || !(ext > 0) || !(sh > 0) || !(sv > 0)) return false;
            if ((1 - Math.exp(-ext / (2 * Math.PI * sh * Math.min(sh, sv)))) * share < VEIL_MIN) return false;
            if ((veilCount + 1) * VEIL_FIELDS > veils.length) veils = java.util.Arrays.copyOf(veils, 2 * veils.length);
            int o = veilCount++ * VEIL_FIELDS;
            veils[o] = px;
            veils[o + 1] = py;
            veils[o + 2] = pz;
            veils[o + 3] = sh;
            veils[o + 4] = sv;
            veils[o + 5] = ext;
            veils[o + 6] = r;
            veils[o + 7] = g;
            veils[o + 8] = b;
            veils[o + 9] = Math.min(share, 1);
            veilOut = out;
            veilView = view;
            return true;
        }

        void veilClear() {
            veilCount = 0;
            veilOut = null;
            veilView = null;
        }


        /**
         * Client thread: a replayed plan's veil Gaussians, moved by (ox, oy, oz) to the eye of view, merged and laid
         * into out.
         */
        void lay(FarView view, Out out, double[] gaussians, int n, double ox, double oy, double oz) {
            if (veils.length < n * VEIL_FIELDS) veils = new double[Math.max(n, 2 * veils.length / VEIL_FIELDS) * VEIL_FIELDS];
            System.arraycopy(gaussians, 0, veils, 0, n * VEIL_FIELDS);
            for (int o = 0; o < n * VEIL_FIELDS; o += VEIL_FIELDS) {
                veils[o] += ox;
                veils[o + 1] += oy;
                veils[o + 2] += oz;
            }
            veilCount = n;
            veilOut = n > 0 ? out : null;
            veilView = view;
            veilFlush();
        }

        /**
         * Frame veil — one grid over the screen ({@link Veil}): at each vertex the thickness along its ray through all
         * the veil's Gaussians; if there are more than {@link #VEIL_MAX} — the close ones merge ({@link #veilMerge}).
         */
        private void veilFlush() {
            if (record != null) {
                // the veil is laid at the eye of the frame that draws the plan (Recording.replay)
                int n = veilOut != null ? veilCount : 0;
                record.veil(veils, n);
                lastVeils = n;
                veilClear();
                return;
            }
            if (veilOut != null && veilCount > 0) {
                if (veilCount > VEIL_MAX || veilLevel > 0) veilMerge();
                veil.fill(veilView, veils, veilCount);
                if (veil.any()) veilOut.veil(veil, OPEN_SKY);
            } else {
                veilLevel = 0;
                noVeilGaussians();
            }
            lastVeils = veilOut != null ? veilCount : 0;
            veilClear();
        }

        /**
         * Veil Gaussians more than {@link #VEIL_MAX} (thickness along the ray of each vertex through each: CPU cost) —
         * the close ones merge by the same law: attenuation — by sum, center and moments — by visible (attenuation ×
         * share), color — average by it (so the veil and the colors mix by thickness). Cell — a direction from the eye
         * (a cube face, n × n per face), an octave of distance and an octave of size; each level is larger, the last
         * one — by the face: there are no more than seven.
         */
        private void veilMerge() {
            // Keep the previous coarsening until the finer level has headroom, just like the quad budget.
            // Otherwise 50 -> 48 finer groups removed a whole merge pass, changing 24 Gaussians to 48 at once.
            int was = veilLevel;
            veilLevel = 0;
            for (int level = 0; veilCount > VEIL_MAX || level < was && veilCount > HYSTERESIS * VEIL_MAX; level++) {
                int n = Math.max(1, 8 >> level), coarse = Math.max(0, level - 1);
                boolean last = level >= 5;
                if (veilGone.length < veilCount) veilGone = new boolean[2 * veilCount];
                java.util.Arrays.fill(veilGone, 0, veilCount, false);
                cells.clear();
                for (int c = 0; c < veilCount; c++) {
                    int o = c * VEIL_FIELDS;
                    double px = veils[o], py = veils[o + 1], pz = veils[o + 2], s = Math.max(veils[o + 3], veils[o + 4]);
                    double ax = Math.abs(px), ay = Math.abs(py), az = Math.abs(pz), m = Math.max(ax, Math.max(ay, az));
                    int face;
                    double u, v;
                    if (!(m > 0)) {
                        face = 6;
                        u = v = 0;
                    } else if (m == ax) {
                        face = px > 0 ? 0 : 1;
                        u = py / m;
                        v = pz / m;
                    } else if (m == ay) {
                        face = py > 0 ? 2 : 3;
                        u = px / m;
                        v = pz / m;
                    } else {
                        face = pz > 0 ? 4 : 5;
                        u = px / m;
                        v = py / m;
                    }
                    long key = face;
                    if (!last) {
                        long iu = (long) Math.min(n - 1, Math.floor((u + 1) * 0.5 * n)), iv = (long) Math.min(n - 1, Math.floor((v + 1) * 0.5 * n));
                        int far = Math.getExponent(Math.max(Math.sqrt(px * px + py * py + pz * pz), Math.max(s, 1e-3))) >> coarse;
                        int size = Math.getExponent(Math.max(s, 1e-3)) >> coarse;
                        key = mix(mix(mix(mix(face) + iu) + iv) + far) + size;
                    }
                    int first = cells.get(key);
                    if (first < 0) {
                        cells.put(key, c);
                        continue;
                    }
                    absorbVeil(first * VEIL_FIELDS, o);
                    veilGone[c] = true;
                }
                int k = 0;
                for (int c = 0; c < veilCount; c++) {
                    if (veilGone[c]) continue;
                    if (k != c) System.arraycopy(veils, c * VEIL_FIELDS, veils, k * VEIL_FIELDS, VEIL_FIELDS);
                    k++;
                }
                veilCount = k;
                veilLevel = level + 1;
            }
        }

        /** Veil Gaussian with b — into the Gaussian with a ({@link #veilMerge}). */
        private void absorbVeil(int a, int b) {
            double wa = veils[a + 5] * veils[a + 9], wb = veils[b + 5] * veils[b + 9], w = wa + wb, ext = veils[a + 5] + veils[b + 5];
            if (!(w > 0)) return;
            double fa = wa / w, fb = wb / w;
            double mx = fa * veils[a] + fb * veils[b], my = fa * veils[a + 1] + fb * veils[b + 1], mz = fa * veils[a + 2] + fb * veils[b + 2];
            double ax = veils[a] - mx, ay = veils[a + 1] - my, az = veils[a + 2] - mz, bx = veils[b] - mx, by = veils[b + 1] - my, bz = veils[b + 2] - mz;
            double sh2 = fa * (veils[a + 3] * veils[a + 3] + 0.5 * (ax * ax + az * az)) + fb * (veils[b + 3] * veils[b + 3] + 0.5 * (bx * bx + bz * bz));
            double sv2 = fa * (veils[a + 4] * veils[a + 4] + ay * ay) + fb * (veils[b + 4] * veils[b + 4] + by * by);
            veils[a] = mx;
            veils[a + 1] = my;
            veils[a + 2] = mz;
            veils[a + 3] = Math.sqrt(sh2);
            veils[a + 4] = Math.sqrt(sv2);
            veils[a + 5] = ext;
            for (int c = 6; c <= 8; c++) veils[a + c] = fa * veils[a + c] + fb * veils[b + c];
            veils[a + 9] = Math.min(1, w / ext);
        }
    }

    /** World light under open sky without block light (packed, for the lightmap). */
    private static final int OPEN_SKY = LightTexture.pack(0, 15);

    /**
     * Veil of a cloud around the eye — this many blocks in front of it (closer, the layer's squares melt at the near
     * plane).
     */
    static final double VEIL_AT = 2;
    /**
     * The veil's own mesh ({@link Veil}) lies this many blocks in front of the eye, just past the near plane (0.05): the
     * frame's depth cuts it only at the first-person hand, so the Beer–Lambert share reaches every surface from the eye
     * on; at {@link #VEIL_AT} a wall nearer than 2 m lost its veil and a surface crossing 2 m showed a hard edge.
     */
    static final double MESH_AT = 0.1;
    /**
     * Nearer than this a distance behind the pixel is the first-person hand ({@code pall.glsl} {@code PALL_HAND}): the
     * veil leaves it alone (centimetres of dust show nothing), so the mesh at {@link #MESH_AT} does not cut the hand.
     */
    static final double HAND = 0.12;
    /** A Gaussian that along no veil ray covers more than this share is not put into the veil. */
    static final double VEIL_MIN = 0.004;
    /** Numbers per veil Gaussian: center from the eye (3), σh, σv, mass attenuation, color (3), share. */
    static final int VEIL_FIELDS = 10;
    /**
     * Veil cells along each screen axis. The substance's edge at the eye on screen — ~σ/distance; for a SAM trail
     * passing through the camera (σ ~5 m) — tens of degrees: a cell of ~13° (field of view 70°) holds it, and linear
     * blending across a cell is smooth.
     */
    static final int VEIL_CELLS = 12;

    /**
     * The substance around the eye — a veil over the screen (its Gaussians' puffs melted: a square right up to the eye
     * would fill the screen with its edge). Thickness — along each grid vertex's ray over the whole screen
     * ({@link #VEIL_CELLS}², a square in tangents ±tg of the angle to the screen's edge, {@link #VEIL_AT} blocks in
     * front of the eye) through each Gaussian ({@link #sightDepth}); vertex opacity — 1 − e^(−Στ), color — average by
     * thickness (scattering of the mix of substances at the eye — shares by thickness, as for {@link #thick}); between
     * vertices — linear. Before, the veil was one square with the thickness along one ray — the screen's middle: a
     * trail passing through the camera lay as an even white pall over the whole frame (brightness SD 1.5–3 of 255),
     * although the substance at the eye is a band of the tube, denser along it and clear above and below it (complaint
     * 24.10, final pass 3.7.0, scene sam-burst).
     */
    static final class Veil {
        /** Vertices along an axis. */
        static final int N = VEIL_CELLS + 1;
        /** Half-size of the grid in tangents from the screen's middle. */
        double extent;
        final double[] tau = new double[N * N];
        final float[] r = new float[N * N], g = new float[N * N], b = new float[N * N];
        /**
         * Where the vertex's matter lies along its ray, distances along the view axis (as the world's distance behind a
         * pixel, {@code SceneDepth}), in two parts with shares {@code near} and 1 − {@code near} of the ray's depth τ (as the
         * shader reads it from the vertex opacity and fog bytes, {@link #shaderTau}, {@link #deeper}): the matter the eye
         * is inside, even from the eye over {@code nearWidth} with the matter's extinction at the eye as its density
         * ({@link #eyeSigma}: exact near the eye), and the matter ahead, even over {@code middle} ± √3 {@code width} (from
         * {@link #sightMoments}; a house in front of a distant cloud keeps its colour). Optical depth to a world point at
         * distance x: τ·(near·clamp(x/w₀) + (1 − near)·clamp((x − m + √3w)/(2√3w))), the segment cut at the eye; {@code fx.fsh} lays on the world the share (1 − e^(−that))/(1 −
         * e^(−τ)) of the vertex's opacity (Beer–Lambert: a block at 3 m in dust of σ 0.1 keeps 74 % of its contrast, at
         * 30 m 5 %). The matter around the eye and the matter ahead keep their own shapes ({@link #split}): haze at the
         * eye and a clump ahead, or a trail along the gaze. {@code fx.vsh} weights each
         * part's numbers by that part's own opacity, so a vertex without a part does not pull it in its cell.
         */
        final float[] middle = new float[N * N], width = new float[N * N], near = new float[N * N], nearWidth = new float[N * N],
                deeper = new float[N * N];

        /**
         * How many times the ray's depth exceeds what the vertex opacity byte carries (at most −ln 0.001): in the vertex's
         * fog byte ({@code Normal.x}, the veil takes no Minecraft fog) as log₁₀₀₀ of the ratio, 5.6 % steps, so the
         * profile keeps its true slopes and extent in dense matter.
         */
        static final double DEEPER_MAX = 1000;

        /** The depth ratio as the fog byte carries it. */
        static double byteDeeper(double ratio) {
            return Math.pow(DEEPER_MAX, Math.round(deeperByte(ratio) * 127) / 127.0);
        }

        /** The fog byte's value (0…1) for a depth ratio. */
        static double deeperByte(double ratio) {
            return Math.clamp(Math.log(Math.max(ratio, 1)) / Math.log(DEEPER_MAX), 0, 1);
        }

        /**
         * The vertex's light word ({@code UV2}): middle and width of its matter ahead in quarters of a block (at most
         * 8191.75 m: a budget clump at the far edge of distant terrain keeps its place; the width at least ¼) —
         * {@code fx.vsh} passes them on weighted by the opacity, so empty vertices do not pull a cell's matter to the eye.
         */
        int packed(int k) {
            return quarters(middle[k], 0) | quarters(width[k], 0.25) << 16;
        }

        /** A distance in quarters of a block for a vertex short, at least {@code least}, at most 8191.75 m. */
        static int quarters(double d, double least) {
            return (int) Math.round(Math.clamp(d, least, 8191.75) * 4);
        }

        /** A distance in sixteenths of a block for a vertex short, at least {@code least}, at most 2047.9 m. */
        static int sixteenths(double d, double least) {
            return (int) Math.round(Math.clamp(d, least, 2047.9) * 16);
        }

        /** Vertex opacity as the frame's byte carries it ({@code FxQuads.unorm}, in float). */
        static double byteAlpha(double a) {
            return (int) ((float) Math.clamp(a, 0, 1) * 255f + 0.5f) / 255.0;
        }

        /** The near part's share as the vertex's {@code Normal.z} byte carries it. */
        static double byteShare(double f) {
            return Math.round(Math.clamp(f, 0, 1) * 127) / 127.0;
        }

        /**
         * Optical depth of the whole ray as {@code fx.fsh} reads it from the vertex opacity: a byte, and at most
         * −ln(0.001) (an opaque veil).
         */
        static double shaderTau(double a) {
            return -Math.log(Math.max(1 - byteAlpha(a), 1e-3));
        }
        /**
         * Distance to half opacity: the material location used for sorting, independent of the nearby grid geometry.
         */
        final float[] depth = new float[N * N];

        /**
         * Where along the ray half the opacity of the substance of thickness tau, m, accumulates: the substance is
         * exactly along a segment with the average distance mean over the thickness and spread spread (SD, m; the
         * segment is ±√3·SD, no closer than the eye), opacity on the segment — 1 − e^(−tau·x): half of the final one —
         * at x = −ln(1 − (1 − e^(−tau))/2)/tau (for a thin one — the middle; for a dense one — nearer the start).
         */
        static double half(double tau, double mean, double spread) {
            double from = Math.max(0, mean - Math.sqrt(3) * spread), to = Math.max(from, mean + Math.sqrt(3) * spread);
            double x = tau > 1e-6 ? -Math.log(1 - 0.5 * -Math.expm1(-tau)) / tau : 0.5;
            return from + x * (to - from);
        }
        final org.joml.Vector3f forward = new org.joml.Vector3f(), left = new org.joml.Vector3f(), up = new org.joml.Vector3f();
        private final double[] moments = new double[2];
        private double[] eyes = new double[VEIL_MAX];
        /** Per ray: each Gaussian's depth, middle and variance along it, and its extinction at the eye (scratch of {@link #fill}). */
        private double[] rayT = new double[VEIL_MAX], rayMean = new double[VEIL_MAX], rayVar = new double[VEIL_MAX], rayEye = new double[VEIL_MAX];

        /**
         * A Gaussian's depth along a ray against its extinction at the eye times its reach along the ray (middle + √3
         * spread): at or below the first share the eye is outside it (its matter lies ahead), at or above the second
         * inside; linear between. A Gaussian centred at the eye gives 1.47; one whose edge (2.5 σ) touches the eye 0.07.
         */
        static final double INSIDE_FROM = 0.25, INSIDE_TO = 0.75;

        /**
         * Vertex k's two parts ({@link #near}): each Gaussian's depth goes to the part around the eye by how much of it
         * its own extinction at the eye explains ({@link #INSIDE_FROM}…{@link #INSIDE_TO}), the rest ahead — per
         * Gaussian, so independent of their order and continuous as the eye moves or turns. Each part lies evenly: around
         * the eye from 0 with its extinction at the eye as density, ahead over its matter's middle ± √3 spread. ⚠ Two
         * segments are the representation's limit, 6 numbers per vertex for any profile: a cloud centred at the eye
         * (σ 5 m, depth 2) leaves a wall at 6.25 m T 0.137 against the law's 0.206; a half-Gaussian part instead misses a
         * trail along the gaze by 45 % at 7 m, a linear density by 54 %. Exact would be every Gaussian per pixel.
         */
        private void split(int k, double n, int seen, double sum) {
            double inner = 0, eye = 0, ahead = 0, far = 0, far2 = 0;
            for (int c = 0; c < seen; c++) {
                double in = Math.clamp((rayEye[c] * (rayMean[c] + Math.sqrt(3 * rayVar[c])) / rayT[c] - INSIDE_FROM) / (INSIDE_TO - INSIDE_FROM), 0, 1);
                inner += in * rayT[c];
                eye += in * rayEye[c];
                double out = (1 - in) * rayT[c];
                ahead += out;
                far += out * rayMean[c];
                far2 += out * (rayVar[c] + rayMean[c] * rayMean[c]);
            }
            double f = byteShare(inner / sum), tau = shaderTau(alpha(k)) * byteDeeper(sum / shaderTau(alpha(k)));
            double mean = ahead > 0 ? far / ahead : 0, spread = ahead > 0 ? Math.sqrt(Math.max(0, far2 / ahead - mean * mean)) : 0;
            near[k] = (float) f;
            deeper[k] = (float) (sum / shaderTau(alpha(k)));
            nearWidth[k] = (float) (Math.max(VEIL_SCALE_MIN, eye > 0 ? f * tau / eye : VEIL_SCALE_MIN) / n);
            middle[k] = (float) (mean / n);
            width[k] = (float) (Math.max(VEIL_SCALE_MIN, spread) / n);
        }

        /** Tangent of vertex i along an axis (left on screen — by {@code left}, up — by {@code up}). */
        double at(int i) {
            return extent * (2.0 * i / (N - 1) - 1);
        }

        /** Vertex number (i — by {@code left}, j — by {@code up}). */
        static int index(int i, int j) {
            return j * N + i;
        }

        /** Opacity of vertex k. */
        float alpha(int k) {
            return (float) (1 - Math.exp(-tau[k]));
        }

        /** Copy (checks: the grid at the sink survives the next frame). */
        Veil copy() {
            Veil c = new Veil();
            c.extent = extent;
            System.arraycopy(tau, 0, c.tau, 0, tau.length);
            System.arraycopy(r, 0, c.r, 0, r.length);
            System.arraycopy(g, 0, c.g, 0, g.length);
            System.arraycopy(b, 0, c.b, 0, b.length);
            System.arraycopy(middle, 0, c.middle, 0, middle.length);
            System.arraycopy(width, 0, c.width, 0, width.length);
            System.arraycopy(near, 0, c.near, 0, near.length);
            System.arraycopy(nearWidth, 0, c.nearWidth, 0, nearWidth.length);
            System.arraycopy(deeper, 0, c.deeper, 0, deeper.length);
            System.arraycopy(depth, 0, c.depth, 0, depth.length);
            c.forward.set(forward);
            c.left.set(left);
            c.up.set(up);
            return c;
        }

        /** Whether there is anything to draw. */
        boolean any() {
            for (double t : tau) if (-Math.expm1(-t) >= 0.002) return true;
            return false;
        }

        /**
         * The mesh blends at its material depth (opacity-weighted over all nodes; transparent ones do not pull it
         * toward the eye), one key for every cell: with a key per cell, neighbouring cells sorted to opposite sides of
         * a club between their depths, and the lighter veil over the club on one side and under it on the other drew a
         * hard screen-aligned rectangle into the smoke (0.1 of the frame diagonal per cell; RECT, 27.10).
         */
        float depth() {
            double sum = 0, distance = 0;
            for (int k = 0; k < depth.length; k++) {
                double a = alpha(k);
                sum += a;
                distance += a * depth[k];
            }
            return sum > 0 ? (float) (distance / sum) : (float) VEIL_AT;
        }

        /**
         * Place of vertex (i, j) from the eye, axis {@code axis} (0 — x, 1 — y, 2 — z): at {@link #MESH_AT} blocks
         * along the view.
         */
        double place(int i, int j, int axis) {
            double u = at(i), v = at(j);
            return switch (axis) {
                case 0 -> MESH_AT * (forward.x + u * left.x + v * up.x);
                case 1 -> MESH_AT * (forward.y + u * left.y + v * up.y);
                default -> MESH_AT * (forward.z + u * left.z + v * up.z);
            };
        }

        /**
         * Transmittance of the veil at a screen point (u, v) in tangents — as the GPU draws it: opacity linear between
         * the vertices of the cell (checks).
         */
        double through(double u, double v) {
            double fu = Math.clamp((u + extent) / (2 * extent) * (N - 1), 0, N - 1 - 1e-9), fv = Math.clamp((v + extent) / (2 * extent) * (N - 1), 0, N - 1 - 1e-9);
            int i = (int) fu, j = (int) fv;
            double du = fu - i, dv = fv - j;
            double a = du >= dv
                    ? (1 - du) * alpha(index(i, j)) + (du - dv) * alpha(index(i + 1, j)) + dv * alpha(index(i + 1, j + 1))
                    : (1 - dv) * alpha(index(i, j)) + (dv - du) * alpha(index(i, j + 1)) + du * alpha(index(i + 1, j + 1));
            return 1 - a;
        }

        /** Keeps a copy of the frame's veil Gaussians for the shot log ({@link #lastVeilGaussians()}). */
        private static void describe(double[] gs, int count) {
            lastVeilGaussians = java.util.Arrays.copyOf(gs, count * VEIL_FIELDS);
        }

        /**
         * Share of vertex k's opacity in front of a world point at view-axis distance x, as {@code fx.fsh}
         * {@code veilBefore} draws it from the vertex words ({@link #packed}, {@link #byteAlpha}, {@link #byteShare});
         * nearer than the mesh ({@link #MESH_AT}) or the hand ({@link #HAND}) nothing.
         */
        double before(int k, double x) {
            double a = byteAlpha(alpha(k));
            int p = packed(k);
            double m = (p & 0xFFFF) / 4.0, w = (p >>> 16) / 4.0, f = byteShare(near[k]), w0 = sixteenths(nearWidth[k], 1 / 16.0) / 16.0;
            if (!(a > 0) || x < Math.max(MESH_AT, HAND)) return 0;
            double from = Math.max(0, m - Math.sqrt(3) * w), to = m + Math.sqrt(3) * w;
            double ahead = Math.clamp((x - from) / Math.max(to - from, 0.25), 0, 1);
            double depth = shaderTau(a) * byteDeeper(deeper[k]) * (f * Math.clamp(x / w0, 0, 1) + (1 - f) * ahead);
            return Math.min(1, -Math.expm1(-depth) / a);
        }

        /** Grid of frame view over the veil's Gaussians (count of them, {@link #VEIL_FIELDS} numbers each in g). */
        void fill(FarView view, double[] gs, int count) {
            forward.set(view.forward());
            left.set(view.left());
            up.set(view.up());
            // the whole frame at any aspect ratio (and for a portrait window): a circle to the screen's corner, with a
            // margin for an output frame of a different size than the window (Flashback)
            extent = Math.min(Math.tan(Math.min(view.edge(), 1.45)) * 1.2, 8);
            java.util.Arrays.fill(tau, 0);
            java.util.Arrays.fill(r, 0);
            java.util.Arrays.fill(g, 0);
            java.util.Arrays.fill(b, 0);
            java.util.Arrays.fill(middle, 0);
            java.util.Arrays.fill(width, 0);
            java.util.Arrays.fill(near, 0);
            java.util.Arrays.fill(nearWidth, 0);
            java.util.Arrays.fill(deeper, 1);
            java.util.Arrays.fill(depth, 0);
            describe(gs, count);
            // the matter's extinction at the eye, by the share the veil takes: the same for every ray
            if (eyes.length < count) {
                eyes = new double[count];
                rayT = new double[count];
                rayMean = new double[count];
                rayVar = new double[count];
                rayEye = new double[count];
            }
            for (int c = 0; c < count; c++) {
                int o = c * VEIL_FIELDS;
                eyes[c] = eyeSigma(gs[o], gs[o + 1], gs[o + 2], gs[o + 3], gs[o + 4], gs[o + 5]) * gs[o + 9];
            }
            for (int j = 0; j < N; j++) {
                for (int i = 0; i < N; i++) {
                    double u = at(i), v = at(j);
                    double rx = forward.x + u * left.x + v * up.x, ry = forward.y + u * left.y + v * up.y, rz = forward.z + u * left.z + v * up.z;
                    double n = Math.sqrt(rx * rx + ry * ry + rz * rz);
                    rx /= n;
                    ry /= n;
                    rz /= n;
                    int k = index(i, j);
                    double sr = 0, sg = 0, sb = 0, sum = 0, all = 0, all2 = 0;
                    int seen = 0;
                    for (int c = 0; c < count; c++) {
                        int o = c * VEIL_FIELDS;
                        double along = sightDepth(gs[o], gs[o + 1], gs[o + 2], gs[o + 3], gs[o + 4], gs[o + 5], rx, ry, rz);
                        // the Gaussian's share — of its substance's opacity along the ray, as for melted puffs
                        double a = -Math.expm1(-along) * gs[o + 9];
                        if (!(a > 1e-6)) continue;
                        double t = -Math.log1p(-Math.min(a, 0.999));
                        sum += t;
                        sr += t * gs[o + 6];
                        sg += t * gs[o + 7];
                        sb += t * gs[o + 8];
                        sightMoments(gs[o], gs[o + 1], gs[o + 2], gs[o + 3], gs[o + 4], rx, ry, rz, moments);
                        all += t * moments[0];
                        all2 += t * (moments[1] + moments[0] * moments[0]);
                        rayEye[seen] = eyes[c];
                        rayT[seen] = t;
                        rayMean[seen] = moments[0];
                        rayVar[seen] = moments[1];
                        seen++;
                    }
                    tau[k] = sum;
                    if (sum > 0) {
                        r[k] = (float) (sr / sum);
                        g[k] = (float) (sg / sum);
                        b[k] = (float) (sb / sum);
                        split(k, n, seen, sum);
                        // the sort key: where half the opacity of the whole matter accumulates ({@link #half})
                        double whole = all / sum;
                        depth[k] = (float) Math.max(VEIL_AT, half(sum, whole, Math.sqrt(Math.max(0, all2 / sum - whole * whole))));
                    }
                }
            }
        }
    }

    /**
     * Thickness along the view ray from the eye (direction f, unit) through a Gaussian with axes (σh, σh, σv), center —
     * (px, py, pz) from the eye, attenuation of the whole mass ext (m²): in the space where the Gaussian is a sphere of
     * unit σ, the ray steps by |f'| = √((fx² + fz²)/σh² + fy²/σv²), and the thickness is
     * ext/((2π)^{3/2}σh²σv)·√(π/2)/|f'|·e^(−b'²/2)·(1 + erf(a'/√2)), a' — the path to the point of the ray nearest the
     * middle, b' — its distance from the middle (both in σ). For a sphere — the former veil formula.
     */
    static double sightDepth(double px, double py, double pz, double sh, double sv, double ext, double fx, double fy, double fz) {
        // the veil calls this for each grid vertex and for the Gaussian at the eye: constants — once each
        double ux = fx / sh, uy = fy / sv, uz = fz / sh, len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        if (!(len > 0)) return 0;
        ux /= len;
        uy /= len;
        uz /= len;
        // middle from the eye in σ: the ray from the eye — t·u, the point nearest the middle — t = a'
        double cx = px / sh, cy = py / sv, cz = pz / sh;
        double a = cx * ux + cy * uy + cz * uz, b2 = Math.max(0, cx * cx + cy * cy + cz * cz - a * a);
        // a ray farther than 10σ from the middle — e^(−50): for the densest puff the thickness is billionths, erf is
        // not needed
        if (b2 > 100) return 0;
        return ext * SIGHT / (sh * sh * sv * len) * Math.exp(-0.5 * b2) * (1 + SmokeOptics.erf(a * SQRT_HALF));
    }

    /**
     * Extinction at the eye (1/m) of a Gaussian with centre (px, py, pz) from the eye, σh, σv and attenuation of the whole
     * mass ext (m²): ext/((2π)^{3/2}σh²σv)·e^(−r'²/2), r' the eye's distance from the centre in σ.
     */
    static double eyeSigma(double px, double py, double pz, double sh, double sv, double ext) {
        double r2 = (px * px + pz * pz) / (sh * sh) + py * py / (sv * sv);
        return r2 > 100 ? 0 : ext / (Math.pow(2 * Math.PI, 1.5) * sh * sh * sv) * Math.exp(-0.5 * r2);
    }

    /**
     * Where along the ray f from the eye the substance of a Gaussian is (as for {@link #sightDepth}), m: along the ray
     * it is a Gaussian with its middle at the point of the ray nearest the Gaussian's middle a' (in the ray's σ) and
     * unit σ, from the eye — truncated: the mean — a' + λ, the variance — 1 − λ(λ + a'), λ = φ(a')/Φ(a') (in meters —
     * divided by |f'| and |f'|²). Into out — the mean and the variance.
     */
    static void sightMoments(double px, double py, double pz, double sh, double sv, double fx, double fy, double fz, double[] out) {
        double ux = fx / sh, uy = fy / sv, uz = fz / sh, len = Math.sqrt(ux * ux + uy * uy + uz * uz);
        out[0] = out[1] = 0;
        if (!(len > 0)) return;
        double a = (px / sh * ux + py / sv * uy + pz / sh * uz) / len;
        double below = 0.5 * (1 + SmokeOptics.erf(a * SQRT_HALF));
        // far behind the eye: λ → −a − 1/a, the substance is right at the eye
        double lambda = below > 1e-12 ? Math.exp(-0.5 * a * a) / Math.sqrt(2 * Math.PI) / below : -a - 1 / a;
        out[0] = Math.max(0, a + lambda) / len;
        out[1] = Math.max(0, 1 - lambda * (lambda + a)) / (len * len);
    }

    /** Constant of thickness along the ray: √(π/2)/(2π)^{3/2}; √½. */
    private static final double SIGHT = Math.sqrt(Math.PI / 2) / Math.pow(2 * Math.PI, 1.5), SQRT_HALF = Math.sqrt(0.5);

    /** Key → number, by open addressing (merge cells, no objects per frame). Numbers are not less than zero. */
    private static final class Cells {
        private long[] keys = new long[1024];
        private int[] values = new int[1024];
        private int size;

        Cells() {
            java.util.Arrays.fill(values, -1);
        }

        void clear() {
            if (size == 0) return;
            java.util.Arrays.fill(values, -1);
            size = 0;
        }

        /** Number of the key; −1 — none. */
        int get(long key) {
            int mask = keys.length - 1;
            for (int i = (int) mix(key) & mask; ; i = i + 1 & mask) {
                if (values[i] < 0) return -1;
                if (keys[i] == key) return values[i];
            }
        }

        void put(long key, int value) {
            if (2 * (size + 1) > keys.length) grow();
            int mask = keys.length - 1;
            for (int i = (int) mix(key) & mask; ; i = i + 1 & mask) {
                if (values[i] < 0) {
                    keys[i] = key;
                    values[i] = value;
                    size++;
                    return;
                }
                if (keys[i] == key) {
                    values[i] = value;
                    return;
                }
            }
        }

        private void grow() {
            long[] k = keys;
            int[] v = values;
            keys = new long[2 * k.length];
            values = new int[2 * k.length];
            java.util.Arrays.fill(values, -1);
            size = 0;
            for (int i = 0; i < k.length; i++) if (v[i] >= 0) put(k[i], v[i]);
        }
    }

    /** Bit mixing (splitmix64): its own random value for each puff without objects per frame. */
    private static long mix(long z) {
        z = (z ^ z >>> 30) * 0xBF58476D1CE4E5B9L;
        z = (z ^ z >>> 27) * 0x94D049BB133111EBL;
        return z ^ z >>> 31;
    }

    /** Fraction 0..1 from the low bits. */
    private static double unit(long h) {
        return (h & 0xFFFFFF) / (double) 0x1000000;
    }

    private static double sq(double v) {
        return v * v;
    }

    private static double smoothstep(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private Draw fill = new Draw();
        private Draw job = new Draw();
        private Draw VEIL = new Draw();
        private Recording planned = new Recording();
        private Recording shown = new Recording();
        private Planner planner;
        private boolean running;
        private FarView lastView;
        private Out lastOut;
        private double lastFill;
        private double lastFloor;
        private double lastRaw;
        private int lastVeils;
        private double[] lastVeilGaussians = new double[0];
        private int lastItems;
        private int lastRibbons;
        private long lastPlanNanos;

        public void swap() {
            Draw oldfill = SmokeRibbons.fill;
            SmokeRibbons.fill = fill;
            fill = oldfill;
            Draw oldjob = SmokeRibbons.job;
            SmokeRibbons.job = job;
            job = oldjob;
            Draw oldVEIL = SmokeRibbons.VEIL;
            SmokeRibbons.VEIL = VEIL;
            VEIL = oldVEIL;
            Recording oldplanned = SmokeRibbons.planned;
            SmokeRibbons.planned = planned;
            planned = oldplanned;
            Recording oldshown = SmokeRibbons.shown;
            SmokeRibbons.shown = shown;
            shown = oldshown;
            Planner oldplanner = SmokeRibbons.planner;
            SmokeRibbons.planner = planner;
            planner = oldplanner;
            boolean oldrunning = SmokeRibbons.running;
            SmokeRibbons.running = running;
            running = oldrunning;
            FarView oldlastView = SmokeRibbons.lastView;
            SmokeRibbons.lastView = lastView;
            lastView = oldlastView;
            Out oldlastOut = SmokeRibbons.lastOut;
            SmokeRibbons.lastOut = lastOut;
            lastOut = oldlastOut;
            double oldlastFill = SmokeRibbons.lastFill;
            SmokeRibbons.lastFill = lastFill;
            lastFill = oldlastFill;
            double oldlastFloor = SmokeRibbons.lastFloor;
            SmokeRibbons.lastFloor = lastFloor;
            lastFloor = oldlastFloor;
            double oldlastRaw = SmokeRibbons.lastRaw;
            SmokeRibbons.lastRaw = lastRaw;
            lastRaw = oldlastRaw;
            int oldlastVeils = SmokeRibbons.lastVeils;
            SmokeRibbons.lastVeils = lastVeils;
            lastVeils = oldlastVeils;
            double[] oldlastVeilGaussians = SmokeRibbons.lastVeilGaussians;
            SmokeRibbons.lastVeilGaussians = lastVeilGaussians;
            lastVeilGaussians = oldlastVeilGaussians;
            int oldlastItems = SmokeRibbons.lastItems;
            SmokeRibbons.lastItems = lastItems;
            lastItems = oldlastItems;
            int oldlastRibbons = SmokeRibbons.lastRibbons;
            SmokeRibbons.lastRibbons = lastRibbons;
            lastRibbons = oldlastRibbons;
            long oldlastPlanNanos = SmokeRibbons.lastPlanNanos;
            SmokeRibbons.lastPlanNanos = lastPlanNanos;
            lastPlanNanos = oldlastPlanNanos;
        }
    }
}
