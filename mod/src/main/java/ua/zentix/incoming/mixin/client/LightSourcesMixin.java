package ua.zentix.incoming.mixin.client;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import ua.zentix.incoming.client.SectionMarks;

/**
 * How deep the sky reaches in a column of a chunk sent again whole: looked for from the column's highest block, not from the top of
 * the chunk's highest section. The answer is the same: air above it stops no light.
 * <p>
 * Why it is ours: the wave sends a city's chunks again ({@link ChunkMarksMixin}), and vanilla went through the air over every
 * street and every pile down from the tallest roof: 40 % of what such a chunk cost the render thread. Other chunks go vanilla's way.
 */
@Mixin(ChunkSkyLightSources.class)
public abstract class LightSourcesMixin {
    @Shadow @Final
    private int minY;
    @Shadow @Final
    private BlockPos.MutableBlockPos mutablePos1;
    @Shadow @Final
    private BlockPos.MutableBlockPos mutablePos2;

    @Shadow
    private static boolean isEdgeOccluded(BlockGetter level, BlockPos pos1, BlockState state1, BlockPos pos2, BlockState state2) {
        throw new AssertionError();
    }

    @Unique
    private static int[] incoming$tops;

    @Inject(method = "fillFrom", at = @At("HEAD"))
    private void incoming$tops(ChunkAccess chunk, CallbackInfo ci) {
        if (chunk == SectionMarks.reread) incoming$tops = SectionMarks.tops(SectionMarks.reread);
    }

    @Inject(method = "findLowestSourceY", at = @At("HEAD"), cancellable = true)
    private void incoming$fromTheHighestBlock(ChunkAccess chunk, int sectionIndex, int x, int z, CallbackInfoReturnable<Integer> cir) {
        if (chunk != SectionMarks.reread) return;
        BlockState above = Blocks.AIR.defaultBlockState();
        for (int y = incoming$tops[z << 4 | x] - 1; y >= chunk.getMinBuildHeight(); y--) {
            LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
            if (section.hasOnlyAir()) {
                // as vanilla: a section of air is passed whole, the edge over it is not looked at
                above = Blocks.AIR.defaultBlockState();
                y &= ~15;
                continue;
            }
            BlockState state = section.getBlockState(x, y & 15, z);
            if (isEdgeOccluded(chunk, mutablePos1.set(x, y + 1, z), above, mutablePos2.set(x, y, z), state)) {
                cir.setReturnValue(y + 1);
                return;
            }
            above = state;
        }
        cir.setReturnValue(minY);
    }
}
