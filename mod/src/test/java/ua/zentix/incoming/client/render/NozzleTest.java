package ua.zentix.incoming.client.render;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.ClientWeaponSpec;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.strike.WeaponType;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A nozzle is hot only while its engine burns: dark on the rack, after burnout and on a wreck. */
class NozzleTest {
    private static boolean hot(WeaponType weapon, FlightPhase phase) {
        return ClientWeaponSpec.of(weapon).airframe(false).far().burns(phase);
    }

    @Test
    void theNozzleIsHotOnlyWhileItsEngineBurns() {
        for (WeaponType w : WeaponType.values()) assertFalse(hot(w, FlightPhase.READY), w + " on its rack or pad");
        assertTrue(hot(WeaponType.ROCKET, FlightPhase.BOOST), "a Grad rocket burning");
        assertFalse(hot(WeaponType.ROCKET, FlightPhase.CRUISE), "a Grad rocket after burnout");
        assertFalse(hot(WeaponType.ROCKET, FlightPhase.TERMINAL), "a Grad rocket coming down");
        assertTrue(hot(WeaponType.NUKE, FlightPhase.BOOST), "an ICBM rising");
        for (WeaponType w : new WeaponType[] {WeaponType.SHAHED_238, WeaponType.MISSILE, WeaponType.KH_101}) assertTrue(hot(w, FlightPhase.CRUISE), w + " in cruise");
        assertFalse(ClientWeaponSpec.INTERCEPTOR.far().burns(FlightPhase.READY), "a SAM missile thrown out of its canister");
        assertTrue(ClientWeaponSpec.INTERCEPTOR.far().burns(FlightPhase.BOOST), "a SAM missile burning");
    }

    /** What is drawn whatever the engine does, and what a wreck is made of, has no face lit by itself. */
    @Test
    void nothingElseOfAModelShinesByItself() throws IOException {
        int hot = 0;
        for (WeaponModels.Mesh m : WeaponModels.Mesh.values()) {
            boolean shines;
            try (var in = NozzleTest.class.getResourceAsStream("/assets/incoming/models/weapon/" + m.file + ".obj")) {
                shines = new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("usemtl glow");
            }
            assertEquals(m.name().endsWith("_GLOW"), shines, m.file);
            if (shines) hot++;
        }
        assertEquals(6, hot);
        for (WreckPart p : WreckPart.values()) assertFalse(p.name().endsWith("_GLOW"), p.name());
    }
}
