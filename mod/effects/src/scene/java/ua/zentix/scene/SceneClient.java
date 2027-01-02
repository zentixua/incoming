package ua.zentix.scene;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import java.io.IOException;
import java.util.Map;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.ChunkEvent;
import ua.zentix.base.Base;
import ua.zentix.base.api.CleanAir;
import ua.zentix.scene.light.LateLight;
import ua.zentix.scene.light.PackAir;
import ua.zentix.scene.sound.Ear;
import ua.zentix.scene.sound.Envelopes;
import ua.zentix.scene.sound.OwnSources;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.scene.sound.SoundTrace;
import ua.zentix.scene.sound.SoundPhysicsRates;
import ua.zentix.scene.view.OwnShader;
import ua.zentix.scene.view.FrameBlend;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.LodDepth;
import ua.zentix.scene.view.MovingLight;
import ua.zentix.scene.view.OpenAir;
import ua.zentix.scene.view.SceneDepth;
import ua.zentix.scene.view.SeeThrough;
import ua.zentix.scene.view.ShaderPack;

@Mod(value = Base.ID, dist = Dist.CLIENT)
public final class SceneClient {
    public SceneClient(IEventBus mod, ModContainer container) {
        SmokeSetting.register(container);
        views();
        CleanAir.watch(Scene::clean);
        mod.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener(Envelopes.INSTANCE));
        mod.addListener(SceneClient::shaders);
        LodDepth.init();
        mod.addListener((SoundEngineLoadEvent e) -> {
            SoundFilters.engineLoaded();
            Ear.engineLoaded();
            SoundPhysicsRates.apply();
        });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> SoundPhysicsRates.apply());
        NeoForge.EVENT_BUS.addListener(SoundFilters::onSound);
        NeoForge.EVENT_BUS.addListener(SoundFilters::onStream);
        NeoForge.EVENT_BUS.addListener(SoundTrace::onSound);
        NeoForge.EVENT_BUS.addListener(SoundTrace::onStream);
        NeoForge.EVENT_BUS.addListener(OwnSources::frame);
        NeoForge.EVENT_BUS.addListener(OwnSources::onSource);
        SoundFilters.simple(Senses.HEARING);
        GasShown gas = new GasShown();
        Scene.cleared(gas::clear);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> gas.tick());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> { Senses.tick(); MovingLight.tick(); });
        // after every law of hearing has moved
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ClientTickEvent.Post e) -> {
            if (Minecraft.getInstance().level == null || Minecraft.getInstance().isPaused()) return;
            SoundFilters.loops();
            SoundTrace.tick();
        });
        NeoForge.EVENT_BUS.addListener((ChunkEvent.Unload e) -> {
            if (e.getLevel() instanceof ClientLevel level) Glow.unload(level, e.getChunk().getPos().x, e.getChunk().getPos().z);
        });
        NeoForge.EVENT_BUS.addListener((RenderLevelStageEvent e) -> {
            // a shader pack draws into buffers of its own until the frame is done
            var here = ShaderPack.on() ? RenderLevelStageEvent.Stage.AFTER_LEVEL : RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES;
            if (e.getStage() != here || Scene.lent()) return;
            // by the level's end a camera mod may have put the player's matrices back
            var view = here == RenderLevelStageEvent.Stage.AFTER_LEVEL && FxViews.secondary(e.getCamera()) ? FxViews.event(e) : e;
            if (view != null) Scene.painted(view);
        });
        NeoForge.EVENT_BUS.addListener((ViewportEvent.ComputeCameraAngles e) -> Senses.camera(e));
    }

    /** The life of other views' state: before whatever asks for a view, whoever draws the volume. */
    private static void views() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientPlayerNetworkEvent.LoggingIn e) -> FxViews.anchor());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderFrameEvent.Pre e) -> FxViews.outerFrame());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> LateLight.frame(Minecraft.getInstance().level));
        // by the world's own stage: a replay's export draws worlds without the frame's event
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (RenderLevelStageEvent e) -> {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) OpenAir.picture();
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL && ShaderPack.on()) FrameBlend.agree();
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientTickEvent.Post e) -> FxViews.resumePrimary());
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ClientPlayerNetworkEvent.LoggingOut e) -> { FxViews.clear(); PackAir.forget(); });
    }

    private static void shaders(RegisterShadersEvent e) {
        FxViews.clear();
        shader(e, "scene_depth", s -> SceneDepth.shader = s, "no smoke or dust is drawn");
        shader(e, "scene_see", s -> SeeThrough.shader = s, "what is behind stained glass, ice and water stays hidden by them");
    }

    private static void shader(RegisterShadersEvent e, String name, Consumer<ShaderInstance> to, String without) {
        to.accept(null);
        try {
            e.registerShader(new OwnShader(e.getResourceProvider(), ResourceLocation.fromNamespaceAndPath(Base.ID, name), DefaultVertexFormat.POSITION, Map.of()), to);
        } catch (IOException ex) {
            Base.LOG.error("Shader {} failed to load: {}", name, without, ex);
        }
    }
}
