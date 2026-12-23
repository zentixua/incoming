package ua.zentix.blast;

import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Shown;

/** Entry of the part: makes its event known on both sides before anyone joins. */
@Mod(Base.ID)
public final class BlastMod {
    public BlastMod() {
        Shown.load();
        Blasts.ALL.register(NeoForge.EVENT_BUS);
    }
}
