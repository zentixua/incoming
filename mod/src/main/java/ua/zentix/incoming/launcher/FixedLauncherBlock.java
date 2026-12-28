package ua.zentix.incoming.launcher;

import com.mojang.serialization.MapCodec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseEntityBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.item.DesignatorItem;

import java.util.List;

/**
 * Fixed launcher ({@link FixedLauncherBlockEntity}): pedestal with a turntable carrying the mission weapon's
 * rack. Remembers the placer. Load munitions by hand (right-click), hopper, or Create; right-click with a
 * designator to link or unlink ({@link LauncherLinks}): “Fire” on a linked designator assigns a mission. Empty
 * hand shows status. Redstone signal (like a dispenser: rising edge, at this block or above it) issues one
 * mission order. Broken or exploded, drops itself (loot table) and inventory.
 */
public class FixedLauncherBlock extends BaseEntityBlock {
    public static final MapCodec<FixedLauncherBlock> CODEC = simpleCodec(FixedLauncherBlock::new);
    public static final BooleanProperty TRIGGERED = BlockStateProperties.TRIGGERED;
    /** Signal launches after this many ticks, like a dispenser. */
    private static final int DELAY = 4;
    private static final VoxelShape SHAPE = Block.box(0, 0, 0, 16, 16, 16);

    public FixedLauncherBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TRIGGERED, false));
    }

    @Override
    protected MapCodec<FixedLauncherBlock> codec() {
        return CODEC;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> b) {
        b.add(TRIGGERED);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    /** Vanilla does not render a model for a block with a block entity by default. */
    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new FixedLauncherBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (level.isClientSide || !(level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be)) return;
        // Owner is the placer; a Create mechanism places as its owner (its FakePlayer has the same UUID).
        if (placer instanceof Player p) be.setOwner(p.getUUID());
        // Rack faces away from the placer, like a dispenser.
        if (placer != null) be.setYaw(placer.getYRot());
    }

    @Override
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, Block block, BlockPos from, boolean moving) {
        boolean powered = level.hasNeighborSignal(pos) || level.hasNeighborSignal(pos.above());
        boolean triggered = state.getValue(TRIGGERED);
        if (powered && !triggered) {
            level.scheduleTick(pos, this, DELAY);
            level.setBlock(pos, state.setValue(TRIGGERED, true), Block.UPDATE_CLIENTS);
        } else if (!powered && triggered) {
            level.setBlock(pos, state.setValue(TRIGGERED, false), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be) be.fire(level);
    }

    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be) {
            be.dropContents(level, pos);
            level.updateNeighbourForOutputSignal(pos, this);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                              BlockHitResult hit) {
        if (stack.getItem() instanceof DesignatorItem) {
            if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be) {
                if (LauncherLinks.begins(sp, pos)) sp.displayClientMessage(LauncherLinks.toggle(sp, stack, be), true);
            }
            return ItemInteractionResult.sidedSuccess(level.isClientSide);
        }
        if (!FixedLauncherBlockEntity.munition(stack)) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be) {
            ItemStack rest = be.load(stack.copy());
            int put = stack.getCount() - rest.getCount();
            if (put > 0) {
                if (!player.getAbilities().instabuild) stack.shrink(put);
                level.playSound(null, pos, SoundEvents.IRON_DOOR_CLOSE, SoundSource.BLOCKS, 0.6f, 1.2f);
            } else {
                player.displayClientMessage(Component.translatable("incoming.fixed_launcher.full"), true);
            }
        }
        return ItemInteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be) {
            if (player instanceof ServerPlayer sp) {
                // the reason comes in place of the target: the whole line goes to the chat, which wraps it
                if (LauncherLinks.begins(sp, pos) && be.refusal(sp) != null) sp.sendSystemMessage(be.status(sp));
                sp.displayClientMessage(be.shown(sp), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("block.incoming.fixed_launcher.tip").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("block.incoming.fixed_launcher.tip.link").withStyle(ChatFormatting.GRAY));
    }

    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof FixedLauncherBlockEntity be ? be.comparator() : 0;
    }
}
