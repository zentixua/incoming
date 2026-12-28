package ua.zentix.explosions;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Hooks into another mod are applied only beside it: else every start of the game would warn of classes it has not found. */
public final class OtherMods implements IMixinConfigPlugin {
    @Override
    public List<String> getMixins() {
        List<String> out = new ArrayList<>();
        if (there("createbigcannons")) out.addAll(List.of("BigCannonsMixin", "BigCannonsExplosionMixin"));
        if (there("pointblank")) out.addAll(List.of("PointBlankExplosionMixin", "PointBlankItemMixin"));
        return out;
    }

    private static boolean there(String mod) {
        return LoadingModList.get().getModFileById(mod) != null;
    }

    @Override
    public void onLoad(String mixins) {}

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String target, String mixin) {
        return true;
    }

    @Override
    public void acceptTargets(Set<String> mine, Set<String> others) {}

    @Override
    public void preApply(String target, ClassNode its, String mixin, IMixinInfo info) {}

    @Override
    public void postApply(String target, ClassNode its, String mixin, IMixinInfo info) {}
}
