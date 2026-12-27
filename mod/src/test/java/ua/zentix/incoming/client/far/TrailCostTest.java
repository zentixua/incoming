package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.base.api.Air;
import ua.zentix.base.api.Stability;
import ua.zentix.base.api.Wind;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Trail collection cost on a raid's trails ({@link TrailRaid}) and on ICBM columns with a Grad salvo. */
class TrailCostTest {
    @Tag("manual")
    @Test
    void raidCost() throws Exception {
        // -Dtrailcost.alone=true: every view works out the trail law itself (the cost without the frame's shared law)
        FarFlightView.share = !Boolean.getBoolean("trailcost.alone");
        try (TrailRaid raid = new TrailRaid()) {
            long horizon = TrailRaid.LAUNCH + 900;
            raid.sample(horizon);
            System.out.printf(Locale.ROOT, "TRAILCOST live points %d%n", raid.live());
            int frames = Integer.getInteger("trailcost.frames", 60);
            long[] ns = new long[frames];
            double t = horizon;
            for (int k = 0; k < frames; k++) {
                // 60 frames a second: a tick each third frame, the points laid then
                if (k % 3 == 0) raid.sample((long) Math.floor(t));
                ns[k] = raid.frame(t);
                t += 1 / 3.0;
            }
            long[] tail = Arrays.copyOfRange(ns, frames / 2, frames);
            Arrays.sort(tail);
            System.out.printf(Locale.ROOT, "TRAILCOST collectTrails median %.3f ms, p90 %.3f ms over %d frames, points %d%n",
                    tail[tail.length / 2] / 1e6, tail[tail.length * 9 / 10] / 1e6, tail.length, raid.live());
            // the same frames with four camera feeds after the player's view ({@link TrailRaid#FEEDS})
            long[] feeds = new long[frames];
            for (int k = 0; k < frames; k++) {
                if (k % 3 == 0) raid.sample((long) Math.floor(t));
                raid.look(TrailRaid.EYE, new org.joml.Vector3f(0.6f, 0.15f, 0.8f));
                ns[k] = raid.frame(t);
                for (int v = 0; v < TrailRaid.FEEDS.length; v++) {
                    raid.feed(v);
                    feeds[k] += raid.frame(t);
                }
                t += 1 / 3.0;
            }
            tail = Arrays.copyOfRange(ns, frames / 2, frames);
            long[] feedTail = Arrays.copyOfRange(feeds, frames / 2, frames);
            Arrays.sort(tail);
            Arrays.sort(feedTail);
            System.out.printf(Locale.ROOT, "TRAILCOST with four feeds: player's view median %.3f ms, four feeds median %.3f ms, p90 %.3f ms%n",
                    tail[tail.length / 2] / 1e6, feedTail[feedTail.length / 2] / 1e6, feedTail[feedTail.length * 9 / 10] / 1e6);
        } finally {
            FarFlightView.share = true;
        }
    }

    /**
     * Trail collection cost with ten ICBM columns at 55 s and a 40-rocket Grad salvo, from under the columns (150 m off the first
     * pad) and 3 km off: the scene the end-on capsules and curved pieces cost most in.
     */
    @Tag("manual")
    @Test
    void icbmsAndASalvoCost() throws Exception {
        Air before = FarFlightView.air;
        Air air = new Air(new Wind(30, 5), Stability.D, 0.5);
        FarFlightView.air = air;
        Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
        receive.setAccessible(true);
        WeaponSpec.Ascent ascent = WeaponSpec.NUKE.ascent();
        float[] angles = ascent.pathAngles();
        List<UUID> ids = new ArrayList<>();
        int icbmTicks = 61 * 20;
        for (int n = 0; n < 10; n++) {
            UUID id = new UUID(0x1CB3L, n);
            ids.add(id);
            Vec3 at = new Vec3(400 * (n % 5), 70, 600 * (n / 5));
            double speed = 0;
            for (int t = 0; t <= icbmTicks; t++) {
                if (t > 0) speed = Math.min(WeaponSpec.NUKE.airframe().cruiseSpeed(), ascent.step(speed, t));
                double g = Math.toRadians(angles[Math.min(t, angles.length - 1)]);
                Vec3 v = new Vec3(Math.cos(g) * speed, Math.sin(g) * speed, 0);
                at = at.add(v);
                if (t % S2C.FarFlights.PERIOD == 0)
                    receive.invoke(null, new S2C.FarFlight(id, WeaponType.NUKE.id(), false, false, true, at, v, 0, -90, 0,
                            FlightPhase.BOOST.ordinal(), t, new Vec3(30_000, 70, 0), Float.NaN, false), (long) t);
            }
        }
        // the salvo: 40 rockets 2 a second from 200 m beside the first pad, 50° up, 1.9 s of motor, then ballistic
        for (int n = 0; n < 40; n++) {
            UUID id = new UUID(0x67ADL, n);
            ids.add(id);
            int start = 200 + 10 * n;
            double yaw = Math.toRadians(-90 + 0.3 * (n % 5)), climb = Math.toRadians(50);
            Vec3 at = new Vec3(-200, 66, 300), v = Vec3.ZERO;
            for (int t = 0; t <= 600; t++) {
                double speed = v.length();
                if (t < 38) speed = Math.min(30, speed + 2);
                Vec3 dir = t < 38 ? new Vec3(Math.cos(climb) * Math.sin(yaw), Math.sin(climb), Math.cos(climb) * Math.cos(yaw)) : v.normalize();
                v = t < 38 ? dir.scale(speed) : v.add(0, -0.0245, 0);
                at = at.add(v);
                if (t % S2C.FarFlights.PERIOD == 0)
                    receive.invoke(null, new S2C.FarFlight(id, WeaponType.ROCKET.id(), false, false, true, at, v, 0, 0, 0,
                            (t < 38 ? FlightPhase.BOOST : FlightPhase.TERMINAL).ordinal(), t, at.add(v.scale(100)), Float.NaN, false),
                            (long) (start + t));
            }
        }
        List<FarFlightView.Far> fars = new ArrayList<>();
        for (UUID id : ids) fars.add(new FarFlightView.Far(FlightTracks.get(id), fars.size() + 1));
        TrailPoints points = new TrailPoints();
        try (TrailRaid raid = new TrailRaid()) {
            long horizon = 1100;
            for (long t = 0; t <= horizon; t++) for (FarFlightView.Far f : fars) FarFlightView.sample(f, Math.min(f.track.lastTick(), t), points);
            Vec3[][] eyes = {{new Vec3(-150, 72, 0), new Vec3(0, 290, 0)}, {new Vec3(800, 100, 3000), new Vec3(800, 600, 0)}};
            String[] names = {"near", "far"};
            for (int e = 0; e < eyes.length; e++) {
                raid.look(eyes[e][0], eyes[e][1].subtract(eyes[e][0]).toVector3f());
                int frames = 60;
                long[] ns = new long[frames];
                double t = horizon;
                int quads = 0;
                for (int k = 0; k < frames; k++) {
                    raid.quads.begin(raid.view.left(), raid.view.up());
                    raid.sprites.begin(raid.view, raid.quads, null, raid.view.sun().w());
                    long t0 = System.nanoTime();
                    FarFlightView.collectTrails(raid.view, raid.sprites, t, points, air);
                    ns[k] = System.nanoTime() - t0;
                    SmokeRibbons.flush();
                    quads = raid.quads.size();
                }
                long[] tail = Arrays.copyOfRange(ns, frames / 2, frames);
                Arrays.sort(tail);
                System.out.printf(Locale.ROOT, "TRAILCOST icbms %s: collectTrails median %.3f ms p90 %.3f ms, quads %d (vertices %d), ribbon pieces %d%n",
                        names[e], tail[tail.length / 2] / 1e6, tail[tail.length * 9 / 10] / 1e6, quads, 4 * quads, SmokeRibbons.lastItems());
            }
        } finally {
            FarFlightView.air = before;
        }
    }
}
