package ua.zentix.incoming.compat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.jetbrains.annotations.Nullable;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Hooks into another mod ({@code mixin/<mod>}) are applied only beside it: else every start of the game would warn of classes it has not found. */
public final class OtherMods implements IMixinConfigPlugin {
    /** By folder: the mods any of which brings the classes. */
    private static final Map<String, List<String>> BRINGS = Map.of("sable", List.of("sable"), "sodium", List.of("sodium"), "voxy", List.of("voxy"),
            "xaero", List.of("xaerolib", "xaeroworldmap", "xaerominimap", "xaerominimapfair"));

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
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
