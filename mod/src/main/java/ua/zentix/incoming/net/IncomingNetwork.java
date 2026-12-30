package ua.zentix.incoming.net;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import ua.zentix.incoming.strike.NuclearKeys;
import ua.zentix.incoming.strike.PickHints;
import ua.zentix.incoming.strike.ServerActions;

/**
 * Mod packets. Mod required for everyone, so channel is required. The channel version is the mod's exact version
 * (the usual NeoForge practice): a client whose Incoming version differs from the server's is refused at login, with
 * NeoForge's own screen naming both, instead of joining with other behaviour or crashing on a changed packet.
 */
public final class IncomingNetwork {
    private IncomingNetwork() {}

    /** This jar's Incoming version, from its mods.toml. */
    public static String version() {
        return net.neoforged.fml.ModList.get().getModContainerById(ua.zentix.incoming.Incoming.MOD_ID)
                .map(c -> c.getModInfo().getVersion().toString()).orElseThrow();
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        register(event, version());
    }

    static void register(RegisterPayloadHandlersEvent event, String version) {
        PayloadRegistrar r = event.registrar(version);

        r.playToClient(S2C.Blast.TYPE, S2C.Blast.CODEC, (p, ctx) -> ClientHooks.get().blast(p));
        r.playToClient(S2C.BunkerImpact.TYPE, S2C.BunkerImpact.CODEC, (p, ctx) -> ClientHooks.get().bunkerImpact(p));
        r.playToClient(S2C.Vent.TYPE, S2C.Vent.CODEC, (p, ctx) -> ClientHooks.get().vent(p));
        r.playToClient(S2C.Collapse.TYPE, S2C.Collapse.CODEC, (p, ctx) -> ClientHooks.get().collapse(p));
        r.playToClient(S2C.Clatter.TYPE, S2C.Clatter.CODEC, (p, ctx) -> ClientHooks.get().clatter(p));
        r.playToClient(S2C.FuelFire.TYPE, S2C.FuelFire.CODEC, (p, ctx) -> ClientHooks.get().fuelFire(p));
        r.playToClient(S2C.StrikeClouds.TYPE, S2C.StrikeClouds.CODEC, (p, ctx) -> ClientHooks.get().strikeClouds(p));
        r.playToClient(S2C.SubstationFire.TYPE, S2C.SubstationFire.CODEC, (p, ctx) -> ClientHooks.get().substationFire(p));
        r.playToClient(S2C.GridFailure.TYPE, S2C.GridFailure.CODEC, (p, ctx) -> ClientHooks.get().gridFailure(p));
        r.playToClient(S2C.GridDistrict.TYPE, S2C.GridDistrict.CODEC, (p, ctx) -> ClientHooks.get().gridDistrict(p));
        r.playToClient(S2C.Quake.TYPE, S2C.Quake.CODEC, (p, ctx) -> ClientHooks.get().quake(p));
        r.playToClient(S2C.Siren.TYPE, S2C.Siren.CODEC, (p, ctx) -> ClientHooks.get().siren(p));
        r.playToClient(S2C.SalvoStatus.TYPE, S2C.SalvoStatus.CODEC, (p, ctx) -> ClientHooks.get().salvoStatus(p));
        r.playToClient(S2C.Cleared.TYPE, S2C.Cleared.CODEC, (p, ctx) -> ClientHooks.get().cleared(p));
        r.playToClient(S2C.NukeApproach.TYPE, S2C.NukeApproach.CODEC, (p, ctx) -> ClientHooks.get().nukeApproach(p));
        r.playToClient(S2C.NukeWarning.TYPE, S2C.NukeWarning.CODEC, (p, ctx) -> ClientHooks.get().nukeWarning(p));
        r.playToClient(S2C.NukeDetonation.TYPE, S2C.NukeDetonation.CODEC, (p, ctx) -> ClientHooks.get().nukeDetonation(p));
        r.playToClient(S2C.NukeDebris.TYPE, S2C.NukeDebris.CODEC, (p, ctx) -> ClientHooks.get().nukeDebris(p));
        r.playToClient(S2C.MobFright.TYPE, S2C.MobFright.CODEC, (p, ctx) -> ClientHooks.get().mobFright(p));
        // Flashback recordings made with 3.14.0 to 3.15.x hold these two: registered and decoded, then dropped, so that
        // those recordings still play (replay.md). Nothing sends them.
        r.playToClient(S2C.NukeMaterialSources.TYPE, S2C.NukeMaterialSources.CODEC, (p, ctx) -> {});
        r.playToClient(S2C.NukeMaterial.TYPE, S2C.NukeMaterial.CODEC, (p, ctx) -> {});
        r.playToClient(S2C.NukeSync.TYPE, S2C.NukeSync.CODEC, (p, ctx) -> ClientHooks.get().nukeSync(p));
        r.playToClient(S2C.NukeClock.TYPE, S2C.NukeClock.CODEC, (p, ctx) -> ClientHooks.get().nukeClock(p));
        // Nothing sends it any more either, but recordings made up to 3.15.x need its value: the library has its own packet.
        r.playToClient(S2C.SeaLevel.TYPE, S2C.SeaLevel.CODEC, (p, ctx) -> ua.zentix.base.api.Sea.told(ctx.player().level(), p.y()));
        r.playToClient(S2C.NukeTick.TYPE, S2C.NukeTick.CODEC, (p, ctx) -> ClientHooks.get().nukeTick(p));
        r.playToClient(S2C.NukeCancelled.TYPE, S2C.NukeCancelled.CODEC, (p, ctx) -> ClientHooks.get().nukeCancelled(p));
        r.playToClient(S2C.Radiation.TYPE, S2C.Radiation.CODEC, (p, ctx) -> ClientHooks.get().radiation(p));
        r.playToClient(S2C.RetinaScars.TYPE, S2C.RetinaScars.CODEC, (p, ctx) -> ClientHooks.get().retinaScars(p));
        r.playToClient(S2C.Ear.TYPE, S2C.Ear.CODEC, (p, ctx) -> ClientHooks.get().ear(p));
        r.playToClient(S2C.Flights.TYPE, S2C.Flights.CODEC, (p, ctx) -> ClientHooks.get().flights(p));
        r.playToClient(S2C.FarFlights.TYPE, S2C.FarFlights.CODEC, (p, ctx) -> ClientHooks.get().farFlights(p));
        r.playToClient(S2C.MapPlayers.TYPE, S2C.MapPlayers.CODEC, (p, ctx) -> ClientHooks.get().mapPlayers(p));
        r.playToClient(S2C.OpenRemote.TYPE, S2C.OpenRemote.CODEC, (p, ctx) -> ClientHooks.get().openRemote());
        r.playToClient(S2C.ReplayTick.TYPE, S2C.ReplayTick.CODEC, (p, ctx) -> ClientHooks.get().replayTick(p));
        r.playToClient(S2C.Intercept.TYPE, S2C.Intercept.CODEC, (p, ctx) -> ClientHooks.get().intercept(p));
        r.playToClient(S2C.RadarScope.TYPE, S2C.RadarScope.CODEC, (p, ctx) -> ClientHooks.get().radarScope(p));

        r.playToClient(S2C.SecondKey.TYPE, S2C.SecondKey.CODEC, (p, ctx) -> ClientHooks.get().secondKey(p));
        r.playToClient(S2C.NuclearReview.TYPE, S2C.NuclearReview.CODEC, (p, ctx) -> ClientHooks.get().nuclearReview(p));
        r.playToServer(C2S.Ear.TYPE, C2S.Ear.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof net.minecraft.server.level.ServerPlayer player) ua.zentix.incoming.nuclear.radiation.Ears.told(player, p.state());
        });
        r.playToServer(C2S.ReviewNuclear.TYPE, C2S.ReviewNuclear.CODEC, ua.zentix.incoming.strike.NuclearReview::request);
        r.playToServer(C2S.NuclearAction.TYPE, C2S.NuclearAction.CODEC, ua.zentix.incoming.strike.NuclearReview::action);
        r.playToServer(C2S.Fire.TYPE, C2S.Fire.CODEC, ServerActions::fire);
        r.playToServer(C2S.SetLoadout.TYPE, C2S.SetLoadout.CODEC, ServerActions::setLoadout);
        r.playToServer(C2S.Clear.TYPE, C2S.Clear.CODEC, ServerActions::clear);
        r.playToServer(C2S.Retarget.TYPE, C2S.Retarget.CODEC, ServerActions::retarget);
        r.playToServer(C2S.CameraView.TYPE, C2S.CameraView.CODEC, ServerActions::cameraView);
        r.playToServer(C2S.MapPlayers.TYPE, C2S.MapPlayers.CODEC, ServerActions::mapPlayers);
        r.playToServer(C2S.Pick.TYPE, C2S.Pick.CODEC, PickHints::pick);
        r.playToServer(C2S.NuclearKey.TYPE, C2S.NuclearKey.CODEC, NuclearKeys::onKey);
        r.playToServer(C2S.LodMods.TYPE, C2S.LodMods.CODEC, ua.zentix.incoming.compat.VoxyLods::lodMods);
        r.playToServer(C2S.BuildsAhead.TYPE, C2S.BuildsAhead.CODEC, ua.zentix.incoming.nuclear.world.AheadChunks::builds);
        r.playToServer(C2S.ChunksAsked.TYPE, C2S.ChunksAsked.CODEC, ua.zentix.incoming.work.ChunkDelivery::asked);
        r.playToClient(S2C.ChunksStand.TYPE, S2C.ChunksStand.CODEC, (p, ctx) -> ClientHooks.get().chunksStand(p));
        r.playToServer(C2S.VoxyStale.TYPE, C2S.VoxyStale.CODEC, ua.zentix.incoming.compat.VoxyLods::stale);
        // that all burnt land has come: in the game's own queue behind it, or it overtakes the burst and the land it speaks of
        r.playToClient(S2C.FlashDone.TYPE, S2C.FlashDone.CODEC, (p, ctx) -> ClientHooks.get().flashDone(p));
        // Decode sections and ingest into Voxy on network thread: game thread never waits (Voxy accepts any thread). The
        // server takes acknowledgements on its network thread too: the freed window sends at once, not on the next tick.
        event.registrar(version).executesOn(net.neoforged.neoforge.network.registration.HandlerThread.NETWORK)
                .playToServer(C2S.LodBatchReceived.TYPE, C2S.LodBatchReceived.CODEC, ua.zentix.incoming.compat.VoxyLods::batchReceived)
                .playToServer(C2S.ChunksReceived.TYPE, C2S.ChunksReceived.CODEC, ChunkLine::received)
                .playToClient(S2C.ChunksSent.TYPE, S2C.ChunksSent.CODEC, (p, ctx) -> ClientHooks.get().chunksSent(p, ctx))
                .playToClient(S2C.VoxyChunk.TYPE, S2C.VoxyChunk.CODEC, (p, ctx) -> ClientHooks.get().voxyChunk(p))
                .playToClient(S2C.VoxyChunkRaw.TYPE, S2C.VoxyChunkRaw.CODEC, (p, ctx) -> ClientHooks.get().voxyChunk(p.chunk()))
                .playToClient(S2C.NukeFlashMarks.TYPE, S2C.NukeFlashMarks.CODEC, (p, ctx) -> ctx.enqueueWork(ClientHooks.get().nukeFlashMarks(p)))
                .playToClient(S2C.FlashBurnt.TYPE, S2C.FlashBurnt.CODEC, (p, ctx) -> ctx.enqueueWork(ClientHooks.get().flashBurnt(p)))
                .playToClient(S2C.BurnAhead.TYPE, S2C.BurnAhead.CODEC, (p, ctx) -> ClientHooks.get().burnAhead(p))
                .playToClient(S2C.RuinAhead.TYPE, S2C.RuinAhead.CODEC, (p, ctx) -> ClientHooks.get().ruinAhead(p))
                .playToClient(S2C.LodBatchFinished.TYPE, S2C.LodBatchFinished.CODEC, (p, ctx) -> ClientHooks.get().lodBatchFinished(p, ctx));
    }
}
