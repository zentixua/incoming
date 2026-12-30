package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import org.jetbrains.annotations.Nullable;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.Yield;
import ua.zentix.incoming.nuclear.world.ColumnScar;
import ua.zentix.incoming.nuclear.world.FlashScorch;
import ua.zentix.incoming.nuclear.world.NuclearWorld;
import ua.zentix.incoming.nuclear.world.RuinPlan;
import ua.zentix.incoming.nuclear.world.RuinPlanner;
import ua.zentix.incoming.nuclear.world.RuinPlans;
import ua.zentix.incoming.nuclear.world.RuinWorkers;
import ua.zentix.incoming.nuclear.world.ScarQueue;
import ua.zentix.base.api.WorkClock;
import ua.zentix.incoming.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * A trace of the light pulse on the ground: scorched grass, smoke, burnt plants and scorched biomes - in steps from the center to the
 *  edge, with a torn edge (curves of defeat with the noise of the world), and not a ring along the threshold.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ScorchGameTests {
    private ScorchGameTests() {}

    private static final ResourceKey<Biome> SINGED = key("singed"), SCORCHED = key("scorched"), CHARRED = key("charred");
    /**
     * The epicenter is at the western edge of the site, at the level of its ground (structure block under the template: template turf - y 11, top
     *  - 12): the wall of barriers around the site would otherwise cover the nearby ground from the ball.
     */
    private static final BlockPos GROUND_ZERO = new BlockPos(2, 12, 32);
    /** Rings by distance from the epicenter, blocks: from 0 to 72. */
    private static final int RING = 8, RINGS = 9, FIRST = 0;
    /** The height of checking the biome underground: the cell there is entirely below {@code ScorchedBiomes.BELOW} from the top of the turf. */
    private static final int DEEP = -1;

    private static ResourceKey<Biome> key(String name) {
        return ResourceKey.create(Registries.BIOME, Incoming.id(name));
    }

    /**
     * 15 kt at the optimal height on a scale where the site is from the epicenter (light ~100 cal/cm², the turf is torn off) to ~3.5 km
     * (~3 cal/cm²). The turf burns out at the center and survives at the edge, and in between there are spots (a ring where there is both grass and earth); burning —
     *  only closer to the center; the grass and flowers above the ground were burned at the center (the upper halves of the tall ones - together with the lower ones,
     *  part of it was a dry bush), standing at the edge. Biome - in steps from charred to scorched, seas, rivers, desert and
     * snowy plains are untouched, underground - too; in the chunk data there are new biomes.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_scorch", skyAccess = true, manualOnly = true)
    public static void scorchFadesOutwardInPatches(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        // biomes: near rows - plain (its light changes), distant stripes - snow, river, desert (there are none)
        fillBiome(h, 0, 39, Biomes.PLAINS);
        fillBiome(h, 40, 47, Biomes.SNOWY_PLAINS);
        fillBiome(h, 48, 55, Biomes.RIVER);
        fillBiome(h, 56, 63, Biomes.DESERT);
        plants(h);
        // biome in 12 blocks underground (under the platform stone) - before impact; Is the ground flat: the cells of the biome are 4×4 according to the
        //  world grid, and the site stands as it should - at the border of the stripes in the “plain” row there is a snow cell
        int[] deep = new int[64 * 64];
        for (int x = 0; x < 64; x += 4) for (int z = 0; z < 64; z += 4) deep[x * 64 + z] = biomeAt(h, x, DEEP, z).hashCode();
        boolean[] plains = new boolean[64 * 64];
        for (int x = 0; x < 64; x++) for (int z = 0; z < 64; z++) plains[x * 64 + z] = biomeAt(h, x, 12, z).is(Biomes.PLAINS);
        double scale = 0.0182;
        Detonation d = NuclearGameTests.detonation(h, GROUND_ZERO, Yield.optimalBurstHeight(15) * scale, 15, (float) scale);
        NuclearGameTests.scarAll(h, d, new ColumnScar.Budget(true));

        int[] grass = new int[RINGS], burnt = new int[RINGS], charred = new int[RINGS], plants = new int[RINGS], plantsLeft = new int[RINGS];
        int[] cells = new int[RINGS], levels = new int[RINGS];
        int bushes = 0;
        double[] fluence = new double[RINGS], psi = new double[RINGS];
        int[] coarse = new int[RINGS], seen = new int[RINGS];
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) {
                int ring = (int) ((Math.hypot(x - GROUND_ZERO.getX(), z - GROUND_ZERO.getZ()) - FIRST) / RING);
                if (ring < 0 || ring >= RINGS) continue;
                BlockState top = h.getBlockState(new BlockPos(x, 11, z)), above = h.getBlockState(new BlockPos(x, 12, z));
                BlockState upper = h.getBlockState(new BlockPos(x, 13, z));
                if (top.is(Blocks.GRASS_BLOCK)) grass[ring]++;
                else if (top.is(Blocks.PODZOL)) charred[ring]++;
                else if (top.is(Blocks.DIRT) || top.is(Blocks.COARSE_DIRT)) burnt[ring]++;
                plants[ring]++;
                if (above.is(Blocks.SHORT_GRASS) || above.is(Blocks.TALL_GRASS)) plantsLeft[ring]++;
                if (above.is(Blocks.DEAD_BUSH)) bushes++;
                // the top half without the bottom would hang in the air
                if (upper.is(Blocks.TALL_GRASS) && !above.is(Blocks.TALL_GRASS)) {
                    h.fail("top of tall grass with no bottom in " + x + ", " + z + " (below " + above + ")");
                }
                net.minecraft.world.phys.Vec3 at = net.minecraft.world.phys.Vec3.atCenterOf(h.absolutePos(new BlockPos(x, 12, z)));
                fluence[ring] = Math.max(fluence[ring], d.fluence(at));
                psi[ring] = Math.max(psi[ring], d.psi(at));
                if (top.is(Blocks.COARSE_DIRT)) coarse[ring]++;
                if (ua.zentix.incoming.nuclear.world.ThermalShadow.visible(level, d, at.add(0, -0.5, 0))) seen[ring]++;
                // biome - near the plain, without cells at the edge of the site (there are also columns behind the barrier wall, in the shadows)
                if (plains[x * 64 + z] && z >= 4 && x >= 4 && x < 60) {
                    cells[ring]++;
                    levels[ring] += level(biomeAt(h, x, 12, z));
                }
            }
        }
        StringBuilder table = new StringBuilder();
        for (int r = 0; r < RINGS; r++) {
            int n = grass[r] + burnt[r] + charred[r];
            table.append(String.format(Locale.ROOT, "%n %d–%d blocks, light up to %.1f, pressure up to %.1f, see ball %d: turf %d, earth %d (large %d), burnt %d; plants %d of %d; biome %.2f",
                    FIRST + r * RING, FIRST + (r + 1) * RING, fluence[r], psi[r], seen[r], grass[r], burnt[r], coarse[r], charred[r], plantsLeft[r], plants[r],
                    cells[r] == 0 ? 0 : levels[r] / (double) cells[r]));
            h.assertTrue(n == plants[r], "in the ring " + r + " the top of the platform is not turf or earth: " + (plants[r] - n) + table);
        }
        String why = table.toString();
        Incoming.LOG.info("Light trail along the rings:{}", why);
        double first = 1 - grass[0] / (double) plants[0], last = 1 - grass[RINGS - 1] / (double) plants[RINGS - 1];
        h.assertTrue(first >= 0.8, "near the center the turf survived: " + why);
        h.assertTrue(last <= 0.05, "the turf at the edge is burnt out: " + why);
        boolean patchy = false;
        double prev = 1;
        for (int r = 0; r < RINGS; r++) {
            double share = 1 - grass[r] / (double) plants[r];
            if (share >= 0.1 && share <= 0.9) patchy = true;
            h.assertTrue(share <= prev + 0.1, "there is more burnt out further from the center than closer (ring " + r + "): " + why);
            prev = share;
        }
        h.assertTrue(patchy, "the edge of the burnt - in a ring along the threshold, without stains: " + why);
        h.assertTrue(charred[1] + charred[2] + charred[3] > 0, "the center has no burning: " + why);
        h.assertTrue(charred[RINGS - 1] + charred[RINGS - 2] + charred[RINGS - 3] == 0, "burning at the edge: " + why);
        h.assertTrue(plantsLeft[0] <= plants[0] * 0.1, "the grass near the center did not burn: " + why);
        h.assertTrue(plantsLeft[RINGS - 1] + plantsLeft[RINGS - 2] >= (plants[RINGS - 1] + plants[RINGS - 2]) * 0.75, "the grass at the edge was burnt: " + why);
        h.assertTrue(bushes > 0, "not a single dry bush: " + why);
        // biome: charred at the center, weaker zone by zone towards the edge. The tiers follow smooth world noise with patches of ~12
        //  blocks (WorldNoise), and the far rings hold only a couple of patches: single rings swap places at 1 in ~2000 positions
        //  of the site, zones three rings wide always drop by 0.75 or more (100 000 positions)
        double prevLevel = Double.POSITIVE_INFINITY;
        for (int r = 0; r < RINGS; r += 3) {
            double mean = (levels[r] + levels[r + 1] + levels[r + 2]) / (double) (cells[r] + cells[r + 1] + cells[r + 2]);
            h.assertTrue(mean <= prevLevel - 0.5, "the biome does not fade from zone to zone (rings from " + r + "): " + why);
            prevLevel = mean;
        }
        h.assertTrue(levels[0] >= cells[0] * 2.5, "near the center the biome is not charred: " + why);
        h.assertTrue(levels[RINGS - 2] <= cells[RINGS - 2] * 1.5, "near the edge the biome is heavily scorched: " + why);
        // stripes that light does not recolor, and biomes underground; biome cells at the edge of the site are taken and columns behind its
        //  wall (the site stands in chunks as necessary) - their land and biome are not the same as those at the site, so there is an indentation from the edge
        for (int x = 4; x < 60; x += 2) {
            assertBiome(h, x, 44, Biomes.SNOWY_PLAINS);
            assertBiome(h, x, 51, Biomes.RIVER);
            assertBiome(h, x, 60, Biomes.DESERT);
        }
        for (int x = 4; x < 60; x += 4) {
            for (int z = 4; z < 60; z += 4) {
                if (biomeAt(h, x, DEEP, z).hashCode() != deep[x * 64 + z]) h.fail("the underground biome has changed to " + x + ", " + z + ": " + biomeAt(h, x, DEEP, z));
            }
        }
        // in the data of the chunk near the center there are new biomes (for saving the ruin chunk is marked with a ruins mark)
        LevelChunk chunk = level.getChunkAt(h.absolutePos(new BlockPos(2, 11, 32)));
        String saved = net.minecraft.world.level.chunk.storage.ChunkSerializer.write(level, chunk).toString();
        h.assertTrue(saved.contains(CHARRED.location().toString()), "there is no charred biome in the chunk data");
        h.succeed();
    }

    /**
     * The trace of light is a property of the terrain, not the detonation: the ruins are built in advance at the site of the detonation without its seed
     *  ({@code NuclearWarhead.geometry}), and the chunk loaded after the ruins of preparation are forgotten is based on the
     *  detonation itself; their spots and biomes are the same, otherwise at the border of such chunks the trail would end straight.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_scorch_seed", skyAccess = true, manualOnly = true)
    public static void scorchSameForAnySeed(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        double scale = 0.0182;
        Detonation d = NuclearGameTests.detonation(h, GROUND_ZERO, Yield.optimalBurstHeight(15) * scale, 15, (float) scale);
        Detonation other = new Detonation(NuclearGameTests.nextId(level), d.burst(), d.groundY(), d.yieldKt(), d.surface(),
                d.gameTime(), d.windDir(), d.windSpeed(), d.visibility(), d.seed() * 31 + 12345, d.scale(), d.fallout(), d.wave());
        int changed = 0;
        for (LevelChunk chunk : NuclearGameTests.chunks(h)) {
            RuinPlan a = RuinPlanner.plan(level, d, chunk), b = RuinPlanner.plan(level, other, chunk);
            String diff = b.differs(a);
            if (diff != null) h.fail("chunk " + chunk.getPos() + ": the trace of another seed is not the same (another | this; y - from the bottom of the world): " + diff);
            changed += a.changedBlocks();
        }
        h.assertTrue(changed > 0, "there's no trace");
        h.succeed();
    }

    /**
     * The trail without ruins ({@code RuinPlanner.scorch}: LOD in the distance behind the heavy zone) is the same as the plan of the ruins, where the wave
     *  did not break anything: a field of grass on flat ground behind the heavy zone, from ~1,4 km (the turf burns out) to ~6 km. Light, slope,
     * spots, plants, fires and biomes are the same; plan without ruins - based on a photo of one chunk, without the neighbors' window. Detonation -
     * over the corner of the site farthest from the block of the structure: the light from the detonation beyond its edge would go through the buildings of neighboring batches
     *  (their order and place in each part of CI is different - a shadow on the entire site). The chunks are compared entirely on the site (at the extreme
     *  - the wall of barriers and neighbors), where the wave does not break even the plants: at the nearest column the pressure is lower than that from which the reflection on the open face reaches their threshold (~3,1 psi, at 15 kt - 2,1 km). Scale (1 block - 71 m) -
     *  so that there are at least 5 such chunks for any shift of the site to the grid of chunks (the location of the site is random).
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_scorch_far", skyAccess = true, manualOnly = true)
    public static void scorchWithoutRuinsSameAsRuins(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        plants(h);
        double scale = 0.014;
        Detonation d = NuclearGameTests.detonation(h, new BlockPos(60, 12, 60), Yield.optimalBurstHeight(15) * scale, 15, (float) scale);
        int changed = 0, biomes = 0, compared = 0;
        double plantBreak = RuinPlans.plantBreakPsi();
        BlockPos a = h.absolutePos(BlockPos.ZERO), b = h.absolutePos(new BlockPos(63, 0, 63));
        for (LevelChunk chunk : NuclearGameTests.chunks(h)) {
            net.minecraft.world.level.ChunkPos c = chunk.getPos();
            if (c.getMinBlockX() < Math.min(a.getX(), b.getX()) || c.getMaxBlockX() > Math.max(a.getX(), b.getX())
                    || c.getMinBlockZ() < Math.min(a.getZ(), b.getZ()) || c.getMaxBlockZ() > Math.max(a.getZ(), b.getZ())) continue;
            double nx = Math.clamp(d.burst().x, c.getMinBlockX(), c.getMaxBlockX() + 1), nz = Math.clamp(d.burst().z, c.getMinBlockZ(), c.getMaxBlockZ() + 1);
            if (d.psi(new Vec3(nx, d.groundY() + 1, nz)) >= plantBreak) continue;
            compared++;
            RuinPlan ruins = RuinPlanner.plan(level, d, chunk), scorch = RuinPlans.scorch(level, d, chunk);
            String diff = scorch.differs(ruins);
            if (diff != null) h.fail("chunk " + chunk.getPos() + ": the trail without the ruins is not the same as the one with the ruins (trail | ruins; y - from the bottom of the world): " + diff);
            changed += ruins.changedBlocks();
            if (ruins.recolours()) biomes++;
        }
        h.assertTrue(compared >= 4 && changed > 0 && biomes > 0, "the trail is not clear: chunks " + compared + ", places " + changed + ", chunks with biomes " + biomes);
        Incoming.LOG.info("The trail without ruins coincided with the ruins of: chunks {}, places {}, chunks with biomes {}", compared, changed, biomes);
        h.succeed();
    }

    /**
     * A chunk's light trace depends only on terrain in its own plan window ({@code RuinContext.Grid#shadowLine},
     * DESIGN-nuke §3.4): the same in every path and order, near a player at the wave or settled hours later. Surface
     * burst due west of the easternmost chunk A fully on the site, at a scale giving A 25 cal/cm². A stone wall 8
     * high across the site three chunks west of A (beyond the window) leaves A's plan unchanged; before, a chunk with
     * the lane to the epicentre in memory took its heights and a chunk without them did not (1 Mt over the Silo map,
     * 16.11.2026: burned turf in 63 % of chunks near the player at 4.5–5 km, 14 % elsewhere). The same wall beside A,
     * inside the window, hides the ball: the trace is gone.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_shadow_window", skyAccess = true, manualOnly = true)
    public static void lightTraceIgnoresTerrainBeyondThePlanWindow(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        plants(h);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int minX = Math.min(lo.getX(), hi.getX()), maxX = Math.max(lo.getX(), hi.getX());
        int minZ = Math.min(lo.getZ(), hi.getZ()), maxZ = Math.max(lo.getZ(), hi.getZ());
        int ground = h.absolutePos(new BlockPos(0, 12, 0)).getY();
        LevelChunk a = level.getChunk(((maxX + 1) >> 4) - 1, ((minZ + maxZ) / 2) >> 4);
        ChunkPos c = a.getPos();
        int far = c.getMinBlockX() - 33, near = c.getMinBlockX() - 2;
        h.assertTrue(far >= minX && c.getMaxBlockX() <= maxX, "chunk A " + c + " or the far wall " + far + " is off the site");
        BlockPos zero = new BlockPos(c.getMinBlockX() - 400, ground - 1, c.getMiddleBlockZ());
        Vec3 mid = new Vec3(c.getMiddleBlockX() + 0.5, ground + 0.5, c.getMiddleBlockZ() + 0.5);
        double sLo = 0.002, sHi = 1;
        for (int i = 0; i < 50; i++) {
            double s = Math.sqrt(sLo * sHi);
            Detonation probe = new Detonation(-1, Vec3.atBottomCenterOf(zero.above()), zero.getY() + 1, 15, true, 0, 0, 0, 20_000, 7, (float) s, false,
                    Detonation.OLD_WAVE);
            if (probe.fluence(mid) < 25) sLo = s;
            else sHi = s;
        }
        Detonation d = NuclearGameTests.detonationAt(h, zero.above(), 0, 15, (float) sHi);
        // the plan window: radius-REACH square fully loaded
        for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
            for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.x + dx, c.z + dz);
        }
        RuinPlan open = RuinPlans.planFresh(level, d, a, false);
        wall(level, far, minZ, maxZ, ground, Blocks.STONE);
        RuinPlan beyond = RuinPlans.planFresh(level, d, a, false);
        wall(level, far, minZ, maxZ, ground, Blocks.AIR);
        wall(level, near, minZ, maxZ, ground, Blocks.STONE);
        RuinPlan beside = RuinPlans.planFresh(level, d, a, false);
        wall(level, near, minZ, maxZ, ground, Blocks.AIR);
        h.assertTrue(open.changedBlocks() > 0, "no light trace in chunk A " + c + ": nothing to compare");
        String diff = open.differs(beyond);
        h.assertTrue(diff == null, "a wall beyond the plan window changed the light trace of chunk " + c + " (open | wall):" + diff);
        h.assertTrue(beside.changedBlocks() < open.changedBlocks(), "a wall beside chunk " + c + " left its trace: "
                + beside.changedBlocks() + " of " + open.changedBlocks() + " changed blocks");
        Incoming.LOG.info("Light trace window: chunk {}, {} changed blocks in the open and behind a far wall, {} behind a near wall, scale {}",
                c, open.changedBlocks(), beside.changedBlocks(), String.format(Locale.ROOT, "%.4f", sHi));
        h.succeed();
    }

    /** Wall 8 blocks high across the site at {@code x} (absolute), on its ground. */
    private static void wall(ServerLevel level, int x, int minZ, int maxZ, int ground, Block block) {
        for (int z = minZ; z <= maxZ; z++) {
            for (int y = ground; y < ground + 8; y++) level.setBlock(new BlockPos(x, y, z), block.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Light - with a flash, wave - then: chunk A at ~15 cal/cm² is scorched and burns before the wave reaches it (layer
     *  of {@code FlashScorch} flash), and after the wave there is the same world in it, which would give one plan of ruins for the world before the flash - via
     * queue of ruins (plan in the background based on pictures of chunks on which there is already a layer). Chunk B, closest to the epicenter of those to which the wave reaches
     *  after the layer (a stronger wave knocks down part of the fire), is a plan ready before the outbreak in the ruins of the explosion
     *  (like the preparation of ruins during the ICBM flight): it does not become obsolete from the layer and gives the same world. Detonation - around the corner of three by three chunks
     *  platform, place - from the grid of chunks ({@link #gridSide});
     *  scale - such that the ground in the middle A has 15 cal/cm². Layer - only chunks entirely on the site: the fire behind
     *  its edge would burn in the neighboring batch.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_scorch", skyAccess = true, manualOnly = true)
    public static void flashScorchesBeforeTheWaveAndRuinsMatch(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, DRY_MEADOW);
        plants(h);
        // Chunks and detonation are aligned to the chunk grid, not the test platform: the platform can start anywhere
        // relative to the grid. At the test scale, the layer at A appears on tick 1 (light reaches the threshold in
        // 0,1 tick), the wave reaches chunks after 1–3 ticks, and the wave deadline (ScarQueue.due) for A neighbours
        // is either 1 or 2: for ~5 % of platform offsets (CI 19.10, release 3.4.1), no chunk except A received the wave
        // after the layer. Alignment to the grid gives the same layout for every batch arrangement: 3 × 3 chunks
        // fully inside the platform and a detonation on their diagonal 5–6 blocks beyond the corner: B receives the
        // wave after 2,0 ticks, two A neighbours after 2,3, and A after 2,8.
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int[] sx = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()));
        int[] sz = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()));
        BlockPos g = new BlockPos(sx[1], h.absolutePos(new BlockPos(0, 12, 0)).getY(), sz[1]);
        List<LevelChunk> inside = new ArrayList<>();
        for (int cx = sx[0]; cx < sx[0] + 3; cx++) {
            for (int cz = sz[0]; cz < sz[0] + 3; cz++) inside.add(level.getChunk(cx, cz));
        }
        inside.sort(Comparator.comparingDouble(c -> Math.hypot(c.getPos().getMiddleBlockX() - g.getX(), c.getPos().getMiddleBlockZ() - g.getZ())));
        LevelChunk a = inside.get(inside.size() - 1);
        Vec3 midA = new Vec3(a.getPos().getMiddleBlockX() + 0.5, g.getY() + 1, a.getPos().getMiddleBlockZ() + 0.5);
        // scale: 15 cal/cm² near the ground in the middle A (smaller scale - more meters in a block, less light)
        double sLo = 0.002, sHi = 1;
        for (int i = 0; i < 50; i++) {
            double s = Math.sqrt(sLo * sHi);
            Detonation probe = new Detonation(0, new Vec3(g.getX() + 0.5, g.getY() + Yield.optimalBurstHeight(15) * s, g.getZ() + 0.5), g.getY(), 15, false,
                    0, 0, 0, 20_000, 7, (float) s, false, Detonation.OLD_WAVE);
            if (probe.fluence(midA) > 15) sHi = s;
            else sLo = s;
        }
        Detonation d = NuclearGameTests.detonationAt(h, g, Yield.optimalBurstHeight(15) * sHi, 15, (float) sHi);
        // layer A appears when the light at the point A closest to the ball reaches the ignition threshold (as in FlashScorch); nearby chunks - no later
        double nx = Mth.clamp(d.burst().x, a.getPos().getMinBlockX(), a.getPos().getMaxBlockX() + 1);
        double nz = Mth.clamp(d.burst().z, a.getPos().getMinBlockZ(), a.getPos().getMaxBlockZ() + 1);
        long flashAt = d.gameTime() + (long) Math.ceil(d.flashTicks(d.fluence(new Vec3(nx, d.groundY() + 1, nz)), ThermalModel.ignite(d.yieldKt())));
        // B - the chunk closest to the epicenter, to which the wave reaches after the layer (in the game it reaches the closest ones before the end of the
        //  pulse, and they get everything in ruins; the scale of the check compresses the time into a tick)
        LevelChunk b = null;
        for (LevelChunk c : inside) {
            if (c != a && ScarQueue.due(d, c.getPos()) > flashAt) {
                b = c;
                break;
            }
        }
        h.assertTrue(b != null, "there is no chunk to which the wave reaches after the layer");
        Vec3 midB = new Vec3(b.getPos().getMiddleBlockX() + 0.5, g.getY() + 1, b.getPos().getMiddleBlockZ() + 0.5);
        // windows of the ruins A and B - in memory immediately: behind the edge of the site, chunks are loaded in the background
        for (LevelChunk c : List.of(a, b)) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        // a stone wall 24 high along the side of C (two chunks from A toward the burst: in A's ruin window, beyond its
        // first ring) that faces A, shading the part of A whose rays cross it (the ball hangs about 23–47 blocks up at
        // this scale: an 8-high wall 16–35 blocks out hid none of it). The layer and the ruins must see it alike: with a 3×3 layer
        // window the layer burned turf the ruins keep (review of #664), so A after the wave differed from ruins alone
        RuinPlan openA = RuinPlans.planFresh(level, d, a, false);
        ChunkPos wall = inside.get(0).getPos();
        int wallX = g.getX() > a.getPos().getMiddleBlockX() ? wall.getMinBlockX() : wall.getMaxBlockX();
        for (int z = wall.getMinBlockZ(); z <= wall.getMaxBlockZ(); z++) {
            for (int y = g.getY(); y < g.getY() + 24; y++) level.setBlock(new BlockPos(wallX, y, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        // the world before the outbreak: what ruins alone would have made it (from scratch, your own ruins of an explosion)
        RuinPlan walledA = RuinPlans.planFresh(level, d, a, false);
        h.assertTrue(openA.differs(walledA) != null, "the wall in A's window does not shade A: the layer and ruins check means nothing (ball "
                + String.format(Locale.ROOT, "%.1f–%.1f blocks up, A at %.1f blocks", d.burst().y - g.getY() - d.fireballRadius(), d.burst().y - g.getY() + d.fireballRadius(),
                Math.hypot(midA.x - d.burst().x, midA.z - d.burst().z)) + ")");
        LevelChunkSection[] expectA = walledA.testAppliedCopy(level, a);
        LevelChunkSection[] expectB = RuinPlans.planFresh(level, d, b, false).testAppliedCopy(level, b);
        RuinPlan preparedB = RuinPlanner.plan(level, d, b);
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        WorkClock clock = WorkClock.counting(1_000_000L);
        long waveA = ScarQueue.due(d, a.getPos()), waveB = ScarQueue.due(d, b.getPos());
        String setup = String.format(Locale.ROOT, "scale %.4f, light for A %.1f, for B %.1f cal/cm², pressure for A %.2f, for B %.2f psi; impulse %.2f tick, layer A on %d, wave at A %d, at B %d; "
                        + "A changed blocks in the open %d, behind the wall %d",
                sHi, d.fluence(midA), d.fluence(midB), d.psi(midA), d.psi(midB), d.pulseTicks(), flashAt - d.gameTime(), waveA - d.gameTime(), waveB - d.gameTime(),
                openA.changedBlocks(), walledA.changedBlocks());
        h.assertTrue(Math.abs(d.fluence(midA) - 15) < 0.5, "the light on the A is not the same: " + setup);
        h.assertTrue(flashAt < waveA, "the wave of A is before the layer - the check means nothing: " + setup);
        ScarQueue q = new ScarQueue();
        try {
            // layer of all chunks whose time has come to layer A (there are no further ones, except for A: the rest - not later)
            boolean done = false;
            for (int i = 0; i < 20 && !done; i++) {
                clock.start(10_000_000_000L);
                done = flash.work(level, flashAt, clock);
                if (!done) RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            }
            h.assertTrue(flash.appliedChunks() >= 2, "the flash layer is stuck in " + flash.appliedChunks() + " chunks of " + keys.length + "; " + setup);
            int[] before = new int[2];
            for (int k = 0; k < 2; k++) {
                LevelChunk c = k == 0 ? a : b;
                String name = k == 0 ? "A" : "B";
                h.assertTrue(c.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) < d.id(), "ruins " + name + " stood up with a flash");
                int[] n = surface(h, c);
                before[k] = n[1];
                h.assertTrue(n[0] > 0, "before the wave in " + name + " no scorched earth; " + setup);
                h.assertTrue(n[1] > 0, "before the wave in " + name + " no fires; " + setup);
                h.assertTrue(n[2] < 256, "before the wave in " + name + " the grass is intact; " + setup);
            }
            // wave: A - a queue of ruins (plan in the background), B - a plan ready before the outbreak
            q.offer(a, d);
            for (long now = waveA - 1; now < waveA + 20 && a.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) != d.id(); now++) {
                clock.start(10_000_000_000L);
                q.work(level, now, clock);
                RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            }
            h.assertTrue(a.getExistingData(ModAttachments.CHUNK_SCAR).orElse(0) == d.id(), "there are no ruins A: " + q.diagState(a.getPos().toLong(), waveA + 20));
            h.assertTrue(preparedB.apply(level, b, d, new ColumnScar.Budget(true)), "plan B, ready before flash, outdated from flash layer");
            String diffA = differ(a, expectA), diffB = differ(b, expectB);
            if (diffA != null) h.fail("A after the wave is not the same as from some ruins (world | ruins): " + diffA + "; " + setup);
            if (diffB != null) h.fail("B after the wave is not the same as from some ruins (world | ruins): " + diffB + "; " + setup);
            int[] afterA = surface(h, a), afterB = surface(h, b);
            h.assertTrue(afterA[1] <= before[0] && afterB[1] <= before[1], "after a wave of fires more than with an outbreak: A " + afterA[1] + " from " + before[0]
                    + ", B " + afterB[1] + " from " + before[1]);
            if (d.psi(midB) >= 2.5) h.assertTrue(afterB[1] < before[1], "the wave did not knock down the fire in B: " + afterB[1] + " from " + before[1] + "; " + setup);
            Incoming.LOG.info("Flash layer before the wave, ruins after - the same world: {}; fires in A {} → {}, in B {} → {}", setup, before[0], afterA[1], before[1], afterB[1]);
        } finally {
            q.clear(level);
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * Flash layer on a busy nuclear lane (Artem 18.11: flash fires near ground zero came with the wave). 15 kt at 592 m over
     * the middle of 3 × 3 chunks at real scale, the wave of the GAME preset: light ignites at tick 2, ruins come with the wave, well after it.
     * The chunks are in a player's view. A deterministic lane clock (manual time, no per-tick decay — as the production
     * nuclear clock): each tick 2 ms of seen ruins first, then craters and unseen ruins take what is left of a 6 ms lane
     * (DIAG, full host pack: "stopped: budget" every tick). In the old order (layer after them) the layer gets no unit at all.
     * Through the production order ({@link NuclearWorld#afterFront}), after one 5 ms layer unit (an outlier snapshot; the
     * layer's own units here take no time) every chunk still has its layer before its deadline ({@link FlashScorch#deadline}):
     * a kind refused by one slow unit's estimate recovers ({@code WorkClock.STARVED_DECAY}; review of #663: 0 admissions in
     * 120 ticks before).
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_busy", skyAccess = true, manualOnly = true)
    public static void flashLayerBeatsABusyLane(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, DRY_MEADOW);
        plants(h);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int[] sx = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()));
        int[] sz = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()));
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        List<LevelChunk> inside = new ArrayList<>();
        for (int cx = sx[0]; cx < sx[0] + 3; cx++) {
            for (int cz = sz[0]; cz < sz[0] + 3; cz++) inside.add(level.getChunk(cx, cz));
        }
        // ruin windows in memory now: beyond the platform edge chunks load in the background
        for (LevelChunk c : inside) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        ChunkPos mid = new ChunkPos(sx[0] + 1, sz[0] + 1);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), new Vec3(mid.getMiddleBlockX() + 0.5, ground + 1 + 592, mid.getMiddleBlockZ() + 0.5),
                ground + 1, 15, false, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED);
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        long first = Long.MAX_VALUE;
        for (LevelChunk c : inside) first = Math.min(first, FlashScorch.deadline(d, c.getPos()));
        String setup = String.format(Locale.ROOT, "ignition at ground zero %.1f ticks, earliest deadline %d", d.flashTicks(d.fluence(new Vec3(mid.getMiddleBlockX(), ground + 1,
                mid.getMiddleBlockZ())), ThermalModel.ignite(15)), first - d.gameTime());
        java.util.Set<Long> view = java.util.Arrays.stream(keys).boxed().collect(java.util.stream.Collectors.toSet());
        ScarQueue.seenForTest(view::contains);
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        long[] time = {0};
        WorkClock clock = WorkClock.decaying(() -> time[0], 1);
        try {
            long now = d.gameTime() + 1;
            // old order: ruins and craters first, the layer after them
            for (; now <= d.gameTime() + 5; now++) {
                lane(clock, time);
                busy(clock, time);
                h.assertTrue(!flash.work(level, now, clock), "the layer finished on a full lane; " + setup);
                RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            }
            h.assertTrue(flash.appliedChunks() == 0, "the layer got lane time after a full lane: " + flash.appliedChunks() + " chunks; " + setup);
            // one slow layer unit (5 ms): its estimate alone would refuse every later unit in the 4 ms left after seen ruins
            long b = clock.begin();
            time[0] += 5_000_000L;
            clock.end(b, 1);
            // production order
            long doneAt = -1;
            for (; now <= first; now++) {
                lane(clock, time);
                final long tick = now;
                NuclearWorld.afterFront(() -> {
                }, () -> flash.workUrgent(level, tick, clock), () -> {
                }, () -> busy(clock, time), () -> busy(clock, time), () -> flash.work(level, tick, clock));
                RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
                if (flash.appliedChunks() == keys.length) {
                    doneAt = now;
                    break;
                }
            }
            h.assertTrue(doneAt >= 0, "by the earliest deadline only " + flash.appliedChunks() + " of " + keys.length + " chunks have the layer; " + setup);
            int lit = 0;
            for (LevelChunk c : inside) lit += surface(h, c)[1];
            h.assertTrue(lit > 0, "the layer lit no fire; " + setup);
            Incoming.LOG.info("Flash layer on a busy lane: all {} chunks by tick {} ({}), {} fires", keys.length, doneAt - d.gameTime(), setup, lit);
        } finally {
            ScarQueue.seenForTest(null);
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * Rule 11 of the time note (docs/design/time.md §8.3): with {@code doFireTick} off a flash or ruin fire would stand forever,
     * so the flash layer (the ruin plan without pressure, {@link RuinPlan} ignition) lights none, while it still scorches the
     * ground. 15 kt at 592 m over the middle of 3 × 3 dry-meadow chunks, the strike's real flag
     * ({@code StrikeRules.lightFrozenFireForTest(false)}).
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_firetick_off", skyAccess = true, manualOnly = true)
    public static void flashLightsNoFireWithoutFireTick(GameTestHelper h) {
        int[] got = flashFires(h, false, 20_000);
        h.assertTrue(got[2] == 0, "with doFireTick off " + got[2] + " plants stand green on scorched ground");
        h.assertTrue(got[0] == 0, "with doFireTick off the flash lit " + got[0] + " fires (they would never go out)");
        h.assertTrue(got[1] > 0, "with doFireTick off the flash scorched no ground: the layer did not run");
        h.succeed();
    }

    /** The same flash with {@code doFireTick} on lights its fires as before ({@link #flashLightsNoFireWithoutFireTick}). */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_firetick_on", skyAccess = true, manualOnly = true)
    public static void flashLightsFireWithFireTick(GameTestHelper h) {
        int[] got = flashFires(h, true, 20_000);
        h.assertTrue(got[0] > 500, "with doFireTick on the flash lit " + got[0] + " fires in a dry meadow");
        h.assertTrue(got[2] == 0, got[2] + " plants on scorched ground neither burn nor are burnt");
        h.succeed();
    }

    /** Where the cap on fires is used up, dry plants are burnt all the same: none stands green on scorched ground. */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_cap", skyAccess = true, manualOnly = true)
    public static void plantsBurnBeyondTheCapOnFires(GameTestHelper h) {
        int[] got = flashFires(h, true, 20);
        h.assertTrue(got[0] > 0 && got[0] < 1000, "a cap of 20 fires, and " + got[0] + " burn");
        h.assertTrue(got[2] == 0, "beyond the cap on fires " + got[2] + " plants stand green on scorched ground");
        h.succeed();
    }

    /** {@code /clearfire} during a burst: land its light is written on later is scorched and does not burn. */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_put_out", skyAccess = true, manualOnly = true)
    public static void aFlashLightsNothingOnceFiresArePutOut(GameTestHelper h) {
        int[] got = flashFires(h, true, 1_000_000, true);
        h.assertTrue(got[0] == 0 && got[1] > 0 && got[2] == 0, "fires, scorched cells, green plants: " + java.util.Arrays.toString(got));
        h.succeed();
    }

    /**
     * Flash layer over 3 × 3 chunks with {@code doFireTick} = {@code tick}, the strikes' fire choice as in the game (not the
     * GameTest server's frozen-fire override): the detonation takes the rule as {@code NuclearWarhead} does, the layer the
     * detonation's own fire counter ({@code ScarQueue.budget}); free lane. At most {@code most} fires. Returns fires right after the layer, scorched
     * ground cells, and plants on them that neither burn nor are burnt.
     */
    private static int[] flashFires(GameTestHelper h, boolean tick, int most) {
        return flashFires(h, tick, most, false);
    }

    /** {@code out}: all fires are put out after the burst, before its light has reached these chunks. */
    private static int[] flashFires(GameTestHelper h, boolean tick, int most, boolean out) {
        ServerLevel level = h.getLevel();
        net.minecraft.world.level.GameRules.BooleanValue rule = level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOFIRETICK);
        boolean was = rule.get();
        rule.set(tick, level.getServer());
        int cap = IncomingConfig.SERVER.nukeMaxFires.get();
        IncomingConfig.SERVER.nukeMaxFires.set(most);
        ua.zentix.incoming.strike.StrikeRules.lightFrozenFireForTest(false);
        fillBiome(h, 0, 63, DRY_MEADOW);
        plants(h);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int[] sx = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()));
        int[] sz = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()));
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        List<LevelChunk> inside = new ArrayList<>();
        for (int cx = sx[0]; cx < sx[0] + 3; cx++) {
            for (int cz = sz[0]; cz < sz[0] + 3; cz++) inside.add(level.getChunk(cx, cz));
        }
        for (LevelChunk c : inside) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        ChunkPos mid = new ChunkPos(sx[0] + 1, sz[0] + 1);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), new Vec3(mid.getMiddleBlockX() + 0.5, ground + 1 + 592, mid.getMiddleBlockZ() + 0.5),
                ground + 1, 15, false, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED)
                .withBlockFire(ua.zentix.incoming.strike.StrikeRules.fireBurnsOut(level));
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        java.util.Set<Long> view = java.util.Arrays.stream(keys).boxed().collect(java.util.stream.Collectors.toSet());
        if (out) ua.zentix.fire.Fires.out(level.getServer());
        ScarQueue.seenForTest(view::contains);
        FlashScorch flash = FlashScorch.forTest(d, keys, null);
        WorkClock clock = WorkClock.decaying(() -> 0L, 1);
        try {
            for (long now = d.gameTime() + 1; now <= d.gameTime() + 200 && flash.appliedChunks() < keys.length; now++) {
                clock.start(1_000_000_000L);
                flash.work(level, now, clock);
                RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            }
            h.assertTrue(flash.appliedChunks() == keys.length, "the layer reached " + flash.appliedChunks() + " of " + keys.length + " chunks");
            int lit = 0, scorched = 0, green = 0;
            for (LevelChunk c : inside) {
                lit += fires(h, c, 4);
                scorched += surface(h, c)[0];
                for (BlockPos p : BlockPos.betweenClosed(c.getPos().getMinBlockX(), ground + 1, c.getPos().getMinBlockZ(), c.getPos().getMaxBlockX(), ground + 1, c.getPos().getMaxBlockZ())) {
                    BlockState st = level.getBlockState(p);
                    if ((st.is(Blocks.SHORT_GRASS) || st.is(Blocks.TALL_GRASS)) && !ua.zentix.fire.Fires.burns(level, p)) green++;
                }
            }
            Incoming.LOG.info("Flash with doFireTick {}: {} fires, {} scorched cells, {} plants untouched", tick, lit, scorched, green);
            return new int[]{lit, scorched, green};
        } finally {
            ScarQueue.seenForTest(null);
            for (LevelChunk c : inside) Burning.out(level, c);
            rule.set(was, level.getServer());
            IncomingConfig.SERVER.nukeMaxFires.set(cap);
            ua.zentix.incoming.strike.StrikeRules.lightFrozenFireForTest(true);
        }
    }

    /**
     * Review of #663, round 2: the urgent pass writes ready layers earliest deadline first, not in the regular pass's
     * submission order. 15 kt at 592 m, ground zero 200 blocks east of 3 × 3 chunks in view: the east column's wave comes
     * first. The chunks are submitted with the earliest deadline last (as nearest-player order can leave it); all build before
     * ignition; then one urgent pass on a lane with room for one write must write that chunk, not the first submitted.
     * Through {@link FlashScorch#workUrgent}, so through its write loop; counting clock.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_order", skyAccess = true, manualOnly = true)
    public static void urgentWritesEarliestDeadlineFirst(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        plants(h);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int[] sx = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()));
        int[] sz = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()));
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        List<LevelChunk> inside = new ArrayList<>();
        for (int cx = sx[0]; cx < sx[0] + 3; cx++) {
            for (int cz = sz[0]; cz < sz[0] + 3; cz++) inside.add(level.getChunk(cx, cz));
        }
        for (LevelChunk c : inside) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        ChunkPos mid = new ChunkPos(sx[0] + 1, sz[0] + 1);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), new Vec3(mid.getMiddleBlockX() + 200.5, ground + 1 + 592, mid.getMiddleBlockZ() + 0.5),
                ground + 1, 15, false, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED);
        // earliest deadline last in the input order
        inside.sort(Comparator.comparingLong((LevelChunk c) -> FlashScorch.deadline(d, c.getPos())).reversed());
        long firstDeadline = FlashScorch.deadline(d, inside.get(inside.size() - 1).getPos()), lastDeadline = FlashScorch.deadline(d, inside.get(0).getPos());
        h.assertTrue(firstDeadline < lastDeadline, "deadlines do not differ: " + firstDeadline + ", " + lastDeadline);
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        java.util.Set<Long> view = java.util.Arrays.stream(keys).boxed().collect(java.util.stream.Collectors.toSet());
        ScarQueue.seenForTest(view::contains);
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        try {
            // regular pass before ignition: collect and submit all, write none
            WorkClock big = WorkClock.counting(1_000_000L);
            big.start(1_000_000_000L);
            h.assertTrue(!flash.work(level, d.gameTime(), big), "the layer finished before ignition");
            RuinWorkers.awaitForTest(RuinWorkers.Priority.NEAR, 60_000);
            h.assertTrue(flash.appliedChunks() == 0, "written before ignition");
            // urgent pass: room for one write (first unit always runs; the next does not fit 1 + 1 < 1.5 ms)
            long now = firstDeadline - 5;
            WorkClock clock = WorkClock.counting(1_000_000L);
            clock.start(1_500_000L);
            flash.workUrgent(level, now, clock);
            h.assertTrue(flash.appliedChunks() == 1, "urgent writes in one unit: " + flash.appliedChunks());
            // the one written chunk has the earliest deadline (several may share it)
            List<Long> written = new ArrayList<>();
            for (LevelChunk c : inside) {
                int[] n = surface(h, c);
                if (n[0] + n[1] > 0) written.add(FlashScorch.deadline(d, c.getPos()) - d.gameTime());
            }
            h.assertTrue(written.size() == 1 && written.get(0) == firstDeadline - d.gameTime(), "written chunks' deadlines " + written + ", earliest "
                    + (firstDeadline - d.gameTime()) + ", latest " + (lastDeadline - d.gameTime()));
        } finally {
            ScarQueue.seenForTest(null);
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * The flash marks all ground in view by the pass of what players see, long before the wave: 15 kt 1200 blocks away, the wave of the GAME preset. When only chunks 20 ticks from their wave
     * went there, the ground burnt in squares seconds after the flash, just before the dust wall. The pass that comes after craters and ruins is not called here.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_view", skyAccess = true, manualOnly = true)
    public static void flashMarksTheWholeViewAtOnce(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int x0 = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()))[0], z0 = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()))[0];
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        for (int x = x0 - RuinPlanner.REACH; x < x0 + 3 + RuinPlanner.REACH; x++) for (int z = z0 - RuinPlanner.REACH; z < z0 + 3 + RuinPlanner.REACH; z++) level.getChunk(x, z);
        List<LevelChunk> inside = new ArrayList<>();
        for (int x = x0; x < x0 + 3; x++) for (int z = z0; z < z0 + 3; z++) inside.add(level.getChunk(x, z));
        ChunkPos mid = new ChunkPos(x0 + 1, z0 + 1);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), new Vec3(mid.getMiddleBlockX() + 1200.5, ground + 2, mid.getMiddleBlockZ() + 0.5),
                ground + 1, 15, true, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED);
        long now = d.gameTime() + (long) Math.ceil(d.pulseTicks());
        for (LevelChunk c : inside) h.assertTrue(FlashScorch.deadline(d, c.getPos()) > now + 40, "the wave is far from the pulse's end");
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        java.util.Set<Long> view = java.util.Arrays.stream(keys).boxed().collect(java.util.stream.Collectors.toSet());
        ScarQueue.seenForTest(view::contains);
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        try {
            WorkClock clock = WorkClock.counting(1_000_000L);
            for (int pass = 0; pass < 10 && flash.appliedChunks() < keys.length; pass++) {
                clock.start(1_000_000_000L);
                // from the burst on, a tick each: the layer's part of one tick is limited, and it hurries only in the first second
                flash.workUrgent(level, d.gameTime() + 1 + pass, clock);
                RuinWorkers.awaitForTest(RuinWorkers.Priority.SEEN, 60_000);
            }
            h.assertTrue(flash.appliedChunks() == keys.length, "marked in ten ticks: " + flash.appliedChunks() + " of " + keys.length);
        } finally {
            ScarQueue.seenForTest(null);
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * All ground in view is marked while the picture is white, in the first ticks of the burst: not when the light has reached the far ground, at the pulse's end, and
     * not when the pool has done the ruin plans of the same burst, which fill it here and never end. It burnt in squares long after the white was gone: 15 kt at
     * 740 m, 99 of 628 chunks before the wave. Burnt turf lets no light through that it did not: such a chunk goes to its viewers without waiting for the light engine.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_white", skyAccess = true, manualOnly = true)
    public static void flashMarksTheViewUnderTheWhite(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        int x0 = gridSide(Math.min(lo.getX(), hi.getX()), Math.max(lo.getX(), hi.getX()))[0], z0 = gridSide(Math.min(lo.getZ(), hi.getZ()), Math.max(lo.getZ(), hi.getZ()))[0];
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        for (int x = x0 - RuinPlanner.REACH; x < x0 + 3 + RuinPlanner.REACH; x++) for (int z = z0 - RuinPlanner.REACH; z < z0 + 3 + RuinPlanner.REACH; z++) level.getChunk(x, z);
        List<LevelChunk> inside = new ArrayList<>();
        for (int x = x0; x < x0 + 3; x++) for (int z = z0; z < z0 + 3; z++) inside.add(level.getChunk(x, z));
        ChunkPos mid = new ChunkPos(x0 + 1, z0 + 1);
        Detonation d = new Detonation(NuclearGameTests.nextId(level), new Vec3(mid.getMiddleBlockX() + 1200.5, ground + 2, mid.getMiddleBlockZ() + 0.5),
                ground + 1, 15, true, level.getGameTime(), 0, 0, 20_000, 7, 1f, false, (float) ua.zentix.incoming.IncomingConfig.GAME_WAVE_SPEED);
        long now = d.gameTime() + 1;
        double law = d.flashTicks(d.fluence(new Vec3(mid.getMiddleBlockX(), d.groundY() + 1, mid.getMiddleBlockZ())), ThermalModel.ignite(d.yieldKt()));
        h.assertTrue(law > 2, "the light marks this ground in the first tick anyway: " + law);
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        java.util.Set<Long> view = java.util.Arrays.stream(keys).boxed().collect(java.util.stream.Collectors.toSet());
        ScarQueue.seenForTest(view::contains);
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        java.util.concurrent.CountDownLatch ruins = new java.util.concurrent.CountDownLatch(1);
        try {
            RuinWorkers.fillForTest(ruins, RuinWorkers.Priority.SEEN);
            h.assertTrue(!RuinWorkers.admit(RuinWorkers.Priority.SEEN), "the pool takes more ruin plans");
            WorkClock clock = WorkClock.counting(1_000_000L);
            clock.start(1_000_000_000L);
            flash.workUrgent(level, now, clock);
            // a thread of the pool that was just waking may have taken one: it is written with the next tick
            RuinWorkers.awaitForTest(RuinWorkers.Priority.FLASH, 60_000);
            clock.start(1_000_000_000L);
            flash.workUrgent(level, now + 1, clock);
            h.assertTrue(flash.appliedChunks() == keys.length, "marked in the first two ticks: " + flash.appliedChunks() + " of " + keys.length + " (by the light law tick " + law + ")");
        } finally {
            ruins.countDown();
            RuinWorkers.awaitForTest(RuinWorkers.Priority.SEEN, 60_000);
            ScarQueue.seenForTest(null);
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /** New lane tick (6 ms, server has time) and 2 ms of seen ruins before the flash layer (pulse, front, seen ruins). */
    private static void lane(WorkClock clock, long[] time) {
        clock.start(6_000_000L, () -> true, 2_000_000L);
        long b = clock.begin();
        time[0] += 2_000_000L;
        clock.end(b);
    }

    /** Craters and ruins take the rest of the tick ("stopped: budget"): 1 ms default-kind units until the deadline passes. */
    private static void busy(WorkClock clock, long[] time) {
        for (int i = 0; i < 1000 && !clock.overdue(); i++) {
            long b = clock.begin();
            time[0] += 1_000_000L;
            clock.end(b);
        }
    }

    /**
     * Ruins on top of the flash layer, when the ruins of the explosion no longer have pictures before the flash (displaced, taken again): window shots -
     *  over the world with a layer that editing the image returns to the world before the flash ({@code RuinPlan.unflash}: fire - air,
     *  layer places - old, column height maps - from a copy). A field of grass and wooden houses (fire flashes on the roofs; at the
     *  epicenter the wave blows off the roofs) in all chunks entirely on the site; layer - in all at once. The plan of each chunk - in the
     *  server stream, in the background and from the disk - is the same as in the world before the outbreak, and the world after the
     *  ruins is the same as what the ruins alone would have given; a place which the ruins do not change - like after a layer (light near
     *  the wall, which was then demolished by a wave), the stages of the biome - no weaker than the layer. A chunk whose ruins are
     *  forgotten (after an idle time, a restart) gets them by a new plan, and nothing new is lit.
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_unflash", skyAccess = true, manualOnly = true)
    public static void ruinsOverFlashWithoutShots(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, DRY_MEADOW);
        plants(h);
        BlockPos zero = new BlockPos(60, 12, 60), g = h.absolutePos(zero);
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        List<LevelChunk> inside = inside(h, g);
        h.assertTrue(inside.size() >= 4, "chunks entirely on site " + inside.size());
        // house 6×6 in the middle of each chunk: walls of three blocks of boards, thatch roof, empty inside
        for (LevelChunk c : inside) {
            for (int lx = 5; lx <= 10; lx++) {
                for (int lz = 5; lz <= 10; lz++) {
                    boolean wall = lx == 5 || lx == 10 || lz == 5 || lz == 10;
                    for (int dy = 1; dy <= 4; dy++) {
                        BlockPos p = new BlockPos(c.getPos().getMinBlockX() + lx, ground + dy, c.getPos().getMinBlockZ() + lz);
                        // thatch roof: dry fuel the flash lights (plank walls do not burn from a pulse)
                        BlockState st = dy == 4 ? Blocks.HAY_BLOCK.defaultBlockState() : wall ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState();
                        level.setBlock(p, st, Block.UPDATE_CLIENTS);
                    }
                }
            }
        }
        LevelChunk far = inside.get(inside.size() - 1);
        Detonation d = NuclearGameTests.detonation(h, zero, Yield.optimalBurstHeight(15) * scaleFor(g, far, 15), 15, (float) scaleFor(g, far, 15));
        for (LevelChunk c : inside) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        // ruins around the world before the outbreak: the plan, the world after it, the plan from the disk
        int n = inside.size();
        RuinPlan[] before = new RuinPlan[n], beforeDisk = new RuinPlan[n];
        LevelChunkSection[][] expect = new LevelChunkSection[n][];
        for (int i = 0; i < n; i++) {
            LevelChunk c = inside.get(i);
            before[i] = RuinPlans.planFresh(level, d, c, false);
            expect[i] = before[i].testAppliedCopy(level, c);
            beforeDisk[i] = RuinPlans.planOverFlash(level, d, c, 2);
            String same = beforeDisk[i].differs(before[i]);
            if (same != null) Incoming.LOG.info("Chunk {}: plan from disk before flash is not the same as from memory (disk | memory): {}", c.getPos(), same);
        }
        int[][] world = new int[n][];
        for (int i = 0; i < n; i++) world[i] = blocks(inside.get(i));
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        // explosion fire counter - one per layer and ruins, as in the game (ScarQueue.budget)
        ColumnScar.Budget budget = new ColumnScar.Budget(true);
        FlashScorch flash = FlashScorch.forTest(d, keys, budget);
        WorkClock clock = WorkClock.counting(1_000_000L);
        try {
            boolean done = flash.finishForTest(level, d.gameTime() + 10_000);
            h.assertTrue(done && flash.appliedChunks() == n, "the flash layer is stuck in " + flash.appliedChunks() + " chunks of " + n);
            int roofFires = 0, lit = 0;
            for (LevelChunk c : inside) {
                lit += fires(h, c, 8);
                int x = c.getPos().getMinBlockX(), z = c.getPos().getMinBlockZ();
                roofFires += Burning.in(level, new BlockPos(x + 5, ground + 4, z + 5), new BlockPos(x + 10, ground + 4, z + 10));
            }
            h.assertTrue(roofFires > 0, "there are no fire flashes on the roofs: there is nothing at home (there are only fires " + lit + ")");
            // stages of the biome after the layer: ruins do not lower them (there was light before), where the wave replaced the ground - they remain
            int[][] flashBiomes = new int[n][], flashed = new int[n][];
            for (int i = 0; i < n; i++) {
                flashBiomes[i] = biomeLevels(inside.get(i).getSections());
                flashed[i] = blocks(inside.get(i));
            }
            String roofs = roofs(inside, ground, expect);
            // plan of each chunk without pictures before the flash - in three ways
            RuinPlan[] background = new RuinPlan[n];
            String[] ways = {"in the server thread", "in the background", "from disk"};
            for (int i = 0; i < n; i++) {
                LevelChunk c = inside.get(i);
                for (int way = 0; way < 3; way++) {
                    RuinPlan p = RuinPlans.planOverFlash(level, d, c, way);
                    String diff = p.differs(way == 2 ? beforeDisk[i] : before[i]);
                    if (diff != null) h.fail("chunk " + c.getPos() + ": plan on top of layer " + ways[way] + " not the one around the world before the flash (above | to; y - from the bottom of the world): "
                            + diff + "; " + roofs);
                    if (way == 1) background[i] = p;
                }
            }
            // ruins of all chunks but the last by the plans made in the background; the last after the ruins of the explosion are forgotten
            int[] kept = new int[1];
            for (int i = 0; i < n - 1; i++) {
                LevelChunk c = inside.get(i);
                h.assertTrue(background[i].apply(level, c, d, budget), "plan " + c.getPos() + " on top of layer is obsolete");
                // the place that the ruins do not change, but the layer has changed (the light near the wall, which was then demolished by the wave - the slope towards the
                //  ball on the ground before the wave), remains a trace of the layer
                String diff = overFlash(c, expect[i], world[i], flashed[i], kept), biomes = differ(c, expect[i], flashBiomes[i], false);
                if (biomes != null) diff = (diff == null ? "" : diff + "; ") + biomes;
                if (diff != null) h.fail("chunk " + c.getPos() + " after the ruins on top of the layer is not the same as from the ruins alone (world | ruins): " + diff + "; " + roofs);
            }
            NuclearWorld.get(level).forgetRuinsForTest(d.id());
            // after an idle time or a restart: the light's work is the world as it is, what it set burning burns on
            LevelChunk last = inside.get(n - 1);
            int burnt = fires(h, last, 8);
            h.assertTrue(RuinPlanner.plan(level, d, last).apply(level, last, d, budget), "a chunk plan over a forgotten layer is outdated");
            h.assertTrue(fires(h, last, 8) <= burnt, "the ruins lit " + fires(h, last, 8) + " where the light had lit " + burnt);
            Incoming.LOG.info("Ruins on top of the flash layer without pictures before the flash are the same: {} chunks, {} blocks set burning (on the roofs {}), "
                    + "places with a trace of the layer that the ruins do not change, {}; {}", n, lit, roofFires, kept[0], roofs);
        } finally {
            NuclearWorld.get(level).forgetRuinsForTest(d.id());
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * Chunk blocks after ruins on top of the layer: each place - as in {@code expected} (only ruins) or, if the ruins do not change it
     *  ({@code expected} = {@code world}, world before the outbreak), - as after the layer ({@code flashed}). null —
     * so; {@code kept} - how many places with a layer trace.
     */
    @Nullable
    private static String overFlash(LevelChunk chunk, LevelChunkSection[] expected, int[] world, int[] flashed, int[] kept) {
        int[] live = blocks(chunk);
        int n = 0;
        StringBuilder out = new StringBuilder();
        for (int k = 0; k < live.length; k++) {
            int i = k >> 12, c = k & 4095;
            int want = Block.getId(expected[i].getBlockState(c & 15, c >> 8, (c >> 4) & 15));
            if (live[k] == want) continue;
            if (burning(chunk, c & 15, chunk.getMinBuildHeight() + (i << 4) + (c >> 8), (c >> 4) & 15)) continue;
            if (want == world[k] && live[k] == flashed[k]) {
                kept[0]++;
                continue;
            }
            if (n++ < 4) out.append(String.format(Locale.ROOT, " [x %d y %d z %d: %s | %s, before flash %s, after layer %s]", c & 15,
                    chunk.getMinBuildHeight() + (i << 4) + (c >> 8), (c >> 4) & 15, Block.stateById(live[k]), Block.stateById(want),
                    Block.stateById(world[k]), Block.stateById(flashed[k])));
        }
        return n == 0 ? null : n + " places:" + out;
    }

    /** All chunk locations (state numbers), from bottom to top in sections. */
    private static int[] blocks(LevelChunk chunk) {
        LevelChunkSection[] sections = chunk.getSections();
        int[] out = new int[sections.length * 4096];
        for (int i = 0; i < sections.length; i++) {
            for (int k = 0; k < 4096; k++) out[i * 4096 + k] = Block.getId(sections[i].getBlockState(k & 15, k >> 8, (k >> 4) & 15));
        }
        return out;
    }

    /** Chunks are entirely on the site, from the closest one to {@code g}. */
    private static List<LevelChunk> inside(GameTestHelper h, BlockPos g) {
        BlockPos lo = h.absolutePos(BlockPos.ZERO), hi = h.absolutePos(new BlockPos(63, 0, 63));
        List<LevelChunk> inside = new ArrayList<>();
        for (LevelChunk chunk : NuclearGameTests.chunks(h)) {
            ChunkPos c = chunk.getPos();
            if (c.getMinBlockX() >= Math.min(lo.getX(), hi.getX()) && c.getMaxBlockX() <= Math.max(lo.getX(), hi.getX())
                    && c.getMinBlockZ() >= Math.min(lo.getZ(), hi.getZ()) && c.getMaxBlockZ() <= Math.max(lo.getZ(), hi.getZ())) inside.add(chunk);
        }
        inside.sort(Comparator.comparingDouble(c -> Math.hypot(c.getPos().getMiddleBlockX() - g.getX(), c.getPos().getMiddleBlockZ() - g.getZ())));
        return inside;
    }

    /** The scale is 15 kt at the optimal height above {@code g}, at which near the ground in the middle of the chunk {@code c} is {@code cal} cal/cm². */
    private static double scaleFor(BlockPos g, LevelChunk c, double cal) {
        Vec3 mid = new Vec3(c.getPos().getMiddleBlockX() + 0.5, g.getY() + 1, c.getPos().getMiddleBlockZ() + 0.5);
        double lo = 0.002, hi = 1;
        for (int i = 0; i < 50; i++) {
            double s = Math.sqrt(lo * hi);
            Detonation probe = new Detonation(0, new Vec3(g.getX() + 0.5, g.getY() + Yield.optimalBurstHeight(15) * s, g.getZ() + 0.5), g.getY(), 15, false,
                    0, 0, 0, 20_000, 7, (float) s, false, Detonation.OLD_WAVE);
            if (probe.fluence(mid) > cal) hi = s;
            else lo = s;
        }
        return hi;
    }

    /** How many roof boards are demolished by one ruin ({@code expect} - chunks after them), by chunk: line for log and messages. */
    private static String roofs(List<LevelChunk> inside, int ground, LevelChunkSection[][] expect) {
        StringBuilder out = new StringBuilder("roofs demolished:");
        for (int i = 0; i < inside.size(); i++) {
            LevelChunk c = inside.get(i);
            LevelChunkSection[] after = expect[i];
            int gone = 0;
            for (int lx = 5; lx <= 10; lx++) {
                for (int lz = 5; lz <= 10; lz++) {
                    int y = ground + 4, s = c.getSectionIndex(y);
                    if (!after[s].getBlockState(lx, y & 15, lz).is(Blocks.OAK_PLANKS)) gone++;
                }
            }
            out.append(' ').append(gone);
        }
        return out.toString();
    }

    /** Burning blocks of a chunk from the top of the site to {@code up} blocks above it. */
    private static int fires(GameTestHelper h, LevelChunk c, int up) {
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        return Burning.in(h.getLevel(), c, ground, ground + up);
    }

    /**
     * Along one axis of the {@code [a, b]} site: the first of the three chunks is entirely on it and the place of detonation in the 5–6 blocks behind them is on the
     *  side, where the site has a larger reserve (of the 16 blocks in excess of three chunks, there are at least 8 on this side). Indents
     * 6 and 5 - the same distance to the middle of the chunks on both sides ({@code getMiddleBlockX} + 0,5 - not the middle of the chunk).
     */
    private static int[] gridSide(int a, int b) {
        int first = (a + 15) >> 4, last = ((b + 1) >> 4) - 1;
        int after = b - ((first + 3) << 4) + 1, before = ((last - 2) << 4) - a;
        return after >= before ? new int[]{first, ((first + 3) << 4) + 5} : new int[]{last - 2, ((last - 2) << 4) - 5};
    }

    /** The top of the site in a chunk: scorched earth, burning turf and plants, plants the light left whole. */
    private static int[] surface(GameTestHelper h, LevelChunk c) {
        ServerLevel level = h.getLevel();
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        int[] n = new int[3];
        for (int x = c.getPos().getMinBlockX(); x <= c.getPos().getMaxBlockX(); x++) {
            for (int z = c.getPos().getMinBlockZ(); z <= c.getPos().getMaxBlockZ(); z++) {
                BlockState top = level.getBlockState(new BlockPos(x, ground, z)), above = level.getBlockState(new BlockPos(x, ground + 1, z));
                if (top.is(Blocks.DIRT) || top.is(Blocks.COARSE_DIRT) || top.is(Blocks.PODZOL)) n[0]++;
                boolean burns = !above.is(Blocks.HAY_BLOCK) && !above.is(Blocks.WHITE_WOOL) && Fires.burns(level, new BlockPos(x, ground + 1, z));
                if (burns || Fires.burns(level, new BlockPos(x, ground, z))) n[1]++;
                if (!burns && (above.is(Blocks.SHORT_GRASS) || above.is(Blocks.TALL_GRASS))) n[2]++;
            }
        }
        return n;
    }

    /** A plant on fire, or the top of one: the plan holds what the fire will leave of it. */
    private static boolean burning(LevelChunk chunk, int x, int y, int z) {
        BlockPos at = chunk.getPos().getBlockAt(x, y, z);
        BlockState st = chunk.getBlockState(at);
        return (st.is(Blocks.SHORT_GRASS) || st.is(Blocks.TALL_GRASS)) && chunk.getLevel() instanceof ServerLevel level
                && (Fires.burns(level, at) || Fires.burns(level, at.below()));
    }

    /** Places and cells of the biome where the chunk is not the same as sections {@code expected} (before 4 examples), or null. */
    @Nullable
    private static String differ(LevelChunk chunk, LevelChunkSection[] expected) {
        return differ(chunk, expected, null, true);
    }

    /** Stages of the scorched biome ({@link #level}) section cells: section × 64 + cell. */
    private static int[] biomeLevels(LevelChunkSection[] sections) {
        int[] out = new int[sections.length * 64];
        for (int i = 0; i < sections.length; i++) {
            for (int k = 0; k < 64; k++) out[i * 64 + k] = level(sections[i].getNoiseBiome(k & 3, k >> 4, (k >> 2) & 3));
        }
        return out;
    }

    /**
     * Same; {@code floor} - stages of the biome that are already standing (flare layer): the cell is no weaker than them and the one in
     * {@code expected} (ruins do not lower the level), and without a stage - biome {@code expected}. {@code withBlocks} - false:
     * biome cells only.
     */
    @Nullable
    private static String differ(LevelChunk chunk, LevelChunkSection[] expected, @Nullable int[] floor, boolean withBlocks) {
        LevelChunkSection[] live = chunk.getSections();
        int blocks = 0, biomes = 0;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < live.length; i++) {
            int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) {
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        BlockState was = live[i].getBlockState(x, y, z), want = expected[i].getBlockState(x, y, z);
                        if (withBlocks && was != want && !burning(chunk, x, y0 + y, z) && blocks++ < 4) out.append(String.format(Locale.ROOT, " [x %d y %d z %d: %s | %s]", x, y0 + y, z, was, want));
                    }
                }
            }
            for (int y = 0; y < 4; y++) {
                for (int z = 0; z < 4; z++) {
                    for (int x = 0; x < 4; x++) {
                        Holder<Biome> was = live[i].getNoiseBiome(x, y, z), want = expected[i].getNoiseBiome(x, y, z);
                        int least = floor == null ? 0 : Math.max(level(want), floor[i * 64 + (y << 4 | z << 2 | x)]);
                        boolean same = least == 0 ? was.equals(want) : level(was) == least;
                        if (!same && biomes++ < 4) out.append(String.format(Locale.ROOT, " [biome x %d y %d z %d: %s | %s%s]", x * 4, y0 + y * 4, z * 4,
                                was.unwrapKey().map(k -> k.location().toString()).orElse("?"), want.unwrapKey().map(k -> k.location().toString()).orElse("?"),
                                least > level(want) ? ", layer - step " + least : ""));
                    }
                }
            }
        }
        return blocks + biomes == 0 ? null : blocks + " places, " + biomes + " biome cells:" + out;
    }

    /**
     * 19.11 complaint: the flash set a fire block on nearly every turf column 3–5 km from 1 Mt. One law ({@code RuinPlanner.kindling},
     * {@code Kindling}): the flash ignites only dry fuel, with {@code PulseIgnition.share}. Light ~30 cal/cm² at the far chunks (15 kt:
     * every fuel's median is below it): green plains turf — burned, no fire; hay bales — fire on them; wool behind a glass roof — fire
     * on the wool (one window ×{@code GlassPath.GLASS} however obliquely the ray crosses the wall); wool in a closed stone box or under tinted glass — none; a plank-roofed house — none (thick wood does not sustain); a savanna chunk (cured
     * grass, downfall 0) — fire on most turf columns. Flash layer only (no wave).
     */
    @GameTest(template = "range", timeoutTicks = 40, batch = "nuke_flash_kindling", skyAccess = true, manualOnly = true)
    public static void flashIgnitesOnlyDryFuel(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        fillBiome(h, 0, 63, Biomes.PLAINS);
        plants(h);
        BlockPos zero = new BlockPos(60, 12, 60), g = h.absolutePos(zero);
        int ground = h.absolutePos(new BlockPos(0, 11, 0)).getY();
        List<LevelChunk> inside = inside(h, g);
        h.assertTrue(inside.size() >= 4, "chunks entirely on site " + inside.size());
        LevelChunk far = inside.get(inside.size() - 1), dry = inside.get(inside.size() - 2);
        // the savanna chunk: cured grass
        Holder<Biome> savanna = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.SAVANNA);
        dry.fillBiomesFromNoise((x, y, z, sampler) -> savanna, level.getChunkSource().randomState().sampler());
        dry.setUnsaved(true);
        int fx = far.getPos().getMinBlockX(), fz = far.getPos().getMinBlockZ();
        // hay bales on turf
        BlockPos[] hay = {new BlockPos(fx + 1, ground + 1, fz + 1), new BlockPos(fx + 1, ground + 1, fz + 14), new BlockPos(fx + 14, ground + 1, fz + 1),
                new BlockPos(fx + 14, ground + 1, fz + 14)};
        for (BlockPos p : hay) level.setBlock(p, Blocks.HAY_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
        // boxes 5×5 outside, interior 3×3×2: glass roof with wool; stone roof with wool; plank house
        // the glass box nearer the burst (it lies toward +x, +z of the far chunk): the stone box must not shade it
        box(level, fx + 9, fz + 3, ground, Blocks.GLASS, Blocks.GLASS, Blocks.WHITE_WOOL);
        box(level, fx + 3, fz + 3, ground, Blocks.STONE_BRICKS, Blocks.STONE_BRICKS, Blocks.WHITE_WOOL);
        box(level, fx + 3, fz + 9, ground, Blocks.OAK_PLANKS, Blocks.OAK_PLANKS, null);
        // tinted glass blocks light: it shatters like glass, yet stops the pulse like a wall; in the chunk under the
        // burst, where rays from the far chunk toward the ball pass high above it (a neighbour of the far chunk would shade its boxes)
        LevelChunk tinted = inside.get(0);
        int tx = tinted.getPos().getMinBlockX() + 5, tz = tinted.getPos().getMinBlockZ() + 5;
        box(level, tx, tz, ground, Blocks.TINTED_GLASS, Blocks.TINTED_GLASS, Blocks.WHITE_WOOL);
        Detonation d = NuclearGameTests.detonation(h, zero, Yield.optimalBurstHeight(15) * scaleFor(g, far, 30), 15, (float) scaleFor(g, far, 30));
        for (LevelChunk c : inside) {
            for (int dx = -RuinPlanner.REACH; dx <= RuinPlanner.REACH; dx++) {
                for (int dz = -RuinPlanner.REACH; dz <= RuinPlanner.REACH; dz++) level.getChunk(c.getPos().x + dx, c.getPos().z + dz);
            }
        }
        long[] keys = inside.stream().mapToLong(c -> c.getPos().toLong()).toArray();
        FlashScorch flash = FlashScorch.forTest(d, keys, new ColumnScar.Budget(true));
        try {
            h.assertTrue(flash.finishForTest(level, d.gameTime() + 10_000) && flash.appliedChunks() == inside.size(), "the flash layer is stuck");
            String setup = String.format(Locale.ROOT, "far chunk %.1f cal/cm²", d.fluence(new Vec3(far.getPos().getMiddleBlockX(), ground + 1, far.getPos().getMiddleBlockZ())));
            int turf = 0, burned = 0;
            for (LevelChunk c : inside) {
                if (c == dry) continue;
                int[] f = surface(h, c);
                turf += f[1];
                burned += f[0];
            }
            h.assertTrue(burned > 0, "the flash burned no turf: nothing checked; " + setup);
            h.assertTrue(turf == 0, turf + " fires on green turf; " + setup);
            int bales = 0;
            for (BlockPos p : hay) if (Fires.burns(level, p)) bales++;
            h.assertTrue(bales >= 3, "fire on " + bales + " of 4 hay bales; " + setup);
            h.assertTrue(firesIn(level, fx + 9, fz + 3, ground) > 0, "no fire behind the glass; " + setup);
            // the wool burns, never the floor beside it or what is past the wall
            int onWool = 0;
            for (int[] o : new int[][]{{1, 1}, {3, 1}, {1, 3}, {3, 3}}) {
                if (Fires.burns(level, new BlockPos(fx + 9 + o[0], ground + 1, fz + 3 + o[1]))) onWool++;
            }
            int around = Burning.in(level, new BlockPos(fx + 8, ground + 1, fz + 2), new BlockPos(fx + 14, ground + 6, fz + 8));
            h.assertTrue(onWool == around, "glass box: " + onWool + " fires on wool of " + around + " in and around it; " + setup);
            h.assertTrue(firesIn(level, fx + 3, fz + 3, ground) == 0, "fire in a closed stone box; " + setup);
            h.assertTrue(firesIn(level, fx + 3, fz + 9, ground) == 0, "fire in or on a plank house; " + setup);
            h.assertTrue(firesIn(level, tx, tz, ground) == 0, "fire behind tinted glass; " + setup);
            int savannaFires = surface(h, dry)[1];
            h.assertTrue(savannaFires > 64, "cured grass: " + savannaFires + " fires of 256 columns; " + setup);
            Incoming.LOG.info("Flash kindling: {}, green turf 0 fires over {} burned columns, hay {} of 4, savanna {} fires", setup, burned, bales, savannaFires);
        } finally {
            for (LevelChunk c : inside) Burning.out(level, c);
        }
        h.succeed();
    }

    /**
     * Cured grass by the game's own climate ({@code Kindling.DRY_DOWNFALL}): of the vanilla overworld biomes exactly the arid and
     * savanna ones (downfall 0, no precipitation) count; plains, forests, taiga, windswept hills (0.3) do not.
     */
    @GameTest(template = "pad", batch = "nuke_flash_kindling", manualOnly = true)
    public static void curedGrassFollowsVanillaClimate(GameTestHelper h) {
        var biomes = h.getLevel().registryAccess().registryOrThrow(Registries.BIOME);
        java.util.Set<ResourceKey<Biome>> arid = java.util.Set.of(Biomes.DESERT, Biomes.SAVANNA, Biomes.SAVANNA_PLATEAU, Biomes.WINDSWEPT_SAVANNA,
                Biomes.BADLANDS, Biomes.ERODED_BADLANDS, Biomes.WOODED_BADLANDS);
        for (ResourceKey<Biome> key : biomes.registryKeySet()) {
            if (!key.location().getNamespace().equals("minecraft")) continue;
            Holder<Biome> b = biomes.getHolderOrThrow(key);
            if (b.is(net.minecraft.tags.BiomeTags.IS_NETHER) || b.is(net.minecraft.tags.BiomeTags.IS_END)) continue;
            h.assertTrue(ua.zentix.incoming.nuclear.world.Kindling.cured(b) == arid.contains(key), key.location() + ": cured " + ua.zentix.incoming.nuclear.world.Kindling.cured(b));
        }
        h.succeed();
    }

    /** Box 5 × 5 × 4 at {@code x, z} on {@code ground}: walls, roof and, if given, four fuel blocks on the floor. */
    private static void box(ServerLevel level, int x, int z, int ground, Block wall, Block roof, @Nullable Block fuel) {
        for (int dx = 0; dx < 5; dx++) {
            for (int dz = 0; dz < 5; dz++) {
                for (int dy = 1; dy <= 4; dy++) {
                    boolean side = dx == 0 || dx == 4 || dz == 0 || dz == 4;
                    Block b = dy == 4 ? roof : side ? wall : Blocks.AIR;
                    level.setBlock(new BlockPos(x + dx, ground + dy, z + dz), b.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
        if (fuel != null) {
            for (int[] o : new int[][]{{1, 1}, {3, 1}, {1, 3}, {3, 3}}) level.setBlock(new BlockPos(x + o[0], ground + 1, z + o[1]), fuel.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    /** Burning blocks of the box at {@code x, z} ({@link #box}) and on it. */
    private static int firesIn(ServerLevel level, int x, int z, int ground) {
        return Burning.in(level, new BlockPos(x, ground + 1, z), new BlockPos(x + 4, ground + 6, z + 4));
    }

    /**
     * Test biome (devtest data): plains with downfall 0 — grass cured by its climate ({@code Kindling}), so turf carries a fuel bed the
     * flash ignites, while rain stays on and light still darkens the biome ({@code ScorchedBiomes}). For tests that need ground fire
     * (since 19.11 green turf never holds one).
     */
    static final ResourceKey<Biome> DRY_MEADOW = ResourceKey.create(Registries.BIOME, Incoming.id("test_dry_meadow"));

    /** Plants above the turf of the site: grass, after two - tall grass in two blocks. */
    private static void plants(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = 0; x < 64; x++) {
            for (int z = 0; z < 64; z++) {
                BlockPos p = h.absolutePos(new BlockPos(x, 12, z));
                if ((x + z) % 3 == 0) {
                    level.setBlock(p, Blocks.TALL_GRASS.defaultBlockState(), Block.UPDATE_CLIENTS);
                    level.setBlock(p.above(), Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER), Block.UPDATE_CLIENTS);
                } else {
                    level.setBlock(p, Blocks.SHORT_GRASS.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
            }
        }
    }

    /** The cell biome of the {@code z0..z1} rows of the platform at full height is like {@code /fillbiome}. */
    static void fillBiome(GameTestHelper h, int z0, int z1, ResourceKey<Biome> key) {
        ServerLevel level = h.getLevel();
        Holder<Biome> biome = level.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(key);
        BlockPos a = h.absolutePos(new BlockPos(0, -16, z0)), b = h.absolutePos(new BlockPos(63, 39, z1));
        int qx0 = QuartPos.fromBlock(Math.min(a.getX(), b.getX())), qx1 = QuartPos.fromBlock(Math.max(a.getX(), b.getX()));
        int qy0 = QuartPos.fromBlock(Math.min(a.getY(), b.getY())), qy1 = QuartPos.fromBlock(Math.max(a.getY(), b.getY()));
        int qz0 = QuartPos.fromBlock(Math.min(a.getZ(), b.getZ())), qz1 = QuartPos.fromBlock(Math.max(a.getZ(), b.getZ()));
        for (int cx = qx0 >> 2; cx <= qx1 >> 2; cx++) {
            for (int cz = qz0 >> 2; cz <= qz1 >> 2; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                chunk.fillBiomesFromNoise((x, y, z, s) -> x >= qx0 && x <= qx1 && y >= qy0 && y <= qy1 && z >= qz0 && z <= qz1 ? biome
                        : chunk.getNoiseBiome(x, y, z), level.getChunkSource().randomState().sampler());
                chunk.setUnsaved(true);
            }
        }
    }

    private static Holder<Biome> biomeAt(GameTestHelper h, int x, int y, int z) {
        BlockPos p = h.absolutePos(new BlockPos(x, y, z));
        return h.getLevel().getNoiseBiome(QuartPos.fromBlock(p.getX()), QuartPos.fromBlock(p.getY()), QuartPos.fromBlock(p.getZ()));
    }

    private static int level(Holder<Biome> b) {
        return b.is(CHARRED) ? 3 : b.is(SCORCHED) ? 2 : b.is(SINGED) ? 1 : 0;
    }

    private static void assertBiome(GameTestHelper h, int x, int z, ResourceKey<Biome> key) {
        Holder<Biome> b = biomeAt(h, x, 12, z);
        if (!b.is(key)) h.fail("biome in " + x + ", " + z + " — " + b.unwrapKey().map(k -> k.location().toString()).orElse("?") + ", not " + key.location());
    }
}
