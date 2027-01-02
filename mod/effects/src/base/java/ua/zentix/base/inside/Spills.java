package ua.zentix.base.inside;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import org.jetbrains.annotations.Nullable;

/**
 * What blocks let go of when they lose their hold in one change of ours: torches, doors, frames. The game puts the drops of one explosion together, up to sixteen of a kind, for every item on the ground
 * costs the server time in every tick of its five minutes; what reacts to the change it drops one by one, and so a town that burns left them. Here the same rule holds for both.
 */
public final class Spills {
    /** As the game stacks the drops of an explosion. */
    private static final int MOST = 16;
    /** As far as a block of TNT throws its drops together, blocks: a change may be of both ends of a town. */
    private static final double NEAR = 5;

    private static @Nullable Spills now;

    private final ServerLevel level;
    private final List<ItemEntity> lie = new ArrayList<>();

    private Spills(ServerLevel level) {
        this.level = level;
    }

    public static void register() {
        // last: what other mods made of them
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (EntityJoinLevelEvent e) -> {
            // the client's bodies come on its own thread, while the server's is at work here
            if (!e.getLevel().isClientSide && now != null && e.getLevel() == now.level && e.getEntity().getClass() == ItemEntity.class && now.joined((ItemEntity) e.getEntity())) e.setCanceled(true);
        });
    }

    /** Items that come into the world during {@code change} lie together. Server thread. */
    public static void together(ServerLevel level, Runnable change) {
        Spills outer = now;
        now = new Spills(level);
        try {
            change.run();
        } finally {
            now = outer;
        }
    }

    /** Whether it lies with one that came before it. */
    private boolean joined(ItemEntity i) {
        // somebody's own, or marked by a mod: it is not one of many
        if (i.getOwner() != null || i.getTarget() != null || !i.getPersistentData().isEmpty()) return false;
        for (ItemEntity e : lie) {
            // one that somebody has taken for himself meanwhile is not in the world
            if (!e.isAlive() || !e.isAddedToLevel() || !e.closerThan(i, NEAR) || e.getItem().getCount() + i.getItem().getCount() > MOST || !ItemEntity.areMergable(e.getItem(), i.getItem())) continue;
            e.setItem(ItemEntity.merge(e.getItem(), i.getItem(), MOST));
            // whoever still holds it must not find the thing a second time
            i.discard();
            return true;
        }
        lie.add(i);
        return false;
    }
}
