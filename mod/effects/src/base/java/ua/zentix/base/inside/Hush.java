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
import ua.zentix.base.Base;

/**
 * A question to claim protection is heard by everyone who listens to explosions, and some answer with splinters, flying blocks and sounds. While it goes
 * round, no entity, sound or further explosion of theirs comes into the world, and a block they change is put back as it was. Whoever they are: no mod is
 * known here by name. Out of reach: particles and packets, harm done to bodies directly, what a listener keeps in its own data or puts off to a later tick.
 */
public final class Hush {
    /** The world a question is going round in; set for the length of one call on the server's thread, so nothing of a world is kept. */
    private static @Nullable ServerLevel asking;

    private Hush() {}

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent e) -> {
            if (e.getLevel() != asking || e.loadedFromDisk()) return;
            // the animals of a chunk that a listener's look has just generated belong there: they come before the chunk is in memory for others
            var at = e.getEntity().chunkPosition();
            if (asking.getChunkSource().getChunkNow(at.x, at.z) != null) e.setCanceled(true);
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
        ServerLevel outer = asking;
        // the game's own way to take back what an event forbids afterwards; it may be at work round us already (a player's use of an item)
        boolean captured = level.captureBlockSnapshots;
        int before = level.capturedBlockSnapshots.size();
        asking = level;
        level.captureBlockSnapshots = true;
        try {
            EventHooks.onExplosionDetonate(level, question, bodies, 0);
        } finally {
            try {
                back(level, before);
            } finally {
                level.captureBlockSnapshots = captured;
                asking = outer;
            }
        }
    }

    /**
     * The game's own work on a chunk that became ready while a listener's look waits for another: it is no answer to the question and is done once only
     * (the game crosses it off its list), so it is neither caught nor put back.
     */
    public static void aside(Level level, Runnable work) {
        ServerLevel asked = asking;
        if (asked == null || asked != level) {
            work.run();
            return;
        }
        boolean captured = asked.captureBlockSnapshots;
        asking = null;
        asked.captureBlockSnapshots = false;
        try {
            work.run();
        } finally {
            asked.captureBlockSnapshots = captured;
            asking = asked;
        }
    }

    /** Puts back what was changed since; still capturing, so a block neither reacts nor wakes its neighbours, as it did not when it went. */
    private static void back(ServerLevel level, int before) {
        var changed = level.capturedBlockSnapshots;
        if (changed.size() <= before) return;
        for (BlockSnapshot s : new ArrayList<>(changed.subList(before, changed.size())).reversed()) {
            try {
                s.restore(Block.UPDATE_CLIENTS);
            } catch (RuntimeException e) {
                // the block of some mod: the others must come back all the same
                Base.LOG.error("A block changed by a mod that answered a question to claims is not put back: {}", s, e);
            }
        }
        changed.subList(before, changed.size()).clear();
    }
}
