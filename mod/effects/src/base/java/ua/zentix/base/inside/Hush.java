package ua.zentix.base.inside;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.BlockSnapshot;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;

/**
 * A question to claim protection is heard by everyone who listens to explosions, and some answer with splinters, flying blocks and sounds. While it goes
 * round, nothing they do comes into the world: no entity, no sound, no further explosion, and a block they change is put back as it was. Whoever they are:
 * no mod is known here by name. What a listener sends to players by a packet of its own, or puts off to a later tick, is out of reach.
 */
public final class Hush {
    /** The world a question is going round in; set for the length of one call on the server's thread, so nothing of a world is kept. */
    private static @Nullable Level asking;

    private Hush() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent e) -> {
            // those of a chunk a listener happens to load belong there
            if (e.getLevel() == asking && !e.loadedFromDisk()) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (PlayLevelSoundEvent.AtPosition e) -> {
            if (e.getLevel() == asking) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (PlayLevelSoundEvent.AtEntity e) -> {
            if (e.getLevel() == asking) e.setCanceled(true);
        });
        bus.addListener(EventPriority.HIGHEST, (ExplosionEvent.Start e) -> {
            if (e.getLevel() == asking) e.setCanceled(true);
        });
    }

    /** Posts the question; whoever protects something takes it out of its list of blocks or out of {@code bodies}. */
    public static void ask(ServerLevel level, Explosion question, List<Entity> bodies) {
        Level outer = asking;
        // the game's own way to take back what an event forbids afterwards; it may be at work round us already (a player's use of an item)
        boolean captured = level.captureBlockSnapshots;
        int before = level.capturedBlockSnapshots.size();
        asking = level;
        level.captureBlockSnapshots = true;
        try {
            EventHooks.onExplosionDetonate(level, question, bodies, 0);
        } finally {
            var changed = level.capturedBlockSnapshots;
            if (changed.size() > before) {
                // still capturing: a block put back neither reacts nor wakes its neighbours, as it did not when it went
                for (BlockSnapshot s : new ArrayList<>(changed.subList(before, changed.size())).reversed()) s.restore(Block.UPDATE_CLIENTS);
                changed.subList(before, changed.size()).clear();
            }
            level.captureBlockSnapshots = captured;
            asking = outer;
        }
    }
}
