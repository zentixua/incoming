package ua.zentix.base.api;

import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.inside.Hush;

/**
 * On an {@code Explosion} that is none: a question to claim protection ({@link OwnExplosions#question}), whoever asks it. It has no radius and says {@code
 * KEEP}: claim mods protect from any explosion that lists their blocks, while a mod that throws or drops blocks leaves alone one that breaks none.
 */
public interface ClaimAsk {
    /** Null: its asker has not said. */
    @Nullable Cause cause();

    /**
     * Asks it, the places already in its block list: whoever protects something takes it out of there or out of {@code bodies}. Entities,
     * sounds, explosions and block changes a listener answers it with do not come into the world. The only way a question is sent. Server thread.
     */
    default void ask(ServerLevel level, List<Entity> bodies) {
        Hush.ask(level, (Explosion) this, bodies);
    }
}
