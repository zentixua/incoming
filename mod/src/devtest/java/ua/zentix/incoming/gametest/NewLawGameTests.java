package ua.zentix.incoming.gametest;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Bursts;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.world.WorldLaws;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.CruiseMissileEntity;
import ua.zentix.incoming.entity.DroneEntity;
import ua.zentix.incoming.entity.LoiterEntity;
import ua.zentix.incoming.entity.RocketEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.target.Target;
import ua.zentix.incoming.strike.VirtualFlights;

/**
 * Each weapon flies into a house and its burst is the engine's: some of the house goes, and all comes to an end. How long after the burst its blocks have left, and how often the law had to work after it, stands in the log: with the answer
 * ready from the flight hardly at all.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class NewLawGameTests {
    private NewLawGameTests() {}

    @GameTest(template = "runway", timeoutTicks = 900, batch = "law_shahed", skyAccess = true, manualOnly = true)
    public static void shahedByTheNewLaw(GameTestHelper h) {
        DroneEntity d = ModEntities.DRONE.get().create(h.getLevel());
        d.launch(aim(h).add(0, 45, -180), new Target.Point(aim(h)), aim(h), null);
        flies(h, "Shahed-136", d);
    }

    @GameTest(template = "runway", timeoutTicks = 900, batch = "law_shahed238", skyAccess = true, manualOnly = true)
    public static void jetShahedByTheNewLaw(GameTestHelper h) {
        DroneEntity d = ModEntities.SHAHED_238.get().create(h.getLevel());
        d.launch(aim(h).add(0, 60, -185), new Target.Point(aim(h)), aim(h), null);
        flies(h, "Shahed-238", d);
    }

    @GameTest(template = "runway", timeoutTicks = 900, batch = "law_tomahawk", skyAccess = true, manualOnly = true)
    public static void tomahawkByTheNewLaw(GameTestHelper h) {
        missile(h, "Tomahawk", ModEntities.CRUISE_MISSILE.get().create(h.getLevel()));
    }

    @GameTest(template = "runway", timeoutTicks = 900, batch = "law_kh101", skyAccess = true, manualOnly = true)
    public static void kh101ByTheNewLaw(GameTestHelper h) {
        missile(h, "Kh-101", ModEntities.KH_101.get().create(h.getLevel()));
    }

    @GameTest(template = "runway", timeoutTicks = 1500, batch = "law_lancet", skyAccess = true, manualOnly = true)
    public static void lancetByTheNewLaw(GameTestHelper h) {
        LoiterEntity l = ModEntities.LOITER.get().create(h.getLevel());
        l.launch(aim(h).add(0, 45, -90), new Target.Point(aim(h)), aim(h), null);
        flies(h, "Lancet", l);
    }

    @GameTest(template = "runway", timeoutTicks = 1500, batch = "law_grad", skyAccess = true, manualOnly = true)
    public static void gradByTheNewLaw(GameTestHelper h) {
        RocketEntity r = ModEntities.ROCKET.get().create(h.getLevel());
        r.launchFrom(aim(h).add(0, 0, -900), new Target.Point(aim(h)), aim(h), null);
        VirtualFlights.launch(h.getLevel(), r);
        watch(h, "Grad");
    }

    /** A round that is shot down takes back what it said of its burst, and one that bursts where it is hit breaks nothing at its aim. */
    @GameTest(template = "runway", timeoutTicks = 900, batch = "law_called_off", skyAccess = true, manualOnly = true)
    public static void shotDownCallsItsBurstOff(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        boolean was = Bursts.on;
        Bursts.on = true;
        StrikeGameTests.afterTest(h, () -> Bursts.on = was);
        level.setBlock(BlockPos.containing(aim(h)).below(), Blocks.BRICKS.defaultBlockState(), Block.UPDATE_CLIENTS);
        DroneEntity d = ModEntities.DRONE.get().create(level);
        d.launch(aim(h).add(0, 45, -180), new Target.Point(aim(h)), aim(h), null);
        level.addFreshEntity(d);
        boolean[] said = {false};
        h.onEachTick(() -> {
            if (said[0] || !Blasts.ALL.bursts(level).expects(d.getUUID())) return;
            said[0] = true;
            d.intercepted(level, "test", null, null);
            h.assertTrue(d.isRemoved(), "shot down and still there");
            h.assertTrue(!Blasts.ALL.bursts(level).expects(d.getUUID()), "shot down, and its burst is still expected");
        });
        h.succeedWhen(() -> h.assertTrue(said[0], "it never said where it would burst"));
    }

    private static void missile(GameTestHelper h, String name, CruiseMissileEntity m) {
        m.launch(aim(h).add(0, 40, -180), new Target.Point(aim(h)), aim(h), null);
        m.setRoute(Route.direct());
        flies(h, name, m);
    }

    private static void flies(GameTestHelper h, String name, StrikeProjectile p) {
        h.getLevel().addFreshEntity(p);
        watch(h, name);
    }

    /** The roof of the house: two storeys of brick with floors of boards, 13 by 11. */
    private static Vec3 aim(GameTestHelper h) {
        return h.absoluteVec(new Vec3(16.5, 12, 200.5));
    }

    private static void watch(GameTestHelper h, String name) {
        ServerLevel level = h.getLevel();
        boolean was = Bursts.on;
        Bursts.on = true;
        Map<BlockPos, BlockState> house = new HashMap<>();
        for (int x = 10; x <= 22; x++) for (int z = 195; z <= 205; z++) for (int y = 4; y < 12; y++) {
            boolean floor = y % 4 == 3, side = x == 10 || x == 22 || z == 195 || z == 205 || x == 16 && z != 200;
            Block b = floor ? Blocks.OAK_PLANKS : !side ? Blocks.AIR : y % 4 == 1 && (x + z) % 3 == 0 ? Blocks.GLASS : Blocks.BRICKS;
            BlockPos p = h.absolutePos(new BlockPos(x, y, z));
            level.setBlock(p, b.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (b != Blocks.AIR) house.put(p, b.defaultBlockState());
        }
        Set<BlockPos> left = new HashSet<>();
        List<Long> after = new ArrayList<>();
        long[] off = {0}, worked = {0};
        h.onEachTick(() -> {
            if (off[0] == 0) {
                if (!Blasts.ALL.bursts(level).busy()) return;
                off[0] = h.getTick();
                worked[0] = WorldLaws.worked()[0];
            }
            house.forEach((p, s) -> {
                if (level.getBlockState(p) != s && left.add(p)) after.add(h.getTick() - off[0]);
            });
        });
        h.succeedWhen(() -> {
            h.assertTrue(off[0] > 0 && StrikeWorld.get(level).idle() && !Blasts.ALL.bursts(level).busy() && !Destruction.falls(level, h.absolutePos(new BlockPos(16, 8, 200)), 64), "not over: went off " + off[0] + ", left " + left.size());
            Bursts.on = was;
            String say = left.isEmpty() ? name + ": nothing gone" : String.format(Locale.ROOT, "%s: of %d blocks %d gone, ticks after the burst: the first %d, half %d, the last %d; the law worked %d times after it", name, house.size(), left.size(),
                    after.getFirst(), after.get(after.size() / 2), after.getLast(), WorldLaws.worked()[0] - worked[0]);
            Incoming.LOG.info("LAW {}", say);
            h.assertTrue(!left.isEmpty(), say);
        });
    }
}
