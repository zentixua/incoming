package ua.zentix.incoming.strike;

import net.minecraft.server.level.ServerLevel;

/** Something lasting several server ticks (surface/underground explosion timeline). */
public interface Timeline {
    /** One tick. false means finished, remove. */
    boolean tick(ServerLevel level);

    /** The server stops and timelines are not saved: what must not stay half done is set going now, before the libraries end their work. */
    default void stopping(ServerLevel level) {}

    /** Timeline removed, finished or failed: release resources (chunk tickets). */
    default void end(ServerLevel level) {}
}
