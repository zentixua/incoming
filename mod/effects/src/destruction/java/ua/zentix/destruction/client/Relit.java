package ua.zentix.destruction.client;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.Util;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LightLayer;
import org.jetbrains.annotations.Nullable;
import ua.zentix.destruction.DestructionMod;

/**
 * Light where many blocks have left. The game has its engine look at every one of them, and a tower took it 200 ms of one frame. But light comes by itself through the air they leave: the engine has to be
 * told only of a column the sky reaches deeper into, once, of a lamp that is gone, and of a place where light and darkness met at the block. Those are found on another thread, by the light that is shown;
 * the engine, the game's own and on the render thread as ever, is told of them some in each frame, while the old picture is held.
 */
final class Relit {
    /** So many changed blocks the engine is told of all at once, the game's way, 3 ms. */
    static final int FEW = 2000;
    /** Work of one frame: places whose light the engine writes anew, about (est.: 100 ns each). */
    private static final int FRAME = 40_000;
    /** What a place told of costs beside those of its column. */
    private static final int PLACE = 12, LAMP = 400;

    /**
     * @param under places the sky does not reach yet, {@code open}: those it does, which get its light from their column
     * @param always lamps, and places the sky shone into before
     * @param sky a column for each, by its lowest lit place, and {@code deeper} how much deeper it is lit now
     */
    record Changed(LongArrayList under, LongArrayList open, LongArrayList always, LongArrayList sky, LongArrayList deeper) {}

    private final ClientLevel level;
    private final CompletableFuture<LongArrayList[]> found;
    private int next;
    private boolean done;

    /** All of them are out of the world. */
    Relit(ClientLevel level, List<Changed> chunks) {
        this.level = level;
        found = CompletableFuture.supplyAsync(() -> find(level, chunks), Util.backgroundExecutor()).exceptionally(e -> {
            DestructionMod.LOG.warn("Destruction: the engine is told of every block that fell", e);
            return every(chunks);
        });
    }

    private static LongArrayList[] every(List<Changed> chunks) {
        LongArrayList places = new LongArrayList(), work = new LongArrayList();
        for (Changed c : chunks) for (LongArrayList l : List.of(c.under, c.open, c.always)) for (long p : l) {
            places.add(p);
            work.add(PLACE);
        }
        return new LongArrayList[]{places, work};
    }

    /** Places the engine is told of, and the work each is. */
    static LongArrayList[] find(ClientLevel level, List<Changed> chunks) {
        LongArrayList places = new LongArrayList(), work = new LongArrayList();
        for (Changed c : chunks) {
            for (int i = 0; i < c.sky.size(); i++) {
                places.add(c.sky.getLong(i));
                work.add(PLACE + c.deeper.getLong(i));
            }
            for (long p : c.always) {
                places.add(p);
                work.add(LAMP);
            }
            for (int k = 0; k < 2; k++) for (long p : k == 0 ? c.under : c.open) if (edge(level, LightLayer.BLOCK, p) || k == 0 && edge(level, LightLayer.SKY, p)) {
                places.add(p);
                work.add(PLACE);
            }
        }
        return new LongArrayList[]{places, work};
    }

    /** Whether light and darkness meet at this place: it would flow, in or out, now that no block is there. */
    private static boolean edge(ClientLevel level, LightLayer of, long p) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        int own = level.getBrightness(of, at.set(p));
        for (Direction d : Direction.values()) if (Math.abs(level.getBrightness(of, at.set(p).move(d)) - own) > 1) return true;
        return false;
    }

    /** Once a frame, before the engine works: whether it has been told all, in a frame before this one. */
    boolean step() {
        if (done) return true;
        if (!found.isDone()) return false;
        LongArrayList[] all = found.join();
        var engine = level.getChunkSource().getLightEngine();
        for (int work = 0; next < all[0].size() && work < FRAME; next++) {
            engine.checkBlock(BlockPos.of(all[0].getLong(next)));
            work += (int) all[1].getLong(next);
        }
        done = next == all[0].size();
        return false;
    }

    boolean of(@Nullable ClientLevel level) {
        return this.level == level;
    }

    /** Places the engine was told of so far. */
    int told() {
        return next;
    }

    /** All that is left, at once. */
    void finish() {
        found.join();
        while (!done) step();
    }
}
