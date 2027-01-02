package ua.zentix.lab;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.ImposterProtoChunk;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.*;
import ua.zentix.base.inside.EventsCheck;
import ua.zentix.base.inside.GrainsCheck;

/** The shared types at work in a world. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BaseGameTests {
    private static final Running.Type<Integer> NUMBER = Running.type(Base.id("test_number"), ByteBufCodecs.VAR_INT.cast());
    private static final Running.Watcher<Integer>[] WATCHER = watcher();
    private static final Running.News WORD = Running.news(Base.id("test_word")), OTHER = Running.news(Base.id("test_other"));
    private static final AtomicInteger UNITS = new AtomicInteger();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static Running.Watcher<Integer>[] watcher() {
        Running.Watcher[] now = new Running.Watcher[1];
        Running.watch(NUMBER, new Running.Watcher<>() {
            @Override public void began(Running.Shown<Integer> e) { now[0].began(e); }
            @Override public void changed(Running.Shown<Integer> e, Integer before) { now[0].changed(e, before); }
            @Override public void ended(Running.Shown<Integer> e) { now[0].ended(e); }
        });
        WorkBudget.lane(Base.id("test"), 200, .1, server -> UNITS.getAndUpdate(n -> Math.max(0, n - 1)) > 1);
        return now;
    }

    private static Cause cause() {
        return Cause.of(Base.id("test"), null, null, WorldRules.ALL);
    }

    private static void is(GameTestHelper t, Block b, Material m) {
        BlockFacts f = BlockFacts.of(b.defaultBlockState());
        t.assertTrue(f.material() == m, b + " is " + f.material().name() + ", not " + m.name());
    }

    /** What the game does while a tick has time for it had minutes here: the schedule of a server that ticks without pauses ran ahead of the clock. */
    @GameTest(template = "pad", batch = "clock")
    public static void aTickHasTheTimeOfOneTick(GameTestHelper test) {
        test.runAfterDelay(90, () -> {
            long left = test.getLevel().getServer().getNextTickTime() - Util.getNanos();
            test.assertTrue(left <= 50_000_000, "this tick has " + left / 1_000_000 + " ms");
            test.succeed();
        });
    }

    /** A library alone gives a server no command: a mod asks for it. */
    @GameTest(template = "pad")
    public static void noCommandUntilAModAsks(GameTestHelper t) {
        t.assertTrue(t.getLevel().getServer().getCommands().getDispatcher().getRoot().getChild("clearsmoke") == null, "nobody asked for it");
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void everyBlockHasFacts(GameTestHelper t) {
        for (Block b : BuiltInRegistries.BLOCK) for (BlockState s : b.getStateDefinition().getPossibleStates()) {
            BlockFacts f = BlockFacts.of(s);
            t.assertTrue(f == BlockFacts.of(s) && f.fuel() >= 0 && f.mass() >= 0, s + " has no steady facts");
        }
        is(t, Blocks.OAK_PLANKS, Material.BOARDS);
        is(t, Blocks.OAK_LOG, Material.LOG);
        is(t, Blocks.CHEST, Material.GOODS);
        is(t, Blocks.BOOKSHELF, Material.GOODS);
        is(t, Blocks.WHITE_WOOL, Material.GOODS);
        is(t, Blocks.OAK_DOOR, Material.DOOR);
        is(t, Blocks.OAK_FENCE, Material.FENCE);
        is(t, Blocks.OAK_LEAVES, Material.LEAVES);
        is(t, Blocks.SHORT_GRASS, Material.PLANT);
        is(t, Blocks.WHEAT, Material.PLANT);
        is(t, Blocks.TORCH, Material.TRIFLE);
        is(t, Blocks.GLASS, Material.GLASS);
        is(t, Blocks.RED_STAINED_GLASS_PANE, Material.GLASS);
        is(t, Blocks.BRICKS, Material.BRICK);
        is(t, Blocks.BRICK_STAIRS, Material.BRICK);
        is(t, Blocks.COBBLESTONE, Material.MASONRY);
        is(t, Blocks.STONE_BRICKS, Material.MASONRY);
        is(t, Blocks.WHITE_CONCRETE, Material.CONCRETE);
        is(t, Blocks.IRON_BLOCK, Material.METAL);
        is(t, Blocks.STONE, Material.ROCK);
        is(t, Blocks.DIAMOND_ORE, Material.ROCK);
        is(t, Blocks.GRASS_BLOCK, Material.SOIL);
        is(t, Blocks.SAND, Material.SOIL);
        is(t, Blocks.BEDROCK, Material.FIRM);
        is(t, Blocks.BARRIER, Material.FIRM);
        is(t, Blocks.OBSIDIAN, Material.FIRM);
        is(t, Blocks.ANVIL, Material.FIRM);
        is(t, Blocks.LIGHT, Material.AIR);
        is(t, Blocks.END_PORTAL, Material.AIR);
        is(t, Blocks.NETHER_PORTAL, Material.TRIFLE);
        is(t, Blocks.WATER, Material.AIR);
        is(t, Blocks.FIRE, Material.AIR);
        BlockFacts planks = BlockFacts.of(Blocks.OAK_PLANKS.defaultBlockState()), slab = BlockFacts.of(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        t.assertTrue(planks.fuel() > 10 && slab.fuel() == planks.fuel() / 2 && !planks.alive(), "boards burn by their mass");
        t.assertTrue(BlockFacts.of(Blocks.CRIMSON_PLANKS.defaultBlockState()).fuel() == 0 && BlockFacts.of(Blocks.STONE.defaultBlockState()).fuel() == 0, "what does not burn has no fuel");
        t.assertTrue(BlockFacts.of(Blocks.OAK_LEAVES.defaultBlockState()).alive(), "leaves are alive");
        t.assertTrue(BlockFacts.of(Blocks.WATER.defaultBlockState()).wet() && BlockFacts.of(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.WATERLOGGED, true)).wet() && !planks.wet() && !BlockFacts.AIR.wet(), "water is not air");
        t.succeed();
    }

    /** Alone: a neighbour test that asked for a shot earlier in the tick would hide what is placed here. */
    @GameTest(template = "pad", batch = "windowremembers")
    public static void windowRemembers(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
        var box = new BoundingBox(p).inflatedBy(20);
        BlockWindow.Shot shot = BlockWindow.shot(level, box);
        t.assertTrue(shot.at(p.getX(), p.getY(), p.getZ()).is(Blocks.BRICKS) && shot.current(level, p.getX(), p.getY(), p.getZ()), "the shot shows the block");
        for (BlockPos q : BlockPos.betweenClosed(p.offset(-20, -4, -20), p.offset(20, 6, 20))) {
            if (level.getChunkSource().getChunkNow(q.getX() >> 4, q.getZ() >> 4) == null) t.assertTrue(!shot.known(q.getX(), q.getY(), q.getZ()), "a chunk not ready is unknown");
            else t.assertTrue(shot.at(q.getX(), q.getY(), q.getZ()) == level.getBlockState(q), "the shot is the world at " + q);
        }
        BlockWriter.of(level, cause()).set(new BlockWriter.Portion().add(p, Blocks.BRICKS.defaultBlockState(), Blocks.AIR.defaultBlockState()));
        t.assertTrue(shot.at(p.getX(), p.getY(), p.getZ()).is(Blocks.BRICKS) && !shot.current(level, p.getX(), p.getY(), p.getZ()), "it stays as it was and says so");
        t.assertTrue(BlockWindow.shot(level, box).at(p.getX(), p.getY(), p.getZ()).isAir(), "a new shot in the same tick sees our change");
        t.assertTrue(shot.facts(box.maxX() + 1, p.getY(), p.getZ()) == BlockFacts.UNKNOWN, "outside is unknown");
        var gone = new LongOpenHashSet(new long[]{p.asLong()});
        t.assertTrue(BlockWindow.without(shot, gone).facts(p.getX(), p.getY(), p.getZ()) == BlockFacts.AIR, "a removed block is air");
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void claimsAreAsked(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        Cause cause = cause();
        int[] asked = {0};
        java.util.function.Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (!cause.equals(OwnExplosions.cause(e.getExplosion()))) return;
            t.assertTrue(OwnExplosions.question(e.getExplosion()) && OwnExplosions.is(e.getExplosion()), "a question is known as one");
            asked[0]++;
            e.getAffectedBlocks().removeIf(q -> q.getY() == p.getY() && q.getX() >> 4 == p.getX() >> 4 && q.getZ() >> 4 == p.getZ() >> 4);
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, claim);
        try {
            BlockState brick = Blocks.BRICKS.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
            level.setBlockAndUpdate(p, brick);
            level.setBlockAndUpdate(p.above(), brick);
            var writer = BlockWriter.of(level, cause);
            t.assertTrue(writer.set(new BlockWriter.Portion().add(p, brick, air).add(p.above(), brick, air)).equals(List.of(p.above())) && level.getBlockState(p).is(Blocks.BRICKS), "what stands beside a refused place in its chunk is not refused");
            int before = asked[0];
            t.assertTrue(!writer.may(p) && asked[0] == before, "a refused place is not asked about again");
            writer.close(p);
            t.assertTrue(!writer.may(p.above(2)) && !BlockWriter.of(level, cause).may(p.above(2)) && asked[0] == before, "a chunk closed to the event is closed to all its writers, unasked");
            BlockPos far = p.offset(100_000, 0, 0);
            t.assertTrue(!writer.may(far) && level.getChunkSource().getChunkNow(far.getX() >> 4, far.getZ() >> 4) == null, "a chunk not in memory is refused and not loaded");
            var other = BlockWriter.of(level, cause());
            t.assertTrue(other.set(new BlockWriter.Portion().add(p, Blocks.STONE.defaultBlockState(), air)).isEmpty(), "a block that is another now is left");
            t.assertTrue(other.set(new BlockWriter.Portion().add(p, brick, air)).equals(List.of(p)), "nobody minds another event");
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        t.succeed();
    }

    /** Mods that answer an explosion with splinters, thrown blocks, sounds or a blast of their own leave the world as it was when it is only a question. */
    @GameTest(template = "pad", batch = "aquestionisquiet")
    public static void aQuestionIsQuiet(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2)), chest = p.east();
        level.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        // the chunks round a place must be there, or nobody is asked
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
        Cause cause = cause();
        int[] heard = new int[4];
        java.util.function.Consumer<ExplosionEvent.Detonate> loud = e -> {
            if (!cause.equals(OwnExplosions.cause(e.getExplosion()))) return;
            heard[0]++;
            if (e.getExplosion().interactsWithBlocks()) heard[1]++;
            net.minecraft.world.entity.item.FallingBlockEntity.fall(level, p, level.getBlockState(p));
            level.destroyBlock(chest, true);
            level.playSound(null, p, net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value(), net.minecraft.sounds.SoundSource.BLOCKS, 1, 1);
            level.explode(null, p.getX(), p.getY(), p.getZ(), 3, net.minecraft.world.level.Level.ExplosionInteraction.BLOCK);
        };
        java.util.function.Consumer<ExplosionEvent.Start> second = e -> heard[2]++;
        java.util.function.Consumer<net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition> sound = e -> heard[3]++;
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, loud);
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Start.class, second);
        NeoForge.EVENT_BUS.addListener(net.neoforged.neoforge.event.PlayLevelSoundEvent.AtPosition.class, sound);
        try {
            var writer = BlockWriter.of(level, cause);
            t.assertTrue(writer.may(p) && writer.may(chest) && heard[0] == 2, "allowed, for nobody protects it");
            t.assertTrue(heard[1] == 0, "the question says that it breaks blocks");
            t.assertTrue(heard[2] == 0 && heard[3] == 0, "a blast or a sound came of a question");
            t.assertTrue(level.getBlockState(p).is(Blocks.BRICKS) && level.getBlockState(chest).is(Blocks.CHEST), "a question took blocks away");
            t.assertTrue(((ChestBlockEntity) level.getBlockEntity(chest)).getItem(0).getCount() == 7, "the chest was emptied");
            t.assertTrue(level.getEntities((net.minecraft.world.entity.Entity) null, new AABB(p).inflate(4)).isEmpty(), "a question brought something into the world");
            t.assertTrue(!level.captureBlockSnapshots && level.capturedBlockSnapshots.isEmpty(), "the world still takes snapshots");
            t.assertTrue(writer.may(p) && writer.set(new BlockWriter.Portion().add(p, Blocks.BRICKS.defaultBlockState(), Blocks.AIR.defaultBlockState())).size() == 1 && heard[0] == 2,
                    "what was answered in this tick is asked again");
        } finally {
            NeoForge.EVENT_BUS.unregister(loud);
            NeoForge.EVENT_BUS.unregister(second);
            NeoForge.EVENT_BUS.unregister(sound);
        }
        level.addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(level, p.getX(), p.getY() + 1, p.getZ(), new ItemStack(Items.STICK)));
        t.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(4)).isEmpty(), "after the question nothing comes into the world");
        t.killAllEntitiesOfClass(ItemEntity.class);
        t.succeed();
    }

    /** A listener that fails leaves nothing switched off, and what the game was capturing when we asked stays its own. */
    @GameTest(template = "pad", batch = "aquestionthatfails")
    public static void aQuestionThatFailsLeavesTheWorldAsItWas(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
        level.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
        Cause cause = cause();
        java.util.function.Consumer<ExplosionEvent.Detonate> fails = e -> {
            if (!cause.equals(OwnExplosions.cause(e.getExplosion()))) return;
            level.removeBlock(p, false);
            throw new IllegalStateException("a listener of the test fails");
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, fails);
        level.captureBlockSnapshots = true;
        boolean failed = false, capturing;
        int kept;
        try {
            level.setBlock(p.above(), Blocks.STONE.defaultBlockState(), 2);
            BlockWriter.of(level, cause).may(p);
        } catch (IllegalStateException e) {
            failed = true;
        } finally {
            NeoForge.EVENT_BUS.unregister(fails);
            capturing = level.captureBlockSnapshots;
            kept = level.capturedBlockSnapshots.size();
            level.captureBlockSnapshots = false;
            level.capturedBlockSnapshots.clear();
        }
        t.assertTrue(failed && capturing && kept == 1, "the game's own capture is lost: " + capturing + ", " + kept);
        t.assertTrue(level.getBlockState(p).is(Blocks.BRICKS) && level.getBlockState(p.above()).is(Blocks.STONE), "the blocks are not as they were");
        level.addFreshEntity(new ItemEntity(level, p.getX(), p.getY() + 2, p.getZ(), new ItemStack(Items.STICK)));
        t.assertTrue(!level.getEntitiesOfClass(ItemEntity.class, new AABB(p).inflate(4)).isEmpty(), "nothing comes into the world any more");
        t.killAllEntitiesOfClass(ItemEntity.class);
        t.succeed();
    }

    /** A new chunk that becomes ready while a listener's look loads another one keeps what the game does to it then: once only, for it crosses that off its list. */
    @GameTest(template = "pad", batch = "achunkmeanwhile", timeoutTicks = 400)
    public static void aChunkFinishedDuringAQuestionKeepsItsWork(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
        Finished without = finished(level, new ChunkPos((p.getX() >> 4) + 300, (p.getZ() >> 4) + 300), Runnable::run);
        t.assertTrue(without.equals(new Finished(true, true, true)), "the game itself does not finish the chunk of this test: " + without);
        Cause cause = cause();
        boolean[] answer = new boolean[2];
        Finished with = finished(level, new ChunkPos((p.getX() >> 4) + 400, (p.getZ() >> 4) + 300), look -> {
            java.util.function.Consumer<ExplosionEvent.Detonate> reads = e -> {
                if (!cause.equals(OwnExplosions.cause(e.getExplosion()))) return;
                look.run();
                // what the listener does itself, after the chunk is finished, still goes back
                level.removeBlock(p, false);
                answer[1] = true;
            };
            level.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
            NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, reads);
            try {
                answer[0] = BlockWriter.of(level, cause).may(p);
            } finally {
                NeoForge.EVENT_BUS.unregister(reads);
            }
        });
        t.assertTrue(answer[0] && answer[1], "the question was not asked");
        t.assertTrue(with.equals(without), "a question undid what the game did to a chunk of its own: " + with);
        t.assertTrue(level.getBlockState(p).is(Blocks.BRICKS), "after the chunk the question is no longer quiet");
        t.assertTrue(!level.captureBlockSnapshots && level.capturedBlockSnapshots.isEmpty(), "the world still takes snapshots");
        t.succeed();
    }

    /** The animals of a chunk that a listener's look has just generated come into the world: the game brings them once only. */
    @GameTest(template = "pad", batch = "achunkwithanimals", timeoutTicks = 400)
    public static void aChunkMadeDuringAQuestionKeepsItsAnimals(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
        Came without = came(level, unmade(level, p), Runnable::run);
        t.assertTrue(without.equals(new Came(1, 1, 1)), "the game itself does not bring the animal of this test: " + without);
        Cause cause = cause();
        Came with = came(level, unmade(level, p), look -> {
            java.util.function.Consumer<ExplosionEvent.Detonate> reads = e -> {
                if (cause.equals(OwnExplosions.cause(e.getExplosion()))) look.run();
            };
            NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, reads);
            try {
                BlockWriter.of(level, cause).may(p);
            } finally {
                NeoForge.EVENT_BUS.unregister(reads);
            }
        });
        t.assertTrue(with.equals(new Came(1, 1, 0)), "of a new chunk's animal and what the listener throws there, not the first alone came: " + with);
        t.succeed();
    }

    /** A far chunk that is not whole yet: one that another test had made brings nothing any more. */
    private static ChunkPos unmade(ServerLevel level, BlockPos p) {
        ChunkPos at = new ChunkPos((p.getX() >> 4) + 300, (p.getZ() >> 4) + 600);
        // the second look alone is not enough: the game keeps the half-made chunk at hand for a while after the whole one is there
        while (level.getChunkSource().getChunkNow(at.x, at.z) != null || level.getChunk(at.x, at.z, ChunkStatus.SPAWN) instanceof ImposterProtoChunk) at = new ChunkPos(at.x, at.z + 40);
        return at;
    }

    private record Came(int looks, int animals, int thrown) {}

    /** What comes into the world when {@code by} has a chunk made with an animal in it and throws something there. */
    private static Came came(ServerLevel level, ChunkPos at, java.util.function.Consumer<Runnable> by) {
        var cow = EntityType.COW.create(level);
        cow.setPos(at.getMiddleBlockX(), 200, at.getMiddleBlockZ());
        ((ProtoChunk) level.getChunk(at.x, at.z, ChunkStatus.SPAWN)).addEntity(cow);
        int[] came = new int[3];
        java.util.function.Consumer<EntityJoinLevelEvent> joins = e -> {
            if (e.getEntity().getUUID().equals(cow.getUUID())) came[0]++;
            if (e.getEntity() instanceof ItemEntity && e.getEntity().chunkPosition().equals(at)) came[1]++;
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, joins);
        try {
            by.accept(() -> {
                came[2]++;
                level.getChunk(at.x, at.z);
                level.addFreshEntity(new ItemEntity(level, at.getMiddleBlockX(), 200, at.getMiddleBlockZ(), new ItemStack(Items.STICK)));
            });
        } finally {
            NeoForge.EVENT_BUS.unregister(joins);
        }
        return new Came(came[2], came[0], came[1]);
    }

    private record Finished(boolean fenceJoined, boolean waterRan, boolean torchDropped) {}

    /** A far chunk with a fence to join and water to start beside a torch becomes ready while others are loaded by {@code by}. */
    private static Finished finished(ServerLevel level, ChunkPos at, java.util.function.Consumer<Runnable> by) {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk(at.x + x, at.z + z);
        BlockPos fence = at.getBlockAt(4, 200, 8), water = at.getBlockAt(10, 200, 8), torch = water.east();
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(fence, Blocks.OAK_FENCE.defaultBlockState(), quiet);
        level.setBlock(fence.east(), Blocks.OAK_FENCE.defaultBlockState(), quiet);
        for (BlockPos floor : BlockPos.betweenClosed(water.offset(-3, -1, -3), water.offset(3, -1, 3))) level.setBlock(floor, Blocks.STONE.defaultBlockState(), quiet);
        level.setBlock(torch, Blocks.TORCH.defaultBlockState(), quiet);
        level.setBlock(water, Blocks.WATER.defaultBlockState(), quiet);
        var chunk = level.getChunk(at.x, at.z);
        for (BlockPos todo : List.of(fence, water)) chunk.addPackedPostProcess(ProtoChunk.packOffsetCoordinates(todo), level.getSectionIndex(todo.getY()));
        boolean[] dropped = new boolean[1];
        java.util.function.Consumer<EntityJoinLevelEvent> joins = e -> dropped[0] |= e.getEntity() instanceof ItemEntity i && i.getItem().is(Items.TORCH) && i.chunkPosition().equals(at);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, joins);
        try {
            by.accept(() -> {
                level.getChunkSource().addRegionTicket(TicketType.FORCED, at, 3, at);
                for (int i = 0; i < 6; i++) level.getChunk(at.x + 40 + 12 * i, at.z);
            });
            return new Finished(level.getBlockState(fence).getValue(FenceBlock.EAST), level.getFluidState(torch).is(FluidTags.WATER), dropped[0]);
        } finally {
            NeoForge.EVENT_BUS.unregister(joins);
            level.getChunkSource().removeRegionTicket(TicketType.FORCED, at, 3, at);
        }
    }

    private static @org.jetbrains.annotations.Nullable List<String> heard;
    private static BlockPos hears = BlockPos.ZERO;
    private static boolean listens;

    /** A block that changes its own place as it comes (a sponge drinks) is told of as it happened: both changes, the last one last. */
    @GameTest(template = "pad", batch = "changesaretoldinorder")
    public static void changesAreToldInTheOrderTheyHappen(GameTestHelper t) {
        if (!listens) Became.listen((l, at, was, is) -> {
            if (heard != null && at.equals(hears)) heard.add(was.getBlock() + ">" + is.getBlock());
        });
        listens = true;
        ServerLevel level = t.getLevel();
        hears = t.absolutePos(new BlockPos(3, 2, 3));
        level.setBlockAndUpdate(hears.east(), Blocks.WATER.defaultBlockState());
        heard = new ArrayList<>();
        level.setBlockAndUpdate(hears, Blocks.SPONGE.defaultBlockState());
        List<String> told = heard;
        heard = null;
        t.assertTrue(told.equals(List.of(Blocks.AIR + ">" + Blocks.SPONGE, Blocks.SPONGE + ">" + Blocks.WET_SPONGE)), "told: " + told);
        t.succeed();
    }

    /** What loses its hold in one change lies together, as the drops of an explosion do, but not with what fell far from it; nothing is lost and nothing doubled. */
    @GameTest(template = "pad", batch = "whatlosesitsholdliestogether", timeoutTicks = 2400)
    public static void whatLosesItsHoldLiesTogether(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        ChunkPos far = new ChunkPos(t.absolutePos(BlockPos.ZERO)), at = new ChunkPos(far.x + 700, far.z);
        Own.hold(t, at.x - 1, at.z - 1, at.x + 2, at.z + 1);
        List<ItemEntity> came = new ArrayList<>();
        // what comes into the world: one that lies with another does not
        java.util.function.Consumer<EntityJoinLevelEvent> joins = e -> {
            if (e.getLevel() == level && e.getEntity() instanceof ItemEntity i && i.chunkPosition().getChessboardDistance(at) <= 1) came.add(i);
        };
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, EntityJoinLevelEvent.class, joins);
        Own.after(t, () -> NeoForge.EVENT_BUS.unregister(joins));
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(at.getBlockAt(4, 200, 8)) && level.isPositionEntityTicking(at.getBlockAt(20, 200, 8)), "the place is loading")).thenExecute(() -> {
            var portion = new BlockWriter.Portion();
            BlockState plank = Blocks.OAK_PLANKS.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
            List<BlockPos> row = new ArrayList<>();
            for (int i = 0; i < 4; i++) row.add(at.getBlockAt(4 + i, 200, 8));
            BlockPos away = at.getBlockAt(4, 200, 8).east(16);
            row.add(away);
            for (BlockPos p : row) {
                level.setBlockAndUpdate(p, plank);
                level.setBlockAndUpdate(p.above(), Blocks.TORCH.defaultBlockState());
                portion.add(p, plank, air);
            }
            BlockPos wall = row.getFirst().south(4);
            level.setBlockAndUpdate(wall, plank);
            for (Direction d : List.of(Direction.NORTH, Direction.SOUTH, Direction.EAST)) level.addFreshEntity(new net.minecraft.world.entity.decoration.ItemFrame(level, wall.relative(d), d));
            portion.add(wall, plank, air);
            var writer = BlockWriter.of(level, cause());
            List<BlockPos> went = writer.set(portion);
            t.assertTrue(went.size() == row.size() + 1, "gone: " + went);
            writer.wake(went);
        }).thenIdle(2).thenExecute(() -> {
            // frames are looked at as the tick ends
            t.assertTrue(heaps(came, Items.TORCH).equals(List.of(1, 4)), "torches lie in " + heaps(came, Items.TORCH) + ", not four together and the far one alone");
            t.assertTrue(heaps(came, Items.ITEM_FRAME).equals(List.of(3)), "three frames of one wall came down in " + heaps(came, Items.ITEM_FRAME));
            came.forEach(ItemEntity::discard);
        }).thenSucceed();
    }

    private static List<Integer> heaps(List<ItemEntity> of, net.minecraft.world.item.Item thing) {
        return of.stream().filter(i -> i.getItem().is(thing)).map(i -> i.getItem().getCount()).sorted().toList();
    }

    /** A claim made between two ticks is seen by an event that goes on. */
    @GameTest(template = "pad", batch = "aclaiminflight")
    public static void aClaimMadeMeanwhileHolds(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((p.getX() >> 4) + x, (p.getZ() >> 4) + z);
        Cause cause = cause();
        java.util.function.Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (cause.equals(OwnExplosions.cause(e.getExplosion()))) e.getAffectedBlocks().clear();
        };
        var writer = BlockWriter.of(level, cause);
        t.assertTrue(writer.may(p), "nobody protects it yet");
        t.runAfterDelay(1, () -> {
            NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, claim);
            try {
                t.assertTrue(!writer.may(p), "the answer of an earlier tick is kept");
            } finally {
                NeoForge.EVENT_BUS.unregister(claim);
            }
            t.succeed();
        });
    }

    /** Alone, as {@link #windowRemembers}. */
    @GameTest(template = "pad", batch = "explodeddropsandreacts")
    public static void explodedDropsAndReacts(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos chest = t.absolutePos(new BlockPos(1, 2, 1)), tnt = chest.offset(1, 0, 0), ore = chest.offset(2, 0, 0);
        // a place whose neighbours are still loading is refused
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((ore.getX() >> 4) + x, (ore.getZ() >> 4) + z);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) level.getChunk((chest.getX() >> 4) + x, (chest.getZ() >> 4) + z);
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(0, new ItemStack(Items.DIAMOND, 7));
        level.setBlockAndUpdate(tnt, Blocks.TNT.defaultBlockState());
        level.setBlockAndUpdate(ore, Blocks.IRON_ORE.defaultBlockState());
        Cause cause = cause();
        Explosion x = OwnExplosions.mark(new Explosion(level, null, chest.getX(), chest.getY(), chest.getZ(), 4, false, Explosion.BlockInteraction.DESTROY), cause);
        t.assertTrue(OwnExplosions.is(x) && !OwnExplosions.question(x) && OwnExplosions.cause(x) == cause, "our explosion is known");
        t.assertTrue(BlockWriter.of(level, cause).exploded(BlockWindow.shot(level, new BoundingBox(chest).inflatedBy(4)), List.of(chest, tnt, ore), x).size() == 3, "all three go");
        level.setBlockAndUpdate(ore, Blocks.STONE.defaultBlockState());
        var decided = BlockWindow.shot(level, new BoundingBox(ore));
        level.setBlockAndUpdate(ore, Blocks.BRICKS.defaultBlockState());
        t.assertTrue(BlockWriter.of(level, cause).exploded(decided, List.of(ore), x).isEmpty() && level.getBlockState(ore).is(Blocks.BRICKS), "a block that is another now is left");
        var near = new AABB(chest).inflate(4);
        List<ItemStack> items = new ArrayList<>();
        level.getEntitiesOfClass(ItemEntity.class, near).forEach(i -> items.add(i.getItem()));
        t.assertTrue(items.stream().filter(i -> i.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum() == 7, "the chest spills: " + items);
        t.assertTrue(items.stream().anyMatch(i -> i.is(Items.RAW_IRON)), "ore drops: " + items);
        var lit = level.getEntitiesOfClass(PrimedTnt.class, near);
        t.assertTrue(lit.size() == 1, "TNT lights");
        lit.forEach(net.minecraft.world.entity.Entity::discard);
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void causeIsSavedAndSent(GameTestHelper t) {
        var ops = t.getLevel().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        for (Cause c : List.of(cause(), new Cause(UUID.randomUUID(), Base.id("test"), UUID.randomUUID(), EntityType.TNT, new WorldRules(true, false, true, false, true)))) {
            t.assertTrue(Cause.CODEC.parse(ops, Cause.CODEC.encodeStart(ops, c).getOrThrow()).getOrThrow().equals(c), "saved: " + c);
            var seen = new ArrayList<Running.Shown<Integer>>();
            Own.after(t, () -> WATCHER[0] = null);
            WATCHER[0] = new Running.Watcher<>() {
                @Override public void began(Running.Shown<Integer> e) { seen.add(e); }
                @Override public void changed(Running.Shown<Integer> e, Integer before) { t.assertTrue(before == 5 && e.state() == 6, "the state changes"); }
                @Override public void ended(Running.Shown<Integer> e) { seen.remove(e); }
            };
            EventsCheck.began(t.getLevel(), -7, NUMBER, c, new Vec3(1, 2, 3), 40, 5);
            t.assertTrue(seen.size() == 1 && seen.getFirst().cause().equals(c) && t.getLevel().getGameTime() - seen.getFirst().born() == 40, "sent with its age");
            EventsCheck.changed(t.getLevel(), -7, NUMBER, 6);
            EventsCheck.ended(t.getLevel(), -7);
            t.assertTrue(seen.isEmpty(), "ended");
        }
        t.succeed();
    }

    /** A recording jumps back over the start of an event: it is not left running, and what is told of the new place comes after. */
    @GameTest(template = "pad")
    public static void aWorldToldAnewHasNoneOfTheOldEvents(GameTestHelper t) {
        var seen = new ArrayList<Integer>();
        Own.after(t, () -> WATCHER[0] = null);
        WATCHER[0] = new Running.Watcher<>() {
            @Override public void began(Running.Shown<Integer> e) { seen.add(e.id()); }
            @Override public void ended(Running.Shown<Integer> e) { seen.remove((Integer) e.id()); }
        };
        EventsCheck.began(t.getLevel(), -11, NUMBER, cause(), Vec3.ZERO, 0, 1);
        EventsCheck.began(t.getLevel(), -12, NUMBER, cause(), Vec3.ZERO, 0, 1);
        Running.anew(t.getLevel());
        t.assertTrue(seen.isEmpty(), "still running: " + seen);
        EventsCheck.began(t.getLevel(), -12, NUMBER, cause(), Vec3.ZERO, 0, 1);
        t.assertTrue(seen.equals(List.of(-12)), "told again: " + seen);
        EventsCheck.ended(t.getLevel(), -12);
        t.succeed();
    }

    /** All that is told in a tick goes in one packet, in its order, after what began and before what ended; who came in that tick gets where things stand and not the way there. */
    @GameTest(template = "pad", batch = "news")
    public static void theNewsOfATickIsOnePacket(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        List<String> heard = new ArrayList<>(), late = new ArrayList<>();
        ServerPlayer first = Own.listener(t, "hears", heard);
        Vec3 at = first.position();
        var a = Running.start(level, NUMBER, cause(), at, 50, 1);
        var b = Running.start(level, NUMBER, cause(), at, 50, 1);
        b.newcomers(() -> {
            // a law that has just ended its work tells it to who is there already
            b.tell(WORD, "last".getBytes());
            return 7;
        });
        // before he knows of it nobody is told
        a.tell(WORD, "lost".getBytes());
        ServerPlayer[] second = new ServerPlayer[1];
        t.runAfterDelay(2, () -> {
            t.assertTrue(heard.equals(List.of("+" + a.id(), "+" + b.id())), "began: " + heard);
            heard.clear();
            second[0] = Own.listener(t, "late", late);
            a.tell(WORD, "x".getBytes());
            b.tell(WORD, "y".getBytes());
            a.tell(OTHER, "z".getBytes());
            Running.tell(first, 5, WORD, "land".getBytes());
            a.end();
        });
        t.runAfterDelay(25, () -> {
            b.end();
            String page = "[test_word:%d=x test_word:%d=y test_other:%d=z test_word:5=land".formatted(a.id(), b.id(), a.id());
            t.assertTrue(heard.size() >= 2 && heard.getFirst().startsWith(page) && heard.contains("-" + a.id()) && heard.toString().contains("test_word:" + b.id() + "=last"), "the tick: " + heard);
            t.assertTrue(late.equals(List.of("+" + b.id())), "who came late: " + late);
            t.succeed();
        });
    }

    /** A cave empties for eight seconds, its law speaks every tick, and a player is told some tens of times; one who comes in the middle gets what blows then. */
    @GameTest(template = "pad", batch = "news_gas", timeoutTicks = 260)
    public static void gasIsToldWhenItChangesAndNotEveryTick(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        List<String> heard = new ArrayList<>(), late = new ArrayList<>();
        Vec3 at = Own.listener(t, "hears", heard).position();
        Vents gas = Vents.open(level, cause(), at, 50);
        boolean[] told = new boolean[1];
        for (int i = 1; i <= 160; i++) {
            int tick = i;
            t.runAfterDelay(i, () -> {
                if (tick > 2) gas.now(1, breath(at, tick / 20.));
                if (tick == 20) Own.listener(t, "late", late);
                if (tick == 32) told[0] = !late.isEmpty() && late.getFirst().startsWith("+");
            });
        }
        t.runAfterDelay(165, () -> {
            gas.end();
            t.assertTrue(gas.count() == 0, "shut");
        });
        t.runAfterDelay(170, () -> {
            long n = heard.stream().filter(s -> s.contains("gas:")).count();
            t.assertTrue(n > 5 && n < 60, n + " times in 160 ticks");
            t.assertTrue(told[0] && late.size() < heard.size(), "who came late: " + late.size() + " of " + heard.size());
            t.succeed();
        });
    }

    /** A cave of 5800 m³ with a mouth of 9: 3 t a second that are out in two seconds, then back in, slower. */
    private static Vent breath(Vec3 at, double s) {
        double kg = s < 2 ? 3000 * Math.cos(s * Math.PI / 4) : -400 * (1 - Math.exp(2 * (2 - s))) * Math.exp(.5 * (2 - s));
        return new Vent(at, new Vec3(-1, 0, 0), 9, 3, kg, Math.abs(kg) / (kg > 0 ? 1.5 : 7.7), kg > 0 ? 1200 : 288);
    }

    @GameTest(template = "pad")
    public static void unknownEventIsSkipped(GameTestHelper t) {
        t.assertTrue(EventsCheck.skipsUnknown(t.getLevel(), NUMBER, cause()), "a client without the type reads on");
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void neighboursWake(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        level.setBlockAndUpdate(p, Blocks.BRICKS.defaultBlockState());
        level.setBlockAndUpdate(p.above(), Blocks.TORCH.defaultBlockState());
        var writer = BlockWriter.of(level, cause());
        List<BlockPos> told = new ArrayList<>();
        Own.watch(t, (l, places) -> told.addAll(places));
        var done = writer.set(new BlockWriter.Portion().add(p, Blocks.BRICKS.defaultBlockState(), Blocks.AIR.defaultBlockState()));
        t.assertTrue(told.contains(p), "who watches is told");
        t.assertTrue(level.getBlockState(p.above()).is(Blocks.TORCH), "nothing reacts by itself");
        writer.wake(done);
        t.assertTrue(level.getBlockState(p.above()).isAir(), "a torch without its block drops when woken");
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void aLogHearsWhatStoodThere(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos chest = t.absolutePos(new BlockPos(2, 2, 2)), other = chest.above();
        level.setBlockAndUpdate(chest, Blocks.CHEST.defaultBlockState());
        ((ChestBlockEntity) level.getBlockEntity(chest)).setItem(3, new ItemStack(Items.DIAMOND, 5));
        BlockState was = level.getBlockState(chest), air = Blocks.AIR.defaultBlockState(), bricks = Blocks.BRICKS.defaultBlockState();
        Cause cause = cause();
        List<String> told = new ArrayList<>();
        Own.log(t, (l, at, before, now, held, by) -> {
            // other tests go on meanwhile
            if (by == cause) told.add(at.toShortString() + before + now + (held == null ? "" : held.getList("Items", 10).size()));
        });
        // the last is not what the law took it for: it stays, and nothing is told of it
        BlockWriter.of(level, cause).set(new BlockWriter.Portion().add(chest, was, air).add(other, air, bricks).add(chest.below(), Blocks.TNT.defaultBlockState(), air));
        t.assertTrue(told.equals(List.of(chest.toShortString() + was + air + 1, other.toShortString() + air + bricks)), "told: " + told);
        t.succeed();
    }

    /** Sand that waits for its tick in chunks that have left memory is remembered, but not without end. */
    @GameTest(template = "pad", batch = "grainsaway", timeoutTicks = 1000)
    public static void grainsInChunksThatLeftAreBounded(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos far = t.absolutePos(BlockPos.ZERO).offset(1 << 20, 0, 1 << 20);
        int most = GrainsCheck.MOST, before = GrainsCheck.waiting(level);
        GrainsCheck.wake(level, far, 100);
        t.startSequence().thenIdle(201).thenExecute(() -> {
            GrainsCheck.wake(level, far.offset(0, 0, 9999), 1);
            t.assertTrue(GrainsCheck.waiting(level) >= 101, "a few are forgotten: " + GrainsCheck.waiting(level) + " wait, before " + before);
            GrainsCheck.wake(level, far, most + 1);
        }).thenIdle(201).thenExecute(() -> {
            GrainsCheck.wake(level, far, 1);
            t.assertTrue(GrainsCheck.waiting(level) < 1000, GrainsCheck.waiting(level) + " places still wait");
        }).thenSucceed();
    }

    @GameTest(template = "pad")
    public static void claimsAskAboutWhoLeft(GameTestHelper t) {
        UUID gone = UUID.randomUUID();
        Cause cause = new Cause(UUID.randomUUID(), Base.id("test"), gone, null, WorldRules.ALL);
        List<UUID> asked = new ArrayList<>();
        java.util.function.Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (cause.equals(OwnExplosions.cause(e.getExplosion()))) asked.add(e.getExplosion().getDirectSourceEntity().getUUID());
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, claim);
        try {
            t.assertTrue(BlockWriter.of(t.getLevel(), cause).may(t.absolutePos(new BlockPos(2, 2, 2))) && asked.equals(List.of(gone)), "asked about the player who left: " + asked);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        t.succeed();
    }

    /** Some claim mods let through an explosion without a source. */
    @GameTest(template = "pad")
    public static void claimsAskAboutWhatExploded(GameTestHelper t) {
        Cause cause = new Cause(UUID.randomUUID(), Base.id("test"), null, EntityType.CREEPER, WorldRules.ALL);
        List<EntityType<?>> asked = new ArrayList<>();
        java.util.function.Consumer<ExplosionEvent.Detonate> claim = e -> {
            if (cause.equals(OwnExplosions.cause(e.getExplosion()))) asked.add(e.getExplosion().getDirectSourceEntity().getType());
        };
        NeoForge.EVENT_BUS.addListener(ExplosionEvent.Detonate.class, claim);
        try {
            t.assertTrue(BlockWriter.of(t.getLevel(), cause).may(t.absolutePos(new BlockPos(2, 2, 2))) && asked.equals(List.of(EntityType.CREEPER)), "asked about what exploded: " + asked);
        } finally {
            NeoForge.EVENT_BUS.unregister(claim);
        }
        t.succeed();
    }

    @GameTest(template = "pad")
    public static void lanesWork(GameTestHelper t) {
        UNITS.set(1000);
        Own.after(t, () -> UNITS.set(0));
        t.succeedWhen(() -> t.assertTrue(UNITS.get() == 0, "units left: " + UNITS.get()));
    }

    @GameTest(template = "pad")
    public static void exampleRuns(GameTestHelper t) {
        BlockPos p = t.absolutePos(new BlockPos(2, 2, 2));
        for (int x = -1; x <= 1; x++) for (int y = 0; y < 2; y++) t.getLevel().setBlockAndUpdate(p.offset(x, y, 0), Blocks.OAK_PLANKS.defaultBlockState());
        int heat = Example.HEAT.size();
        t.assertTrue(Example.pop(t.getLevel(), p.getCenter().add(0, 0, -1), 1) == 6 && Example.HEAT.size() == heat + 1, "the example breaks its boards and gives its heat");
        t.succeed();
    }
}
