package ua.zentix.destruction.game;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * What falls leave as items, in heaps: every item on the ground costs the server time in every tick of its five minutes, so a thing goes to the heap of its
 * kind that lies near, for as long as there is one, whichever fall it came from. Nothing given here is ever lost. One a level; server thread.
 */
final class Leavings {
    /** A heap takes what falls within a square of this many blocks, as a power of two. */
    private static final int WIDE = 5;
    /** Ticks: a heap older than this is laid anew when it grows, or what comes late would vanish with its first thing. */
    private static final int YOUNG = 1200;

    /** Not by height: things come down a tower to the same ground. */
    private record Place(int kind, int x, int z) {}

    private final ServerLevel level;
    private final Map<Place, ItemEntity> heaps = new HashMap<>();
    /** Its own heap comes into the world: nobody's to gather again. */
    private boolean laying;

    Leavings(ServerLevel level) {
        this.level = level;
    }

    boolean laying() {
        return laying;
    }

    /** Lays the stack at the place or on the heap near it; the stack is used up. */
    void lay(ItemStack s, Vec3 at) {
        Place k = new Place(ItemStack.hashItemAndComponents(s), (int) Math.floor(at.x) >> WIDE, (int) Math.floor(at.z) >> WIDE);
        while (!s.isEmpty()) {
            ItemEntity e = heaps.get(k);
            boolean grows = e != null && safe(e, at) && ItemStack.isSameItemSameComponents(e.getItem(), s) && e.getItem().getCount() < e.getItem().getMaxStackSize();
            ItemStack all = grows ? e.getItem().copy() : s.split(s.getMaxStackSize());
            if (grows) {
                ItemStack more = s.split(all.getMaxStackSize() - all.getCount());
                all.grow(more.getCount());
                if (e.getAge() < YOUNG) {
                    e.setItem(all);
                    continue;
                }
                e.discard();
            }
            Vec3 to = grows ? e.position() : at;
            // an item with an entity of its own gets it from the loader, which looks for the game's plain one
            ItemEntity heap = all.getItem().hasCustomEntity(all) ? new ItemEntity(level, to.x, to.y, to.z, all) : new Heap(level, to, all);
            heap.setDefaultPickUpDelay();
            if (grows) heap.setDeltaMovement(Vec3.ZERO);
            laying = true;
            boolean lies;
            try {
                lies = level.addFreshEntity(heap);
            } finally {
                laying = false;
            }
            // one that another mod took for itself is no heap of the world's
            if (lies) heaps.put(k, heap);
            else heaps.remove(k);
        }
    }

    /** Whether what is laid on the heap can be had again: it has not burnt, nor been carried off. */
    private static boolean safe(ItemEntity e, Vec3 at) {
        return e.isAlive() && !e.isOnFire() && !e.isInLava() && Math.abs(e.getX() - at.x) <= 1 << WIDE && Math.abs(e.getZ() - at.z) <= 1 << WIDE && e.getY() >= e.level().getMinBuildHeight();
    }

    /** Forgets heaps that are gone or full. */
    void tidy() {
        heaps.values().removeIf(e -> !e.isAlive() || e.getItem().getCount() >= e.getItem().getMaxStackSize());
    }
}
