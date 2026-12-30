package ua.zentix.incoming.nuclear;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;
import ua.zentix.base.api.Wind;
import ua.zentix.incoming.nuclear.model.ArrivalTable;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.BlackRainModel;
import ua.zentix.incoming.nuclear.model.FalloutModel;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FrontProfile;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.SmokeParcels;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.util.StreamCodecs;
import ua.zentix.incoming.util.Terrain;

/**
 * One nuclear detonation: everything from which server and each client derive wave, light,
 * fireball, mushroom and fallout using the same model. Stored in the world ({@link NuclearEvents}) and sent to clients in one packet.
 * <p>
 * Scale {@code scale}: 1 block = 1/scale meters (1.0 is real life). Model distances are divided by it,
 * front time multiplied. Distant in-game front travels slower than model as a visible wall at speed {@code wave}, followed by
 * sound at sound speed ({@link FrontProfile}): {@link #arrivalTicks}, {@link #frontRadius}.
 *
 * @param id        detonation number in world (increasing)
 * @param burst     detonation point
 * @param groundY   ground height beneath epicenter
 * @param yieldKt   yield, kt
 * @param surface   surface burst (fireball touches ground): crater and fallout
 * @param gameTime  detonation game time, ticks
 * @param windDir   wind direction, rad (blows toward (cos, sin) in x–z plane)
 * @param windSpeed wind speed, m/s
 * @param visibility visibility, m (clear 20 km, rain 5, thunderstorm 1), for light attenuation
 * @param seed      random-detail seed (identical for all clients)
 * @param fallout   fallout enabled ({@code nuclear.fallout} at detonation): surface-burst plume and
 *                   black-rain radioactivity; old-version saved detonations only for surface bursts
 * @param wave      dust-wall speed far from fireball, fraction of sound speed ({@code nuclear.wave_speed} at detonation)
 * @param dayTime   world time of day at detonation (ticks, as in {@code Level.getDayTime}); no longer read (fires follow
 *                   the detonation clock, {@link NukeClock}), kept for the save and packet formats; {@link #NO_DAY_TIME} — unknown
 * @param fires     server ignites fires for this detonation ({@code nuclear.fires} and {@code fires_per_detonation}
 *                   at detonation): without them client has no firestorm or fire roar; old-version saved or
 *                   replayed detonations default to yes, as before
 * @param rain      black rain falls from this detonation's fires ({@code nuclear.black_rain} at detonation): without it no
 *                   rain, its washout or skin contamination; old-version saved or replayed detonations default to yes, as before
 * @param blockFire the server lights fires in the world ({@code doFireTick} at detonation, {@code StrikeRules.fireBurnsOut}):
 *                   without it nothing burns in loaded chunks and the client draws and hears the firestorm there from
 *                   its model instead of comparing it with the fire it sees; old-version saved or replayed detonations
 *                   default to yes, as before
 */
public record Detonation(int id, Vec3 burst, double groundY, double yieldKt, boolean surface, long gameTime,
                         float windDir, float windSpeed, float visibility, long seed, float scale, boolean fallout, float wave,
                         long dayTime, boolean fires, boolean rain, boolean blockFire) {

    /** Distant wall speed for detonations saved before {@code wave_speed}: 3 blocks per tick. */
    public static final float OLD_WAVE = (float) (3 / FrontProfile.SOUND_SPEED);
    /** Unknown detonation time of day: saved or recorded in a replay before this field existed. */
    public static final long NO_DAY_TIME = Long.MIN_VALUE;

    /** Detonation without time of day: advance detonation geometry ({@code NuclearWarhead.geometry}) and tests. */
    public Detonation(int id, Vec3 burst, double groundY, double yieldKt, boolean surface, long gameTime,
                      float windDir, float windSpeed, float visibility, long seed, float scale, boolean fallout, float wave) {
        this(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, NO_DAY_TIME);
    }

    /** Detonation with fires. */
    public Detonation(int id, Vec3 burst, double groundY, double yieldKt, boolean surface, long gameTime,
                      float windDir, float windSpeed, float visibility, long seed, float scale, boolean fallout, float wave,
                      long dayTime) {
        this(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, true);
    }

    /** Detonation with block fire. */
    public Detonation(int id, Vec3 burst, double groundY, double yieldKt, boolean surface, long gameTime,
                      float windDir, float windSpeed, float visibility, long seed, float scale, boolean fallout, float wave,
                      long dayTime, boolean fires, boolean rain) {
        this(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, true);
    }

    /** Detonation with black rain. */
    public Detonation(int id, Vec3 burst, double groundY, double yieldKt, boolean surface, long gameTime,
                      float windDir, float windSpeed, float visibility, long seed, float scale, boolean fallout, float wave,
                      long dayTime, boolean fires) {
        this(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, true);
    }

    public static final Codec<Detonation> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("id").forGetter(Detonation::id),
            Vec3.CODEC.fieldOf("burst").forGetter(Detonation::burst),
            Codec.DOUBLE.fieldOf("ground_y").forGetter(Detonation::groundY),
            Codec.DOUBLE.fieldOf("yield").forGetter(Detonation::yieldKt),
            Codec.BOOL.fieldOf("surface").forGetter(Detonation::surface),
            Codec.LONG.fieldOf("game_time").forGetter(Detonation::gameTime),
            Codec.FLOAT.fieldOf("wind_dir").forGetter(Detonation::windDir),
            Codec.FLOAT.fieldOf("wind_speed").forGetter(Detonation::windSpeed),
            Codec.FLOAT.fieldOf("visibility").forGetter(Detonation::visibility),
            Codec.LONG.fieldOf("seed").forGetter(Detonation::seed),
            Codec.FLOAT.fieldOf("scale").forGetter(Detonation::scale),
            Codec.BOOL.fieldOf("fallout").forGetter(Detonation::fallout),
            Codec.FLOAT.optionalFieldOf("wave", OLD_WAVE).forGetter(Detonation::wave),
            Codec.LONG.optionalFieldOf("day_time", NO_DAY_TIME).forGetter(Detonation::dayTime),
            Fires.CODEC.forGetter(d -> new Fires(d.fires, d.blockFire)),
            Codec.BOOL.optionalFieldOf("black_rain", true).forGetter(Detonation::rain)
    ).apply(i, (id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain) ->
            new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime,
                    fires.fires, rain, fires.blockFire)));

    /** Saved fire fields, one group: a record codec takes at most 16 fields. */
    private record Fires(boolean fires, boolean blockFire) {
        static final com.mojang.serialization.MapCodec<Fires> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.BOOL.optionalFieldOf("fires", true).forGetter(Fires::fires),
                Codec.BOOL.optionalFieldOf("block_fire", true).forGetter(Fires::blockFire)
        ).apply(i, Fires::new));
    }

    /**
     * Packet detonation uses release 3.1.0 fields, without {@code wave} ({@link #OLD_WAVE}) or time of day. Format is frozen:
     * Flashback replays store raw packet bytes (replay.md), so a packet appends new detonation fields at its own end
     * ({@code S2C.NukeDetonation}, {@code S2C.NukeSync}), not here: {@code NukeSync} has other detonations following this one.
     */
    public static final StreamCodec<ByteBuf, Detonation> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public Detonation decode(ByteBuf b) {
            return new Detonation(ByteBufCodecs.VAR_INT.decode(b), StreamCodecs.VEC3.decode(b), b.readDouble(), b.readDouble(), b.readBoolean(),
                    b.readLong(), b.readFloat(), b.readFloat(), b.readFloat(), b.readLong(), b.readFloat(), b.readBoolean(), OLD_WAVE);
        }

        @Override
        public void encode(ByteBuf b, Detonation d) {
            ByteBufCodecs.VAR_INT.encode(b, d.id);
            StreamCodecs.VEC3.encode(b, d.burst);
            b.writeDouble(d.groundY);
            b.writeDouble(d.yieldKt);
            b.writeBoolean(d.surface);
            b.writeLong(d.gameTime);
            b.writeFloat(d.windDir);
            b.writeFloat(d.windSpeed);
            b.writeFloat(d.visibility);
            b.writeLong(d.seed);
            b.writeFloat(d.scale);
            b.writeBoolean(d.fallout);
        }
    };

    public Detonation withWave(float wave) {
        return new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, blockFire);
    }

    public Detonation withFires(boolean fires) {
        return new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, blockFire);
    }

    public Detonation withBlockFire(boolean blockFire) {
        return new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, blockFire);
    }

    public Detonation withRain(boolean rain) {
        return new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, blockFire);
    }

    public Detonation withDayTime(long dayTime) {
        return new Detonation(id, burst, groundY, yieldKt, surface, gameTime, windDir, windSpeed, visibility, seed, scale, fallout, wave, dayTime, fires, rain, blockFire);
    }

    /** Far-zone threshold: 0.5 psi (glass). */
    public static final double FAR_KPA = BlastModel.kpa(0.5);
    /**
     * Ruin edge: a window facing the burst breaks from about 0.38 psi incident by the shared strength law
     * ({@link ua.zentix.incoming.nuclear.world.Blast}); everything stronger breaks nearer.
     */
    public static final double RUIN_EDGE_KPA = BlastModel.kpa(0.34);
    /** Below this, wave neither hits nor scares ({@code BlastFront}) nor lofts dust (dust-wall edge): 0.3 psi. */
    public static final double HIT_KPA = BlastModel.kpa(0.3);

    // ---------------------------------------------------------------- scale

    /** Model meters from world blocks. */
    public double metres(double blocks) {
        return blocks / scale;
    }

    public double blocks(double metres) {
        return metres * scale;
    }

    /** Burst height above ground, m. */
    public double hobMetres() {
        return metres(burst.y - groundY);
    }

    // ---------------------------------------------------------------- wave

    /**
     * Wave pressure at a point, kPa, by burst height above it ({@link HobBlast}): ground range from burst axis,
     * height is burst above point. Above burst, treat as ground at slant range (surface-burst hemisphere).
     */
    public double overpressureKpa(Vec3 p) {
        double h = heightAbove(p), s = metres(p.distanceTo(burst));
        return BlastModel.kpa(HobBlast.psi(Math.sqrt(Math.max(0, s * s - h * h)), h, yieldKt));
    }

    public double psi(Vec3 p) {
        return BlastModel.psi(overpressureKpa(p));
    }

    /** Pressure on epicenter ground at {@code groundBlocks} blocks ground range, kPa. */
    public double groundOverpressureKpa(double groundBlocks) {
        return BlastModel.kpa(HobBlast.psi(metres(groundBlocks), groundHob(), yieldKt));
    }

    /** Ground range on epicenter ground where pressure falls to {@code kpa}, blocks (0 if absent even beneath burst). */
    public double groundRange(double kpa) {
        return blocks(HobBlast.rangeFor(BlastModel.psi(kpa), groundHob(), yieldKt));
    }

    /** Slant range to epicenter ground at {@code groundBlocks} blocks ground range, blocks. */
    public double slantOf(double groundBlocks) {
        return Math.hypot(groundBlocks, blocks(groundHob()));
    }

    /** Ground range on epicenter ground for slant range {@code slantBlocks}, blocks (0 below burst height). */
    public double groundOf(double slantBlocks) {
        double h = blocks(groundHob());
        return Math.sqrt(Math.max(0, slantBlocks * slantBlocks - h * h));
    }

    /**
     * Post-front along-ground dynamic pressure at a point, kPa: from pressure (Rankine–Hugoniot); for regular reflection beneath
     * burst, only its along-ground share ({@link HobBlast#alongGround}).
     */
    public double dynamicPressureKpa(Vec3 p) {
        return BlastModel.dynamicPressureKpa(overpressureKpa(p)) * along(p);
    }

    /** Along-ground wind immediately behind front at a point, m/s. */
    public double blastWind(Vec3 p) {
        return BlastModel.windSpeed(overpressureKpa(p)) * Math.sqrt(along(p));
    }

    /** Along-ground wind immediately behind front on epicenter ground at {@code groundBlocks} blocks ground range, m/s. */
    public double groundWind(double groundBlocks) {
        double g = metres(groundBlocks);
        return BlastModel.windSpeed(groundOverpressureKpa(groundBlocks)) * Math.sqrt(HobBlast.alongGround(g, groundHob(), yieldKt));
    }

    /** Positive phase at a point, model s: Brode from 2 psi, Kinney–Graham at listener below 1 psi, blended between. */
    public double positivePhaseSeconds(Vec3 p) {
        double h = heightAbove(p), s = metres(p.distanceTo(burst));
        return HobBlast.positivePhaseSeconds(Math.sqrt(Math.max(0, s * s - h * h)), h, yieldKt);
    }

    /** Wave at a point as loads on what stands there. */
    public ua.zentix.incoming.nuclear.model.WaveLoad load(Vec3 p) {
        double kpa = overpressureKpa(p);
        return new ua.zentix.incoming.nuclear.model.WaveLoad(kpa * 1000, BlastModel.dynamicPressureKpa(kpa) * along(p) * 1000, positivePhaseSeconds(p));
    }

    /**
     * The front at a body: arrival in seconds of the game, pressures, wind, the model's own phase and its impulse (of a Friedlander phase, p·t₊/e). {@code open}: share of the pressure
     * of the open air that comes to that place, 0..1.
     */
    public ua.zentix.incoming.nuclear.model.ShockAtBody shock(Vec3 p, double open) {
        double kpa = overpressureKpa(p) * open, phase = positivePhaseSeconds(p);
        return new ua.zentix.incoming.nuclear.model.ShockAtBody(arrivalTicks(p.distanceTo(burst)) / 20, 1000 * kpa, phase, 1000 * kpa * phase / Math.E,
                1000 * BlastModel.dynamicPressureKpa(kpa), BlastModel.windSpeed(kpa), 0);
    }

    /** Positive phase on epicenter ground at {@code groundBlocks} blocks ground range, model s. */
    public double groundPositivePhaseSeconds(double groundBlocks) {
        return HobBlast.positivePhaseSeconds(metres(groundBlocks), groundHob(), yieldKt);
    }

    /** Positive phase on ground at slant range {@code slantBlocks} from burst, game ticks. */
    public double positivePhaseTicks(double slantBlocks) {
        return groundPositivePhaseSeconds(groundOf(slantBlocks)) * 20 * scale;
    }

    /**
     * Range (slant, blocks) where positive phase has ended by {@code ticks} after burst: front arrival
     * plus following phase no later than {@code ticks}.
     */
    public double phaseEndRadius(double ticks) {
        double lo = 0, hi = frontRadius(ticks);
        if (hi <= 0 || arrivalTicks(lo) + positivePhaseTicks(lo) > ticks) return 0;
        for (int i = 0; i < 40; i++) {
            double m = 0.5 * (lo + hi);
            if (arrivalTicks(m) + positivePhaseTicks(m) <= ticks) lo = m;
            else hi = m;
        }
        return lo;
    }

    private double along(Vec3 p) {
        double h = heightAbove(p), s = metres(p.distanceTo(burst));
        return HobBlast.alongGround(Math.sqrt(Math.max(0, s * s - h * h)), h, yieldKt);
    }

    /** Burst height above point, m (at least 0). */
    private double heightAbove(Vec3 p) {
        return Math.max(0, metres(burst.y - p.y));
    }

    /** Burst height above epicenter ground, m (at least 0). */
    private double groundHob() {
        return Math.max(0, hobMetres());
    }

    /**
     * Speed at which wave dynamic pressure {@code qKpa} throws a detached fragment (client removed pieces),
     * blocks per tick, at most 6. {@code BlastBody} throws bodies by body drag.
     */
    public static double throwSpeed(double qKpa) {
        return Math.min(6.0, 0.8 * Math.sqrt(qKpa));
    }

    /** Front-arrival table (per-detonation cache). */
    public ArrivalTable arrival() {
        return Caches.arrival(this);
    }

    /** In-game front arrival (per-detonation cache): model near epicenter, then speed {@code wave} ({@link FrontProfile}). */
    public FrontProfile front() {
        return Caches.front(this);
    }

    /** Ticks after burst until front reaches a point at distance {@code blocks}. */
    public double arrivalTicks(double blocks) {
        return front().arrivalTicks(blocks);
    }

    /** In-game light pulse, ticks after burst ({@link FireballModel#pulseSeconds} at strike scale, like client flash). */
    public double pulseTicks() {
        return FireballModel.pulseSeconds(yieldKt) * 20 * scale;
    }

    /**
     * When a place receiving {@code q} cal/cm² over full pulse accumulates {@code need}, ticks after burst: from
     * emitted pulse fraction ({@link FireballModel#thermalFraction}). If not reached over full pulse, use pulse end.
     * Controls server ground light trace and fires ({@code FlashScorch}) and their client start.
     */
    public double flashTicks(double q, double need) {
        return FireballModel.thermalTau(q <= need ? 1 : need / q) / 10 * pulseTicks();
    }

    /** Front radius (blocks) at {@code ticks} after burst. */
    public double frontRadius(double ticks) {
        return front().radiusAt(ticks);
    }

    /**
     * Where the front crosses the ground at {@code ticks} after burst: ground range from epicenter, blocks. NaN before
     * it reaches the ground (airburst) and once it runs past {@link #blastReach} (beyond, only sound): the targeting
     * map's shock-front ring.
     */
    public double groundFront(double ticks) {
        double slant = frontRadius(ticks);
        double h = blocks(groundHob());
        if (slant <= h || slant > blastReach()) return Double.NaN;
        return groundOf(slant);
    }

    /** Ground reach of any change (blocks): glass or 1st-degree burns, whichever reaches farther. */
    public double radiusMax() {
        return Caches.radiusMax(this);
    }

    /**
     * Reach where wave still hits ({@link #HIT_KPA}), slant range, blocks: on ground and above. An elevated point is a ground
     * point with lowered burst ({@link #overpressureKpa}), so maximum reach spans heights from ground to burst:
     * for high bursts, pressure above ground reaches farther than at ground, where it may be absent even directly beneath burst.
     */
    public double blastReach() {
        return Caches.blastReach(this);
    }

    /**
     * Ground ruin reach (blocks): to {@link #RUIN_EDGE_KPA}, where reflected pressure still breaks glass, no closer than
     * {@link #radiusMax}. At most 1.5 {@link #radiusMax} (0.34 psi versus 0.5), the front-arrival table range.
     */
    public double ruinRadius() {
        return Caches.ruinRadius(this);
    }

    // ---------------------------------------------------------------- light and fireball

    /** Light pulse at point, cal/cm² (without shadow, checked by caller). */
    public double fluence(Vec3 p) {
        return ThermalModel.fluenceCalPerCm2(Math.max(1, metres(p.distanceTo(burst))), yieldKt, surface, visibility);
    }

    /** Maximum fireball radius, blocks. */
    public double fireballRadius() {
        return blocks(FireballModel.maxRadius(yieldKt, surface));
    }

    // ---------------------------------------------------------------- fallout

    /**
     * The fallout trace. Its path and patches come from the burst's tick and place (the world's wind is a function of time
     * and place), so server, clients and a {@link #forecast} have the same trace without a field in the save or the packet.
     */
    public FalloutModel falloutModel() {
        return Caches.fallout(this);
    }

    private FalloutModel falloutNow() {
        // the wind around, turned as a whole so that at the burst it is the burst's own wind: the trace leaves the way the cloud drifts
        double off = windDir - Wind.at(burst.x, 0, burst.z, gameTime).direction();
        return new FalloutModel(yieldKt, hobMetres(), windDir, windSpeed,
                FalloutModel.Path.of(yieldKt, windDir, windSpeed, (x, z, height) ->
                        off + Wind.at(burst.x + blocks(x), height, burst.z + blocks(z), gameTime).direction()),
                FalloutModel.patchesAt(burst.x, burst.z, Math.floorDiv(gameTime, Wind.DAY)));
    }

    /**
     * The detonation a strike is expected to make, for its fallout on the map before launch ({@link #falloutH1},
     * {@link #falloutArrivalSeconds}, {@link #groundReach}): ground at the target, burst at game tick {@code tick}. The trace that will lie if the
     * strike arrives there and then ({@link FalloutModel#patchesAt} says how near); no fires, no rain, no number. The world's
     * switch for fallout and its limit of yield are the caller's to apply.
     *
     * @param target ground point, blocks
     * @param scale  the world's {@code effects_scale}
     */
    public static Detonation forecast(Vec3 target, double yieldKt, boolean airBurst, float scale, long tick) {
        double hob = airBurst ? ua.zentix.incoming.nuclear.model.Yield.optimalBurstHeight(yieldKt) * scale : 0;
        Wind wind = Wind.at(tick);
        return new Detonation(-1, target.add(0, hob, 0), target.y, yieldKt, hob / scale < FireballModel.maxRadius(yieldKt, true), tick, (float) wind.direction(), (float) wind.speed(),
                (float) ThermalModel.VISIBILITY_CLEAR, 0, scale, true, OLD_WAVE, NO_DAY_TIME, false, false);
    }

    /** World x and z of the fallout trace's axis {@code blocks} from the burst. */
    public double[] falloutAxis(double blocks) {
        double[] a = falloutModel().axis(metres(blocks));
        return new double[]{burst.x + blocks(a[0]), burst.z + blocks(a[1])};
    }

    /** Black rain from this detonation's fires (no fires or rain disabled at detonation, no rain). */
    public BlackRainModel blackRainModel() {
        return Caches.blackRain(this);
    }

    /**
     * Whether detonation has radioactive fallout (enabled at detonation): surface-burst plume or matter washed to ground by
     * black rain.
     */
    public boolean hasFallout() {
        return fallout && (falloutModel().surfaceFraction() > 0 || blackRainModel().fireRadiusM() > 0);
    }

    /** Surface-burst plume's dose rate at the point at H+1, R/h ({@link FalloutModel#doseRateAtH1}); 0 — no fallout. */
    public double falloutH1(double x, double z) {
        return hasFallout() ? falloutModel().doseRateAtH1(metres(x - burst.x), metres(z - burst.z)) : 0;
    }

    /** Black-rain deposit's dose rate at the point at H+1, R/h ({@link BlackRainModel#depositH1}); 0 — outside the band or no fallout. */
    public double rainH1(double x, double z) {
        if (!hasFallout()) return 0;
        double mx = metres(x - burst.x), mz = metres(z - burst.z);
        // the amplitude once landed: when it lands is the landing's (GroundFallout), not the model's strike-clock gate
        return Double.isFinite(blackRainModel().startSeconds(mx, mz)) ? blackRainModel().depositH1(mx, mz, Double.POSITIVE_INFINITY, LANDED) : 0;
    }

    /**
     * Motion-age seconds after the burst when black rain, and its deposit, reaches the point (the air's clock, time.md §8.3
     * rule 4); infinity — never.
     */
    public double rainStartSeconds(double x, double z) {
        return blackRainModel().startSeconds(metres(x - burst.x), metres(z - burst.z));
    }

    /**
     * Motion-age seconds of the plume's last landing above the radiation floor ({@link FalloutModel#lastLandingHours});
     * 0 — no plume.
     */
    public double lastLandingSeconds() {
        return hasFallout() ? Caches.lastLanding(this) : 0;
    }

    /** Motion-age seconds by which all black-rain deposit has landed (the rain has ended everywhere); 0 — no rain. */
    public double rainLandedSeconds() {
        return hasFallout() ? blackRainModel().endSeconds() : 0;
    }

    /** A parcel clock by which every rain has reached the ground: the deposit's amplitude without its landing gate. */
    private static final SmokeParcels.Clock LANDED = SmokeParcels.Clock.of(Double.POSITIVE_INFINITY, m -> 0);

    /** Strongest H+1 dose rate on the ground, R/h: the plume's and the rain deposit's peaks. */
    public double groundPeakH1() {
        if (!hasFallout()) return 0;
        BlackRainModel rain = blackRainModel();
        return falloutModel().peakH1() + (rain.fireRadiusM() > 0 ? BlackRainModel.RAIN_H1 * yieldKt / 15 * rain.airShare() : 0);
    }

    /**
     * Distance from the burst, blocks, beyond which this detonation's fallout and rain deposit stay under {@code rate} R/h
     * for ground ages of at least {@code groundHours}: the plume's bound ({@link FalloutModel#reachMetres}) and the
     * rain band's far corner (the fire zone plus the parcels' travel, {@link BlackRainModel#DRIFT_S} of wind and at most
     * their reach {@link SmokeParcels#reach}, widening by {@link SmokeParcels#SPREAD}).
     */
    public double groundReach(double groundHours, double rate) {
        return Caches.groundReach(this, groundHours, rate);
    }

    /** {@link #groundReach} computed (the bound's bisection). */
    private double groundReachNow(double groundHours, double rate) {
        if (!hasFallout()) return 0;
        double r = falloutModel().reachMetres(groundHours, rate);
        BlackRainModel rain = blackRainModel();
        double peak = rain.fireRadiusM() > 0 ? BlackRainModel.RAIN_H1 * yieldKt / 15 * rain.airShare() : 0;
        if (FalloutModel.groundRate(peak, groundHours) >= rate) {
            SmokeParcels p = rain.parcels();
            double travel = Math.min(p.wind() * BlackRainModel.DRIFT_S, p.reach());
            r = Math.max(r, Math.hypot(rain.fireRadiusM() + travel, rain.fireRadiusM() + SmokeParcels.SPREAD * travel));
        }
        return blocks(r);
    }

    /** Motion-age seconds after the burst until the surface-burst plume deposits at the point. */
    public double falloutArrivalSeconds(double x, double z) {
        return falloutModel().arrivalHours(metres(x - burst.x), metres(z - burst.z)) * 3600;
    }

    /**
     * Whether black rain falls at the point (same on server and client): under the fires' drawn smoke parcels
     * ({@link ua.zentix.incoming.nuclear.model.SmokeParcels}) on the detonation's two ages {@code c}.
     */
    public boolean blackRainAt(double x, double z, ua.zentix.incoming.nuclear.model.SmokeParcels.Clock c) {
        return blackRainModel().raining(metres(x - burst.x), metres(z - burst.z), c);
    }

    /** Motion-age seconds after the burst until black rain ends everywhere. */
    public double blackRainEndSeconds() {
        return blackRainModel().endSeconds();
    }

    /**
     * Whether point is open to sky (receives rain): nothing motion-blocking above it, neither roof,
     * foliage nor water. Heightmap exists on both server and client, so they give the same answer.
     */
    public static boolean underOpenSky(net.minecraft.world.level.Level level, Vec3 pos) {
        return Terrain.height(level, net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING,
                net.minecraft.util.Mth.floor(pos.x), net.minecraft.util.Mth.floor(pos.z)) <= pos.y;
    }

    /** Ground radius of the zone the light pulse ignites, m (whether or not the server lit fires). */
    double fireRadiusM() {
        double hob = Math.max(0, hobMetres());
        double slant = ThermalModel.rangeForFluence(ThermalModel.ignite(yieldKt), yieldKt, surface, visibility);
        return Math.sqrt(Math.max(0, slant * slant - hob * hob));
    }

    /** Caches expensive to compute per call (arrival table, maximum radius). */
    private static final class Caches {
        private static final java.util.Map<Detonation, ArrivalTable> ARRIVAL = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        private static final java.util.Map<Detonation, FrontProfile> FRONT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        private static final java.util.Map<Detonation, Double> RADIUS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        private static final java.util.Map<Detonation, Double> RUINS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        private static final java.util.Map<Detonation, Double> REACH = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        /** Height samples between ground and burst for {@link #blastReach}. */
        private static final int REACH_HEIGHTS = 32;
        private static final java.util.Map<Detonation, BlackRainModel> RAIN = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        private static final java.util.Map<Detonation, Double> LANDING = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        /** Last reach per detonation: {ground hours, rate, blocks}. */
        private static final java.util.Map<Detonation, double[]> GROUND_REACH = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
        /** A reach is reused for ground ages up to this factor older (the bound shrinks with age: the old one covers it). */
        private static final double REACH_REUSE = 1.05;

        static double groundReach(Detonation d, double groundHours, double rate) {
            // the law does not decay before its half-hour floor: one reach for every younger age
            groundHours = Math.max(groundHours, FalloutModel.MIN_DECAY_HOURS);
            double[] last = GROUND_REACH.get(d);
            if (last != null && last[1] == rate && groundHours >= last[0] && groundHours <= last[0] * REACH_REUSE) return last[2];
            double r = d.groundReachNow(groundHours, rate);
            GROUND_REACH.put(d, new double[]{groundHours, rate, r});
            return r;
        }

        private static final java.util.Map<Detonation, FalloutModel> FALLOUT = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

        static FalloutModel fallout(Detonation d) {
            return FALLOUT.computeIfAbsent(d, Detonation::falloutNow);
        }

        static double lastLanding(Detonation d) {
            return LANDING.computeIfAbsent(d, x -> x.falloutModel().lastLandingHours() * 3600);
        }

        static double ruinRadius(Detonation d) {
            return RUINS.computeIfAbsent(d, x -> Math.min(x.radiusMax() * 1.5, Math.max(x.radiusMax(), x.groundRange(RUIN_EDGE_KPA))));
        }

        static ArrivalTable arrival(Detonation d) {
            return ARRIVAL.computeIfAbsent(d, x -> ArrivalTable.of(x.yieldKt, x.groundHob(), Math.max(1000, x.metres(tableRange(x)))));
        }

        /** The detonation asked last and its front: a wave asks for thousands of arrivals in a row, and the map's key is all seventeen fields, hashed and compared at every one. */
        private record Asked(Detonation of, FrontProfile front) {}
        private static volatile @org.jetbrains.annotations.Nullable Asked asked;

        static FrontProfile front(Detonation d) {
            Asked last = asked;
            if (last != null && last.of == d) return last.front;
            FrontProfile front = made(d);
            asked = new Asked(d, front);
            return front;
        }

        private static FrontProfile made(Detonation d) {
            // model near epicenter: flash and fireball unchanged; beyond dust wall (0.3 psi), only sound
            return FRONT.computeIfAbsent(d, x -> FrontProfile.of(x.arrival(), x.scale, FrontProfile.slowFrom(x.fireballRadius()),
                    x.slantOf(x.groundRange(HIT_KPA)), tableRange(x), x.wave * FrontProfile.SOUND_SPEED));
        }

        /** Front-arrival table range, blocks: ruins (to 1.5 {@link #radiusMax}) and everything the wave still hits. */
        private static double tableRange(Detonation d) {
            return Math.max(d.radiusMax() * 1.5, d.blastReach());
        }

        static double blastReach(Detonation d) {
            return REACH.computeIfAbsent(d, x -> {
                double hob = x.groundHob(), psi = BlastModel.psi(HIT_KPA), m = 0;
                for (int i = 0; i <= REACH_HEIGHTS; i++) {
                    double h = hob * i / REACH_HEIGHTS, g = HobBlast.rangeFor(psi, h, x.yieldKt);
                    if (g > 0) m = Math.max(m, Math.hypot(g, h));
                }
                return x.blocks(m);
            });
        }

        static BlackRainModel blackRain(Detonation d) {
            return RAIN.computeIfAbsent(d, x -> {
                // fire zone where light ignites (as for ruins and client firestorm); absent if server does not ignite fires;
                // without black rain (world rule) the fires make no rain cloud
                double fire = x.fires && x.rain ? x.fireRadiusM() : 0;
                return new BlackRainModel(x.yieldKt, fire, x.windDir, x.windSpeed, 1 - x.falloutModel().surfaceFraction());
            });
        }

        static double radiusMax(Detonation d) {
            return RADIUS.computeIfAbsent(d, x -> {
                double light = ThermalModel.rangeForFluence(ThermalModel.BURN_1, x.yieldKt, x.surface, x.visibility);
                return Math.max(x.groundRange(FAR_KPA), x.groundOf(x.blocks(light)));
            });
        }
    }
}
