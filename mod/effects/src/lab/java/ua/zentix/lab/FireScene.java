package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.Base;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Consequences;
import ua.zentix.base.api.Heat;
import ua.zentix.base.api.WorldRules;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/** A wooden house alight at one end: it burns, and what the fire leaves without support falls. Minutes long: {@code LAB_HURRY=80 tools/parts_shots.sh fire 2,4} shows its 82nd second;
 * {@code LAB_PACE=10 tools/lab_film.sh fire} films the whole of it, the fire ten times as fast. */
final class FireScene implements LabScene {
    private static final ResourceLocation ORIGIN = Base.id("lab_house_fire");
    static final int LONG = 11, WIDE = 7, HIGH = 4;

    static {
        // all it takes to join the two parts: a mod that has both writes the same
        Consequences.register(ORIGIN, new Consequences() {
            @Override
            public void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
                Destruction.weakened(level, at, left, cause);
            }

            @Override
            public void moved(ServerLevel level, BlockPos from, @Nullable BlockPos to, int piece, Cause cause) {
                Fires.moved(level, from, to, piece, cause);
            }

            @Override
            public void heat(ServerLevel level, Heat heat, Cause cause) {
                Fires.heat(level, heat, cause);
            }
        });
    }

    static Cause cause() {
        return Cause.of(ORIGIN, null, null, WorldRules.ALL);
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        var log = Blocks.OAK_LOG.defaultBlockState();
        for (int x = 0; x < LONG; x++) {
            for (int z = 0; z < WIDE; z++) {
                boolean endX = x == 0 || x == LONG - 1, endZ = z == 0 || z == WIDE - 1, post = endZ && (endX || x == LONG / 2);
                level.setBlockAndUpdate(at.offset(x, -1, z), Blocks.SPRUCE_PLANKS.defaultBlockState());
                for (int y = 0; y < HIGH && (endX || endZ); y++) {
                    boolean window = y > 0 && y < 3 && (endZ && x % 5 >= 2 && x % 5 <= 3 || endX && z == WIDE / 2), door = z == 0 && x == 7 && y < 2;
                    if (!window && !door) level.setBlockAndUpdate(at.offset(x, y, z), post ? log : Blocks.OAK_PLANKS.defaultBlockState());
                }
                // a beam round the top, then a roof in steps
                level.setBlockAndUpdate(at.offset(x, HIGH, z), endZ ? log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X) : Blocks.SPRUCE_PLANKS.defaultBlockState());
                int up = HIGH + 1 + Math.min(z, WIDE - 1 - z);
                if (z != WIDE / 2) level.setBlockAndUpdate(at.offset(x, up, z), Blocks.DARK_OAK_PLANKS.defaultBlockState());
                else level.setBlockAndUpdate(at.offset(x, up, z), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X));
            }
        }
        for (int x = 1; x < 3; x++) level.setBlockAndUpdate(at.offset(x, 0, WIDE - 2), Blocks.RED_WOOL.defaultBlockState());
        level.setBlockAndUpdate(at.offset(LONG - 2, 0, WIDE - 2), Blocks.BOOKSHELF.defaultBlockState());
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Cause cause = cause();
        for (int x = 1; x < 3; x++) Fires.light(level, at.offset(x, 0, WIDE - 2), cause);
        Field.of(level).hurry(Integer.getInteger("zentix.lab.hurry", 0));
        pace(level, 0);
    }

    /** {@code LAB_PACE}: the fire so many times as fast, after some seconds. */
    static void pace(ServerLevel level, int after) {
        int pace = Integer.getInteger("zentix.lab.pace", 1);
        long from = level.getGameTime() + after * 20L;
        if (pace > 1) NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> {
            // spread over the ticks: all at once the fire would jump twice a second in the film
            long tick = level.getGameTime() - from;
            if (tick >= 0) for (long n = (tick + 1) * (pace - 1) / 10 - tick * (pace - 1) / 10; n > 0; n--) Field.of(level).hurry(.5);
        });
    }

    @Override
    public double lasts() {
        return 20;
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-7, 5, -12);
    }

    @Override
    public Vec3 target() {
        return new Vec3(5, 3, 3);
    }
}
