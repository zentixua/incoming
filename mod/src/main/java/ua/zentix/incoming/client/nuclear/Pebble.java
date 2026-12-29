package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.function.DoubleSupplier;

/**
 * A pebble of the ground it lies on, a pixel or two of its texture large, that hops a few centimetres while the ground trembles hard enough
 * ({@link ua.zentix.incoming.nuclear.model.GroundTremor#hop}), lies still as it dies away and is gone unnoticed. Vanilla's particle of a broken block, with this
 * movement instead of its own.
 */
final class Pebble extends TerrainParticle {
    /** Highest hop, blocks (presentation: a grain on ground that reaches its own weight barely leaves it; seen from a man's height it must). */
    private static final double HIGH = .11;
    /** Gravity, blocks a tick². */
    private static final double G = 9.81 / 400;
    /** It lies so long after the last hop, ticks, and shrinks away for so long. */
    private static final int LIES = 30, GOES = 10, LONGEST = 1200;

    private final DoubleSupplier hop;
    private final double floor, hz;
    private final float size;
    private int still;

    Pebble(ClientLevel level, double x, double floor, double z, BlockState of, BlockPos at, DoubleSupplier hop, double hz) {
        super(level, x, floor, z, 0, 0, 0, of, at);
        this.hop = hop;
        this.hz = hz;
        size = quadSize = .018f + .028f * random.nextFloat() * random.nextFloat();
        this.floor = floor + size;
        setPos(x, this.floor, z);
        xo = x;
        yo = this.floor;
        zo = z;
        xd = yd = zd = 0;
        hasPhysics = false;
        // the game's crumbs are darker than their block; a pebble lies in the light as the ground does
        rCol = gCol = bCol = .72f + .28f * random.nextFloat();
    }

    /** How many of its places have a pebble lying on them, 0..1: loose ground most, grass few, none in water, snow, wood. */
    static double lying(BlockState s) {
        if (s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) return .15;
        if (s.is(Blocks.DIRT_PATH)) return .8;
        return switch (GroundMaterial.of(s)) {
            case GRAVEL, SAND, DIRT -> 1;
            case STONE, DEEPSLATE, BRICK, TERRACOTTA -> .35;
            case null, default -> 0;
        };
    }

    /** What a pebble there is made of: under grass and on a path, earth. */
    static BlockState of(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM) || s.is(Blocks.DIRT_PATH) ? Blocks.COARSE_DIRT.defaultBlockState() : s;
    }

    @Override
    public void tick() {
        xo = x;
        yo = y;
        zo = z;
        // whoever drives the ground may be gone in the middle of it
        if (age++ > LONGEST) remove();
        boolean lies = y <= floor;
        double now = hop.getAsDouble();
        if (lies) {
            xd = zd = yd = 0;
            // once a swing of the ground, not all together
            if (now > 0 && random.nextDouble() < Math.min(1, hz / 20 * 1.5)) {
                yd = Math.sqrt(2 * G * HIGH * now * (.2 + .8 * random.nextDouble()));
                xd = .012 * random.nextGaussian() * now;
                zd = .012 * random.nextGaussian() * now;
                still = 0;
            } else if (++still > LIES) {
                quadSize = size * Math.max(0, 1 - (still - LIES) / (float) GOES);
                if (still > LIES + GOES) remove();
                return;
            }
        }
        if (yd == 0 && lies) return;
        setPos(x + xd, Math.max(floor, y + yd), z + zd);
        yd -= G;
    }
}
