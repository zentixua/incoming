package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;

/**
 * How much of a nuclear wave in the air comes to a place: all of it in the open, in a wood and in a house (its windows are gone at .34 psi), less and less down a cave, nothing in a sealed room or a
 * mine, where only the ground shakes. By Minecraft's skylight, as the dust comes in ({@code OpenAir}, {@link NukePall}): the game's own measure of the way to the open air. It passes glass and
 * leaves, loses one of fifteen with every block sideways from an opening and is there without a search. Rays towards the burst ({@code SoundFilters.openRays}, for the wind that pushes a
 * body) find a house closed; the server's way of the air ({@code BlastBody.airReaches}, for injuries) knows only all or nothing, a step for one who walks out. An estimate, no law of
 * blasts in tunnels: the foot of a shaft open to the sky is the open at any depth, and walls the wave breaks at that very moment still count.
 */
final class WaveInside {
    /** Skylight at which a place counts as the open: ten blocks in from a window or a mouth, so an ordinary house whole (est.). */
    static final double OPEN = 5;

    private WaveInside() {}

    /** Skylight of a cell, 0..15; below 0: the cell is solid and says nothing of the air. */
    interface Light {
        int at(int x, int y, int z);
    }

    /** The same at the ear, for the sounds of the wave in the air. */
    static double open(Vec3 ear) {
        ClientLevel level = Minecraft.getInstance().level;
        return level == null ? 1 : open(level, ear);
    }

    /** Share of the wave's pressure that comes to {@code p}, 0..1. */
    static double open(ClientLevel level, Vec3 p) {
        // no skylight in this dimension: as everywhere else, the open
        if (!level.dimensionType().hasSkyLight()) return 1;
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        return open((x, y, z) -> level.getBlockState(m.set(x, y, z)).isSolidRender(level, m) ? -1 : level.getBrightness(LightLayer.SKY, m), p.x, p.y, p.z);
    }

    /**
     * The light between the middles of the cells round the place, the solid ones left out: it changes with every step, never from block to block. A neighbour counts for no more than
     * can come from there, one a block: light over a roof of slabs or past a corner is not in the room.
     */
    static double open(Light light, double x, double y, double z) {
        int x0 = Mth.floor(x - 0.5), y0 = Mth.floor(y - 0.5), z0 = Mth.floor(z - 0.5);
        double fx = x - 0.5 - x0, fy = y - 0.5 - y0, fz = z - 0.5 - z0, sum = 0, all = 0;
        int cx = Mth.floor(x), cy = Mth.floor(y), cz = Mth.floor(z), own = light.at(cx, cy, cz);
        for (int i = 0; i < 8; i++) {
            int dx = i & 1, dy = i >> 1 & 1, dz = i >> 2;
            double w = (dx == 0 ? 1 - fx : fx) * (dy == 0 ? 1 - fy : fy) * (dz == 0 ? 1 - fz : fz);
            int l = w > 0 ? light.at(x0 + dx, y0 + dy, z0 + dz) : -1;
            if (l < 0) continue;
            if (own >= 0) l = Math.min(l, own + Math.abs(x0 + dx - cx) + Math.abs(y0 + dy - cy) + Math.abs(z0 + dz - cz));
            sum += w * l;
            all += w;
        }
        if (all <= 0) return 0;
        double s = Mth.clamp(sum / all / OPEN, 0, 1);
        return s * s * (3 - 2 * s);
    }
}
