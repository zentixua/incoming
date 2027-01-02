package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.BunkerBusterEntity;
import ua.zentix.incoming.registry.ModDataMaps.Penetrability;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.destruction.law.Cut;
import ua.zentix.incoming.warhead.Warheads;

import java.util.List;

/** Material metres versus world geometry, using the actual loaded data map and shared production paths. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ThicknessGameTests {
    private ThicknessGameTests() {}
    private static final Vec3 DOWN = new Vec3(0, -1, 0);

    @GameTest(template = "range", timeoutTicks = 30, batch = "thickness_material", skyAccess = true, manualOnly = true)
    public static void loadedTagsAndHalfShapeAgreeWithSupport(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos p = h.absolutePos(new BlockPos(32, 18, 32));
        var slab = Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        level.setBlock(p, slab, 2);
        double charge = WeaponType.ROCKET.spec().charge();
        var support = Warheads.support(level, new Vec3(p.getX() + 0.5, p.getY() + 0.5, p.getZ() + 0.5), charge, DOWN).orElseThrow();
        h.assertTrue(Math.abs(Penetrability.of(slab).thickness() - 0.04) < 1e-9, "wooden slab tag was not loaded");
        h.assertTrue(support.slab() == 1, "half a block is one block of the way: " + support);
        double expected = Cut.POOR.depth(charge, Cut.ON_FACE) / 0.04;
        h.assertTrue(Math.abs(support.breach() - expected) < 0.01, "material path and geometric support disagree: " + support);
        for (var block : List.of(Blocks.DIRT, Blocks.STONE, Blocks.IRON_ORE, Blocks.TERRACOTTA, Blocks.OAK_LOG)) {
            h.assertTrue(Penetrability.of(block.defaultBlockState()).thickness() == 1, "natural material was thinned: " + block);
        }
        h.succeed();
    }

    /** A nose that has gone through one layer of boards bursts in the next with solid blocks on every side: it still lies on the face it flew at, and cuts on. */
    @GameTest(template = "range", timeoutTicks = 30, batch = "thickness_material", skyAccess = true, manualOnly = true)
    public static void chargeInTheSecondLayerKeepsItsFace(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos top = h.absolutePos(new BlockPos(32, 18, 32));
        for (BlockPos p : BlockPos.betweenClosed(top.offset(-2, -2, -2), top.offset(2, 0, 2))) level.setBlock(p, Blocks.OAK_PLANKS.defaultBlockState(), 2);
        var support = Warheads.support(level, Vec3.atCenterOf(top.below()).add(0, 0.45, 0), WeaponType.ROCKET.spec().charge(), DOWN).orElseThrow();
        h.assertTrue(support.normal().distanceTo(DOWN) < 1e-6 && support.slab() == 3, "three layers of boards from the top, straight down: " + support);
        h.succeed();
    }

    /**
     * Unlisted axe-mined blocks (stand-ins for other mods' wood): a full block is solid timber like the bookshelf, a thin
     * shape boards like planks (release audit #886: every one counted as planks).
     */
    @GameTest(template = "range", timeoutTicks = 30, batch = "thickness_material", skyAccess = true, manualOnly = true)
    public static void unlistedWoodIsBoardsOnlyWhenThin(GameTestHelper h) {
        var bamboo = Blocks.BAMBOO_BLOCK.defaultBlockState();
        var ladder = Blocks.LADDER.defaultBlockState();
        for (var state : List.of(bamboo, ladder)) {
            h.assertTrue(Penetrability.find(state) == null && state.is(BlockTags.MINEABLE_WITH_AXE), "not an unlisted axe block: " + state);
        }
        h.assertValueEqual(Penetrability.of(bamboo), Penetrability.of(Blocks.BOOKSHELF.defaultBlockState()), "full wooden block");
        h.assertValueEqual(Penetrability.of(ladder), Penetrability.of(Blocks.OAK_PLANKS.defaultBlockState()), "thin wooden block");
        h.succeed();
    }

    /** Adding thickness must not also change what a bomb takes a newly mapped block for. */
    @GameTest(template = "range", timeoutTicks = 30, batch = "thickness_material", skyAccess = true, manualOnly = true)
    public static void newEntriesPreserveLegacyMaterialFallback(GameTestHelper h) {
        for (var block : List.of(
                Blocks.BRICK_SLAB, Blocks.BRICK_STAIRS, Blocks.BRICK_WALL,
                Blocks.COBBLESTONE_SLAB, Blocks.COBBLESTONE_STAIRS, Blocks.COBBLESTONE_WALL,
                Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_TILES, Blocks.CRACKED_POLISHED_BLACKSTONE_BRICKS,
                Blocks.DEEPSLATE_BRICK_SLAB, Blocks.DEEPSLATE_BRICK_STAIRS, Blocks.DEEPSLATE_BRICK_WALL,
                Blocks.DEEPSLATE_TILE_SLAB, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.DEEPSLATE_TILE_WALL,
                Blocks.END_STONE_BRICK_SLAB, Blocks.END_STONE_BRICK_STAIRS, Blocks.END_STONE_BRICK_WALL,
                Blocks.MOSSY_COBBLESTONE_SLAB, Blocks.MOSSY_COBBLESTONE_STAIRS, Blocks.MOSSY_COBBLESTONE_WALL,
                Blocks.MOSSY_STONE_BRICK_SLAB, Blocks.MOSSY_STONE_BRICK_STAIRS, Blocks.MOSSY_STONE_BRICK_WALL,
                Blocks.MUD_BRICK_SLAB, Blocks.MUD_BRICK_STAIRS, Blocks.MUD_BRICK_WALL,
                Blocks.NETHER_BRICK_SLAB, Blocks.NETHER_BRICK_STAIRS, Blocks.NETHER_BRICK_WALL,
                Blocks.POLISHED_BLACKSTONE_BRICK_SLAB, Blocks.POLISHED_BLACKSTONE_BRICK_STAIRS, Blocks.POLISHED_BLACKSTONE_BRICK_WALL,
                Blocks.RED_NETHER_BRICK_SLAB, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.RED_NETHER_BRICK_WALL,
                Blocks.STONE_BRICK_SLAB, Blocks.STONE_BRICK_STAIRS, Blocks.STONE_BRICK_WALL,
                Blocks.OAK_SLAB, Blocks.OAK_STAIRS, Blocks.OAK_DOOR,
                Blocks.OAK_TRAPDOOR, Blocks.OAK_FENCE, Blocks.OAK_FENCE_GATE)) {
            var state = block.defaultBlockState();
            var entry = Penetrability.of(state);
            h.assertTrue(entry.kind() == ua.zentix.incoming.warhead.Penetration.Kind.ROCK && entry.s() == 1,
                    "new thickness entry changed the legacy bomb medium: " + block + " " + entry);
        }
        h.succeed();
    }

    @GameTest(template = "range", timeoutTicks = 30, batch = "thickness_bomb", skyAccess = true, manualOnly = true)
    public static void bombSensorCountsMaterialWhileTravelCountsWorldDistance(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos top = h.absolutePos(new BlockPos(32, 30, 32));
        // Ten full blocks of concrete represent only two material metres, below the four-metre void-sensor threshold.
        for (int i = 0; i < 10; i++) level.setBlock(top.below(i), Blocks.GRAY_CONCRETE.defaultBlockState(), 2);
        var path = BunkerBusterEntity.plan(level, Vec3.atBottomCenterOf(top.above()), DOWN, 500, 0);
        var step = path.steps().stream().filter(s -> s.pos().equals(top.below(9))).findFirst().orElseThrow();
        h.assertTrue(Math.abs(step.s() - 10) < 1e-6, "represented thickness compressed world travel");
        h.assertTrue(Math.abs(step.armed() - 2) < 1e-6, "void sensor counted full blocks instead of material");
        h.assertTrue(path.end() != BunkerBusterEntity.Path.End.VOID, "two material metres armed the four-metre sensor");
        h.succeed();
    }
}
