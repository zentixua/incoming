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
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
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

    /** A law has decided about a row of panes as they stand: one that is lifted changes none of the others before all are told, or the writer takes them for somebody else's. Half a door goes with its half at once. */
    @GameTest(template = "pad")
    public static void whatIsLiftedLeavesItsNeighboursAsTheyAre(GameTestHelper t) {
        BlockWriter w = writer(t);
        lies(t);
        for (Block b : List.of(Blocks.GLASS_PANE, Blocks.OAK_FENCE, Blocks.COBBLESTONE_WALL, Blocks.IRON_BARS, Blocks.CHEST)) {
            List<BlockPos> row = b == Blocks.CHEST ? List.of(new BlockPos(2, 2, 2), new BlockPos(3, 2, 2)) : List.of(new BlockPos(2, 2, 2), new BlockPos(3, 2, 2), new BlockPos(4, 2, 2), new BlockPos(5, 2, 2));
            for (BlockPos p : row) t.setBlock(p, b);
            if (b == Blocks.CHEST) for (int i = 0; i < 2; i++) {
                t.setBlock(row.get(i), b.defaultBlockState().setValue(ChestBlock.TYPE, i == 0 ? ChestType.RIGHT : ChestType.LEFT));
                ((Container) t.getBlockEntity(row.get(i))).setItem(0, new ItemStack(Items.DIAMOND, 7));
            }
            List<BlockState> was = row.stream().map(t::getBlockState).toList();
            for (int i = 0; i < row.size(); i++) {
                t.assertTrue(t.getBlockState(row.get(i)) == was.get(i), b + " number " + i + " was " + was.get(i) + " and is " + t.getBlockState(row.get(i)));
                t.assertTrue(w.lift(t.absolutePos(row.get(i))), b + " cannot be lifted");
            }
            t.assertTrue(lies(t).isEmpty(), b + " spilled");
        }
        t.setBlock(new BlockPos(3, 2, 3), Blocks.OAK_DOOR);
        t.setBlock(new BlockPos(3, 3, 3), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
        t.assertTrue(w.lift(t.absolutePos(new BlockPos(3, 2, 3))) && t.getBlockState(new BlockPos(3, 3, 3)).isAir(), "half a door stands");
        t.succeed();
    }

    /** What a furnace owes in experience goes along in the hand, and is not paid out as the furnace is lifted from beside a chest. */
    @GameTest(template = "pad")
    public static void aLiftedFurnacePaysNoExperience(GameTestHelper t) {
        BlockPos at = new BlockPos(3, 2, 3);
        t.setBlock(at, Blocks.FURNACE);
        t.setBlock(at.east(), Blocks.CHEST);
        CompoundTag holds = BlockWriter.whole(t.getLevel(), t.absolutePos(at));
        CompoundTag used = new CompoundTag();
        used.putInt("minecraft:iron_ingot_from_smelting_raw_iron", 64);
        holds.put("RecipesUsed", used);
        t.getBlockEntity(at).loadWithComponents(holds, t.getLevel().registryAccess());
        AABB near = new AABB(t.absolutePos(at)).inflate(4);
        t.getLevel().getEntitiesOfClass(ExperienceOrb.class, near).forEach(ExperienceOrb::discard);
        t.assertTrue(writer(t).lift(t.absolutePos(at)), "it cannot be lifted");
        t.assertTrue(t.getLevel().getEntitiesOfClass(ExperienceOrb.class, near).isEmpty(), "it paid as it was lifted");
        t.succeed();
    }
}
