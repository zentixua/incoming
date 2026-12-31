package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.NuclearEvents;

import java.util.ArrayList;
import java.util.List;

/** The flash layer of a strike seen coming is planned with its ruins, in flight ({@link RuinContext#submit}): at the burst only the write is left. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlashLayerGameTests {
    private FlashLayerGameTests() {}

    /** The rehearsal at the server's start comes to what the first fire of a burst asks, and lights nothing. */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_rehearsal", skyAccess = true, manualOnly = true)
    public static void rehearsalReachesTheFires(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pos = new ChunkPos(h.absolutePos(new BlockPos(32, 11, 32)));
        int low = FlashRehearsal.fires(level, pos);
        h.assertTrue(low > 0, "nothing would catch: the first burst asks for it all in its white");
        // a spawn on a mountain, or in a house: the turf that is not in the world lay in the shade of what is
        List<BlockPos> roof = new ArrayList<>();
        for (int c = 0; c < 256; c++) roof.add(pos.getBlockAt(c & 15, 150, c >> 4));
        for (BlockPos p : roof) level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        int high = FlashRehearsal.fires(level, pos);
        for (BlockPos p : roof) level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        h.assertTrue(high == low, high + " places would catch under a high spawn, " + low + " at a low one");
        for (int c = 0; c < 256; c++) h.assertTrue(!ua.zentix.fire.Fires.burns(level, pos.getBlockAt(c & 15, 69, c >> 4)), "the rehearsal has lit something");
        h.succeed();
    }

    /** A window nobody has asked for is taken piece by piece, a snapshot at least each time, and what the pieces took is what the layer is planned from. */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_window", skyAccess = true, manualOnly = true)
    public static void windowOfSnapshotsIsTakenInPieces(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ChunkPos pos = new ChunkPos(h.absolutePos(new BlockPos(32, 11, 32)));
        int side = 2 * RuinPlanner.REACH + 1;
        for (int i = 0; i < side * side; i++) level.getChunk(pos.x + i % side - RuinPlanner.REACH, pos.z + i / side - RuinPlanner.REACH);
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(pos.getMiddleBlockX() + 700.5, 100, pos.getMiddleBlockZ() + 0.5), 99, 15, true, level.getGameTime(), 0, 0, 20_000, 7, 1f, false,
                (float) IncomingConfig.GAME_WAVE_SPEED);
        RuinContext ctx = new RuinContext(level, d);
        int pieces = 1;
        // no time at all: one snapshot a piece
        while (!ctx.takeWindow(level, pos, 0)) h.assertTrue(++pieces <= side * side, "the window never ends");
        h.assertTrue(pieces == side * side, pieces + " pieces for " + side * side + " snapshots");
        ChunkShot had = ctx.shot(level, pos.x - RuinPlanner.REACH, pos.z - RuinPlanner.REACH);
        h.assertTrue(ctx.takeWindow(level, pos, 0), "what was taken is asked for again");
        RuinContext.Grid g = ctx.flashGrid(level, pos, false);
        h.assertTrue(g.at(-RuinPlanner.REACH, -RuinPlanner.REACH) == had, "the layer took its snapshots anew");
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_ahead", skyAccess = true, manualOnly = true)
    public static void layerPlannedInFlightIsOnlyWritten(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        LevelChunk chunk = level.getChunkAt(h.absolutePos(new BlockPos(32, 11, 32)));
        ChunkPos pos = chunk.getPos();
        for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(pos.x + dx, pos.z + dz);
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        for (int x = pos.getMinBlockX(); x <= pos.getMaxBlockX(); x++) for (int z = pos.getMinBlockZ(); z <= pos.getMaxBlockZ(); z++) {
            // turf on a floor of dirt, open to the sky
            for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y > ground; y--) level.setBlock(new BlockPos(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(x, ground - 1, z), Blocks.DIRT.defaultBlockState(), Block.UPDATE_CLIENTS);
            level.setBlock(new BlockPos(x, ground, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // in the air: what stands round the platform throws no shade on it
        Detonation d = new Detonation(NuclearEvents.get(level).nextId(), new Vec3(pos.getMiddleBlockX() + 200.5, ground + 1 + 592, pos.getMiddleBlockZ() + 0.5),
                ground + 1, 15, false, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) IncomingConfig.GAME_WAVE_SPEED);
        NuclearWorld world = NuclearWorld.get(level);
        RuinContext ctx = world.ruins(level, d, level.getGameTime());
        ScarQueue.seenForTest(c -> c == pos.toLong());
        try {
            h.assertTrue(ctx.submit(level, chunk), "the pool took no plan");
            RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            RuinPlan ruins = ctx.finished(pos.toLong());
            h.assertTrue(ruins != null && ruins.layer != null, "no layer beside the ruins planned in flight");
            RuinPlan now = RuinPlanner.flash(ctx.flashGrid(level, pos, false));
            h.assertTrue(now.changedBlocks() > 0, "the light marks nothing here: the check means nothing; fluence " + d.fluence(new Vec3(pos.getMiddleBlockX(), ground + 1, pos.getMiddleBlockZ())) + ", spared " + ctx.spared);
            String differs = now.differs(ruins.layer);
            h.assertTrue(differs == null, "planned in flight and at the burst differ: " + differs);

            LevelChunkSection[] held = new LevelChunkSection[chunk.getSectionsCount()];
            var biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
            for (int i = 0; i < held.length; i++) held[i] = RuinPlan.copyWhole(chunk.getSection(i), biomes);

            // told in flight, the client builds its picture from it
            S2C.FlashBurnt foreseen = ruins.layer.foreseen(level, chunk, d);

            FlashScorch flash = FlashScorch.forTest(d, new long[]{pos.toLong()}, new ColumnScar.Budget(true));
            WorkClock clock = WorkClock.counting(1_000_000L);
            clock.start(1_000_000_000L);
            flash.workUrgent(level, d.gameTime(), clock);
            h.assertTrue(flash.appliedChunks() == 1, "not written in the tick of the burst");
            // the collection and the write; a layer planned here takes a snapshot and a plan more
            h.assertTrue(clock.units() == 2, "units of work at the burst: " + clock.units());

            // who held the chunk as it was and gets the one packet has what the server has, block for block and colour for colour
            S2C.FlashBurnt packet = ruins.layer.burnt(chunk, null, true);
            h.assertTrue(packet.cells().length > 0 && packet.levels().length > 0, "the packet is empty");
            h.assertTrue(foreseen != null && java.util.Arrays.equals(foreseen.cells(), packet.cells()) && foreseen.states().equals(packet.states()), "other blocks were foreseen in flight");
            h.assertTrue(java.util.Arrays.equals(foreseen.levels(), packet.levels()) && java.util.Arrays.equals(foreseen.from(), packet.from()), "other colours were foreseen in flight");
            h.assertTrue(foreseen.marks().looks(packet.marks()), "other marks were foreseen in flight");
            h.assertTrue(ruins.layer.foreseen(level, chunk, d) == null, "a chunk that has burnt is foreseen to burn again");
            for (int c : packet.cells()) held[RuinPlan.sectionOf(c)].setBlockState(c & 15, c >> 8 & 15, c >> 4 & 15, packet.states().get(RuinPlan.state(c)), false);
            ScorchedBiomes.write(biomes, held, chunk.getMinSection(), new ScorchedBiomes.Cells(packet.levels(), packet.from()));
            for (int i = 0; i < held.length; i++) for (int c = 0; c < 4096; c++) {
                int x = c & 15, y = c >> 8, z = c >> 4 & 15;
                h.assertTrue(held[i].getBlockState(x, y, z) == chunk.getSection(i).getBlockState(x, y, z), "another block in section " + i + ", cell " + c);
                h.assertTrue(held[i].getNoiseBiome(x >> 2, y >> 2, z >> 2).equals(chunk.getSection(i).getNoiseBiome(x >> 2, y >> 2, z >> 2)), "another colour in section " + i + ", cell " + c);
            }
        } finally {
            ScarQueue.seenForTest(null);
            world.forgetRuinsForTest(d.id());
        }
        h.succeed();
    }
}
