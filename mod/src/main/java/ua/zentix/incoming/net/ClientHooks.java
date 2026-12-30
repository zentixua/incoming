package ua.zentix.incoming.net;

/**
 * Bridge to client code: server registers server → client handlers, but dedicated servers
 * never execute them and have no client classes. Client module installs implementation at startup.
 */
public interface ClientHooks {
    default void blast(S2C.Blast p) {}

    default void bunkerImpact(S2C.BunkerImpact p) {}

    default void vent(S2C.Vent p) {}

    default void fuelFire(S2C.FuelFire p) {}
    default void strikeClouds(S2C.StrikeClouds p) {}

    default void collapse(S2C.Collapse p) {}

    default void clatter(S2C.Clatter p) {}

    default void quake(S2C.Quake p) {}

    default void gridFailure(S2C.GridFailure p) {}

    default void substationFire(S2C.SubstationFire p) {}

    default void gridDistrict(S2C.GridDistrict p) {}

    /**
     * Nearby substation random tick ({@code SubstationBlock.animateTick}): working — hum; disabled — transformer
     * oil burns and arc sometimes crackles ({@code spark}).
     */
    default void substation(net.minecraft.core.BlockPos pos, boolean powered, boolean spark, float pitch) {}

    default void siren(S2C.Siren p) {}

    default void salvoStatus(S2C.SalvoStatus p) {}

    default void openRemote() {}

    /** How flight {@code id}, now an entity that came at {@code at}, {@code step} blocks a tick, was shown till now, as a far flight or by the client's last entity of it; null: not drawn. */
    @org.jetbrains.annotations.Nullable
    default ua.zentix.incoming.entity.ArrivalQueue.Way drawnFlight(java.util.UUID id, net.minecraft.world.phys.Vec3 at, float yRot, float xRot, net.minecraft.world.phys.Vec3 step) {
        return null;
    }

    /** Its bank there, degrees; NaN: not drawn. */
    default float drawnBank(java.util.UUID id) {
        return Float.NaN;
    }

    default void nuclearReview(S2C.NuclearReview p) {}

    default void secondKey(S2C.SecondKey p) {}

    default void cleared(S2C.Cleared p) {}

    default void nukeApproach(S2C.NukeApproach p) {}
    default void nukeWarning(S2C.NukeWarning p) {}

    default void nukeDetonation(S2C.NukeDetonation p) {}

    default void nukeDebris(S2C.NukeDebris p) {}

    /** As {@link #nukeFlashMarks}. */
    default Runnable flashBurnt(S2C.FlashBurnt p) { return () -> {}; }
    /** On the network's thread; what it returns runs on the client's, in the packets' order. */
    default Runnable nukeFlashMarks(S2C.NukeFlashMarks p) { return () -> {}; }

    default void mobFright(S2C.MobFright p) {}

    default void nukeSync(S2C.NukeSync p) {}

    default void nukeClock(S2C.NukeClock p) {}

    default void nukeTick(S2C.NukeTick p) {}

    /** Network thread. */
    default void burnAhead(S2C.BurnAhead p) {}

    default void ruinAhead(S2C.RuinAhead p) {}

    /** The land in sight, or all of it, has come as the flash left it. */
    default void flashDone(S2C.FlashDone p) {}

    default void nukeCancelled(S2C.NukeCancelled p) {}

    default void radiation(S2C.Radiation p) {}

    default void retinaScars(S2C.RetinaScars p) {}

    default void ear(S2C.Ear p) {}

    default void flights(S2C.Flights p) {}

    default void farFlights(S2C.FarFlights p) {}

    default void mapPlayers(S2C.MapPlayers p) {}

    default void replayTick(S2C.ReplayTick p) {}

    default void intercept(S2C.Intercept p) {}

    default void radarScope(S2C.RadarScope p) {}

    /** Chunk into Voxy LOD; network thread. */
    default void voxyChunk(S2C.VoxyChunk p) {}

    default void chunksStand(S2C.ChunksStand p) {}

    default void chunksSent(S2C.ChunksSent p, net.neoforged.neoforge.network.handling.IPayloadContext context) {}
    default void lodBatchFinished(S2C.LodBatchFinished p, net.neoforged.neoforge.network.handling.IPayloadContext context) {}

    ClientHooks NONE = new ClientHooks() {};

    final class Holder {
        static volatile ClientHooks instance = NONE;

        private Holder() {}
    }

    static ClientHooks get() {
        return Holder.instance;
    }

    static void set(ClientHooks hooks) {
        Holder.instance = hooks;
    }
}
