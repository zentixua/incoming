package ua.zentix.blast.run;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import it.unimi.dsi.fastutil.longs.LongSets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.LongConsumer;
import java.util.function.LongPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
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

    private final ServerLevel level;
    /** Where the game would lay fire, if it does. */
    private final List<BlockPos> lights;
    private final Destruction.Event event;
    private final Cause cause;
    private final long[] place;
    private final float[] seconds, vx, vy, vz;
    private final boolean[] crushed;
    /** Places whose blocks are not pushed, only let go. */
    private final LongSet drops;
    private final BlockState[] was;
    private final int count;
    /** Ground over a hollow, torn off when the last block has gone: it sinks. */
    private final List<BlockPos> torn = new ArrayList<>();
    /** Ticks after which what is still to come goes at once. */
    private final int last;
    private int next, ticks, after;

    /**
     * Blocks that answer explosions themselves go here and now, the game's way.
     *
     * @param items   share of the blocks ground to bits that leave an item; below 0: as destruction has it
     * @param allowed places left after claims and other mods had their say
     * @param filter  takes out of a list places they protect
     * @param lights  places the game's own rays have reached, of an explosion that lights: a wall that stands keeps fire out; empty: it does not
     */
    Front(ServerLevel level, Explosion x, Cause cause, BlockWindow window, Blast blast, float items, List<BlockPos> allowed, Consumer<List<BlockPos>> filter, List<BlockPos> lights) {
        this.level = level;
        this.cause = cause;
        this.lights = lights;
        // the blast is used again by others
        drops = blast.drops.isEmpty() ? LongSets.EMPTY_SET : new LongOpenHashSet(blast.drops);
        last = blast.told ? 100 : 15;
        Set<BlockPos> left = new HashSet<>(allowed);
        int n = 0, max = Math.min(blast.size, left.size());
        place = new long[max];
        seconds = new float[max];
        vx = new float[max];
        vy = new float[max];
        vz = new float[max];
        crushed = new boolean[max];
        was = new BlockState[max];
        List<BlockPos> own = new ArrayList<>();
        for (int i = 0; i < blast.size; i++) {
            BlockPos p = BlockPos.of(blast.place[i]);
            if (!left.remove(p)) continue;
            if (Reaction.own(window.at(p.getX(), p.getY(), p.getZ()))) {
                own.add(p);
                continue;
            }
            was[n] = window.at(p.getX(), p.getY(), p.getZ());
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
        if (!own.isEmpty()) {
            BlockWriter writer = BlockWriter.of(level, cause);
            Charges.light(level, writer, own, x);
            writer.exploded(window, own, x);
        }
        for (int i = 0; i < blast.contact.torn; i++) torn.add(new BlockPos(blast.contact.loosened[3 * i], blast.contact.loosened[3 * i + 1], blast.contact.loosened[3 * i + 2]));
        // a hollow that claims have kept shut lets nothing sink
        if (n == 0) torn.clear();
        else if (!torn.isEmpty()) filter.accept(torn);
        List<BlockPos> bent = new ArrayList<>(blast.bent.size());
        for (long l : blast.bent.keySet()) bent.add(BlockPos.of(l));
        if (!bent.isEmpty()) filter.accept(bent);
        // a charge that claims let do nothing has not shaken the rock either
        if (n > 0) Destruction.grind(level, cause, blast.contact);
        event = n == 0 && bent.isEmpty() ? null : items < 0 ? Destruction.open(level, BlockPos.containing(x.center()), cause) : Destruction.open(level, BlockPos.containing(x.center()), cause, items);
        if (event != null) for (BlockPos p : bent) event.crack(p, blast.bent.get(p.asLong()));
        if (event != null && n == 0) event.close();
    }

    /** Every block this front takes away. */
    void each(LongConsumer to) {
        for (int i = 0; i < count; i++) to.accept(place[i]);
    }

    /** Whether blocks it takes are still in the world. One of the same kind may have come to lie in the place of one that went: the end of the fall decides. */
    boolean stands(LongPredicate shown) {
        if (count == 0) return false;
        if (next < count) return true;
        if (!event.falling()) return false;
        for (int i = 0; i < count; i++) if (shown.test(place[i]) && level.getBlockState(BlockPos.of(place[i])) == was[i]) return true;
        return false;
    }

    /** One tick; false: over. */
    boolean tick() {
        if (next < count) {
            float now = ++ticks * .05f;
            // the event closes itself after a second: whatever is late goes with the last portion (of another law's answer later too: its event lets nothing else fall)
            for (; next < count && (seconds[next] <= now || ticks >= last); next++) goes(next);
            release();
            if (next == count) close();
            return next < count || !lights.isEmpty();
        }
        if (lights.isEmpty()) return false;
        if (++after < LIT) return true;
        light();
        return false;
    }

    /** All that is left goes at once; no fire. */
    void finish() {
        if (next >= count) return;
        for (; next < count; next++) goes(next);
        release();
        close();
    }

    private final List<BlockPos> let = new ArrayList<>();

    private void goes(int i) {
        BlockPos p = BlockPos.of(place[i]);
        if (drops.contains(place[i])) let.add(p);
        else event.remove(p, new Vec3(vx[i], vy[i], vz[i]), crushed[i]);
    }

    /** Those of one tick together: what hangs together comes down as one. */
    private void release() {
        if (!let.isEmpty()) event.release(let);
        let.clear();
    }

    private void close() {
        torn.forEach(event::loosen);
        event.close();
    }

    /** As the game does it: a third of the free places on firm ground, those its rays have reached and those that were blocks. */
    private void light() {
        Set<BlockPos> places = new HashSet<>(lights);
        for (int i = 0; i < count; i++) places.add(BlockPos.of(place[i]));
        for (BlockPos p : places) if (level.random.nextInt(3) == 0 && free(p)) BlockWriter.changing(level,
                () -> BlockWriter.logged(level, p, () -> cause, () -> level.setBlockAndUpdate(p, BaseFireBlock.getState(level, p))));
    }

    private boolean free(BlockPos p) {
        return level.isLoaded(p) && level.getBlockState(p).isAir() && level.getBlockState(p.below()).isSolidRender(level, p.below()) && !besideHanging(p);
    }

    /** Whether sand or powder that hangs in the air is under the place or beside it: the fire goes out by the game's own hand, and at that change all of it would come down. */
    private boolean besideHanging(BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos q = p.relative(d);
            if (level.isLoaded(q) && level.getBlockState(q).getBlock() instanceof FallingBlock && FallingBlock.isFree(level.getBlockState(q.below()))) return true;
        }
        return false;
    }
}
