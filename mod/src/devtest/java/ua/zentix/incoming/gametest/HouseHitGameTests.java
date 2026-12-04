package ua.zentix.incoming.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.Article;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.ContactPath;
import ua.zentix.incoming.warhead.Warheads;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

/**
 * A small house as players build it (8×8 hollow brick shell with a brick floor, plank roof, glass panes in every wall),
 * struck as a projectile's block contact does ({@link ContactPath}, then the detonation with its holed blocks), with the
 * game's own glass shatter on: a Shahed diving through the roof blows the room out.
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
    @GameTest(template = "range", timeoutTicks = 600, batch = "house_hit", skyAccess = true)
    public static void shahedThroughTheRoofBlowsTheRoomOut(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Map<BlockPos, BlockState> walls = house(h, Blocks.BRICKS);
        var mob = h.spawnWithNoFreeWill(EntityType.VILLAGER, new Vec3(30.5, 13, 32.5));
        WeaponType w = WeaponType.DRONE;
        Article a = w.spec().striker().article();
        Vec3 dir = new Vec3(0, -19.5, 15).normalize();
        Vec3 contact = h.absoluteVec(new Vec3(32.5, 17, 31.5));
        ContactPath.Burst b = ContactPath.burst(level, a, w.spec().fuze(), contact, dir, a.impact().speed());
        Warheads.detonate(level, w, b.at(), null, null, null, b.holed());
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
}
