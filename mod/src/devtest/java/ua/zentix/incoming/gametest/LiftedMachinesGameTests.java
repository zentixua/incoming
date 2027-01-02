package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.IItemHandler;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.incoming.Incoming;

import java.util.ArrayList;
import java.util.List;

/**
 * Create's machines under the hand of the engine ({@link BlockWriter#put}, {@link BlockWriter#breaks}): one that is made of many blocks keeps its store in one of them, so a block taken out of it must neither take
 * along what the rest still has nor lose it.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LiftedMachinesGameTests {
    private static final int Y = 12;

    private static Block create(String name) {
        return BuiltInRegistries.BLOCK.get(ResourceLocation.fromNamespaceAndPath("create", name));
    }

    private static List<BlockPos> box(GameTestHelper h, Block b, BlockPos from) {
        List<BlockPos> all = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(from, from.offset(1, 1, 1))) {
            h.setBlock(p, b);
            all.add(p.immutable());
        }
        return all;
    }

    /** Each store once, however many blocks give it out; and what lies about. */
    private static long holds(GameTestHelper h, boolean fluid) {
        ServerLevel level = h.getLevel();
        long n = 0;
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1, Y, 1), new BlockPos(40, Y + 6, 20))) {
            BlockPos at = h.absolutePos(p);
            CompoundTag tag = BlockWriter.whole(level, at);
            if (tag == null) continue;
            // what is saved counts: a part that is not the one that holds all says nothing
            if (fluid) n += tag.getCompound("TankContent").getCompound("Fluid").getInt("amount");
            else for (var i : tag.getCompound("Inventory").getList("Items", 10)) n += ((CompoundTag) i).getInt("count");
        }
        if (!fluid) for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, h.getBounds().inflate(8))) if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
        return n;
    }

    private static void lifted(GameTestHelper h, String name, boolean fluid, int which, boolean breaks) {
        if (!ModList.get().isLoaded("create")) {
            h.succeed();
            return;
        }
        ServerLevel level = h.getLevel();
        BlockWriter w = BlockWriter.of(level, Cause.of(Incoming.id("test"), null, null, WorldRules.ALL));
        BlockPos from = new BlockPos(4, Y, 4), to = new BlockPos(20, Y, 8);
        List<BlockPos> all = box(h, create(name), from);
        long[] had = {0};
        h.startSequence().thenIdle(20).thenExecute(() -> {
            BlockPos one = h.absolutePos(from);
            if (fluid) {
                IFluidHandler f = level.getCapability(Capabilities.FluidHandler.BLOCK, one, null);
                f.fill(new FluidStack(Fluids.WATER, 50_000), IFluidHandler.FluidAction.EXECUTE);
            } else {
                IItemHandler i = level.getCapability(Capabilities.ItemHandler.BLOCK, one, null);
                for (int s = 0; s < 60; s++) i.insertItem(s, new ItemStack(Items.DIAMOND, 64), false);
            }
        }).thenIdle(20).thenExecute(() -> {
            had[0] = holds(h, fluid);
            h.assertTrue(had[0] > 1000, "it holds only " + had[0]);
            BlockPos at = h.absolutePos(all.get(which));
            BlockState was = level.getBlockState(at);
            CompoundTag holds = BlockWriter.whole(level, at);
            h.assertTrue(w.put(at, Blocks.AIR.defaultBlockState(), null), "it cannot be lifted");
            w.wake(List.of(at));
            if (breaks) BlockWriter.breaks(level, h.absolutePos(to), was, holds);
            else h.assertTrue(w.put(h.absolutePos(to), was, holds), "it cannot be laid");
            w.wake(List.of(h.absolutePos(to)));
        }).thenIdle(40).thenExecute(() -> {
            long has = holds(h, fluid);
            Incoming.LOG.info("LIFTED {} block {}{}: {} of {}", name, which, breaks ? " broken" : "", has, had[0]);
            h.assertTrue(has <= had[0], "there is more of it: " + has + " of " + had[0]);
            if (!fluid) h.assertTrue(has == had[0], "some is lost: " + has + " of " + had[0]);
        }).thenSucceed();
    }

    @GameTest(template = "range", batch = "lifted_tank_first", timeoutTicks = 400)
    public static void tankFirst(GameTestHelper h) {
        lifted(h, "fluid_tank", true, 0, false);
    }

    @GameTest(template = "range", batch = "lifted_tank_last", timeoutTicks = 400)
    public static void tankLast(GameTestHelper h) {
        lifted(h, "fluid_tank", true, 7, false);
    }

    @GameTest(template = "range", batch = "lifted_vault_first", timeoutTicks = 400)
    public static void vaultFirst(GameTestHelper h) {
        lifted(h, "item_vault", false, 0, false);
    }

    @GameTest(template = "range", batch = "lifted_vault_last", timeoutTicks = 400)
    public static void vaultLast(GameTestHelper h) {
        lifted(h, "item_vault", false, 7, false);
    }

    @GameTest(template = "range", batch = "lifted_vault_broken", timeoutTicks = 400)
    public static void vaultBroken(GameTestHelper h) {
        lifted(h, "item_vault", false, 0, true);
    }

    /** Every block of Create that keeps something, as it is placed by itself: lifted, laid down, broken out of the hand, and the world goes on. */
    @GameTest(template = "range", batch = "lifted_all", timeoutTicks = 400)
    public static void everyMachine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockWriter w = BlockWriter.of(level, Cause.of(Incoming.id("test"), null, null, WorldRules.ALL));
        List<Block> all = BuiltInRegistries.BLOCK.stream().filter(b -> b instanceof EntityBlock && BuiltInRegistries.BLOCK.getKey(b).getNamespace().equals("create")).toList();
        int[] n = {0};
        List<BlockPos> laid = new ArrayList<>();
        List<String> stays = new ArrayList<>();
        for (Block b : all) {
            BlockPos from = h.absolutePos(new BlockPos(2 + n[0] % 20 * 3, Y, 2 + n[0] / 20 * 3)), to = from.above(4);
            n[0]++;
            level.setBlock(from, b.defaultBlockState(), 2);
            BlockState was = level.getBlockState(from);
            if (!was.is(b)) continue;
            CompoundTag holds = BlockWriter.whole(level, from);
            if (!w.put(from, Blocks.AIR.defaultBlockState(), null)) stays.add(b + " lifted, there is " + level.getBlockState(from));
            if (!w.put(to, was, holds)) stays.add(b + " laid, there is " + level.getBlockState(to));
            var spilled = level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(from).inflate(1.5, 6, 1.5));
            if (!spilled.isEmpty()) stays.add(b + " dropped as it was moved: " + spilled.stream().map(ItemEntity::getItem).toList());
            BlockWriter.breaks(level, from, was, holds);
            level.getEntitiesOfClass(ItemEntity.class, new net.minecraft.world.phys.AABB(from).inflate(1.5, 6, 1.5)).forEach(ItemEntity::discard);
            laid.add(to);
        }
        h.assertTrue(stays.isEmpty(), "not moved: " + stays);
        w.wake(laid);
        h.startSequence().thenIdle(60).thenExecute(() -> Incoming.LOG.info("LIFTED {} kinds of Create's blocks, {} laid down", n[0], laid.size())).thenSucceed();
    }
}
