package ua.zentix.base.create;

import com.simibubi.create.content.contraptions.actors.psi.PortableStorageInterfaceBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** An interface that is joined to a machine holds on to the storage it had then, a chest that is gone with it: let go, the machine joins it again in its next tick. */
@Mixin(value = PortableStorageInterfaceBlockEntity.class, remap = false)
abstract class StorageInterfaceMixin implements CreateParts.Joined {
    @Shadow
    protected abstract void stopTransferring();

    @Override
    public void zentix$lets() {
        stopTransferring();
    }
}
