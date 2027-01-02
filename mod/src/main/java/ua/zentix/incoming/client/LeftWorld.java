package ua.zentix.incoming.client;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.event.level.LevelEvent;

/**
 * What this client keeps of a world outside it, in one list: every system that holds something of one (a level, its bodies and chunks, sounds, tracks, pictures) enters itself here in its own static initializer,
 * so one never used in this session has nothing to forget and is not asked. Each forgets its own and leans on no other, for they come in the order they were first used. What is shared by several parts of one system is
 * forgotten by that system.
 */
public final class LeftWorld {
    private static final List<Runnable> SESSION = new CopyOnWriteArrayList<>(), LEVEL = new CopyOnWriteArrayList<>();

    private LeftWorld() {}

    /** Forgets when the player leaves the game: nothing it holds outlives the server it came from. Going to another dimension is its own to notice, or it asks for {@link #level} too. */
    public static void session(Runnable forget) { SESSION.add(forget); }

    /**
     * Forgets when the player's level goes, for another dimension or for none. The game draws one frame more between letting a world go and taking the next ({@code Minecraft.setLevel}), and what worked on the
     * old one in it was a sign of life: Flywheel, which had let the world go too, took it back for good, some 35 MB a time.
     */
    public static void level(Runnable forget) { LEVEL.add(forget); }

    /** The player has left the game; the sandbox begins anew with it too. */
    public static void leave() { SESSION.forEach(Runnable::run); }

    static void unloads(LevelEvent.Unload e) { if (e.getLevel() == Minecraft.getInstance().level) LEVEL.forEach(Runnable::run); }
}
