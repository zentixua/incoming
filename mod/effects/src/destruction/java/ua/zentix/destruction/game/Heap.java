package ua.zentix.destruction.game;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Craft;

/**
 * An item on the ground as the game has it, but one that lies still only grows older until something about its place changes: the game asks what touches it, what flows and what
 * holds it in every tick anew, and after a large fall a thousand of them lie for five minutes. Saved and shown to players as any other; read again it is an ordinary one.
 */
final class Heap extends ItemEntity {
    /** The game moves an item at rest in every so many ticks, by its number. */
    private static final int MOVES = 4;
    /** Ticks between two full turns of one at rest, for what comes to it without a change of these blocks: a multiple of {@link #MOVES}. */
    private static final int TURN = 20;
    /** The game looks for others to merge with so often, ticks. */
    private static final int MERGES = 40;
    /** The game's sign that nobody may take it. */
    private static final int NEVER = 32767;
    /** Craft this near keep it awake, blocks: more than one flies in a tick (est.). */
    private static final double CRAFT = 4;

    /** Where it came to rest and with what speed; null: it is under way. The game makes a new one of either with every change. */
    private @Nullable Vec3 lies, speed;
    /** What bears it, and what is in its own place. */
    private @Nullable BlockPos on;
    private BlockState bears, in;

    Heap(ServerLevel level, Vec3 at, ItemStack all) {
        super(level, at.x, at.y, at.z, all);
        setDefaultPickUpDelay();
    }

    @Override
    public void tick() {
        if (!rests()) {
            super.tick();
            settle();
            return;
        }
        if (getItem().onEntityItemUpdate(this)) return;
        if (pickupDelay > 0 && pickupDelay != NEVER) pickupDelay--;
        age++;
    }

    private boolean rests() {
        return lies != null && lies == position() && speed == getDeltaMovement() && (tickCount + getId()) % TURN != 0 && tickCount % MERGES != 0 && age + 1 < lifespan && !isOnFire() && !getItem().isEmpty()
                && level().getBlockState(on) == bears && level().getBlockState(blockPosition()) == in && !Craft.mayHaveCraftNear(level(), lies, CRAFT);
    }

    /** After a full turn: whether that changed nothing. Only one that moved it knows whether it is still borne. */
    private void settle() {
        lies = null;
        if ((tickCount + getId()) % MOVES != 0) return;
        speed = getDeltaMovement();
        on = mainSupportingBlockPos.orElse(null);
        if (on == null || !onGround() || noPhysics || xo != getX() || yo != getY() || zo != getZ() || speed.horizontalDistanceSqr() > 1e-5) return;
        bears = level().getBlockState(on);
        in = level().getBlockState(blockPosition());
        // a plate it presses, water, fire: the game sees to those in its turns
        if (in.isAir() || on.equals(blockPosition())) lies = position();
    }
}
