package ua.zentix.base.inside;

import com.google.common.collect.Multimap;
import com.simibubi.create.api.contraption.storage.fluid.MountedFluidStorage;
import com.simibubi.create.content.contraptions.StructureTransform;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import org.jetbrains.annotations.Nullable;

/** What Create's contraptions have for themselves alone and do not give, asked through the hooks of {@link CreateHooks}: for {@code Contraptions}. */
public final class CreateParts {
    private CreateParts() {}

    public interface Blocks {
        /** Tanks and vaults of several blocks, by the one that leads them. */
        Multimap<BlockPos, StructureBlockInfo> zentix$parts();

        /** What a player who comes later is told of the blocks' insides. */
        Map<BlockPos, CompoundTag> zentix$tags();
    }

    public interface Sails {
        void zentix$sails(int left);
    }

    public interface Goods {
        /** What these blocks kept is no more the machine's. What is left stays the same storage: a player may have it open. {@code tanks}: what a tank that was cut holds now, block by block. */
        void zentix$without(Set<BlockPos> gone, Map<BlockPos, MountedFluidStorage> tanks);
    }

    public interface Moved {
        /** How its blocks lie when it is laid down. */
        StructureTransform zentix$laid();
    }

    public interface Written {
        void zentix$writes(Entity as);
    }

    public interface Joined {
        void zentix$lets();
    }

    public interface Coupled {
        /** Looks for its carriage anew, by the train and number it has now. */
        void zentix$leaves();
    }

    public interface Runs {
        /** What it can run against is looked for anew. */
        void zentix$looks();
    }

    public interface Led {
        /** What moves it: a bearing, a pulley, a piston; null: it is not in memory, or no more. */
        @Nullable BlockEntity zentix$by();
    }
}
