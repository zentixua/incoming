package ua.zentix.incoming;

import java.util.function.Function;
import java.util.function.Supplier;
import net.neoforged.neoforge.common.ModConfigSpec;

/** A client setting that the {@link Atmosphere} governs: a preset fixes it, CUSTOM takes it as set. {@link #get} is what counts now; only the settings screens touch {@link #set}. */
public final class StyledSetting<T> {
    /** The value in the player's file. */
    public final ModConfigSpec.ConfigValue<T> set;
    private final Function<Atmosphere.Row, T> of;
    private final Supplier<Atmosphere> preset;
    private final boolean shown;

    StyledSetting(ModConfigSpec.ConfigValue<T> set, Function<Atmosphere.Row, T> of, Supplier<Atmosphere> preset, boolean shown) {
        this.set = set;
        this.of = of;
        this.preset = preset;
        this.shown = shown;
    }

    /** The value now, under the present preset. */
    public T get() {
        Atmosphere.Row row = preset.get().row;
        return row == null ? set.get() : of.apply(row);
    }

    public String key() { return set.getPath().getLast(); }

    /** Its effect is in the game, so the screens show it. For work on the screens before that: {@code -Dincoming.atmosphere.all=true}. */
    public boolean shown() { return shown || Boolean.getBoolean("incoming.atmosphere.all"); }
}
