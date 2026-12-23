package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.fire.Fires;

import java.util.Locale;

/**
 * Wool burns at the end of a stone room, seen by one who stands at the other: the smoke of the picture hangs from the ceiling, and what the harm goes by
 * ({@link Fires#smoke}) is printed every second. They must agree. The floor's end of the wall has a white course at the second block, to read heights by.
 */
final class RoomScene implements LabScene {
    static final int LONG = 10, WIDE = 7, HIGH = 3;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        for (int x = 0; x <= LONG + 1; x++) for (int y = 0; y <= HIGH; y++) for (int z = 0; z <= WIDE + 1; z++) {
            boolean shell = x == 0 || x == LONG + 1 || y == HIGH || z == 0 || z == WIDE + 1, door = z == 0 && x == 5 && y < 2;
            if (shell && !door) level.setBlockAndUpdate(at.offset(x, y, z), (y == 1 ? Blocks.WHITE_CONCRETE : Blocks.STONE_BRICKS).defaultBlockState());
        }
        for (int x = LONG - 1; x <= LONG; x++) for (int z = 3; z < 6; z++) level.setBlockAndUpdate(at.offset(x, 0, z), Blocks.WHITE_WOOL.defaultBlockState());
        level.setBlockAndUpdate(at.offset(4, HIGH - 1, WIDE), Blocks.GLOWSTONE.defaultBlockState());
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        for (int z = 3; z < 6; z++) Fires.light(level, at.offset(LONG, 0, z), FireScene.cause());
        NeoForge.EVENT_BUS.register(new Tell(level, at, level.getGameTime()));
    }

    /** Prints how low the smoke that harms hangs, once a second for a minute. */
    record Tell(ServerLevel level, BlockPos at, long from) {
        @SubscribeEvent
        public void tick(ServerTickEvent.Post e) {
            long t = level.getGameTime() - from;
            if (t < 0 || t > 1200) { NeoForge.EVENT_BUS.unregister(this); return; }
            if (t % 20 != 0) return;
            double edge = HIGH;
            for (double y = HIGH - .05; y > 0 && Fires.smoke(level, Vec3.atLowerCornerOf(at).add(2.5, y, 4.5)) > .15; y -= .05) edge = y;
            System.out.printf(Locale.ROOT, "ROOM %d s: smoke that harms from %.2f m up%n", t / 20, edge);
        }
    }

    @Override
    public double lasts() {
        return 40;
    }

    @Override
    public Vec3 eye() {
        return new Vec3(1.6, 1.62, 4.5);
    }

    @Override
    public Vec3 target() {
        return new Vec3(LONG, 1.5, 4.5);
    }
}
