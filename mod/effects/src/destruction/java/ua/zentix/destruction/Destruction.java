package ua.zentix.destruction;

import com.mojang.logging.LogUtils;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.TagsUpdatedEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import ua.zentix.base.Base;
import ua.zentix.destruction.game.FallPackets;
import ua.zentix.destruction.game.Falls;
import ua.zentix.destruction.game.Materials;
import ua.zentix.destruction.run.Physics;

/** Entry of the part. */
@Mod(Base.ID)
public final class Destruction {
    public static final Logger LOG = LogUtils.getLogger();
    private static Falls falls;

    public Destruction(IEventBus mod) {
        mod.addListener(FallPackets::register);
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ServerAboutToStartEvent e) -> {
            if (!Physics.load(FMLPaths.GAMEDIR.get().resolve(".cache/zentix"))) LOG.warn("Destruction: the physics library does not run here, falls go without motion", Physics.why());
            falls = new Falls();
        });
        bus.addListener((ServerTickEvent.Post e) -> falls.tick());
        bus.addListener((ServerStoppingEvent e) -> falls.finish(null));
        bus.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> falls.forget(e.getEntity().getUUID()));
        bus.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> falls.forget(e.getEntity().getUUID()));
        bus.addListener((TagsUpdatedEvent e) -> Materials.forget());
    }

    /** The falls of the running server; server thread. */
    public static Falls falls(ServerLevel level) {
        return falls;
    }
}
