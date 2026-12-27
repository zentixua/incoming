package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.fire.Fires;
import ua.zentix.fire.inside.Field;

/** A wooden wall that has burnt all over falls: its pieces and its heap are as black as it stood. */
final class CharredScene implements LabScene {
    private final CrackScene wall = new CrackScene(false);
    /** Ticks. */
    private static final int BURNT = 10, FALLS = 50;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        wall.build(level, at);
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        for (int x = -4; x < 6; x++) for (int y = 0; y < 8; y++) Fires.light(level, at.offset(x, y, 0), FireScene.cause());
        long from = level.getGameTime();
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre x) -> {
            long tick = level.getGameTime() - from;
            if (tick == BURNT) Field.of(level).hurry(15);
            if (tick != FALLS) return;
            Destruction.Event e = Destruction.open(level, at, FireScene.cause());
            for (int i = -4; i < 6; i++) if (i != 0 && i != 1) e.remove(at.offset(i, 2, 0), new Vec3(0, 1, -3), false);
            e.close();
        });
    }

    @Override
    public Vec3 eye() {
        return new Vec3(1, 4, -13);
    }

    @Override
    public Vec3 target() {
        return new Vec3(1, 3, 0);
    }

    @Override
    public double lasts() {
        return 7;
    }
}
