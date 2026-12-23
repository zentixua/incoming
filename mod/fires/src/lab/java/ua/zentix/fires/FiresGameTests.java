package ua.zentix.fires;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.UUIDUtil;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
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

    /** The char stays a log, and the game would keep a fire on it for ever. */
    @GameTest(template = "pad", timeoutTicks = 12000)
    public static void aFireOnABurntLogGoesOut(GameTestHelper t) {
        ServerLevel level = t.getLevel();
        BlockPos log = t.absolutePos(AT);
        level.setBlockAndUpdate(log, Blocks.OAK_LOG.defaultBlockState());
        Fires.light(level, log, Cause.of(WorldFires.ORIGIN, null, null, WorldRules.ALL));
        t.startSequence().thenWaitUntil(() -> t.assertTrue(Fires.burns(level, log), "not lit")).thenWaitUntil(() -> t.assertTrue(!Fires.burns(level, log) && !Fires.fuel(level, log), "it still burns"))
                .thenExecute(() -> {
                    t.assertTrue(level.getBlockState(log).is(Blocks.OAK_LOG), "no charred log is left");
                    level.setBlockAndUpdate(log.above(), Blocks.FIRE.defaultBlockState());
                }).thenWaitUntil(() -> t.assertTrue(level.getBlockState(log.above()).isAir(), "it burns on on a burnt log")).thenSucceed();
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
