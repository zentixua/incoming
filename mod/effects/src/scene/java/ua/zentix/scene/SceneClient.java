package ua.zentix.scene;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import ua.zentix.base.Base;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelopes;
import ua.zentix.scene.sound.SoundFilters;

@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class SceneClient {
    public SceneClient(IEventBus mod) {
        mod.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(Envelopes.INSTANCE));
        mod.addListener((SoundEngineLoadEvent e) -> {
            SoundFilters.engineLoaded();
            Ear.engineLoaded();
        });
        NeoForge.EVENT_BUS.addListener(SoundFilters::onSound);
        NeoForge.EVENT_BUS.addListener(SoundFilters::onStream);
        SoundFilters.simple(Senses.HEARING);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> Senses.tick());
        // after every law of hearing has moved
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientTickEvent.Post e) -> {
            if (Minecraft.getInstance().level != null && !Minecraft.getInstance().isPaused()) SoundFilters.loops();
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ClientLevel level) Glow.unload(level, e.getChunk().getPos().x, e.getChunk().getPos().z);
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES && !Scene.lent()) Scene.painted(e);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> Senses.camera(e));
    }
}
