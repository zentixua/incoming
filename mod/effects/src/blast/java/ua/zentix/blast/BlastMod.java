package ua.zentix.blast;

import net.neoforged.fml.common.Mod;
import ua.zentix.base.Base;
import ua.zentix.blast.run.Shown;

/** Entry of the part: makes its event known on both sides before anyone joins. */
@Mod(Base.ID)
public final class BlastMod {
    public BlastMod() {
        Shown.load();
    }
}
