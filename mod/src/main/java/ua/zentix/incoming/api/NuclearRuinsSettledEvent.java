package ua.zentix.incoming.api;

import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.Event;

/**
 * A nuclear detonation's ruins are finished in the saved world: the server has gone through every saved chunk of its ruin
 * zone (for a detonation ended by an operator's {@code /incoming clear}, of the part its blast wave had reached) and
 * applied the ruins. Chunks generated later get theirs when they load. Posted on {@code NeoForge.EVENT_BUS} from the
 * server thread at the end of the tick the pass ended, once per detonation, also after a restart resumed the pass.
 */
public final class NuclearRuinsSettledEvent extends Event {
    private final ResourceKey<Level> dimension;
    private final int id;
    private final int positions;

    public NuclearRuinsSettledEvent(ResourceKey<Level> dimension, int id, int positions) {
        this.dimension = dimension;
        this.id = id;
        this.positions = positions;
    }

    public ResourceKey<Level> getDimension() {
        return dimension;
    }

    /** Detonation number in its dimension, as in {@link NuclearDetonationEvent#getDetonationId}. */
    public int getDetonationId() {
        return id;
    }

    /** Saved chunk positions the pass went through. */
    public int getPositions() {
        return positions;
    }
}
