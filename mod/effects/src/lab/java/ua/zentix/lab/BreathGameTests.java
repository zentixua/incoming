package ua.zentix.lab;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.base.Base;
import ua.zentix.blast.api.Detonation;
import ua.zentix.blast.run.Bursts;

/** What players are told of the gas of real bursts by the openings it leaves through. */
@GameTestHolder(Base.ID)
@PrefixGameTestTemplate(false)
public final class BreathGameTests {
    private BreathGameTests() {}

    /** A hall in stone; {@code mouth}: a tunnel leads out of it. */
    private static BlockPos hall(ServerLevel level, int place, boolean mouth) {
        BlockPos o = new BlockPos(1000 + place * 400, 150, 15000);
        for (int x = o.getX() - 64 >> 4; x <= o.getX() + 64 >> 4; x++) for (int z = o.getZ() - 64 >> 4; z <= o.getZ() + 64 >> 4; z++) level.setChunkForced(x, z, true);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-24, -3, -14), o.offset(14, 14, 14))) {
            int x = p.getX() - o.getX(), y = p.getY() - o.getY(), z = p.getZ() - o.getZ();
            boolean air = Math.abs(x) <= 7 && Math.abs(z) <= 7 && y >= 0 && y <= 6 || mouth && x < 0 && y >= 0 && y <= 2 && Math.abs(z) <= 1;
            level.setBlock(p, (air ? Blocks.AIR : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        return o;
    }

    private static void burst(GameTestHelper t, int place, boolean mouth, java.util.function.Consumer<List<String>> then) {
        ServerLevel level = t.getLevel();
        boolean was = Bursts.on;
        Bursts.on = true;
        Own.after(t, () -> Bursts.on = was);
        BlockPos o = hall(level, place, mouth);
        List<String> heard = new ArrayList<>();
        boolean[] over = new boolean[1];
        t.startSequence().thenWaitUntil(() -> t.assertTrue(level.isPositionEntityTicking(o), "the place is loading")).thenIdle(5).thenExecute(() -> {
            Own.listener(t, "breath" + place, heard).teleportTo(o.getX() - 40, o.getY(), o.getZ());
            Detonation.of(Vec3.atBottomCenterOf(o), 60, House.cause()).go(level, a -> over[0] = true);
        }).thenWaitUntil(() -> {
            t.assertTrue(over[0], "it has not gone off");
            // ticks here do not wait for the clock, the gas is worked beside them
            t.assertTrue(!mouth || heard.stream().anyMatch(s -> s.contains("gas:")), "nobody is told of the gas: " + heard.size());
        }).thenIdle(600).thenExecute(() -> then.accept(heard)).thenSucceed();
    }

    /** The mouth blows and breathes back, in some tens of messages, and then it is over. */
    @GameTest(template = "pad", batch = "breath_cave", timeoutTicks = 4000)
    public static void aCaveBlowsByItsMouth(GameTestHelper t) {
        burst(t, 0, true, heard -> {
            List<String> gas = heard.stream().filter(s -> s.contains("gas:")).toList();
            String id = gas.getFirst().replaceFirst("(?s).*?gas:(\\d+)=.*", "$1");
            System.out.println("LAB breath of a cave: " + gas.size() + " messages");
            t.assertTrue(gas.size() > 5 && gas.size() < 120, gas.size() + " messages");
            t.assertTrue(heard.contains("+" + id) && heard.contains("-" + id), "its event has no beginning or no end: " + id);
        });
    }

    @GameTest(template = "pad", batch = "breath_shut", timeoutTicks = 4000)
    public static void aShutHallGivesNothing(GameTestHelper t) {
        burst(t, 1, false, heard -> t.assertTrue(heard.stream().noneMatch(s -> s.contains("gas")), "gas through rock: " + heard));
    }
}
