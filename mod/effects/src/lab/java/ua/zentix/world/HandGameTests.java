package ua.zentix.world;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.Container;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;

/** The hand that takes blocks out of the world and lays them down: nothing is lost, nothing is had twice. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class HandGameTests {
    private static BlockWriter writer(GameTestHelper t) {
        return BlockWriter.of(t.getLevel(), Cause.of(Base.id("test"), null, null, WorldRules.ALL));
    }

    /** Items that lie about, and what is in them, by name. */
    private static Map<String, Integer> lies(GameTestHelper t) {
        Map<String, Integer> all = new TreeMap<>();
        for (ItemEntity e : t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(new BlockPos(3, 3, 3))).inflate(5))) {
            add(all, e.getItem());
            e.getItem().getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).nonEmptyItems().forEach(i -> add(all, i));
            e.discard();
        }
        return all;
    }

    private static void add(Map<String, Integer> to, ItemStack i) {
        to.merge(BuiltInRegistries.ITEM.getKey(i.getItem()).getPath(), i.getCount(), Integer::sum);
    }

    private static void fill(GameTestHelper t, BlockPos at) {
        if (t.getBlockEntity(at) instanceof LecternBlockEntity l) {
            ItemStack book = new ItemStack(Items.WRITTEN_BOOK);
            // without a page the game itself opens it at another one each time it is read from the save
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough("a"), "b", 0, List.of(Filterable.passThrough(Component.literal("c"))), true));
            l.setBook(book);
        }
        else ((Container) t.getBlockEntity(at)).setItem(0, new ItemStack(Items.DIAMOND, 7));
    }

    private static final List<Block> HOLDERS = List.of(Blocks.CHEST, Blocks.BARREL, Blocks.SHULKER_BOX, Blocks.FURNACE, Blocks.HOPPER, Blocks.DISPENSER, Blocks.LECTERN);

    private static BlockState full(Block b) {
        return b == Blocks.LECTERN ? b.defaultBlockState().setValue(LecternBlock.HAS_BOOK, true) : b.defaultBlockState();
    }

    @GameTest(template = "pad")
    public static void whatIsLiftedKeepsItsThingsAndHasThemWhereItIsLaid(GameTestHelper t) {
        BlockPos from = new BlockPos(2, 2, 2), to = new BlockPos(4, 2, 4);
        BlockWriter w = writer(t);
        // what another test has left
        lies(t);
        for (Block b : HOLDERS) {
            t.setBlock(from, full(b));
            fill(t, from);
            BlockState was = t.getBlockState(from);
            CompoundTag holds = BlockWriter.whole(t.getLevel(), t.absolutePos(from));
            t.assertTrue(w.put(t.absolutePos(from), Blocks.AIR.defaultBlockState(), null), b + " cannot be lifted");
            t.assertTrue(lies(t).isEmpty(), b + " spilled as it was lifted");
            t.assertTrue(w.put(t.absolutePos(to), was, holds), b + " cannot be laid");
            CompoundTag there = BlockWriter.whole(t.getLevel(), t.absolutePos(to));
            t.assertTrue(holds.equals(there), b + " held " + holds + " and holds " + there);
            t.getLevel().getChunkAt(t.absolutePos(to)).removeBlockEntity(t.absolutePos(to));
            t.setBlock(to, Blocks.AIR);
            lies(t);
        }
        t.succeed();
    }

    /** What a block drops that breaks out of the hand is what it drops when a pick breaks it, and what stands at the place is as it was. */
    @GameTest(template = "pad")
    public static void whatBreaksInTheHandDropsAsInTheGame(GameTestHelper t) {
        BlockPos at = new BlockPos(3, 2, 3);
        // what another test has left
        lies(t);
        for (Block b : HOLDERS) {
            t.setBlock(at, full(b));
            fill(t, at);
            BlockState was = t.getBlockState(at);
            CompoundTag holds = BlockWriter.whole(t.getLevel(), t.absolutePos(at));
            t.getLevel().destroyBlock(t.absolutePos(at), true);
            Map<String, Integer> game = lies(t);
            for (Block stands : List.of(Blocks.AIR, Blocks.BRICKS, Blocks.CHEST)) {
                t.setBlock(at, stands);
                if (stands == Blocks.CHEST) ((Container) t.getBlockEntity(at)).setItem(3, new ItemStack(Items.EMERALD, 5));
                CompoundTag before = BlockWriter.whole(t.getLevel(), t.absolutePos(at));
                BlockWriter.breaks(t.getLevel(), t.absolutePos(at), was, holds);
                Map<String, Integer> ours = lies(t);
                t.assertTrue(ours.equals(game), b + " at " + stands + " dropped " + ours + ", in the game " + game);
                CompoundTag after = BlockWriter.whole(t.getLevel(), t.absolutePos(at));
                t.assertTrue(t.getBlockState(at).is(stands) && java.util.Objects.equals(before, after), stands + " was touched: " + after);
                t.getLevel().getChunkAt(t.absolutePos(at)).removeBlockEntity(t.absolutePos(at));
                t.setBlock(at, Blocks.AIR);
            }
        }
        t.succeed();
    }
}
