package ua.zentix.incoming.client.nuclear;

import ua.zentix.base.api.Sightline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Trace;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.Mushroom;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.FarTerrain;
import ua.zentix.incoming.client.far.GroundChanges;
import ua.zentix.incoming.client.fx.CameraShake;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.NuclearStrikes;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.NukeClock;
import ua.zentix.incoming.util.StrikeClock;
import ua.zentix.incoming.nuclear.radiation.RetinaScars;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Everything nuclear known to the client: this dimension's detonations (model derives flash, sphere, mushroom,
 * wave, sound, rain) and flying ICBMs. Server sends one packet per event; client handles the rest.
 */
public final class ClientNuclear {
    /**
     * Client detonation. Live (neither world entry nor Flashback replay seeking) includes flash, sound
     * and shake. Visual time is the {@link AgeClock}: continuous in frame time, steered to the server's own age for the
     * detonation, with a bounded lead during a server stall.
     */
    public static final class Active {
        public final Detonation d;
        public final boolean live;
        /** The blast wave: its shock front ({@link BlastWall}; the dust it lofts is the matter engine's, {@link MatterGame#nuclear}). */
        public final BlastWall wall;
        /** The dust its light comes through to the land. */
        final UnderDust under;
        private final java.util.concurrent.CompletableFuture<CondensationRings> rings;
        /** Water under burst ({@link NukeWater#resolve}): the column in the mushroom volume; the base surge is the matter engine's. */
        final BurstWater water;
        /**
         * Post-wave pall ({@link NukePall}): dust on the motion age ({@link #motionTicksAt}), fire haze on the strike clock
         * ({@link #clockTicksAt}).
         */
        public final PallField pall;
        /** Firestorm over the burning city ({@link FireStorm}): on the strike clock ({@link #clockTicksAt}). */
        public final FireStorm storm;
        /** Terrain under pall ({@link PallGround}): end of its ray where no world lies behind. */
        final PallGround ground;

        /** Diagnostics: this detonation's terrain map ({@link PallGround#writeDiag}). */
        public void writeGroundDiag(String prefix) throws java.io.IOException {
            ground.writeDiag(prefix);
        }

        /** Own client ticks since packet arrival (since replay seek afterward). */
        private long age;
        /** Detonation age shown on this client ({@link AgeClock}). */
        final AgeClock clock;
        final WaveEvents events = new WaveEvents();
        /** The clock of everything its wind carries, one for all ({@link BlastGust#at}). */
        final BlastGust.TickClock gusts;
        final long epoch = playbackEpoch;
        private double lastFrameAge = Double.NaN;
        private long lastFrameNanos;
        boolean discarded;
        /**
         * The last anchors the server told ({@link #ANCHORS}), or the estimate when it has not (a recording made before the
         * server sent them); null — neither yet.
         */
        private StrikeClock guessed;
        /** Counted jumps in this dimension when this client learned of the detonation: its estimate before the server says. */
        private final double jumpsAtEntry = ClientClock.counted();
        final NukeSounds.Schedule sounds;
        /** The ground under the player before and as its wave comes. */
        public final GroundTremble tremble;
        /** Its light as this eye has had it ({@link NukeMoment}). */
        final NukeMoment.Felt felt;

        Active(Detonation d, boolean live, long clientNow) {
            this(d, live, clientNow, null);
        }

        /** Same detonation after replay seek: past, without flash/sound, age from this recording position's clock. */
        Active(Active a, long clientNow) {
            this(a.d, false, clientNow, a);
        }

        private Active(Detonation d, boolean live, long clientNow, @Nullable Active known) {
            this.d = d;
            this.live = live;
            this.gusts = new BlastGust.TickClock(d.id(), ClientNuclear::ticked, ClientNuclear::ticksOf);
            // Live: the packet is the server's first anchor. Entry or seek: age starts from the level's game time.
            long start = live ? 0 : Math.max(0, clientNow - d.gameTime());
            if (Replay.active()) {
                DoubleSupplier birth = known != null && known.clock.replayPosition != null ? known.clock.birth
                        : Replay.birth(d.id(), d.gameTime(), start, live);
                this.clock = new AgeClock(start, live, Replay::position, birth);
            } else {
                this.clock = new AgeClock(start, live);
            }
            this.wall = known == null ? new BlastWall(d) : known.wall;
            this.under = known == null ? new UnderDust(d) : known.under;
            this.rings = known == null ? CondensationRings.making(d, ua.zentix.incoming.client.fx.ClientAir.now().sea()) : known.rings;
            this.water = known == null ? new BurstWater() : known.water;
            this.pall = known == null ? new PallField(d) : known.pall;
            this.pall.clock(this::clockTicksAt);
            this.pall.parcels(this::parcelClock);
            this.pall.motion(this::motionTicksAt);
            this.storm = known == null ? new FireStorm(d, pall) : known.storm;
            if (known == null) NukeWater.resolve(this, Minecraft.getInstance().level);
            this.ground = known == null ? new PallGround(d, pall, 0, net.minecraft.Util.backgroundExecutor()) : known.ground;
            this.sounds = new NukeSounds.Schedule(this);
            this.tremble = new GroundTremble(this);
            this.felt = known == null ? new NukeMoment.Felt() : known.felt;
        }

        /** The mist its wave leaves in moist air; null: still being made. It is asked for as the burst is told and the first ring is born a second later. */
        @org.jetbrains.annotations.Nullable CondensationRings rings() { return rings.getNow(null); }

        /** Water lies under the burst, as far as this client can tell. */
        public boolean overWater() { return water.under() > .5; }

        /** Own client ticks since packet arrival (since replay seek afterward). */
        long age() {
            return age;
        }

        /** One client tick. */
        void tick() {
            age++;
            clock.tick();
            deliverPieces();
        }

        private void deliverPieces() {
            if (events.pending()) events.drain(ticks(0), () -> left() > 0, (batch, pieces) -> {
                NukeDust.debris(this, batch, pieces);
                sounds.scatter(batch, pieces);
            }, DIAG ? (batch, due) -> eventTrace(this, batch, due, "drop", "drawn_late") : null);
        }

        /** Ticks since detonation (with frame fraction): the shown age, monotone across frames ({@link AgeClock#at}). */
        public double ticks(float partialTick) {
            return clock.at(partialTick);
        }

        /** Share of the ball's light the eye takes, eased ({@code NukeLight.ease}); below 0: not asked yet. */
        double eyeShare = -1;

        /** Model seconds since detonation (world scale applied). */
        public double seconds(float partialTick) {
            return ticks(partialTick) / (20.0 * d.scale());
        }

        /** This detonation's two ages: the server's anchors, or an estimate until it says. */
        StrikeClock strikeClock(double realTicks) {
            StrikeClock told = ANCHORS.get(d.id());
            if (told != null) return guessed = told;
            // once told, the last anchors hold (a detonation the server has forgotten while its pall still shows)
            if (guessed != null && guessed.ended()) return guessed;
            if (realTicks / 20.0 <= NukeClock.SHOW_S) return guessed != null ? guessed : StrikeClock.start(jumpsAtEntry);
            // not told (a recording made before the server sent it): a 20-minute show, as if the day had run at vanilla
            // speed since its end, no jumps
            return guessed = StrikeClock.start(jumpsAtEntry).end(NukeClock.SHOW_TICKS,
                    ClientClock.rateClock() - (realTicks - NukeClock.SHOW_TICKS), jumpsAtEntry);
        }

        /**
         * The strike clock S ({@link StrikeClock#strike}) at {@code realTicks} client ticks since detonation (now or a moment
         * ago), in ticks: real through the show, then the world's rate joined by the blend. What stays in place (fire, its
         * smoke and light, black rain) lives on it. The clock without jumps advances on client ticks; within a tick it is
         * carried at the world's rate by the shown age's fraction, so the clock moves smoothly between ticks.
         */
        public double clockTicksAt(double realTicks) {
            double within = Math.min(1, realTicks - ticks(0));
            double rate = ClientClock.rateClock() + within * ClientClock.pace() * ua.zentix.base.api.WorldClock.REAL_RATE;
            return strikeClock(realTicks).strike(realTicks, rate, ClientClock.counted()) * 20;
        }

        /**
         * The motion age M ({@link StrikeClock#motion}) at {@code realTicks} client ticks since detonation, in ticks: the real
         * age plus the jumps counted in this dimension since the detonation (never those someone was awake for). What is in
         * the air (dust, the mushroom, its light on the dust, scorch smoke) lives on it; a late joiner or a replay seek reads
         * the same count from the clock packet.
         */
        public double motionTicksAt(double realTicks) {
            return strikeClock(realTicks).motion(realTicks, ClientClock.counted()) * 20;
        }

        /**
         * The smoke parcels' clock at {@code realTicks} client ticks since detonation ({@code nuclear/model/SmokeParcels}): M then,
         * and S at an earlier M from the server's anchors alone ({@link StrikeClock#strikeAtMotion}), as the server reads it for
         * the rain it doses.
         */
        public ua.zentix.incoming.nuclear.model.SmokeParcels.Clock parcelClock(double realTicks) {
            StrikeClock c = strikeClock(realTicks);
            double within = Math.min(1, realTicks - ticks(0));
            double rate = ClientClock.rateClock() + within * ClientClock.pace() * ua.zentix.base.api.WorldClock.REAL_RATE;
            double jumps = ClientClock.counted(), m = c.motion(realTicks, jumps);
            return new ua.zentix.incoming.nuclear.model.SmokeParcels.Clock() {
                @Override
                public double motion() {
                    return m;
                }

                @Override
                public double strikeAt(double at) {
                    return c.strikeAtMotion(at, realTicks, rate, jumps);
                }
            };
        }

        /** The motion age M last shown, ticks: does not move the clock on, so it can be asked before the first frame. */
        public long aged() {
            return Math.round(motionTicksAt(clock.shown()));
        }

        /** The motion age M now ({@link #motionTicksAt} of the shown age), ticks. */
        public double airTicks(float partialTick) {
            return motionTicksAt(ticks(partialTick));
        }

        private @org.jetbrains.annotations.Nullable java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> cap;

        /** Where its cap is at an age, s of ours, blocks from the burst's place on the ground: the engine's cloud, its ball of fire and their light go by this one way. */
        public java.util.function.DoubleFunction<ua.zentix.matter.source.Shape> cap() {
            if (cap == null) cap = ua.zentix.incoming.client.matter.Detonated.cap(d);
            return cap;
        }

        /** The motion age M now in model seconds (world scale applied, as {@link #seconds}). */
        public double airSeconds(float partialTick) {
            return airTicks(partialTick) / (20.0 * d.scale());
        }

        /** Detonation-clock seconds now. */
        public double clockSeconds(float partialTick) {
            return clockTicksAt(ticks(partialTick)) / 20.0;
        }
    }

    /** For the lab: a film is rendered slower than it plays, the wall clock tells nothing of missed ticks there. */
    public static boolean filmed;
    /** The same where every step of the matter is waited for: a burst must age alike in every run. */
    private static final boolean EXACT = Boolean.getBoolean("matter.exact");

    /** Live presentation runs on processed client ticks, with bounded steering toward confirmed server time. The matter lab's detonations age by it too. */
    public static final class AgeClock {
        /** Plan 4.11 presentation contract (ticks and nominal speed, not physical). SLEW is 0.2× per second. */
        static final double LEAD = 200, DELAY = 2;
        private static final double RESPONSE = 40, BRAKE = 60, SLEW = 0.2 / 20;
        private static final double MIN_SPEED = 0.85, MAX_SPEED = 1.2;
        private final @Nullable DoubleSupplier replayPosition;
        private final DoubleSupplier birth;
        private long own, anchor, confirmed;
        private double at, anchorAt, shown, speed = 1, resyncUntil;
        private boolean estimated, sampled, over, waitingForTarget, farBehind;
        private long lastTickNanos, expectedOwn;
        private double lastRate = 1;

        public AgeClock(long start, boolean live) {
            this(start, live, null, () -> 0);
        }

        AgeClock(long start, boolean live, @Nullable DoubleSupplier position, DoubleSupplier birth) {
            replayPosition = position;
            this.birth = birth;
            confirmed = live ? start : -1;
            anchor = start;
            shown = start;
            over = !live && start >= NukeClock.SHOW_TICKS - TIME_SYNC_TICKS;
            estimated = !live && !over;
        }

        public void anchor(long age) {
            if (age < 0 || age < confirmed) return;
            confirmed = age;
            if (replayPosition != null || over || !estimated && age <= anchor) return;
            anchor = Math.max(0, age);
            anchorAt = at;
            if (estimated) {
                if (!sampled) shown = anchor;
                else if (shown > anchor) waitingForTarget = true;
                else if (shown < anchor) resyncUntil = at + RESPONSE;
                estimated = false;
            }
            boolean behind = anchor - shown > BRAKE;
            if (behind && !farBehind) resyncUntil = at + RESPONSE;
            farBehind = behind;
        }

        long confirmed() {
            return confirmed;
        }

        void ended() {
            over = true;
            waitingForTarget = false;
            resyncUntil = 0;
        }

        public void tick() {
            if (filmed || EXACT) advance(++own);
            else tick(System.nanoTime(), ua.zentix.incoming.client.ClientTicks.nanos());
        }

        // Wall time detects a missed client tick. It never adds a tick to the picture. A client tick lasts
        // tickNanos (100 ms at /tick rate 10): one such tick is not a missed one.
        void tick(long nanos, long tickNanos) {
            if (replayPosition != null) return;
            long elapsed = nanos - lastTickNanos;
            if (lastTickNanos != 0 && elapsed >= tickNanos) {
                // At low FPS several client ticks run in one frame. Count the previous batch before declaring a loss.
                if (own < expectedOwn && anchor > shown + 1 && !estimated && !over && resyncUntil <= at)
                    resyncUntil = at + RESPONSE;
                expectedOwn = own + elapsed / tickNanos;
            }
            lastTickNanos = nanos;
            advance(++own);
        }

        double shown() {
            return replayPosition == null ? shown : Math.max(0, replayPosition.getAsDouble() - birth.getAsDouble());
        }

        public double at(double partial) {
            if (replayPosition != null) return shown();
            sampled = true;
            advance(own + partial);
            return shown;
        }

        private void advance(double now) {
            double dt = now - at;
            if (dt <= 0) return;
            double target = anchor + Math.min(RESPONSE, at - anchorAt) - DELAY;
            double step;
            if (over || estimated) {
                step = slew(1, dt);
            } else if (waitingForTarget && target < shown) {
                speed = 0.5;
                step = dt * speed;
            } else if (at < resyncUntil && target > shown) {
                // Only processed time advances. Finish the catch at nominal speed when we intercept the target.
                double extra = Math.min(2 * dt, target - shown);
                step = dt + extra;
                speed = 1;
                if (extra < 2 * dt) resyncUntil = 0;
            } else {
                waitingForTarget = false;
                resyncUntil = 0;
                double error = target - shown;
                // Suppress corrections inside the two-tick packet jitter buffer.
                double correction = error / RESPONSE * Math.min(1, Math.abs(error) / DELAY);
                double steering = Math.clamp(1 + correction, MIN_SPEED, MAX_SPEED);
                double brake = Math.clamp((LEAD - (shown - anchor)) / BRAKE, 0, 1);
                step = slew(steering * brake, dt);
            }
            if (!over && !estimated) {
                double remaining = Math.max(0, anchor + LEAD - shown);
                // The linear brake divides the remaining distance by BRAKE. Snap its tail once that speed is below one ULP.
                step = remaining <= Math.ulp(shown) * BRAKE ? remaining : Math.min(step, remaining);
                if (step == remaining) speed = 0;
            }
            if (DIAG) lastRate = step / dt;
            shown += step;
            at = now;
        }

        // Integral of a linear ramp followed by constant speed. Tick queries may split a render interval.
        private double slew(double demand, double dt) {
            double change = Math.clamp(demand - speed, -SLEW * dt, SLEW * dt);
            speed += change;
            return speed * dt - 0.5 * change * Math.abs(change) / SLEW;
        }
    }

    /**
     * How far client clock may lead server, ticks. Client increments game time itself,
     * server sends its time once a second: while server lags (generation, ruins, saving), client clock
     * runs ahead then jumps backward. The client-clock countdown thus reaches zero before
     * server reaches the deadline; this is not delayed detonation. Allowance is the largest backward jump over recent
     * tens of seconds (slowly decaying), plus {@link #DELAY_GRACE_TICKS}.
     */
    static final class ClockLead {
        /** Ticks decayed per tick: a one-second jump is forgotten over 20 s. */
        static final double DECAY = 0.05;
        private long last = Long.MIN_VALUE;
        private double lead;

        void tick(long now) {
            if (last != Long.MIN_VALUE && now < last + 1 && last + 1 - now < 20 * 60) {
                lead = Math.max(lead, last + 1 - now);
            } else {
                lead = Math.max(0, lead - DECAY);
            }
            last = now;
        }

        double lead() {
            return lead;
        }

        void reset() {
            last = Long.MIN_VALUE;
            lead = 0;
        }
    }

    /**
     * Client-clock ticks after deadline to wait for detonation packet before reporting delayed detonation:
     * server sends time every 20 ticks; detonation packet has network delay.
     */
    static final int DELAY_GRACE_TICKS = 50;

    /** Server game-time packet interval in ticks (same in replay, from recording). */
    static final int TIME_SYNC_TICKS = 20;

    private static final IcbmApproaches APPROACHES = new IcbmApproaches();
    public static IcbmApproaches approaches() { return APPROACHES; }
    public static void approach(S2C.NukeApproach p) { APPROACHES.snapshot(p.time(), p.arrivals()); }

    static final boolean DIAG = Boolean.getBoolean("incoming.nukeDiag");
    private static long playbackEpoch;
    private static final ClockLead CLOCK = new ClockLead();
    private static final Map<Integer, Active> DETONATIONS = new LinkedHashMap<>();

    /**
     * Where detonation {@code id}'s show stands for a recovery clock ({@link ua.zentix.incoming.util.RecoveryClock.Shows}): the
     * game time it ended, {@code RUNNING}, or {@code NONE} when this client does not know the detonation (long over).
     */
    public static long showEnd(int id) {
        Active a = DETONATIONS.get(id);
        if (a != null) {
            StrikeClock c = a.strikeClock(a.ticks(0));
            return c.ended() ? a.d.gameTime() + c.endAge() : ua.zentix.incoming.util.RecoveryClock.RUNNING;
        }
        StrikeClock told = ANCHORS.get(id);
        return told != null && !told.ended() ? ua.zentix.incoming.util.RecoveryClock.RUNNING : ua.zentix.incoming.util.RecoveryClock.NONE;
    }
    private static final Map<Integer, S2C.NukeWarning> WARNINGS = new LinkedHashMap<>();
    /** Game time a strike was first heard of: an ICBM in preparation lifts off later than that, and is no future one for a seek. */
    private static final Map<Integer, Long> WARNED = new HashMap<>();
    @Nullable
    private static S2C.Radiation radiation;

    private ClientNuclear() {}

    // ---------------------------------------------------------------- packets

    /** ICBM ordered or lifting off (a prepared one comes twice); {@code live} excludes replay seeking ({@link ua.zentix.incoming.client.replay.Replay#event}): launch roar only live. */
    public static void warning(S2C.NukeWarning w, boolean live) {
        warn(w);
        if (live) NukeSounds.warning(w);
    }

    private static void warn(S2C.NukeWarning w) {
        WARNINGS.put(w.strikeId(), w);
        ClientLevel level = Minecraft.getInstance().level;
        if (level != null) WARNED.merge(w.strikeId(), Math.min(level.getGameTime(), w.launchTime()), Math::min);
    }

    /** Scheduled strikes cancelled ({@link S2C.NukeCancelled}): their warnings end; detonations and other strikes stay. */
    public static void cancelled(S2C.NukeCancelled p) {
        for (int id : p.strikes()) WARNINGS.remove(id);
    }

    /**
     * Detonation; {@code live} excludes replay seeking: flash/sound/shake only live; sought detonations appear
     * at their age. A live detonation packet already shown as past (replay sought just before it)
     * is shown live again.
     */
    public static void detonation(S2C.NukeDetonation p, boolean live) {
        Detonation d = p.detonation();
        ClientLevel level = Minecraft.getInstance().level;
        live = Replay.born(d.id(), d.gameTime(), live);
        if (p.strikeId() >= 0) {
            WARNINGS.remove(p.strikeId());
            APPROACHES.finish(p.strikeId(), live || level == null ? 0 : Math.max(0, level.getGameTime() - d.gameTime()));
        }
        // Old recordings have no scheduled-strike identity. Only those use the historical location match.
        // detonation can follow countdown: server waits for location loading (NuclearStrikes.GIVE_UP_TICKS). Detonation
        // has no strike ID; remove one warning, earliest countdown among matching place/deadline
        // (server detonates by deadline); another strike at the same point remains on screen
        if (p.strikeId() < 0) WARNINGS.values().stream()
                .filter(w -> w.target().distanceToSqr(new Vec3(d.burst().x, w.target().y, d.burst().z)) < 4 && d.gameTime() >= w.detonateTime() - 40)
                .min(Comparator.comparingLong(S2C.NukeWarning::detonateTime).thenComparingInt(S2C.NukeWarning::strikeId))
                .ifPresent(w -> WARNINGS.remove(w.strikeId()));
        Active known = DETONATIONS.get(d.id());
        if ((known != null && (known.live || !live)) || level == null) return;
        // previous display of same detonation (from seek): remove its burning-city loops
        if (known != null) known.sounds.stop();
        Active a = new Active(d, live, level.getGameTime());
        DETONATIONS.put(d.id(), a);
        if (Trace.on()) {
            Vec3 ear = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            Trace.write("nuclear.told", d.burst(), d.arrivalTicks(ear.distanceTo(d.burst())) / 20, ear.distanceTo(d.burst()), "s after the burst its wave is due here, m: #%d, %s kt, age %.2f s%s", d.id(), d.yieldKt(), a.ticks(0) / 20, live ? "" : ", of the past");
        }
        MatterGame.nuclear(a);
        if (live) {
            NukeLight.detonation(level);
            NukeFlash.detonation(a);
            FlashAftermath.detonation(d, partial -> {
                // Sync can replace the active clock. Smoke must follow the clock still driving this detonation.
                Active current = DETONATIONS.get(d.id());
                return current != null && d.equals(current.d) ? current.motionTicksAt(current.clock.at(partial)) : Double.POSITIVE_INFINITY;
            }, p.blackout());
        }
    }

    /** Whether detonation {@code id} still lives here. */
    public static boolean knows(int id) {
        return DETONATIONS.containsKey(id);
    }

    /** How high above the ground the clouds here had mixed the air {@code ago} s before this frame, blocks ({@link Mushroom#stirred}). */
    public static double stirred(double ago) {
        double most = 0;
        for (Active a : DETONATIONS.values()) most = Math.max(most, ua.zentix.incoming.client.matter.Detonated.stirred(a.d, age(a.d.id()) - ago));
        return most;
    }

    /** Motion age M of detonation {@code id} as this frame shows it, s: what it put into the air is as old; NaN: unknown here. */
    public static double age(int id) {
        Active a = DETONATIONS.get(id);
        return a == null ? Double.NaN : a.airTicks(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false)) / 20;
    }

    /** Strike clock S of detonation {@code id}, s, when its motion age was {@code m} s; NaN: unknown here. */
    public static double strikeAt(int id, double m) {
        Active a = DETONATIONS.get(id);
        return a == null ? Double.NaN : a.parcelClock(a.ticks(Minecraft.getInstance().getTimer().getGameTimeDeltaPartialTick(false))).strikeAt(m);
    }

    /**
     * Each detonation's clock anchors in this dimension ({@link S2C.NukeClock}); the latest packet replaces them whole, and
     * a replay seek keeps them (the detonations are rebuilt, these are not).
     */
    private static final Map<Integer, StrikeClock> ANCHORS = new HashMap<>();

    /** The server's clocks: the client's world clocks continue from them, and each detonation's two ages follow its anchors. */
    public static void clock(S2C.NukeClock p) {
        clock(p, Minecraft.getInstance().level);
    }

    /** {@link #clock} received in {@code level} (tests: any token for a level). */
    static void clock(S2C.NukeClock p, @Nullable Object level) {
        double jump = ClientClock.set(p, level);
        // a jump nobody here saw: conventional strikes move by it (the detonations read the count themselves). On a join
        // the clocks come before the detonations (NuclearStrikes.sync), so the loop below finds none yet: a show that
        // ended early stays estimated until the next packet, at most a second, which steps both states alike
        if (jump > 0) ua.zentix.incoming.client.fx.CountedJump.apply(Math.round(jump));
        ANCHORS.clear();
        if (p.clocks().known()) {
            for (S2C.NukeClock.Anchor a : p.clocks().anchors())
                ANCHORS.put(a.id(), new StrikeClock(a.jumps(), a.endAge(), a.endRate(), a.endJumps(), a.rampRate()));
        } else {
            // a recording made before the anchors: a 20-minute show, no jumps, the clock without jumps where the clock is
            for (S2C.NukeClock.ShowEnd e : p.ends()) ANCHORS.put(e.id(), StrikeClock.start(0).end(NukeClock.SHOW_TICKS, e.at(), 0));
        }
        for (Active a : DETONATIONS.values()) {
            StrikeClock c = ANCHORS.get(a.d.id());
            if (c != null && c.ended()) a.clock.ended();
        }
    }

    /** The server's game time this tick ({@link S2C.NukeTick}): each detonation's anchor ({@link AgeClock}). */
    public static void anchor(S2C.NukeTick p) {
        for (Active a : DETONATIONS.values()) {
            long age = p.gameTime() - a.d.gameTime();
            a.clock.anchor(age);
            if (DIAG) Incoming.LOG.info("nukeAnchor,{},{},{},{},{}", a.epoch, a.d.id(),
                    System.nanoTime(), a.clock.at, age);
        }
    }

    /** World entry/dimension change: all current state, without flash/hit (already passed). */
    public static void sync(S2C.NukeSync p) {
        playbackEpoch++;
        stopAll();
        APPROACHES.reset();
        Foretold.reset();
        Map<Integer, Active> old = new HashMap<>(DETONATIONS);
        DETONATIONS.clear();
        WARNINGS.clear();
        ClientLevel level = Minecraft.getInstance().level;
        long now = level == null ? 0 : level.getGameTime();
        if (shownAndGone(old.keySet(), p.detonations())) MatterGame.again();
        for (Detonation d : p.detonations()) {
            // same detonation (respawn, replay position after it): as after seek, dust/pall/storm
            // retain history (cannot repeat the young storm's comparison with fire later)
            Active known = old.get(d.id());
            Active a = known != null && known.d.equals(d) ? new Active(known, now) : new Active(d, false, now);
            DETONATIONS.put(d.id(), a);
            MatterGame.nuclear(a);
        }
        for (S2C.NukeWarning w : p.warnings()) warn(w);
        NukeDust.reset();
        NukePall.reset();
        NukeLight.reset();
    }

    /** Whether the world has forgotten a detonation the client still {@code shows} ({@code /incoming clear}): its smoke must go too. */
    static boolean shownAndGone(java.util.Collection<Integer> shows, List<Detonation> known) {
        return shows.stream().anyMatch(id -> known.stream().noneMatch(d -> d.id() == id));
    }

    /** A discontinuous marker invalidates the old playback epoch before any queued event can cross its front. */
    public static void seekStarted() {
        for (Active a : DETONATIONS.values()) {
            a.discarded = true;
            a.events.clear();
            a.sounds.clearClatter();
        }
    }

    /** Gives the matter engine every detonation there is: after a seek, or when the player turns smoke and dust on again. */
    public static void toMatter() { for (Active a : DETONATIONS.values()) MatterGame.nuclear(a); }

    /**
     * A seek reconstructs each past show at its recording age and removes future shows.
     * Historical world time still identifies launches whose recording positions are unknown.
     */
    public static void rewound() {
        playbackEpoch++;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        long now = level.getGameTime();
        // old detonations disappear (later than recording position) or become past; stop driving their echoes/loops
        stopAll();
        DETONATIONS.values().removeIf(a -> a.clock.replayPosition != null
                ? a.clock.birth.getAsDouble() > Replay.packetPosition() : a.d.gameTime() > now + TIME_SYNC_TICKS);
        DETONATIONS.replaceAll((id, a) -> new Active(a, now));
        toMatter();
        WARNINGS.values().removeIf(w -> WARNED.getOrDefault(w.strikeId(), w.launchTime()) > now + TIME_SYNC_TICKS);
        CLOCK.reset();
        APPROACHES.reset();
        Foretold.reset();
        NukeFlash.reset();
        NukeMoment.reset();
        WaveCrowd.reset();
        EyeShields.reset();
        Deafness.reset();
        NukeDust.reset();
        NukePall.reset();
        NukeLight.reset();
    }

    /**
     * Player respawned after death: hearing, eyes and wind lean belong to the body; new body is intact and upright. Dimension
     * change (including End exit) uses the same clone event, retaining hearing/eyes.
     */
    public static void respawned(ClientPlayerNetworkEvent.Clone e) {
        if (!e.getOldPlayer().isDeadOrDying()) return;
        Deafness.reset();
        FlashSounds.reset();
        TremorSounds.reset();
        CameraShake.reset();
        NukeFlash.respawned();
        NukeLight.reset();
    }

    /** The world's tags are others now: what blocks are made of is asked anew. Any thread. */
    public static void tagsUpdated() {
        TornMatter.forget();
    }

    public static void radiation(S2C.Radiation p) {
        radiation = p;
    }

    /** Blocks removed by wave in a nearby chunk: pieces fly ({@link NukeDust#debris}), ruins crumble afterward. */
    public static void debris(S2C.NukeDebris p, boolean live) {
        Active a = DETONATIONS.get(p.detonation());
        if (a == null || !live || a.discarded) {
            if (DIAG) {
                if (a != null) eventTrace(a, null, Double.NaN, "drop", "seek");
                else Incoming.LOG.info("nukeEvent,{},{},-1,-1,NaN,NaN,NaN,drop,no_source", playbackEpoch, p.detonation());
            }
            return;
        }
        var receipt = a.events.receive(p, a.clock.confirmed(), a.age(), piece -> a.d.arrivalTicks(
                Math.sqrt(piece.pos().distToCenterSqr(a.d.burst()))));
        if (receipt == null) {
            if (DIAG) {
                var repeated = new WaveEvents.Receipt(a.clock.confirmed(), a.events.ordinal(p), p, a.age());
                eventTrace(a, repeated, Double.NaN, "drop", a.clock.confirmed() < 0 ? "no_anchor" : "duplicate");
            }
            return;
        }
        if (DIAG) {
            for (var piece : p.pieces()) {
                double due = a.d.arrivalTicks(Vec3.atCenterOf(piece.pos()).distanceTo(a.d.burst()));
                boolean fresh = receipt.tick() - due <= NukeDust.DEBRIS_LATE;
                eventTrace(a, receipt, due, fresh ? "due" : "drop", fresh ? "fresh" : "server_late");
            }
        }
        NukeDust.received();
        a.sounds.after.ruins(p.pieces());
        a.deliverPieces();
    }

    static void eventTrace(Active a, @Nullable WaveEvents.Receipt batch, double due, String action, String reason) {
        double shown = a.ticks(0);
        Incoming.LOG.info("nukeEvent,{},{},{},{},{},{},{},{},{}", a.epoch, a.d.id(),
                batch == null ? a.clock.confirmed() : batch.tick(), batch == null ? -1 : batch.ordinal(),
                due, shown, shown - due, action, reason);
    }

    static void traceFrame(float partial) {
        for (Active a : DETONATIONS.values()) {
            double shown = a.ticks(partial);
            long now = System.nanoTime();
            double elapsed = (now - a.lastFrameNanos) / (double) ua.zentix.incoming.client.ClientTicks.nanos();
            double frameRate = (shown - a.lastFrameAge) / elapsed;
            Incoming.LOG.info("nukeFrame,{},{},{},{},{},{},{},{}", a.epoch, a.d.id(),
                    now, shown, a.clock.confirmed(), shown - a.clock.confirmed(),
                    a.clock.replayPosition == null ? a.clock.lastRate : frameRate, frameRate < 0.1);
            a.lastFrameAge = shown;
            a.lastFrameNanos = now;
        }
    }

    /** Rounds of {@link #warm}, at most: with fewer the code of a burst is not compiled yet, and it takes three times as long. */
    private static final int WARM = 40;
    /** No round begins later than this, ns: chunks wait for the same workers. */
    private static final long WARM_NANOS = 1_500_000_000L;

    /**
     * Warm what detonation builds on the frame thread at packet arrival ({@link Active}: dust wall, pall and its ground; the mushroom and the
     * wave's haze, {@link MatterGame#nuclear}): class loading, tables and compilation, for surface and airbursts. Call in background once
     * per launch ({@code IncomingClient.login}).
     */
    public static void warm() {
        long from = System.nanoTime();
        for (int i = 0; i < 2 || i < WARM && System.nanoTime() - from < WARM_NANOS; i++) {
            boolean surface = i % 2 == 0;
            // each round another one: a detonation's own tables are kept
            Detonation d = new Detonation(-1 - i, new Vec3(0, surface ? 64 : 564, 0), 64, 15, surface, 0, 0, 5, 20_000, 0, 1, false, 1);
            WaveLayers.fresh(d);
            new BlastWall(d);
            if (i == 0) CondensationRings.warm();
            new CondensationRings(d, 63);
            PallGround.warm(d, new PallField(d));
            GroundTremble.warm(d);
            new FireField(d);
            RuinClatter.warm(d);
            NuclearHaze.wave(d, false);
            Mushroom.of(d.yieldKt(), d.hobMetres(), surface, d.scale(), 1 / d.scale(), 2, 0, surface ? Ground.TURF : Ground.WATER);
            Mushroom.cap(d.yieldKt(), d.hobMetres(), surface, d.scale(), 1 / d.scale(), 2, 0);
        }
    }

    public static void reset() {
        playbackEpoch++;
        held = false;
        stopAll();
        FlashSounds.leave();
        DETONATIONS.clear();
        all = List.of();
        ANCHORS.clear();
        WARNINGS.clear();
        WARNED.clear();
        radiation = null;
        CLOCK.reset();
        APPROACHES.reset();
        Foretold.reset();
        NukeFlash.reset();
        NukeMoment.reset();
        EyeShields.reset();
        // retinal burns are server player state: seeking leaves them, exit forgets them (entry sends again)
        NukeFlash.scars(RetinaScars.NONE);
        NukeSounds.reset();
        NukeSky.reset();
        Deafness.reset();
        NukeDust.reset();
        NukePall.reset();
        NukeLight.reset();
    }

    /** Stop all detonation sounds (detonations disappear or are replaced). */
    private static void stopAll() {
        FlashSounds.reset();
        TremorSounds.reset();
        for (Active a : DETONATIONS.values()) a.sounds.stop();
    }

    // ---------------------------------------------------------------- tick

    /**
     * Terrain top under pall/tornadoes; null in ceiling dimensions (heightmap top is ceiling, not ground).
     * No terrain over void (End): NaN.
     */
    @Nullable
    private static Sightline.Heights ground(ClientLevel level) {
        if (level.dimensionType().hasCeiling()) return null;
        Sightline.Heights heights = FarTerrain.of(level);
        int floor = level.getMinBuildHeight() + 1;
        return (x, z) -> {
            double h = heights.at(x, z);
            return h <= floor ? Double.NaN : h;
        };
    }

    /** Detonations whose pall ground is surveyed this tick ({@link #survey}). */
    private static final List<Active> SURVEYS = new ArrayList<>();

    /**
     * Pall ground of this tick's detonations ({@link PallGround#survey}): {@link PallGround#TICK_BUDGET} cells for all
     * together in even shares, the youngest first (what one leaves goes to the older); known maps read nothing.
     */
    static void survey(List<Active> all, Vec3 eye, @Nullable Sightline.Heights heights, @Nullable FarTerrain.Water water,
                       @Nullable FarTerrain.Water hard) {
        if (all.size() > 1) all.sort(Comparator.comparingDouble(a -> a.ticks(0)));
        int left = PallGround.TICK_BUDGET;
        long began = System.nanoTime(), time = Math.min(PallGround.TICK_NANOS, left());
        for (int i = 0, n = all.size(); i < n; i++) {
            Active a = all.get(i);
            double wall = a.wall.reach(a.seconds(0));
            double seen = Math.hypot(eye.x - a.d.burst().x, eye.z - a.d.burst().z);
            left -= a.ground.survey(a.ticks(0), wall, seen, heights, water, hard, SurveyQueue.share(left, i, n, PallGround.PER_TICK),
                    (time - (System.nanoTime() - began)) / (n - i));
        }
    }

    /** The show stands still this tick ({@link #holds}). */
    private static boolean held;

    /**
     * The show's age runs on world ticks like particles: it stands still under {@code /tick freeze} and moves with
     * {@code /tick step}, while everything that follows the eye (pall ground, sky, hearing) keeps updating. A replay's age
     * is its editor position, and its editor pauses by freezing the tick rate itself (replay.md): a replay never holds.
     */
    static boolean holds(boolean runsNormally, boolean replay) {
        return !runsNormally && !replay;
    }

    /** True while the show stands still: per-tick spawners add nothing. */
    static boolean held() {
        return held;
    }

    /** Client ticks done ({@link #tick}): the stamp for readers that keep a clock value until the clocks move again. */
    static long ticked() {
        return ticks;
    }

    private static long ticks;

    /**
     * What can wait a tick (torn blocks taking off, surveys of the ground) gets what the rest of the nuclear tick leaves of this, ns: over a city the first
     * seconds bring hundreds of torn blocks, echoes and surveys at once, and each part's own share still adds up to a long frame.
     */
    static final long TICK_NANOS = 1_500_000;
    private static long tickBegan;

    /** Time left of {@link #TICK_NANOS} in this tick, ns; none left: below zero. */
    static long left() {
        return TICK_NANOS - (System.nanoTime() - tickBegan);
    }

    /** Over land the pall's ground is surveyed from this age, ticks. */
    private static final int SURVEYED_FROM = 60;

    /** This tick is the first of its frame. */
    private static boolean fresh;
    private static long frame;

    /**
     * Surveys of the ground read a share a tick for what is drawn seconds later. A slow frame owes up to several ticks at once, and with a share in each the slowest
     * frames read the most: one share a frame. A replay's export ticks and draws outside the game's own frames, whose time stands still then: a share in every tick.
     */
    static boolean surveys() {
        return fresh;
    }

    /** @param drawn time of the frame this tick belongs to, {@code last}: that of the tick before */
    static boolean fresh(boolean exporting, long drawn, long last) {
        return exporting || drawn != last;
    }

    public static void tick() {
        tickBegan = System.nanoTime();
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        fresh = fresh(ua.zentix.incoming.compat.FlashbackReplay.exporting(), mc.getFrameTimeNs(), frame);
        frame = mc.getFrameTimeNs();
        long now = level.getGameTime();
        CLOCK.tick(now);
        ClientClock.tick(level, mc.isPaused());
        APPROACHES.tick();
        Foretold.tick(level, APPROACHES);
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        GroundChanges.tick();
        Sightline.Heights heights = ground(level);
        // column-top water for pall map (its matter); absent under ceiling (Nether), like terrain
        FarTerrain.Water water = heights == null ? null : FarTerrain.water(level), hard = heights == null ? null : FarTerrain.hard(level);
        held = holds(level.tickRateManager().runsNormally(), ua.zentix.incoming.client.replay.Replay.active());
        for (Iterator<Active> it = DETONATIONS.values().iterator(); it.hasNext(); ) {
            Active a = it.next();
            if (!held) a.tick();
            // the schedule plays sounds and the gust's puffs by age: nothing is due while it stands still
            if (!a.discarded && !held) a.sounds.tick();
            if (!a.discarded && !held) a.tremble.tick();
            // terrain/water under pall: for rays without world behind and for matter (ceiling dimensions use ground
            // under epicenter)
            // water under epicenter before pall map: map fills unknowns from it
            NukeWater.resolve(a, level);
            double wall = a.wall.reach(a.seconds(0));
            // over land the first map is right as it is, and what the survey adds (ash, muffling, spray) comes with the wave: the first seconds have enough to do
            if ((a.pall.visible(a.ticks(0)) || wall > 0) && (a.overWater() || a.ticks(0) >= SURVEYED_FROM)) {
                SURVEYS.add(a);
            }
            // firestorm tornadoes follow terrain beneath them
            // the tick's own age: a frame-fraction query of the next tick would advance the clock past every frame of this one
            if (heights != null) a.storm.track(a.ticks(0) / 20.0, heights);
            // spawners add particles per tick of elapsed age: none while held (the frozen particle pool would only pile up)
            if (!held) {
                NukeWater.tick(a, level, eye);
                NukeDust.front(a, eye);
            }
            if (a.airTicks(0) > lifeTicks(a.d) && a.airTicks(0) / 20 > a.d.blackRainEndSeconds() && !a.pall.visible(a.ticks(0))) {
                a.sounds.stop();
                it.remove();
            }
        }
        if (surveys()) survey(SURVEYS, eye, heights, water, hard);
        SURVEYS.clear();
        // warning lives until detonation (or cancel; server resends all), capped at location-wait deadline
        WARNINGS.values().removeIf(w -> now > w.detonateTime() + NuclearStrikes.GIVE_UP_TICKS + 100);
        NukeSky.tick(level);
        NukeSounds.tick();
        NukeLight.tick();
        NukeFlash.tick();
        EyeShields.tick(mc, level);
        Deafness.tick(level);
        FlashSounds.tick();
        TremorSounds.tick();
        NukePall.tick(level, eye, heights);
        Geiger.tick();
        // after every clock moved: a reader keeping a value for the tick reads it again from here on
        ticks++;
    }

    /**
     * Detonation leaves client after mushroom disperses and sound reaches distant listeners (Distant Horizons: 20 km), real
     * ticks; black rain must also have ended, on the detonation's clock (client draws no precipitation: server sends dose
     * rate for counter).
     */
    private static double lifeTicks(Detonation d) {
        return Math.max(MushroomModel.lifeSeconds(d.yieldKt()) * 20 * d.scale(), d.arrivalTicks(d.blocks(20_000)) + 200);
    }

    // ---------------------------------------------------------------- rendering and sound

    /** Client detonation {@code id} clock: ticks since detonation ({@link Active#ticks}); NaN if absent. */
    static double ticksOf(int id) {
        Active a = DETONATIONS.get(id);
        return a == null ? Double.NaN : a.ticks(0);
    }

    /** Whether this is still the detonation the client shows: not cleared, nor replaced by a seek or a new list from the server. */
    static boolean shows(Active a) {
        return !a.discarded && DETONATIONS.get(a.d.id()) == a;
    }

    public static List<Active> detonations() {
        // one list until they change: it is asked for every mob, several times a tick
        if (!same(all, DETONATIONS.values())) all = List.copyOf(DETONATIONS.values());
        return all;
    }

    /** What {@link #detonations} gave last. */
    private static List<Active> all = List.of();

    private static boolean same(List<Active> list, java.util.Collection<Active> now) {
        if (list.size() != now.size()) return false;
        int i = 0;
        for (Active a : now) if (list.get(i++) != a) return false;
        return true;
    }

    public static boolean isEmpty() {
        return DETONATIONS.isEmpty() && WARNINGS.isEmpty();
    }

    public static Iterable<S2C.NukeWarning> warnings() {
        return WARNINGS.values();
    }

    /**
     * Server is delaying detonation (loading impact location), rather than merely client clock leading: deadline passed
     * with allowance for server lag and packet delay.
     */
    public static boolean detonationOverdue(S2C.NukeWarning w, double now) {
        return overdue(now, w.detonateTime(), CLOCK.lead());
    }

    static boolean overdue(double now, long detonateTime, double lead) {
        return now - detonateTime > DELAY_GRACE_TICKS + lead;
    }

    @Nullable
    public static S2C.Radiation radiationState() {
        return radiation;
    }

}
