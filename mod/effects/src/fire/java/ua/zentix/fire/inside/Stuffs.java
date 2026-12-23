package ua.zentix.fire.inside;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.registries.datamaps.DataMapsUpdatedEvent;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.fire.law.Stuff;

/** What a fire sees in each block state, from {@link BlockFacts}. */
final class Stuffs {
    private static volatile Stuff[] known = new Stuff[0];

    private Stuffs() {}

    static void register() {
        NeoForge.EVENT_BUS.addListener((TagsUpdatedEvent e) -> known = new Stuff[0]);
        NeoForge.EVENT_BUS.addListener((DataMapsUpdatedEvent e) -> known = new Stuff[0]);
    }

    static Stuff of(BlockState s) {
        if (s.isAir()) return Stuff.AIR;
        Stuff[] all = known;
        if (all.length == 0) known = all = new Stuff[Block.BLOCK_STATE_REGISTRY.size()];
        int id = Block.getId(s);
        Stuff w = all[id];
        return w != null ? w : (all[id] = read(s));
    }

    private static Stuff read(BlockState s) {
        BlockFacts f = BlockFacts.of(s);
        if (s.getFluidState().is(FluidTags.WATER)) return Stuff.WATER;
        Material m = f.material();
        if (m == Material.GLASS) return Stuff.GLASS;
        if (f.fuel() <= 0) return shuts(s) ? Stuff.STONE : holds(s) ? Stuff.HOLDS : Stuff.AIR;
        if (m == Material.LEAVES) return Stuff.LEAVES;
        if (s.is(BlockTags.WOOL) || s.is(BlockTags.WOOL_CARPETS)) return Stuff.CLOTH;
        if (m == Material.FENCE || m == Material.DOOR) return Stuff.THIN;
        if (m.form() == Material.Form.LOOSE) return Stuff.GRASS;
        if (f.share() < 1) return Stuff.THIN;
        return m == Material.LOG ? Stuff.LOG : Stuff.BOARDS;
    }

    private static boolean holds(BlockState s) {
        if (!s.getFluidState().isEmpty()) return true;
        try {
            return !s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean shuts(BlockState s) {
        try {
            return s.isCollisionShapeFullBlock(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        } catch (RuntimeException e) { // a block of another mod that must see its world to answer
            return s.canOcclude();
        }
    }
}
