package ua.zentix.destruction.client;

import java.util.List;
import ua.zentix.base.api.Hooks;

/** The hook that tells which build of a section Sodium draws ({@link Drawn}), with a Sodium that has what it reads. */
public final class SodiumHooks extends Hooks {
    public static final String OF = "net/caffeinemc/";
    public static final List<String> MIXINS = List.of("ua.zentix.destruction.client.sodium.SectionsMixin");

    public SodiumHooks() {
        super("sodium", OF, "what falls may be seen a moment beside the wall it left", MIXINS);
    }
}
