package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.blast.api.Detonation;

/**
 * All parts at once, by their laws alone: a charge in a house breaks it, what lost its support falls, smoke goes round what falls, what caught fire burns on.
 * {@code LAB_PACE=6 tools/lab_film.sh together}: after six seconds the fire goes six times as fast.
 *
 * @param floors 0: the wooden house of {@link FireScene}; else a brick one, so high
 * @param charge from the house's corner
 */
record TogetherScene(int floors, Vec3 charge, double kg, double fuel, Vec3 eye, Vec3 target, double lasts) implements LabScene {
    static final TogetherScene WOOD = new TogetherScene(0, new Vec3(2, 1, 2), 1, 4, new Vec3(-8, 5, -13), new Vec3(5, 4, 3), 20);
    static final TogetherScene BRICK = new TogetherScene(4, new Vec3(4, 1, 3), 30, 15, new Vec3(-20, 9, -32), new Vec3(9, 8, 4), 14);

    @Override
    public void build(ServerLevel level, BlockPos at) {
        if (floors == 0) new FireScene().build(level, at);
        else House.flats(level, at, 17, 13, floors);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Detonation.of(Vec3.atLowerCornerOf(at).add(charge), kg, FireScene.cause()).fuel(fuel).go(level, a -> System.out.println("LAB charge " + a));
        FireScene.pace(level, 6);
    }
}
