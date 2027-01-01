package ua.zentix.incoming.client;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import ua.zentix.incoming.client.screen.SettingsScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.aim.Designator;
import ua.zentix.incoming.client.cam.ProjectileCamera;
import ua.zentix.incoming.client.far.ClientStrikeClouds;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.client.fx.BlastEffects;
import ua.zentix.incoming.client.fx.CameraShake;
import ua.zentix.incoming.client.fx.Concussion;
import ua.zentix.incoming.client.fx.Effects;
import ua.zentix.incoming.client.fx.Exhaust;
import ua.zentix.incoming.client.fx.Flash;
import ua.zentix.incoming.client.fx.Fragments;
import ua.zentix.incoming.client.fx.GridEffects;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxLayer;
import ua.zentix.incoming.client.fx.particle.Fx;
import ua.zentix.incoming.client.fx.particle.FxPool;
import ua.zentix.incoming.client.hud.Alerts;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.hud.BossBars;
import ua.zentix.incoming.client.hud.RadarScope;
import ua.zentix.incoming.client.hud.StrikesHud;
import ua.zentix.incoming.client.map.MapPlayers;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.nuclear.AnimalSilence;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.nuclear.Geiger;
import ua.zentix.incoming.client.nuclear.NukeFlash;
import ua.zentix.incoming.client.nuclear.NukeRenderer;
import ua.zentix.incoming.client.nuclear.NukeSky;
import ua.zentix.incoming.client.nuclear.NukeSounds;
import ua.zentix.incoming.client.render.DebrisRenderer;
import ua.zentix.incoming.client.render.FarModels;
import ua.zentix.incoming.client.render.FixedLauncherRenderer;
import ua.zentix.incoming.client.render.InterceptorRenderer;
import ua.zentix.incoming.client.render.LauncherRenderer;
import ua.zentix.incoming.client.render.SamRenderer;
import ua.zentix.incoming.client.render.ScreenProjection;
import ua.zentix.incoming.client.render.SpentBoosterRenderer;
import ua.zentix.incoming.client.render.StrikeProjectileRenderer;
import ua.zentix.incoming.client.render.WeaponModels;
import ua.zentix.base.api.Running;
import ua.zentix.destruction.client.Vacated;
import ua.zentix.incoming.client.replay.FarLand;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.client.screen.MapScreen;
import ua.zentix.incoming.client.screen.NuclearHold;
import ua.zentix.incoming.client.sound.BlastSounds;
import ua.zentix.incoming.client.sound.ClientSounds;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.incoming.client.sound.StrikeClatter;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.SpentBoosterEntity;
import ua.zentix.incoming.entity.InterceptorEntity;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModBlockEntities;
import ua.zentix.incoming.registry.ModBlocks;
import ua.zentix.incoming.registry.ModEntities;

/** Client half of the mod: models, sound, effects, camera, HUD, remote. Never loaded on a dedicated server. */
@Mod(value = Incoming.MOD_ID, dist = Dist.CLIENT)
public final class IncomingClient {
    /** Dimmed color of unpowered lamps. */
    private static final int UNLIT_TINT = 0x7C7C84;

    public IncomingClient(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, SettingsScreen::new);
        Vacated.listen(level -> (at, was, now) -> RuinsAhead.blockChanged(at));
        modBus.addListener(IncomingClient::renderers);
        modBus.addListener(WeaponModels::register);
        modBus.addListener(WeaponModels::baked);
        modBus.addListener(IncomingClient::keys);
        modBus.addListener(IncomingClient::layers);
        modBus.addListener((net.neoforged.neoforge.client.event.sound.SoundEngineLoadEvent e) -> {
            ClientSounds.engineLoaded();
            NukeSounds.engineLoaded();
        });
        ClientSounds.init();
        modBus.addListener(Fx::registerProviders);
        modBus.addListener(FxLayer::registerShaders);
        modBus.addListener(ua.zentix.incoming.client.aim.SpreadZone::registerShaders);
        modBus.addListener(FarModels::registerShaders);
        modBus.addListener(NukeRenderer::registerShaders);
        modBus.addListener((net.neoforged.neoforge.client.event.RegisterShadersEvent e) -> WaveFalls.load());
        modBus.addListener(IncomingClient::reloadListeners);
        modBus.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (RegisterClientReloadListenersEvent e) -> e.registerReloadListener(ua.zentix.incoming.client.matter.MatterGame::loaded));      // behind all others, which it would hold
        modBus.addListener(IncomingClient::blockColors);
        TerrainTiles.init(modBus);
        // Voxy (via Roxy) and its classes are available at client setup; LOD Server Support overwrites chunks the mod
        // sent to Voxy: detect this and request them again
        modBus.addListener((net.neoforged.fml.event.lifecycle.FMLClientSetupEvent e) -> {
            VoxyIngest.init();
            e.enqueueWork(ua.zentix.incoming.client.matter.MatterGame::share);
            e.enqueueWork(() -> ua.zentix.incoming.client.matter.MatterGame.MATTER.load());
            e.enqueueWork(FarLand::init);
            if (VoxyIngest.available() && net.neoforged.fml.ModList.get().isLoaded("lss")) LssVoxyWatch.subscribe();
        });

        // falls and the libraries' other running events in a Flashback replay: past or live as our own
        Running.through(told -> Replay.event(Replay.RUNNING, told));
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, IncomingClient::preTick);
        NeoForge.EVENT_BUS.addListener(IncomingClient::tick);
        NeoForge.EVENT_BUS.addListener(IncomingClient::entityTick);
        NeoForge.EVENT_BUS.addListener(CameraShake::apply);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, true, CameraShake::hands);
        NeoForge.EVENT_BUS.addListener(Designator::fov);
        NeoForge.EVENT_BUS.addListener(Designator::turn);
        NeoForge.EVENT_BUS.addListener(Designator::renderWorld);
        NeoForge.EVENT_BUS.addListener(Designator::hideHand);
        NeoForge.EVENT_BUS.addListener(IncomingClient::scroll);
        NeoForge.EVENT_BUS.addListener(MapScreen::heard);
        NeoForge.EVENT_BUS.addListener(BossBars::onBar);
        NeoForge.EVENT_BUS.addListener(IncomingClient::hideLayers);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, IncomingClient::liftMessage);
        NeoForge.EVENT_BUS.addListener(IncomingClient::messageDrawn);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.matter.Arrival::opening);
        NeoForge.EVENT_BUS.addListener(IncomingClient::login);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.hud.StyleHint::command);
        NeoForge.EVENT_BUS.addListener(IncomingClient::logout);
        NeoForge.EVENT_BUS.addListener(ClientNuclear::respawned);
        NeoForge.EVENT_BUS.addListener(ClientFlights::onJoin);
        NeoForge.EVENT_BUS.addListener(ClientFlights::onLeave);
        NeoForge.EVENT_BUS.addListener(ClientFlights::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(ScreenProjection::capture);
        NeoForge.EVENT_BUS.addListener(NukeRenderer::render);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> FlashSections.light());
        NeoForge.EVENT_BUS.addListener(IncomingClient::left);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> WaveFalls.frame(e.getPartialTick().getGameTimeDeltaPartialTick(true)));
        NeoForge.EVENT_BUS.addListener(WaveFalls::draw);
        ua.zentix.scene.Shadows.add((buffers, pose, view, eye) -> WaveFalls.shadows(pose.pose(), eye));
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.FlashMarksMesh::onSection);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.FlashMarksClient::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.FlashMarksClient::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(FxLayer::render);
        NeoForge.EVENT_BUS.addListener(FxLayer::debugText);
        NeoForge.EVENT_BUS.addListener(NukeRenderer::renderRain);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.NukeLight::begin);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, ua.zentix.incoming.client.nuclear.NukeLight::frame);
        NeoForge.EVENT_BUS.addListener(NukeSky::fogColor);
        NeoForge.EVENT_BUS.addListener(NukeSky::fog);
        NeoForge.EVENT_BUS.addListener(AnimalSilence::onPlay);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ua.zentix.incoming.client.nuclear.FlashSounds::music);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.FrightPose::drawn);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::angles);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::fov);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::movement);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::hideHand);
        NeoForge.EVENT_BUS.addListener(ProjectileCamera::click);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, ua.zentix.incoming.client.nuclear.EyeShieldHand::draw);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ua.zentix.incoming.client.nuclear.EyeLids::glare);
        // after the glare, which lies behind the arm
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ua.zentix.incoming.client.nuclear.EyeShieldHand::late);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ua.zentix.incoming.client.nuclear.EyeShieldPose::before);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.client.nuclear.EyeShieldPose::after);
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true, ua.zentix.incoming.client.nuclear.EyeShields::pressed);

        ClientHooks.set(new Hooks());
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        // model from the client spec: the same one draws the distant projectile (FarModels)
        e.registerEntityRenderer(ModEntities.DRONE.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.DRONE.airframe()));
        e.registerEntityRenderer(ModEntities.SHAHED_238.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.SHAHED_238.airframe()));
        e.registerEntityRenderer(ModEntities.CRUISE_MISSILE.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.MISSILE.airframe()));
        e.registerEntityRenderer(ModEntities.KH_101.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.KH_101.airframe()));
        e.registerEntityRenderer(ModEntities.ROCKET.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.ROCKET.airframe()));
        e.registerEntityRenderer(ModEntities.LOITER.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.LOITER.airframe()));
        e.registerEntityRenderer(ModEntities.BOMBER.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.BUNKER.airframe()));
        e.registerEntityRenderer(ModEntities.BUNKER_BUSTER.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.BUNKER.airframe(true)));
        e.registerEntityRenderer(ModEntities.ICBM.get(), ctx -> new StrikeProjectileRenderer<>(ctx, ClientWeaponSpec.NUKE.airframe()));
        e.registerEntityRenderer(ModEntities.DEBRIS.get(), DebrisRenderer::new);
        e.registerEntityRenderer(ModEntities.WRECK.get(), DebrisRenderer::new);
        e.registerEntityRenderer(ModEntities.SURFACE_DAMAGE.get(), ua.zentix.incoming.client.render.SurfaceDamageRenderer::new);
        e.registerEntityRenderer(ModEntities.LAUNCHER.get(), LauncherRenderer::new);
        e.registerEntityRenderer(ModEntities.SPENT_BOOSTER.get(), SpentBoosterRenderer::new);
        e.registerEntityRenderer(ModEntities.INTERCEPTOR.get(), InterceptorRenderer::new);
        e.registerBlockEntityRenderer(ModBlockEntities.FIXED_LAUNCHER.get(), FixedLauncherRenderer::new);
        e.registerBlockEntityRenderer(ModBlockEntities.SAM.get(), SamRenderer::new);
    }

    /**
     * Unpowered lamps (blackout twins) use the same textures, dimmed: they look unlit by day.
     * Tint applies only to models with {@code tintindex} (glowstone, lanterns, end rods…).
     */
    private static void blockColors(RegisterColorHandlersEvent.Block e) {
        e.register((state, level, pos, tint) -> UNLIT_TINT, ModBlocks.UNLIT.stream().map(p -> p.unlit().get()).toArray(Block[]::new));
    }

    /** The effects-layer atlas reloads on every resource reload. */
    private static void reloadListeners(RegisterClientReloadListenersEvent e) {
        e.registerReloadListener(FxAtlas.INSTANCE);
        e.registerReloadListener(ua.zentix.incoming.client.nuclear.NukeBallSurface.INSTANCE);
        e.registerReloadListener(Concussion.RELOAD);
        e.registerReloadListener(NukeFlash.RELOAD);
    }

    private static void keys(RegisterKeyMappingsEvent e) {
        e.register(Keys.FIRE);
        e.register(Keys.MENU);
        e.register(Keys.MAP);
        e.register(Keys.CAMERA);
        e.register(Keys.SECOND_KEY);
    }

    private static void layers(RegisterGuiLayersEvent e) {
        // concussion below the flash: blurs the frame and camera overlays, with the white flash screen above
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, Incoming.id("concussion"), Concussion::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, Incoming.id("flash"), Flash::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, Incoming.id("nuke_flash"), NukeFlash::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, Incoming.id("eyelids"), ua.zentix.incoming.client.nuclear.EyeLids::render);
        e.registerAbove(VanillaGuiLayers.CROSSHAIR, Incoming.id("scope"), Designator::renderHud);
        e.registerAbove(VanillaGuiLayers.AIR_LEVEL, Incoming.id("scope_bars"), (g, delta) -> Designator.barsDrawn());
        e.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR, Incoming.id("strikes"), StrikesHud::render);
        e.registerBelow(VanillaGuiLayers.CROSSHAIR, Incoming.id("projectile_camera"), ProjectileCamera::render);
        e.registerAbove(VanillaGuiLayers.HOTBAR, Incoming.id("geiger"), Geiger::render);
        e.registerAbove(VanillaGuiLayers.SCOREBOARD_SIDEBAR, Incoming.id("radar_scope"), RadarScope::render);
    }

    /** Projectile engines (plume, trail, launch cloud), burning debris and booster smoke: after the entity's client-world tick. */
    private static void entityTick(EntityTickEvent.Post e) {
        Entity entity = e.getEntity();
        if (!entity.level().isClientSide) return;
        if (entity instanceof StrikeProjectile p) Exhaust.tick(p);
        else if (entity instanceof DebrisEntity d) Exhaust.debris(d);
        else if (entity instanceof SpentBoosterEntity b) Exhaust.spent(b);
        else if (entity instanceof InterceptorEntity i) Exhaust.interceptor(i);
    }

    /**
     * The player leaves the world. The game draws one frame more between letting a world go and taking the next ({@code Minecraft.setLevel}), and what worked on the
     * old one in it was a sign of life: Flywheel, which had let the world go too, took it back for good, some 35 MB a time.
     */
    private static void left(net.neoforged.neoforge.event.level.LevelEvent.Unload e) {
        if (e.getLevel() != Minecraft.getInstance().level) return;
        FlashSections.left();
        WaveFalls.clear();
    }

    private static void preTick(ClientTickEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        // conventional effects run on the level's tick: paused, /tick freeze and a paused replay hold them (ClientTicks)
        ClientTicks.pre(mc);
        if (ClientTicks.runs()) ua.zentix.incoming.client.fx.BlastTime.advance();
    }

    private static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        ua.zentix.incoming.client.matter.MatterGame.tick(mc.level);
        if (mc.level == null) return;
        while (Keys.MENU.consumeClick()) mc.setScreen(new MapScreen());
        while (Keys.MAP.consumeClick()) mc.setScreen(new MapScreen());
        while (Keys.FIRE.consumeClick()) Designator.fire();
        while (Keys.CAMERA.consumeClick()) ProjectileCamera.cycle();
        while (Keys.SECOND_KEY.consumeClick()) PacketDistributor.sendToServer(new C2S.NuclearKey());
        Replay.tick();
        // flash traces update while paused too: replay can seek while paused
        ua.zentix.incoming.client.nuclear.FlashMarksClient.tick();
        VoxyIngest.tick();
        FarLand.tick(mc.level);
        // runs while paused too: a pausing screen can be the one a hint teaches; it counts its time only unpaused
        ua.zentix.incoming.client.hud.FirstUseHints.tick(mc);
        if (mc.isPaused()) return;
        Designator.tick();
        ClientFlights.tick();
        TerrainTiles.tick();
        ProjectileCamera.tick();
        FlightTracks.tick();
        ClientSounds.tick();
        FarRenderer.tick();
        FxLayer.tick();
        // the conventional strike's moving picture (smoke, crater fire, particles, blast timelines, ground shake) stands
        // still while the level does not run
        boolean runs = ClientTicks.runs();
        if (runs) {
            ua.zentix.incoming.client.fx.smoke.SmokeClock.tick();
            ua.zentix.incoming.client.fx.smoke.ThinSmoke.tick();
        }
        // local-chunk fire in the nuke's burning city supplies its roar; smoke from crater fuel and substation oil
        Vec3 fireEye = mc.gameRenderer.getMainCamera().getPosition();
        ua.zentix.incoming.client.fx.FireWatch.tick(mc.level, (int) Math.floor(fireEye.x) >> 4, (int) Math.floor(fireEye.z) >> 4,
                mc.options.getEffectiveRenderDistance());
        ua.zentix.incoming.client.fx.FireSmoke.tick(mc.level, runs);
        // particles tick after the world, like the vanilla engine
        if (runs) {
            ua.zentix.incoming.client.far.FarFlares.tick();
            FxPool.INSTANCE.tick(mc.level);
            Fragments.tick();
            Effects.tick();
        }
        CameraShake.tick(CameraShake.standing(mc.player), runs);
        Flash.tick();
        Concussion.tick();
        Alerts.tick();
        RadarScope.tick();
        StrikesHud.tick();
        ClientNuclear.tick();
        ua.zentix.incoming.client.nuclear.FrightPose.tick();
        BossBars.tick();
        ua.zentix.incoming.client.hud.StyleHint.tick(mc);
    }

    /**
     * Flashback replay seek: explosions, shake, sounds and projectile tracks from before seeking belong to another
     * recording position; nuclear detonations retain their age ({@link ClientNuclear#rewound}).
     */
    private static void rewound() {
        ua.zentix.scene.view.FxViews.clear();
        ClientSounds.reset();
        FlightTracks.reset();
        FarRenderer.reset();
        ua.zentix.incoming.client.fx.smoke.ThinSmoke.reset();
        ua.zentix.incoming.client.matter.MatterGame.reset();
        ua.zentix.incoming.client.fx.FireSmoke.reset();
        FxPool.INSTANCE.clear();
        Effects.clear();
        CameraShake.reset();
        Flash.reset();
        Concussion.reset();
        Alerts.reset();
        ClientNuclear.rewound();
        ua.zentix.incoming.client.nuclear.FrightPose.rewound();
        // conventional clouds and crater smoke at the new position's ages, from the last list read
        ClientStrikeClouds.rewound();
        ClientStall.reset();
    }

    /** Mouse wheel in binoculars selects a weapon instead of a hotbar slot. */
    private static void scroll(InputEvent.MouseScrollingEvent e) {
        if (Designator.isScoping() && e.getScrollDeltaY() != 0) {
            Designator.scroll(e.getScrollDeltaY());
            e.setCanceled(true);
        }
    }

    /** What belongs to the body at home: not shown while a weapon's camera is watched. */
    private static final java.util.Set<net.minecraft.resources.ResourceLocation> BODY = java.util.Set.of(VanillaGuiLayers.CROSSHAIR, VanillaGuiLayers.HOTBAR, VanillaGuiLayers.EXPERIENCE_BAR,
            VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.SELECTED_ITEM_NAME, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL);

    /** Binoculars have their own crosshair and weapons in place of the hotbar. */
    private static void hideLayers(RenderGuiLayerEvent.Pre e) {
        if (Designator.covers(e.getName()) || ProjectileCamera.isActive() && BODY.contains(e.getName())) e.setCanceled(true);
    }

    /** The line over the hotbar while its layer is drawn: moved off the binoculars' own words. Last, so that a layer another mod cancels is not moved. */
    private static void liftMessage(RenderGuiLayerEvent.Pre e) {
        if (!e.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE)) return;
        e.getGuiGraphics().pose().pushPose();
        e.getGuiGraphics().pose().translate(0, -Designator.messageLift(), 0);
    }

    private static void messageDrawn(RenderGuiLayerEvent.Post e) {
        if (e.getName().equals(VanillaGuiLayers.OVERLAY_MESSAGE)) e.getGuiGraphics().pose().popPose();
    }

    /**
     * Request the background volume noise at world entry as well as resource load (~one second on one core, once per game launch):
     * the fireball is the mushroom volume from the first instant; without launch warning ({@code /incoming nuke now}),
     * it would otherwise have no body for its first second. Also once per launch, warm what detonation builds on the frame
     * thread ({@link ClientNuclear#warm}: dust wall, pall and its ground, mushroom, haze) and what an ordinary strike does.
     */
    private static void login(ClientPlayerNetworkEvent.LoggingIn e) {
        VoxyIngest.login();
        RuinsAhead.login();
        if (!nukeWarmed) {
            nukeWarmed = true;
            net.minecraft.Util.backgroundExecutor().execute(ClientNuclear::warm);
            net.minecraft.Util.backgroundExecutor().execute(ua.zentix.incoming.client.matter.MatterGame::warm);
            net.minecraft.Util.backgroundExecutor().execute(StrikeWarm::run);
        }
    }

    /** Detonation warmed ({@link #login}). */
    private static boolean nukeWarmed;

    private static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        resetSession();
    }

    /** Everything the client holds about the world: sounds, tracks, effects, the nuke, map; world exit (and devtest effects sandbox). */
    public static void resetSession() {
        ua.zentix.scene.view.FxViews.clear();
        ClientStall.reset();
        VoxyIngest.reset();
        ua.zentix.incoming.client.fx.BlastTime.reset();
        ClientSounds.reset();
        FlightTracks.logout();
        FarRenderer.reset();
        ua.zentix.incoming.client.fx.smoke.ThinSmoke.reset();
        ua.zentix.incoming.client.matter.MatterGame.reset();
        ua.zentix.incoming.client.fx.FireSmoke.reset();
        ClientStrikeClouds.reset();
        FxPool.INSTANCE.clear();
        FxLayer.reset();
        Fragments.reset();
        Effects.clear();
        CameraShake.reset();
        Flash.reset();
        Concussion.reset();
        Alerts.reset();
        ProjectileCamera.reset();
        ClientFlights.reset();
        BossBars.reset();
        Designator.reset();
        NuclearHold.forget();
        RadarScope.reset();
        ClientNuclear.reset();
        FlashSections.reset();
        ua.zentix.incoming.client.nuclear.FrightPose.reset();
        ua.zentix.incoming.client.nuclear.FlashMarksClient.reset();
        MapTarget.reset();
        MapPlayers.reset();
        MapScreen.reset();
        TerrainTiles.reset();
        FarLand.reset();
        Replay.reset();
    }

    /**
     * Server packets. One-shot events (explosion, shake, siren, sound) from Flashback replay seeking are in the past and absent
     * ({@link Replay#event}); state (own projectiles, the nuke, radiation) is always accepted, distant tracks only when live.
     */
    private static final class Hooks implements ClientHooks {
        /**
         * The mod renders and sounds impacts itself ({@code blast_effects}); when disabled, another explosion mod shows them (from
         * the server explosion with the projectile as source), without our impact visuals, sound, wave or jolt: neither explosion,
         * crater fuel (smoke, light, roar; block fire belongs to the world), nor bunker-buster bomb (ground impact, jolt,
         * gas vent, collapse). Air-defense bursts and the nuke always retain their effects.
         */
        private static boolean ownBlasts() {
            return IncomingConfig.CLIENT.blastEffects.get();
        }

        @Override
        public void blast(S2C.Blast p) {
            Replay.event("blast", live -> {
                if (!live) return;
                // known at once, or the server's list, which comes with it, would build its cloud a second time
                ClientStrikeClouds.live(p);
                Runnable show = () -> {
                    if (ownBlasts()) BlastEffects.blast(p);
                };
                p.projectile().ifPresentOrElse(id -> FlightTracks.landed(id, p.pos(), show), show);
            });
        }

        @Override
        public void bunkerImpact(S2C.BunkerImpact p) {
            Replay.event("bunker", live -> {
                if (!live) return;
                if (ownBlasts()) BlastEffects.bunkerImpact(p);
                ClientStrikeClouds.live(p);
            });
        }

        @Override
        public void vent(S2C.Vent p) {
            Replay.event("vent", live -> {
                if (!live) return;
                if (ownBlasts()) BlastEffects.vent(p);
                ClientStrikeClouds.live(p);
            });
        }

        @Override
        public void fuelFire(S2C.FuelFire p) {
            Replay.event("fuel", live -> {
                // the lit crater extends its strike's show for the hearing it harmed
                if (live && !p.cells().isEmpty()) ua.zentix.incoming.client.nuclear.Deafness.fuel(p.blastTick(), p.cells().getFirst().getX() + 0.5,
                        p.cells().getFirst().getZ() + 0.5, ua.zentix.incoming.warhead.StrikeShow.fuelTicks(
                                ua.zentix.incoming.strike.WeaponType.byId(p.weapon()).spec(), p.cells().size()));
                if (live && ownBlasts()) BlastEffects.fuelFire(p);
            });
        }

        /**
         * Conventional strikes still in the air: a state, applied live or past, after a seek's reset (the replay marker
         * runs the reset before it hands over the events read in the seek).
         */
        @Override
        public void strikeClouds(S2C.StrikeClouds p) {
            Replay.event("strike_clouds", live -> ClientStrikeClouds.sync(p));
        }

        @Override
        public void collapse(S2C.Collapse p) {
            Replay.event("collapse", live -> {
                if (!live) return;
                if (ownBlasts()) BlastEffects.collapse(p);
                ClientStrikeClouds.live(p);
            });
        }

        /** Conventional glass and landing debris: a one-shot sound source for the strike clatter ({@link StrikeClatter}). */
        @Override
        public void clatter(S2C.Clatter p) {
            Replay.event("clatter", live -> {
                if (live && ownBlasts()) StrikeClatter.add(p);
            });
        }

        /**
         * Ground jolt: for a ground-wave source (bomb ground impact, underground explosion), arrival and strength are at this
         * player's feet ({@link ua.zentix.incoming.client.fx.GroundShake}); old packets without a source (old Flashback
         * replay recordings) shake and rumble immediately.
         */
        @Override
        public void quake(S2C.Quake p) {
            Replay.event("quake", live -> {
                if (!live || !ownBlasts()) return;
                if (p.source().isPresent()) {
                    S2C.Quake.Ground g = p.source().get();
                    ua.zentix.incoming.client.fx.GroundShake.schedule(g.pos(), g.model(), g.gameTime(), g.gameTime() ^ Double.doubleToLongBits(g.pos().x + g.pos().z));
                    return;
                }
                CameraShake.quake(p.ticks());
                if (p.rumble()) BlastSounds.quake();
            });
        }

        @Override
        public void siren(S2C.Siren p) {
            Replay.event("siren", live -> {
                if (live) Alerts.siren(p);
            });
        }

        @Override
        public void salvoStatus(S2C.SalvoStatus p) {
            Alerts.salvo(p);
        }

        @Override
        public void nuclearReview(S2C.NuclearReview p) {
            if (Replay.active()) return;
            NuclearHold.answered(p);
        }

        @Override
        public void secondKey(S2C.SecondKey p) {
            if (!Replay.active()) BossBars.secondKey(p);
        }

        @Override
        public void openRemote() {
            // the recorded player opened the remote, not the replay viewer
            if (!Replay.active()) Minecraft.getInstance().setScreen(new MapScreen());
        }

        @Override
        public void cleared(S2C.Cleared p) {
            Player me = Minecraft.getInstance().player;
            if (p.owner().isEmpty()) Alerts.reset();
            else if (me != null && p.owner().get().equals(me.getUUID())) Alerts.salvoCancelled();
            if (p.nuclear()) {
                ClientSounds.reset();
                FlightTracks.reset();
                ProjectileCamera.reset();
                NuclearHold.abort();
            } else {
                // ordinary cancel: nuclear projectiles keep flying; their sound, camera and ICBM launch remain
                ClientSounds.cancelled(p.projectiles());
                FlightTracks.cancelled(p.projectiles());
                ProjectileCamera.cancelled(p.projectiles());
            }
        }

        @Override
        public void nukeCancelled(S2C.NukeCancelled p) {
            // a state change, not a one-shot: replayed on a seek it only removes warnings already gone
            Replay.event("nuke_cancelled", live -> ClientNuclear.cancelled(p));
            RuinsAhead.cancelled(p.strikes());
            WaveFalls.cancelled(p.strikes());
        }

        @Override
        public void burnAhead(S2C.BurnAhead p) {
            BurntAhead.accept(p);
        }

        @Override
        public void ruinAhead(S2C.RuinAhead p) {
            RuinsAhead.accept(p);
            WaveFalls.accept(p);
        }

        @Override
        public void nukeApproach(S2C.NukeApproach p) {
            // Keep snapshot order with burst events and apply it after the replay seek reset.
            Replay.event("nuke_approach", live -> ClientNuclear.approach(p));
        }

        @Override
        public void nukeWarning(S2C.NukeWarning p) {
            Replay.event("warning", live -> ClientNuclear.warning(p, live));
        }

        @Override
        public void nukeDetonation(S2C.NukeDetonation p) {
            Replay.event("nuke", live -> ClientNuclear.detonation(p, live));
            int strike = p.strikeId() < 0 ? S2C.RuinAhead.sudden(p.detonation().id()) : p.strikeId();
            RuinsAhead.burst(strike, p.detonation());
            WaveFalls.burst(strike, p.detonation());
            FlashSections.burst(p.detonation());
        }

        @Override
        public void flashDone(S2C.FlashDone p) {
            FlashSections.done(p.detonation(), p.all());
        }

        @Override
        public void nukeDebris(S2C.NukeDebris p) {
            Replay.event("nuke_debris", live -> ClientNuclear.debris(p, live));
        }

        @Override
        public Runnable flashBurnt(S2C.FlashBurnt p) {
            return FlashBurn.receive(p);
        }

        @Override
        public Runnable nukeFlashMarks(S2C.NukeFlashMarks p) {
            // chunk state: always accepted, including during seeking (the layer appears when the clock reaches the flash)
            return ua.zentix.incoming.client.nuclear.FlashMarksClient.receive(p);
        }

        @Override
        public void mobFright(S2C.MobFright p) {
            ua.zentix.incoming.client.nuclear.FrightPose.told(p);
        }

        @Override
        public void nukeSync(S2C.NukeSync p) {
            ClientNuclear.sync(p);
            // the whole state anew (join, respawn, an operator's clear): chunks may have come and gone unseen, the server sends their ruins again
            RuinsAhead.again();
            WaveFalls.synced(p.detonations());
        }

        @Override
        public void nukeClock(S2C.NukeClock p) {
            ClientNuclear.clock(p);
        }

        @Override
        public void nukeTick(S2C.NukeTick p) {
            // keep order with burst packets and apply after a replay seek's reset, like the approach snapshot
            Replay.event("nuke_tick", live -> ClientNuclear.anchor(p));
        }

        @Override
        public void radiation(S2C.Radiation p) {
            ClientNuclear.radiation(p);
        }

        @Override
        public void ear(S2C.Ear p) {
            // the player's own ear, not an event: also accepted during replay seeking
            ua.zentix.incoming.client.nuclear.Deafness.restore(p.state());
        }

        @Override
        public void retinaScars(S2C.RetinaScars p) {
            // eye state, not an event: also accepted during replay seeking
            NukeFlash.scars(p.scars());
        }

        @Override
        public void flights(S2C.Flights p) {
            ClientFlights.update(p);
        }

        @Override
        public ua.zentix.incoming.entity.ArrivalQueue.Way drawnFlight(java.util.UUID id, Vec3 at, float yRot, float xRot, Vec3 step) {
            double[] is = new double[3];
            return ua.zentix.incoming.client.far.FarFlightView.drawnAt(id, 1, is) ? FlightTracks.way(id, at, yRot, xRot, step, new Vec3(is[0], is[1], is[2])) : null;
        }

        @Override
        public float drawnBank(java.util.UUID id) {
            return ua.zentix.incoming.client.far.FarFlightView.drawnBank(id, 1);
        }

        @Override
        public void farFlights(S2C.FarFlights p) {
            // seek packets would arrive all at once as one tick's track points
            Replay.event("far", live -> {
                if (live) FlightTracks.received(p);
            });
        }

        @Override
        public void mapPlayers(S2C.MapPlayers p) {
            MapPlayers.received(p);
        }

        @Override
        public void gridFailure(S2C.GridFailure p) {
            Replay.event("grid", live -> {
                if (live) GridEffects.failure(p);
            });
        }

        /** A state, but a recording's snapshot keeps only the last substation's: the others' oil starts anew near the camera. */
        @Override
        public void substationFire(S2C.SubstationFire p) {
            Replay.event("substation", live -> {
                var level = Minecraft.getInstance().level;
                if (level != null) ua.zentix.incoming.client.fx.FireSmoke.substation(level, p.pos(), p.age() / 20.0);
            });
        }

        @Override
        public void gridDistrict(S2C.GridDistrict p) {
            Replay.event("district", live -> {
                if (live) GridEffects.district(p);
            });
        }

        @Override
        public void substation(net.minecraft.core.BlockPos pos, boolean powered, boolean spark, float pitch) {
            GridEffects.substation(pos, powered, spark, pitch);
        }

        @Override
        public void intercept(S2C.Intercept p) {
            Replay.event("intercept", live -> {
                if (!live) return;
                ClientStrikeClouds.live(p);
                FlightTracks.intercepted(p.target().orElse(null), p.pos(), () -> BlastEffects.intercept(p));
            });
        }

        @Override
        public void voxyChunk(S2C.VoxyChunk p) {
            VoxyIngest.accept(p);
        }

        @Override
        public void chunksStand(S2C.ChunksStand p) {
            RuinsAhead.stand(p.chunks());
        }

        @Override
        public void chunksSent(S2C.ChunksSent p, net.neoforged.neoforge.network.handling.IPayloadContext context) {
            if (!Replay.active()) context.reply(new C2S.ChunksReceived(p.id()));
        }

        @Override
        public void lodBatchFinished(S2C.LodBatchFinished p, net.neoforged.neoforge.network.handling.IPayloadContext context) {
            ClientLodBatches.finish(p, context);
        }

        @Override
        public void radarScope(S2C.RadarScope p) {
            // the screen is current state: absent during replay seeking
            Replay.event("radar", live -> {
                if (live) RadarScope.received(p);
            });
        }

        @Override
        public void replayTick(S2C.ReplayTick p) {
            Replay.marker(p.place(), p.seeking(), p.world(), ClientNuclear::seekStarted, () -> {
                if (Minecraft.getInstance().level != null) Running.anew(Minecraft.getInstance().level);
            }, IncomingClient::rewound);
        }
    }
}
