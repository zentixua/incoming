package ua.zentix.incoming.gametest;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.commands.CommandSource;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.WorldRules;
import ua.zentix.fire.Fires;
import ua.zentix.incoming.Incoming;

/** The libraries' {@code /clearfire} beside Incoming, and with {@code -PworldMods} beside all three mods that ask for it: it is there once and answers with what went. */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClearFireGameTests {
    private ClearFireGameTests() {}

    @GameTest(template = "pad", batch = "clear_fire", timeoutTicks = 400, manualOnly = true)
    public static void theCommandTellsWhatItPutOut(GameTestHelper h) {
        Burning.allow(h);
        ServerLevel level = h.getLevel();
        BlockPos wood = h.absolutePos(new BlockPos(3, 14, 3)), fuel = wood.offset(6, 0, 0), stone = wood.offset(0, 0, 6);
        Cause cause = Cause.of(Incoming.id("test"), null, null, WorldRules.ALL);
        for (BlockPos p : BlockPos.betweenClosed(fuel.offset(-3, 0, -3), fuel.offset(3, 0, 3))) level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(wood, Blocks.OAK_LOG.defaultBlockState());
        level.setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        List<TranslatableContents> told = new ArrayList<>();
        CommandSource ear = new CommandSource() {
            @Override public void sendSystemMessage(Component c) { if (c.getContents() instanceof TranslatableContents t) told.add(t); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        h.startSequence().thenIdle(2).thenExecute(() -> {
            Fires.light(level, wood, cause);
            Fires.heat(level, new Heat.Fall(Heat.Fuel.LIQUID, 20, Vec3.atCenterOf(fuel.above(2)), 1.3), cause);
            level.setBlockAndUpdate(stone.above(), Blocks.FIRE.defaultBlockState());
            var source = level.getServer().createCommandSourceStack().withSource(ear);
            try {
                h.assertTrue(level.getServer().getCommands().getDispatcher().execute("clearfire", source) == 1, "it did not work");
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                h.fail("no such command: " + e.getMessage());
            }
            h.assertTrue(told.size() == 1 && (int) told.getFirst().getArgs()[0] >= 6, "at once it says " + told);
        }).thenIdle(20).thenExecute(() -> {
            h.assertTrue(told.size() == 2, "it says " + told);
            Object[] n = told.getLast().getArgs();
            h.assertTrue((int) n[0] >= 1 && (int) n[1] >= 5 && (int) n[2] >= 1, "it counts " + List.of(n));
            h.assertTrue(!Fires.burns(level, wood) && !Fires.burns(level, fuel.above()) && level.getBlockState(stone.above()).isAir(), "something burns");
        }).thenSucceed();
    }
}
