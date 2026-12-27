package ua.zentix.blast.run;

import java.lang.reflect.Method;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.extensions.IBlockExtension;

/** Blocks that answer an explosion in a way of their own, of any mod: TNT lights, a charge goes off. They must get it from the game, not fly as a brick. */
final class Reaction {
    private static final ClassValue<Boolean> OWN = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> block) {
            try {
                return block.getMethod("wasExploded", Level.class, BlockPos.class, Explosion.class).getDeclaringClass() != Block.class
                        || block.getMethod("onBlockExploded", BlockState.class, Level.class, BlockPos.class, Explosion.class).getDeclaringClass() != IBlockExtension.class
                        || hit(block);
            } catch (NoSuchMethodException | LinkageError e) { // a class another mod left broken: the game's way is the safe one
                return true;
            }
        }
    };

    private Reaction() {}

    static boolean own(BlockState state) {
        return OWN.get(state.getBlock().getClass());
    }

    /** The game's own overrides open doors and pull levers for a wind charge: no answer to a blast that breaks. */
    private static boolean hit(Class<?> block) {
        for (Class<?> c = block; c != null && c != BlockBehaviour.class; c = c.getSuperclass()) {
            if (c.getName().startsWith("net.minecraft.")) return false;
            for (Method m : c.getDeclaredMethods()) if (m.getName().equals("onExplosionHit")) return true;
        }
        return false;
    }
}
