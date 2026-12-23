package ua.zentix.lab;

import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.law.Stuff;
import ua.zentix.destruction.law.Stuffs;

/** Stands in for base's block facts until they come: a rough guess by tag and resistance, for the lab alone. */
final class BlastLab {
    private BlastLab() {}

    @SuppressWarnings("deprecation")
    private static boolean resists(BlockState s) {
        return s.getBlock().getExplosionResistance() >= 1200;
    }

    static Stuff facts(BlockState s) {
        if (s.isAir()) return Stuff.AIR;
        if (!s.getFluidState().isEmpty()) return Blast.WATER;
        if (resists(s)) return Stuffs.FIRM;
        if (s.is(Blocks.BRICKS)) return Stuffs.BRICK;
        if (s.is(BlockTags.LEAVES)) return Stuffs.LEAVES;
        if (s.is(BlockTags.PLANKS)) return Stuffs.BOARDS;
        if (s.is(BlockTags.DIRT) || s.is(BlockTags.SAND)) return Stuffs.SOIL;
        if (s.getBlock() instanceof TransparentBlock || s.getBlock() instanceof IronBarsBlock) return Stuffs.GLASS;
        if (s.is(BlockTags.BASE_STONE_OVERWORLD)) return Stuffs.ROCK;
        if (!s.canOcclude()) return Stuffs.TRIFLE;
        return s.is(Blocks.TNT) ? Stuffs.GOODS : Stuffs.MASONRY;
    }
}
