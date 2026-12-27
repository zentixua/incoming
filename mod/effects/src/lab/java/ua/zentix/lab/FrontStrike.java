package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/** One charge that touches the front of a block of flats, seen with the wind behind the eye: the section at the hit comes down, the rest stands. */
record FrontStrike(double kg, double along, double up) implements LabScene {
    @Override
    public void build(ServerLevel level, BlockPos at) {
        House.flats(level, at, 33, 13, 9);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Detonation.of(Vec3.atLowerCornerOf(at).add(along, up, 13), kg, House.cause()).on(Direction.NORTH, 0).go(level, a -> System.out.println("LAB front " + a));
    }

    @Override
    public Vec3 eye() {
        return new Vec3(54, 18, 58);
    }

    @Override
    public Vec3 target() {
        return new Vec3(18, 15, 6);
    }

    @Override
    public double lasts() {
        return 13;
    }
}
