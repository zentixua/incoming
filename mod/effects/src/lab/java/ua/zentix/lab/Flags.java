package ua.zentix.lab;

import net.neoforged.fml.common.Mod;
import ua.zentix.base.Base;
import ua.zentix.base.api.Checks;
import ua.zentix.matter.LabFlags;

/** Java arguments of a run of the lab into {@link Checks}: {@code -Dzentix.falls.why=true}. */
@Mod(Base.ID)
public final class Flags {
    public Flags() {
        LabFlags.read(Checks.class, "zentix.");
    }
}
