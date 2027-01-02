package ua.zentix.fires;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.AfterBatch;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;

/** How the game's fire becomes ours; how that burns is the library's, {@code FireTest}. */
@GameTestHolder(WorldFires.ID)
@PrefixGameTestTemplate(false)
public final class FiresGameTests {
    private static final BlockPos AT = new BlockPos(2, 2, 2);

    static {
        // the server of tests has it off
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> e.getServer().getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(true, e.getServer()));
    }

    /** With a flint, on boards: the player's fire takes hold, the game's block is gone, the save names the player. */
    @GameTest(template = "pad", timeoutTicks = 6000)
    public static void aPlayersFlintLightsBoards(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos wood = t.absolutePos(AT);
        level.setBlockAndUpdate(wood, Blocks.OAK_PLANKS.defaultBlockState());
        Player p = t.makeMockPlayer(GameType.SURVIVAL);
        ItemStack flint = new ItemStack(Items.FLINT_AND_STEEL);
        p.setItemInHand(InteractionHand.MAIN_HAND, flint);
        flint.useOn(new UseOnContext(p, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(wood).add(0, .5, 0), Direction.UP, wood, false)));
        t.assertTrue(level.getBlockState(wood.above()).is(Blocks.FIRE), "the flint struck no fire");
        t.startSequence().thenWaitUntil(() -> t.assertTrue(Fires.burns(level, wood), "the boards have not caught")).thenExecute(() -> {
            t.assertTrue(level.getBlockState(wood.above()).isAir(), "the game's fire stays beside ours");
        }).thenIdle(20).thenExecute(() -> {
            CompoundTag saved = level.getChunkAt(wood).writeAttachmentsToNBT(level.registryAccess());
            String causes = saved == null ? "" : saved.getCompound("zentix_effects:burnt").getList("causes", 10).toString();
            String who = new IntArrayTag(UUIDUtil.uuidToIntArray(p.getUUID())).toString();
            t.assertTrue(causes.contains(who), "who lit it is not known: " + causes);
        }).thenWaitUntil(() -> t.assertTrue(!Fires.burns(level, wood), "it still burns")).thenSucceed();
    }

    /** A hearth with nothing to burn near burns on and lights nothing; boards put against it catch. */
    @GameTest(template = "pad", timeoutTicks = 2400)
    public static void aHearthBurnsOnAndLightsWhatTouchesIt(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos stone = t.absolutePos(AT), fire = stone.above();
        level.setBlockAndUpdate(stone, Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(fire.east(2), Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(fire, Blocks.FIRE.defaultBlockState());
        t.startSequence().thenIdle(400).thenExecute(() -> {
            t.assertTrue(level.getBlockState(fire).is(Blocks.FIRE), "the hearth went out");
            t.assertTrue(!Fires.burns(level, fire.east(2)), "it lights over a gap");
            level.setBlockAndUpdate(fire.west(), Blocks.OAK_PLANKS.defaultBlockState());
        }).thenWaitUntil(() -> t.assertTrue(Fires.burns(level, fire.west()), "boards against it do not catch"))
                .thenExecute(() -> t.assertTrue(level.getBlockState(fire).is(Blocks.FIRE), "the hearth went out")).thenSucceed();
    }

    /** The char stays a log, and the game would keep a fire on it for ever. Chance, by the place, leaves a log as char or not: so a row of them, one of which is. */
    @GameTest(template = "pad", timeoutTicks = 12000)
    public static void aFireOnABurntLogGoesOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        List<BlockPos> logs = new ArrayList<>();
        for (int y = 0; y < 8; y++) logs.add(t.absolutePos(AT.above(2 * y)));
        BlockPos[] left = {null};
        for (BlockPos p : logs) {
            level.setBlockAndUpdate(p, Blocks.OAK_LOG.defaultBlockState());
            Fires.light(level, p, Cause.of(WorldFires.ORIGIN, null, null, WorldRules.ALL));
        }
        t.startSequence().thenWaitUntil(() -> t.assertTrue(logs.stream().allMatch(p -> Fires.burns(level, p)), "not lit"))
                .thenWaitUntil(() -> t.assertTrue(logs.stream().noneMatch(p -> Fires.burns(level, p) || Fires.fuel(level, p)), "it still burns"))
                .thenExecute(() -> {
                    for (BlockPos p : logs) if (level.getBlockState(p).is(Blocks.OAK_LOG)) left[0] = p;
                    t.assertTrue(left[0] != null, "no charred log is left");
                    level.setBlockAndUpdate(left[0].above(), Blocks.FIRE.defaultBlockState());
                }).thenWaitUntil(() -> t.assertTrue(level.getBlockState(left[0].above()).isAir(), "it burns on on a burnt log")).thenSucceed();
    }

    /** Lava, lightning: none has a line of code here, the game puts its fire down for them. */
    @GameTest(template = "pad", timeoutTicks = 1200)
    public static void lavaLightsBoards(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos lava = t.absolutePos(AT);
        for (Direction d : Direction.Plane.HORIZONTAL) level.setBlockAndUpdate(lava.relative(d), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(lava, Blocks.LAVA.defaultBlockState());
        List<BlockPos> wood = new ArrayList<>();
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) wood.add(lava.offset(x, 2, z));
        for (BlockPos p : wood) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        t.onEachTick(() -> {
            if (level.getFluidState(lava).is(FluidTags.LAVA)) level.getFluidState(lava).randomTick(level, lava, level.random);
        });
        t.succeedWhen(() -> t.assertTrue(wood.stream().anyMatch(p -> Fires.burns(level, p)), "lava lights nothing"));
    }

    @GameTest(template = "pad", timeoutTicks = 1200)
    public static void lightningLightsBoards(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos wood = t.absolutePos(AT);
        level.setBlockAndUpdate(wood, Blocks.OAK_PLANKS.defaultBlockState());
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(level);
        bolt.moveTo(Vec3.atBottomCenterOf(wood.above()));
        level.addFreshEntity(bolt);
        t.succeedWhen(() -> t.assertTrue(Fires.burns(level, wood), "lightning lights nothing"));
    }

    /**
     * A house of the game, built by nobody here: lit at one block of the floor, all of it goes, whatever its author joined. Of 200 it took 300 to 580 s, the
     * longest for a last post on its own; the test's place, and with it the chance, is another in every run.
     */
    @GameTest(template = "pad", batch = "village", timeoutTicks = 24000)
    public static void aVillageHouseBurnsDown(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        // off the platform: it is too small
        BlockPos at = t.absolutePos(BlockPos.ZERO).offset(200, 100, 200);
        ChunkPos middle = new ChunkPos(at);
        List<ChunkPos> near = ChunkPos.rangeClosed(middle, 3).toList();
        for (ChunkPos c : near) {
            level.setChunkForced(c.x, c.z, true);
            level.getChunk(c.x, c.z);
        }
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-8, -1, -8), at.offset(24, -1, 24))) level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), 2);
        level.getStructureManager().getOrCreate(ResourceLocation.withDefaultNamespace("village/plains/houses/plains_medium_house_1"))
                .placeInWorld(level, at, at, new StructurePlaceSettings(), level.random, 2);
        List<BlockPos> wood = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(at, at.offset(16, 16, 16))) if (Fires.fuel(level, p)) wood.add(p.immutable());
        BlockPos lit = wood.stream().filter(p -> level.getBlockState(p).is(Blocks.OAK_PLANKS) && level.getBlockState(p.above()).isAir()).findFirst().orElseThrow();
        level.setBlockAndUpdate(lit.above(), Blocks.FIRE.defaultBlockState());
        t.startSequence().thenWaitUntil(() -> t.assertTrue(Fires.burns(level, lit), "the floor has not caught"))
                .thenWaitUntil(() -> t.assertTrue(wood.stream().noneMatch(p -> Fires.burns(level, p)), "it still burns")).thenExecute(() -> {
                    long left = wood.stream().filter(p -> Fires.fuel(level, p)).count();
                    for (ChunkPos c : near) level.setChunkForced(c.x, c.z, false);
                    t.assertTrue(left < wood.size() / 5, "of " + wood.size() + " blocks that burn " + left + " are whole");
                }).thenSucceed();
    }

    /** What answers fire itself does so, and is not burnt for boards. */
    @GameTest(template = "pad", timeoutTicks = 1200)
    public static void tntIsLit(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        t.setBlock(AT, Blocks.OAK_PLANKS);
        // over the flame: beside it the wind decides how soon
        t.setBlock(AT.above(), Blocks.TNT);
        Fires.light(level, t.absolutePos(AT), Cause.of(WorldFires.ORIGIN, null, null, WorldRules.ALL));
        t.succeedWhen(() -> {
            t.assertEntityPresent(EntityType.TNT);
            t.assertBlockPresent(Blocks.AIR, AT.above());
            t.killAllEntitiesOfClass(PrimedTnt.class);
        });
    }

    /** The library's command with this mod alone: the game's fire goes before it lights the wood it stands on, a hearth stays, and wood that burns goes out. */
    @GameTest(template = "pad", batch = "put_out", timeoutTicks = 2400)
    public static void oneCommandPutsOutTheGamesFireToo(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos wood = t.absolutePos(AT), hearth = wood.offset(2, 0, 2);
        for (BlockPos p : List.of(wood, wood.west(2), wood.north(2))) level.setBlockAndUpdate(p, Blocks.OAK_PLANKS.defaultBlockState());
        level.setBlockAndUpdate(hearth, Blocks.NETHERRACK.defaultBlockState());
        level.setBlockAndUpdate(hearth.above(), Blocks.FIRE.defaultBlockState());
        t.startSequence().thenIdle(5).thenExecute(() -> {
            level.setBlockAndUpdate(wood.above(), Blocks.FIRE.defaultBlockState());
            Fires.light(level, wood.west(2), OrdinaryFire.NOBODY);
            try {
                t.assertTrue(level.getServer().getCommands().getDispatcher().execute("clearfire", level.getServer().createCommandSourceStack().withSuppressedOutput()) == 1, "it did not work");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                t.fail("no such command: " + e.getMessage());
            }
        }).thenIdle(20).thenExecute(() -> {
            t.assertTrue(level.getBlockState(wood.above()).isAir(), "the game's fire stands");
            t.assertTrue(!Fires.burns(level, wood) && !Fires.burns(level, wood.west(2)), "wood burns");
        }).thenIdle(1200).thenExecute(() -> {
            t.assertTrue(!Fires.burns(level, wood) && !Fires.burns(level, wood.west(2)) && level.getBlockState(wood).is(Blocks.OAK_PLANKS), "it lit again");
            t.assertTrue(level.getBlockState(hearth.above()).is(Blocks.FIRE), "the hearth is out");
        }).thenSucceed();
    }

    /** With the setting off a fire block still lights what it touches, and that burns alone. */
    @GameTest(template = "pad", batch = "kept", timeoutTicks = 4000)
    public static void aFireThatMayNotSpreadTakesOneBlock(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        WorldFires.SPREADS.set(false);
        BlockPos a = t.absolutePos(AT), b = a.east();
        level.setBlockAndUpdate(a, Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(b, Blocks.WHITE_WOOL.defaultBlockState());
        Fires.light(level, a, OrdinaryFire.NOBODY);
        t.startSequence().thenWaitUntil(() -> t.assertTrue(!Fires.burns(level, a), "it still burns")).thenExecute(() -> {
            boolean whole = level.getBlockState(b).is(Blocks.WHITE_WOOL) && !Fires.burns(level, b);
            t.assertTrue(whole, "it went on to the next");
        }).thenSucceed();
    }

    @AfterBatch(batch = "kept")
    public static void spreadsAgain(ServerLevel level) {
        WorldFires.SPREADS.set(true);
    }

    @GameTest(template = "pad", batch = "ruled", timeoutTicks = 400)
    public static void theWorldsRuleHolds(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        var rule = level.getGameRules().getRule(GameRules.RULE_DOFIRETICK);
        rule.set(false, level.getServer());
        BlockPos wood = t.absolutePos(AT);
        level.setBlockAndUpdate(wood, Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(wood.above(), Blocks.FIRE.defaultBlockState());
        t.runAfterDelay(200, () -> {
            boolean lit = Fires.burns(level, wood) || !level.getBlockState(wood.above()).is(Blocks.FIRE);
            rule.set(true, level.getServer());
            t.assertTrue(!lit, "fire acts though the rule is off");
            t.succeed();
        });
    }
}
