package ua.zentix.lab;

import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.core.Direction;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Cores;
import ua.zentix.base.api.Craft;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.OwnExplosions;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;
import ua.zentix.fire.inside.PutOut;

/** Fires in a world: the law itself is held by {@code FireTest}. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class FireGameTests {
    private static final ResourceLocation ORIGIN = Base.id("fire_test");
    private static final Set<BlockPos> THROUGH = new HashSet<>();
    /** What strength each place was told to have left, in order. */
    private static final Map<BlockPos, List<Float>> LEFT = new HashMap<>();
    /** Events named as what chars a block, by its place. */
    private static final Map<BlockPos, Set<UUID>> NAMED = new HashMap<>();

    static {
        // the server of tests has it off
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> e.getServer().getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(true, e.getServer()));
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
                if (left == 0) THROUGH.add(at.immutable());
                LEFT.computeIfAbsent(at.immutable(), k -> new ArrayList<>()).add(left);
            }

            @Override
            public void charred(ServerLevel level, BlockPos at, float much, Cause cause) {
                NAMED.computeIfAbsent(at.immutable(), k -> new HashSet<>()).add(cause.event());
            }
        });
    }

    static Cause cause(boolean burns) {
        return Cause.of(ORIGIN, null, null, new WorldRules(true, true, burns, true, true));
    }

    @GameTest(template = "pad", timeoutTicks = 3600)
    public static void woolBurnsAwayAndTellsWhoLitIt(GameTestHelper t) {
        BlockPos a = new BlockPos(2, 2, 2);
        for (int i = 0; i < 3; i++) t.setBlock(a.above(i), Blocks.WHITE_WOOL);
        Fires.light(t.getLevel(), t.absolutePos(a), cause(false));
        t.assertTrue(!Fires.burns(t.getLevel(), t.absolutePos(a)), "a cause that may not burn lights nothing");
        Fires.light(t.getLevel(), t.absolutePos(a), cause(true));
        t.assertTrue(Fires.burns(t.getLevel(), t.absolutePos(a)), "it is lit");
        t.succeedWhen(() -> {
            for (int i = 0; i < 3; i++) t.assertBlockPresent(Blocks.AIR, a.above(i));
            for (int i = 0; i < 3; i++) t.assertTrue(THROUGH.contains(t.absolutePos(a.above(i))), "its fall is told");
        });
    }

    /** Rolling it may search the world for a structure, and that holds the server. */
    @GameTest(template = "pad", timeoutTicks = 3600)
    public static void aChestNobodyOpenedBurnsWithItsLootUnrolled(GameTestHelper t) {
        // many: two of five are left standing as char
        var all = BlockPos.betweenClosedStream(0, 2, 0, 4, 2, 4).map(BlockPos::immutable).toList();
        for (BlockPos a : all) {
            t.setBlock(a, Blocks.CHEST);
            ((RandomizableContainer) t.getBlockEntity(a)).setLootTable(BuiltInLootTables.SIMPLE_DUNGEON, 42);
            Fires.light(t.getLevel(), t.absolutePos(a), cause(true));
        }
        // seen every tick: what falls out may burn in the heat next to it
        t.onEachTick(() -> {
            if (all.stream().allMatch(a -> t.getBlockState(a).is(Blocks.CHEST))) return;
            var items = t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(t.absolutePos(new BlockPos(2, 2, 2))).inflate(5));
            t.assertTrue(!items.isEmpty(), "nothing falls out");
            for (ItemEntity i : items) {
                var loot = i.getItem().get(DataComponents.CONTAINER_LOOT);
                t.assertTrue(loot != null && loot.lootTable().equals(BuiltInLootTables.SIMPLE_DUNGEON) && loot.seed() == 42, "its loot is rolled or lost: " + i);
            }
            t.succeed();
        });
    }

    /** Somewhere it always burns; a strike that is over is not kept for that. */
    @GameTest(template = "pad", timeoutTicks = 1200)
    public static void whoLitAFireThatIsOutIsForgotten(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos always = new BlockPos(2, 4, 2);
        Cause one = cause(true);
        var spots = BlockPos.betweenClosedStream(0, 2, 0, 4, 2, 4).map(BlockPos::immutable).toList();
        int[] lit = {0};
        // strikes whose blocks went before they burnt; one of them must not be asked about for a block that another lit
        Set<UUID> gone = new HashSet<>();
        List<String> wrong = new ArrayList<>();
        Consumer<ExplosionEvent.Detonate> asked = e -> {
            Cause who = OwnExplosions.cause(e.getExplosion());
            if (e.getLevel() != level || who == null || !gone.contains(who.event())) return;
            for (BlockPos p : e.getAffectedBlocks()) if (level.getBlockState(p).is(Blocks.OAK_PLANKS)) wrong.add(p.toShortString());
        };
        Own.listen(t, ExplosionEvent.Detonate.class, asked);
        t.onEachTick(() -> {
            if (!Fires.burns(level, t.absolutePos(always))) {
                t.setBlock(always, Blocks.AIR);
                t.setBlock(always, Blocks.OAK_LOG);
                Fires.light(level, t.absolutePos(always), one);
            }
            if (t.getTick() % 25 != 0) return;
            for (BlockPos a : spots) {
                t.setBlock(a, Blocks.AIR);
                t.setBlock(a, Blocks.OAK_PLANKS);
                Cause strike = Cause.of(ORIGIN, null, EntityType.CREEPER, WorldRules.ALL);
                Fires.light(level, t.absolutePos(a), strike);
                // some are gone before the fire's next step, which still asks and tells of them
                if (++lit[0] % 2 == 0) {
                    t.setBlock(a, Blocks.AIR);
                    gone.add(strike.event());
                }
            }
        });
        t.runAfterDelay(500, () -> {
            t.assertTrue(wrong.isEmpty(), "claims are asked in the name of a strike that is gone: " + wrong);
            t.assertTrue(lit[0] >= 400, "lit only " + lit[0]);
            // numbers have been given out again many times by now: the fire that never went out is still its own
            t.assertTrue(Set.of(one.event()).equals(NAMED.get(t.absolutePos(always))), "another strike is named: " + NAMED.get(t.absolutePos(always)));
            t.assertTrue(Field.of(level).held() < 300, Field.of(level).held() + " causes and writers are kept of " + lit[0]);
            t.succeed();
        });
    }

    /** In a world where something always burns, a chunk that burnt and left the memory is let go of too. */
    @GameTest(template = "pad", batch = "fires_leave", timeoutTicks = 1200)
    public static void aChunkThatBurntAndLeftIsForgotten(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos here = t.absolutePos(new BlockPos(2, 2, 2)), far = here.offset(1600, 0, 0);
        net.minecraft.world.level.ChunkPos at = new net.minecraft.world.level.ChunkPos(far);
        Consumer<Boolean> hold = on -> {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(at.x + x, at.z + z, on);
        };
        Runnable burns = () -> {
            level.setBlockAndUpdate(here, Blocks.AIR.defaultBlockState());
            level.setBlockAndUpdate(here, Blocks.OAK_LOG.defaultBlockState());
            Fires.light(level, here, cause(true));
        };
        hold.accept(true);
        t.startSequence().thenWaitUntil(() -> {
                    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) t.assertTrue(level.getChunkSource().getChunkNow(at.x + x, at.z + z) != null, "not loaded");
                })
                .thenExecute(() -> {
                    burns.run();
                    // tufts of grass under stone: gone in a minute, and what of their smoke has stuck to it is too little to be seen
                    int unseen = 0;
                    for (int k = 0; k < 8 && unseen == 0; k++) {
                        for (int x = -4; x <= 4; x += 2) for (int z = -4; z <= 4; z += 2) {
                            BlockPos p = far.offset(x, 0, z);
                            level.setBlockAndUpdate(p.below(), Blocks.DIRT.defaultBlockState());
                            level.setBlockAndUpdate(p, Blocks.SHORT_GRASS.defaultBlockState());
                            level.setBlockAndUpdate(p.above(1 + Math.floorMod(x + k, 3)), Blocks.STONE.defaultBlockState());
                            Fires.light(level, p, cause(true));
                        }
                        t.assertTrue(Fires.burns(level, far), "the far fire does not burn, time " + k);
                        Field.of(level).hurry(600);
                        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) unseen += Field.of(level).unseen(new net.minecraft.world.level.ChunkPos(at.x + x, at.z + z));
                    }
                    t.assertTrue(unseen > 0, "nothing of the far fire is too faint to be seen: the check is of nothing");
                    hold.accept(false);
                })
                .thenWaitUntil(() -> {
                    for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) {
                        long c = net.minecraft.world.level.ChunkPos.asLong(at.x + x, at.z + z);
                        t.assertTrue(level.getChunkSource().chunkMap.getVisibleChunkIfPresent(c) == null && !level.getChunkSource().chunkMap.pendingUnloads.containsKey(c), "it stays loaded");
                    }
                })
                .thenIdle(20)
                .thenExecute(() -> {
                    burns.run();
                    Field.of(level).hurry(35);
                    t.assertTrue(Fires.burns(level, here), "nothing burns here: all of it would be forgotten anyway");
                    for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) t.assertTrue(!Field.of(level).keeps(new net.minecraft.world.level.ChunkPos(at.x + x, at.z + z)), "chunk " + x + ", " + z + " from the fire has gone and is still kept");
                })
                .thenSucceed();
    }

    @GameTest(template = "pad", timeoutTicks = 300)
    public static void waterPutsItOut(GameTestHelper t) {
        BlockPos a = new BlockPos(2, 2, 2);
        t.setBlock(a, Blocks.OAK_PLANKS);
        Fires.light(t.getLevel(), t.absolutePos(a), cause(true));
        t.runAfterDelay(40, () -> t.setBlock(a.above(), Blocks.WATER));
        t.runAfterDelay(80, () -> {
            t.assertTrue(!Fires.burns(t.getLevel(), t.absolutePos(a)), "it still burns under water");
            t.assertBlockPresent(Blocks.OAK_PLANKS, a);
            t.setBlock(a.above(), Blocks.AIR);
            t.succeed();
        });
    }

    @GameTest(template = "pad", timeoutTicks = 200)
    public static void aWindChargeBlowsOutASmallFire(GameTestHelper t) {
        BlockPos a = new BlockPos(2, 2, 2);
        t.setBlock(a, Blocks.OAK_LOG);
        Fires.light(t.getLevel(), t.absolutePos(a), cause(true));
        var charge = net.minecraft.world.entity.EntityType.WIND_CHARGE.create(t.getLevel());
        charge.setPos(net.minecraft.world.phys.Vec3.atCenterOf(t.absolutePos(a.above(2))));
        charge.setDeltaMovement(0, -1, 0);
        t.getLevel().addFreshEntity(charge);
        t.runAfterDelay(20, () -> {
            t.assertTrue(!Fires.burns(t.getLevel(), t.absolutePos(a)), "it burns on");
            t.assertBlockPresent(Blocks.OAK_LOG, a);
            t.succeed();
        });
    }

    @GameTest(template = "pad", timeoutTicks = 200)
    public static void aFireIsSavedWithItsChunk(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos a = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(a, Blocks.OAK_LOG.defaultBlockState());
        Fires.light(level, a, cause(true));
        t.runAfterDelay(60, () -> {
            LevelChunk chunk = level.getChunkAt(a);
            CompoundTag saved = chunk.writeAttachmentsToNBT(level.registryAccess());
            t.assertTrue(saved != null && saved.contains("zentix_effects:burnt"), "nothing is saved");
            CompoundTag burnt = saved.getCompound("zentix_effects:burnt");
            t.assertTrue(burnt.getIntArray("cells").length >= 3 && burnt.getList("causes", 10).toString().contains("fire_test"), "cells and their cause are saved: " + burnt);
            Fires.douse(level, a, 1, 1);
            t.succeed();
        });
    }

    /** A chunk goes with its fires and comes back: what they took from the wood before was told then, and is no news now. */
    @GameTest(template = "pad", batch = "fires_come_back", timeoutTicks = 6000)
    public static void aFireThatComesBackTellsNothingTwice(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        Yard yard = new Yard(level, new ChunkPos((t.absolutePos(BlockPos.ZERO).getX() >> 4) + 5200, 0));
        List<BlockPos> logs = new ArrayList<>();
        for (int x = 1; x < 5; x++) logs.add(yard.o.offset(x, 1, 13));
        int[] told = new int[1];
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(yard.o), "the place is loading")).thenExecute(() -> logs.forEach(p -> {
            level.setBlockAndUpdate(p.above(), Blocks.AIR.defaultBlockState());
            // a log that stands alone goes out under its char: boards burn on
            level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
            Fires.light(level, p, cause(true));
        })).thenWaitUntil(() -> t.assertTrue(logs.stream().allMatch(p -> LEFT.containsKey(p) && LEFT.get(p).getLast() <= .8f), "they burn")).thenExecute(() -> {
            told[0] = logs.stream().mapToInt(p -> LEFT.get(p).size()).sum();
            yard.hold(false);
        }).thenWaitUntil(() -> {
            var map = level.getChunkSource().chunkMap;
            t.assertTrue(map.getVisibleChunkIfPresent(yard.chunk.toLong()) == null && !map.pendingUnloads.containsKey(yard.chunk.toLong()), "the chunk is still in memory");
        }).thenExecute(() -> yard.hold(true)).thenWaitUntil(() -> t.assertTrue(logs.stream().mapToInt(p -> LEFT.get(p).size()).sum() >= told[0] + 4, "they burn on")).thenExecute(() -> {
            for (BlockPos p : logs) for (int i = 1; i < LEFT.get(p).size(); i++) t.assertTrue(LEFT.get(p).get(i) < LEFT.get(p).get(i - 1), "told twice: " + LEFT.get(p));
            Fires.douse(level, yard.o.offset(3, 1, 13), 8, 1);
            yard.hold(false);
        }).thenSucceed();
    }

    /** Blocks written past the world: their fire goes with them; a wind blows out what it denies. */
    @GameTest(template = "pad", timeoutTicks = 100)
    public static void aGustForgetsWhatIsGoneAndBlowsOutTheRest(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos a = t.absolutePos(new BlockPos(1, 2, 1)), gone = a, blown = a.above(3), stays = a.above(6);
        LevelChunk chunk = level.getChunkAt(a);
        for (BlockPos p : new BlockPos[]{gone, blown, stays}) {
            level.setBlockAndUpdate(p, Blocks.OAK_LOG.defaultBlockState());
            Fires.light(level, p, cause(true));
        }
        t.assertTrue(Fires.touched(chunk), "a chunk that burns is touched");
        chunk.getSection(chunk.getSectionIndex(gone.getY())).setBlockState(gone.getX() & 15, gone.getY() & 15, gone.getZ() & 15, Blocks.STONE.defaultBlockState());
        Fires.gust(level, chunk, p -> !p.equals(blown));
        t.assertTrue(!Fires.burns(level, gone), "stone burns where a log stood");
        t.assertTrue(!Fires.burns(level, blown), "it is not blown out");
        t.assertTrue(Fires.burns(level, stays), "what the wind leaves burns on");
        Fires.gust(level, chunk, p -> false);
        t.succeed();
    }

    /** At the edge of what is in memory it stands lit, and catches when the world round it is there. */
    @GameTest(template = "pad", timeoutTicks = 2000)
    public static void aLightAtTheEdgeWaits(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        ChunkPos far = new ChunkPos((t.absolutePos(BlockPos.ZERO).getX() >> 4) + 4000, 0);
        LevelChunk chunk = level.getChunk(far.x, far.z);
        BlockPos a = new BlockPos(far.getMinBlockX(), 100, far.getMinBlockZ());
        // past the world: a block set as usual, and what mods add to that, asks for its neighbours and loads the next chunk
        chunk.getSection(chunk.getSectionIndex(a.getY())).setBlockState(a.getX() & 15, a.getY() & 15, a.getZ() & 15, Blocks.WHITE_WOOL.defaultBlockState());
        t.assertTrue(level.getChunkSource().getChunkNow(far.x - 1, far.z) == null, "a neighbour is there before the light");
        Fires.light(level, a, cause(true));
        t.assertTrue(Fires.burns(level, a), "it does not stand lit");
        t.assertTrue(level.getChunkSource().getChunkNow(far.x - 1, far.z) == null, "a neighbour was loaded");
        t.assertTrue(chunk.writeAttachmentsToNBT(level.registryAccess()).contains("zentix_effects:burnt"), "it is not saved");
        Own.hold(t, far.x - 2, far.z - 2, far.x + 2, far.z + 2);
        t.succeedWhen(() -> t.assertTrue(level.getBlockState(a).isAir(), "the wool has not burnt away"));
    }

    @GameTest(template = "pad", timeoutTicks = 100)
    public static void aFlashLightsWhatSeesIt(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos a = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(a.east(2), Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(a.west(1), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(a.west(2), Blocks.WHITE_WOOL.defaultBlockState());
        Fires.heat(level, new Heat.Pulse(Vec3.atCenterOf(a), 40e6, .2, 6), cause(true));
        t.assertTrue(Fires.burns(level, a.east(2)), "what the flash sees burns");
        t.assertTrue(!Fires.burns(level, a.west(2)), "what stands behind stone does not");
        t.succeed();
    }

    @GameTest(template = "pad", timeoutTicks = 1200)
    public static void smokeChokesAHeadUnderTheCeiling(GameTestHelper t) {
        // a stone room 3 by 3 and 3 high with a log burning in it
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 1; y < 6; y++)
            t.setBlock(x, y, z, x == 0 || z == 0 || x == 4 || z == 4 || y == 1 || y == 5 ? Blocks.STONE : Blocks.AIR);
        t.setBlock(1, 2, 1, Blocks.OAK_LOG);
        t.setBlock(1, 3, 1, Blocks.OAK_LOG);
        var tall = t.spawnWithNoFreeWill(EntityType.ENDERMAN, 3, 2, 3);
        for (int y = 2; y < 4; y++) Fires.light(t.getLevel(), t.absolutePos(new BlockPos(1, y, 1)), cause(true));
        t.succeedWhen(() -> t.assertTrue(tall.getAirSupply() < tall.getMaxAirSupply(), "the smoke is breathed like air"));
    }

    // the fires of a world have one clock: tests that hurry it run apart from the others

    /** Rooms are kept until a block round them becomes another, also by a change that wakes no neighbour. */
    @GameTest(template = "pad", batch = "fires_hurried", skyAccess = true)
    public static void aHoleInTheRoofLetsTheSmokeOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 1; y < 6; y++)
            t.setBlock(x, y, z, x == 0 || z == 0 || x == 4 || z == 4 || y == 1 || y == 5 ? Blocks.STONE : Blocks.AIR);
        for (int y = 2; y < 4; y++) {
            t.setBlock(1, y, 1, Blocks.OAK_LOG);
            Fires.light(level, t.absolutePos(new BlockPos(1, y, 1)), cause(true));
        }
        Vec3 head = t.absoluteVec(new Vec3(2.5, 4.9, 2.5));
        // a log that has just caught smokes little: the time it takes to burn well
        Field.of(level).hurry(80);
        t.assertTrue(Fires.smoke(level, head) > 0, "the room fills");
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) level.setBlock(t.absolutePos(new BlockPos(x, 5, z)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Field.of(level).hurry(15);
        t.assertTrue(Fires.smoke(level, head) == 0, "the smoke is out");
        for (int y = 2; y < 4; y++) Fires.douse(level, t.absolutePos(new BlockPos(1, y, 1)), 1, 1);
        t.succeed();
    }

    /** On a thread of the laws, where it works, or in the tick, where no thread is free. */
    @GameTest(template = "pad", batch = "fires_hurried", skyAccess = true)
    public static void aHouseBurnsTheSameBesideTheTickAndInIt(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos o = t.absolutePos(new BlockPos(0, 1, 0));
        List<List<String>> ways = new ArrayList<>();
        // a hurry ends with a step begun: so both begin with one
        Field.of(level).hurry(6);
        for (boolean aside : new boolean[]{false, true}) {
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(4, 5, 4))) {
                boolean wall = p.getX() == o.getX() || p.getZ() == o.getZ() || p.getX() == o.getX() + 4 || p.getZ() == o.getZ() + 4 || p.getY() == o.getY() + 4;
                level.setBlockAndUpdate(p, (p.getY() == o.getY() + 5 || !wall ? Blocks.AIR : p.getY() == o.getY() + 2 ? Blocks.GLASS : Blocks.OAK_PLANKS).defaultBlockState());
            }
            Fires.light(level, o.offset(0, 1, 2), cause(true));
            List<String> seen = new ArrayList<>();
            // looks at rooms and glow come every sixth step: both begin at the same one
            for (int i = 0; i < 90; i++) {
                Field.of(level).hurry(6, aside);
                StringBuilder all = new StringBuilder();
                for (BlockPos p : BlockPos.betweenClosed(o, o.offset(4, 5, 4))) all.append(level.getBlockState(p).isAir() ? ' ' : Fires.burns(level, p) ? '*' : '#');
                seen.add(all.toString());
            }
            ways.add(seen);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(4, 5, 4))) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
            // the shut air under the platform keeps the warmth of the first for some minutes
            Field.of(level).hurry(1200, aside);
        }
        t.assertTrue(ways.get(0).stream().distinct().count() > 10, "it burns: " + ways.get(0));
        for (int i = 0; i < ways.get(0).size(); i++) t.assertTrue(ways.get(0).get(i).equals(ways.get(1).get(i)), "after " + 6 * (i + 1) + " s it is another beside the tick:\n" + ways.get(0).get(i) + "\n" + ways.get(1).get(i));
        t.succeed();
    }

    /** Every thread of the laws is busy and the law is asked for in every tick: the fire goes on in the tick. */
    @GameTest(template = "pad", batch = "fires_alone", timeoutTicks = 400)
    public static void aFireBurnsWithNoThreadToSpare(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        CountDownLatch busy = new CountDownLatch(1);
        for (int i = 0; i < Cores.laws(); i++) WorkBudget.background("fire", () -> {
            try {
                return busy.await(60, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                return false;
            }
        });
        BlockPos at = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(at.below(), Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.SHORT_GRASS.defaultBlockState());
        Fires.light(level, at, cause(true));
        t.assertTrue(Fires.burns(level, at), "it burns");
        t.onEachTick(() -> Field.of(level).held());
        t.runAtTickTime(300, () -> {
            busy.countDown();
            t.assertTrue(level.getBlockState(at).isAir(), "the grass has burnt away");
            t.succeed();
        });
    }

    @GameTest(template = "pad", batch = "fires_hurried")
    public static void aNewBlockInABurntPlaceIsNew(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos at = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(at, Blocks.OAK_LOG.defaultBlockState());
        Fires.light(level, at, cause(true));
        // a log alone burns for up to 245 s
        Field.of(level).hurry(260);
        t.assertTrue(!Fires.burns(level, at), "it burnt out");
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(at, Blocks.OAK_LOG.defaultBlockState());
        Fires.light(level, at, cause(true));
        t.assertTrue(Fires.burns(level, at), "a fresh log burns");
        Fires.douse(level, at, 1, 1);
        t.succeed();
    }

    @GameTest(template = "pad", batch = "fires_hurried")
    public static void fuelBurnsOnStoneRunsDownAndGoesOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos o = t.absolutePos(new BlockPos(0, 1, 0));
        // a step: the fuel lands on it and runs down
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) for (int y = 0; y < 2; y++) level.setBlockAndUpdate(o.offset(x, y, z), (y == 0 || x < 2 ? Blocks.STONE : Blocks.AIR).defaultBlockState());
        Fires.heat(level, new Heat.Fall(Heat.Fuel.LIQUID, 5, Vec3.atCenterOf(o.offset(1, 4, 2)), 1.3), cause(true));
        int low = 0, high = 0;
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) {
            if (Fires.burns(level, o.offset(x, 1, z)) && x >= 2) low++;
            if (Fires.burns(level, o.offset(x, 2, z)) && x < 2) high++;
        }
        t.assertTrue(low > 0 && high > 0 && low + high == 5, low + " burn below, " + high + " above");
        Fires.douse(level, o.offset(2, 1, 2), 3, 1);
        Field.of(level).hurry(30);
        int after = Field.of(level).burning();
        t.assertTrue(after >= 5, "water does not put fuel out: " + after);
        Field.of(level).hurry(120);
        for (BlockPos p : BlockPos.betweenClosed(o, o.offset(4, 3, 4))) t.assertTrue(!Fires.burns(level, p), "it burnt out");
        t.succeed();
    }

    @GameTest(template = "pad", batch = "fires_ruled")
    public static void theWorldsRulePutsItOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos a = t.absolutePos(new BlockPos(2, 2, 2));
        for (int i = 0; i < 3; i++) level.setBlockAndUpdate(a.above(i), Blocks.OAK_PLANKS.defaultBlockState());
        Fires.light(level, a, cause(true));
        t.assertTrue(Fires.burns(level, a), "it is lit");
        var rule = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        rule.set(false, level.getServer());
        Own.after(t, () -> rule.set(true, level.getServer()));
        t.startSequence().thenWaitUntil(() -> t.assertTrue(!Fires.burns(level, a), "it goes on")).thenExecute(() -> {
            Fires.light(level, a, cause(true));
            t.assertTrue(!Fires.burns(level, a) && !level.getBlockState(a).isAir(), "nothing is lit while the rule is off");
        }).thenSucceed();
    }

    /** A floor in the air with every kind of fire on it, and with what burns and is no fire to put out. */
    private static final class Yard {
        private static final int KEPT = 8;
        final ServerLevel level;
        final ChunkPos chunk;
        final BlockPos o;
        final Map<BlockPos, BlockState> kept = new HashMap<>();

        Yard(ServerLevel level, ChunkPos chunk) {
            this.level = level;
            this.chunk = chunk;
            o = new BlockPos(chunk.getMinBlockX(), 150, chunk.getMinBlockZ());
            hold(true);
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.getChunk(chunk.x + x, chunk.z + z);
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(15, 0, 15))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
            for (BlockPos p : BlockPos.betweenClosed(o.offset(1, 1, 1), o.offset(4, 3, 4))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
            for (int x = 1; x < 5; x++) {
                level.setBlockAndUpdate(o.offset(x, 1, 13), Blocks.OAK_LOG.defaultBlockState());
                level.setBlockAndUpdate(o.offset(x, 2, 13), Blocks.FIRE.defaultBlockState());
            }
            keep(1, 1, Blocks.TORCH.defaultBlockState());
            keep(3, 1, Blocks.CANDLE.defaultBlockState().setValue(BlockStateProperties.LIT, true));
            keep(5, 1, Blocks.CAMPFIRE.defaultBlockState());
            keep(7, 1, Blocks.JACK_O_LANTERN.defaultBlockState());
            keep(9, 1, Blocks.NETHERRACK.defaultBlockState());
            keep(9, 2, Blocks.FIRE.defaultBlockState());
            keep(11, 1, Blocks.SOUL_SAND.defaultBlockState());
            keep(11, 2, Blocks.SOUL_FIRE.defaultBlockState());
            keep(14, 0, Blocks.LAVA.defaultBlockState());
        }

        private void keep(int x, int y, BlockState s) {
            level.setBlockAndUpdate(o.offset(x, y, KEPT), s);
            kept.put(o.offset(x, y, KEPT), s);
        }

        void hold(boolean on) {
            for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.setChunkForced(chunk.x + x, chunk.z + z, on);
        }

        void light() {
            for (int x = 1; x < 5; x++) Fires.light(level, o.offset(x, 1, 1), cause(true));
            Fires.heat(level, new Heat.Fall(Heat.Fuel.LIQUID, 60, Vec3.atCenterOf(o.offset(11, 3, 3)), 2), cause(true));
        }

        /** Burning blocks, burning fuel, the game's fires. */
        int[] burn() {
            int[] n = new int[3];
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(15, 5, 15))) {
                if (Fires.burns(level, p)) n[level.getBlockState(p).isAir() ? 1 : 0]++;
                if (level.getBlockState(p).is(Blocks.FIRE) && !kept.containsKey(p)) n[2]++;
            }
            return n;
        }

        int wood() {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(o, o.offset(15, 5, 15))) if (level.getBlockState(p).is(BlockTags.PLANKS) || level.getBlockState(p).is(Blocks.OAK_LOG)) n++;
            return n;
        }

        void allBurns(GameTestHelper t) {
            int[] n = burn();
            t.assertTrue(n[0] > 0 && n[1] > 0 && n[2] > 0, "not all kinds burn: " + Arrays.toString(n));
        }

        void nothingBurns(GameTestHelper t, String when) {
            int[] n = burn();
            t.assertTrue(n[0] + n[1] + n[2] == 0, when + " there burn blocks, fuel, the game's fires: " + Arrays.toString(n));
            kept.forEach((p, s) -> t.assertTrue(level.getBlockState(p).is(s.getBlock()), when + " gone: " + s));
            t.assertTrue(level.getBlockState(o.offset(3, 1, KEPT)).getValue(BlockStateProperties.LIT) && level.getBlockState(o.offset(5, 1, KEPT)).getValue(BlockStateProperties.LIT), when + " a candle or a campfire is out");
        }
    }

    /** Of each fire of the game that a command takes out a block log is told, under the name of who asked; not of those that stay. */
    @GameTest(template = "pad", batch = "fires_put_out_told", timeoutTicks = 2400)
    public static void aLogHearsOfFiresPutOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos wood = t.absolutePos(new BlockPos(2, 2, 2)), hearth = wood.east(2);
        level.setBlockAndUpdate(wood, Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(wood.above(), Blocks.FIRE.defaultBlockState());
        level.setBlockAndUpdate(hearth, Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(hearth.above(), Blocks.FIRE.defaultBlockState());
        var who = new net.neoforged.neoforge.common.util.FakePlayer(level, new com.mojang.authlib.GameProfile(UUID.randomUUID(), "asks"));
        List<String> told = new ArrayList<>();
        Own.log(t, (l, at, was, now, held, cause) -> {
            if (l == level && at.closerThan(wood, 5)) told.add(at.toShortString() + was.getBlock() + now.getBlock() + cause.origin() + cause.player());
        });
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(wood), "the place is loading"))
                .thenExecute(() -> PutOut.all(level.getServer(), who, x -> {}))
                .thenWaitUntil(() -> t.assertTrue(!level.getBlockState(wood.above()).is(Blocks.FIRE), "it still burns")).thenIdle(5)
                .thenExecute(() -> {
                    t.assertTrue(level.getBlockState(hearth.above()).is(Blocks.FIRE), "the hearth is out");
                    t.assertTrue(told.equals(List.of(wood.above().toShortString() + Blocks.FIRE + Blocks.AIR + Base.id("clearfire") + who.getUUID())), "told: " + told);
                }).thenSucceed();
    }

    /** Fires of every kind, here and in a chunk that lies in the save: one word puts them out for good, and leaves hearths and lamps. */
    @GameTest(template = "pad", batch = "fires_put_out", timeoutTicks = 60000)
    public static void everyFireIsPutOutForGood(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        int x = t.absolutePos(BlockPos.ZERO).getX() >> 4;
        Yard here = new Yard(level, new ChunkPos(x + 5000, 0)), away = new Yard(level, new ChunkPos(x + 5100, 0));
        int[] wood = new int[2];
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(here.o) && level.isPositionEntityTicking(away.o), "the place is loading")).thenExecute(() -> {
            here.light();
            away.light();
        }).thenIdle(200).thenExecute(() -> {
            here.allBurns(t);
            away.allBurns(t);
            away.hold(false);
        }).thenWaitUntil(() -> {
            var map = level.getChunkSource().chunkMap;
            t.assertTrue(map.getVisibleChunkIfPresent(away.chunk.toLong()) == null && !map.pendingUnloads.containsKey(away.chunk.toLong()), "the far chunk is still in memory");
        }).thenExecute(() -> {
            here.allBurns(t);
            Fires.out(level.getServer());
        }).thenIdle(20).thenExecute(() -> {
            here.nothingBurns(t, "after the word");
            t.assertTrue(level.getChunkSource().getChunkNow(away.chunk.x, away.chunk.z) == null, "the far chunk was loaded for it");
            wood[0] = here.wood();
            away.hold(true);
        }).thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(away.o), "the far chunk is loading")).thenIdle(40).thenExecute(() -> {
            away.nothingBurns(t, "back from the save");
            wood[1] = away.wood();
        }).thenIdle(2400).thenExecute(() -> {
            here.nothingBurns(t, "two minutes later");
            away.nothingBurns(t, "two minutes later");
            t.assertTrue(wood[0] > 0 && wood[1] > 0 && here.wood() == wood[0] && away.wood() == wood[1], "wood went on burning away");
            // what is lit from now on burns
            here.light();
            t.assertTrue(here.burn()[0] > 0 && here.burn()[1] > 0, "nothing can be lit any more");
            Fires.out(level.getServer());
            here.hold(false);
            away.hold(false);
        }).thenSucceed();
    }

    /** A wall that breaks off while the word is still on its way takes no flame along. */
    @GameTest(template = "pad", batch = "fires_put_out_falling", timeoutTicks = 400)
    public static void whatFallsMeanwhileIsPutOutToo(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos from = t.absolutePos(new BlockPos(1, 4, 1)), to = t.absolutePos(new BlockPos(3, 2, 3));
        Cause cause = cause(true);
        level.setBlockAndUpdate(from, Blocks.OAK_LOG.defaultBlockState());
        t.startSequence().thenIdle(2).thenExecute(() -> {
            Fires.light(level, from, cause);
            Fires.out(level.getServer());
            t.assertTrue(Fires.burns(level, from), "it is out before a step was made: the test sees nothing");
            Fires.moved(level, from, null, 1, cause);
            level.setBlockAndUpdate(from, Blocks.AIR.defaultBlockState());
        }).thenIdle(20).thenExecute(() -> {
            level.setBlockAndUpdate(to, Blocks.OAK_LOG.defaultBlockState());
            Fires.moved(level, from, to, 1, cause);
            t.assertTrue(!Fires.burns(level, to), "it lands burning");
        }).thenIdle(100).thenExecute(() -> t.assertTrue(!Fires.burns(level, to), "it lights again")).thenSucceed();
    }

    /** The game's fire on a craft burns by the game, and goes with the others. Without Sable there is nothing to see. */
    @GameTest(template = "pad", batch = "fires_put_out_craft", timeoutTicks = 2400)
    public static void fireOnACraftIsPutOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        if (Own.noCraft(t)) return;
        BlockPos c = t.absolutePos(new BlockPos(1, 2, 1));
        BlockPos[] fire = {null};
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(c), "the place is loading")).thenExecute(() -> {
            for (BlockPos p : BlockPos.betweenClosed(c, c.offset(2, 0, 2))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
            var server = level.getServer();
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack().withLevel(level),
                    "sable assemble area %d %d %d %d %d %d".formatted(c.getX(), c.getY(), c.getZ(), c.getX() + 2, c.getY(), c.getZ() + 2));
        }).thenWaitUntil(() -> {
            var plot = Craft.plotBlocksAt(level, Vec3.atCenterOf(c.offset(1, 0, 1)));
            t.assertTrue(!plot.isEmpty() && level.getBlockState(plot.getFirst()).is(Blocks.OAK_PLANKS), "no craft yet");
            fire[0] = plot.getFirst().above();
        }).thenExecute(() -> {
            level.setBlock(fire[0], Blocks.FIRE.defaultBlockState(), 2);
            t.assertTrue(level.getBlockState(fire[0]).is(Blocks.FIRE), "no fire on the craft");
            Fires.out(level.getServer());
        }).thenIdle(5).thenExecute(() -> t.assertTrue(level.getBlockState(fire[0]).isAir() && level.getBlockState(fire[0].below()).is(Blocks.OAK_PLANKS), "the craft burns on")).thenSucceed();
    }

    @GameTest(template = "pad", batch = "fires_hurried", skyAccess = true)
    public static void smokeGoesWithTheFire(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        for (BlockPos p : BlockPos.betweenClosed(0, 1, 0, 4, 5, 4)) {
            boolean wall = p.getX() % 4 == 0 || p.getZ() % 4 == 0 || p.getY() % 4 == 1;
            t.setBlock(p, wall ? Blocks.STONE : Blocks.AIR);
        }
        BlockPos wool = t.absolutePos(new BlockPos(1, 2, 1)), head = t.absolutePos(new BlockPos(2, 4, 2));
        level.setBlockAndUpdate(wool, Blocks.WHITE_WOOL.defaultBlockState());
        Fires.light(level, wool, cause(true));
        Field.of(level).hurry(30);
        t.assertTrue(Fires.smoke(level, head.getCenter()) > 0, "smoke under the ceiling");
        double thick = Fires.smoke(level, head.getCenter());
        level.setBlockAndUpdate(wool, Blocks.AIR.defaultBlockState());
        // a shut room keeps what smoke it has, and gets no more; by its door it goes
        Field.of(level).hurry(5);
        t.assertTrue(Fires.smoke(level, head.getCenter()) <= 1.2 * thick, "no smoke without a fire");
        for (int y = 2; y < 4; y++) t.setBlock(2, y, 0, Blocks.AIR);
        for (int y = 4; y < 5; y++) t.setBlock(2, y, 4, Blocks.AIR);
        Field.of(level).hurry(600);
        t.assertTrue(Fires.smoke(level, head.getCenter()) < .05, "it goes by the door: " + Fires.smoke(level, head.getCenter()) + " of " + thick);
        t.succeed();
    }

    /** What is left of a house that burnt out stands: all of it has a way over faces to the ground, none hangs by an edge or by nothing. Three houses, for chance goes by the place. */
    @GameTest(template = "pad", batch = "falls_burnt_out", timeoutTicks = 40000, skyAccess = true)
    public static void nothingHangsWhereAHouseHasBurnt(GameTestHelper t) {
        burnsOut(t);
    }

    @GameTest(template = "pad", batch = "falls_burnt_out", timeoutTicks = 40000, skyAccess = true)
    public static void nothingHangsWhereAHouseHasBurntEither(GameTestHelper t) {
        burnsOut(t);
    }

    @GameTest(template = "pad", batch = "falls_burnt_out", timeoutTicks = 40000, skyAccess = true)
    public static void nothingHangsWhereAThirdHouseHasBurnt(GameTestHelper t) {
        burnsOut(t);
    }

    private static void burnsOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos at = t.absolutePos(new BlockPos(1, 2, 1));
        FireScene house = new FireScene();
        house.build(level, at);
        house.start(level, at);
        int[] rest = {0}, loose = {0};
        t.startSequence().thenIdle(200).thenWaitUntil(() -> {
            int n = Field.of(level).burning(at, 40);
            boolean look = t.getTick() % 20 == 0;
            List<BlockPos> hang = look ? hanging(level, at) : List.of();
            if (look) {
                // by nothing at all, for longer than a fall takes to be found
                boolean alone = hang.stream().anyMatch(p -> BlockPos.betweenClosedStream(p.offset(-1, -1, -1), p.offset(1, 1, 1)).filter(q -> q.distManhattan(p) <= 2 && !level.getBlockState(q).isAir()).count() == 1);
                loose[0] = alone ? loose[0] + 1 : 0;
                if (loose[0] > 10) throw new IllegalStateException("for ten seconds a block hangs by nothing: " + told(level, at, hang));
                rest[0] = n == 0 && !Destruction.falls(level, at, 40) ? rest[0] + 1 : 0;
            }
            if (t.getTick() % 1200 == 0) System.out.println(String.format("CPU %.1f ", cpu()) + "HANGS " + at.toShortString() + " minute " + t.getTick() / 1200 + ": " + n + " burn, " + stands(level, at) + " stand, " + told(level, at, hang) + (n < 4 ? Field.of(level).last(at, 40) : ""));
            t.assertTrue(rest[0] > 5, n + " still burn");
            t.assertTrue(look, "looked at once a second");
            t.assertTrue(hang.isEmpty(), "hang: " + told(level, at, hang));
        }).thenSucceed();
    }

    private static int stands(ServerLevel level, BlockPos at) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(FireScene.LONG - 1, FireScene.HIGH + 5, FireScene.WIDE - 1))) if (!level.getBlockState(p).isAir()) n++;
        return n;
    }

    private static String strength(ServerLevel level, BlockPos p) {
        return Field.of(level).strength(p) < 0 ? "" : " at " + Field.of(level).strength(p) + " tenths";
    }

    private static String told(ServerLevel level, BlockPos at, List<BlockPos> hang) {
        return hang.size() + " " + hang.stream().limit(8).map(p -> p.subtract(at).toShortString() + " " + level.getBlockState(p).getBlock().getDescriptionId().substring(16) + strength(level, p)
                + BlockPos.betweenClosedStream(p.offset(-1, -1, -1), p.offset(1, 1, 1)).filter(q -> q.distManhattan(p) == 2 && !level.getBlockState(q).isAir() && !hang.contains(q)).map(q -> " by the edge of " + level.getBlockState(q).getBlock().getDescriptionId().substring(16) + " " + q.subtract(at).toShortString() + strength(level, q)).toList()).toList();
    }

    private static List<BlockPos> hanging(ServerLevel level, BlockPos at) {
        BoundingBox all = new BoundingBox(at.getX() - 1, at.getY() - 1, at.getZ() - 2, at.getX() + FireScene.LONG, at.getY() + 14, at.getZ() + FireScene.WIDE + 1);
        Set<BlockPos> stands = new HashSet<>();
        ArrayDeque<BlockPos> next = new ArrayDeque<>();
        // what fire has not touched holds at an edge too, as roofs of the game are made
        for (BlockPos p : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) if (!level.getBlockState(p).isAir() && (p.getY() == all.minY() || Field.of(level).strength(p) < 0)) next.add(p.immutable());
        // the fence the game puts round a test stands right beside the house, and what fell against it leans there by a whole face
        for (BlockPos p : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) for (Direction d : Direction.values()) if (level.getBlockState(p.relative(d)).is(Blocks.BARRIER)) next.add(p.immutable());
        while (!next.isEmpty()) {
            BlockPos p = next.poll();
            if (!all.isInside(p) || level.getBlockState(p).isAir() || !stands.add(p)) continue;
            for (Direction d : Direction.values()) next.add(p.relative(d));
            if (Field.of(level).strength(p) > 5 || Field.of(level).strength(p) < 0) for (BlockPos q : BlockPos.betweenClosed(p.offset(-1, -1, -1), p.offset(1, 1, 1))) if (q.distManhattan(p) == 2 && (Field.of(level).strength(q) > 5 || Field.of(level).strength(q) < 0)) next.add(q.immutable());
        }
        List<BlockPos> hang = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(all.minX(), all.minY(), all.minZ(), all.maxX(), all.maxY(), all.maxZ())) if (!level.getBlockState(p).isAir() && !stands.contains(p)) hang.add(p.immutable());
        return hang;
    }

    /** A burst near a fire tears its flames off: a log that has burnt for a while comes back by its coals, one just lit stays out, one behind a wall is not touched. */
    @GameTest(template = "pad", batch = "fires_blown", timeoutTicks = 400)
    public static void aBurstBlowsOutWhatHasJustCaught(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos old = t.absolutePos(new BlockPos(1, 2, 1)), young = t.absolutePos(new BlockPos(1, 2, 6)), behind = t.absolutePos(new BlockPos(6, 2, 1));
        for (BlockPos p : List.of(old, young, behind)) level.setBlockAndUpdate(p, Blocks.OAK_LOG.defaultBlockState());
        for (int y = 2; y < 6; y++) for (int z = 0; z < 4; z++) t.setBlock(4, y, z, Blocks.OBSIDIAN);
        Fires.light(level, old, cause(true));
        Fires.light(level, behind, cause(true));
        Field.of(level).hurry(50);
        Fires.light(level, young, cause(true));
        Field.of(level).hurry(1);
        t.assertTrue(Fires.burns(level, old) && Fires.burns(level, young) && Fires.burns(level, behind), "all three burn");
        Fires.heat(level, new Heat.Pulse(Vec3.atCenterOf(t.absolutePos(new BlockPos(2, 3, 3))), 1, .1, .1, 1), cause(true));
        t.assertTrue(!Fires.burns(level, old) && !Fires.burns(level, young), "its front tears their flames off");
        t.assertTrue(Fires.burns(level, behind), "a wall keeps it off");
        boolean[] back = {false};
        for (int s = 0; s < 70; s++) {
            Field.of(level).hurry(1);
            back[0] |= Fires.burns(level, old);
            t.assertTrue(!Fires.burns(level, young), "what had just caught is out");
        }
        t.assertTrue(back[0], "coals light it again");
        t.succeed();
    }

    /** s of work of the game's own threads since the start: what a whole fire costs is seen by it in a minute, where the town of FireBench takes ten. */
    private static double cpu() {
        var threads = java.lang.management.ManagementFactory.getThreadMXBean();
        long all = 0;
        for (long id : threads.getAllThreadIds()) all += Math.max(0, threads.getThreadCpuTime(id));
        return all / 1e9;
    }

    /** Fire and falls joined: a house burns, its roof comes down, and nothing hangs or burns on for ever. By the coals under what fell a log may catch a quarter of an hour later. */
    @GameTest(template = "pad", batch = "falls", timeoutTicks = 12000)
    public static void aHouseBurnsAndItsRoofFalls(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos at = t.absolutePos(new BlockPos(1, 2, 1));
        FireScene house = new FireScene();
        house.build(level, at);
        house.start(level, at);
        BlockPos ridge = at.offset(FireScene.LONG / 2, FireScene.HIGH + 1 + FireScene.WIDE / 2, FireScene.WIDE / 2);
        t.assertTrue(!level.getBlockState(ridge).isAir(), "the ridge is there");
        // without the physics library a beam holds until it has burnt away, so a roof may outlast the fire
        // five minutes of fire in one
        boolean[] burnt = {false};
        t.onEachTick(() -> {
            if (Field.of(level).burning(at, 40) > 20) burnt[0] = true;
            if (t.getTick() % 10 == 0) Field.of(level).hurry(2);
        });
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.getBlockState(ridge).isAir() || Boolean.getBoolean("zentix.physics.off") && burnt[0] && Field.of(level).burning(at, 40) == 0, "the ridge stands, " + Field.of(level).burning(at, 40) + " burn"))
                .thenWaitUntil(() -> t.assertTrue(Field.of(level).burning(at, 40) == 0 && !Destruction.falls(level, at, 40), Field.of(level).burning(at, 40) + " still burn: " + Field.of(level).last(at, 40)))
                .thenExecute(() -> System.out.println("LAB a house was out after " + t.getTick() / 4 + " s"))
                .thenSucceed();
    }
}
