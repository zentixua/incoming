package ua.zentix.incoming.guidance;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.phys.Vec3;

/** An autopilot whose flight can be flown ahead of time ({@link MissileForecast}). */
public interface Pilot {
    /** One tick toward {@code nav}, the attack on {@code aim} once {@code finalLeg}. */
    void fly(Craft c, Vec3 aim, Vec3 nav, boolean finalLeg);

    /** Flying past the target to come back to it ({@link Autopilot.Reapproach}), held from the last tick. */
    boolean extending();

    /** The decisions of this approach. */
    void save(CompoundTag tag);

    void load(CompoundTag tag);

    /** A new pilot of the same airframe that sees level ground at the aim's height, without this one's decisions. */
    Pilot overLevelGround();
}
