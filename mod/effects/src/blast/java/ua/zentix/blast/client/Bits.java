package ua.zentix.blast.client;

import ua.zentix.destruction.law.Crater;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockFacts;
import ua.zentix.base.api.Material;
import ua.zentix.base.api.Shock;
import ua.zentix.blast.run.Shown;

/** Solid bits, too few and too big for the volume: lumps of the crater's soil, and what the wave tears off the ground round the eye. The game's own particles, no bigger than its own. */
final class Bits {
    /** Lumps a kilogram to the two thirds throws, and at most; seen from this far, m (presentation). */
    private static final double LUMPS = 8, SEEN = 80;
    private static final int MOST = 160;
    /** The wave is seen at the feet this far round the eye, m, by so many bits on a square metre at full strength. */
    private static final int ROUND = 7;
    private static final double THICK = .8;
    /** Wind behind the front, m/s, that begins to tear grass and to lift loose grains (est.). */
    private static final double GRASS = 15, LOOSE = 6;

    private Bits() {}

    /** Lumps leave the crater by the law its dust does. */
    static void crater(Shown.Seen s, Vec3 at, long seed) {
        Minecraft mc = Minecraft.getInstance();
        if (!(s.digs() > 0) || at.distanceTo(mc.gameRenderer.getMainCamera().getPosition()) > SEEN) return;
        RandomSource r = RandomSource.create(seed);
        double hole = Crater.of(s.kg(), 0, 1).radius();
        int n = (int) Math.min(MOST, LUMPS * Math.pow(s.kg() * s.digs(), 2 / 3.));
        // a turf is thin: what flies is the soil under it
        BlockState of = s.ground().is(Blocks.GRASS_BLOCK) ? Blocks.DIRT.defaultBlockState() : s.ground();
        for (int i = 0; i < n; i++) {
            double v = Math.min(45, LandBlast.speed(hole, Math.pow(r.nextDouble(), 1.5))), el = Math.toRadians(35 + 35 * r.nextDouble()), az = 2 * Math.PI * r.nextDouble();
            fly(of, at.x, at.y - s.high() + .2, at.z, v * Math.cos(el) * Math.cos(az), v * Math.sin(el), v * Math.cos(el) * Math.sin(az), 60 + r.nextInt(40));
        }
    }

    /** The front has come to the eye: loose grains and torn grass start away from the blast, all at once. */
    static void front(Vec3 from, double peak, long seed) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        double wind = Shock.wind(peak);
        if (level == null || wind < LOOSE) return;
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        RandomSource r = RandomSource.create(seed);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < THICK * 4 * ROUND * ROUND; i++) {
            double x = eye.x + (2 * r.nextDouble() - 1) * ROUND, z = eye.z + (2 * r.nextDouble() - 1) * ROUND;
            // only under the open sky, where the wave passed
            int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, (int) Math.floor(x), (int) Math.floor(z));
            if (Math.abs(y - eye.y) > ROUND) continue;
            BlockState top = level.getBlockState(p.set(x, y - 1, z));
            boolean leaf = top.is(Blocks.GRASS_BLOCK) || BlockFacts.of(top).material() == Material.LEAVES;
            if (!leaf && BlockFacts.of(top).material() != Material.SOIL) continue;
            double holds = leaf ? GRASS : LOOSE, share = 1 - holds / wind;
            if (r.nextDouble() > share) continue;
            double dx = x - from.x, dz = z - from.z, l = Math.max(.1, Math.hypot(dx, dz)), v = Math.min(9, .12 * wind) * (.4 + .6 * r.nextDouble());
            // the look of the blades, not of the soil under them
            fly(top.is(Blocks.GRASS_BLOCK) ? Blocks.SHORT_GRASS.defaultBlockState() : top, x, y + .05, z, dx / l * v, v * (.35 + .35 * r.nextDouble()), dz / l * v, 25 + r.nextInt(25));
        }
    }

    private static void fly(BlockState of, double x, double y, double z, double vx, double vy, double vz, int ticks) {
        Particle one = Minecraft.getInstance().particleEngine.createParticle(new BlockParticleOption(ParticleTypes.BLOCK, of), x, y, z, 0, 0, 0);
        // none: the player wants fewer
        if (one == null) return;
        one.setParticleSpeed(vx / 20, vy / 20, vz / 20);
        one.setLifetime(ticks);
    }
}
