package ua.zentix.lab;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;
import ua.zentix.fire.Fires;

/**
 * Tonnes where their gas finds no way out at first, for the air that runs away ({@code [matter] RUNAWAY} in the log): {@code charge-<place>-<2|10|96>} and {@code tower-fire}. {@code rock}: a nook of one block under six of stone. {@code cave}:
 * 40 blocks wide and 12 high under four of stone with a hole of three, {@code hall}: the same in bedrock, whose walls stay. {@code tower}: on the ground six blocks from a block of flats of 20 storeys. {@code tower-fire}: no charge, 20 storeys of wood lit on every
 * second one; it burns for minutes and comes down.
 */
record ChargeScene(double tons, Place place) implements LabScene {
    enum Place {ROCK, CAVE, HALL, TOWER, FIRE}

    private static final int WIDE = 20, HIGH = 12, ROOF = 4, STOREYS = 20, TIMBER = 25;

    /** All of them beside the others. */
    static Map<String, LabScene> with(Map<String, LabScene> others) {
        Map<String, LabScene> all = new TreeMap<>(others);
        for (Place p : Place.values()) if (p != Place.FIRE) for (int t : new int[]{2, 10, 96}) all.put("charge-" + p.name().toLowerCase(java.util.Locale.ROOT) + "-" + t, new ChargeScene(t, p));
        all.put("tower-fire", new ChargeScene(0, Place.FIRE));
        return Map.copyOf(all);
    }

    @Override
    public void build(ServerLevel level, BlockPos at) {
        switch (place) {
            case ROCK -> {
                fill(level, at.offset(-24, -40, -24), at.offset(24, -1, 24), Blocks.STONE);
                fill(level, charge(at), charge(at), Blocks.AIR);
            }
            case CAVE, HALL -> {
                fill(level, at.offset(-WIDE - 3, -ROOF - HIGH - 3, -WIDE - 3), at.offset(WIDE + 3, -1, WIDE + 3), place == Place.HALL ? Blocks.BEDROCK : Blocks.STONE);
                fill(level, at.offset(-WIDE, -ROOF - HIGH, -WIDE), at.offset(WIDE - 1, -ROOF - 1, WIDE - 1), Blocks.AIR);
                fill(level, at.offset(-1, -ROOF, -1), at.offset(1, -1, 1), Blocks.AIR);
            }
            case TOWER -> House.flats(level, at.offset(6, 0, -8), 17, 17, STOREYS);
            case FIRE -> House.timber(level, at, TIMBER, STOREYS);
        }
    }

    private static void fill(ServerLevel level, BlockPos from, BlockPos to, Block of) {
        for (BlockPos p : BlockPos.betweenClosed(from, to)) level.setBlock(p, of.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    private BlockPos charge(BlockPos at) {
        return switch (place) {
            case ROCK -> at.below(7);
            case CAVE, HALL -> at.below(ROOF + HIGH);
            case TOWER, FIRE -> at;
        };
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        if (place == Place.FIRE) for (int s = 0; s < STOREYS; s += 2) for (int x = 3; x < TIMBER; x += 6) for (int z = 3; z < TIMBER; z += 6) Fires.light(level, at.offset(x, 4 * s + 3, z), FireScene.cause());
        else Detonation.of(Vec3.atBottomCenterOf(charge(at)).add(0, .5, 0), 1000 * tons, House.cause()).go(level);
    }

    @Override
    public Vec3 eye() {
        return place == Place.FIRE ? new Vec3(-70, 20, -50) : new Vec3(-60 * Math.max(Math.cbrt(tons / 10), 1), 20, -45 * Math.max(Math.cbrt(tons / 10), 1));
    }

    @Override
    public Vec3 target() {
        return new Vec3(4, place == Place.TOWER || place == Place.FIRE ? 30 : 10, 0);
    }

    @Override
    public double lasts() {
        return place == Place.FIRE ? 240 : 30;
    }
}
