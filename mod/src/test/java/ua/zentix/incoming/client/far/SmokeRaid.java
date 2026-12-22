package ua.zentix.incoming.client.far;

import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ThinSmoke;

import java.util.ArrayList;
import java.util.List;

/**
 * A heavy frame of strips for the ribbon planner's checks: the smoke of 100 crater fires by Vogel's sunflower in a circle of 120 m,
 * 1.5 s apart, 35 s after the last, wind 4 m/s. The game's own fires are the matter engine's; here their plumes are only a
 * load of long, wide, overlapping strips.
 */
final class SmokeRaid {
    private static final double WIND = 4, REACH = 400;

    private SmokeRaid() {}

    /** One crater's smoke as ten strips, as long as it has burned: rises over 60 m, widens from 1 to 22 m, depth across 3 to 0.6. */
    private record Fire(double x, double z, double born, long seed) implements ThinSmoke.Source {
        @Override
        public boolean draw(double seconds, ThinSmoke.Strips out) {
            double ride = WIND * (seconds - born), far = Math.min(REACH, ride);
            for (int k = 0; k < 10; k++) {
                double a = far * k * k / 100, b = far * (k + 1) * (k + 1) / 100;
                out.strip(x + a, rise(a), z, 1 + 0.054 * a, soot(a), 0, x + b, rise(b), z, 1 + 0.054 * b, soot(b), 0, 1, 1, 1, ride - a, ride - b, a / WIND, b / WIND);
            }
            return true;
        }

        private static double rise(double x) {
            return 60 * Math.cbrt(x * x / (REACH * REACH));
        }

        /** Soot a metre, kg: a depth of 3 across the first metre-wide end, thinning with the width. */
        private static double soot(double x) {
            return 3 * Math.sqrt(2 * Math.PI) / CloudModel.SOOT_K * Math.sqrt(1 + 0.054 * x);
        }

        @Override
        public boolean ended() {
            return false;
        }
    }

    static List<ThinSmoke.Source> raid(double now) {
        List<ThinSmoke.Source> out = new ArrayList<>();
        double golden = Math.PI * (3 - Math.sqrt(5));
        for (int i = 0; i < 100; i++) {
            double r = 120 * Math.sqrt((i + 0.5) / 100), a = i * golden;
            out.add(new Fire(r * Math.cos(a), r * Math.sin(a), now - 35 - 1.5 * (99 - i), 5000L + i));
        }
        return out;
    }

    /** Stand cameras (tools/stand/scenes.json): outside, 200 m away and 30 m up; from the edge, 120 m and 10 m; inside, in the middle, 4 m. */
    static final Vec3[] EYES = {new Vec3(-200, 30, 0), new Vec3(0, 10, -120), new Vec3(0, 4, 0)};
    static final Vec3[] AIMS = {new Vec3(0, 15, 0), new Vec3(0, 10, 0), new Vec3(100, 20, 0)};
    static final String[] NAMES = {"outside", "from the edge", "inside"};

    static FarView view(int camera) {
        Vec3 e = EYES[camera], a = AIMS[camera];
        return LayerScreen.view(e, new Vector3f((float) (a.x - e.x), (float) (a.y - e.y), (float) (a.z - e.z)));
    }
}
