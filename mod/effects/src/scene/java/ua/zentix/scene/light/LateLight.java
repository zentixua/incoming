package ua.zentix.scene.light;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import org.jetbrains.annotations.Nullable;

/**
 * A chunk's blocks are in the client's world at once, its light waits in a queue, ten chunks a frame, and is put in after the engine has looked at the blocks that changed. So a block that goes while its chunk's
 * light waits is looked at too early: then the older light is laid over it, and its place stays as dark as the block was, until the player comes anew. Such places are looked at once more in the frame after all
 * the light that waited then. Render thread.
 */
public final class LateLight {
    private record Due(ClientLevel level, Runnable what) {}

    private static final List<Due> DUE = new ArrayList<>();
    /** Places changed since the last light joined the queue. */
    @Nullable
    private static LongOpenHashSet places;
    @Nullable
    private static ClientLevel of;
    private static boolean telling;

    private LateLight() {}

    /** Light from the server has come that is not in the world yet. */
    public static boolean waits(ClientLevel level) {
        return !level.isLightUpdateQueueEmpty();
    }

    /** {@code what} is done in the first frame in which all light that waits now is in the world. */
    public static void after(ClientLevel level, Runnable what) {
        level.queueLightUpdate(() -> DUE.add(new Due(level, what)));
    }

    /** More light joins the queue: what changes from now on waits for it too. */
    public static void queued() {
        places = null;
    }

    /** Has the engine look at a place, for who sees to light that comes late himself ({@link #after}). */
    public static void look(ClientLevel level, BlockPos at) {
        boolean was = telling;
        telling = true;
        try {
            level.getChunkSource().getLightEngine().checkBlock(at);
        } finally {
            telling = was;
        }
    }

    /** The engine is asked to look at this place. */
    public static void looked(ClientLevel level, BlockPos at) {
        if (telling || !waits(level)) return;
        if (places == null || of != level) {
            LongOpenHashSet all = new LongOpenHashSet();
            after(level, () -> {
                if (places == all) places = null;
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
                for (long k : all) look(level, p.set(k));
            });
            of = level;
            places = all;
        }
        places.add(at.asLong());
    }

    /** A frame begins; {@code now}: the world the player is in. */
    public static void frame(@Nullable ClientLevel now) {
        if (of != null && of != now) {
            of = null;
            places = null;
        }
        if (DUE.isEmpty()) return;
        List<Due> due = List.copyOf(DUE);
        DUE.clear();
        for (Due d : due) if (d.level == now) d.what.run();
    }
}
