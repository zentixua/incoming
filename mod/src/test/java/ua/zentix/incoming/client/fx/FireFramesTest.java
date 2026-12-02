package ua.zentix.incoming.client.fx;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxAtlasAccess;
import ua.zentix.incoming.client.fx.plume.Flame;
import ua.zentix.incoming.client.fx.plume.FlameModel;
import ua.zentix.incoming.defense.InterceptorSpec;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.strike.WeaponType;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Fire and flash as baked animation: start bursts sized by the motor model, product sparks and fuel drops by their laws, flame frames shipped. */
class FireFramesTest {
    private static Flame boost(WeaponType w) {
        return ClientWeaponSpec.of(w).airframe(false).far().stage(FlightPhase.BOOST).flame(64, 63);
    }

    /** A motor's start burst is half its afterburning flame (Shahed booster ~1.3 m ball, Grad and Tomahawk ~3 m, SAM ~4 m), never a fixed sprite size. */
    @Test
    void startBurstFollowsTheMotor() {
        for (WeaponType w : new WeaponType[]{WeaponType.DRONE, WeaponType.MISSILE, WeaponType.ROCKET}) {
            Flame f = boost(w);
            assertNotNull(f, w + " boost motor");
            assertEquals(0.5 * f.flame(), Exhaust.burstRadius(f, 1), 1e-9, w.name());
            assertTrue(Exhaust.burstRadius(f, 1) > 0.5 && Exhaust.burstRadius(f, 1) < 5, w + ": " + Exhaust.burstRadius(f, 1));
        }
        assertTrue(Exhaust.burstRadius(boost(WeaponType.MISSILE), 1) > Exhaust.burstRadius(boost(WeaponType.DRONE), 1), "the bigger motor bursts bigger");
        Flame sam = FlameModel.at(ClientWeaponSpec.SAM_BOOST, 1);
        assertTrue(Exhaust.burstRadius(sam, 1) > 1 && Exhaust.burstRadius(sam, 1) < 6, "SAM " + Exhaust.burstRadius(sam, 1));
        // the rail exit is half the start burst
        assertEquals(0.5 * Exhaust.burstRadius(boost(WeaponType.ROCKET), 1), Exhaust.burstRadius(boost(WeaponType.ROCKET), 0.5), 1e-9);
    }

    /** Product sparks scale with the charge's fireball surface (W^⅔): a 3 kg Lancet throws far fewer than a 50 kg Shahed. */
    @Test
    void sparksFollowTheCharge() {
        assertEquals(70, Explosions.sparks(50));
        assertEquals(11, Explosions.sparks(3));
        assertEquals(18, Explosions.sparks(6.4));
        assertEquals(0, Explosions.sparks(0));
        for (double w = 1; w < 2000; w *= 1.5) assertTrue(Explosions.sparks(w * 1.5) >= Explosions.sparks(w));
    }

    /** Burning fuel drops only where the tank held fuel (a Grad or Lancet hit throws none), by the fuel ball's surface. */
    @Test
    void fuelDropsOnlyFromFuel() {
        assertEquals(0, BlastEffects.fuelDrops(0));
        assertEquals(30, BlastEffects.fuelDrops(22.5));
        assertTrue(BlastEffects.fuelDrops(206) > BlastEffects.fuelDrops(22.5));
        assertEquals(0, BlastSource.of(WeaponType.ROCKET, false).fuelKg(), 0, "the Grad's motor burnt out: no fuel at impact");
    }

    /** The flame loop ships whole: every frame and motion map at its slot size, and flame.json as the atlas parses it. */
    @Test
    void flameFramesAreShipped() throws IOException {
        for (int i = 0; i < FxAtlas.FLAME_FRAMES; i++) {
            assertEquals(FxAtlas.FLAME_SIZE, image(String.format(Locale.ROOT, "flame_%02d.png", i)).getWidth());
            assertEquals(FxAtlas.FLAME_FLOW_SIZE, image(String.format(Locale.ROOT, "flamev_%02d.png", i)).getWidth());
        }
        try (InputStream in = FireFramesTest.class.getResourceAsStream("/assets/incoming/textures/fx/particle/flame.json")) {
            assertNotNull(in);
            var data = FxAtlasAccess.parseFlame(new InputStreamReader(in, StandardCharsets.UTF_8));
            assertTrue(data[0] > 10 && data[0] < 120, "simulation fps " + data[0]);
            assertTrue(data[1] > 0.4 && data[1] < 1.5, "frame half per flame height " + data[1]);
        }
    }

    /** No static flame sprite and no procedural ball remain: fire and flash bursts are baked animation only. */
    @Test
    void noStaticFireSprites() throws IOException {
        Path dir = Path.of("src/main/resources/assets/incoming/textures/fx/particle");
        try (var files = Files.list(dir)) {
            assertFalse(files.map(p -> p.getFileName().toString()).anyMatch(n -> n.matches("(fire|ball)_\\d\\d\\.png|ball\\.json")));
        }
    }

    private static BufferedImage image(String name) throws IOException {
        try (InputStream in = FireFramesTest.class.getResourceAsStream("/assets/incoming/textures/fx/particle/" + name)) {
            assertNotNull(in, name);
            return ImageIO.read(in);
        }
    }

    /** The SAM's start burst plays at ignition, 30 m up after the cold ejection, never at the canister or during the unpowered rise. */
    @Test
    void samBurstsAtIgnitionNotInTheCanister() {
        InterceptorSpec spec = InterceptorSpec.SAM;
        for (int age = 0; age < spec.ejectTicks(); age++) assertTrue(!Exhaust.igniting(spec.litAge(age)), "burst at age " + age + " before ignition");
        assertTrue(Exhaust.igniting(spec.litAge(spec.ejectTicks())), "no burst at ignition");
        assertTrue(Exhaust.PUFF_TICKS < spec.ejectTicks(), "the canister puff is the launch, not the ignition");
    }
}
