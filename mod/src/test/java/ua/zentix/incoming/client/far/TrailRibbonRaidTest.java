package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.layer.FxQuads;
import ua.zentix.incoming.client.fx.layer.RibbonNoise;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.util.Air;
import ua.zentix.incoming.util.Stability;
import ua.zentix.incoming.util.Wind;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Technique "ribbon" at 150 trails: 150 marching SAM trails from packets (as {@link SamTrailScreenTest}) over a town-sized area, one
 * frame 15–60 s after: the trails are noisy strips only, within the frame's fill budget, no more quads than the billow trails.
 * Prints the frame's CPU, quads and fill for both techniques.
 */
class TrailRibbonRaidTest {
    static final int TRAILS = 150;

    @Test
    void hundredFiftyTrailsAreStripsWithinTheBudget() throws Exception {
        Air before = FarFlightView.air;
        boolean was = RibbonNoise.trails;
        Air air = new Air(new Wind(-0.733, 10.6), Stability.C, 0.5);
        try {
            Method receive = FlightTracks.class.getDeclaredMethod("receive", S2C.FarFlight.class, long.class);
            receive.setAccessible(true);
            TrailPoints points = new TrailPoints();
            FarFlightView.air = air;
            for (int k = 0; k < TRAILS; k++) {
                UUID id = new UUID(7, k);
                double x0 = -600 + 8 * (k % 150), y = 120 + 3 * (k % 7);
                for (int tick = 32; tick <= 120; tick += S2C.FarFlights.FAR_PERIOD) {
                    Vec3 p = new Vec3(x0, y, -14 * tick);
                    receive.invoke(null, new S2C.FarFlight(id, S2C.FarFlight.INTERCEPTOR, false, false, false, p, new Vec3(0, 0, -14), 180, 0, 0,
                            FlightPhase.CRUISE.ordinal(), tick - 30, new Vec3(x0, y, -10000), Float.NaN, tick == 120), (long) tick);
                }
                FarFlightView.sample(new FarFlightView.Far(FlightTracks.interceptor(id), 1), 120, points);
            }
            System.out.println("TRAIL RAID points " + (points.end() - points.first()));
            FarView view = view();
            int[] puffQuads = new int[1];
            for (boolean ribbon : new boolean[]{false, true}) {
                RibbonNoise.trails = ribbon;
                for (double seconds : new double[]{15, 60}) {
                    SmokePuffs.resetBudget();
                    int[] kinds = null;
                    long nanos = 0;
                    // 13 frames a tick apart: the first three warm up and let the plan settle, the mean of the last ten is the frame's CPU
                    for (int f = 0; f < 13; f++) {
                        Frame frame = new Frame(view);
                        long start = System.nanoTime();
                        FlipbookTubes.begin(view, seconds + f / 20.0);
                        FarFlightView.collectTrails(view, frame.sprites, 120 + 20 * seconds + f, points, air);
                        // noisy strips and flipbook strips fill the flipbook budget, billows the puff plan's
                        if (FlipbookClouds.on()) FlipbookTubes.flush();
                        SmokePuffs.flush();
                        if (f >= 3) nanos += (System.nanoTime() - start) / 10;
                        kinds = frame.kinds();
                    }
                    double fill = SmokePuffs.lastFill() + (FlipbookClouds.on() ? FlipbookTubes.lastFill : 0);
                    String got = String.format(Locale.ROOT, "%s %.0f s: %.2f ms CPU, quads %d (noisy strips %d, billows %d), fill %.2f screens (budget %.0f)",
                            ribbon ? "ribbon" : "puffs", seconds, nanos / 1e6, kinds[0], kinds[1], kinds[2], fill, SmokePuffs.FILL_BUDGET);
                    System.out.println("TRAIL RAID " + got);
                    assertTrue(fill <= SmokePuffs.FILL_BUDGET + 1e-9, got);
                    if (ribbon) {
                        assertEquals(0, kinds[2], "no billows: " + got);
                        assertTrue(kinds[1] > 0, got);
                        if (seconds == 15) assertTrue(kinds[0] <= Math.max(puffQuads[0], 1) * 1.05, "no more quads than billow trails: " + got);
                    } else if (seconds == 15) puffQuads[0] = kinds[0];
                }
            }
        } finally {
            RibbonNoise.trails = was;
            SmokePuffs.resetBudget();
            FlightTracks.reset();
            FarFlightView.reset();
            FarFlightView.air = before;
        }
    }

    private static FarView view() {
        Vec3 eye = new Vec3(-200, 80, 300), aim = new Vec3(0, 130, -900);
        Vector3f f = aim.subtract(eye).toVector3f().normalize(), left = new Vector3f(0, 1, 0).cross(f, new Vector3f()).normalize();
        Vector3f up = f.cross(left, new Vector3f()).normalize();
        return new FarView(eye, f, left, up, 0, 1000, 2 * Math.tan(Math.toRadians(35)) / 360, Math.toRadians(55), 1, 1, new Vector3f(1, 1, 1), 8000,
                192, 192, 0, Sight.Air.at(0, 20000));
    }

    /** The frame's real quads: count by texture mode, then free their memory. */
    private static final class Frame {
        final FxQuads buffer = new FxQuads();
        final FarSprites sprites = new FarSprites();

        Frame(FarView view) {
            buffer.begin(view.left(), view.up());
            sprites.begin(view, buffer, null);
        }

        /** All quads, noisy strips, baked billows. */
        int[] kinds() throws Exception {
            var field = FxQuads.class.getDeclaredField("stage");
            field.setAccessible(true);
            long data = field.getLong(buffer);
            int n = buffer.size(), strips = 0, billows = 0;
            try {
                for (int q = 0; q < n; q++) {
                    int kind = MemoryUtil.memGetByte(data + q * 4L * FxQuads.VERTEX + 33);
                    if (kind == FxQuads.RIBBON) strips++;
                    else if (kind < 0) billows++;
                }
            } finally {
                if (data != 0) MemoryUtil.nmemFree(data);
                field.setLong(buffer, 0);
                var out = FxQuads.class.getDeclaredField("out");
                out.setAccessible(true);
                ((com.mojang.blaze3d.vertex.ByteBufferBuilder) out.get(buffer)).close();
            }
            return new int[]{n, strips, billows};
        }
    }
}
