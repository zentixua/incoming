package ua.zentix.incoming.entity;

import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What the server sends the strike clatter ({@link S2C.Clatter}): which pieces sound and as what, and the mass that lands.
 */
class ClatterSourcesTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    /**
     * A weapon part lands as metal, a hit craft's chip as a single piece; the crater's own clods and chips stay silent, because
     * the client sounds their fall with the whole crater's ejecta (one model for one fall).
     */
    @Test
    void cratersOwnClodsAreSoundedOnceByTheEjectaFall() {
        assertEquals(S2C.Clatter.METAL, DebrisEntity.landingKind(false, true));
        assertEquals(S2C.Clatter.METAL, DebrisEntity.landingKind(true, true));
        assertEquals(S2C.Clatter.LANDING, DebrisEntity.landingKind(false, false));
        assertEquals(-1, DebrisEntity.landingKind(true, false));
    }

    /** A spent booster lands empty: the jettisoned mass less the propellant it burned (Shahed 10 kg, missile ~134 kg case). */
    @Test
    void spentBoosterLandsWithItsCaseOnly() {
        assertEquals(WeaponSpec.DRONE_BOOSTER.jettison() - WeaponSpec.DRONE_BOOSTER.propellant(), SpentBoosterEntity.caseMass(WeaponSpec.DRONE_BOOSTER), 1e-9);
        assertEquals(10, SpentBoosterEntity.caseMass(WeaponSpec.DRONE_BOOSTER), 0.5);
        assertEquals(134, SpentBoosterEntity.caseMass(WeaponSpec.MISSILE_BOOSTER), 2);
    }

}
