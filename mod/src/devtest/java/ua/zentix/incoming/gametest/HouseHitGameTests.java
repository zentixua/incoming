package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;
import ua.zentix.incoming.warhead.Warheads;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A small house as players build it (8×8 hollow brick shell with a brick floor, plank roof, glass panes in every wall),
 * struck as a projectile's block contact does ({@link ContactPath#burst(ServerLevel, WeaponType, Vec3, Vec3)}, then the
 * detonation with its holed blocks), with the
 * game's own glass shatter on: a Shahed diving through the roof blows the room out; a cruise missile into a wall or through a
 * window ruins the house.
 */
@GameTestHolder(Incoming.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HouseHitGameTests {
    private HouseHitGameTests() {}

    /** House at x 28..35, z 28..35, floor y 12, walls to y 15, roof y 16. */
    private static Map<BlockPos, BlockState> house(GameTestHelper h, Block wall) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> out = new LinkedHashMap<>();
        for (BlockPos r : BlockPos.betweenClosed(28, 12, 28, 35, 16, 35)) {
            boolean shell = r.getX() == 28 || r.getX() == 35 || r.getZ() == 28 || r.getZ() == 35 || r.getY() == 12;
            BlockState s = r.getY() == 16 ? Blocks.OAK_PLANKS.defaultBlockState() : shell ? wall.defaultBlockState() : Blocks.AIR.defaultBlockState();
            boolean window = r.getY() == 14 && (((r.getZ() == 28 || r.getZ() == 35) && (r.getX() == 30 || r.getX() == 31 || r.getX() == 32 || r.getX() == 33))
                    || ((r.getX() == 28 || r.getX() == 35) && (r.getZ() == 30 || r.getZ() == 31 || r.getZ() == 32 || r.getZ() == 33)));
            if (window) s = Blocks.GLASS_PANE.defaultBlockState();
            BlockPos a = h.absolutePos(r).immutable();
            level.setBlock(a, s, Block.UPDATE_ALL);
            if (!s.isAir() && r.getY() > 12 && r.getY() < 16 && !window) out.put(a, s);
        }
        return out;
    }

    /** Shahed diving at 53° through the plank roof of the brick house: the gases blow out at least 4/5 of the walls. */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void shahedThroughTheRoofBlowsTheRoomOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> walls = house(h, Blocks.BRICKS);
        var mob = h.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(30.5, 13, 32.5));
        WeaponType w = WeaponType.DRONE;
        Vec3 dir = new Vec3(0, -19.5, 15).normalize();
        Vec3 contact = h.absoluteVec(new Vec3(32.5, 17, 31.5));
        ContactPath.Burst b = ContactPath.burst(level, w, contact, dir);
        Warheads.detonateHeading(level, w, b.at(), b.holed(), dir);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "strike unfinished");
            int gone = 0;
            for (var e : walls.entrySet()) if (!level.getBlockState(e.getKey()).is(e.getValue().getBlock())) gone++;
            String got = String.format(Locale.ROOT, "walls broken %d/%d, burst %s, holed %d, mob %s", gone, walls.size(),
                    h.relativeVec(b.at()), b.holed().size(), mob.isAlive() ? String.format(Locale.ROOT, "%.1f", mob.getHealth()) : "dead");
            Incoming.LOG.info("HOUSEHIT {}", got);
            h.assertTrue(gone * 5 >= walls.size() * 4, got);
        });
    }

    /**
     * A cruise missile flying level into the windowed brick house's north wall at window height, beside a window: the
     * charge goes off in the wall face, its breach and wave wreck the house: at least half the walls break and the mob
     * inside dies.
     */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void missileIntoTheWallRuinsTheHouse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> walls = house(h, Blocks.BRICKS);
        var mob = h.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(31.5, 13, 32.5));
        WeaponType w = WeaponType.MISSILE;
        Vec3 dir = new Vec3(0, -0.03, 1).normalize();
        Vec3 contact = h.absoluteVec(new Vec3(34.5, 14.5, 28 - 1e-5));
        ContactPath.Burst b = ContactPath.burst(level, w, contact, dir);
        Warheads.detonateHeading(level, w, b.at(), b.holed(), dir);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "strike unfinished");
            int gone = 0;
            for (var e : walls.entrySet()) if (!level.getBlockState(e.getKey()).is(e.getValue().getBlock())) gone++;
            String got = String.format(Locale.ROOT, "walls broken %d/%d, burst %s, holed %d, mob %s", gone, walls.size(),
                    h.relativeVec(b.at()), b.holed().size(), mob.isAlive() ? String.format(Locale.ROOT, "%.1f", mob.getHealth()) : "dead");
            Incoming.LOG.info("MISSILEHIT {}", got);
            h.assertTrue(gone * 2 >= walls.size() && !mob.isAlive(), got);
        });
    }

    /**
     * A cruise missile flying in shallow through a window pane of the brick house: its nose pierces the pane, it crosses
     * the room and goes off in the far wall's brick, inside the house; the room's gases ruin it: at least half the walls break and
     * the mob inside dies.
     */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void missileThroughAWindowRuinsTheHouse(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> walls = house(h, Blocks.BRICKS);
        var mob = h.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(29.5, 13, 32.5));
        WeaponType w = WeaponType.MISSILE;
        // enters the north window high and meets the south wall's brick under its window: 1 in 7 down
        Vec3 from = h.absoluteVec(new Vec3(31.5, 14.9 + 18.45 / 7, 10)), to = h.absoluteVec(new Vec3(31.5, 14.9 - 11.55 / 7, 40));
        Vec3 dir = to.subtract(from).normalize();
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.ANY, CollisionContext.empty()));
        h.assertTrue(hit.getType() == HitResult.Type.BLOCK && level.getBlockState(hit.getBlockPos()).is(Blocks.GLASS_PANE), "the missile meets the pane first");
        ContactPath.Burst b = ContactPath.burst(level, w, hit.getLocation(), dir);
        Warheads.detonateHeading(level, w, b.at(), b.holed(), dir);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "strike unfinished");
            int gone = 0;
            for (var e : walls.entrySet()) if (!level.getBlockState(e.getKey()).is(e.getValue().getBlock())) gone++;
            String got = String.format(Locale.ROOT, "walls broken %d/%d, burst %s, holed %d, mob %s", gone, walls.size(),
                    h.relativeVec(b.at()), b.holed().size(), mob.isAlive() ? String.format(Locale.ROOT, "%.1f", mob.getHealth()) : "dead");
            Incoming.LOG.info("MISSILEWINDOW {}", got);
            h.assertTrue(gone * 2 >= walls.size() && !mob.isAlive(), got);
        });
    }

    /**
     * A free-standing brick wall 24 long and 4 high under a stair eave, open behind: a Shahed on its face under the eave
     * breaks it around the burst by the wave (masonry median about 5 m), never along its whole length, because the air
     * under the eave is open along its side and holds no gas.
     */
    @GameTest(template = "range", timeoutTicks = 6000, batch = "house_hit", skyAccess = true, manualOnly = true)
    public static void shahedUnderAnEaveBreaksTheWallLocally(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> wall = new LinkedHashMap<>();
        for (BlockPos r : BlockPos.betweenClosed(20, 11, 18, 36, 20, 45)) {
            BlockState s = r.getY() == 11 ? Blocks.DIRT.defaultBlockState()
                    : r.getX() == 28 && r.getY() <= 15 && r.getZ() >= 20 && r.getZ() <= 43 ? Blocks.BRICKS.defaultBlockState()
                    : r.getY() == 16 && (r.getX() == 27 || r.getX() == 28) && r.getZ() >= 20 && r.getZ() <= 43 ? Blocks.BRICK_STAIRS.defaultBlockState()
                    : Blocks.AIR.defaultBlockState();
            BlockPos a = h.absolutePos(r).immutable();
            level.setBlock(a, s, Block.UPDATE_ALL);
            if (s.is(Blocks.BRICKS)) wall.put(a, s);
        }
        WeaponType w = WeaponType.DRONE;
        Vec3 dir = new Vec3(15, -19.5, 0).normalize();
        Vec3 contact = h.absoluteVec(new Vec3(28 - 1e-5, 13.5, 31.5));
        ContactPath.Burst b = ContactPath.burst(level, w, contact, dir);
        Warheads.detonateHeading(level, w, b.at(), b.holed(), dir);
        h.succeedWhen(() -> {
            h.assertTrue(StrikeWorld.get(level).idle(), "strike unfinished");
            int gone = 0, far = 0;
            for (var e : wall.entrySet()) {
                if (level.getBlockState(e.getKey()).is(e.getValue().getBlock())) continue;
                gone++;
                if (Vec3.atCenterOf(e.getKey()).distanceTo(b.at()) > 9) far++;
            }
            String got = String.format(Locale.ROOT, "wall broken %d/%d, beyond 9 m %d, burst %s", gone, wall.size(), far, h.relativeVec(b.at()));
            Incoming.LOG.info("EAVEHIT {}", got);
            h.assertTrue(gone > 0 && far == 0, got);
        });
    }
}
