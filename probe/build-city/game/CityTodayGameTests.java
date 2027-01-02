package ua.zentix.incoming.nuclear.world;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.Detonation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

/** Of probe/build-city, copied in by game/run.sh for one run: what today's planner takes of each house in {@code @FILE@}, panes left out. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CityTodayGameTests {
    private CityTodayGameTests() {}

    @GameTest(template = "range", batch = "build_city_today", timeoutTicks = 60_000, skyAccess = true, manualOnly = true)
    public static void today(GameTestHelper h) throws java.io.IOException {
        ServerLevel level = h.getLevel();
        int id = 5000;
        List<String> lines = Files.readAllLines(Path.of("@FILE@"));
        ChunkPos mid = new ChunkPos(80_000, 80_000);
        int r = 2, seen = r + 2 * RuinPlanner.REACH;
        for (String line : lines) {
            String[] f = line.split(";");
            double kt = Double.parseDouble(f[1]), high = Double.parseDouble(f[2]);
            int away = Integer.parseInt(f[3]);
            boolean alongX = Boolean.parseBoolean(f[4]);
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
            for (int x = -seen; x <= seen; x++) for (int z = -seen; z <= seen; z++) {
                LevelChunk c = level.getChunk(mid.x + x, mid.z + z);
                for (int bx = 0; bx < 16; bx++) for (int bz = 0; bz < 16; bz++) for (int y = level.getMinBuildHeight(); y < 110; y++) c.getSection(c.getSectionIndex(y)).setBlockState(bx, y & 15, bz, y < 61 ? stone : y < 65 ? dirt : air, false);
            }
            int x0 = mid.getMinBlockX(), z0 = mid.getMinBlockZ(), wide = 0, deep = 0;
            String[] blocks = f[5].split(" ");
            BlockPos[] at = new BlockPos[blocks.length];
            BlockState[] is = new BlockState[blocks.length];
            for (int i = 0; i < blocks.length; i++) {
                String[] v = blocks[i].split(",");
                int x = Integer.parseInt(v[0]), z = Integer.parseInt(v[2]);
                wide = Math.max(wide, x + 1);
                deep = Math.max(deep, z + 1);
                at[i] = new BlockPos(x0 + x, 65 + Integer.parseInt(v[1]), z0 + z);
                is[i] = (switch (v[3].charAt(0)) { case 'B' -> Blocks.BRICKS; case 'C' -> Blocks.WHITE_CONCRETE; case 'P' -> Blocks.OAK_PLANKS; case 'L' -> Blocks.OAK_LOG; case 'M' -> Blocks.STONE_BRICKS; default -> Blocks.GLASS; }).defaultBlockState();
                LevelChunk c = level.getChunk(at[i].getX() >> 4, at[i].getZ() >> 4);
                c.getSection(c.getSectionIndex(at[i].getY())).setBlockState(at[i].getX() & 15, at[i].getY() & 15, at[i].getZ() & 15, is[i], false);
            }
            for (int x = -seen; x <= seen; x++) for (int z = -seen; z <= seen; z++) net.minecraft.world.level.levelgen.Heightmap.primeHeightmaps(level.getChunk(mid.x + x, mid.z + z), java.util.Set.of(RuinPlan.HEIGHTMAP_TYPES));
            double bx = alongX ? x0 - away : x0 + wide / 2., bz = alongX ? z0 + deep / 2. : z0 - away;
            Detonation d = new Detonation(id++, new Vec3(bx, 65 + high, bz), 65, kt, high == 0, level.getGameTime(), 0, 0, 20000, 42, 1f, false, 1f, 0, false);
            RuinContext ctx = new RuinContext(level, d);
            var changes = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<BlockState>();
            long t = 0;
            int chunks = 0;
            for (int x = 0; x <= wide - 1 >> 4; x++) for (int z = 0; z <= deep - 1 >> 4; z++) {
                RuinContext.Grid g = ctx.grid(level, new ChunkPos(mid.x + x, mid.z + z), false);
                long t0 = System.nanoTime();
                changes.putAll(Collapse.solve(g).changes);
                t += System.nanoTime() - t0;
                chunks++;
            }
            int all = 0, gone = 0;
            for (int i = 0; i < at.length; i++) {
                if (is[i].is(Blocks.GLASS)) continue;
                all++;
                BlockState now = changes.get(at[i].asLong());
                if (now != null && !now.is(is[i].getBlock())) gone++;
            }
            Incoming.LOG.info("CITYTODAY;{};{};{} ms of {} chunks; {} psi", f[0], String.format(Locale.ROOT, "%.1f", 100. * gone / all), String.format(Locale.ROOT, "%.1f", t / 1e6), chunks, String.format(Locale.ROOT, "%.1f", d.psi(Vec3.atCenterOf(at[0]))));
        }
        h.succeed();
    }
}
