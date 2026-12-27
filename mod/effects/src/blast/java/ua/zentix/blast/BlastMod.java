package ua.zentix.blast;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import ua.zentix.base.Base;
import ua.zentix.blast.run.Blasts;
import ua.zentix.blast.run.Shown;

/** Entry of the part: makes its event known on both sides before anyone joins. */
@Mod(Base.ID)
public final class BlastMod {
    public static final Logger LOG = LogUtils.getLogger();

    public BlastMod() {
        Shown.load();
        Blasts.ALL.register(NeoForge.EVENT_BUS);
    }
}
