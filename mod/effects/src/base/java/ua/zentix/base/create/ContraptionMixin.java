package ua.zentix.base.create;

import com.google.common.collect.Multimap;
import com.simibubi.create.content.contraptions.Contraption;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ua.zentix.base.inside.CreateParts;

/** A tank that has lost a block is no more one thing with it: left in this list, the block ends the game when the machine is laid down. */
@Mixin(value = Contraption.class, remap = false)
abstract class ContraptionMixin implements CreateParts.Blocks {
    @Shadow protected Multimap<BlockPos, StructureBlockInfo> capturedMultiblocks;
    @Shadow protected Map<BlockPos, CompoundTag> updateTags;

    @Override
    public Multimap<BlockPos, StructureBlockInfo> zentix$parts() {
        return capturedMultiblocks;
    }

    @Override
    public Map<BlockPos, CompoundTag> zentix$tags() {
        return updateTags;
    }
}
