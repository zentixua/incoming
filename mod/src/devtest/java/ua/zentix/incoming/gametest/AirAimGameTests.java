package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.CruiseMissileEntity;
import ua.zentix.incoming.entity.DroneEntity;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.entity.LoiterEntity;
import ua.zentix.incoming.entity.RocketEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.guidance.Route;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.strike.VirtualFlights;
import ua.zentix.incoming.strike.WeaponSpec;
import ua.zentix.incoming.target.Target;

import java.util.List;

/**
 * A round whose point hangs in open air before a wall: its own miss moved the point off the wall it was ordered at. An impact fuze fires on
 * matter, so the round goes on to what stands behind the point; with nothing there it ends at the point.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AirAimGameTests {
    /** Front of the wall, and the point this far before it and this high above the turf. */
    private static final int WALL = 200, BEFORE = 9, UP = 14;

    private AirAimGameTests() {}

    @GameTest(template = "runway", timeoutTicks = 500, batch = "air_aim_drone", skyAccess = true, manualOnly = true)
    public static void droneFliesOnToTheWallBehindItsPoint(GameTestHelper h) {
        DroneEntity drone = ModEntities.DRONE.get().create(h.getLevel());
        Vec3 aim = aim(h);
        drone.launch(aim.add(0, 45, -180), new Target.Point(aim), aim, null);
        hitsTheWall(h, drone);
    }

    @GameTest(template = "runway", timeoutTicks = 500, batch = "air_aim_missile", skyAccess = true, manualOnly = true)
    public static void missileFliesOnToTheWallBehindItsPoint(GameTestHelper h) {
        CruiseMissileEntity missile = ModEntities.CRUISE_MISSILE.get().create(h.getLevel());
        Vec3 aim = aim(h);
        missile.launch(aim.add(0, 40, -180), new Target.Point(aim), aim, null);
        missile.setRoute(Route.direct());
        hitsTheWall(h, missile);
    }

    @GameTest(template = "runway", timeoutTicks = 900, batch = "air_aim_rocket", skyAccess = true, manualOnly = true)
    public static void rocketFliesOnToTheWallBehindItsPoint(GameTestHelper h) {
        RocketEntity rocket = ModEntities.ROCKET.get().create(h.getLevel());
        Vec3 aim = aim(h);
        rocket.launchFrom(aim.add(0, 0, -900), new Target.Point(aim), aim, null);
        VirtualFlights.launch(h.getLevel(), rocket);
        h.succeedWhen(() -> {
            List<BlastLog.Blast> blasts = blasts(h);
            h.assertTrue(!blasts.isEmpty(), "no detonation");
            for (BlastLog.Blast b : blasts) {
                Vec3 at = h.relativeVec(b.at());
                h.assertTrue(at.y < 6 || at.z > WALL - 2, "burst in the air at " + at);
            }
        });
    }

    @GameTest(template = "runway", timeoutTicks = 500, batch = "air_aim_sky", skyAccess = true, manualOnly = true)
    public static void aPointInTheOpenSkyIsStillWhereItEnds(GameTestHelper h) {
        DroneEntity drone = ModEntities.DRONE.get().create(h.getLevel());
        Vec3 aim = aim(h).add(0, 150, 0);
        drone.launch(aim.add(0, 45, -180), new Target.Point(aim), aim, null);
        h.getLevel().addFreshEntity(drone);
        h.succeedWhen(() -> {
            List<BlastLog.Blast> blasts = BlastLog.around(h, BlockPos.containing(h.relativeVec(aim)), 300);
            h.assertTrue(!blasts.isEmpty(), "no detonation");
            h.assertTrue(blasts.getFirst().at().distanceTo(aim) < 1, "burst at " + h.relativeVec(blasts.getFirst().at()));
        });
    }

    @GameTest(template = "runway", timeoutTicks = 500, batch = "air_aim_ordered", skyAccess = true, manualOnly = true)
    public static void anOrderedAirBurstStaysInTheAir(GameTestHelper h) {
        DroneEntity drone = ModEntities.DRONE.get().create(h.getLevel());
        Vec3 aim = aim(h).add(0, 10, 0);
        drone.launch(aim.add(0, 45, -180), new Target.Point(aim), aim, null);
        drone.ordered(h.getLevel(), aim, null);
        h.getLevel().addFreshEntity(drone);
        h.succeedWhen(() -> {
            List<BlastLog.Blast> blasts = blasts(h);
            h.assertTrue(!blasts.isEmpty(), "no detonation");
            h.assertTrue(blasts.getFirst().at().distanceTo(aim) < 1, "burst at " + h.relativeVec(blasts.getFirst().at()));
        });
    }

    /** What it flies on to stands farther off than a dive that missed is allowed to pass its point. */
    @GameTest(template = "runway", timeoutTicks = 1500, batch = "air_aim_loiter", skyAccess = true, manualOnly = true)
    public static void theLancetDivesOnPastItsPoint(GameTestHelper h) {
        LoiterEntity lancet = ModEntities.LOITER.get().create(h.getLevel());
        Vec3 aim = h.absoluteVec(new Vec3(16.5, 4 + 40, 100));
        lancet.launch(aim.add(0, WeaponSpec.LOITER.airframe().cruiseHeight(), -90), new Target.Point(aim), aim, null);
        lancet.ordered(h.getLevel(), h.absoluteVec(new Vec3(16.5, 4, 100)), false);
        h.getLevel().addFreshEntity(lancet);
        boolean[] dived = {false};
        h.onEachTick(() -> {
            if (lancet.isRemoved()) return;
            boolean dives = lancet.flightPhase() == FlightPhase.TERMINAL;
            h.assertTrue(dives || !dived[0], "it broke off the dive");
            dived[0] |= dives;
        });
        h.succeedWhen(() -> {
            List<BlastLog.Blast> blasts = BlastLog.around(h, new BlockPos(16, 4, 100), 80);
            h.assertTrue(!blasts.isEmpty(), "no detonation: " + lancet.flightPhase() + " at " + h.relativeVec(lancet.position()) + (lancet.isRemoved() ? ", gone" : ""));
            Vec3 at = h.relativeVec(blasts.getFirst().at());
            // it comes off its circle from any side: across the narrow strip it meets the barriers round a site
            boolean fence = BlockPos.betweenClosedStream(new AABB(blasts.getFirst().at(), blasts.getFirst().at()).inflate(1.5)).anyMatch(p -> h.getLevel().getBlockState(p).is(Blocks.BARRIER));
            h.assertTrue(at.y < 7 || fence, "burst in the air at " + at);
        });
    }

    private static Vec3 aim(GameTestHelper h) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 4, WALL), new BlockPos(31, 4 + 2 * UP, WALL + 2))) h.setBlock(p, Blocks.STONE);
        return h.absoluteVec(new Vec3(16.5, 4 + UP, WALL - BEFORE));
    }

    private static List<BlastLog.Blast> blasts(GameTestHelper h) {
        return BlastLog.around(h, new BlockPos(16, 4 + UP, WALL), 60);
    }

    private static void hitsTheWall(GameTestHelper h, StrikeProjectile round) {
        h.getLevel().addFreshEntity(round);
        h.succeedWhen(() -> {
            List<BlastLog.Blast> blasts = blasts(h);
            h.assertTrue(!blasts.isEmpty(), "no detonation");
            Vec3 at = h.relativeVec(blasts.getFirst().at());
            h.assertTrue(at.z > WALL - 2, "burst in the air at " + at + ", the wall stands at z " + WALL);
        });
    }
}
