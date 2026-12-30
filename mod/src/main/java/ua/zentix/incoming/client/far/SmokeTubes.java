package ua.zentix.incoming.client.far;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.plume.TrailModel;
import ua.zentix.incoming.client.fx.smoke.SmokeClock;
import ua.zentix.incoming.client.fx.smoke.SmokeOptics;
import ua.zentix.incoming.client.fx.smoke.ThinSmoke;
import ua.zentix.scene.light.Sight;

/**
 * Thin smoke as volume: a trail's pieces to the layer ({@code FxQuads.tube}, {@code tube.glsl}), each a line of smoke spread by a Gaussian to all
 * sides. A piece needs nothing of its neighbours: the depths of pieces that share a node add up to the trail's wherever the eye is, so a
 * piece is only cut where a square could not hold it on the screen ({@link #piece}).
 */
public final class SmokeTubes {
    private SmokeTubes() {}

    /** Where the pieces go: the layer's quads; checks have their own. */
    public interface Out {
        /** The line a–b within the figure of four corners q, x y z from the eye, sorted at distance {@code key}; {@code seed}: of its trail, 0…255. */
        void tube(float key, int seed, Node a, Node b, double[] q);

        /** How far the frame's i-th tube has clumps and shades of its own, and how much of its smoke is left, 0…1; 1 unless told. */
        void tubeDetail(int i, float share, float left);
    }

    /** An end of a piece. */
    public static final class Node {
        /** Place from the eye, m; where its matter was born in the world, m (its place in the clumps' noise). */
        public double x, y, z, bornX, bornY, bornZ;
        /** Width of the spread, m; extinction per metre of the line, m; how far it is torn, 0…1; age, s. */
        public double sigma, extinction, torn, age;
        /** What its smoke gives back of the light it meets, linear. */
        public float r, g, b;
        /** World light there, packed. */
        public int light;

        Node copy(Node o) {
            x = o.x; y = o.y; z = o.z; bornX = o.bornX; bornY = o.bornY; bornZ = o.bornZ;
            sigma = o.sigma; extinction = o.extinction; torn = o.torn; age = o.age;
            r = o.r; g = o.g; b = o.b; light = o.light;
            return this;
        }

        Node between(Node p, Node q, double t) {
            double s = 1 - t;
            copy(t < .5 ? p : q);
            x = s * p.x + t * q.x; y = s * p.y + t * q.y; z = s * p.z + t * q.z;
            bornX = s * p.bornX + t * q.bornX; bornY = s * p.bornY + t * q.bornY; bornZ = s * p.bornZ + t * q.bornZ;
            sigma = s * p.sigma + t * q.sigma; extinction = s * p.extinction + t * q.extinction; torn = s * p.torn + t * q.torn; age = s * p.age + t * q.age;
            r = (float) (s * p.r + t * q.r); g = (float) (s * p.g + t * q.g); b = (float) (s * p.b + t * q.b);
            return this;
        }
    }

    /** Depth under which a tube's rim is left out: under a step of an 8-bit frame. */
    static final double RIM = .004;
    /** A piece no longer than this many times its distance from the eye lies on the screen as one square. */
    private static final double SPAN = 3;
    /** Most cuts in half of one piece. */
    private static final int CUTS = 6;
    private static final Node[] CUT = new Node[CUTS + 1];
    static {
        for (int i = 0; i < CUT.length; i++) CUT[i] = new Node();
    }

    /** The frame's pieces, and the screens their squares cover. */
    static int pieces;
    static double fill;
    /**
     * Screens of tubes drawn with clumps and shades of their own (est.; a screen in the half-resolution target costs a quarter). Beyond it the pieces seen least
     * are drawn plain ({@link #finish}): all their smoke at a fraction of the price. It takes the eye among dozens of trails, whose layers even each other out.
     */
    static final double FINE = 12;
    /**
     * The frame's limit, for any number of trails: past this many screens the pieces seen least fade, and past {@link #MOST} none is drawn (not physical). Behind so many
     * layers little of them was seen.
     */
    static final double FULL = 16, MOST = 24;
    /** From this share of {@link #FINE} on the clumps go, so none leaves at once. */
    private static final double FADE = .8;
    /** Each piece's screens and depth. */
    private static float[] fills = new float[256];
    private static double[] depths = new double[256];
    private static long[] order = new long[256];

    static void begin() {
        pieces = 0;
        fill = 0;
    }

    /** After the frame's last piece: which are drawn plain ({@link #FINE}), and which not at all ({@link #MOST}). */
    static void finish(Out out) {
        if (fill <= FADE * FINE) return;
        for (int k = 0; k < pieces; k++) order[k] = (long) Float.floatToIntBits(2 - (float) -Math.expm1(-depths[k])) << 32 | k;
        java.util.Arrays.sort(order, 0, pieces);
        double sum = 0;
        for (int n = 0; n < pieces; n++) {
            int k = (int) order[n];
            sum += fills[k];
            double x = Math.clamp((sum - FADE * FINE) / ((1 - FADE) * FINE), 0, 1);
            double gone = Math.clamp((sum - FULL) / (MOST - FULL), 0, 1);
            if (x > 0) out.tubeDetail(k, (float) (1 - x * x * (3 - 2 * x)), (float) (1 - gone * gone * (3 - 2 * gone)));
        }
    }

    /**
     * A node of smoke of width sigma and extinction e per metre as the frame draws it: no narrower than a spot of {@link Sight#MIN_PIXELS}, its depth less by as
     * much, as every body under a pixel; it goes out over the last doubling of its depth over the least an eye tells ({@link TrailModel#THRESHOLD}); torn by its depth.
     * {@code alone}: the share of a long trail's depth it has across, being short.
     */
    static void look(FarView view, Node n, double sigma, double e, double alone) {
        double d = Math.sqrt(n.x * n.x + n.y * n.y + n.z * n.z), tau = sigma > 0 ? e / (ROOT * sigma) * alone : 0;
        double drawn = Math.max(sigma, Sight.MIN_PIXELS * view.pixel() * d / (2 * HALF_DEPTH));
        double x = Math.clamp((tau - TrailModel.THRESHOLD) / TrailModel.THRESHOLD, 0, 1);
        n.sigma = drawn;
        n.extinction = e * x * x * (3 - 2 * x);
        n.torn = TrailModel.torn(tau);
    }

    private static final double ROOT = Math.sqrt(2 * Math.PI);

    /** The frame's thin smoke ({@link ThinSmoke}) as tubes. */
    static void collect(FarView view, Out out) {
        double seconds = SmokeClock.seconds(view.partial());
        THIN.view = view;
        THIN.out = out;
        ThinSmoke.each(s -> {
            THIN.seed = noiseSeed(s.seed());
            return s.lines(seconds, THIN);
        });
        THIN.view = null;
        THIN.out = null;
    }

    private static final Thin THIN = new Thin();

    /**
     * Trails of a strike's burning pieces, {@code puffs} long together, of the {@code n}-th age, heat and way to the eye, laid into {@code out}
     * ({@code StrikeRehearsal}).
     */
    static void warm(FarView view, int puffs, int n, Out out) {
        double far = 8 + 23 * (n % 6), hot = 2e4 * (1 << n % 7), old = 0.1 * Math.pow(1.35, n % 14);
        Vec3 at = view.camera().add(view.forward().x() * far, view.forward().y() * far, view.forward().z() * far);
        ua.zentix.incoming.client.fx.smoke.Puffs p = new ua.zentix.incoming.client.fx.smoke.Puffs(ua.zentix.base.api.SiteAir.STANDARD, 0.5f, 0.5f, 0.5f, 1);
        for (int i = 0; i < puffs; i++) p.add(i % 3, at.x + i % 3 * 5, at.y + 0.3 * i, at.z + 0.7 * i, 0.05 * i, hot, 600 + 100 * (n % 5), 0.2, 1e-3, n % 3 * 1e-3, 3000, Double.NaN);
        begin();
        THIN.view = view;
        THIN.out = out;
        THIN.seed = n & 255;
        p.lines(0.05 * puffs + old, THIN);
        p.end();
        finish(out);
        THIN.view = null;
        THIN.out = null;
    }

    /** Lines in the world to tubes from the eye. */
    static final class Thin implements ThinSmoke.Lines {
        private final ThinSmoke.End a = new ThinSmoke.End(), b = new ThinSmoke.End();
        private final Node na = new Node(), nb = new Node();
        FarView view;
        Out out;
        int seed;

        @Override
        public ThinSmoke.End end(boolean first) { return first ? a : b; }

        @Override
        public void line() {
            // a ball or a scrap shorter than it is wide holds less across than a trail of the same matter per metre
            double l = Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y) + (b.z - a.z) * (b.z - a.z)), w = ROOT * .5 * (a.sigma + b.sigma);
            double alone = l < .5 * w ? l / Math.sqrt(l * l + w * w) : 1;
            node(na, a, alone);
            node(nb, b, alone);
            piece(view, out, na, nb, seed);
        }

        private void node(Node n, ThinSmoke.End e, double alone) {
            Vec3 eye = view.camera();
            n.x = e.x - eye.x; n.y = e.y - eye.y; n.z = e.z - eye.z;
            n.bornX = e.bornX; n.bornY = e.bornY; n.bornZ = e.bornZ;
            n.age = e.age;
            n.r = e.r; n.g = e.g; n.b = e.b;
            n.light = LightTexture.FULL_SKY;
            look(view, n, e.sigma, e.extinction, alone);
        }
    }

    /** The piece a–b of trail {@code seed} (0…255) to the frame. */
    static void piece(FarView view, Out out, Node a, Node b, int seed) {
        cut(view, out, a, b, seed, 0);
    }

    private static void cut(FarView view, Out out, Node a, Node b, int seed, int depth) {
        if (!(a.extinction + b.extinction > 0) || !(a.sigma > 0) || !(b.sigma > 0)) return;
        double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double sigma = Math.min(a.sigma, b.sigma), e = Math.max(a.extinction, b.extinction);
        // its depth across the middle as it is seen: the more it lies along the ray, the more of its matter the ray meets
        double la = Math.sqrt(a.x * a.x + a.y * a.y + a.z * a.z), lb = Math.sqrt(b.x * b.x + b.y * b.y + b.z * b.z);
        double cx = a.y * b.z - a.z * b.y, cy = a.z * b.x - a.x * b.z, cz = a.x * b.y - a.y * b.x, seen = Math.sqrt(cx * cx + cy * cy + cz * cz) / Math.max(Math.max(la, lb), 1e-6);
        double tau = e * len / (ROOT * sigma * Math.sqrt(seen * seen + 2 * Math.PI * sigma * sigma)), k = edge(tau);
        if (k <= 0) return;
        double ra = k * a.sigma, rb = k * b.sigma, r = Math.max(ra, rb);
        double mx = .5 * (a.x + b.x), my = .5 * (a.y + b.y), mz = .5 * (a.z + b.z), d = Math.sqrt(mx * mx + my * my + mz * mz), round = .5 * len + r;
        if (d > 1.001 * round && FarFlightView.beside(view, mx, my, mz, d, round)) return;
        double near = FarSprites.distance(a.x, a.y, a.z, dx, dy, dz);
        // a long piece beside the eye: in halves, which hold what it holds. One with the eye in it takes the whole screen in any case, so it stays one
        if (depth < CUTS && near > r && len > SPAN * near) {
            Node m = CUT[depth].between(a, b, .5);
            cut(view, out, a, m, seed, depth + 1);
            m = CUT[depth].between(a, b, .5);
            cut(view, out, m, b, seed, depth + 1);
            return;
        }
        double[] q = CORNERS;
        double area = square(view, a, b, ra, rb, near, q);
        if (!(area > 0)) return;
        if (pieces == fills.length) {
            fills = java.util.Arrays.copyOf(fills, 2 * pieces);
            depths = java.util.Arrays.copyOf(depths, 2 * pieces);
            order = new long[2 * pieces];
        }
        fills[pieces] = (float) area;
        depths[pieces++] = tau;
        fill += area;
        // sorted by its middle, a short one by its far end: a flame at the end of its smoke stands before it
        out.tube((float) (.5 * (la + lb) + Math.min(.5 * Math.abs(la - lb), 2 * sigma)), seed, a, b, q);
    }

    /** Half-width in sigmas at which a tube of centre depth tau ends for the eye. */
    static double edge(double tau) {
        return tau > RIM ? Math.sqrt(2 * Math.log(tau / RIM)) : 0;
    }

    /** {@link #square}'s corners, x y z from the eye. */
    private static final double[] CORNERS = new double[12];
    /** A square that reaches past this tangent from its middle ray is the whole screen instead. */
    private static final double WIDEST = 3;

    /**
     * A flat figure of four corners before the piece that covers it on the screen: the piece's two ends are balls of radii ra and rb, and the figure is
     * bounded by the two lines that touch both and by a line past either. Its corners stand as far from the eye as the near side of the smoke, no farther
     * than the far plane, so that the frame's depth cuts no smoke that is before the world. With the eye in the smoke or right at it: {@link #inside}. Returns the share of the screen it takes; 0: it is not on it.
     */
    static double square(FarView view, Node a, Node b, double ra, double rb, double near, double[] q) {
        double da = Math.sqrt(a.x * a.x + a.y * a.y + a.z * a.z), db = Math.sqrt(b.x * b.x + b.y * b.y + b.z * b.z), r = Math.max(ra, rb);
        if (near > 1.02 * r && da > ra && db > rb) {
            double wx = a.x / da + b.x / db, wy = a.y / da + b.y / db, wz = a.z / da + b.z / db, w = Math.sqrt(wx * wx + wy * wy + wz * wz);
            wx /= w; wy /= w; wz /= w;
            double ux = b.x / db - a.x / da, uy = b.y / db - a.y / da, uz = b.z / db - a.z / da, u = Math.sqrt(ux * ux + uy * uy + uz * uz);
            // tangents: of the ends from the middle ray, the same for both, and of the balls' radii from their ends
            double t = u / w, aa = ra / Math.sqrt(da * da - ra * ra), ab = rb / Math.sqrt(db * db - rb * rb);
            // of both together, over what they are apart
            double ta = 1 - t * aa, tb = 1 - t * ab;
            if (w > .2 && t + aa < WIDEST * ta && t + ab < WIDEST * tb) {
                // on the plane square to the middle ray, at distance 1: the ends stand on one line through the middle, on either side
                double pa = -t, pb = t, oa = (t + aa) / ta + pa, ob = (t + ab) / tb - pb, l = pb - pa;
                if (u > 1e-7) {
                    ux /= u; uy /= u; uz /= u;
                } else {
                    // end-on: any way across
                    boolean up = Math.abs(wy) < .9;
                    ux = up ? -wy * wx : 1 - wx * wx; uy = up ? 1 - wy * wy : -wx * wy; uz = up ? -wy * wz : -wx * wz;
                    u = Math.sqrt(ux * ux + uy * uy + uz * uz);
                    ux /= u; uy /= u; uz /= u;
                }
                double vx = wy * uz - wz * uy, vy = wz * ux - wx * uz, vz = wx * uy - wy * ux;
                double from = Math.min(pa - oa, pb - ob), to = Math.max(pb + ob, pa + oa), ha, hb, sin = l > 0 ? (oa - ob) / l : 2;
                if (Math.abs(sin) < .95) {
                    double cos = Math.sqrt(1 - sin * sin);
                    ha = (oa - (from - pa) * sin) / cos;
                    hb = (oa - (to - pa) * sin) / cos;
                } else ha = hb = Math.max(oa, ob);
                // no part of a wide figure, which is nearer in its middle than at its corners, may come before the near plane
                double wide = Math.max(Math.max(-from, to), Math.max(ha, hb)), at = Math.clamp(near - r, NEAREST * Math.sqrt(1 + 2 * wide * wide), Math.max(view.far(), 2));
                near(q, 0, at, wx, wy, wz, ux, uy, uz, vx, vy, vz, from, -ha);
                near(q, 1, at, wx, wy, wz, ux, uy, uz, vx, vy, vz, from, ha);
                near(q, 2, at, wx, wy, wz, ux, uy, uz, vx, vy, vz, to, hb);
                near(q, 3, at, wx, wy, wz, ux, uy, uz, vx, vy, vz, to, -hb);
                return polygonFill(view, q);
            }
        }
        return inside(view, a, b, q);
    }

    /** Places across and up the screen at which {@link #inside} asks for the depth. */
    private static final int ACROSS = 12, UP = 8;

    /** The part of the screen in which the eye in the smoke of a piece, or right at it, sees any of it: by the depth along rays a grid of the screen apart. 0: none. */
    private static double inside(FarView view, Node a, Node b, double[] q) {
        Vector3f f = view.forward(), l = view.left(), u = view.up();
        // the frame at any shape, a little wider than it is
        double t = Math.tan(Math.min(view.edge(), 1.45)) * 1.1;
        int x0 = ACROSS, x1 = -1, y0 = UP, y1 = -1;
        for (int j = 0; j <= UP; j++) for (int i = 0; i <= ACROSS; i++) {
            double s = t * (2.0 * i / ACROSS - 1), v = t * (2.0 * j / UP - 1), x = f.x + l.x * s + u.x * v, y = f.y + l.y * s + u.y * v, z = f.z + l.z * s + u.z * v, n = 1 / Math.sqrt(x * x + y * y + z * z);
            if (depth(a, b, x * n, y * n, z * n) < .5 * RIM) continue;
            x0 = Math.min(x0, i); x1 = Math.max(x1, i); y0 = Math.min(y0, j); y1 = Math.max(y1, j);
        }
        if (x1 < 0) return 0;
        double left = t * (2.0 * Math.max(x0 - 1, 0) / ACROSS - 1), right = t * (2.0 * Math.min(x1 + 1, ACROSS) / ACROSS - 1), low = t * (2.0 * Math.max(y0 - 1, 0) / UP - 1), high = t * (2.0 * Math.min(y1 + 1, UP) / UP - 1);
        corner(q, 0, NEAREST, f.x, f.y, f.z, l.x, l.y, l.z, u.x, u.y, u.z, left, low);
        corner(q, 1, NEAREST, f.x, f.y, f.z, l.x, l.y, l.z, u.x, u.y, u.z, left, high);
        corner(q, 2, NEAREST, f.x, f.y, f.z, l.x, l.y, l.z, u.x, u.y, u.z, right, high);
        corner(q, 3, NEAREST, f.x, f.y, f.z, l.x, l.y, l.z, u.x, u.y, u.z, right, low);
        return polygonFill(view, q);
    }

    /** Depth of the piece along a unit ray from the eye, about as {@code tube.glsl} {@code tubeRay} has it. */
    static double depth(Node a, Node b, double x, double y, double z) {
        double za = a.x * x + a.y * y + a.z * z, zb = b.x * x + b.y * y + b.z * z;
        double px = a.x - x * za, py = a.y - y * za, pz = a.z - z * za, ux = b.x - x * zb - px, uy = b.y - y * zb - py, uz = b.z - z * zb - pz;
        double seen2 = ux * ux + uy * uy + uz * uz, seen = Math.sqrt(seen2), near = Math.clamp(-(px * ux + py * uy + pz * uz) / Math.max(seen2, 1e-12), 0, 1);
        double sigma = a.sigma + near * (b.sigma - a.sigma), along = seen > 1e-6 ? (px * ux + py * uy + pz * uz) / seen : 0, span = Math.max(seen / sigma, .02), mid = (along + .5 * seen) / sigma;
        double h2 = Math.max(px * px + py * py + pz * pz - along * along, 0) / (sigma * sigma);
        if (h2 > 40) return 0;
        double length = Math.sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y) + (b.z - a.z) * (b.z - a.z));
        double x0 = mid - .5 * span, x1 = mid + .5 * span, share = normal(x1) - normal(x0);
        // of what the ray meets the part before the eye: at the nearest place of the line and at its far end the least and the most
        double at = za + near * (zb - za), most = Math.max(Math.max(za, zb), at);
        return Math.max(a.extinction, b.extinction) * length / (ROOT * sigma * sigma * span) * Math.exp(-.5 * h2) * share * normal((seen > sigma ? at + (most - at) * Math.min(sigma / seen, 1) : most) / sigma);
    }

    private static double normal(double x) {
        return .5 * (1 + SmokeOptics.erf(x * Math.sqrt(.5)));
    }

    /** The nearest a square stands, m: past the near plane at the corners of a wide view too, behind the hand. */
    private static final double NEAREST = .2;

    /** {@link #corner} at the distance {@code at} from the eye itself: on a flat figure the corners of a wide one lay behind the smoke. */
    private static void near(double[] q, int i, double at, double wx, double wy, double wz, double ux, double uy, double uz, double vx, double vy, double vz, double s, double t) {
        corner(q, i, at / Math.sqrt(1 + s * s + t * t), wx, wy, wz, ux, uy, uz, vx, vy, vz, s, t);
    }

    private static void corner(double[] q, int i, double at, double wx, double wy, double wz, double ux, double uy, double uz, double vx, double vy, double vz, double s, double t) {
        q[3 * i] = at * (wx + ux * s + vx * t);
        q[3 * i + 1] = at * (wy + uy * s + vy * t);
        q[3 * i + 2] = at * (wz + uz * s + vz * t);
    }

    /**
     * Share of the screen under the flat figure of four corners q (x y z from the eye, convex, in order): clipped by the near plane and by a 16:9 frame with the
     * half-diagonal {@link FarView#edge}.
     */
    static double polygonFill(FarView view, double[] q) {
        Vector3f f = view.forward(), l = view.left(), u = view.up();
        if (view.edge() != edgeOf) {
            edgeOf = view.edge();
            tanEdge = Math.tan(Math.min(edgeOf, 1.5));
        }
        double diag = tanEdge, w = diag * 16 / DIAGONAL, h = diag * 9 / DIAGONAL;
        double[] a = CLIP_A, b = CLIP_B;
        // across, up and depth from the eye; cut by the near plane, then on the plane at distance 1
        int m = 0;
        boolean inside = true;
        for (int i = 0; i < 4; i++) {
            int p = 3 * i, n = 3 * ((i + 1) & 3);
            double ua = q[p] * l.x + q[p + 1] * l.y + q[p + 2] * l.z, va = q[p] * u.x + q[p + 1] * u.y + q[p + 2] * u.z, za = q[p] * f.x + q[p + 1] * f.y + q[p + 2] * f.z;
            double ub = q[n] * l.x + q[n + 1] * l.y + q[n + 2] * l.z, vb = q[n] * u.x + q[n + 1] * u.y + q[n + 2] * u.z, zb = q[n] * f.x + q[n + 1] * f.y + q[n + 2] * f.z;
            if (za >= NEAR_CLIP) {
                a[2 * m] = ua / za;
                a[2 * m + 1] = va / za;
                inside &= Math.abs(a[2 * m]) <= w && Math.abs(a[2 * m + 1]) <= h;
                m++;
            }
            if (za >= NEAR_CLIP != zb >= NEAR_CLIP) {
                double t = (NEAR_CLIP - za) / (zb - za);
                a[2 * m] = (ua + (ub - ua) * t) / NEAR_CLIP;
                a[2 * m + 1] = (va + (vb - va) * t) / NEAR_CLIP;
                inside = false;
                m++;
            }
        }
        for (int edge = 0; edge < 4 && m > 0 && !inside; edge++) {
            int k = 0;
            for (int i = 0; i < m; i++) {
                int j = (i + 1) % m;
                double pa = within(edge, a[2 * i], a[2 * i + 1], w, h), pb = within(edge, a[2 * j], a[2 * j + 1], w, h);
                if (pa >= 0) {
                    b[2 * k] = a[2 * i];
                    b[2 * k++ + 1] = a[2 * i + 1];
                }
                if (pa >= 0 != pb >= 0) {
                    double t = pa / (pa - pb);
                    b[2 * k] = a[2 * i] + (a[2 * j] - a[2 * i]) * t;
                    b[2 * k++ + 1] = a[2 * i + 1] + (a[2 * j + 1] - a[2 * i + 1]) * t;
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
            area += a[2 * i] * a[2 * j + 1] - a[2 * j] * a[2 * i + 1];
        }
        return Math.min(1, Math.abs(area) * 0.5 / (4 * w * h));
    }

    /** The view's edge last asked with and its tangent: one for all pieces of a frame. */
    private static double edgeOf = Double.NaN, tanEdge;
    /** Of a 16:9 frame. */
    private static final double DIAGONAL = Math.sqrt(337);
    /** Four corners, and one more for each of the five planes that may cut the figure. */
    private static final double[] CLIP_A = new double[2 * 9], CLIP_B = new double[2 * 9];
    /** The near plane, m. */
    private static final double NEAR_CLIP = 0.05;

    /** How far (u, v) is within the frame's edge ±w, ±h: right, left, top, bottom. */
    private static double within(int edge, double u, double v, double w, double h) {
        return switch (edge) {
            case 0 -> w - u;
            case 1 -> u + w;
            case 2 -> h - v;
            default -> v + h;
        };
    }

    /** Noise seed 0…255 of a trail from a stable identity (projectile, source seed). */
    static int noiseSeed(long id) {
        id = (id ^ id >>> 30) * 0xBF58476D1CE4E5B9L;
        id = (id ^ id >>> 27) * 0x94D049BB133111EBL;
        return (int) ((id ^ id >>> 31) >>> 56);
    }

    /** A Gaussian's half-width at half its height, in sigmas. */
    static final double HALF_DEPTH = Math.sqrt(2 * Math.log(2));
}
