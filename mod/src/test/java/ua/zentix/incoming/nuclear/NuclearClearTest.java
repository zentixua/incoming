package ua.zentix.incoming.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An operator's clear ({@link NuclearEvents#clear}) ends the aftermath but keeps what the blast already did: every burst
 * detonation, active or past, stays as {@link NuclearEvents.Cleared} at the clear's tick, with its unfinished crater, over
 * a save and a second clear; a live one keeps lighting its ruins' fires, a past one (fires long out) does not; scheduled
 * strikes, fallout sources and ground fields go.
 */
class NuclearClearTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    private static Detonation surface(int id, long gameTime) {
        return new Detonation(id, new Vec3(0.5, 64, 0.5), 64, 300, true, gameTime, 0f, 6.7f, 20_000, 7, 1f, true, 0.35f);
    }

    private static NuclearEvents readBack(NuclearEvents events) {
        return NuclearEvents.load(events.save(new CompoundTag(), RegistryAccess.EMPTY), RegistryAccess.EMPTY);
    }

    @Test
    void clearKeepsBurstDetonationsForTheirRuins() {
        NuclearEvents events = new NuclearEvents();
        Detonation old = surface(events.nextId(), 0), fresh = surface(events.nextId(), 1000);
        events.add(old, 0, 0);
        events.prune(x -> x == old ? NuclearEvents.FORGET_AFTER_S + 1 : 0, x -> true);
        events.add(fresh, 1000, 0);
        events.craterProgress(fresh.id(), 5, false);
        events.craterGround(fresh.id(), new double[]{0, 0, 63});
        assertTrue(events.past().contains(old) && events.groundFields().contains(old) && events.detonations().contains(fresh));

        assertEquals(1, events.clear(1200));
        assertTrue(events.detonations().isEmpty() && events.past().isEmpty() && events.groundFields().isEmpty()
                && events.falloutSources().isEmpty(), "the aftermath goes");
        NuclearEvents back = readBack(events);
        for (NuclearEvents e : List.of(events, back)) {
            assertEquals(new NuclearEvents.Cleared(old, 1200, false), e.cleared(old.id()));
            assertEquals(new NuclearEvents.Cleared(fresh, 1200, true), e.cleared(fresh.id()));
            assertEquals(5, e.craters().get(fresh.id()), "the unfinished crater stays");
            assertArrayEquals(new double[]{0, 0, 63}, e.craterGround(fresh.id()));
        }

        // a later clear does not move the cut: the wave was stopped at the first one
        back.clear(5000);
        assertEquals(1200, back.cleared(fresh.id()).until());
        // the crater stays until dug, also when the world forgets old detonations
        back.prune(x -> NuclearEvents.FORGET_AFTER_S + 1, x -> false);
        assertNotNull(back.craters().get(fresh.id()));
        back.craterProgress(fresh.id(), 9, true);
        assertNull(back.craterGround(fresh.id()));

        back.resetForTest();
        assertTrue(back.cleared().isEmpty() && back.craters().isEmpty());
    }
}
