package ua.zentix.world;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Set;
import java.util.UUID;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.storage.ChunkSerializer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.laws.said.Voice;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.core.Ground;

/** What the engine is handed of the world: numbers of blocks, copies of land, a saved chunk brought forward. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class LandGameTests {
    private static Names names(ServerLevel level, Path at) {
        return new Names(at, level.getServer().getFixerUpper());
    }

    private static Path file(GameTestHelper t) {
        try {
            return Files.createTempDirectory("names").resolve("blocks");
        } catch (IOException e) {
            throw new AssertionError(e);
        }
    }

    /** What is saved under a number means the same block in every later start, whatever else was met in between, and a start after a cut drops only what was half written. */
    @GameTest(template = "pad")
    public static void aBlockKeepsItsNumberOverAStartAndACut(GameTestHelper t) throws IOException {
        Path at = file(t);
        var slab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP);
        int a, b;
        try (Names n = names(t.getLevel(), at)) {
            t.assertTrue(n.of(Blocks.CAVE_AIR.defaultBlockState()) == 0, "air is not 0");
            a = n.of(slab);
            b = n.of(Blocks.CHEST.defaultBlockState());
            t.assertTrue(a != b && n.of(slab) == a, "numbers " + a + " " + b);
        }
        long whole = Files.size(at);
        Files.write(at, new byte[]{0, 0, 0, 40, 1, 2, 3, 4, 5}, StandardOpenOption.APPEND);
        try (Names n = names(t.getLevel(), at)) {
            t.assertTrue(Files.size(at) == whole, "the torn end is still there");
            int c = n.of(Blocks.STONE.defaultBlockState());
            t.assertTrue(n.state(a) == slab && n.of(slab) == a && n.of(Blocks.CHEST.defaultBlockState()) == b && c != a && c != b, "not the same after a start");
        }
        try (Names n = names(t.getLevel(), at)) {
            t.assertTrue(n.state(n.of(Blocks.STONE.defaultBlockState())).is(Blocks.STONE), "what was added after the cut is lost");
        }
        t.succeed();
    }

    /** A charge of somebody's that is long over, with no time left that it could wait for. */
    private static void keep(Deeds d, long deed) {
        ua.zentix.laws.v1.Cause by = ua.zentix.laws.v1.Cause.of("stranger", new UUID(0, deed), null);
        d.keep(deed, by, Voice.said(Gift.at(Place.of("world", null, 0, 0, 0), 0, by).put("tnt", 1)));
    }

    /** At a start the deeds that are over go, and those that are not are the same. */
    @GameTest(template = "pad")
    public static void deedsThatAreOverGo(GameTestHelper t) throws IOException {
        Path at = file(t);
        long a = 1, b = 2, c = 3;
        try (Deeds d = new Deeds(at)) {
            keep(d, a);
            keep(d, b);
        }
        long both = Files.size(at);
        try (Deeds d = new Deeds(at)) {
            d.keep(Set.of(b), 0);
            t.assertTrue(d.spoken(b).id().equals(new UUID(0, b)) && d.cause(b).event().equals(new UUID(0, b)), "another deed");
            keep(d, c);
        }
        try (Deeds d = new Deeds(at)) {
            t.assertTrue(d.spoken(b).id().equals(new UUID(0, b)) && d.cause(c) != null && Files.size(at) == both, "what was added after is lost");
        }
        t.succeed();
    }

    /** A deed another version has kept with no words, or with words nobody can read, is still whose it was: a world never goes without the engine for it. */
    @GameTest(template = "pad")
    public static void aDeedWithoutWordsIsStillSomebodys(GameTestHelper t) throws IOException {
        Path at = file(t);
        Cause one = LineGameTests.cause(WorldRules.ALL), two = LineGameTests.cause(WorldRules.ALL);
        try (Ledger l = new Ledger(at)) {
            l.found();
            for (Cause c : List.of(one, two)) {
                CompoundTag tag = new CompoundTag();
                tag.putLong("deed", c == one ? 1 : 2);
                tag.put("cause", Cause.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, c).getOrThrow());
                if (c == two) tag.putByteArray("said", new byte[]{1, 2, 3});
                l.add(tag);
            }
        }
        for (int k = 0; k < 2; k++) try (Deeds d = new Deeds(at)) {
            t.assertTrue(d.cause(1).equals(one) && d.cause(2).equals(two) && d.spoken(1) != null && d.said().isEmpty(), "not whose it was");
            d.forget(Set.of(1L), 100_000);
            d.keep(Set.of(1L, 2L), 0);
        }
        t.succeed();
    }

    private static String differ(Ground a, Ground b, LevelChunk c) {
        for (int y = c.getMinBuildHeight(); y < c.getMaxBuildHeight(); y++) for (int i = 0; i < 256; i++)
            if (a.at(i & 15, y, i >> 4) != b.at(i & 15, y, i >> 4)) return (i & 15) + " " + y + " " + (i >> 4) + ": " + a.at(i & 15, y, i >> 4) + " and " + b.at(i & 15, y, i >> 4);
        return null;
    }

    private static Ground saved(Names n, LevelChunk c, CompoundTag tag) {
        return Land.of(n, c.getMinSection(), c.getSectionsCount(), tag);
    }

    /** Land from memory, from its save and out of the log is one and the same, and the world's own blocks. */
    @GameTest(template = "pad")
    public static void landIsTheSameFromMemorySaveAndLog(GameTestHelper t) throws IOException {
        ServerLevel level = t.getLevel();
        LevelChunk c = level.getChunkAt(t.absolutePos(BlockPos.ZERO));
        // more kinds than the game's small palettes hold
        int k = 0;
        for (Block b : List.of(Blocks.OAK_STAIRS, Blocks.OAK_TRAPDOOR, Blocks.STONE_BRICK_WALL)) for (var s : b.getStateDefinition().getPossibleStates()) if (k < 400)
            c.getSection(c.getSectionsCount() - 2).setBlockState(k & 15, k >> 8, k++ >> 4 & 15, s);
        try (Names n = names(level, file(t))) {
            Ground memory = Land.of(n, c);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = c.getMinBuildHeight(); y < c.getMaxBuildHeight(); y++) for (int i = 0; i < 256; i++) {
                int x = c.getPos().getMinBlockX() + (i & 15), z = c.getPos().getMinBlockZ() + (i >> 4);
                var s = level.getBlockState(p.set(x, y, z));
                t.assertTrue(n.of(s) == memory.at(x, y, z), "the copy has another block at " + p);
            }
            String save = differ(memory, saved(n, c, ChunkSerializer.write(level, c)), c);
            t.assertTrue(save == null, "the save differs at " + save);
            var out = new ByteArrayOutputStream();
            Ground.write(new DataOutputStream(out), memory);
            String log = differ(memory, Ground.read(new DataInputStream(new ByteArrayInputStream(out.toByteArray()))), c);
            t.assertTrue(log == null, "the log differs at " + log);
        } finally {
            for (int i = 0; i < 400; i++) c.getSection(c.getSectionsCount() - 2).setBlockState(i & 15, i >> 8, i >> 4 & 15, Blocks.AIR.defaultBlockState());
        }
        t.succeed();
    }

    /** An old save brought forward is the save the game would have made: the same blocks, and every chest once, with what was in it. */
    @GameTest(template = "pad")
    public static void anOldSaveIsBroughtForward(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        // platforms lie anywhere in the chunks, and all of this has to lie in one
        BlockPos o = t.absolutePos(BlockPos.ZERO);
        int dx = (o.getX() & 15) > 11 ? 16 - (o.getX() & 15) : 0, dz = (o.getZ() & 15) > 11 ? 16 - (o.getZ() & 15) : 0;
        BlockPos gone = new BlockPos(dx + 2, 2, dz + 2), stays = new BlockPos(dx + 4, 2, dz + 2), comes = new BlockPos(dx + 3, 3, dz + 3), fresh = new BlockPos(dx + 1, 2, dz + 1);
        for (BlockPos p : List.of(gone, stays)) chest(t, p, Items.DIAMOND);
        LevelChunk c = level.getChunkAt(t.absolutePos(gone));
        for (BlockPos p : List.of(stays, comes)) t.assertTrue(level.getChunkAt(t.absolutePos(p)) == c, "the test needs one chunk");
        // a save made just now shares its light with the living chunk
        CompoundTag old = ChunkSerializer.write(level, c).copy(), before = old.copy();
        t.getBlockEntity(gone).setChanged();
        ((ChestBlockEntity) t.getBlockEntity(gone)).clearContent();
        t.setBlock(gone, Blocks.AIR);
        chest(t, comes, Items.EMERALD);
        t.setBlock(fresh, Blocks.BRICKS);
        // where the world is empty: a section the save does not have blocks of
        BlockPos high = new BlockPos(t.absolutePos(comes).getX(), level.getMaxBuildHeight() - 3, t.absolutePos(comes).getZ());
        level.setBlock(high, Blocks.BRICKS.defaultBlockState(), 2);
        try (Names n = names(level, file(t))) {
            List<Put> puts = new ArrayList<>();
            for (BlockPos p : List.of(t.absolutePos(gone), t.absolutePos(comes), t.absolutePos(fresh), high)) {
                var holds = level.getBlockEntity(p);
                puts.add(new Put(p.getX(), p.getY(), p.getZ(), 0, null));
                puts.add(new Put(p.getX(), p.getY(), p.getZ(), n.of(level.getBlockState(p)), holds == null ? null : holds.saveWithFullMetadata(level.registryAccess())));
            }
            CompoundTag forward = Forward.of(old, n, null, puts), now = ChunkSerializer.write(level, c);
            t.assertTrue(old.equals(before), "the copy that was read has changed: it may still wait to be written");
            String d = differ(saved(n, c, forward), saved(n, c, now), c);
            t.assertTrue(d == null, "blocks differ at " + d);
            t.assertTrue(holds(forward).equals(holds(now)), "chests: " + holds(forward) + " and " + holds(now));
            t.assertTrue(!forward.contains("Heightmaps") && !forward.getBoolean("isLightOn"), "old heights or light would be kept");
            // as it stood when no save knew it
            List<CompoundTag> kept = new ArrayList<>();
            for (BlockPos p : c.getBlockEntitiesPos()) kept.add(c.getBlockEntityNbtForSaving(p, level.registryAccess()));
            CompoundTag whole = Forward.of(old, n, Whole.read(new Whole(Land.of(n, c), kept).bytes()), List.of());
            String w = differ(saved(n, c, whole), saved(n, c, now), c);
            t.assertTrue(w == null, "the whole differs at " + w);
            t.assertTrue(holds(whole).equals(holds(now)), "chests of the whole: " + holds(whole) + " and " + holds(now));
            // and the game takes it
            var read = ChunkSerializer.read(level, level.getPoiManager(), level.getChunkSource().chunkMap.worker.storageInfo(), c.getPos(), forward);
            t.assertTrue(read.getBlockState(high).is(Blocks.BRICKS), "the game reads another block");
        } finally {
            level.setBlock(high, Blocks.AIR.defaultBlockState(), 2);
        }
        t.succeed();
    }

    private static void chest(GameTestHelper t, BlockPos at, net.minecraft.world.item.Item thing) {
        t.setBlock(at, Blocks.CHEST);
        ((ChestBlockEntity) t.getBlockEntity(at)).setItem(0, new ItemStack(thing, 7));
    }

    private static java.util.Set<Tag> holds(CompoundTag chunk) {
        return new java.util.HashSet<>(chunk.getList("block_entities", Tag.TAG_COMPOUND));
    }

    /** After a chunk was brought forward the game knows where its places of work are: those that are gone are not, those that are new are. */
    @GameTest(template = "pad")
    public static void placesOfWorkAreWhereTheyStand(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos gone = t.absolutePos(new BlockPos(3, 2, 3)), stays = gone.above(), comes = stays.above();
        level.setBlockAndUpdate(gone, Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(stays, Blocks.BARREL.defaultBlockState());
        LevelChunk c = level.getChunkAt(gone);
        // past the game's own eyes, as a save is changed
        c.setBlockState(gone, Blocks.AIR.defaultBlockState(), false);
        c.setBlockState(comes, Blocks.BARREL.defaultBlockState(), false);
        t.assertTrue(level.getPoiManager().exists(gone, x -> true) && !level.getPoiManager().exists(comes, x -> true), "the game has seen it: nothing is tried here");
        Posts.asTheyStand(level, c);
        t.assertTrue(!level.getPoiManager().exists(gone, x -> true) && level.getPoiManager().exists(stays, x -> true) && level.getPoiManager().exists(comes, x -> true), "not as they stand");
        t.succeed();
    }
}
