package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.LaunchCloud;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.SmokePreparation;
import ua.zentix.incoming.util.Stability;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

/**
 * {@code LAUNCH_COST=1}: CPU of a 40-rocket Grad salvo's launch clouds (launch-report): the client tick (feeds at 20/s, a
 * rocket every 10 ticks, one settle a tick) and the frame (preparation, emit and the puff plan at 60/s, eye 260 m and 75 m),
 * median and 95th percentile of 5 repeats. Self-contained, so the same file runs on the base tree.
 */
class LaunchCostProbe {
    @Test
    void cost() {
        Assumptions.assumeTrue(SmokeJitterTest.env("LAUNCH_COST") != null);
        var motor = ua.zentix.incoming.client.ClientWeaponSpec.of(ua.zentix.incoming.strike.WeaponType.ROCKET).airframe(false).far()
                .stage(ua.zentix.incoming.entity.FlightPhase.BOOST).motor();
        CloudModel.Air air = new CloudModel.Air(Stability.STANDARD_N, 3, 1, 0.15, (int) Stability.D, 0.5);
        for (int rep = 0; rep < 5; rep++) {
            // client ticks: rocket i leaves its tube at tick 10·i, fed while its jet is on the ground, then settled one cloud a tick
            List<LaunchCloud> clouds = new ArrayList<>();
            long[] tick = new long[460];
            double sin = Math.sqrt(0.5), cos = Math.sqrt(0.5);
            for (int k = 0; k < tick.length; k++) {
                long t0 = System.nanoTime();
                double now = k / 20.0;
                if (k % 10 == 0 && k / 10 < 40) clouds.add(new LaunchCloud(air, 0, 1, 0.6f, 0.53f, 0.45f, now));
                for (int i = 0; i < clouds.size(); i++) {
                    double age = now - i * 0.5;
                    if (age < 0 || age > 1.9) continue;
                    double d = 150 * age * age;
                    clouds.get(i).feed(motor, 0.05, now, d * cos, 2.5 + d * sin, 0.15 * (i % 8), -cos, -sin, 0);
                }
                LaunchCloud.settle(clouds, Double.POSITIVE_INFINITY);
                tick[k] = System.nanoTime() - t0;
            }
            while (LaunchCloud.settle(clouds, Double.POSITIVE_INFINITY) != null) {}
            // frames at salvo end + 3 s and + 40 s; times relative: the clouds were born at 0.5 s steps from 0
            for (double at : new double[]{22.5, 60}) for (SmokeJitterTest.Camera cam : new SmokeJitterTest.Camera[]{SmokeJitterTest.Camera.STILL, SmokeJitterTest.Camera.CLOSE}) {
                SmokePreparation prep = new SmokePreparation();
                SmokePuffs.resetBudget();
                FarFlightView.reset();
                long[] frame = new long[240];
                List<SmokeGrid.Source> sources = new ArrayList<>(clouds);
                for (int f = -30; f < frame.length; f++) {
                    double seconds = at + f / 60.0;
                    FarView view = SmokeJitterTest.view(cam, Math.max(f, 0));
                    SmokeJitterTest.Frames out = new SmokeJitterTest.Frames(view);
                    long t0 = System.nanoTime();
                    FarFlightView.budget();
                    Vec3 e = view.camera();
                    ua.zentix.incoming.client.fx.smoke.PreparationAccess.draw(prep, sources, seconds, e.x, e.y, e.z, b -> true,
                            (s, t) -> SmokePuffs.sink(view, out, s, t), System::nanoTime);
                    SmokePuffs.flush();
                    if (f >= 0) frame[f] = System.nanoTime() - t0;
                }
                FarFlightView.reset();
                System.out.printf(Locale.ROOT, "LAUNCHCOST rep %d frame at %.1f s %s: median %.3f ms p95 %.3f ms%n", rep, at, cam, ms(frame, 0.5), ms(frame, 0.95));
            }
            System.out.printf(Locale.ROOT, "LAUNCHCOST rep %d tick: median %.3f ms p95 %.3f ms max %.3f ms sum %.1f ms%n", rep, ms(tick, 0.5), ms(tick, 0.95),
                    ms(tick, 1), Arrays.stream(tick).sum() / 1e6);
        }
    }

    private static double ms(long[] v, double q) {
        long[] s = v.clone();
        Arrays.sort(s);
        return s[Math.min(s.length - 1, (int) (q * s.length))] / 1e6;
    }
}
