package ua.zentix.incoming.warhead;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.render.WeaponModels;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.strike.WeaponType;

import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Debris by law: kept clods by crater volume, thrown parts by charge energy, wrecks as the weapon's own model parts. */
class DebrisLawTest {
    /** Kept clods follow the crater: a Lancet or a Grad keeps none, a Shahed one, a Tomahawk two (a 1.3 m³ and a 4 m³ crater). */
    @Test
    void keptClodsFollowTheCrater() {
        assertEquals(0, DebrisSpawner.boulders(3, CraterModel.Soil.DRY));
        assertEquals(0, DebrisSpawner.boulders(6.4, CraterModel.Soil.DRY));
        assertEquals(1, DebrisSpawner.boulders(50, CraterModel.Soil.DRY));
        assertEquals(2, DebrisSpawner.boulders(150, CraterModel.Soil.DRY));
        assertTrue(DebrisSpawner.boulders(2423, CraterModel.Soil.DRY) <= 40, "even a bunker-buster's surface crater stays within reason");
    }

    /** Clods leave by the Housen law: no slower than the rim speed, faster from nearer the centre, from inside the crater. */
    @Test
    void clodsLeaveByTheHousenLaw() {
        double r = CraterModel.chargeRadius(50, CraterModel.Soil.DRY);
        Random random = new Random(7);
        double[] p = new double[4];
        for (int i = 0; i < 200; i++) {
            EjectaLaw.piece(r, random::nextDouble, p);
            double v = Math.hypot(p[1], p[2]);
            assertTrue(p[0] >= EjectaLaw.FROM * r - 1e-9 && p[0] <= r + 1e-9);
            assertTrue(v >= EjectaLaw.rim(r) - 1e-9 && v <= EjectaLaw.speed(r, 0) + 1e-9);
        }
        assertTrue(EjectaLaw.speed(r, 0.1) > EjectaLaw.speed(r, 0.9));
    }

    /** A part is thrown by its share of the charge's energy: a Lancet's charge barely moves a 10 kg body, a Shahed throws its engine. */
    @Test
    void survivorsAreThrownByTheCharge() {
        var r = net.minecraft.util.RandomSource.create(3);
        double lancet = DebrisSpawner.thrown(3, WreckPart.LOITER_BODY.kg, r).length() * 20;
        double shahed = DebrisSpawner.thrown(50, WreckPart.DRONE_PROP.kg, r).length() * 20;
        assertTrue(lancet < 20 && shahed > 30 && shahed <= DebrisSpawner.PART_MAX_SPEED + 1e-9, "Lancet body " + lancet + ", Shahed engine " + shahed);
    }

    /** A shot-down projectile falls as its own model parts; the B-2 and its bomb share a weapon but not their parts. */
    @Test
    void wrecksAreTheWeaponsOwnParts() {
        assertEquals(List.of(WreckPart.DRONE_BODY, WreckPart.DRONE_PROP), WreckPart.of(WeaponType.DRONE, false, false));
        assertTrue(WreckPart.of(WeaponType.DRONE, true, false).contains(WreckPart.DRONE_BOOSTER));
        assertTrue(WreckPart.of(WeaponType.BUNKER, false, false).stream().allMatch(p -> p.name().startsWith("BOMBER")));
        assertEquals(List.of(WreckPart.BOMB_BODY), WreckPart.of(WeaponType.BUNKER, false, true));
        assertFalse(WreckPart.survivors(WeaponType.LOITER).contains(WreckPart.LOITER_BODY), "the Lancet's own blast destroys its body");
    }

    /** Every part is drawn by the weapon model of the same name (the client renders it at real size), and its half-size is that model's. */
    @Test
    void everyPartHasItsMesh() throws java.io.IOException {
        for (WreckPart p : WreckPart.values()) {
            WeaponModels.Mesh mesh = WeaponModels.Mesh.valueOf(p.name());
            double[] lo = {1e9, 1e9, 1e9}, hi = {-1e9, -1e9, -1e9};
            try (var in = DebrisLawTest.class.getResourceAsStream("/assets/incoming/models/weapon/" + mesh.file + ".obj")) {
                for (String line : new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8).split("\n")) {
                    if (!line.startsWith("v ")) continue;
                    String[] v = line.trim().split("\\s+");
                    for (int a = 0; a < 3; a++) {
                        lo[a] = Math.min(lo[a], Double.parseDouble(v[a + 1]));
                        hi[a] = Math.max(hi[a], Double.parseDouble(v[a + 1]));
                    }
                }
            }
            double half = Math.max(hi[0] - lo[0], Math.max(hi[1] - lo[1], hi[2] - lo[2])) / 2;
            assertEquals(half, p.half, 0.05 * half, p + " half-size against its model");
        }
    }

    /** A burning part burns its fuel at a pool's rate over its face: a Shahed's 22.5 kg airframe minutes, a soaked engine about a minute. */
    @Test
    void burningPartsBurnOut() {
        double body = WreckPart.DRONE_BODY.burnTicks(22.5) / 20.0;
        double engine = WreckPart.DRONE_PROP.burnTicks(DebrisSpawner.SOAKED_KG) / 20.0;
        assertTrue(body > 120 && body < 600, "Shahed airframe " + body + " s");
        assertTrue(engine > 20 && engine < 150, "engine " + engine + " s");
    }
}
