package ua.zentix.base.api;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Tells of every block of a world that becomes another, whoever changes it: for what is kept as long as nothing round it changes. The loader's events tell only of changes
 * that wake neighbours, not of a door or a trapdoor. Sections written past the world are not heard: whoever writes them says so once ({@link #wrote}). Server thread.
 */
public final class Became {
    /** Called for each change, thousands in a tick: answer at once, and change nothing. The block stands already; its own answer to the change, and its neighbours', are still to come. */
    @FunctionalInterface
    public interface Heard {
        void became(ServerLevel level, BlockPos at, BlockState was, BlockState is);
    }

    /** Called when sections of a chunk have been written past the world: any of its blocks may be another. */
    @FunctionalInterface
    public interface Written {
        void wrote(ServerLevel level, LevelChunk chunk);
    }

    private static final List<Heard> ALL = new ArrayList<>();
    private static final List<Written> WRITTEN = new ArrayList<>();

    private Became() {}

    /** Once, at setup. */
    public static void listen(Heard to) {
        ALL.add(to);
    }

    /** Once, at setup. */
    public static void listenWritten(Written to) {
        WRITTEN.add(to);
    }

    public static void tell(ServerLevel level, BlockPos at, BlockState was, BlockState is) {
        for (Heard h : ALL) h.became(level, at, was, is);
    }

    /**
     * Blocks of a chunk were written straight into its sections. Everyone who writes so calls it once, in the same tick, while the chunk is certainly in memory: it will be saved, and whoever keeps something
     * of its blocks (fire, light) hears of it. Heights, light checks and packets are the writer's own.
     */
    public static void wrote(ServerLevel level, LevelChunk chunk) {
        chunk.setUnsaved(true);
        for (Written w : WRITTEN) w.wrote(level, chunk);
    }
}
