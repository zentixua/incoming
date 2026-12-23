package ua.zentix.blast.run;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.blast.law.Blast;
import ua.zentix.destruction.api.Destruction;

/**
 * The front of one blast on its way through the blocks: hands them to destruction tick by tick, nearest first, and tells it when it has
 * passed. Fire of an explosion that lights is put down when the blocks have gone.
 */
final class Front {
    /** Ticks from the last block handed over until fire is laid: the blocks leave the world a tick or two later. */
    private static final int LIT = 4;
    /** Fire is laid no further, blocks: the rest of a field spreads by itself. */
    private static final int FURTHEST = 24;

    private final ServerLevel level;
    private final Explosion x;
    private final boolean fire;
    private final Consumer<List<BlockPos>> filter;
    private final Destruction.Event event;
    private final long[] place;
    private final float[] seconds, vx, vy, vz;
    private final boolean[] crushed;
    private final int count;
    private int next, ticks, after;

    /**
     * Blocks that answer explosions themselves go here and now, the game's way.
     *
     * @param allowed places left after claims and other mods had their say
     * @param filter  takes out of a list places they protect
     */
    Front(ServerLevel level, Explosion x, Cause cause, BlockWindow window, Blast blast, List<BlockPos> allowed, Consumer<List<BlockPos>> filter) {
        this.level = level;
        this.x = x;
        this.filter = filter;
        fire = Author.lights(x);
        Set<BlockPos> left = new HashSet<>(allowed);
        int n = 0, max = Math.min(blast.size, left.size());
        place = new long[max];
        seconds = new float[max];
        vx = new float[max];
        vy = new float[max];
        vz = new float[max];
        crushed = new boolean[max];
        List<BlockPos> own = new ArrayList<>();
        for (int i = 0; i < blast.size; i++) {
            BlockPos p = BlockPos.of(blast.place[i]);
            if (!left.remove(p)) continue;
            if (Reaction.own(window.at(p.getX(), p.getY(), p.getZ()))) {
                own.add(p);
                continue;
            }
            place[n] = blast.place[i];
            seconds[n] = blast.seconds[i];
            vx[n] = blast.vx[i];
            vy[n] = blast.vy[i];
            vz[n] = blast.vz[i];
            crushed[n++] = blast.crushed[i];
        }
        count = n;
        // what another mod added to the list goes the game's way too
        own.addAll(left);
        if (!own.isEmpty()) BlockWriter.of(level, cause).exploded(window, own, x);
        event = n == 0 ? null : Destruction.open(level, BlockPos.containing(x.center()), cause);
    }

    /** Every block this front takes away. */
    void each(LongConsumer to) {
        for (int i = 0; i < count; i++) to.accept(place[i]);
    }

    /** One tick; false: over. */
    boolean tick() {
        if (next < count) {
            float now = ++ticks * .05f;
            // the event closes itself after a second: whatever is late goes with the last portion
            for (; next < count && (seconds[next] <= now || ticks >= 15); next++)
                event.remove(BlockPos.of(place[next]), new Vec3(vx[next], vy[next], vz[next]), crushed[next]);
            if (next == count) event.close();
            return next < count || fire;
        }
        if (!fire) return false;
        if (++after < LIT) return true;
        light();
        return false;
    }

    /** All that is left goes at once; no fire. */
    void finish() {
        if (next >= count) return;
        for (; next < count; next++) event.remove(BlockPos.of(place[next]), new Vec3(vx[next], vy[next], vz[next]), crushed[next]);
        event.close();
    }

    /** As the game does it: a third of the free places on firm ground within its reach, but those claims protect. */
    private void light() {
        int r = (int) Math.ceil(Math.min(x.radius(), FURTHEST));
        BlockPos c = BlockPos.containing(x.center());
        List<BlockPos> places = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -r, -r), c.offset(r, r, r)))
            if (p.distSqr(c) <= r * r && level.random.nextInt(3) == 0 && lit(p)) places.add(p.immutable());
        filter.accept(places);
        for (BlockPos p : places) if (lit(p)) level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p));
    }

    private boolean lit(BlockPos p) {
        return level.isLoaded(p) && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender(level, p.below());
    }
}
