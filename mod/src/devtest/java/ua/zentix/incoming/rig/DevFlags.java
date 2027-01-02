package ua.zentix.incoming.rig;

import net.neoforged.fml.common.Mod;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.util.Checks;
import ua.zentix.matter.LabFlags;

/** Java arguments of a run from the sources into the fields of {@code Checks}, Incoming's ({@code -Dincoming.falls.off=true}) and the libraries' ({@code -Dzentix.falls.why=true}). */
@Mod(Incoming.MOD_ID)
public final class DevFlags {
    public DevFlags() {
        LabFlags.read(Checks.class, "incoming.");
        LabFlags.read(ua.zentix.base.api.Checks.class, "zentix.");
    }
}
