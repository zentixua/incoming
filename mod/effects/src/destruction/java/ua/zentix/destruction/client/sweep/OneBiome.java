package ua.zentix.destruction.client.sweep;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import org.jetbrains.annotations.Nullable;

/** A world of one block and one biome: all that a block's colour is asked of far away. */
record OneBiome(Biome biome, BlockState state, LevelLightEngine light) implements BlockAndTintGetter {
    @Override public int getBlockTint(BlockPos pos, ColorResolver by) { return by.getColor(biome, 0, 0); }
    @Override public float getShade(Direction side, boolean shade) { return 1; }
    @Override public LevelLightEngine getLightEngine() { return light; }
    @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return null; }
    @Override public BlockState getBlockState(BlockPos pos) { return state; }
    @Override public FluidState getFluidState(BlockPos pos) { return state.getFluidState(); }
    @Override public int getHeight() { return 0; }
    @Override public int getMinBuildHeight() { return 0; }
}
