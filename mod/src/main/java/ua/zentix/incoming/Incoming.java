package ua.zentix.incoming;

import com.mojang.logging.LogUtils;
import net.minecraft.Util;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.slf4j.Logger;
import ua.zentix.incoming.command.IncomingCommand;
import ua.zentix.incoming.compat.DhChunks;
import ua.zentix.incoming.compat.DhUpdates;
import ua.zentix.incoming.compat.FlashbackReplay;
import ua.zentix.incoming.defense.DefenseWorld;
import ua.zentix.incoming.defense.SamBlockEntity;
import ua.zentix.incoming.grid.Blackouts;
import ua.zentix.incoming.grid.ChunkSaves;
import ua.zentix.incoming.launcher.FixedLauncherBlockEntity;
import ua.zentix.incoming.legacy.LegacyMigration;
import ua.zentix.incoming.legacy.OldNamespace;
import ua.zentix.incoming.net.IncomingNetwork;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.radiation.RadiationTicker;
import ua.zentix.incoming.nuclear.world.BlockResponse;
import ua.zentix.incoming.nuclear.world.FarLods;
import ua.zentix.incoming.progress.Progress;
import ua.zentix.incoming.registry.ModAttachments;
import ua.zentix.incoming.registry.ModBlockEntities;
import ua.zentix.incoming.registry.ModBlocks;
import ua.zentix.incoming.registry.ModCreativeTabs;
import ua.zentix.incoming.registry.ModDataComponents;
import ua.zentix.incoming.registry.ModEffects;
import ua.zentix.incoming.registry.ModEntities;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.registry.ModParticles;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.strike.ArrivalTickets;
import ua.zentix.incoming.strike.FarFlights;
import ua.zentix.incoming.strike.FlightStatus;
import ua.zentix.incoming.strike.NuclearKeys;
import ua.zentix.incoming.strike.PickHints;
import ua.zentix.incoming.strike.StrikeWorld;
import ua.zentix.incoming.target.Sides;
import ua.zentix.incoming.target.Sightings;
import ua.zentix.incoming.warhead.CraterFalls;
import ua.zentix.incoming.work.StallWatch;
import ua.zentix.incoming.work.WorkScheduler;

import java.util.List;

/**
 * Incoming: cinematic strikes — kamikaze drone, cruise missile, B-2 with a bunker buster, salvos, nuclear-warhead ICBM;
 * defense against them — a SAM with radar.
 * Only registrations here; game logic is in strike/entity/warhead, client logic in client.
 */
@Mod(Incoming.MOD_ID)
public final class Incoming {
    public static final String MOD_ID = "incoming";
    /**
     * Projectile-camera key name: server hints refer to it through {@code Component.keybind}, and the client
     * shows the player's assigned key rather than a hardcoded letter.
     */
    public static final String CAMERA_KEY = "key.incoming.camera";
    public static final Logger LOG = LogUtils.getLogger();

    public Incoming(IEventBus modBus, ModContainer container) {
        for (DeferredRegister<?> register : List.of(ModBlocks.REGISTER, ModBlockEntities.REGISTER, ModEntities.REGISTER,
                ModItems.REGISTER, ModSounds.REGISTER, ModParticles.REGISTER, ModDataComponents.REGISTER,
                ModCreativeTabs.REGISTER, ModEffects.REGISTER, ModAttachments.REGISTER, ua.zentix.incoming.registry.ModActivities.REGISTER)) {
            OldNamespace.alias(register);
            register.register(modBus);
        }

        OldNamespace.adoptSettings(net.neoforged.fml.loading.FMLPaths.CONFIGDIR.get());
        container.registerConfig(ModConfig.Type.SERVER, new ServerConfigMigration(IncomingConfig.SERVER_SPEC));
        container.registerConfig(ModConfig.Type.CLIENT, new ClientConfigMigration(IncomingConfig.CLIENT_SPEC));
        // Nuclear pressure table (~25 ms): background load, not on the game/server thread at the first detonation.
        Util.backgroundExecutor().execute(HobBlast::warm);

        modBus.addListener(IncomingNetwork::register);
        modBus.addListener(ua.zentix.incoming.command.RuleCommand::onConfigReload);
        modBus.addListener(ua.zentix.incoming.registry.ModDataMaps::register);
        // Mekanism's worn radiation shielding: the compat class names Mekanism's API, so it loads only with Mekanism
        if (ModList.get().isLoaded("mekanism")) ua.zentix.incoming.compat.mekanism.MekanismShielding.install();
        // CC:Tweaked peripherals of the launcher and the SAM: the compat package names CC:Tweaked's API, so it loads only
        // with CC:Tweaked (Jade finds its overlay plugin by its own annotation scan; nothing here names it)
        if (ModList.get().isLoaded("computercraft")) modBus.addListener(ua.zentix.incoming.compat.computercraft.Peripherals::register);
        // Create Display Link sources of the SAM and the launcher: the compat package names Create's API, so it loads only
        // with Create
        if (ModList.get().isLoaded("create")) ua.zentix.incoming.compat.create.DisplaySources.install(modBus);
        // Sides (target.Sides, api.SideResolveEvent): the vanilla team answers first, then FTB Teams, then Open Parties and
        // Claims; each bridge names its mod's API, so it loads only with that mod
        NeoForge.EVENT_BUS.addListener(Sides.PRIORITY, Sides::answerTeam);
        if (ModList.get().isLoaded("ftbteams")) ua.zentix.incoming.compat.ftbteams.FtbTeamsSides.install();
        if (ModList.get().isLoaded("openpartiesandclaims")) ua.zentix.incoming.compat.opac.OpacSides.install();
        // what falls and burns goes into the server's block log: the bridge names Neo-Ledger's API, so it loads only with it
        if (ModList.get().isLoaded("ledger")) try {
            ua.zentix.incoming.compat.ledger.LedgerLog.install();
        } catch (LinkageError e) {
            LOG.warn("This Neo-Ledger has another API, its log stays without our block changes", e);
        }
        NeoForge.EVENT_BUS.addListener(Sides::onLogin);
        NeoForge.EVENT_BUS.addListener(Sides::onLogout);
        modBus.addListener(SamBlockEntity::registerCapabilities);
        modBus.addListener(FixedLauncherBlockEntity::registerCapabilities);
        // advancements and statistics (progress.Progress): no legacy ids to alias
        Progress.register(modBus);

        ua.zentix.incoming.warhead.StrikeWiring.register();
        NeoForge.EVENT_BUS.addListener(IncomingCommand::register);
        ua.zentix.base.api.CleanAir.command();
        ua.zentix.world.WorldLaws.command();
        ua.zentix.fire.Fires.command();
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.util.SignalEdge::onLevelTick);
        NeoForge.EVENT_BUS.addListener(Progress::onReleased);
        NeoForge.EVENT_BUS.addListener(Progress::onEnded);
        NeoForge.EVENT_BUS.addListener(Progress::onRelit);
        NeoForge.EVENT_BUS.addListener(Progress::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(Progress::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Progress::onDeath);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.Authority::onGatherNodes);
        NeoForge.EVENT_BUS.addListener(StrikeWorld::onLevelTick);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StrikeWorld::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.warhead.SurfaceDamage::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.grid.Substations::onChunkSent);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.StrikeClouds::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.warhead.SurfaceDamage::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.warhead.SurfaceDamage::onPlace);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.warhead.SurfaceDamage::onBreak);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.nuclear.world.RuinPlan::onBreak);
        NeoForge.EVENT_BUS.addListener(Sightings::onLevelTick);
        // After StrikeWorld: outside-world projectiles have moved this tick; the interceptor follows their new positions.
        NeoForge.EVENT_BUS.addListener(DefenseWorld::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.util.TerrainSurvey::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.util.TerrainSurvey::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.util.TerrainSurvey::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(StrikeWorld::onServerStopping);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> ua.zentix.incoming.nuclear.world.NuclearWorld.onServerStopping(e.getServer()));
        // the libraries, loaded before us, have finished their charges and falls by now
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.work.BlockLighting::onStopping);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StrikeWorld::areasOnStopping);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.work.BlockLighting::onWorld);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.work.BlockLighting::onLoad);
        // After the mod releases its tickets and work: finish generation started before exit (otherwise the unload loop hangs).
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.util.StopDrain::onServerStopping);
        ua.zentix.incoming.nuclear.world.NukeFires.register();
        // what the libraries change: light at the edge of what is loaded is saved, far terrain redraws
        ua.zentix.base.api.BlockWriter.watch((level, places) -> {
            var chunks = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
            for (var p : places) chunks.add(net.minecraft.world.level.ChunkPos.asLong(p));
            long at = level.getGameTime() + ua.zentix.incoming.compat.DhUpdates.SETTLE;
            chunks.forEach(c -> {
                var chunk = new net.minecraft.world.level.ChunkPos(c);
                ua.zentix.incoming.work.BlockLighting.changed(level, chunk);
                ua.zentix.incoming.compat.DhUpdates.mark(level, chunk, at);
            });
        });
        // a chunk much of which has changed goes to the players as the nuke's ruins do: whole, after its light, as many as their client and their line take
        ua.zentix.base.api.BlockWriter.sends(ua.zentix.incoming.work.ChunkDelivery::changed);
        // flight and the blast wave are never jumped: a jump counted during a front waits for it to cross
        ua.zentix.base.api.WorldClock.holdJumpsWhile(ua.zentix.incoming.nuclear.NuclearStrikes::frontCrossing);
        // a held night seen by someone awake on waking: strikes born during the hold drop it
        ua.zentix.base.api.WorldClock.onHeldSeen((level, held) -> ua.zentix.incoming.nuclear.NuclearEvents.get(level).heldSeen(level, held));
        NeoForge.EVENT_BUS.addListener(FlightStatus::onServerTick);
        // Last: order and round events queued by this tick's impacts and nuclear work go out in it.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.strike.Orders::onServerTick);
        NeoForge.EVENT_BUS.addListener(FarFlights::onServerTick);
        NeoForge.EVENT_BUS.addListener(FarFlights::onStopTracking);
        NeoForge.EVENT_BUS.addListener(FlashbackReplay::onServerTick);
        NeoForge.EVENT_BUS.addListener(DhChunks::onServerStarting);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.FlightTickets::onServerStarted);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.AreaLoader::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.world.FlashRehearsal::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.world.FlashRehearsal::onServerStarted);
        NeoForge.EVENT_BUS.addListener(DhChunks::onServerStopped);
        NeoForge.EVENT_BUS.addListener(DhUpdates::onLevelTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.compat.VoxyLods::onServerTick);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.compat.VoxyLods::onLogout);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.compat.VoxyLods::onChunkSent);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent e) -> ua.zentix.incoming.compat.VoxyLods.onChangedWorld(e));
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent e) -> ua.zentix.incoming.compat.VoxyLods.onChangedWorld(e));
        NeoForge.EVENT_BUS.addListener(FarLods::onLevelTick);
        NeoForge.EVENT_BUS.addListener(PickHints::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onLogin);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ArrivalTickets::onDeath);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onClone);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onRespawn);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onLogout);
        NeoForge.EVENT_BUS.addListener(NuclearKeys::onLogout);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.strike.NuclearReview::onDeath);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onPlayerTick);
        NeoForge.EVENT_BUS.addListener(ArrivalTickets::onLevelTick);
        NeoForge.EVENT_BUS.addListener(OldNamespace::onServerAboutToStart);
        NeoForge.EVENT_BUS.addListener(LegacyMigration::onServerStarted);
        NeoForge.EVENT_BUS.addListener(LegacyMigration::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.legacy.FlashFire::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.legacy.FuelFire::onLevelTick);
        NeoForge.EVENT_BUS.addListener(CraterFalls::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.MobPanic::onJoin);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.nuclear.fright.Frights::onServerTick);

        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onEntityJoin);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onChunkSent);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.flash.FlashSync::onChunkSent);
        // The block has changed even if someone canceled neighbor notification.
        NeoForge.EVENT_BUS.addListener(EventPriority.NORMAL, true, net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent.class,
                ua.zentix.incoming.nuclear.flash.FlashSync::onNeighborNotify);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.flash.FlashSync::onLevelTick);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onLogin);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(NuclearStrikes::onRespawn);
        // After NuclearStrikes: the joiner's client has this world's clock (counted jumps) before the strike list.
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.StrikeClouds::onLogin);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.StrikeClouds::onChangeDimension);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.strike.StrikeClouds::onRespawn);
        NeoForge.EVENT_BUS.addListener(RadiationTicker::onHeal);
        NeoForge.EVENT_BUS.addListener(BlockResponse::onTagsUpdated);

        WorkScheduler.register();
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.work.ChunkDelivery::onLevelTickPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, WorkScheduler::onServerTickEnd);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ua.zentix.incoming.work.ChunkLoadPace::onTickStart);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.work.ChunkLoadPace::onTickEnd);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.work.ChunkLoadPace::onChunkData);
        NeoForge.EVENT_BUS.addListener(StallWatch::onTickPre);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, StallWatch::onTickPost);
        if (ua.zentix.incoming.nuclear.world.NukeDiag.ON) {
            // Run diagnostics (-Dincoming.nukeDiag=true): long-tick stacks; without the property, no listeners or thread.
            NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.world.NukeDiag::onTickPre);
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ua.zentix.incoming.nuclear.world.NukeDiag::onTickPost);
        }
        NeoForge.EVENT_BUS.addListener(Blackouts::onChunkLoad);
        NeoForge.EVENT_BUS.addListener(Blackouts::onChunkUnload);
        NeoForge.EVENT_BUS.addListener(Blackouts::onExplosion);
        // Last: other mods' handlers see and modify the explosion entity list before the mod takes it.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, Blackouts::onBlockPlaced);
        // First: other save listeners see the tag with twins already removed.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ChunkSaves::onSave);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.util.RegionFiles::onSave);
        NeoForge.EVENT_BUS.addListener(ua.zentix.incoming.nuclear.world.NuclearWorld::onChunkSave);
        NeoForge.EVENT_BUS.addListener(ChunkSaves::onLoad);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
    }
}
