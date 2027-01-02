package ua.zentix.base.inside;

import java.util.List;
import ua.zentix.base.api.Hooks;

/** The hooks into Create's contraptions ({@link CreateParts}), with a Create that has what they read. */
public final class CreateHooks extends Hooks {
    public static final String OF = "com/simibubi/create/";
    public static final List<String> MIXINS = List.of("ua.zentix.base.create.BearingContraptionMixin", "ua.zentix.base.create.CarriageContraptionMixin", "ua.zentix.base.create.CarriageEntityMixin", "ua.zentix.base.create.CarriageMixin", "ua.zentix.base.create.ContraptionEntityMixin",
            "ua.zentix.base.create.ContraptionMixin", "ua.zentix.base.create.ControlledEntityMixin", "ua.zentix.base.create.MountedStorageMixin", "ua.zentix.base.create.StorageInterfaceMixin", "ua.zentix.base.create.TrainMixin", "ua.zentix.base.create.TranslatingContraptionMixin");

    public CreateHooks() {
        super("create", OF, "trains and moving machines take no harm from explosions", MIXINS);
    }
}
