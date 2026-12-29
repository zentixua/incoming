package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.Wind;
import ua.zentix.scene.light.Sight;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.UUID;

/**
 * A raid's trails in the air for the trail-collection checks: SAM interceptors climbing out of four batteries 1–3 km from the eye, one
 * every half second for a minute, from the server's packets through {@link FarFlightView#sample} into one {@link TrailPoints}, as the
 * far view lays them in play. Frames walk on at 60 frames a second ({@link #frame}).
 */
final class TrailRaid implements AutoCloseable {
    static final Vec3 EYE = new Vec3(0.5, 90, 0.5);
    /** First launch tick; launches every {@link #EVERY} ticks for {@link #FLIGHTS} flights, each {@link #FLIGHT} ticks long. */
    static final int LAUNCH = 100, EVERY = 10, FLIGHTS = 120, FLIGHT = 600;
    /** Short boosts among them (a booster's few seconds of smoke, as the Shahed-136's): one every {@link #SHORT_EVERY} ticks, each {@link #SHORT} ticks long. */
    static final int SHORTS = 300, SHORT_EVERY = 3, SHORT = 50;

    final TrailPoints points = new TrailPoints();
    final FxQuads quads = new FxQuads();
    FarView view;
    final FarSprites sprites = new FarSprites();
    private final Air before = FarFlightView.air;
    final Air air = new Air(new Wind(-1.98, 12), Stability.C, 0.5);
    final List<FarFlightView.Far> fars = new ArrayList<>();

    TrailRaid() throws Exception {
        FarFlightView.air = air;
        Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
        receive.setAccessible(true);
        Random r = new Random(7);
        Vec3[] sites = {EYE.add(1200, -10, 400), EYE.add(-900, -5, 1800), EYE.add(2500, 0, -600), EYE.add(-1500, -8, -1400)};
        List<UUID> ids = new ArrayList<>();
        for (int n = 0; n < FLIGHTS + SHORTS; n++) {
            UUID id = new UUID(0x5A11L, n);
            ids.add(id);
            boolean shorter = n >= FLIGHTS;
            Vec3 site = sites[n % sites.length].add(shorter ? 300 * r.nextGaussian() : 0, 0, shorter ? 300 * r.nextGaussian() : 0);
            double yaw = r.nextDouble() * 2 * Math.PI, climb = Math.toRadians((shorter ? 10 : 25) + 40 * r.nextDouble());
            Vec3 course = new Vec3(Math.cos(climb) * Math.sin(yaw), Math.sin(climb), Math.cos(climb) * Math.cos(yaw));
            float y = (float) Math.toDegrees(Math.atan2(-course.x, course.z)), p = (float) -Math.toDegrees(Math.asin(course.y));
            int start = shorter ? LAUNCH + (n - FLIGHTS) * SHORT_EVERY : LAUNCH + n * EVERY, end = start + (shorter ? SHORT : FLIGHT);
            for (int tick = start; tick <= end; tick += S2C.FarFlights.FAR_PERIOD) {
                double t = tick - start, path = 3 + 0.25 * Math.min(t, 40) * Math.min(t, 40) + 20 * Math.max(0, t - 40), speed = 0.5 * Math.min(t, 40);
                receive.invoke(null, new S2C.FarFlight(id, S2C.FarFlight.INTERCEPTOR, false, false, false, site.add(course.scale(path)),
                        course.scale(Math.max(speed, 20 * (t > 40 ? 1 : 0))), y, p, 0, FlightPhase.BOOST.ordinal(), (int) t,
                        site.add(course.scale(9000)), Float.NaN, tick == end), (long) tick);
            }
        }
        for (UUID id : ids) {
            FlightTrack track = FlightTracks.interceptor(id);
            if (track == null) throw new IllegalStateException("no track");
            fars.add(new FarFlightView.Far(track, fars.size() + 1));
        }
        look(EYE, new Vector3f(0.6f, 0.15f, 0.8f));
    }

    /** The eye at {@code eye} looking along {@code forward}, a 70° vertical field on a 1080-pixel frame. */
    void look(Vec3 eye, Vector3f forward) {
        look(eye, forward, 70, 1920, 1080);
    }

    /** The eye at {@code eye} looking along {@code forward}, a vertical field of {@code fov}° on a frame {@code width} × {@code height}. */
    void look(Vec3 eye, Vector3f forward, double fov, int width, int height) {
        double tan = Math.tan(Math.toRadians(fov / 2)), pixel = 2 * tan / height;
        Vector3f f = new Vector3f(forward).normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
        Vector3f up = f.cross(left, new Vector3f()).normalize();
        view = new FarView(eye, f, left, up, 0, 1000, pixel, Math.atan(0.5 * pixel * Math.hypot(width, height)), 1, 1,
                new Vector3f(1, 1, 1), 20000, 192, 192, 0, Sight.Air.at(0, 20000));
    }

    /** Four camera feeds' eyes: small, low-resolution views elsewhere in the raid (any mod's second render of the world). */
    static final Vec3[] FEEDS = {EYE.add(1150, 12, 380), EYE.add(-950, 25, 1750), EYE.add(2400, 60, -500), EYE.add(-200, 300, -300)};

    /** Feed k's camera: 60° on a 320 × 180 frame. */
    void feed(int k) {
        double y = Math.toRadians(70 * k + 20);
        look(FEEDS[k], new Vector3f((float) Math.sin(y), 0.3f, (float) Math.cos(y)), 60, 320, 180);
    }

    /** Lays every flight's points through path tick {@code horizon}, as the client tick does. */
    void sample(long horizon) {
        for (FarFlightView.Far far : fars) {
            FarFlightView.sample(far, Math.min(far.track.lastTick(), horizon), points);
            // a path that ended: its trails end at their last points, as the client tick closes them
            if (far.track.lastTick() < horizon) for (long c : far.chain) points.finish(c);
        }
        points.expire(horizon);
    }

    /** One frame's trails at time {@code t} (ticks) into fresh quads; nanoseconds collectTrails took. */
    long frame(double t) {
        quads.begin(view.left(), view.up());
        sprites.begin(view, quads, null);
        SmokeTubes.begin();
        long t0 = System.nanoTime();
        FarFlightView.collectTrails(view, quads, t, points, air);
        long ns = System.nanoTime() - t0;
        return ns;
    }

    /** Number of live points in the buffer. */
    int live() {
        int n = 0;
        for (long s = points.first(); s < points.end(); s++) if (points.style[TrailPoints.index(s)] != null) n++;
        return n;
    }

    /** The frame's quads' bytes and its tubes' numbers (64-bit FNV). */
    long fingerprint() throws Exception {
        Field stage = FxQuads.class.getDeclaredField("stage");
        stage.setAccessible(true);
        long data = stage.getLong(quads), h = 0xcbf29ce484222325L;
        for (long k = 0, n = (long) quads.size() * 4 * FxQuads.VERTEX; k < n; k++) {
            h ^= MemoryUtil.memGetByte(data + k) & 0xff;
            h *= 0x100000001b3L;
        }
        // a tube's vertices hold only its number: what it is lies beside them
        Field numbers = FxQuads.class.getDeclaredField("tubes");
        numbers.setAccessible(true);
        float[] tubes = (float[]) numbers.get(quads);
        for (int k = 0, n = quads.tubes() * 20; k < n; k++) h = (h ^ Float.floatToRawIntBits(tubes[k])) * 0x100000001b3L;
        return h ^ quads.size();
    }

    @Override
    public void close() throws ReflectiveOperationException {
        Field stage = FxQuads.class.getDeclaredField("stage");
        stage.setAccessible(true);
        long data = stage.getLong(quads);
        if (data != 0) MemoryUtil.nmemFree(data);
        stage.setLong(quads, 0);
        Field out = FxQuads.class.getDeclaredField("out");
        out.setAccessible(true);
        ((com.mojang.blaze3d.vertex.ByteBufferBuilder) out.get(quads)).close();
        FlightTracks.reset();
        FarFlightView.reset();
        FarFlightView.air = before;
    }
}
