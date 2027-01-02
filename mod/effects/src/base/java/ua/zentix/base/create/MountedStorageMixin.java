package ua.zentix.base.create;

import com.google.common.collect.ImmutableMap;
import com.simibubi.create.api.contraption.storage.SyncedMountedStorage;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorageWrapper;
import com.simibubi.create.api.contraption.storage.item.MountedItemStorage;
import com.simibubi.create.content.contraptions.MountedStorageManager;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.items.IItemHandlerModifiable;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** The storage of a machine is put together once and has no way to lose a part: things would be put into a chest that is gone. */
@Mixin(value = MountedStorageManager.class, remap = false)
abstract class MountedStorageMixin implements CreateParts.Goods {
    @Shadow private Map<BlockPos, MountedItemStorage> itemsBuilder;
    @Shadow private Map<BlockPos, MountedFluidStorage> fluidsBuilder;
    @Shadow private Map<BlockPos, SyncedMountedStorage> syncedItemsBuilder;
    @Shadow private Map<BlockPos, SyncedMountedStorage> syncedFluidsBuilder;
    @Shadow private List<IItemHandlerModifiable> externalHandlers;

    @Shadow
    protected abstract void reset();

    @Shadow
    public abstract void initialize();

    @Shadow
    public abstract void attachExternal(IItemHandlerModifiable more);

    @Shadow
    public abstract ImmutableMap<BlockPos, MountedItemStorage> getAllItemStorages();

    @Shadow
    public abstract MountedFluidStorageWrapper getFluids();

    @Override
    public void zentix$without(Set<BlockPos> gone, Map<BlockPos, MountedFluidStorage> tanks) {
        Map<BlockPos, MountedItemStorage> items = new HashMap<>(getAllItemStorages());
        Map<BlockPos, MountedFluidStorage> fluids = new HashMap<>(getFluids().storages);
        if (!items.keySet().removeAll(gone) & !fluids.keySet().removeAll(gone) && tanks.isEmpty()) return;
        fluids.putAll(tanks);
        List<IItemHandlerModifiable> external = externalHandlers;
        reset();
        items.forEach((p, s) -> {
            itemsBuilder.put(p, s);
            if (s instanceof SyncedMountedStorage y) syncedItemsBuilder.put(p, y);
        });
        fluids.forEach((p, s) -> {
            fluidsBuilder.put(p, s);
            if (s instanceof SyncedMountedStorage y) syncedFluidsBuilder.put(p, y);
        });
        initialize();
        external.forEach(this::attachExternal);
    }
}
