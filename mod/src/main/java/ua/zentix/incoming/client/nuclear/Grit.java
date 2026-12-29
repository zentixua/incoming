package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A crumb of a ceiling or of what lay on a roof, one to three centimetres, now and then five, of the block's own texture: it falls freely, jumps up once from what it lands on and is
 * gone. The floor under it is known when it lets go, so it asks the world for nothing on its way.
 */
final class Grit extends TerrainParticle {
    /** Gravity, blocks a tick², as real as a strike's debris ({@code Fragments.G}). */
    private static final double G = 9.81 / 400;
    /** Share of its speed it jumps up with, and how long it still lies, ticks. */
    private static final double SPRINGS = .22;
    private static final int LIES = 6, LONGEST = 80;

    private final double floor;
    private boolean landed;
    private int lain;
    /** Ticks until it lets go: a pinch runs out in a third of a second, not in one lump. */
    private int holds;
    private final float size;

    Grit(ClientLevel level, double x, double y, double z, BlockState of, BlockPos at, double floor, boolean roof) {
        super(level, x, y, z, 0, 0, 0, of, at);
        // most are a centimetre or two, one in eight a real bit
        // off a roof only the larger are seen, from across a yard
        size = roof || random.nextInt(8) == 0 ? .015f + .012f * random.nextFloat() : .006f + .009f * random.nextFloat();
        holds = random.nextInt(8);
        quadSize = holds > 0 ? 0 : size;
        this.floor = floor + size;
        setPos(x, y, z);
        xo = x;
        yo = y;
        zo = z;
        xd = .006 * random.nextGaussian();
        zd = .006 * random.nextGaussian();
        yd = -.05 * random.nextDouble();
        hasPhysics = false;
        // the game draws the underside of a block at half its light: a crumb brighter than that is paler than its ceiling, and grey ones were taken for snow
        rCol = gCol = bCol = (roof ? .65f : .4f) + .16f * random.nextFloat();
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        if (age++ > LONGEST || lain > LIES) {
            remove();
            return;
        }
        if (holds > 0) {
            if (--holds == 0) quadSize = size;
            return;
        }
        yd -= G;
        double to = y + yd;
        if (to <= floor) {
            to = floor;
            if (landed) {
                xd = yd = zd = 0;
                lain++;
            } else {
                landed = true;
                yd = -SPRINGS * yd;
                xd += .3 * yd * random.nextGaussian();
                zd += .3 * yd * random.nextGaussian();
            }
        }
        setPos(x + xd, to, z + zd);
    }
}
