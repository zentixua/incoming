package ua.zentix.incoming.compat;

import com.google.common.base.Suppliers;
import java.util.List;
import java.util.function.Supplier;
import java.util.stream.Stream;
import ua.zentix.base.api.Hooks;

/**
 * Hooks into Sodium ({@code mixin/sodium}). Its own classes change with its versions, so they are applied all together and only where all they name is there ({@link Hooks}).
 * The config is read only beside Sodium ({@code requiredMods} in {@code neoforge.mods.toml}).
 */
public final class SodiumHooks extends Hooks {
    private static final String LOST = "houses change to ruins at once as a nuclear wave passes, and burnt land shows section by section";
    static final List<String> MIXINS = Stream.of("ClonedChunkSectionMixin", "BuiltSectionInfoAccess", "FlashSectionsMixin", "FlashUploadMixin", "RenderSectionManagerMixin")
            .map("ua.zentix.incoming.mixin.sodium."::concat).toList();
    private static final String OF = "net/caffeinemc/";
    /** Whether a Sodium is there that our hooks fit: without them the land is drawn as in a game without Sodium. Asked by the game too, not only as the hooks are applied. */
    private static final Supplier<Boolean> FITS = Suppliers.memoize(() -> Hooks.fit("sodium", OF, LOST, MIXINS));

    public SodiumHooks() {
        super("sodium", OF, LOST, MIXINS);
    }

    public static boolean sodium() {
        return FITS.get();
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return sodium();
    }
}
