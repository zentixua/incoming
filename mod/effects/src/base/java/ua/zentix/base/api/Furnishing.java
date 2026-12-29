package ua.zentix.base.api;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.BlockAttachedEntity;

/** What is no block and yet part of what a player has built: pictures, item frames, leash knots, armour stands. Where blocks may not break ({@link WorldRules#breaks}) these stay too. */
public final class Furnishing {
    private Furnishing() {}

    public static boolean is(Entity e) { return e instanceof BlockAttachedEntity || e instanceof ArmorStand; }
}
