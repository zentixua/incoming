package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.plume.Motor;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;

/** {@code LAUNCH_PROBE=1}: launch cloud matter, size, optical depth and life per weapon (one launch). */
class LaunchProbeTest {
    record Kind(WeaponType w, double deg, double h0, double accel, double burn) {}

    static LaunchCloud launch(Kind k, double loose) {
        Motor m = ClientWeaponSpec.of(k.w).airframe(false).far().stage(FlightPhase.BOOST).motor();
        double s0 = SmokeGrid.seconds(0), sin = Math.sin(Math.toRadians(k.deg)), cos = Math.cos(Math.toRadians(k.deg));
        LaunchCloud c = new LaunchCloud(CloudModel.Air.STANDARD, 64, loose, 0.6f, 0.53f, 0.45f, s0);
        for (double t = 0; t < k.burn; t += 0.05) {
            double s = 0.5 * k.accel * t * t;
            if (!c.feed(m, 0.05, s0 + t, s * cos, 64 + k.h0 + s * sin, 0, -cos, -sin, 0) && t > 0.2) break;
        }
        LaunchCloud.settle(java.util.List.of(c), Double.POSITIVE_INFINITY);
        return c;
    }

    static final Kind[] KINDS = {new Kind(WeaponType.ROCKET, 45, 2.5, 300, 1.9), new Kind(WeaponType.DRONE, 15, 2, 20, 2.5),
            new Kind(WeaponType.MISSILE, 60, 2.5, 15, 12)};

    @Test
    void probe() {
        if (System.getenv("LAUNCH_PROBE") == null) return;
        for (Kind k : KINDS) {
            LaunchCloud c = launch(k, 1);
            System.out.printf(java.util.Locale.ROOT, "%s heat %.3g J W %.2f kg lofted %.2f soot %.3f water %.3f dust %.2f kg life %.0f s V %.0f m3 r0 %.1f%n", k.w, c.heat(), c.tntEquivalent(), c.loftedShare(), c.soot(), c.water(), c.dust(), c.life(), c.stalled(), c.thermal().r0);
            for (double t : new double[]{0.5, 2, 5, 10, 20, 40, 60, 120, 300}) {
                Thermal th = c.thermal();
                System.out.printf(java.util.Locale.ROOT, "  t %5.1f  z %6.1f sh %6.1f sv %6.1f tau %8.3f drawn %8.3f | ground tau %8.3f drawn %8.3f%n", t, th.height(t), th.sigmaH(t), th.sigmaV(t), c.tau(t), c.tau(t) * c.cloudShare(t), c.groundTau(t), c.groundTau(t) * c.groundShare(t));
            }
        }
    }
}
