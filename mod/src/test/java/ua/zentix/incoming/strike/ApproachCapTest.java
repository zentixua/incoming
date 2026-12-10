package ua.zentix.incoming.strike;

import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.util.Local;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.SplittableRandom;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Approach strips of one watched missile salvo always fit the world's cap ({@link FlightTickets#approachCap}): each
 * round flies its own heading (scatter {@link SalvoData#HEADING_SCATTER}) and lane, planned as the launch plans it
 * ({@link Route#plan}, {@link Route#inLane}), and takes its strip from the aim back along its route as {@code
 * TargetAreaHold} does. A cap of two strips refused a round of a four-round salvo in about one salvo of three, and the
 * round entered the world 180–390 blocks out ({@code missileSalvoEntersWorldAtApproachEdge}).
 */
class ApproachCapTest {
    private static final WeaponSpec SPEC = WeaponSpec.MISSILE;

    @Test
    void aSalvosStripsFitTheCap() {
        int cap = FlightTickets.approachCap(SPEC);
        double leg = SPEC.airframe().visibleLeg();
        WeaponSpec.Lanes lanes = SPEC.lanes();
        double radius = SPEC.airframe().turnRadius(SPEC.airframe().cruiseSpeed());
        List<String> over = new ArrayList<>();
        int most = 0;
        for (long seed = 0; seed < 500; seed++) {
            SplittableRandom r = new SplittableRandom(seed);
            int total = seed % 5 == 0 ? 30 : 4;
            Vec3 point = new Vec3(r.nextDouble(16), 64, r.nextDouble(16));
            float yaw = (float) r.nextDouble(-180, 180);
            double away = r.nextDouble(1500, 5000), bearing = r.nextDouble(Math.PI * 2);
            Vec3 from = point.add(away * Math.cos(bearing), 0, away * Math.sin(bearing));
            double entry = Math.max(SPEC.finalLeg(), away + 150), length = r.nextDouble(away, 3 * away);
            Set<ChunkPos> all = new HashSet<>();
            for (int i = 0; i < total; i++) {
                float shotYaw = yaw + (float) r.nextDouble(-SalvoData.HEADING_SCATTER, SalvoData.HEADING_SCATTER);
                Route route = Route.plan(from, point, Local.horizontal(shotYaw), length, entry, r.nextBoolean() ? 1 : -1, radius)
                        .inLane(lanes.offset(seed, i, total), lanes.exit(), lanes.converge(), point);
                // the strip as taken: back from the aim over the route's points to the projectile
                List<Vec3> path = new ArrayList<>();
                path.add(point);
                List<Vec3> pts = route.points();
                for (int k = pts.size() - 1; k >= 0; k--) path.add(pts.get(k));
                path.add(from);
                all.addAll(FlightTickets.approach(path, leg));
            }
            int n = FlightTickets.loaded(all);
            most = Math.max(most, n);
            if (n > cap) over.add(String.format(Locale.ROOT, "seed %d, %d rounds: %d chunks", seed, total, n));
        }
        assertTrue(over.isEmpty(), over.size() + " salvos over the cap of " + cap + ":\n" + String.join("\n", over));
        // the control: the salvos load more than two strips' worth, the cap that refused their rounds
        assertTrue(most > 620, "salvos loaded at most " + most + " chunks");
    }
}
