package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.scene.light.Sight;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Thin smoke as tubes ({@link SmokeTubes}): all of it is drawn, from any side, wherever the eye is, and nothing jumps. */
class SmokeTubesTest {
    private static final double PIXEL = 2 * Math.tan(Math.toRadians(35)) / 1080;
    private boolean was;

    @BeforeEach
    void tubes() {
        was = SmokeTubes.on;
        SmokeTubes.on = true;
    }

    @AfterEach
    void back() {
        SmokeTubes.on = was;
    }

    static FarView view(Vec3 eye, Vec3 to) {
        Vector3f f = to.toVector3f().normalize(), l = new Vector3f(0, 1, 0).cross(f);
        if (l.length() < 1e-3f) l.set(1, 0, 0);
        l.normalize();
        return new FarView(eye, f, l, f.cross(l, new Vector3f()).normalize(), 0, 1000, PIXEL, Math.atan(.5 * PIXEL * Math.hypot(1920, 1080)), 1, 1, new Vector3f(1, 1, 1), 20000, 192, 192, 0,
                Sight.Air.at(0, 20000));
    }

    private static SmokeTubes.Node node(FarView view, Vec3 at, double sigma, double depth) {
        SmokeTubes.Node n = new SmokeTubes.Node();
        n.x = at.x - view.camera().x;
        n.y = at.y - view.camera().y;
        n.z = at.z - view.camera().z;
        SmokeTubes.look(view, n, sigma, depth * Math.sqrt(2 * Math.PI) * sigma, 1);
        return n;
    }

    /** A trail through the points, as the view draws it. */
    private static TubeLaw trail(FarView view, double sigma, double depth, Vec3... points) {
        TubeLaw out = new TubeLaw();
        SmokeTubes.begin();
        for (int i = 1; i < points.length; i++) SmokeTubes.piece(view, out, node(view, points[i - 1], sigma, depth), node(view, points[i], sigma, depth), 1);
        return out;
    }

    /** The unit ray through a place on the screen, −1…1 of its half height. */
    private static Vec3 ray(FarView v, double x, double y) {
        double t = Math.tan(Math.toRadians(35));
        return new Vec3(v.forward()).add(new Vec3(v.left()).scale(x * t)).add(new Vec3(v.up()).scale(y * t)).normalize();
    }

    /** Whatever the eye could tell of a piece lies within its square: anywhere round it, at any slant, end-on, near and far. */
    @Test
    void aSquareHoldsAllThatIsSeen() {
        Random r = new Random(5);
        int seen = 0;
        for (int n = 0; n < 1500; n++) {
            double far = Math.pow(10, .3 + 2.7 * r.nextDouble()), sigma = far * Math.pow(10, -2.5 + 2.2 * r.nextDouble()), len = sigma * Math.pow(10, -.5 + 2 * r.nextDouble());
            Vec3 a = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(far), way = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize();
            if (n % 5 == 0) way = a.normalize();
            Vec3 b = a.add(way.scale(len));
            FarView v = view(Vec3.ZERO, a.lerp(b, r.nextDouble()));
            TubeLaw out = new TubeLaw();
            SmokeTubes.begin();
            SmokeTubes.piece(v, out, node(v, a, sigma, 3), node(v, b, sigma * (1 + r.nextDouble()), 1.5), 1);
            for (int k = 0; k < 12; k++) {
                Vec3 ray = ray(v, 1.7 * (2 * r.nextDouble() - 1), 2 * r.nextDouble() - 1);
                double left = 0;
                for (TubeLaw.Piece p : out.pieces) if (!p.covers(ray.x, ray.y, ray.z)) left += p.depth(ray.x, ray.y, ray.z, 1e7);
                assertTrue(left < .02, "piece " + n + " leaves out a depth of " + left + ": sigma " + sigma + ", " + len + " m long, " + far + " m off");
                if (out.drawn(ray) > .01) seen++;
            }
        }
        assertTrue(seen > 1000, "rays that met smoke: " + seen);
    }

    /** The frame's depth cuts a tube by its square: that stands no farther than the nearest of its smoke, and within the far plane. */
    @Test
    void aSquareStandsBeforeItsSmoke() {
        Random r = new Random(7);
        int wide = 0;
        for (int n = 0; n < 2000; n++) {
            double far = Math.pow(10, 1 + 2.3 * r.nextDouble()), sigma = far * Math.pow(10, -2.5 + 1.5 * r.nextDouble()), len = far * 2 * r.nextDouble();
            Vec3 a = new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(far), b = a.add(new Vec3(r.nextGaussian(), r.nextGaussian(), r.nextGaussian()).normalize().scale(len));
            FarView v = view(Vec3.ZERO, a.lerp(b, .5));
            TubeLaw out = new TubeLaw();
            SmokeTubes.begin();
            SmokeTubes.piece(v, out, node(v, a, sigma, 3), node(v, b, sigma, 3), 1);
            for (TubeLaw.Piece p : out.pieces) {
                double near = FarSprites.distance(p.a()[0], p.a()[1], p.a()[2], p.b()[0] - p.a()[0], p.b()[1] - p.a()[1], p.b()[2] - p.a()[2]), most = Math.min(Math.max(near - 1.5 * sigma, .7), v.far()) + 1e-6;
                for (int k = 0; k < 4; k++) assertTrue(Math.sqrt(p.q()[3 * k] * p.q()[3 * k] + p.q()[3 * k + 1] * p.q()[3 * k + 1] + p.q()[3 * k + 2] * p.q()[3 * k + 2]) <= most, "piece " + n + " corner " + k + ": " + new Vec3(p.q()[3 * k], p.q()[3 * k + 1], p.q()[3 * k + 2]).length() + " m, its smoke from " + near + ", sigma " + sigma);
                wide++;
            }
        }
        assertTrue(wide > 1500, "pieces: " + wide);
    }

    /** Any number of trails over each other cover no more than the frame's limit, the least seen go first, and none at once. */
    @Test
    void theFrameHasALimit() {
        FarView v = view(Vec3.ZERO, new Vec3(0, 0, 1));
        double before = 0;
        for (int trails = 1; trails <= 120; trails++) {
            TubeLaw out = new TubeLaw();
            SmokeTubes.begin();
            for (int i = 0; i < trails; i++) SmokeTubes.piece(v, out, node(v, new Vec3(-400, 0, 30), 9, .05 + .01 * (i % 7)), node(v, new Vec3(400, 0, 30), 9, .05 + .01 * (i % 7)), i);
            double drawn = 0;
            SmokeTubes.finish(out);
            for (int i = 0; i < out.pieces.size(); i++) if (out.left.getOrDefault(i, 1f) > 0) drawn += SmokeRibbons.polygonFill(v, out.pieces.get(i).q());
            assertTrue(drawn <= SmokeTubes.MOST + 1, trails + " trails cover " + drawn + " screens");
            double left = 0;
            for (int i = 0; i < out.pieces.size(); i++) left += out.left.getOrDefault(i, 1f) * out.pieces.get(i).a()[4];
            assertTrue(left >= .9 * before, "one more trail takes smoke away: " + trails);
            before = left;
        }
    }

    /** One trail has one depth in its middle from every side, and no needle, gap or knot at a bend. */
    @Test
    void aBendHasNoNeedle() {
        for (double turn : new double[]{0, 20, 60, 110, 170}) {
            double c = Math.cos(Math.toRadians(turn)), s = Math.sin(Math.toRadians(turn));
            FarView v = view(new Vec3(0, 0, -60), new Vec3(0, 0, 1));
            TubeLaw t = trail(v, 1, 1, new Vec3(-30, 0, 0), new Vec3(-15, 0, 0), Vec3.ZERO, new Vec3(15 * c, 15 * s, 0), new Vec3(30 * c, 30 * s, 0));
            double before = -1;
            for (double x = -20; x <= -8; x += .25) {
                double d = t.drawn(new Vec3(x, 0, 60).normalize());
                if (turn < 150) assertEquals(1, d, .08, "depth along the straight part, turn " + turn + ", x " + x);
                if (before >= 0) assertTrue(Math.abs(d - before) < .1, "a step of depth at " + x);
                before = d;
            }
            // round the bend: no more than the two arms lying over each other
            for (double x = -4; x <= 4; x += .5) for (double y = -4; y <= 4; y += .5) assertTrue(t.drawn(new Vec3(x, y, 60).normalize()) < 2.1, "turn " + turn + " at " + x + ", " + y);
        }
    }

    /** The eye flies through a trail, across it and along it: what it sees changes by no more than its way does. */
    @Test
    void theEyeFliesThroughWithoutAJump() {
        Vec3[] ways = {new Vec3(0, 0, 1), new Vec3(1, .05, 0), new Vec3(.7, .2, .7)}, looks = {new Vec3(0, 0, 1), new Vec3(1, 0, .1), new Vec3(-.4, .3, 1)};
        for (Vec3 way : ways) for (Vec3 look : looks) {
            double[] last = null;
            for (double t = -14; t <= 14; t += .1) {
                Vec3 eye = way.scale(t).add(.3, .2, 0);
                FarView v = view(eye, look);
                TubeLaw out = trail(v, 2, .8, new Vec3(-120, 0, 0), new Vec3(-40, 0, 0), new Vec3(-10, 0, 0), new Vec3(4, 0, 0), new Vec3(60, 6, 0));
                double[] now = new double[9];
                for (int k = 0; k < 9; k++) now[k] = Math.exp(-out.drawn(ray(v, (k % 3 - 1) * 1.2, (k / 3 - 1) * .8)));
                if (last != null) for (int k = 0; k < 9; k++) assertEquals(last[k], now[k], .11, "ray " + k + " on the way " + way + " at " + t + ", looking " + look);
                last = now;
            }
        }
    }

    /** A trail thinner than a pixel keeps its matter: as a line of the same light, not a dotted or a fat one. */
    @Test
    void thinnerThanAPixelItKeepsItsMatter() {
        for (double far : new double[]{50, 400, 2000, 6000}) {
            FarView v = view(Vec3.ZERO, new Vec3(0, 0, 1));
            TubeLaw t = trail(v, .5, .3, new Vec3(-.1 * far, 0, far), new Vec3(.1 * far, 0, far));
            double sum = 0, step = .1 * PIXEL * far;
            for (double y = -30 * step - 4; y <= 30 * step + 4; y += step) sum += t.drawn(new Vec3(0, y, far).normalize()) * step;
            assertEquals(.3 * Math.sqrt(2 * Math.PI) * .5, sum, .02, far + " m off");
        }
    }

    /** A raid's trails: laid as long straight runs or point by point they look alike, and from frame to frame nothing steps as they age and are cut anew. */
    @Test
    void longRunsAndNewCutsDoNotShow() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            long tick = TrailRaid.LAUNCH + 260;
            raid.sample(tick);
            raid.look(TrailRaid.EYE.add(1000, 0, 250), new Vector3f(.8f, .35f, .45f));
            FarView v = raid.view;
            TubeLaw runs = laid(raid, tick, true), points = laid(raid, tick, false);
            assertTrue(runs.pieces.size() < .8 * points.pieces.size(), runs.pieces.size() + " runs of " + points.pieces.size() + " pieces");
            java.util.List<Vec3> rays = new java.util.ArrayList<>();
            for (TubeLaw.Piece p : points.pieces) {
                Vec3 m = new Vec3(p.a()[0] + p.b()[0], p.a()[1] + p.b()[1], p.a()[2] + p.b()[2]).normalize();
                if (m.dot(new Vec3(v.forward())) > .75 && rays.size() < 40) rays.add(m);
            }
            assertTrue(rays.size() > 15, "rays: " + rays.size());
            for (Vec3 ray : rays) assertEquals(Math.exp(-points.drawn(ray)), Math.exp(-runs.drawn(ray)), .05, "runs against points along " + ray);
            // no flight is launched or ends while these frames pass by the rays taken: only ages change
            double[] last = null;
            for (double t = tick; t < tick + 12; t += .5) {
                TubeLaw now = laid(raid, t, true);
                double[] seen = rays.stream().mapToDouble(r -> Math.exp(-now.drawn(r))).toArray();
                if (last != null) for (int k = 0; k < seen.length; k++) assertEquals(last[k], seen[k], .06, "ray " + k + " at " + t);
                last = seen;
            }
        }
    }

    private static TubeLaw laid(TrailRaid raid, double t, boolean runs) {
        TubeLaw out = new TubeLaw();
        FarFlightView.runs = runs;
        try {
            SmokeTubes.begin();
            FarFlightView.collectTrails(raid.view, new SmokeRibbons.Out() {
                @Override
                public void veil(SmokeRibbons.Veil veil, int light) {}

                @Override
                public boolean ribbon(FarSprites.End a, FarSprites.End b, int seed, float[] joint) {
                    return false;
                }

                @Override
                public SmokeTubes.Out quads() {
                    return out;
                }
            }, t, raid.points, raid.air);
        } finally {
            FarFlightView.runs = true;
        }
        return out;
    }
}
