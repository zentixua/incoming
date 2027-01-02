package ua.zentix.incoming.gametest;

import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.gametest.GuestBlocksGameTests.Way;

import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

/** A hall with Create's machines at work and a workshop of Create Aeronautics, and a burst in the middle of it: by each way a burst takes what is built ({@link Way}). What is in the machines is there once after it, and the server goes on. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FactoryGameTests {
    private static final int Y = 12, WEST = 14, EAST = 44, NORTH = 20, SOUTH = 40, ROOF = 7;

    private FactoryGameTests() {}

    private static void set(GameTestHelper h, int x, int y, int z, String state) {
        try {
            BlockState s = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK.asLookup(), state, false).blockState();
            h.getLevel().setBlock(h.absolutePos(new BlockPos(x, Y + y, z)), s, 3);
        } catch (CommandSyntaxException e) {
            throw new IllegalStateException(state, e);
        }
    }

    private static void fill(GameTestHelper h, int x, int y, int z, int n) {
        var i = h.getLevel().getCapability(Capabilities.ItemHandler.BLOCK, h.absolutePos(new BlockPos(x, Y + y, z)), null);
        if (i == null) return;
        ItemStack left = new ItemStack(Items.DIAMOND, n);
        for (int s = 0; s < i.getSlots() && !left.isEmpty(); s++) left = i.insertItem(s, left, false);
    }

    private static void build(GameTestHelper h) {
        for (int x = WEST; x <= EAST; x++) for (int z = NORTH; z <= SOUTH; z++) for (int y = 0; y <= ROOF; y++) {
            boolean wall = x == WEST || x == EAST || z == NORTH || z == SOUTH, pillar = (x - WEST) % 10 == 0 && z == 30;
            if (y == ROOF) set(h, x, y, z, "minecraft:spruce_planks");
            else if (wall) set(h, x, y, z, y == 3 && (x + z) % 3 != 0 ? "create:framed_glass" : "minecraft:bricks");
            else if (pillar) set(h, x, y, z, "create:metal_girder");
        }
        // one line of shafts from a motor drives the machines under it
        set(h, 16, 4, 24, "create:creative_motor[facing=east]");
        for (int x = 17; x <= 40; x++) set(h, x, 4, 24, x % 6 == 0 ? "create:cogwheel[axis=x]" : x % 6 == 3 ? "create:gearbox[axis=z]" : "create:shaft[axis=x]");
        for (int x = 18; x <= 38; x += 4) {
            set(h, x, 2, 26, x % 8 == 2 ? "create:mechanical_press[facing=north]" : "create:mechanical_mixer");
            set(h, x, 0, 26, x % 8 == 2 ? "create:depot" : "create:basin");
            fill(h, x, 0, 26, 7);
            set(h, x, 1, 22, "create:deployer[facing=down]");
            fill(h, x, 1, 22, 3);
            set(h, x, 0, 22, "create:andesite_casing");
            set(h, x + 1, 0, 22, "minecraft:chest");
            fill(h, x + 1, 0, 22, 11);
            set(h, x + 1, 1, 22, "create:chute");
        }
        set(h, 18, 0, 33, "create:shaft[axis=z]");
        set(h, 32, 0, 33, "create:shaft[axis=z]");
        com.simibubi.create.content.kinetics.belt.item.BeltConnectorItem.createBelts(h.getLevel(), h.absolutePos(new BlockPos(18, Y, 33)), h.absolutePos(new BlockPos(32, Y, 33)));
        for (int x = 19; x <= 31; x += 3) fill(h, x, 0, 33, 5);
        // stores: three blocks each way of a tank with water, a vault of eight
        for (int x = 35; x <= 37; x++) for (int z = 32; z <= 34; z++) for (int y = 0; y < 3; y++) set(h, x, y, z, "create:fluid_tank");
        for (int x = 40; x <= 41; x++) for (int z = 32; z <= 33; z++) for (int y = 0; y < 2; y++) set(h, x, y, z, "create:item_vault[axis=x]");
        for (int x = 20; x <= 34; x++) set(h, x, 1, 36, x % 5 == 0 ? "create:mechanical_pump[facing=east]" : "create:fluid_pipe");
        for (int x = 16; x <= 40; x++) set(h, x, 0, 38, "create:track[shape=xo,turn=false]");
        set(h, 24, 1, 30, "create:water_wheel[facing=east]");
        set(h, 27, 1, 30, "create:encased_fan[facing=east]");
        // the workshop
        for (int x = 36; x <= 41; x++) for (int z = 27; z <= 29; z++) set(h, x, 5, z, "aeronautics:white_envelope");
        set(h, 37, 0, 28, "aeronautics:propeller_bearing[facing=up]");
        set(h, 39, 0, 28, "simulated:red_portable_engine");
        fill(h, 39, 0, 28, 1);
        set(h, 41, 0, 28, "aeronautics:adjustable_burner");
    }

    private static int diamonds(GameTestHelper h, AABB room) {
        ServerLevel level = h.getLevel();
        int n = 0;
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, room)) if (e.getItem().is(Items.DIAMOND)) n += e.getItem().getCount();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = (int) room.minX >> 4; x <= (int) room.maxX >> 4; x++) for (int z = (int) room.minZ >> 4; z <= (int) room.maxZ >> 4; z++) {
            var c = level.getChunkSource().getChunkNow(x, z);
            if (c != null) for (BlockEntity b : java.util.List.copyOf(c.getBlockEntities().values())) {
                CompoundTag t = BlockWriter.whole(level, p.set(b.getBlockPos()));
                // a deployer says what it holds twice: in its hand and among its things
                if (t != null) n += GuestBlocksGameTests.things(t).getOrDefault("minecraft:diamond", 0) / (t.getString("id").equals("create:deployer") ? 2 : 1);
            }
        }
        return n;
    }

    private static void factory(GameTestHelper h, Way way) {
        if (!ModList.get().isLoaded("create") || !ModList.get().isLoaded("aeronautics") || way == Way.CORE && !ua.zentix.world.WorldLaws.ON) {
            h.succeed();
            return;
        }
        GuestBlocksGameTests.way(h, way);
        ServerLevel level = h.getLevel();
        build(h);
        BlockPos middle = h.absolutePos(new BlockPos(29, Y + 1, 29));
        AABB room = new AABB(middle).inflate(100, 60, 100);
        Map<BlockPos, BlockState> was = new HashMap<>();
        int[] had = {0};
        long[] began = {0};
        h.startSequence().thenIdle(40).thenExecute(() -> {
            level.getEntitiesOfClass(ItemEntity.class, room).forEach(Entity::discard);
            for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(WEST, Y, NORTH)), h.absolutePos(new BlockPos(EAST, Y + ROOF, SOUTH)))) if (!level.getBlockState(p).isAir()) was.put(p.immutable(), level.getBlockState(p));
            had[0] = diamonds(h, room);
            h.assertTrue(had[0] > 100, "only " + had[0] + " diamonds are in the machines");
            way.off(level, middle, 200);
            began[0] = System.nanoTime();
        }).thenIdle(5).thenWaitUntil(() -> {
            if (!way.goes(level, middle)) return;
            StrikeGameTests.pause();
            h.fail("still going on");
        }).thenIdle(60).thenExecute(() -> {
            Map<String, int[]> of = new TreeMap<>();
            int gone = 0;
            for (var e : was.entrySet()) {
                int[] n = of.computeIfAbsent(BuiltInRegistries.BLOCK.getKey(e.getValue().getBlock()).toString(), k -> new int[2]);
                n[1]++;
                if (level.getBlockState(e.getKey()).is(e.getValue().getBlock())) continue;
                n[0]++;
                gone++;
            }
            StringBuilder s = new StringBuilder();
            of.forEach((k, n) -> s.append(' ').append(k).append(' ').append(n[0]).append('/').append(n[1]));
            int has = diamonds(h, room);
            Incoming.LOG.info("FACTORY {}: {} of {} gone, {} diamonds of {}, {} s:{}", way, gone, was.size(), has, had[0], (System.nanoTime() - began[0]) / 1_000_000_000, s);
            h.assertTrue(gone > 100, "only " + gone + " blocks went");
            h.assertTrue(has == had[0], has + " diamonds of " + had[0]);
        }).thenSucceed();
    }

    @GameTest(template = "range", batch = "factory_old", timeoutTicks = 20000)
    public static void aFactoryUnderABurstByTheOldLaw(GameTestHelper h) {
        factory(h, Way.OLD);
    }

    @GameTest(template = "range", batch = "factory_new", timeoutTicks = 20000)
    public static void aFactoryUnderABurstByTheNewLaw(GameTestHelper h) {
        factory(h, Way.NEW);
    }

    @GameTest(template = "range", batch = "factory_core", timeoutTicks = 20000)
    public static void aFactoryUnderABurstThroughTheCore(GameTestHelper h) {
        factory(h, Way.CORE);
    }
}
