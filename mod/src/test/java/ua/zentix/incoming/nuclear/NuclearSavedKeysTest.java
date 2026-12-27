package ua.zentix.incoming.nuclear;

import net.minecraft.SharedConstants;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Worlds saved by 3.14.0 to 3.15.x hold a {@code materials} list (dust-material maps): the rest of the data still loads. */
class NuclearSavedKeysTest {
    @BeforeAll
    static void boot() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void aWorldWithMaterialMapsLoads() {
        NuclearEvents events = new NuclearEvents();
        Vec3 target = new Vec3(0.5, 64, 0.5);
        events.schedule(new NuclearEvents.ScheduledStrike(events.nextId(), target, 15, false, 0, 1800, target, Optional.empty(), false));
        CompoundTag saved = events.save(new CompoundTag(), RegistryAccess.EMPTY);
        CompoundTag entry = new CompoundTag();
        entry.putInt("source", 1);
        entry.putByteArray("map", new byte[]{1, 7, 0});
        ListTag materials = new ListTag();
        materials.add(entry);
        saved.put("materials", materials);

        NuclearEvents loaded = NuclearEvents.load(saved, RegistryAccess.EMPTY);

        assertEquals(events.scheduled(), loaded.scheduled());
        assertEquals(2, loaded.nextId());
    }
}
