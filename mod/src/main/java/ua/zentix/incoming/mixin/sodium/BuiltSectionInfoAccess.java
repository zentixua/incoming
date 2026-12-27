package ua.zentix.incoming.mixin.sodium;

import net.caffeinemc.mods.sodium.client.render.chunk.data.BuiltSectionInfo;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

/** A section built before the wave gets the block entities that are there when it is shown ({@code client/sodium/SectionsAhead}). */
@Mixin(value = BuiltSectionInfo.class, remap = false)
public interface BuiltSectionInfoAccess {
    @Mutable
    @Accessor("globalBlockEntities")
    void incoming$global(BlockEntity[] all);

    @Mutable
    @Accessor("culledBlockEntities")
    void incoming$culled(BlockEntity[] all);

    @Mutable
    @Accessor("flags")
    void incoming$flags(int flags);
}
