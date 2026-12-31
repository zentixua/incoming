package ua.zentix.scene.view;

import java.util.List;
import ua.zentix.base.api.Hooks;

/** The hook that draws our bodies into the shadow map of Iris ({@code scene/iris}), with an Iris that has what it needs. */
public final class IrisHooks extends Hooks {
    public IrisHooks() {
        super("iris", "net/irisshaders/", "falling pieces cast no shadow under a shader pack", List.of("ua.zentix.scene.iris.IrisShadowMixin"));
    }
}
