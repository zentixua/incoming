package ua.zentix.incoming.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.schedule.Activity;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import ua.zentix.incoming.Incoming;

/** Activities of a villager's brain. */
public final class ModActivities {
    public static final DeferredRegister<Activity> REGISTER = DeferredRegister.create(Registries.ACTIVITY, Incoming.MOD_ID);

    /** Hiding from a nuclear strike ({@code nuclear.fright.FrightGoal} moves the villager; the brain waits). */
    public static final DeferredHolder<Activity, Activity> TAKE_COVER = REGISTER.register("take_cover", () -> new Activity("incoming:take_cover"));

    private ModActivities() {}
}
