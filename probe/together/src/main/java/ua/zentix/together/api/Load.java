package ua.zentix.together.api;

import net.minecraft.world.phys.Vec3;

/** A blast's wave on one block, SI. {@code way}: unit vector the push goes. */
public record Load(double peakPa, double impulsePas, Vec3 way) {}
