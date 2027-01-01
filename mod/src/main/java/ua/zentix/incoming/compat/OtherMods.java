package ua.zentix.incoming.compat;

import com.google.common.base.Suppliers;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;
import net.neoforged.fml.loading.LoadingModList;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import ua.zentix.base.api.Hooks;

/**
 * Hooks into another mod ({@code mixin/<mod>}) are applied only beside it: else every start of the game would warn of classes it has not found. Sodium's own classes change
 * with its versions, so its hooks are applied all together and only where all they name is there ({@link Hooks}).
 */
public final class OtherMods implements IMixinConfigPlugin {
    /** By folder: the mods any of which brings the classes. */
    private static final Map<String, List<String>> BRINGS = Map.of("sable", List.of("sable"), "voxy", List.of("voxy"),
            "xaero", List.of("xaerolib", "xaeroworldmap", "xaerominimap", "xaerominimapfair"));

    private static final String SODIUM_HOOKS = "ua.zentix.incoming.mixin.sodium.";
    static final List<String> SODIUM = Stream.of("ClonedChunkSectionMixin", "BuiltSectionInfoAccess", "FlashSectionsMixin", "FlashUploadMixin", "RenderSectionManagerMixin").map(SODIUM_HOOKS::concat).toList();
    /** Whether a Sodium is there that our hooks fit: without them the land is drawn as in a game without Sodium. Asked by the game too, not only as the hooks are applied. */
    private static final Supplier<Boolean> FITS = Suppliers.memoize(() -> Hooks.fit("sodium", "net/caffeinemc/",
            "houses change to ruins at once as a nuclear wave passes, and burnt land shows section by section", SODIUM));

    public static boolean sodium() {
        return FITS.get();
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        if (mixin.startsWith(SODIUM_HOOKS)) return sodium();
        String[] name = mixin.split("\\.");
        List<String> mods = BRINGS.get(name[name.length - 2]);
        return mods == null || mods.stream().anyMatch(m -> LoadingModList.get().getModFileById(m) != null);
    }

    @Override
    public void onLoad(String mixins) {}

    @Override
    public @Nullable String getRefMapperConfig() {
        return null;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {}

    @Override
    public @Nullable List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode its, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String target, ClassNode its, String mixin, IMixinInfo info) {}
}
