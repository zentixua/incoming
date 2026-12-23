package ua.zentix.destruction.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.BlockWindow;
import ua.zentix.base.api.Cause;
import ua.zentix.base.api.Load;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.game.Wreck;
import ua.zentix.destruction.law.Break;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Opening;
import ua.zentix.destruction.law.Stuff;

/**
 * Breaks blocks so that what they held falls. First ask the laws, on any thread, over {@link #cells}: {@link Break#ask} for a wave or gas on one
 * block, {@link Opening#contact} for a charge that touches. Then, on the server thread, {@link #open} an event, take out what broke and close it.
 */
public final class Destruction {
    private Destruction() {}

    /** The window as the laws read it: any thread. */
    public static Cells cells(BlockWindow window) {
        return (x, y, z) -> window.known(x, y, z) ? Materials.of(window.at(x, y, z)) : Stuff.UNKNOWN;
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

        /** Whatever did it has passed: now what lost its support falls. */
        void close();

        /**
         * Whether anything still falls, or just fell, because of it; true while it is open. Falls in one house are one fall: it lasts until the
         * last of them has come to rest. The world has every block where it lies once this is false.
         */
        boolean falling();
    }

    /** Begins an event, or joins a fall of the same cause's player that still runs there. Protected land neither breaks nor falls. */
    public static Event open(ServerLevel level, BlockPos at, Cause cause) {
        if (!cause.may().breaks()) return NOTHING;
        Wreck w = DestructionMod.falls().at(level, at, cause);
        w.open();
        return new Event() {
            private boolean closed;

            @Override
            public void remove(BlockPos p, Vec3 v, boolean crushed) {
                if (closed) throw new IllegalStateException("the event is closed");
                w.remove(p.getX(), p.getY(), p.getZ(), (float) v.x, (float) v.y, (float) v.z, crushed);
            }

            @Override
            public void close() {
                if (!closed) w.close();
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
        public void close() {}

        @Override
        public boolean falling() {
            return false;
        }
    };

    /** Heat or water took strength from a block: {@code left} is the share of what it had whole; 0: it goes. */
    public static void weakened(ServerLevel level, BlockPos at, float left, Cause cause) {
        if (cause.may().breaks()) DestructionMod.falls().at(level, at, cause).weakened(at.getX(), at.getY(), at.getZ(), left);
    }

    /** A wave far away, where only glass gives way: windows go as it comes to them, over some ticks, from the middle outwards. What {@code field} answers false for is left. */
    public static void sweep(ServerLevel level, Load.Field field, Cause cause) {
        if (cause.may().glass()) DestructionMod.panes().sweep(level, field, cause);
    }

    /** Whether anything falls, or just fell, because of an event within this many blocks of a place. */
    public static boolean falls(ServerLevel level, BlockPos at, int within) {
        return DestructionMod.falls().busy(level, at, within);
    }

    /** Ends the falls round a place at once, without the rest of their motion: before the place is saved or copied. */
    public static void finish(ServerLevel level, BlockPos at, int within) {
        DestructionMod.falls().finish(level, at, within);
    }
}
