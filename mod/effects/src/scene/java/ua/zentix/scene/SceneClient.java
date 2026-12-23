package ua.zentix.scene;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.base.Base;

@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class SceneClient {
    public SceneClient() {
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Senses.tick());
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && !Scene.lent()) Scene.painted(e);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> Senses.camera(e));
    }
}
