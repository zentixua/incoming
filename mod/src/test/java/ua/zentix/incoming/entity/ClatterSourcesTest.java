package ua.zentix.incoming.entity;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.world.StrikeSupport;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What the server sends the strike clatter ({@link S2C.Clatter}, {@link S2C.Collapse#fall}): which pieces sound and as what,
 * the mass that lands, how far a collapsed block falls.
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

    /**
     * A collapsed block falls through what the strike removed, what the plan drops and free cells, to the top of the first that
     * stays: a storey's slab over a removed floor falls the storey, not 0.
     */
    @Test
    void aCollapsedBlockFallsToWhatStays() {
        // column x = z = 0: ground at y 0..63, storey floor at 64 (removed by the strike), room 65..66 (air), slab at 67
        LongOpenHashSet gone = new LongOpenHashSet();
        gone.add(BlockPos.asLong(0, 64, 0));
        java.util.function.LongPredicate open = q -> gone.contains(q) || BlockPos.getY(q) > 63 && BlockPos.getY(q) < 67;
        assertEquals(3, StrikeSupport.fall(0, 67, 0, -64, open), "slab falls through the room and the removed floor onto the ground");
        assertEquals(0, StrikeSupport.fall(0, 64, 0, -64, q -> false), "resting on a standing block: no fall");
        assertEquals(10, StrikeSupport.fall(0, 0, 0, -10, q -> true), "nothing below: down to the world's bottom");
    }
}
