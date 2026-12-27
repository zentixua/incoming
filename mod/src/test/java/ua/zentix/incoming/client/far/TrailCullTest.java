package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Trail pieces off the frame are skipped ({@link FarFlightView#unseen}) and the frame stays the same to the byte: a raid's trails
 * ({@link TrailRaid}) seen from inside and beside its batteries, every way round, against drawing every piece. A raid fills the
 * point ring, and most of its pieces lie off the screen.
 */
class TrailCullTest {
    @Tag("manual")
    @Test
    void skippingOffScreenPiecesKeepsTheFrame() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            Vec3[] eyes = {TrailRaid.EYE, TrailRaid.EYE.add(1190, 30, 410), TrailRaid.EYE.add(-880, 400, 1790), TrailRaid.EYE.add(0, 2500, 0)};
            int views = 0, pieces = 0, skipped = 0;
            for (long horizon : new long[]{TrailRaid.LAUNCH + 60, TrailRaid.LAUNCH + 300, TrailRaid.LAUNCH + 900}) {
                raid.sample(horizon);
                for (Vec3 eye : eyes) {
                    for (int yaw = 0; yaw < 360; yaw += 45) {
                        for (double pitch : new double[]{-0.6, 0.1, 0.9}) {
                            double y = Math.toRadians(yaw);
                            raid.look(eye, new Vector3f((float) Math.sin(y), (float) pitch, (float) Math.cos(y)));
                            double t = horizon + 0.4;
                            FarFlightView.cull = false;
                            raid.frame(t);
                            long all = raid.fingerprint();
                            FarFlightView.cull = true;
                            raid.frame(t);
                            assertEquals(all, raid.fingerprint(), "the frame changed at tick " + horizon + " from " + eye + " yaw " + yaw + " pitch " + pitch);
                            views++;
                            skipped += FarFlightView.skipped;
                            pieces += raid.quads.size() > 0 ? 1 : 0;
                        }
                    }
                }
            }
            System.out.printf(Locale.ROOT, "TRAILCULL %d views the same, %d with quads, %d pieces skipped%n", views, pieces, skipped);
            assertTrue(pieces > views / 2, "most views see trails");
        } finally {
            FarFlightView.cull = true;
        }
    }

    @Tag("manual")
    @Test
    void zoomWideFieldAndOtherFramesKeepTheFrame() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            raid.sample(TrailRaid.LAUNCH + 300);
            int views = 0;
            // binoculars, an ordinary field, a wide one past the cone's own limit; 21:9, 16:9, 4:3 and a square feed
            for (double fov : new double[]{8, 70, 110}) {
                for (int[] size : new int[][]{{2560, 1080}, {1920, 1080}, {1024, 768}, {320, 320}}) {
                    for (int yaw = 0; yaw < 360; yaw += 60) {
                        double y = Math.toRadians(yaw);
                        raid.look(TrailRaid.EYE.add(300, 60, 200), new Vector3f((float) Math.sin(y), 0.15f, (float) Math.cos(y)), fov, size[0], size[1]);
                        double t = TrailRaid.LAUNCH + 300.4;
                        FarFlightView.cull = false;
                        raid.frame(t);
                        long all = raid.fingerprint();
                        FarFlightView.cull = true;
                        raid.frame(t);
                        assertEquals(all, raid.fingerprint(), "the frame changed at fov " + fov + " on " + size[0] + "x" + size[1] + " yaw " + yaw);
                        views++;
                    }
                }
            }
            System.out.printf(Locale.ROOT, "TRAILCULL %d zoomed, wide and other-frame views the same%n", views);
        } finally {
            FarFlightView.cull = true;
        }
    }

    @Tag("manual")
    @Test
    void piecesOffTheFrameAreNotLaid() throws Exception {
        try (TrailRaid raid = new TrailRaid()) {
            raid.sample(TrailRaid.LAUNCH + 900);
            raid.frame(TrailRaid.LAUNCH + 900);
            int skipped = FarFlightView.skipped, laid = FarFlightView.laid;
            // straight down from high above: the whole raid in the frame
            raid.look(TrailRaid.EYE.add(0, 9000, 0), new Vector3f(0, -1, 0.001f));
            raid.frame(TrailRaid.LAUNCH + 900);
            System.out.printf(Locale.ROOT, "TRAILCULL looking ahead %d pieces and ends skipped, %d laid; looking down %d skipped, %d laid%n", skipped,
                    laid, FarFlightView.skipped, FarFlightView.laid);
            // looking ahead the frame holds about a fifth of them
            assertTrue(skipped > 2 * laid, "only " + skipped + " skipped against " + laid + " laid looking ahead");
            assertTrue(FarFlightView.skipped < FarFlightView.laid / 10, "pieces in the frame skipped");
        }
    }
}
