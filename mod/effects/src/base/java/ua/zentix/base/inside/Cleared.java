package ua.zentix.base.inside;

import net.minecraft.network.chat.Component;
import ua.zentix.base.api.CleanAir;
import ua.zentix.base.api.Moment;

/** {@link CleanAir}: when the air was cleared last, and its command. */
public final class Cleared {
    public static final String COMMAND = "clearsmoke";
    public static final Moment AIR = new Moment("smoke_cleared", COMMAND, s -> {
        CleanAir.clear(s.getServer());
        s.sendSuccess(() -> Component.translatable("zentix_effects.smoke.cleared"), true);
    });

    private Cleared() {}
}
