package ua.zentix.destruction.api;

import ua.zentix.destruction.law.Stuff;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.BlockWriter;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Load;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.game.Cracks;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.game.Wreck;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Removals;

/**
 * Breaks blocks so that what they held falls. First ask the laws, on any thread, over {@link #cells}: {@link Break#ask} for a wave or gas on one
 * block, {@link Opening#contact} for a charge that touches. Then, on the server thread, {@link #open} an event, take out what broke and close it.
 */
public final class Destruction {
    private Destruction() {}

    static volatile @Nullable Support support;

    /** From now on he says what comes down in the worlds he is in. As the mods are made. */
    public static void supports(Support by) {
        support = by;
    }

    /** The window as the laws read it: any thread. */
    public static Cells cells(BlockWindow window) {
        return (x, y, z) -> Materials.of(window, x, y, z);
    }

    /**
     * The same cells with the cracks of earlier events in {@code box}: walls that held once hold less. Server thread; the answer is read on any.
     */
    public static Cells cracked(ServerLevel level, BoundingBox box, Cells cells) {
        return Cracks.with(level, box, cells);
    }

    /** What earlier events have cracked in the box, and how far it has bent, 0 to 1. Server thread. */
    public static Map<BlockPos, Float> cracks(ServerLevel level, BoundingBox box) {
        Map<BlockPos, Float> all = new HashMap<>();
        Cracks.in(level, box).long2FloatEntrySet().forEach(e -> all.put(BlockPos.of(e.getLongKey()), e.getFloatValue()));
        return all;
    }

    /**
     * A block that somebody has taken out of the world himself has gone to bits there: it leaves what one of ours does.
     *
     * @param share of such blocks that leave an item, 0 to 1; below 0: as ever
     */
    public static void drop(ServerLevel level, Cause cause, BlockState is, BlockPos at, double share) {
        DestructionMod.falls().drop(level, cause, is, Vec3.atCenterOf(at), share < 0 ? Wreck.DROPS : share);
    }

    /** An open event. Until it is closed nothing loses its support; one left open is closed after a second. */
    public interface Event {
        /**
         * Knocks a block out: it goes in the next tick, together with the piece it becomes. Nearest first, in portions if there are many.
         *
         * @param speed   m/s
         * @param crushed only bits are left of it
         */
        void remove(BlockPos at, Vec3 speed, boolean crushed);

        /** These have lost their hold: they come down whole, those that hang together as one piece, and nothing pushes them. For a law that says itself what falls and when. */
        void release(Collection<BlockPos> at);

        /** A block that held, bent this far ({@link Break#strain}): it wears cracks, and gives way the sooner next time. Kept when the event closes; below a fifth nothing is. */
        void crack(BlockPos at, double strain);

        /** Ground that stays but is torn off the ground beside it, over the hollow of a buried charge ({@link Removals#loosened}). */
        void loosen(BlockPos at);

        /** All that a law found, at once. */
        default void take(Removals r) {
            for (int i = 0; i < r.size; i++) remove(new BlockPos(r.x[i], r.y[i], r.z[i]), new Vec3(r.vx[i], r.vy[i], r.vz[i]), r.crushed[i]);
            for (int i = 0; i < r.torn; i++) loosen(new BlockPos(r.loosened[3 * i], r.loosened[3 * i + 1], r.loosened[3 * i + 2]));
        }

        /** Whatever did it has passed: now what lost its support falls. */
        void close();

        /**
         * Whether anything still falls, or just fell, because of it; true while it is open. Falls in one house are one fall: it lasts until the
         * last of them has come to rest. The world has every block where it lies once this is false.
         */
        boolean falling();
    }

    /**
     * Rock and masonry round a buried charge go to rubble where they stand ({@link Removals#ground}). Before the event is opened, so that its fall sees them
     * so; what hangs free of it then falls as the game's gravel does.
     *
     * @return how many
     */
    public static int grind(ServerLevel level, Cause cause, Removals r) {
        if (!cause.may().breaks() || r.grinds == 0) return 0;
        BlockWriter.Portion rubble = new BlockWriter.Portion();
        for (int i = 0; i < r.grinds; i++) {
            BlockPos p = new BlockPos(r.ground[3 * i], r.ground[3 * i + 1], r.ground[3 * i + 2]);
            // a chunk still being read would be waited for
            if (level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4) == null) continue;
            BlockState s = level.getBlockState(p), to = Materials.ground(s);
            if (to != null) rubble.add(p, s, to);
        }
        int n = BlockWriter.of(level, cause).set(rubble).size();
        // somebody may have a copy of the place from this very tick
        if (n > 0) BlockWindow.stale(level);
        return n;
    }

    /** Begins an event, or joins a fall of the same cause's player that still runs there. Protected land neither breaks nor falls. */
    public static Event open(ServerLevel level, BlockPos at, Cause cause) {
        return open(level, at, cause, Wreck.DROPS);
    }

    /** @param items share of the blocks ground to bits that leave an item, 0..1; ore always does */
    public static Event open(ServerLevel level, BlockPos at, Cause cause, float items) {
        if (!cause.may().breaks()) return NOTHING;
        Wreck w = DestructionMod.falls().at(level, at, cause);
        w.stays = true;
        w.open(items);
        return new Event() {
            private boolean closed;
            private final Map<BlockPos, Float> cracked = new HashMap<>();

            @Override
            public void remove(BlockPos p, Vec3 v, boolean crushed) {
                if (closed) throw new IllegalStateException("the event is closed");
                w.remove(p.getX(), p.getY(), p.getZ(), (float) v.x, (float) v.y, (float) v.z, crushed);
            }

            @Override
            public void release(Collection<BlockPos> at) {
                if (closed) throw new IllegalStateException("the event is closed");
                w.release(at);
            }

            @Override
            public void crack(BlockPos p, double strain) {
                if (closed) throw new IllegalStateException("the event is closed");
                if (strain >= Cracks.SEEN) cracked.merge(p.immutable(), (float) strain, Math::max);
            }

            @Override
            public void loosen(BlockPos p) {
                if (closed) throw new IllegalStateException("the event is closed");
                w.loosen(p.getX(), p.getY(), p.getZ());
            }

            @Override
            public void close() {
                if (!closed) {
                    w.close();
                    // claims are asked once for all of them
                    w.allowed(cracked.keySet()).forEach(p -> Cracks.set(level, p, cracked.get(p)));
                }
                closed = true;
            }

            @Override
            public boolean falling() {
                return DestructionMod.falls().runs(w);
            }
        };
    }

    private static final Event NOTHING = new Event() {
        @Override
        public void remove(BlockPos at, Vec3 speed, boolean crushed) {}

        @Override
        public void release(Collection<BlockPos> at) {}

        @Override
        public void crack(BlockPos at, double strain) {}

        @Override
        public void loosen(BlockPos at) {}

        @Override
        public void close() {}

        @Override
        public boolean falling() {
            return false;
        }
    };

    /** Blocks that somebody has taken out of the world fly here until each has come to rest or gone to bits, and he lays them down: {@link Flown}. Of one owner those near each other are one fall. */
    public static void fly(ServerLevel level, Cause cause, List<Flown.Body> bodies, Flown owner) {
        if (!bodies.isEmpty()) DestructionMod.falls().fly(level, cause, bodies, owner);
    }

    /** The same of a part that broke off as it lay: it flies on as it moved. */
    public static void fly(ServerLevel level, Cause cause, Flown.Part part, Flown owner) {
        if (!part.blocks().isEmpty()) DestructionMod.falls().fly(level, cause, part, owner);
    }

    /** The same of what is in bits as it leaves the world: seen and heard with what flies of that owner there. */
    public static void breaks(ServerLevel level, Cause cause, List<Flown.Bits> bits, Flown owner) {
        if (!bits.isEmpty()) DestructionMod.falls().breaks(level, cause, bits, owner);
    }

    /** By another's law these have bent so far of all they can, 0 to 1, and hold: they are cracked, as by {@link Event#crack}. */
    public static void bends(ServerLevel level, Cause cause, Map<BlockPos, Float> share) {
        if (share.isEmpty() || !cause.may().breaks()) return;
        List<BlockPos> may = new ArrayList<>(share.keySet());
        BlockWriter.of(level, cause).filter(may);
        for (BlockPos p : may) Cracks.set(level, p, share.get(p));
    }

    /** Heat or water took strength from a block: {@code left} is the share of what it had whole; 0: it goes. */
    public static void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        // grass, a crown, a torch: nothing stood on it
        if (!cause.may().breaks() || !Materials.of(level.getBlockState(at)).solid()) return;
        Support by = Support.of(level);
        if (by == null) DestructionMod.falls().weakened(level, at, left, cause);
        else by.weakened(level, at, left, cause);
    }

    /** A wave far away, where only glass gives way: windows go as it comes to them, over some ticks, from the middle outwards. What {@code field} answers false for is left. */
    public static void sweep(ServerLevel level, Load.Field field, Cause cause) {
        if (cause.may().glass()) DestructionMod.panes().sweep(level, field, cause);
    }

    /**
     * A wave of air from a place has gone over what is between {@code near} and {@code far} blocks of it since the last call: what of running falls is in the air there is pushed and breaks by it. What stands is
     * for whoever sent the wave: {@link #open}.
     */
    public static void gust(ServerLevel level, Vec3 from, double near, double far, Gust by) {
        DestructionMod.falls().gust(level, from, near, far, by);
    }

    /** Whether anything falls, or just fell, because of an event within this many blocks of a place. */
    public static boolean falls(ServerLevel level, BlockPos at, int within) {
        return DestructionMod.falls().busy(level, at, within);
    }

    /** Ends the falls round a place at once, without the rest of their motion: before the place is saved or copied. */
    public static void finish(ServerLevel level, BlockPos at, int within) {
        DestructionMod.falls().finish(level, at, within);
    }

    /** What a block is made of, as the laws of destruction read it. Any thread. */
    public static Stuff stuff(BlockState s) {
        return Materials.of(s);
    }
}
