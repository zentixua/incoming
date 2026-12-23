package ua.zentix.destruction.client;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import ua.zentix.base.Base;
import ua.zentix.destruction.game.FallPackets;

/** Entry of the part's client half. */
@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class DestructionClient {
    private static final FallsShown SHOWN = new FallsShown();

    public DestructionClient() {
        FallPackets.client = SHOWN::told;
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((RenderFrameEvent.Pre e) -> SHOWN.frame());
        bus.addListener((ClientTickEvent.Post e) -> SHOWN.tick());
        bus.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES) SHOWN.draw(e.getCamera().getPosition(), e.getFrustum());
        });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> SHOWN.clear());
        bus.addListener((LevelEvent.Unload e) -> {
            if (e.getLevel() == Minecraft.getInstance().level) SHOWN.clear();
        });
    }

    /** For the lab: falls on the screen, faces drawn in the last frame, ns it took. */
    public static FallsShown shown() {
        return SHOWN;
    }
}
