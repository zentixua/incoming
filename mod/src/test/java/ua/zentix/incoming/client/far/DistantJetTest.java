package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.SourceProbes;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.scene.light.Sight;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A distant motor's fire is its jet, not a disc: a disc of the jet's side area (radius 3 m for a Grad) drawn as its body is a flat
 * round orange spot 13–30 px wide on a climbing Grad 250–400 m off by day, while the jet is 27 m long and under 2 m wide. From the
 * server's packet through {@link FarFlightView#collect} to the layer's quads: the fire's light seen from the side lies along the
 * jet's axis, as narrow across it as the jet (or a pixel spot), and long along it.
 */
class DistantJetTest {
    private static final double PIXEL = Math.toRadians(70) / 1080;

    @Tag("manual")
    @Test
    void aClimbingGradFarAwayIsAStreakOfFireNotADisc() throws Exception {
        for (double range : new double[]{250, 400, 1500}) {
            double[] m = fire(range);
            System.out.printf(Locale.ROOT, "Grad jet at %.0f m by day: fire light along %.2f px, across %.2f px (rms), quads %d%n", range, m[0], m[1],
                    (int) m[2]);
            assertTrue(m[2] > 0, "the distant jet draws fire at " + range + " m");
            // a pixel spot's rms across is ~0.6 px, the jet's glow strip widened to it ~1.1 px; a disc of the jet's area is 3-8 px
            assertTrue(m[1] < 1.6, "fire across the jet at " + range + " m: " + m[1] + " px rms");
            if (range <= 400) assertTrue(m[0] > 3 * m[1], "a streak along the jet at " + range + " m: along " + m[0] + ", across " + m[1]);
        }
    }

    /** A Grad in boost at range from the eye, flying across the view and climbing at 45° by day: {rms along, rms across, fire quads}. */
    private static double[] fire(double range) throws Exception {
        UUID id = UUID.randomUUID();
        Field tick = FlightTracks.class.getDeclaredField("tick");
        tick.setAccessible(true);
        Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
        receive.setAccessible(true);
        Method see = FarFlightView.class.getDeclaredMethod("see", FlightTrack.class);
        see.setAccessible(true);
        try {
            // the rocket's centre at the view's middle at the frame's instant (tick 99 + partial 0), 2.5 blocks a tick along +x and up
            Vec3 v = new Vec3(1.77, 1.77, 0);
            for (int t = 60; t <= 100; t += S2C.FarFlights.FAR_PERIOD) {
                Vec3 p = new Vec3(0, 64 + range * 0.6, -range * 0.8).add(v.scale(t - 99));
                receive.invoke(null, new S2C.FarFlight(id, WeaponType.ROCKET.ordinal(), false, false, false, p, v, -90, -45, 0,
                        FlightPhase.BOOST.ordinal(), t - 40, new Vec3(3000, 64, 0), Float.NaN), (long) t);
            }
            tick.setLong(null, 100);
            FlightTrack track = FlightTracks.get(id);
            assertNotNull(track);
            see.invoke(null, track);
            Vec3 eye = new Vec3(0, 64, 0);
            Vector3f f = new Vector3f(0, 0.6f, -0.8f).normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
            Vector3f up = f.cross(left, new Vector3f()).normalize();
            FarView view = new FarView(eye, f, left, up, 0, 1000, PIXEL, Math.toRadians(55), 1, 1, new Vector3f(1, 1, 1), 8000, 192, 192, 0,
                    Sight.Air.at(0, 20000));
            FxQuads quads = new FxQuads();
            quads.begin(view.left(), view.up());
            FarSprites sprites = new FarSprites();
            sprites.begin(view, quads, new SourceProbes(), view.sun().w());
            FarFlightView.collect(view, sprites, new FxLights());
            SmokeRibbons.flush();
            // the jet's axis on screen: the flight direction projected
            double ax = -(v.x * left.x + v.y * left.y + v.z * left.z), ay = v.x * up.x + v.y * up.y + v.z * up.z, an = Math.hypot(ax, ay);
            ax /= an;
            ay /= an;
            return moments(quads, view, ax, ay);
        } finally {
            FlightTracks.reset();
            FarFlightView.reset();
            tick.setLong(null, 0);
        }
    }

    /**
     * Light-weighted second moments of the fire quads (part FIRE: jet, cores) on screen along and across the axis (ax, ay), px; each quad
     * its colour's linear light spread evenly over it (a glow strip's own profile is narrower: an upper bound across).
     */
    private static double[] moments(FxQuads quads, FarView view, double ax, double ay) throws Exception {
        Field stage = FxQuads.class.getDeclaredField("stage");
        stage.setAccessible(true);
        long data = stage.getLong(quads);
        int n = quads.size(), fire = 0;
        double w = 0, sx = 0, sy = 0, sxx = 0, syy = 0, sxy = 0;
        try {
            for (int q = 0; q < n; q++) {
                if (quads.partOf(q) != FxQuads.Part.FIRE) continue;
                double[] px = new double[4], py = new double[4];
                double light = 0;
                for (int k = 0; k < 4; k++) {
                    long p = data + (q * 4L + k) * FxQuads.VERTEX;
                    double x = MemoryUtil.memGetFloat(p), y = MemoryUtil.memGetFloat(p + 4), z = MemoryUtil.memGetFloat(p + 8);
                    double d = x * view.forward().x + y * view.forward().y + z * view.forward().z;
                    px[k] = -(x * view.left().x + y * view.left().y + z * view.left().z) / (d * view.pixel());
                    py[k] = (x * view.up().x + y * view.up().y + z * view.up().z) / (d * view.pixel());
                    for (int c = 0; c < 3; c++) light += linear((MemoryUtil.memGetByte(p + 20 + c) & 255) / 255.0) / 12;
                }
                // the quad as two triangles: area and second moments of a uniform triangle
                for (int[] tri : new int[][]{{0, 1, 2}, {0, 2, 3}}) {
                    double x0 = px[tri[0]], y0 = py[tri[0]], x1 = px[tri[1]], y1 = py[tri[1]], x2 = px[tri[2]], y2 = py[tri[2]];
                    double area = Math.abs((x1 - x0) * (y2 - y0) - (x2 - x0) * (y1 - y0)) / 2, a = light * area;
                    if (a <= 0) continue;
                    double cx = (x0 + x1 + x2) / 3, cy = (y0 + y1 + y2) / 3;
                    w += a;
                    sx += a * cx;
                    sy += a * cy;
                    sxx += a * (x0 * x0 + x1 * x1 + x2 * x2 + x0 * x1 + x1 * x2 + x0 * x2) / 6;
                    syy += a * (y0 * y0 + y1 * y1 + y2 * y2 + y0 * y1 + y1 * y2 + y0 * y2) / 6;
                    sxy += a * (2 * x0 * y0 + 2 * x1 * y1 + 2 * x2 * y2 + x0 * y1 + x1 * y0 + x1 * y2 + x2 * y1 + x0 * y2 + x2 * y0) / 12;
                }
                fire++;
            }
        } finally {
            MemoryUtil.nmemFree(data);
            stage.setLong(quads, 0);
            Field out = FxQuads.class.getDeclaredField("out");
            out.setAccessible(true);
            ((com.mojang.blaze3d.vertex.ByteBufferBuilder) out.get(quads)).close();
        }
        if (w <= 0) return new double[]{0, 0, fire};
        double mx = sx / w, my = sy / w, cxx = sxx / w - mx * mx, cyy = syy / w - my * my, cxy = sxy / w - mx * my;
        double along = cxx * ax * ax + 2 * cxy * ax * ay + cyy * ay * ay, across = cxx * ay * ay - 2 * cxy * ax * ay + cyy * ax * ax;
        return new double[]{Math.sqrt(Math.max(0, along)), Math.sqrt(Math.max(0, across)), fire};
    }

    private static double linear(double c) {
        return c <= 0.04045 ? c / 12.92 : Math.pow((c + 0.055) / 1.055, 2.4);
    }
}
