package ua.zentix.incoming.strike;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.GameRegistries;
import ua.zentix.incoming.TestFlightScale;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The map asks for the time of every weapon it offers: each has an answer, from a launcher and from afar, straight and by a route. */
class FlightTimeTest {
    private static final Vec3 FROM = new Vec3(0, 64, 0), AIM = new Vec3(700, 64, 300);

    /** The laws of the Lancet and the B-2 stand on their entities, whose class asks for the registries. */
    @BeforeAll
    static void bootstrap() {
        GameRegistries.start();
    }

    @BeforeEach
    void config() {
        TestFlightScale.set(1);
    }

    @AfterEach
    void unload() {
        TestFlightScale.unload();
    }

    @Test
    void everyWeaponHasATime() {
        for (WeaponType w : WeaponType.values()) {
            if (w.spec().launch() == WeaponSpec.Launch.ICBM) continue;
            for (boolean launcher : new boolean[]{true, false}) {
                for (Waypoints via : List.of(Waypoints.NONE, new Waypoints(List.of(new Vec3(300, 0, -200))))) {
                    int t = FlightTime.ticks(w, FROM, AIM, 30, via, launcher, false);
                    assertTrue(t > 20 && t < 20 * 600, w + ", launcher " + launcher + ", " + via + ": " + t);
                }
            }
        }
    }
}
