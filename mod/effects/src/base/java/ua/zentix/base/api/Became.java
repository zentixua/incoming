package ua.zentix.base.api;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Tells of every block of a world that becomes another, whoever changes it: for what is kept as long as nothing round it changes. The loader's events tell only of changes
 * that wake neighbours, not of a door or a trapdoor. Sections written past the world are not heard: whoever writes them tells those who keep something ({@code Fires.wrote}).
 * Server thread.
 */
public final class Became {
    /** Called for each change, thousands in a tick: answer at once, and change nothing. */
    @FunctionalInterface
    public interface Heard {
        void became(ServerLevel level, BlockPos at, BlockState was, BlockState is);
    }

    private static final List<Heard> ALL = new ArrayList<>();

    private Became() {}

    /** Once, at setup. */
    public static void listen(Heard to) {
        ALL.add(to);
    }

    public static void tell(ServerLevel level, BlockPos at, BlockState was, BlockState is) {
        for (Heard h : ALL) h.became(level, at, was, is);
    }
}
