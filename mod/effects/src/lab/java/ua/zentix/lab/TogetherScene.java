package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/** All parts at once, by their laws alone: a charge in the wooden house of {@link FireScene} breaks it, what lost its support falls, what caught fire burns on.
 * {@code LAB_PACE=6 tools/lab_film.sh together}: after six seconds the fire goes six times as fast. */
final class TogetherScene implements LabScene {
    private final FireScene house = new FireScene();

    @Override
    public void build(ServerLevel level, BlockPos at) {
        house.build(level, at);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Detonation.of(Vec3.atLowerCornerOf(at).add(2, 1, 2), 1, FireScene.cause()).fuel(4).go(level, a -> System.out.println("LAB charge " + a));
        FireScene.pace(level, 6);
    }

    @Override
    public double lasts() {
        return 20;
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-8, 5, -13);
    }

    @Override
    public Vec3 target() {
        return new Vec3(5, 4, 3);
    }
}
