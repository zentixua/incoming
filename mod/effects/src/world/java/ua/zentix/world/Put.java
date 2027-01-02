package ua.zentix.world;

import net.minecraft.nbt.CompoundTag;
import org.jetbrains.annotations.Nullable;

/**
 * A block that stands there now.
 *
 * @param number of {@link Names}
 * @param holds  what it keeps, a chest its things; null: nothing
 */
record Put(int x, int y, int z, int number, @Nullable CompoundTag holds) {}
