package ua.zentix.lab;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Vents;
import ua.zentix.blast.api.Detonation;

/**
 * So many kilograms at the end of a cave in a hill, seen and heard from before its mouth: the blow, the roar of the gas that leaves, a short breath back, smoke that drifts out. The openings are told of
 * ({@link Vents}) by a hollow with one way out ({@link Reservoir}) until the law of air works in the game; {@code told} false: as it is shown without.
 */
record CaveScene(double kg, boolean told) implements LabScene {
    /** The hall behind, the passage before it, from the mouth inwards, and its size. */
    private static final int PASSAGE = 8, HALL = 30, WIDE = 19, HIGH = 10, GATE = 3;

    @Override
    public void build(ServerLevel level, BlockPos at) {
        int deep = PASSAGE + HALL;
        for (BlockPos p : BlockPos.betweenClosed(at.offset(0, 0, -WIDE - 12), at.offset(deep + 12, HIGH + 7, WIDE + 12))) {
            int x = p.getX() - at.getX(), y = p.getY() - at.getY(), z = p.getZ() - at.getZ();
            double slope = HIGH + 7 - .5 * Math.max(0, Math.abs(z) - 11) - .8 * Math.max(0, 5 - x) - .8 * Math.max(0, x - deep);
            if (y > slope) continue;
            boolean passage = x < PASSAGE && Math.abs(z) <= 1 && y < GATE, hall = x >= PASSAGE && x < deep && Math.abs(z) * 2 <= WIDE && y < HIGH;
            level.setBlock(p, (passage || hall ? Blocks.AIR : y > slope - 1 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    @Override
    public void start(ServerLevel level, BlockPos at) {
        Vec3 o = Vec3.atLowerCornerOf(at);
        Cause cause = House.cause();
        Detonation d = Detonation.of(o.add(PASSAGE + HALL / 2., 1, .5), kg, cause);
        if (!told) {
            d.go(level);
            return;
        }
        double volume = HALL * WIDE * HIGH + PASSAGE * 9;
        Reservoir air = new Reservoir(o.add(0, GATE / 2., .5), new Vec3(-1, 0, 0), volume, 9, GATE, kg, kg * .15);
        d.stays(.3).go(level, a -> {
            if (a != Detonation.Answer.WENT_OFF) return;
            Vents out = Vents.open(level, cause, o, 400);
            NeoForge.EVENT_BUS.register(new Blows(air, out, level.getGameTime() + 400));
        });
    }

    private record Blows(Reservoir air, Vents out, long until) {
        @net.neoforged.bus.api.SubscribeEvent
        public void tick(ServerTickEvent.Pre e) {
            if (e.getServer().overworld().getGameTime() > until) {
                out.end();
                NeoForge.EVENT_BUS.unregister(this);
            } else out.now(1, air.on(.05));
        }
    }

    @Override
    public Vec3 eye() {
        return new Vec3(-28, 3, -13);
    }

    @Override
    public Vec3 target() {
        return new Vec3(0, 3, 0);
    }

    @Override
    public double lasts() {
        return 12;
    }
}
