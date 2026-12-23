package ua.zentix.destruction;

import com.mojang.logging.LogUtils;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.Logger;
import ua.zentix.base.Base;
import ua.zentix.destruction.run.Physics;

/** Entry of the part. */
@Mod(Base.ID)
public final class Destruction {
    public static final Logger LOG = LogUtils.getLogger();

    public Destruction() {
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> {
            if (!Physics.load(FMLPaths.GAMEDIR.get().resolve(".cache/zentix"))) LOG.warn("Destruction: the physics library does not run here, falls go without motion", Physics.why());
        });
    }
}
