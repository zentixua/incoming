package ua.zentix.base.inside;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.AABB;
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

    /** A place whose things are in the hand already: what falls out there is another copy of them. Set for the length of one call, as the world is. */
    private static @Nullable ServerLevel emptying;
    private static @Nullable AABB emptied;

    private Hush() {}

    /** Does the work; nothing falls out at that one place meanwhile. */
    public static void empty(ServerLevel level, BlockPos at, Runnable work) {
        ServerLevel outer = emptying;
        AABB place = emptied;
        emptying = level;
        // what a block spills lies in its place, or on it as a lectern's book does
        emptied = new AABB(at).expandTowards(0, 1e-3, 0);
        try {
            work.run();
        } finally {
            emptying = outer;
            emptied = place;
        }
    }

    public static void register() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(EventPriority.HIGHEST, (EntityJoinLevelEvent e) -> {
            if (e.getLevel() == asking && !e.loadedFromDisk()) e.setCanceled(true);
            if (e.getLevel() == emptying && (e.getEntity() instanceof ItemEntity || e.getEntity() instanceof ExperienceOrb) && emptied.contains(e.getEntity().position())) e.setCanceled(true);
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
     * The game's own work on a new chunk that becomes ready while a listener's look waits for it or for another (its animals come, fences join, water starts):
     * it is no answer to the question and is done once only, so it is neither kept out nor put back.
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
