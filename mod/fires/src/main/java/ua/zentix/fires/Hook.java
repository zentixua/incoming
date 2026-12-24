package ua.zentix.fires;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Whether our place in the game's fire was found: a mod that writes the fire's own ways anew leaves none, and the game must start all the same. */
public final class Hook implements IMixinConfigPlugin {
    private static final String NAME = "zentix_fires$spread";
    private static volatile boolean took;

    static boolean took() {
        return took;
    }

    @Override
    public void postApply(String target, ClassNode its, String mixin, IMixinInfo info) {
        // the handler is in the class either way, a call of it only if the place was there
        for (var m : its.methods) for (var i : m.instructions) if (i instanceof MethodInsnNode call && call.name.contains(NAME)) took = true;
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
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String target, ClassNode its, String mixin, IMixinInfo info) {}
}
