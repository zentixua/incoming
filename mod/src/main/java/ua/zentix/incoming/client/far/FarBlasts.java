package ua.zentix.incoming.client.far;

import net.minecraft.client.Minecraft;
import ua.zentix.incoming.client.fx.smoke.HeroShape;
import ua.zentix.incoming.client.fx.smoke.LowGround;
import ua.zentix.incoming.client.nuclear.MushroomField;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.fx.BlastSource;
import ua.zentix.incoming.client.fx.BlastTime;
import ua.zentix.incoming.client.fx.ClientAir;
import ua.zentix.incoming.client.fx.layer.FxAtlas;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.fx.smoke.BlastTarget;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.Ejecta;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.client.fx.smoke.SmokeGrid;
import ua.zentix.incoming.client.fx.smoke.WaterBlast;
import ua.zentix.incoming.client.sound.Acoustics;
import ua.zentix.incoming.client.sound.BlastSounds;
import ua.zentix.incoming.client.sound.Outdoor;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.util.DustGround;
import ua.zentix.incoming.nuclear.model.BlackBody;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.ShockOptics;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.Executor;

/**
 * Explosions at a distance: a flash, a fireball, a cloud of smoke and dust, and a rumble delayed by the speed of sound.
 * <p>
 * An explosion packet is one event: the cloud is the explosion model ({@link CloudModel}: charge, fuel, ground and air), the same
 * up close and far away. The event is the client's cloud source ({@link SmokeGrid.Source}): the model's clumps and the condensation cloud
 * (fuel in the crater burns as fire on the server's blocks, its smoke is one fire among the client's fires, {@code FireSmoke.pool});
 * the cloud's volume ({@code HeroShape}) and its matter rows ({@link MatterRows}) draw them. The fireball — frames of {@code fx/particle/fireball} (a combustion
 * simulation in Blender, colour — black body of the temperature field), sized and timed by the model's ball (the fuel ball by CCPS,
 * or the ball of detonation products, then cooling as air is drawn in), brightness — black body at its temperature ({@link BlackBody}): by day
 * the fuel ball (~1500 K) is on the order of a white wall, the detonation-product flash (~3000 K) is hundreds of times that.
 * <p>
 * A bomb underground ({@code kind} BUNKER) — the same model clouds from the share of the charge that reached the air
 * ({@code warhead.BuriedBlast}): a breakthrough to the surface — a cloud over the crater; deeper — gas and dust from the shaft,
 * a sinkhole, dust at the entrance
 * ({@link #cloud}).
 * <p>
 * Terrain between the blast and the eye — one {@link Sightline} ray on arrival, then no more than once a second: behind a hill only
 * the part of the cloud that rises above it is visible, and the flash as a faint glow above the crest. Light arrives at once: the glare and veil
 * around the ball — here at any distance, and nearby (they are in the eye, not in the air; at night the glow on the clouds above the place
 * {@link #cloudGlow}); the sound — when the front reaches the ear; farther out {@link #NEAR} it is here ({@link BlastSounds#far}), closer —
 * the angles of the near model ({@code BlastMix}).
 */
public final class FarBlasts {
    /** Edge of the near picture and the near sound, in blocks. */
    public static final double NEAR = Outdoor.NEAR;
    /** No more events than this: old ones leave first. */
    static final int CAP = 256;
    /** A terrain ray — at most once every this many ticks per event; rays per tick — no more than this (except new rays). */
    static final int RETRACE = 20, TRACES_PER_TICK = 16;
    /**
     * Balls in the drawing that get block rays each tick ({@link #clear}), beyond the terrain rays, no more than: while
     * a ball glows — each tick in turn, then with a terrain ray.
     */
    static final int CLEARS_PER_TICK = 8;
    /** Rays to the ball around its middle ({@link #clear}) and the ring's radius, in ball radii. */
    static final int RING_RAYS = 6;
    static final double RING = 0.7;
    private static final double[] DISC = new double[3];
    /** Source for the ray and sound — above the impact point, in blocks (as the near picture's flash). */
    static final double LIFT = 1.5;
    /**
     * Share of the ball's light that glows as a haze when the ball is covered:
     * air scatters the light of a ball of radius R at distance r — brightness σ·ℓ·R²/(4r²) of the ball's brightness (σ of clear air
     * ~2·10⁻⁴ per metre, path ℓ ~100 m, r — 2–3 R), a thousandth (⚠ estimate of a single case). By day this is barely visible;
     * at night the glow runs up to the veil's brightness
     * ({@link #halo}).
     */
    static final double BEHIND = 0.001;
    /** Radius of the glowing air around a covered ball, in ball radii: farther out the scattered light weakens as 1/r. */
    static final double HALO_SIZE = 3;
    /** Centre of the fireball above the explosion point (in radii): a ground ball is a hemisphere, its bottom in the ground. */
    public static final double BALL_LIFT = 0.45;
    /**
     * Glow on the clouds: the underside of the clouds over the place is lit by the ball (illuminance E = I/h², brightness ≈ albedo·E/π) — a spot
     * of radius {@link #SKY_SPREAD} cloud heights above the place (at one height — a third of the peak, at two — a tenth); the peak against
     * white — no more than SKY_PEAK (in rain the clouds are solid), on a clear night — {@link #SKY_CLEAR} of it. Clouds lower than
     * {@link #SKY_LOW} blocks over the place — counted at that height. Albedo — ⚠ estimate; the spot, the peak and the clear sky — presentation.
     */
    static final double CLOUD_ALBEDO = 0.7, SKY_SPREAD = 1, SKY_PEAK = 0.45, SKY_CLEAR = 0.45, SKY_LOW = 40;

    private static final ArrayDeque<Event> EVENTS = new ArrayDeque<>();
    /**
     * Gone from view beyond {@link #CAP}, whose sound is still travelling to the ear: the rumble lives by the travel time of sound
     * ({@link Event#soundWait}), not by its place in the picture list — in a raid of more than 256 hits an early distant one does not go silent.
     */
    private static final ArrayDeque<Event> SOUNDS = new ArrayDeque<>();
    /** Numbers per frame without allocation: the point {@link Sight#point}, the light {@link Sight#light} and the ball's colour. */
    private static final double[] POINT = new double[2], LIGHT = new double[5], BB = new double[4];
    /** Brightest body of the last frame (for the log): core, glare and veil in pixels, overexposure, share above the terrain. */
    private static double[] BRIGHTEST = new double[5];
    private static final float[] TINT = new float[3];
    /** Last client pre-tick: the age of an ordinary effect does not depend on the order of post-tick listeners. */
    private static long clock;
    private static ViewRays viewRays;
    /** Last distant sound — for the scenario log. */
    private static Outdoor.Heard lastHeard;
    private static double lastDistance;
    private static long lastDelay;

    private FarBlasts() {}

    /** One explosion: where, what kind, its cloud (the model or the bomb's former picture), its random seed and the last terrain ray. */
    private static final class Event implements SmokeGrid.Source, ShapeTrack.Model {
        final ClientLevel level;
        /** What exploded: the sound by charge. */
        final BlastSource source;
        /** Cloud by model. */
        final CloudModel model;
        /** Base: the impact point; for an underground bomb — where the cloud came out (surface, shaft mouth, sinkhole). */
        final double x, y, z;
        final GroundMaterial ground;
        /** Explosion on water: a spray column, crown and water dust ({@link WaterBlast}); null — on land. */
        @Nullable
        final WaterBlast water;
        /** Seed of the explosion: the cloud's billows and the variant of the recorded sound. */
        final long seed;
        final long born;
        /** The packet came closer than {@link #NEAR}: the near picture and sound are present. */
        final boolean near;
        /**
         * Whose rumble is heard at a distance: usually the explosion itself ({@link #source}); for a cloud without its own charge (a bomb's entry into the ground,
         * a collapse of the vault) — the share of the impact energy that went into the air, as a dull thud from underground.
         */
        final BlastSource voice;
        /**
         * Albedo ω' of the dust by channel: surfaces around (wave dust at ground level, the stem), the target's material (crush dust, dust of the
         * cloud — mixed with the first share of {@link CloudModel#capMatterShare}) and the ejecta clods (the curtain — the colour of the material itself:
         * wet clods with humus are darker than dry dust, physics.md front F).
         */
        final float dustR, dustG, dustB, matterR, matterG, matterB;
        /** Curtain of ejecta from loose ground ({@link Ejecta}); null — the target has none. */
        @Nullable
        final Ejecta curtain;
        /** The stem pieces of the frame being emitted ({@link StemRow}). */
        private final StemRow stemRow = new StemRow();
        /** Attenuation of the curtain's grains, in kg of mixture dust ({@link SmokeGrid#dustK} by the clods' colour) per kg of grains. */
        final double curtainK;
        boolean soundPending;
        /**
         * No longer waiting for a sound whose front never reached the ear (the listener moves away faster than sound), in ticks: the sound's path
         * over its whole audible range ({@link BlastSounds#range}).
         */
        final long soundWait;
        /** The ball glows (in the last frame): the block rays to the ball ({@link #clear}) must be updated. */
        boolean glows = true;
        long traced;
        /** From the last ray: by how many blocks it is visible above the source; the path difference through the edge. */
        double hidden, path;
        /** The ball in the drawing is not covered by blocks (share of rays, {@link #clear}): the glare and veil at the eye are not cut by depth. */
        float open = 1;
        /** The cloud's source is still needed (the event is alive). */
        boolean alive = true;
        /** Shock-wave front over time ({@link #front}); null — not computed yet. */
        @Nullable
        ChemicalFront front;
        /** Its ground dust is built off the client thread ({@link CloudModel#later}) and not adopted yet; since when, ns. */
        boolean pending;
        long pendingNanos;

        Event(ClientLevel level, BlastSource source, CloudModel model, double x, double y, double z, GroundMaterial ground, long seed,
              boolean near, BlastSource voice, @Nullable Resent resent) {
            this.level = level;
            this.source = source;
            this.voice = voice;
            this.soundWait = (long) Math.ceil(BlastSounds.range(voice) / Acoustics.SPEED);
            this.model = model;
            this.x = x;
            this.y = y;
            this.z = z;
            this.ground = ground;
            this.water = ground.isWater() && source.chargeKg() > 0 ? water(level, new Vec3(x, y, z), source.chargeKg(), model.air,
                    model.heldSoot) : null;
            this.seed = seed;
            // a resent strike happened before the client knew it: it is that old now; its far rumble is still to come only
            // while its front has not yet reached the ear (FarBlasts.cloud decides)
            this.born = BlastTime.ticks() - (resent == null ? 0 : resent.ticks());
            this.near = near;
            this.soundPending = !near;
            // Fuel in the crater burns as fire on the server's blocks: its smoke and sound come with it in a packet (BlastEffects.fuelFire)
            float[] dust = dustColour(ground);
            dustR = SmokeGrid.dustAlbedo(dust[0]);
            dustG = SmokeGrid.dustAlbedo(dust[1]);
            dustB = SmokeGrid.dustAlbedo(dust[2]);
            BlastTarget.Matter m = model.target.matter();
            matterR = SmokeGrid.dustAlbedo(m.r);
            matterG = SmokeGrid.dustAlbedo(m.g);
            matterB = SmokeGrid.dustAlbedo(m.b);
            curtain = curtain(model, source);
            // the curtain is the crater's fine grains (clods are particles, Ejecta), the same dry fines as the dust (dustColour): coloured
            // as the soil block, its 8 jets read as black legs at 2–5 s, where Mk-82 shows a light dust ring (shape-report round 5)
            curtainK = curtain == null ? 0 : m.extinction() / SmokeGrid.dustK(dustR, dustG, dustB);
        }

        double distanceTo(Vec3 p) {
            double dx = x - p.x, dy = y + LIFT - p.y, dz = z - p.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        /** To the explosion point, in blocks: the front goes out from it, as for the near sound ({@code BlastEffects.Timeline}). */
        double blastDistanceTo(Vec3 p) {
            double dx = x - p.x, dy = y - p.y, dz = z - p.z;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }

        /** Front of this explosion ({@link #arrivalTicks(ChemicalFront, double)}); for an underground bomb or one without a charge — null. */
        @Nullable
        ChemicalFront front() {
            if (front == null && !source.underground() && source.chargeKg() > 0) front = ChemicalFront.cached(source.chargeKg(), source.surface());
            return front;
        }

        /** Front of the rumble ({@link #voice}): for the explosion itself its front; for a share from underground — at the speed of sound. */
        @Nullable
        ChemicalFront soundFront() {
            return voice == source ? front() : null;
        }

        /** How many ticks the event lives (the cloud is visible). */
        double life() {
            // the ground dust still being built: its cloud is young
            if (!model.ready()) return Double.POSITIVE_INFINITY;
            // Water dust, foam and the blast wave on water live longer than the cloud without crater dust
            return Math.max(model.life(), water == null ? 0 : Math.max(water.mistLife(), water.waterLife())) * 20;
        }

        /** How many ticks the fireball glows (0 — no ball). */
        double ballTicks() {
            return model.fireSeconds * 20;
        }

        /** Largest radius of the fireball, in blocks (half-size of its picture). */
        double ballRadius() {
            return Math.max(0.5 * model.fuelBall, model.heBall);
        }

        /** Height of the ball's centre above the base on tick age, in blocks. */
        double ballHeight(double age) {
            return model.ballHeight(age / 20);
        }

        /**
         * Brightness of the ball on tick age against a white screen by day (without the eye's adaptation): the spectrum of the gas temperature,
         * emissivity — from the model's energy budget.
         */
        double brightness(double age) {
            model.ballLight(age / 20, BB);
            return BB[3];
        }

        /**
         * Light of the source on tick age ({@link CloudModel#emittedLight}), without exposure and the day/night background.
         */
        double emitted(double age) {
            model.emittedLight(age / 20, BB);
            return BB[3];
        }

        /** Colour of the ball's light on tick age (largest channel — 1). */
        float[] colour(double age) {
            model.ballLight(age / 20, BB);
            double m = Math.max(BB[0], Math.max(BB[1], BB[2]));
            for (int i = 0; i < 3; i++) TINT[i] = (float) (BB[i] / Math.max(m, 1e-12));
            return TINT;
        }

        @Override
        public boolean ended() {
            return !alive || level != Minecraft.getInstance().level;
        }

        double capMatterShare(double t) {
            // before its ground dust is here the cloud's dust is its crater's alone
            if (!model.ready()) return 1;
            return model.capMatterShare(t);
        }

        /** Its volume slot in the view being drawn ({@link Slot}; each secondary view swaps in its own, {@link ViewState}). */
        Slot slot = new Slot();
        /** The volume's shape over its age (base-relative, {@link #volShape}). */
        final ShapeTrack vol = new ShapeTrack();
        /** The ground under its low dust ({@link #lowGround}). */
        final LowGround low = new LowGround();
        /** Among this frame's most overdue rebuilds ({@link #volPlan}). */
        boolean volGo;

        /** The share its volume draws: its clumps go to the matter rows at the rest ({@code Sink.hero}). */
        @Override
        public double heroShare() {
            return slot.volumeShare;
        }

        /** The model's volume shape at an age ({@link ShapeTrack}). */
        @Override
        public boolean write(double age, float[] out) {
            double share = capMatterShare(age);
            CAP_W[0] = mix(matterR, dustR, (float) share);
            CAP_W[1] = mix(matterG, dustG, (float) share);
            CAP_W[2] = mix(matterB, dustB, (float) share);
            STEM_W[0] = dustR; STEM_W[1] = dustG; STEM_W[2] = dustB;
            SKIRT_W[0] = matterR; SKIRT_W[1] = matterG; SKIRT_W[2] = matterB;
            return HeroShape.write(model, age, CAP_W, STEM_W, SKIRT_W, seed, true, HeroShape.SKIRT_FINE, out, 0);
        }

        /** {@link #crater}'s reading this tick, and its tick. */
        private double craterBottom = Double.MAX_VALUE;
        private long craterRead = Long.MIN_VALUE;

        /**
         * The floor of the crater the burst dug at its base ({@link CloudModel#crater}), world y: the lowest ground over it as the
         * client's chunks hold it now (motion-blocking: water stops dust as ground does), read at most once a tick; it is dug,
         * falls in and floods after the blast arrived, and a shaft beneath it (a bomb's bore, an earlier bomb's cavity) is part
         * of it. {@link Double#MAX_VALUE}: no crater, or none of its columns loaded (no chunk: nobody stands at it).
         */
        double crater() {
            long now = BlastTime.ticks();
            if (now == craterRead) return craterBottom;
            craterRead = now;
            craterBottom = craterFloor(level, x, z, model.crater);
            return craterBottom;
        }

        @Override
        public long seed() {
            return seed;
        }

        /** Above the terrain that blocks the explosion point at a distance (the last ray, {@link #trace}). */
        @Override
        public double visible(double wy, double r) {
            return FarBlasts.visible(wy - y, r, hidden > 0 ? LIFT + hidden : 0);
        }

        private double sourceAge(double seconds) {
            // Only the fractional tick comes from SmokeGrid; its post-tick counter may already have advanced at birth.
            return BlastTime.seconds(BlastTime.ticks(), born, 20 * (seconds - SmokeGrid.seconds(0)));
        }

        @Override
        public double age(double seconds) { return sourceAge(seconds); }

        @Override
        public void maintain(double seconds) {
            if (model.ready()) model.maintain(sourceAge(seconds));
        }

        @Override
        public boolean bounds(double seconds, ua.zentix.incoming.client.fx.smoke.SmokeBounds out) {
            double t = sourceAge(seconds);
            // a cloud whose ground dust is still being built ({@link CloudModel#later}): its condensation, curtain and water
            if (model.ready()) model.bounds(t, level.getMinBuildHeight() - y, level.getMaxBuildHeight() - y, out);
            model.condensationBounds(t, out);
            if (curtain != null) curtain.bounds(t, out);
            if (water != null) water.bounds(t, out, 0, water.depth, 0);
            out.move(x, y, z);
            return true;
        }

        @Override
        public boolean budgeted() { return true; }

        /** On water its matter lies over the surface the jets start at ({@link SmokeGrid.Source#floor}). */
        @Override
        public double floor() {
            return water == null ? Double.NEGATIVE_INFINITY : y + water.depth;
        }

        /** Cloud source: the model's clumps in the world, the condensation cloud and the explosion's spray on water. */
        @Override
        public boolean emit(double seconds, SmokeGrid.Sink sink) {
            if (!alive || level != Minecraft.getInstance().level) return false;
            double t = sourceAge(seconds);
            // smoke matter probe (off: the sink itself): the young cloud's share while the puffs take its matter
            double keep = ua.zentix.incoming.client.fx.probe.SmokeProbe.ON ? ua.zentix.incoming.client.fx.probe.SmokeProbe.keep(seed)
                    : ua.zentix.incoming.client.fx.grid.GridProbe.ON ? ua.zentix.incoming.client.fx.grid.GridProbe.keep(seed) : 1;
            SmokeGrid.Sink out = keep < 1 ? ua.zentix.incoming.client.fx.smoke.ProbeSeeds.faded(sink, keep) : sink;
            boolean ready = model.ready();
            if (ready && t >= Math.max(model.life(), water == null ? 0 : water.mistLife())) return false;
            // a land cloud wholly drawn by its volume (hero.glsl) emits no cap, stem, skirt or ground clumps; otherwise they go to the
            // matter rows at the share it leaves (heroShare: a slot fading, a cloud past the slot cap), so the cloud is drawn for its
            // whole life. Curtain, condensation and water, and a water strike's cloud, go to the matter rows (MatterRows)
            // (with the probe drawing this strike its puffs carry the cloud: no clumps to emit at zero share)
            if (ready && keep > 0 && t < model.life() && !(water == null && slot.volumeShare >= 1 - 1e-4)) {
                double share = model.capMatterShare(t);
                float cr = mix(matterR, dustR, share), cg = mix(matterG, dustG, share), cb = mix(matterB, dustB, share);
                LowGround.Surface under = model.buoyancy > 0 ? null : FarTerrain.dust(level)::at;
                model.blobs(t, new CloudModel.Blobs() {
                    @Override
                    public void slot(int id) {
                        out.slot(id);
                    }

                    @Override
                    public void blob(double bx, double by, double bz, double sh, double sv, double soot, double dustKg, double water, double kelvin,
                                     double rise) {
                        out.hero(true);
                        if (under != null) {
                            // dust raised without heat is ground dust on every path (HeroShape lays it as its low part): its clump
                            // lies on the ground under it at its seen share (HeroShape.HEATLESS_FINE), never at the height it started
                            double[] c = HeroShape.cold(under, x + bx, y + by, z + bz, sh, sv, y - model.hob);
                            out.blob(c[0], c[1], c[2], sh, sv, soot, dustKg * HeroShape.HEATLESS_FINE, water, dustR, dustG, dustB, kelvin, 0);
                            return;
                        }
                        // presentation: the cap's soot drawn in soot's colour by its seen share, the rest as cap dust of the same
                        // extinction (CloudModel.CAP_SOOT_SEEN), as the volume draws it
                        out.blob(x + bx, y + by, z + bz, sh, sv, CloudModel.seenSoot(soot), dustKg + CloudModel.sootAsDust(soot, SmokeGrid.dustK(cr, cg, cb)),
                                water, cr, cg, cb, kelvin, rise);
                    }

                    @Override
                    public void ground(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                        out.hero(true);
                        out.blob(x + bx, y + by, z + bz, sh, sv, 0, dustKg, 0, dustR, dustG, dustB, kelvin, 0);
                    }

                    @Override
                    public void crushed(double bx, double by, double bz, double sh, double sv, double dustKg, double kelvin) {
                        out.hero(true);
                        // the skirt's seen share (HeroShape.SKIRT_FINE), as the volume draws it: one drawn matter on every path
                        // (at the model's whole mass the rows drew it 20 times denser than the volume)
                        out.blob(x + bx, y + by, z + bz, sh, sv, 0, dustKg * HeroShape.SKIRT_FINE, 0, matterR, matterG, matterB, kelvin, 0);
                    }

                    @Override
                    public void tube(double ax, double ay, double az, double sa, double massA, double bx, double by, double bz, double sb,
                                     double massB, double kelvin, double rise) {
                        stemRow.add(ax, ay, az, sa, 0, massA, bx, by, bz, sb, 0, massB, kelvin, rise);
                    }

                    // the stem with its soot (CloudModel.STEM_SOOT): one row of both matters ({@link StemRow})
                    @Override
                    public void stem(double ax, double ay, double az, double sa, double sootA, double massA, double bx, double by, double bz, double sb,
                                     double sootB, double massB, double kelvin, double rise) {
                        stemRow.add(ax, ay, az, sa, sootA, massA, bx, by, bz, sb, sootB, massB, kelvin, rise);
                    }
                });
                out.hero(true);
                stemRow.flush(out, x, y, z, dustR, dustG, dustB);
            }
            out.hero(false);
            // each group keeps its own numbers ({@link SmokeGrid.Sink#slot}): the cloud's changing count must not renumber them
            // (curtain, condensation and water go to the sink itself: the probe's puffs carry only the model's clumps)
            if (curtain != null && t < curtain.life) curtainClubs(curtain, t, seed, x, y, z, curtainK, dustR, dustG, dustB, sink);
            sink.slot(SLOT_CONDENSATION);
            if (t < model.condensationSeconds()) condensation(t, sink);
            // Jets come out of the surface, even when the charge itself is under it.
            // each jet drawn by the strike's seed (WaterBlast.jetLook, band): a crown, not a box
            // the quenched ball's soot rides the column and its surge (CloudModel.waterSoot)
            if (water != null) water.blobs(t, sink, x, y + water.depth, z, seed, SLOT_WATER, model.waterSoot(t));
            return true;
        }

        /** Water follows the pressure history, rather than appearing at the final radius in the first frame. */
        private void condensation(double t, SmokeGrid.Sink out) {
            model.condensation(t, (bx, by, bz, sh, sv, soot, dust, water, kelvin, rise) ->
                    out.blob(x + bx, y + by, z + bz, sh, sv, 0, 0, water, 0.95f, 0.95f, 0.95f, kelvin, rise));
        }

    }

    /**
     * Colour of the thick explosion dust on screen: ground dust is dry fine grains (finer than ~50 µm), and a thick layer of them is lighter
     * than the ground itself: the block's colour is damp soil with humus and coarse grains, which absorb more (fine
     * mineral dust has a single-scattering albedo at 550 nm of 0.9–0.97, Dubovik et al., J. Atmos. Sci. 59, 2002).
     * The ground under the impact is taken as the same dry loamy sand as for the nuke ({@code DustModel.Surface.REFERENCE}) —
     * and dust of the same colour as the nuke's dust wall ({@code NukePall.DUST}); sand and snow — their own (lighter). In 3.5.0 dust
     * was coloured with the ground block's colour — a dark, almost black disc at the ground (F3).
     */
    public static float[] dustColour(GroundMaterial ground) {
        if (ground == GroundMaterial.SAND || ground == GroundMaterial.SNOW) return new float[]{ground.r, ground.g, ground.b};
        double[] d = ua.zentix.incoming.client.nuclear.NukePall.DUST;
        return new float[]{(float) d[0], (float) d[1], (float) d[2]};
    }

    /**
     * Curtain of ejecta from the crater at the target, from loose ground ({@link BlastTarget.Family#SOIL}): the crater by the law for the
     * material's soil, ejecta —
     * its mass without the dust that went into the air ({@link CloudModel#DUST_LOFTED}), as clods — the share of the matter ({@link Ejecta}). No
     * curtain — null.
     */
    @Nullable
    static Ejecta curtain(CloudModel model, BlastSource source) {
        BlastTarget t = model.target;
        if (t.family() != BlastTarget.Family.SOIL || source.underground() || source.chargeKg() <= 0) return null;
        double r = ua.zentix.incoming.nuclear.model.CraterModel.chargeRadius(source.chargeKg(), t.material().soil());
        Ejecta e = new Ejecta(r, t.ballistic(source.chargeKg()), t.matter().clods);
        return e.grains > 0 ? e : null;
    }

    /**
     * Clumps of the ejecta curtain {@code c} at age t with base (x, y, z): jets as segments, grains as dust with the same
     * attenuation ({@code k} — kg of mixture dust per kg of grains, albedo ω' of its dry fine grains, the dust's), impact frames into dust by the share of the
     * curtain's life (up to
     * nine tenths on the ground); then, at the receiver, a smoke cloud again.
     */
    static void curtainClubs(Ejecta c, double t, long seed, double x, double y, double z, double k, float r, float g, float b, SmokeGrid.Sink out) {
        c.jets(t, seed, new Ejecta.Jets() {
            @Override
            public void jet(double jx, double jy, double jz, double ax, double ay, double az, double sigma, double kg) {
                out.segment(x + jx, y + jy, z + jz, ax, ay, az, sigma, sigma, 0, kg * k, 0, r, g, b, CloudModel.T_AIR_K, 0);
            }

            // a landed jet must not renumber the ones still flying
            @Override
            public void slot(int id) {
                out.slot(SLOT_CURTAIN + id);
            }
        });
    }

    /** Clump identities after the cloud model's ({@link CloudModel#SLOTS}): curtain jets, condensation, water ({@link WaterBlast#SLOTS}). */
    static final int SLOT_CURTAIN = CloudModel.SLOTS, SLOT_CONDENSATION = SLOT_CURTAIN + Ejecta.SLOTS, SLOT_WATER = SLOT_CONDENSATION + 64;

    /**
     * The stem of a cloud as one tapered segment along its axis ({@code SmokeGrid.Sink#segment}), from its pieces' foot to their
     * top, with their soot and dust and their mean σ, tapered from the foot's σ to the top's ({@code CloudModel.stemSigma}): the
     * matter rows' capsule of the stem.
     */
    static final class StemRow {
        private double ax, ay, az, bx, by, bz, sigma, soot, dust, kelvin, rise, length, foot, top;
        private int pieces;

        void add(double ax, double ay, double az, double sa, double sootA, double dustA, double bx, double by, double bz, double sb, double sootB,
                 double dustB, double kelvin, double rise) {
            double len = Math.sqrt((bx - ax) * (bx - ax) + (by - ay) * (by - ay) + (bz - az) * (bz - az));
            if (pieces++ == 0) {
                this.ax = ax;
                this.ay = ay;
                this.az = az;
                sigma = soot = dust = this.kelvin = this.rise = length = 0;
                foot = sa;
            }
            this.bx = bx;
            this.by = by;
            this.bz = bz;
            top = sb;
            soot += 0.5 * (sootA + sootB) * len;
            dust += 0.5 * (dustA + dustB) * len;
            sigma += 0.5 * (sa + sb) * len;
            this.kelvin += kelvin * len;
            this.rise += rise * len;
            length += len;
        }

        /** The row into {@code out} at the cloud's place (x, y, z), dust of albedo (r, g, b); then empty for the next frame. */
        void flush(SmokeGrid.Sink out, double x, double y, double z, float r, float g, float b) {
            if (pieces == 0) return;
            pieces = 0;
            if (!(length > 0) || soot + dust <= 0) return;
            double s = sigma / length, taper = foot > 0 && top > 0 ? top / foot : 1;
            out.slot(CloudModel.SLOT_STEM);
            out.segment(x + 0.5 * (ax + bx), y + 0.5 * (ay + by), z + 0.5 * (az + bz), 0.5 * (bx - ax), 0.5 * (by - ay), 0.5 * (bz - az), s, s, taper,
                    soot, dust, 0, r, g, b, kelvin / length, rise / length);
        }
    }

    /** Albedo of a mix of two dusts: share {@code share} of the first (by attenuation). */
    static float mix(float a, float b, double share) {
        return (float) (b + (a - b) * Math.clamp(share, 0, 1));
    }

    /**
     * What the charge hit ({@link BlastTarget}): the packet's material and the support at the impact face from the packet
     * ({@link S2C.Blast.Support}) —
     * the server's breach computes it by the same rule that removes a slab, with a ray along the face's normal
     * ({@code warhead.SlabBreach#support}):
     * a slab over a void is one, and only one, that the server breaches, at any distance (the client has no blocks far away, the server has
     * them); the charge's place on the face and the normal — the axis of the hole and the spall. There is no support in
     * the packet (a replay from before this field, an explosion without a server, a charge not applied to a barrier) — by the material's
     * matter, the support
     * is solid.
     */
    static BlastTarget target(S2C.Blast p, GroundMaterial material, double tnt, double hob) {
        // the charge lies on the face: the explosion point is behind it along the normal by lift (the aim point — half a block into the block)
        return p.support().map(s -> BlastTarget.of(material, s.loose(), s.slab(), s.breach(), p.pos().subtract(s.normal().scale(s.lift())),
                        s.normal()))
                .orElseGet(() -> BlastTarget.of(material, tnt, hob));
    }

    /** An explosion packet closer than {@link #NEAR} to the camera: particles draw it and the near model voices it. */
    public static boolean near(Vec3 pos) {
        return camera().distanceTo(pos) <= NEAR;
    }

    /**
     * An explosion packet arrived (light at once, sound when it arrives): the cloud by the model ({@link BlastSource}, air — by the light of
     * day, weather and biome at the explosion's place) — a cloud source near the camera and the picture here. An underground bomb —
     * the former picture.
     * The model's cloud — for whoever draws the explosion up close (null — the bomb, or no world).
     */
    @Nullable
    public static CloudModel add(S2C.Blast p) {
        return add(p, null);
    }

    /**
     * A strike the client did not see happen ({@code ClientStrikeClouds}: a late join, a replay seek): its cloud, without
     * flash or sound, at its age {@code resent}, in the air of its moment and over the ground as it was before the crater.
     * Live packets ({@code resent} null) read the air and ground now.
     */
    public record Resent(long ticks, ua.zentix.incoming.util.Air air, float surface) {}

    /** {@link #add(S2C.Blast)} for a resent strike ({@link Resent}) or a live one ({@code resent} null). */
    @Nullable
    public static CloudModel add(S2C.Blast p, @Nullable Resent resent) {
        long from = System.nanoTime();
        try {
            return blast(p, resent);
        } finally {
            built(from);
        }
    }

    @Nullable
    private static CloudModel blast(S2C.Blast p, @Nullable Resent resent) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        Vec3 pos = p.pos();
        BlastSource source = BlastSource.of(p);
        GroundMaterial ground = GroundMaterial.byId(p.material());
        if (p.kind() == S2C.Blast.BUNKER) {
            // underground bomb: broke through to the surface — the cloud of the share of the charge that went into the air, over the crater (dust — the
            // crater's ejected ground); deeper — the cloud from the shaft comes in its own packet (S2C.Vent)
            ua.zentix.incoming.warhead.BuriedBlast law = BlastSource.law(pos.y, p.surfaceY());
            if (!law.breaches()) return null;
            Vec3 top = new Vec3(pos.x, p.surfaceY(), pos.z);
            CloudModel.Air air = air(level, pos, resent);
            GroundDust.Ground around = ground(level, top, p.around());
            Executor worker = dustWorker();
            CloudModel model = (worker == null ? CloudModel.buried(source, air, law, ground.isWater(), around)
                    : CloudModel.buried(source, air, law, ground.isWater(), around, worker))
                    .ejecta(law, GroundMaterial.sample(level, net.minecraft.core.BlockPos.containing(top)));
            return cloud(level, source, model, top, ground, p.seed(), source, resent);
        }
        // The impact is on whatever is under the point (ground, roof, wall — it does not matter; above a craft in the air — the terrain far below): what
        // is around, and at what height, is seen from the top blocks (ground); what it hit and whether there is a void behind it — the server's
        // breach along the axis of impact (the support in the packet, target)
        long t0 = System.nanoTime();
        double hob = overSurface(level, pos, resent);
        BlastTarget target = target(p, ground, source.chargeKg(), hob);
        CloudModel.Air air = air(level, pos, resent);
        long t1 = System.nanoTime();
        GroundDust.Ground around = ground(level, pos, p.around());
        long t2 = System.nanoTime();
        CloudModel model = model(source, air, target, hob, around);
        long t3 = System.nanoTime();
        try {
            return cloud(level, source, model, pos, ground, p.seed(), source, resent);
        } finally {
            long t4 = System.nanoTime();
            PART_NANOS[0] += t1 - t0;
            PART_NANOS[1] += t2 - t1;
            PART_NANOS[2] += t3 - t2;
            PART_NANOS[3] += t4 - t3;
            partBlasts++;
        }
    }

    /**
     * Client-thread time of a ground blast's arrival by part since the last {@link #buildDescribe}, ns: height, target and air;
     * the surroundings ({@link #ground}); the model ({@link CloudModel#later}: its ball, flash, rise and fuel, and the relief read
     * ahead for its skirt, {@link CloudModel#clientNanos}); the event ({@link #cloud}: ejecta, water, condensation, light).
     */
    private static final long[] PART_NANOS = new long[4];
    private static int partBlasts;

    /** An arriving blast's cloud: its ground dust built on the {@link #dustWorker}, or here when there is none. */
    private static CloudModel model(BlastSource source, CloudModel.Air air, BlastTarget target, double hob, GroundDust.Ground around) {
        Executor worker = dustWorker();
        return worker == null ? new CloudModel(source, air, target, hob, around) : CloudModel.later(source, air, target, hob, around, worker);
    }

    /**
     * Builds arriving clouds' ground dust off the client thread ({@link CloudModel#later}; adopted at the next frame,
     * {@link #frame}): one named daemon thread, two from eight cores, each leaving after 30 s idle. Inline (null) with
     * {@code -Dincoming.dust.inline=true} and in a Flashback export, whose frames must not depend on a worker's timing.
     */
    @Nullable
    private static Executor dustWorker() {
        if (DUST_INLINE || ua.zentix.incoming.compat.FlashbackReplay.exporting()) return null;
        return DUST;
    }

    private static final boolean DUST_INLINE = Boolean.getBoolean("incoming.dust.inline");
    /**
     * One thread below eight cores, two from eight: a build takes ~7–10 ms (a Grad on llvmpipe), so one thread drains a 40-rocket
     * salvo in ~0.4 s, inside the adoption deadline ({@link #adopt}); at most a quarter of the cores, the rest left to the render
     * thread, Minecraft's chunk builders and the integrated server. One below normal priority: where the system honours it
     * (Windows; Linux only with thread priorities enabled), render and chunk work go first, and the deadline bounds the wait.
     */
    private static final Executor DUST = dustPool(Math.clamp(Runtime.getRuntime().availableProcessors() / 4, 1, 2));

    private static java.util.concurrent.ThreadPoolExecutor dustPool(int threads) {
        java.util.concurrent.atomic.AtomicInteger n = new java.util.concurrent.atomic.AtomicInteger();
        java.util.concurrent.ThreadPoolExecutor pool = new java.util.concurrent.ThreadPoolExecutor(threads, threads, 30, java.util.concurrent.TimeUnit.SECONDS,
                new java.util.concurrent.LinkedBlockingQueue<>(), r -> {
                    Thread t = new Thread(r, "Incoming Dust" + (threads > 1 ? " " + n.incrementAndGet() : ""));
                    t.setDaemon(true);
                    t.setPriority(Thread.NORM_PRIORITY - 1);
                    return t;
                });
        pool.allowCoreThreadTimeOut(true);
        return pool;
    }

    /**
     * The cloud of model {@code model} of explosion {@code source} with its base at {@code at}: an event — the client's cloud source (its
     * volume and matter rows draw it), its ball and light, the rumble far away. Returns the model.
     */
    public static CloudModel cloud(ClientLevel level, BlastSource source, CloudModel model, Vec3 at, GroundMaterial ground, long seed) {
        return cloud(level, source, model, at, ground, seed, source);
    }

    /**
     * As {@link #cloud(ClientLevel, BlastSource, CloudModel, Vec3, GroundMaterial, long)}, but the rumble at a distance — from
     * {@code voice} ({@link Event#voice}): for a cloud without a charge of its own, the event's sound is the voice's own.
     */
    public static CloudModel cloud(ClientLevel level, BlastSource source, CloudModel model, Vec3 at, GroundMaterial ground, long seed,
                                   BlastSource voice) {
        return cloud(level, source, model, at, ground, seed, voice, null);
    }

    /** Same for a strike resent at its age ({@link Resent}), or a live one ({@code resent} null). */
    public static CloudModel cloud(ClientLevel level, BlastSource source, CloudModel model, Vec3 at, GroundMaterial ground, long seed,
                                   BlastSource voice, @Nullable Resent resent) {
        Event e = new Event(level, source, model, at.x, at.y, at.z, ground, seed, near(at), voice, resent);
        if (!model.ready()) {
            e.pending = true;
            e.pendingNanos = System.nanoTime();
        }
        // a resent strike's rumble plays only if its front is still on the way to the ear (a player out of a portal 2 s
        // after a hit 3 km away hears it at 8.7 s), never one that has passed
        if (resent != null && e.soundPending) e.soundPending = stillHeard(e.soundFront(), e.blastDistanceTo(camera()), resent.ticks());
        trace(e, FarTerrain.of(level), camera());
        clear(e, camera(), resent == null ? 0 : resent.ticks());
        admit(EVENTS, e, CAP, old -> {
            old.alive = false;
            old.model.cancel();
            if (old.soundPending) SOUNDS.addLast(old);
        });
        SmokeGrid.add(e);
        // smoke matter probe (off by default): the strike seeds its puffs once the model's ground dust is built
        if (ua.zentix.incoming.client.fx.probe.SmokeProbe.ON) ua.zentix.incoming.client.fx.probe.SmokeProbe.strike(e.seed, model,
                new ua.zentix.incoming.client.fx.smoke.ProbeSeeds.Look(e.dustR, e.dustG, e.dustB, e.matterR, e.matterG, e.matterB), e.born, at.x, at.y,
                at.z, at.y - model.hob);
        // smoke probe P1, the matter grid (off by default): the strike's grid starts once the model's ground dust is built
        if (ua.zentix.incoming.client.fx.grid.GridProbe.ON) ua.zentix.incoming.client.fx.grid.GridProbe.strike(e.seed, model,
                new ua.zentix.incoming.client.fx.smoke.ProbeSeeds.Look(e.dustR, e.dustG, e.dustB, e.matterR, e.matterG, e.matterB), e.born, at.x, at.y,
                at.z, at.y - model.hob);
        return model;
    }

    /** A strike {@code ageTicks} old, {@code d} blocks from the ear: its front ({@link #arrivalTicks}) has not reached it yet. */
    static boolean stillHeard(@Nullable ChemicalFront front, double d, long ageTicks) {
        return arrivalTicks(front, d) > ageTicks;
    }

    /** {@code e} goes to the end of {@code events}; beyond {@code cap} the first one goes to {@code gone} (picture — yes, sound — on its own schedule). */
    static <E> void admit(ArrayDeque<E> events, E e, int cap, java.util.function.Consumer<E> gone) {
        if (events.size() >= cap) gone.accept(events.pollFirst());
        events.addLast(e);
    }

    /**
     * Ticks from the explosion until the front arrives {@code d} blocks from the explosion point — one law for the near sound, the far
     * and the visible ring: {@link ChemicalFront} (Kinney–Graham and Rankine–Hugoniot, faster than sound near the blast); without its own wave
     * ({@code front} null) — at the speed of sound.
     */
    public static double arrivalTicks(@Nullable ChemicalFront front, double d) {
        return front == null ? d / Acoustics.SPEED : 20 * front.arrivalSeconds(d);
    }

    /**
     * An airburst ({@code S2C.Intercept}: an air-defence missile's warhead, charge {@code source}) — the same model cloud
     * as for a ground explosion, at its own height above the terrain ({@link #heightAbove}): no crater, the wave's dust — by the pressure at
     * the ground (at flight height there is not enough of it to tear up ground), no fuel; flash, product ball, a small soot cloud, rumble
     * at a distance. The model's cloud — for whoever draws the burst up close (null — no world).
     */
    @Nullable
    public static CloudModel airburst(Vec3 pos, BlastSource source, long seed) {
        return airburst(pos, source, seed, null);
    }

    /** Same for a burst resent at its age ({@link Resent}), or a live one ({@code resent} null). */
    @Nullable
    public static CloudModel airburst(Vec3 pos, BlastSource source, long seed, @Nullable Resent resent) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return null;
        long from = System.nanoTime();
        try {
            return airburst(level, pos, source, seed, resent);
        } finally {
            built(from);
        }
    }

    private static CloudModel airburst(ClientLevel level, Vec3 pos, BlastSource source, long seed, @Nullable Resent resent) {
        double hob = heightAbove(level, pos);
        return cloud(level, source, model(source, air(level, pos, resent), BlastTarget.of(GroundMaterial.STONE, source.chargeKg(), hob), hob,
                ground(level, pos, java.util.Optional.empty())), pos, GroundMaterial.STONE, seed, source, resent);
    }

    /**
     * What lies around the place {@code pos} by sectors and radii ({@link DustGround}, up to 48 m): the column's dust top (the
     * {@code MOTION_BLOCKING} top; under a canopy the first solid below it: permeable foliage does not stand in for the forest
     * floor) in the middle of the sector at this radius, its class and the height of its top above {@code pos}: a roof, a street or
     * a slope. Loose: ground without sod, sand, gravel, snow, farmland; sod and foliage hold the ground under them; the rest
     * (stone, brick, planks, metal): hard, on it only settled dust; water: no dust. Read from the client's chunk; where it has
     * none, from the server's measurement of the same columns at the blast ({@code around}: beyond the client's view and in a
     * replay); where neither, as for the nuke: bare ground ({@code Surface.REFERENCE}) at the map tile's height, or unknown (a flat
     * surface at the blast's height above what is under the point, lower). The terrain the layer runs down to anywhere is the
     * same top ({@link FarTerrain}: the client's chunks, farther out the map tiles), and where those are unknown the server's
     * nearest measured column. Logs, roofs, rock and water stop the flow alike.
     */
    static ua.zentix.incoming.client.fx.smoke.GroundDust.Ground ground(ClientLevel level, Vec3 pos, java.util.Optional<S2C.Blast.Around> around) {
        int bands = DustGround.BANDS.length;
        short[] measured = around.map(S2C.Blast.Around::cells).filter(c -> c.length == DustGround.SECTORS * bands).orElse(null);
        short[] cells = new short[DustGround.SECTORS * bands];
        double[] tiles = new double[cells.length];
        Sightline.Heights relief = FarTerrain.dust(level);
        for (int k = 0; k < DustGround.SECTORS; k++)
            for (int b = 0; b < bands; b++) {
                int x = DustGround.x(pos, k, b), z = DustGround.z(pos, k, b), i = k * bands + b;
                net.minecraft.world.level.chunk.LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
                cells[i] = chunk != null ? DustGround.read(chunk, x, z) : measured != null ? measured[i] : DustGround.UNKNOWN;
                tiles[i] = DustGround.known(cells[i]) ? Double.NaN : relief.at(x, z);
            }
        return ua.zentix.incoming.client.fx.smoke.GroundDust.Ground.read(cells, tiles, pos.y,
                (dx, dz) -> relief.at((int) Math.floor(pos.x + dx), (int) Math.floor(pos.z + dz)), measured);
    }

    /** Ground under sod on top: dust is there below, but the sod holds it (tear-off from 3 m/s). */
    public static boolean sod(net.minecraft.world.level.block.state.BlockState s) {
        return ua.zentix.incoming.nuclear.material.DustMaterial.sod(s);
    }

    /** Whether the ground on top is loose: a weak wind tears dust off it. */
    public static boolean loose(net.minecraft.world.level.block.state.BlockState s) {
        return ua.zentix.incoming.nuclear.material.DustMaterial.loose(s);
    }

    /**
     * Height of a ground explosion above what is directly under the point, m: the top of the column ({@link FarTerrain}: the client's chunk —
     * with crowns
     * and buildings, farther out the map tiles); a hit on a roof, wall or slope — 0 (contact: the charge crushes what it hit), above
     * a craft in the sky — the height above the terrain. A wall impact point lies on its face — columns on both sides of the face (in
     * a half-block), the highest is taken. If we know nothing — 0: the packet names the explosion as ground.
     */
    static double overSurface(ClientLevel level, Vec3 pos) {
        return overSurface(FarTerrain.dust(level), pos);
    }

    /** Same, for a resent strike over the ground the server measured before its crater ({@link Resent#surface}). */
    static double overSurface(ClientLevel level, Vec3 pos, @Nullable Resent resent) {
        return resent == null || Float.isNaN(resent.surface()) ? overSurface(level, pos) : Math.max(0, pos.y - resent.surface());
    }

    /** Same, by heights {@code heights} (the first air above the top of the column). */
    static double overSurface(Sightline.Heights heights, Vec3 pos) {
        double ground = Double.NaN;
        for (int[] d : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            double h = heights.at((int) Math.floor(pos.x + 0.5 * d[0]), (int) Math.floor(pos.z + 0.5 * d[1]));
            if (!Double.isNaN(h) && !(h <= ground)) ground = h;
        }
        return Double.isNaN(ground) ? 0 : Math.max(0, pos.y - ground);
    }

    /**
     * Height of a point above the terrain under it, m: the client's chunk (heightmap {@code MOTION_BLOCKING} — with crowns and buildings),
     * farther out — the map's terrain tiles ({@link FarTerrain}); if we know nothing — above sea level.
     */
    static double heightAbove(ClientLevel level, Vec3 pos) {
        int x = (int) Math.floor(pos.x), z = (int) Math.floor(pos.z);
        double ground = FarTerrain.dust(level).at(x, z);
        // a tile column under leaves whose ground its source did not measure: the canopy's top, not the sea
        if (Double.isNaN(ground)) ground = FarTerrain.of(level).at(x, z);
        if (Double.isNaN(ground)) ground = ua.zentix.incoming.util.Terrain.sea(level);
        return Math.max(0, pos.y - ground);
    }

    /**
     * The explosion cloud at {@code pos} ({@link CloudModel}) — for the picture up close (flash, particles of solids); the same as
     * the event's.
     */
    public static CloudModel model(S2C.Blast p) {
        ClientLevel level = Minecraft.getInstance().level;
        BlastSource source = BlastSource.of(p);
        GroundMaterial mat = GroundMaterial.byId(p.material());
        if (level == null) return new CloudModel(source, CloudModel.Air.STANDARD, BlastTarget.of(mat, source.chargeKg(), 0), 0,
                ua.zentix.incoming.client.fx.smoke.GroundDust.Ground.BARE);
        double hob = overSurface(level, p.pos());
        return new CloudModel(source, air(level, p.pos()), target(p, mat, source.chargeKg(), hob), hob, ground(level, p.pos(), p.around()));
    }

    /**
     * Air at the explosion place: the world's air ({@link ClientAir}) with the wind at the place's ground ({@link ClientAir#site}: a street, crowns,
     * a hill); humidity — the air's own, at the water too ({@link #humidity}); over the water — the field.
     */
    public static CloudModel.Air air(ClientLevel level, Vec3 pos) {
        return air(level, pos, null);
    }

    /** Same for a resent strike: the world air of its moment, over the ground before its crater ({@link Resent}). */
    public static CloudModel.Air air(ClientLevel level, Vec3 pos, @Nullable Resent resent) {
        net.minecraft.core.BlockPos at = net.minecraft.core.BlockPos.containing(pos);
        boolean water = !level.getFluidState(at).isEmpty() || !level.getFluidState(at.below()).isEmpty();
        ua.zentix.incoming.util.Air air = resent == null ? ClientAir.now() : resent.air();
        // the place's correction is measured from the surface under the explosion (under a crown — from the ground beneath it): the cloud's heights are measured from the same surface too
        return CloudModel.Air.of(air, humidity(air),
                water ? ua.zentix.incoming.util.LocalWind.OPEN : ClientAir.site(pos.x, pos.y - overSurface(level, pos, resent), pos.z, air));
    }

    /**
     * Humidity of the air a blast happens in, 0..1: the world's air ({@link ua.zentix.incoming.util.Air#humidity}: 0.5 in
     * clear weather, saturated in rain), the same at the water as on land: only a film at the water surface is saturated,
     * not the air metres above it the blast's shell expands into. Taken as saturated, a cruise missile at the waterline
     * draws a 40 m Wilson cloud for 0.21 s, a white burst over the frame; in the world's clear-weather air 13 m for 0.07 s,
     * inside its fireball, as on land ({@code WaterBlastAirTest}).
     */
    static double humidity(ua.zentix.incoming.util.Air air) {
        return air.humidity();
    }

    /**
     * An explosion on water of a charge of {@code kg} kg of TNT at the place {@code pos} ({@link WaterBlast}): the depth of the charge under the surface and the water under
     * it — by the client's chunk (up from the point while there is water — the surface; down from the surface while there is water — the bottom; no chunk — an impact on the surface
     * of deep water). One for the event's cloud and for the jets as particles up close.
     */
    public static WaterBlast water(ClientLevel level, Vec3 pos, double kg, CloudModel.Air air) {
        return water(level, pos, kg, air, 0);
    }

    /** The same carrying {@code sootKg} of the burst's products ({@link CloudModel#waterSoot}). */
    public static WaterBlast water(ClientLevel level, Vec3 pos, double kg, CloudModel.Air air, double sootKg) {
        net.minecraft.core.BlockPos.MutableBlockPos m = net.minecraft.core.BlockPos.containing(pos).mutable();
        if (level.getChunkSource().getChunk(m.getX() >> 4, m.getZ() >> 4, false) == null) return new WaterBlast(kg, 0, Double.POSITIVE_INFINITY, air, sootKg);
        // the point — in the water or just above the surface (the packet places the explosion on the surface): the top of the water is the first air above it
        if (level.getFluidState(m).isEmpty() && level.getFluidState(m.move(0, -1, 0)).isEmpty()) return new WaterBlast(kg, 0, Double.POSITIVE_INFINITY, air, sootKg);
        while (m.getY() < level.getMaxBuildHeight() && !level.getFluidState(m).isEmpty()) m.move(0, 1, 0);
        double surface = m.getY() - 1 + ua.zentix.incoming.client.fx.layer.WaterDecal.SURFACE;
        int bottom = m.getY() - 1, deepest = Math.max(level.getMinBuildHeight(), bottom - 64);
        m.setY(bottom);
        while (m.getY() > deepest && !level.getFluidState(m).isEmpty()) m.move(0, -1, 0);
        double floor = level.getFluidState(m).isEmpty() ? m.getY() + 1 : Double.NEGATIVE_INFINITY;
        return new WaterBlast(kg, surface - pos.y, surface - floor, air, sootKg);
    }

    /** Profiles of the foam and the wave of the explosion ring on water, into the frame (each frame without new objects). */
    private static final float[] DARK = new float[ua.zentix.incoming.client.fx.layer.WaterDecal.SAMPLES],
            FOAM = new float[ua.zentix.incoming.client.fx.layer.WaterDecal.SAMPLES];

    /**
     * Decal of an explosion on water ({@link ua.zentix.incoming.client.fx.layer.WaterDecal}): the front — the wave's crest from the cavity
     * ({@link WaterBlast#waveRadius}), behind it — crests every wavelength (ripple darkens the water; ⚠ presentation: the darkness — by the
     * wave height, without its own optics) and foam where the column's water fell ({@link WaterBlast#foam}).
     */
    private static void decal(Event e, double t) {
        WaterBlast w = e.water;
        if (!ua.zentix.incoming.client.fx.layer.WaterDecal.wanted() || t >= w.waterLife()) return;
        double front = waterProfile(w, t, DARK, FOAM);
        float most = 0;
        for (int i = 0; i < DARK.length; i++) most = Math.max(most, Math.max(DARK[i], FOAM[i]));
        if (most > 0.004f) ua.zentix.incoming.client.fx.layer.WaterDecal.ring(e.x, e.z, front, front, DARK, FOAM, true);
    }

    /** Wave presentation: the front exactly from the law; the crest darkens smoothly behind it, without a hard rim. Foam — the model's share. */
    static double waterProfile(WaterBlast w, double t, float[] dark, float[] foam) {
        double front = w.waveRadius(t), lambda = w.waveLength();
        for (int i = 0; i < dark.length; i++) {
            double behind = ua.zentix.incoming.client.fx.layer.WaterDecal.sampleAt(i, front), r = Math.max(0, front - behind);
            // crests: the leading one at the front, the next ones one wavelength inward, lower by their own share (a wave packet, ⚠ shape)
            double phase = behind / lambda, crest = 0.5 + 0.5 * Math.cos(2 * Math.PI * phase);
            double edge = Math.clamp(behind / (lambda / 16), 0, 1);
            edge = edge * edge * (3 - 2 * edge);
            double wave = w.waveAt(r, t) * crest * Math.exp(-phase / 1.5) * edge;
            // Presentation, not a change in the wave height: the water keeps the reflections of the pack ice under the soft crest.
            dark[i] = (float) (0.35 * wave);
            foam[i] = (float) w.foam(r, t);
        }
        return front;
    }

    /** Once per tick: forget the past and a foreign dimension; the sound when the front has arrived; terrain rays in turn. */
    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) {
            reset();
            return;
        }
        clock = BlastTime.ticks();
        adopt();
        if (!SOUNDS.isEmpty()) {
            Vec3 ear = camera();
            Sightline.Heights heights = FarTerrain.of(level);
            SOUNDS.removeIf(e -> {
                if (e.level != level) return true;
                listen(e, heights, ear, clock - e.born);
                return !e.soundPending;
            });
        }
        if (EVENTS.isEmpty()) return;
        Vec3 ear = camera();
        Sightline.Heights heights = FarTerrain.of(level);
        int traces = 0, clears = 0;
        Iterator<Event> it = EVENTS.iterator();
        while (it.hasNext()) {
            Event e = it.next();
            long age = clock - e.born;
            if (e.level != level || age > e.life() && (!e.soundPending || age > e.soundWait)) {
                e.alive = false;
                e.model.cancel();
                it.remove();
                continue;
            }
            if (e.soundPending) listen(e, heights, ear, age);
            if (clock - e.traced >= RETRACE && traces < TRACES_PER_TICK) {
                trace(e, heights, ear);
                if (e.glows) clear(e, ear, age);
                traces++;
            } else if (age < e.ballTicks() && clears < CLEARS_PER_TICK) {
                clear(e, ear, age);
                clears++;
            }
        }
    }

    /** The front reached the ear — the rumble ({@link #hear}); if it did not arrive within the whole sound path to the audible range — it will not arrive now. */
    private static void listen(Event e, Sightline.Heights heights, Vec3 ear, long age) {
        double d = e.blastDistanceTo(ear);
        if (arrivalTicks(e.soundFront(), d) <= age) {
            e.soundPending = false;
            trace(e, heights, ear);
            hear(e, d, age);
        } else if (age > e.soundWait) {
            e.soundPending = false;
        }
    }

    private static void hear(Event e, double d, long age) {
        Outdoor.Heard heard = BlastSounds.far(e.voice, new Vec3(e.x, e.y + LIFT, e.z), Math.max(1, 0.4 * e.ballRadius()),
                e.ground, d, e.path, e.seed);
        if (heard == null) return;
        lastHeard = heard;
        lastDistance = d;
        lastDelay = age;
    }

    /**
     * The ball in the drawing is covered by blocks (a house, a wall, a cave vault), while the glare and veil at the eye are not cut by depth: rays along
     * blocks to the ball's middle and to the ring around it ({@link #disc}); the open share is the share of the glare and glow of a covered ball.
     * Two rays to the ball's axis at a corner of a high-rise would both hit the corner, and the visible half of the ball would glow without glare. Part
     * of the disc in the ground is covered by everything and does not count. Beyond the drawing range the terrain covers the ball ({@link #trace}). The ball in the frame
     * its glare is also taken from what is on screen ({@code SourceProbes}: including Distant Horizons LODs, which the rays do not see).
     * The ball is where it is on the {@code age}-th tick, as are its puffs, sprite and light: the place at mid-life of the ball under wind
     * had moved from the current one by metres (a rocket, 5 m/s, first ticks — ~10 m), and a ball at a wall's edge counted as covered.
     */
    private static void clear(Event e, Vec3 eye, double age) {
        double r = e.ballRadius();
        if (r <= 0) return;
        if (e.distanceTo(eye) > ua.zentix.incoming.client.fx.layer.FxViews.world(Minecraft.getInstance().options.getEffectiveRenderDistance() * 16.0)) {
            e.open = 1;
            return;
        }
        double t = Math.min(age, e.ballTicks()) / 20, mid = e.y + e.model.ballHeight(t);
        double mx = e.x + e.model.ballX(t), mz = e.z + e.model.ballZ(t);
        int seen = 0, counted = 0;
        for (int i = 0; i <= RING_RAYS; i++) {
            disc(eye, mx, mid, mz, RING * r, i, DISC);
            if (i > 0 && DISC[1] < e.y + 0.5) continue;
            counted++;
            if (!FarFlightView.blocked(eye, DISC[0], DISC[1], DISC[2])) seen++;
        }
        e.open = seen / (float) counted;
    }

    /**
     * Point i of the ball's disc centred at (cx, cy, cz), as the eye sees it: 0 — the centre, 1…{@link #RING_RAYS} — around the circle
     * of radius ring in the plane across the line of sight, the first — to the side, then around the circle upwards.
     */
    static void disc(Vec3 eye, double cx, double cy, double cz, double ring, int i, double[] out) {
        out[0] = cx;
        out[1] = cy;
        out[2] = cz;
        if (i == 0) return;
        double dx = cx - eye.x, dy = cy - eye.y, dz = cz - eye.z, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-9) return;
        dx /= len;
        dy /= len;
        dz /= len;
        // sideways — across the ray horizontally (a vertical ray — along x), up the disc — side × ray
        double sx = -dz, sz = dx, s = Math.sqrt(sx * sx + sz * sz);
        if (s < 1e-9) {
            sx = 1;
            sz = 0;
        } else {
            sx /= s;
            sz /= s;
        }
        double ux = -sz * dy, uy = sz * dx - sx * dz, uz = sx * dy;
        double a = 2 * Math.PI * (i - 1) / RING_RAYS, c = Math.cos(a) * ring, n = Math.sin(a) * ring;
        out[0] += sx * c + ux * n;
        out[1] += uy * n;
        out[2] += sz * c + uz * n;
    }

    private static void trace(Event e, Sightline.Heights heights, Vec3 eye) {
        Sightline.Result r = Sightline.trace(heights, e.x, e.y + LIFT, e.z, eye.x, eye.y, eye.z);
        e.hidden = r.hidden();
        e.path = r.pathDifference();
        e.traced = clock;
    }

    /** Secondary optical sample; its scope restores the player's terrain/audio path afterwards. */
    public static void viewEye(Vec3 eye, float partial) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || EVENTS.isEmpty() || !viewRays.begin(clock)) return;
        Sightline.Heights heights = FarTerrain.of(level);
        double now = TickTime.at(BlastTime.ticks(), partial);
        int size = EVENTS.size(), start = viewRays.cursor % size;
        // Traverse from the last serviced source without allocating a second event list. Limits are shared
        // across the two portions, so changing refresh rate never multiplies a tick's ray allowance.
        for (int portion = 0; portion < 2; portion++) {
            int index = 0;
            for (Event e : EVENTS) {
                int at = index++;
                if ((portion == 0 ? at < start : at >= start) || e.level != level) continue;
                boolean worked = false;
                if (viewRays.trace(clock, e.traced, RETRACE)) {
                    trace(e, heights, eye);
                    worked = true;
                }
                double age = Math.max(0, now - e.born);
                if (age < e.ballTicks() && viewRays.clear()) {
                    clear(e, eye, age);
                    worked = true;
                }
                if (worked) viewRays.cursor = (at + 1) % size;
            }
        }
    }

    // ---------------------------------------------------------------- frame

    static void collect(FarView view, FarSprites out, FxLights lights) {
        ClientLevel level = Minecraft.getInstance().level;
        Vec3 cam = view.camera();
        double now = TickTime.at(BlastTime.ticks(), view.partial());
        Arrays.fill(BRIGHTEST, 0);
        for (Event e : EVENTS) {
            if (e.level != level) continue;
            double age = Math.max(0, now - e.born);
            if (e.water != null) decal(e, age / 20);
            // base relative to the camera
            double bx = e.x - cam.x, by = e.y - cam.y, bz = e.z - cam.z;
            double d = e.distanceTo(cam);
            e.glows = age < e.ballTicks();
            // the line below which the explosion point is covered by the terrain — above the base (depth also cuts bodies in the drawing)
            double line = e.hidden > 0 ? LIFT + e.hidden : 0;
            sky(e, view, out, age, bx, by, bz, d, line);
            light(e, view, out, lights, age, bx, by, bz, d, line);
        }
    }

    /** Weights and the column of balls for {@link #fireballs} (each frame without new objects). */
    private static final double[] WEIGHT = new double[4];
    private static final org.joml.Vector4f COLUMN = new org.joml.Vector4f();

    /**
     * Fireballs that light conventional smoke drawn in the pall pass's volume: up to four of the most visible balls of the model's clouds (light at the eye — brightness × R²/d²) into the free
     * columns {@code centres} (occupied ones — the nuke's balls — are left alone) — centre from the eye and radius; in {@code light} — the light
     * of the fire at the surface ({@link CloudModel#emittedLight}: the source in its own energy budget)
     * (linear, a white wall at noon — 1) × {@code exposure}, in w — {@code air} (attenuation
     * of the air, 1/block). true — at least one ball was added.
     */
    public static boolean fireballs(Vec3 eye, float partial, double exposure, double air, Matrix4f centres, Matrix4f light) {
        double now = TickTime.at(BlastTime.ticks(), partial);
        double[] weight = WEIGHT;
        boolean any = false;
        org.joml.Vector4f column = COLUMN;
        for (int i = 0; i < 4; i++) {
            centres.getColumn(i, column);
            weight[i] = column.w > 0 ? Double.MAX_VALUE : 0;
        }
        for (Event e : EVENTS) {
            double age = Math.max(0, now - e.born), t = age / 20;
            double r = e.model.ballRadius(t);
            if (r <= 0) continue;
            double dx = e.x + e.model.ballX(t) - eye.x, dy = e.y + e.model.ballHeight(t) - eye.y, dz = e.z + e.model.ballZ(t) - eye.z;
            e.model.emittedLight(t, BB);
            double w = BB[3] * r * r / Math.max(dx * dx + dy * dy + dz * dz, r * r);
            int slot = 0;
            for (int i = 1; i < 4; i++) if (weight[i] < weight[slot]) slot = i;
            if (w <= weight[slot]) continue;
            weight[slot] = w;
            centres.setColumn(slot, column.set((float) dx, (float) dy, (float) dz, (float) r));
            light.setColumn(slot, column.set((float) (BB[0] * exposure), (float) (BB[1] * exposure), (float) (BB[2] * exposure), (float) air));
            any = true;
        }
        return any;
    }

    /**
     * Volume slots (the table holds {@code MushroomField.HERO_ROWS} rows of 16): a 150-strike raid with margin. Every
     * conventional blast cloud on land is drawn as an analytic volume for its whole life ({@code hero.glsl}): cap, stem,
     * crushed skirt and the wave-lifted ground dust, up to this many clouds by screen size; a cloud past the cap is drawn
     * as matter rows of its prepared clumps ({@link MatterRows}).
     */
    public static final int VOL_MAX = 256;
    /** Slots above the cap a fresh strike may take while others fade out (a full raid kept new strikes 0.6–1.2 s as matter rows). */
    static final int FADE_ROOM = 32;
    /** Volume slots a frame holds at most: the cap and the fading room above it (the ground grids' rows, {@link MushroomField#GROUND_ROWS}). */
    public static final int HERO_CAP = VOL_MAX + FADE_ROOM;
    /** Volume slots in use (client scenarios lower it, 0 draws every cloud as matter rows). */
    private static int HERO_MAX = VOL_MAX;

    private static int heroProbe;

    /** The scenario probe's mask ({@link #scenarioHeroProbe}). */
    public static int heroProbe() {
        return heroProbe;
    }

    /** Client scenarios: probe channels of the hero shape (bits: roll, billows, shear, stem and skirt off; 16 no pall history; 32 see-through as without heroes; 64 no ground grid, the
     * low dust over its base; 128 no fire plume rows; 256 no matter rows; 512 no ground dust). */
    public static void scenarioHeroProbe(int mask) {
        heroProbe = mask;
        ua.zentix.incoming.client.fx.layer.PallPass.heroesSeen = (mask & 32) == 0;
        ua.zentix.incoming.client.fx.layer.DustWallDiag.pallHistory = (mask & 16) == 0;
    }

    /** Client scenarios: volume slot cap (0 draws every cloud as matter rows of its clumps, the A/B baseline). */
    public static void scenarioHeroMax(int max) {
        HERO_MAX = Math.max(0, Math.min(VOL_MAX, max));
    }
    /** Slot fade in and out, s (a fresh blast takes its slot at once). */
    static final double HERO_FADE = 0.6;
    /** Retention: a slotted cloud's priority counts this much more (no flip-flop at equal size). */
    public static final double HERO_KEEP = 1.2;
    private static long heroNanos;
    private static final float[] CAP_W = new float[3], STEM_W = new float[3], SKIRT_W = new float[3];
    private static int heroesShown;


    /**
     * This frame's volume slots, before any source emits (SmokeFrame.build): blast clouds by screen size (R / (d − R/2), ×0.3
     * behind the camera), at most {@link #HERO_MAX}; a slot fades in and out over {@link #HERO_FADE} (a strike younger than one
     * fade takes it at once, also into one of {@link #FADE_ROOM} slots above the cap while others fade out). The clumps of a
     * cloud's parts take the opacity its slot leaves ({@link Event#heroShare}). Chosen after the emission, a fresh strike's
     * first frame went to the matter rows whole while its volume drew it too: a full-soot capsule over every fireball.
     */
    public static void heroSlots(Vec3 eye, Vec3 forward, float partial) {
        long now = System.nanoTime();
        double dt = heroNanos == 0 ? 0 : Math.min(0.25, (now - heroNanos) * 1e-9);
        heroNanos = now;
        ClientLevel level = Minecraft.getInstance().level;
        int slotted = 0, candidates = 0;
        heroCalls++;
        for (Event e : EVENTS) {
            e.slot.heroWanted = false;
            if (e.slot.heroSlot) slotted++;
        }
        if (HERO_MAX > 0) {
            // the HERO_MAX largest on screen are wanted (slotted ones by HERO_KEEP), the rest fade out
            Event[] best = HERO_BEST;
            double[] score = HERO_SCORE;
            int n = 0;
            for (Event e : EVENTS) {
                candidates++;
                if (e.level != level || !e.alive || e.water != null || !e.model.ready()) continue;
                double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
                if (t < 0 || t >= e.model.life() - HERO_FADE) continue;
                double r = Math.max(HeroShape.capRadius(e.model, t), 1);
                double dx = e.x + e.model.driftX(t) - eye.x, dy = e.y + e.model.height(t) - eye.y, dz = e.z + e.model.driftZ(t) - eye.z;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                double p = r / Math.max(d - 0.5 * r, 0.5 * r);
                if ((dx * forward.x + dy * forward.y + dz * forward.z) < -r) p *= 0.3;
                if (e.slot.heroSlot) p *= HERO_KEEP;
                if (t < HERO_FADE) p += 10;
                int at = slotFor(score, n, HERO_MAX, p);
                if (at < 0) continue;
                if (at == n) n++;
                best[at] = e;
                score[at] = p;
            }
            for (int i = 0; i < n; i++) best[i].slot.heroWanted = true;
            Arrays.fill(best, null);
        }
        for (Event e : EVENTS) {
            if (e.slot.heroWanted && !e.slot.heroSlot) {
                double age = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
                if (slotted >= (age < HERO_FADE ? HERO_CAP : HERO_MAX)) e.slot.heroWanted = false;
                else {
                    e.slot.heroSlot = true;
                    slotted++;
                    heroEntered++;
                    double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
                    e.slot.hero = t < HERO_FADE ? 1 : 0;
                }
            }
            if (!e.slot.heroSlot) {
                e.slot.hero = 0;
                continue;
            }
            e.slot.hero = Math.clamp(e.slot.hero + (e.slot.heroWanted ? dt : -dt) / HERO_FADE, 0, 1);
            if (e.slot.hero <= 0 && !e.slot.heroWanted) {
                e.slot.heroSlot = false;
                heroLeft++;
            }
        }
        // this frame's shares, before any cloud emits: volume (its slot), the rest matter rows
        for (Event e : EVENTS) {
            e.slot.volumeShare = 0;
            if (!drawn(e) || !e.model.ready()) continue;
            double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
            if (t < 0 || t >= e.model.life()) continue;
            e.slot.volumeShare = shares(e.slot.heroSlot ? e.slot.hero : 0)[0];
        }
        heroCandidates = candidates;
        long spent = System.nanoTime() - now;
        heroSpentNanos += spent;
        heroSpentMax = Math.max(heroSpentMax, spent);
    }

    /**
     * The lowest ground within {@code radius} (plus half a block) of x, z, world y of its top, over the client's loaded chunks
     * ({@code MOTION_BLOCKING}: the client's heightmap, fluids included); {@link Double#MAX_VALUE} for no radius or no loaded column.
     */
    static double craterFloor(ClientLevel level, double x, double z, double radius) {
        if (!(radius > 0)) return Double.MAX_VALUE;
        double r = radius + 0.5;
        int x0 = (int) Math.floor(x - r), x1 = (int) Math.floor(x + r), z0 = (int) Math.floor(z - r), z1 = (int) Math.floor(z + r);
        int low = Integer.MAX_VALUE;
        net.minecraft.world.level.chunk.LevelChunk chunk = null;
        for (int bx = x0; bx <= x1; bx++) {
            for (int bz = z0; bz <= z1; bz++) {
                double dx = bx + 0.5 - x, dz = bz + 0.5 - z;
                if (dx * dx + dz * dz > r * r) continue;
                if (chunk == null || chunk.getPos().x != bx >> 4 || chunk.getPos().z != bz >> 4) {
                    chunk = level.getChunkSource().getChunk(bx >> 4, bz >> 4, false);
                    if (chunk == null) continue;
                }
                low = Math.min(low, chunk.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, bx & 15, bz & 15) + 1);
            }
        }
        return low == Integer.MAX_VALUE ? Double.MAX_VALUE : low;
    }

    /**
     * The slotted clouds' volumes ({@link #heroSlots}) into the pall frame's table row ({@code hero.glsl}). Returns the count
     * written.
     */
    public static int heroes(Vec3 eye, float partial, double sky, float[] table, int row) {
        ua.zentix.incoming.client.fx.grid.GridProbe.sky(sky);
        long now = System.nanoTime();
        int count = 0;
        volSpent = 0;
        volFrom = now;
        volPlan(partial);
        for (Event e : EVENTS) {
            if (!e.slot.heroSlot || e.slot.hero <= 0) continue;
            if (count >= HERO_CAP) continue;
            double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
            int at = row + count * HeroShape.TEXELS * 4;
            if (!volShape(e, t, table, at)) continue;
            // scenario probe channels: 1 no roll, 2 no billows, 4 no shear, 8 no stem/skirt
            if ((heroProbe & 1) != 0) table[at + 2 * 4 + 2] = 0;
            if ((heroProbe & 2) != 0) table[at + 2 * 4 + 3] = 0;
            if ((heroProbe & 4) != 0) { table[at + 2 * 4] = 0; table[at + 2 * 4 + 1] = 0; }
            if ((heroProbe & 8) != 0) { table[at + 4 * 4 + 3] = 0; table[at + 6 * 4 + 1] = 0; }
            if ((heroProbe & 512) != 0) table[at + 14 * 4 + 1] = 0;
            // the ground under the low dust, as the world holds it now (its crater included)
            lowGround(e, table, at);
            // eye-relative positions (cap, stem ends, skirt, bounds)
            float ox = (float) (e.x - eye.x), oy = (float) (e.y - eye.y), oz = (float) (e.z - eye.z);
            for (int texel : HERO_POSITIONS) {
                int i = at + texel * 4;
                table[i] += ox;
                table[i + 1] += oy;
                table[i + 2] += oz;
            }
            int block = ((count / LowGround.PER_ROW) * MushroomField.WIDTH + (count % LowGround.PER_ROW) * LowGround.TEXELS) * 4;
            HeroShape.ground(table, at, GROUND, block, e.low, eye.x, eye.y, eye.z);
            // the glowing ball is the fire body: the cap's smoke shows by the share the body melts
            double smoke = 1 - CloudModel.glowShare(e.model.kelvin(t), sky);
            // the slot's share weighs the whole cloud, the glowing ball melts only the cap's smoke
            table[at + 7 * 4 + 3] = (float) (e.slot.volumeShare * ua.zentix.incoming.client.fx.probe.SmokeProbe.keep(e.seed)
                    * ua.zentix.incoming.client.fx.grid.GridProbe.keep(e.seed));
            table[at + 14 * 4 + 2] = (float) smoke;
            count++;
        }
        heroesShown = count;
        long spent = System.nanoTime() - now;
        heroSpentNanos += spent;
        heroSpentMax = Math.max(heroSpentMax, spent);
        heroSpentCalls++;
        return count;
    }

    /**
     * Where a candidate of screen score p goes among the {@code n} kept so far (scores in {@code score}) when at most {@code max}
     * clouds hold a volume slot: the next free place, the place of the smallest it beats, or −1 (it stays matter rows).
     */
    static int slotFor(double[] score, int n, int max, double p) {
        if (n < max) return n;
        if (n == 0) return -1;
        int worst = 0;
        for (int i = 1; i < n; i++) if (score[i] < score[worst]) worst = i;
        return p > score[worst] ? worst : -1;
    }

    private static final int[] HERO_POSITIONS = {0, 3, 4, 5, 10, 11, 13, 15};

    /** The frame's ground blocks under the volumes' low dust ({@link LowGround}, table rows {@link MushroomField#GROUND_ROW}). */
    public static final float[] GROUND = new float[MushroomField.WIDTH * MushroomField.GROUND_ROWS * 4];
    /**
     * Client time a frame's ground reads take at most before the rest wait (est.: a column read 0.1-0.3 µs, a build at most 112²
     * of them, 1-4 ms, so one large grid takes a few frames; half a millisecond is a quarter of the preparation's 2 ms frame budget
     * and below a frame's visible cost).
     */
    static final long GROUND_NANOS = 500_000L;
    /** The frames' grid reads ({@link LowGround.Reads}: one at a time within {@link #GROUND_NANOS} a frame, the neediest next). */
    private static final LowGround.Reads GROUND_READS = new LowGround.Reads(GROUND_NANOS, System::nanoTime);
    private static long groundFrom;

    /**
     * The ground under cloud {@code e}'s low dust whose shape is at {@code at} (base-relative): its grid is read when it has none,
     * when the discs left or outgrew it, or after {@link LowGround#REFRESH_TICKS} ({@link LowGround.Reads}); until it ends the
     * grid it replaces draws (past its edge as at its edge), and a cloud never read lies on its own base. The crater its burst dug goes
     * into it when it changes.
     */
    static void lowGround(Event e, float[] table, int at) {
        double x0 = Double.MAX_VALUE, z0 = Double.MAX_VALUE, x1 = -Double.MAX_VALUE, z1 = -Double.MAX_VALUE, base = Double.NaN;
        for (int k = 0; k < 2; k++) {
            int c = at + (k == 0 ? 20 : 52);
            if (!(table[c + 5] > 0)) continue;
            double r = table[c + 3];
            x0 = Math.min(x0, e.x + table[c] - r);
            x1 = Math.max(x1, e.x + table[c] + r);
            z0 = Math.min(z0, e.z + table[c + 2] - r);
            z1 = Math.max(z1, e.z + table[c + 2] + r);
            if (Double.isNaN(base)) base = e.y + table[c + 1];
        }
        if (!(x1 >= x0)) {
            // no low dust: a flat grid at the burst's ground (light from below reads it)
            x0 = x1 = e.x;
            z0 = z1 = e.z;
            base = e.y;
        }
        if (groundFrom != volFrom) {
            groundFrom = volFrom;
            GROUND_READS.frame();
        }
        if ((heroProbe & 64) != 0) {
            e.low.flat(x0, z0, x1, z1, base);
            return;
        }
        GROUND_READS.serve(e.low, FarTerrain.dust(e.level)::at, x0, z0, x1, z1, base, BlastTime.ticks());
        // the crater its burst dug, as the world holds it now (read once a tick; walked only when it changed)
        e.low.lower(e.x, e.z, e.model.crater, e.crater());
    }

    /**
     * Volume shape refresh ({@link ShapeTrack}: from the drawn shape toward the model's one {@link ShapeTrack#interval} ahead,
     * {@link ua.zentix.incoming.client.fx.smoke.HeroShape#write}: the model's emission and its moments): at most
     * {@link #VOL_NANOS} of rebuilds a frame, the most overdue first, the first shape of a new cloud always.
     * Measured: one rebuild 20–40 µs on this host, 150 a frame 3–6 ms (`VolCostProbe`).
     */
    static final long VOL_NANOS = 1_000_000L;
    private static long volSpent, volFrom;


    /**
     * A cloud's shares this frame (volume, matter rows; they sum to 1, its matter whole): its slot's share {@code slot}, matter rows
     * the rest. Handover by need: only a cloud past the {@link #VOL_MAX} largest on screen, or fading out of its slot, goes to the
     * matter rows; a slotted cloud keeps its volume to the end at any age and distance (the pall pass draws it in the per-pixel
     * ray or the screen grid by its size on screen, {@code HeroTiles}). A handover by age near the eye turned the clouds players
     * look at into 16 m haze at half their life while far ones kept their billows (review of A4).
     */
    static double[] shares(double slot) {
        return new double[]{slot, Math.max(1 - slot, 0)};
    }

    /** A land cloud of this world, alive: drawn by its volume (water strikes' clouds are clumps). */
    private static boolean drawn(Event e) {
        return e.alive && e.water == null && e.level == Minecraft.getInstance().level;
    }

    /** Volume shape of {@code e} at age t into {@code out} at {@code at} (base-relative), from its track or a rebuild. */
    private static boolean volShape(Event e, double t, float[] out, int at) {
        if (e.vol.fresh(t) || (e.volGo && e.vol.overdue(t, ShapeTrack.interval(t)) >= 0)) {
            long from = System.nanoTime();
            boolean ok = e.vol.rebuild(t, ShapeTrack.interval(t), e.model.life(), e);
            long took = System.nanoTime() - from;
            volSpent += took;
            volMean += (Math.min(took, 4 * volMean) - volMean) * 0.05;
            volBuilds++;
            if (!ok) return false;
        }
        if (e.vol.empty()) return false;
        e.vol.draw(t, out, at);
        return true;
    }

    private static int volBuilds;
    /** Mean rebuild time, ns (for {@link #volPlan}). */
    private static double volMean = 150_000;
    static final int VOL_MIN_BUILDS = 4;
    private static final long[] VOL_ORDER = new long[1024];

    /**
     * This frame's rebuilds are the most overdue shapes (age past their target over their interval), as many as
     * fit {@link #VOL_NANOS} at the mean rebuild time; the rest move on by their rates.
     */
    private static void volPlan(float partial) {
        int n = 0;
        for (Event e : EVENTS) {
            e.volGo = false;
            if (e.vol.empty() || n >= VOL_ORDER.length || !drawn(e)) continue;
            double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
            double over = 1 + e.vol.overdue(t, ShapeTrack.interval(t));
            if (!(over >= 1)) continue;
            VOL_EVENTS[n] = e;
            VOL_ORDER[n] = ((long) Float.floatToIntBits((float) over) << 32) | n;
            n++;
        }
        if (n == 0) return;
        java.util.Arrays.sort(VOL_ORDER, 0, n);
        // at least VOL_MIN_BUILDS: a preempted client thread (a loaded host) measures rebuilds tens of times their cost
        int fit = (int) Math.max(VOL_MIN_BUILDS, VOL_NANOS / Math.max(volMean, 1));
        for (int i = n - 1; i >= 0 && i >= n - fit; i--) VOL_EVENTS[(int) VOL_ORDER[i]].volGo = true;
        java.util.Arrays.fill(VOL_EVENTS, 0, n, null);
    }

    private static final Event[] VOL_EVENTS = new Event[1024];
    private static final Event[] HERO_BEST = new Event[HERO_CAP];
    private static final double[] HERO_SCORE = new double[HERO_CAP];

    /** The volume is off ({@code SmokeFrame}): no cloud holds a slot (nothing draws the clouds then). */
    public static void heroesLost() {
        for (Event e : EVENTS) {
            e.slot.hero = 0;
            e.slot.heroSlot = false;
            e.slot.volumeShare = 0;
        }
        heroesShown = 0;
    }

    /**
     * Client-thread cost of arriving blasts ({@link #add}, {@link #airburst}) since the last {@link #buildDescribe}: their count,
     * sum and the worst frame's sum, ns, and frames that built any; this frame's sum so far ({@link #frame} closes it).
     */
    private static int builds, buildFrames;
    private static long buildNanos, buildFrameMax, buildFrame;

    private static void built(long from) {
        long took = System.nanoTime() - from;
        builds++;
        buildNanos += took;
        buildFrame += took;
    }

    /**
     * A new frame, before its volume slots ({@code SmokeFrame.build}): clouds whose ground dust the worker finished take it now
     * ({@link #adopt}), so slots, shares and emission all see it from this frame on (adopted between slots and emission, a fresh
     * cloud would go whole to the matter rows for a frame while its volume takes it the next); closes the last frame's blast
     * building.
     */
    public static void frame() {
        adopt();
        if (buildFrame > 0) {
            buildFrames++;
            buildFrameMax = Math.max(buildFrameMax, buildFrame);
            buildFrame = 0;
        }
    }

    /**
     * Clouds whose ground dust the worker finished take it ({@link CloudModel#settle}): each frame before its slots
     * ({@link #frame}, once per view) and each client tick (frames without the effects layer), never between a frame's slots and
     * its emission. A cloud still waiting past {@link #DUST_DEADLINE_NANOS} (a burst of blasts queued behind one worker on a
     * machine with few cores: ~8 ms each, 150 at once wait ~1.2 s) is built here instead, at most one a call, the oldest first:
     * the queue drains from both ends and the client thread spends at most one inline build a frame on it.
     */
    private static void adopt() {
        long now = System.nanoTime();
        boolean overdueBuilt = false;
        for (Event e : EVENTS) {
            if (!e.pending) continue;
            long from = System.nanoTime();
            if (!e.model.settle()) {
                if (overdueBuilt || now - e.pendingNanos < DUST_DEADLINE_NANOS) continue;
                e.model.settleHere();
                overdueBuilt = true;
                overdue++;
            }
            long took = System.nanoTime() - from;
            buildNanos += took;
            buildFrame += took;
            adopted++;
            adoptNanos += now - e.pendingNanos;
            adoptNanosMax = Math.max(adoptNanosMax, now - e.pendingNanos);
            e.pending = false;
        }
    }

    /**
     * A cloud's ground dust is built on the client thread once it waited this long for the worker ({@link #adopt}), ns: before
     * its volume slot's fade-in ends ({@code HERO_FADE} 0.6 s), so a late cap fades in rather than appearing whole.
     */
    private static final long DUST_DEADLINE_NANOS = 500_000_000L;

    /** Clouds adopted (from the worker or built here past the deadline, {@link #overdue}) and their wait (mean, worst), ns. */
    private static int adopted, overdue;
    private static long adoptNanos, adoptNanosMax;

    /** Scenario log: blasts that arrived, their client-thread cost per blast, frames that built them and the worst frame. */
    public static String buildDescribe() {
        long workerBuilds = CloudModel.WORKER_BUILDS.sumThenReset(), workerNanos = CloudModel.WORKER_NANOS.sumThenReset();
        String s = String.format(Locale.ROOT, "blasts %d client %.2f ms/blast frames %d worst %.2f ms worker %d %.2f ms/build adopted %d"
                        + " after %.1f ms (worst %.1f ms, %d overdue)", builds, builds > 0 ? buildNanos * 1e-6 / builds : 0, buildFrames,
                buildFrameMax * 1e-6, workerBuilds, workerBuilds > 0 ? workerNanos * 1e-6 / workerBuilds : 0, adopted,
                adopted > 0 ? adoptNanos * 1e-6 / adopted : 0, adoptNanosMax * 1e-6, overdue);
        if (partBlasts > 0) {
            double k = 1e-6 / partBlasts;
            s += String.format(Locale.ROOT, " parts of %d: air %.2f around %.2f model %.2f (cloud %.2f relief %.2f) event %.2f ms", partBlasts,
                    PART_NANOS[0] * k, PART_NANOS[1] * k, PART_NANOS[2] * k, CloudModel.clientNanos[0] * k, CloudModel.clientNanos[1] * k,
                    PART_NANOS[3] * k);
        }
        java.util.Arrays.fill(PART_NANOS, 0);
        java.util.Arrays.fill(CloudModel.clientNanos, 0);
        partBlasts = 0;
        builds = buildFrames = adopted = overdue = 0;
        buildNanos = buildFrameMax = adoptNanos = adoptNanosMax = 0;
        return s;
    }

    private static int heroCandidates, heroCalls, heroEntered, heroLeft, heroSpentCalls;
    /** Client-thread time of {@link #heroes} since the last {@link #heroDescribe}: sum and worst call, ns. */
    private static long heroSpentNanos, heroSpentMax;

    /** Diagnostics (the sandbox's per-frame trace): each live cloud's age, slot, slot share, wanted, drawn and volume share. */
    public static String heroTrace(float partial) {
        StringBuilder b = new StringBuilder();
        for (Event e : EVENTS) {
            if (!e.alive) continue;
            b.append(String.format(Locale.ROOT, "[age %.1f slot %b hero %.2f wanted %b drawn %b share %.2f]",
                    BlastTime.seconds(BlastTime.ticks(), e.born, partial), e.slot.heroSlot, e.slot.hero, e.slot.heroWanted, drawn(e), e.slot.volumeShare));
        }
        return b.toString();
    }

    /** Scenario log: calls, events, slotted, written. */
    public static String heroDescribe() {
        int slotted = 0;
        StringBuilder b = new StringBuilder();
        for (Event e : EVENTS) if (e.slot.heroSlot) slotted++;
        b.append(String.format(Locale.ROOT, "calls %d events %d slotted %d shown %d max %d entered %d left %d cpu %.2f ms/frame (max %.2f)", heroCalls,
                heroCandidates, slotted, heroesShown, HERO_MAX, heroEntered, heroLeft, heroSpentCalls > 0 ? heroSpentNanos * 1e-6 / heroSpentCalls : 0,
                heroSpentMax * 1e-6));
        b.append(" builds ").append(volBuilds);
        long[] grids = GROUND_READS.counted();
        b.append(String.format(Locale.ROOT, " ground grids %d in %.2f ms", grids[0], grids[1] * 1e-6));
        heroSpentNanos = heroSpentMax = 0;
        heroSpentCalls = 0;
        volBuilds = 0;
        if (EVENTS.size() > 4) return b.toString();
        for (Event e : EVENTS) {
            double t = BlastTime.seconds(BlastTime.ticks(), e.born, 0);
            b.append(String.format(Locale.ROOT, " [t %.1f life %.1f w %.2f alive %b water %b]", t, e.model.life(), e.slot.hero, e.alive, e.water != null));
        }
        return b.toString();
    }

    /** Client scenarios: age of the oldest live blast, s (−1: none). */
    public static double firstAge() {
        for (Event e : EVENTS) if (e.alive) return BlastTime.seconds(BlastTime.ticks(), e.born, 0);
        return -1;
    }

    /** Hero volumes drawn in the last frame (for the scenario log). */
    public static int heroesShown() {
        return heroesShown;
    }

    /**
     * Light and hot gas of the model's clouds on the frame's world ({@code HeatPass}): the fireball — a Lambertian grey body in the budget of the
     * model ({@link CloudModel#emittedLight}, as for {@link #fireballs} and the light on puffs); the gas — the cloud's thermal
     * (centre, radius, temperature and the model's rise); the front
     * of the shock wave ({@link #front(ChemicalFront, double, double, double, double[], double[])}). Flame and
     * the column above the fuel in the crater — belong to fires ({@code FireSmoke.heat}).
     */
    public static void heat(Vec3 eye, float partial, ua.zentix.incoming.client.fx.layer.HeatPass.Frame f, double air) {
        ClientLevel level = Minecraft.getInstance().level;
        for (Event e : EVENTS) {
            if (e.level != level || !e.alive) continue;
            double t = BlastTime.seconds(BlastTime.ticks(), e.born, partial);
            double bx = e.x - eye.x, by = e.y - eye.y, bz = e.z - eye.z;
            double r = e.model.ballRadius(t);
            if (r > 0) {
                e.model.emittedLight(t, BB);
                double h = e.model.ballHeight(t);
                if (BB[3] > 0) f.light(bx + e.model.ballX(t), by + h, bz + e.model.ballZ(t), r, BB[0], BB[1], BB[2], air, h);
            }
            // the thermal's hot gas — where its smoke is (carried by the wind)
            double cr = e.model.radius(t), ch = e.model.height(t);
            if (!e.model.ready() || t < e.model.life()) {
                f.hot(bx + e.model.driftX(t), by + Math.max(0, ch - cr), bz + e.model.driftZ(t), 2 * cr, cr, e.model.gasKelvin(t), e.model.rise(t));
            }
            if (e.source.underground() || e.source.chargeKg() <= 0 || t > FRONT_SECONDS) continue;
            if (front(e.front(), t, r, e.model.hob, FRONT)) f.chemicalFront(bx, by, bz, FRONT[0], FRONT[1], FRONT[2], FRONT_DN);
        }
    }

    /** The front is not sought beyond this age, s: at 2 km it is already sound (the jump at 450 kg there is a hundredth of a percent of the density). */
    static final double FRONT_SECONDS = 6;
    private static final double[] FRONT = new double[3], FRONT_DN = new double[4];

    /**
     * The visible shock-wave front of an ordinary explosion — the same law and the same pass as for the nuke ({@code NukeHeat},
     * {@code HeatPass.Frame#front}, {@link ShockOptics}): a sphere of the front of radius {@link ChemicalFront#radiusAt} at the place
     * of the explosion (for an airburst — in the air; there is none below ground), the jump in refractive index — from the compression behind the front
     * (Rankine–Hugoniot) at the Kinney–Graham pressure on it, the compression layer's thickness — {@link ShockOptics#DECAY_SHARE} of the length
     * of the positive phase behind the front. While the front is inside the fireball ({@code ball}), it is not visible — the ball is. There is no pressure
     * threshold besides visibility: the jump weakens with pressure by itself, and the pass drops a front that would give no
     * pixel a shift in {@code HeatPass.SHIFT_MIN} (for a Shahed at 1080p — roughly up to 150–250 m from the viewer at the
     * front; with binoculars — farther). In an ordinary explosion the pressure on the sphere is one at all heights: on the ground — the reflected
     * hemisphere (W × 1.8), in the air — a free sphere (⚠ the model does not compute the ground-reflected wave or the Mach stem of an airburst).
     * In {@code out} — the radius, the thickness (m) and the sine of the angle above the middle at the ground; in {@code dn} — the jump
     * at four heights. false — the front is not visible.
     */
    static boolean front(ChemicalFront front, double t, double ball, double hob, double[] out, double[] dn) {
        double r = front.radiusAt(t);
        if (!(r > ball) || r <= 0) return false;
        double l = ShockOptics.DECAY_SHARE * front.phaseLength(r);
        double jump = ShockOptics.indexJump(front.kpa(r), ua.zentix.incoming.client.fx.layer.HeatPass.N0);
        if (!(l > 0) || !(jump > 0)) return false;
        out[0] = r;
        out[1] = l;
        out[2] = Math.max(-1, Math.min(1, -Math.max(0, hob) / r));
        Arrays.fill(dn, jump);
        return true;
    }

    private static boolean front(ChemicalFront front, double t, double ball, double hob, double[] out) {
        return front(front, t, ball, hob, out, FRONT_DN);
    }

    /**
     * Fireball: the body — the ball's animation frame (from flash to soot) over what lies behind it, smaller than a few pixels —
     * a disc of its own light ({@link FarSprites#shaped}); the light around it — the glare and veil at any distance; up close and far — the same
     * frames.
     */
    private static void light(Event e, FarView view, FarSprites out, FxLights lights, double age, double bx, double by, double bz, double d,
                              double line) {
        double t = view.air(d, by);
        double ticks = e.ballTicks();
        if (ticks <= 0 || age >= ticks || t < Sight.THRESHOLD) return;
        double r, half, body;
        FxAtlas.Sprite sprite;
        double fire;
        // frame — by the ball's state: while burning — the share of burn time, cooling — the temperature (frames of the baked simulation
        // with its time and temperature, FxAtlas.fireballFrame); the body melts into smoke by the same share as the smoke shows through: by
        // glow against the sky light on its smoke (CloudModel.glowShare) — earlier by day than at night
        double s = age / 20, frame = FxAtlas.fireballFrame(s / Math.max(e.model.burnSeconds, 1e-6), e.model.ballKelvin(s),
                e.model.ballKelvin(e.model.burnSeconds));
        r = e.model.ballRadius(s);
        half = r * FxAtlas.fireballHalf(frame);
        body = CloudModel.glowShare(e.model.ballKelvin(s), view.skyLuminance());
        sprite = FxAtlas.fireballAt(frame, (e.seed & 1) != 0);
        fire = FxAtlas.fireLightAt(frame) * body;
        // Presentation and the particle light's working limit: a body hidden in smoke does not take up FxLights, as before FLASH.
        // The physical flux onto the world and the volumetric smoke are gathered separately and do not depend on this daytime cutoff.
        if (r <= 0 || body <= 0) return;
        // the wind carries the ball with its smoke (CloudModel.ballX): the picture, light and glow — from the same place
        bx += e.model.ballX(s);
        bz += e.model.ballZ(s);
        double h = e.ballHeight(age), b = e.brightness(age);
        double vis = visible(h, r, line), hidden = 1 - vis * e.open;
        float[] c = e.colour(age);
        // For a visible body, the source's flux onto particles is the same as onto the world.
        // The fire's brightness limit on the smoke it lights — presentation from the fire frame, without the day/night multiplier body.
        lights.add(bx, by + h, bz, r, e.emitted(age) * view.exposure(),
                FxAtlas.fireLightAt(frame) * CloudModel.glowShare(e.model.ballKelvin(s)), c[0], c[1], c[2]);
        if (vis > 0) {
            // fire glow (FxBloom): the model's ball is brighter than its frame on screen by this many times (the frame is shown at its own exposure)
            double hdr = b * view.exposure() / Math.pow(Math.max(FxAtlas.fireLightAt(frame), 1e-3), 2.2);
            out.shaped(bx, by + h, bz, r, sprite, half, FxAtlas.fireballMix(frame), b * view.exposure() * t, t, view.pixel(), c[0], c[1], c[2],
                    vis * body, vis * e.open, fire, hdr, LIGHT);
            brightest(view, bx, by + h, bz, vis);
        }
        // the ball is covered by a crest or a building: its light is scattered by the air above the edge — a glow where the place would be
        // visible while the ball glows; at any distance, like the glare (up close, behind a house, one flash alone is not enough on screen)
        if (hidden > 0) halo(view, out, bx, by + Math.max(line, h), bz, HALO_SIZE * r, b * body * hidden, fire, t, c);
    }

    /** The brightest body of the frame — for the log: the numbers of {@link Sight#light} of the last drawn one (in {@link #LIGHT}). */
    private static void brightest(FarView view, double x, double y, double z, double share) {
        if (LIGHT[2] * share <= BRIGHTEST[3] * BRIGHTEST[4]) return;
        double px = Math.sqrt(x * x + y * y + z * z) * view.pixel();
        BRIGHTEST[0] = LIGHT[0] / px;
        BRIGHTEST[1] = LIGHT[3] / px;
        BRIGHTEST[2] = LIGHT[4] / px;
        BRIGHTEST[3] = LIGHT[2];
        BRIGHTEST[4] = share;
    }

    /**
     * Soft light without a body (the glow of a covered ball) centred at (gx, gy, gz): a halo of radius rad — glowing air around
     * the ball; what is nearer to it, the glow covers ({@link FarSprites#glow}); smaller than a point — paler (the flux is the same). Brightness —
     * {@link #behind}.
     *
     * @param light brightness of the ball against a white screen, without the eye's adaptation
     * @param fire  the ball's fire on screen ({@link FxAtlas#fireLightAt}): the glow is not brighter
     */
    private static void halo(FarView view, FarSprites out, double gx, double gy, double gz, double rad, double light, double fire, double t, float[] c) {
        double d = Math.sqrt(gx * gx + gy * gy + gz * gz);
        double floor = Math.max(rad, 0.5 * Sight.MIN_PIXELS * view.pixel() * d), k = rad / floor;
        out.glow(gx, gy, gz, floor, rad, c[0], c[1], c[2], (float) (Math.min(behind(light, view.exposure(), t), fire) * k * k));
    }

    /**
     * Glow brightness of an occluded ball of brightness light against white (with air t and eye adaptation exposure,
     * {@link Sight#exposure}):
     * the share {@link #BEHIND} of its light, but no brighter than the veil of a visible ball
     * ({@link Sight#VEIL_PEAK}) — it is the same scattered light. At night the light is ×1200 ({@link Sight#adapted}),
     * and the glow at full strength would flood half the frame with cream, wider than the veil of the ball itself:
     * an occluded ball would shine brighter than an open one.
     */
    static double behind(double light, double exposure, double t) {
        return Math.min(Sight.VEIL_PEAK, light * BEHIND * exposure * t);
    }

    /**
     * Glow on the clouds above the spot while the ball shines ({@link #cloudGlow}): by day it is not visible; at night
     * the underside of the clouds above the blast flares up, in rain (solid clouds) more strongly. Close by
     * (nearer than three radii of the spot) a flash on the screen replaces it; a dimension without clouds has no glow.
     */
    private static void sky(Event e, FarView view, FarSprites out, double age, double bx, double by, double bz, double d, double line) {
        double r = e.ballRadius(), ticks = e.ballTicks();
        if (r <= 0 || age >= ticks || Double.isNaN(view.clouds())) return;
        double h = Math.max(SKY_LOW, view.clouds() - e.y), rs = SKY_SPREAD * h, share = e.near ? smoothstep(rs, 3 * rs, d) : 1;
        double gy = by + h, dc = Math.sqrt(bx * bx + gy * gy + bz * bz), t = view.air(dc, gy);
        if (share <= 0 || t < Sight.THRESHOLD) return;
        double vis = visible(h, rs, line);
        if (vis <= 0) return;
        double peak = SKY_PEAK * (SKY_CLEAR + (1 - SKY_CLEAR) * view.rain()) * t * vis * share;
        float[] c = e.colour(age);
        out.glow(bx, gy, bz, rs, rs, c[0], c[1], c[2], (float) (peak * cloudGlow(e.emitted(age), r, h, view.exposure())));
    }

    /**
     * Brightness of the underside of clouds at height h above a light source b of radius r against a white screen, with
     * the eye adaptation of the frame exposure ({@link Sight#exposure}), no brighter than white: the ball shines with
     * force b·r² (per unit π), the illuminance of the clouds is force / h², their brightness is
     * {@link #CLOUD_ALBEDO}·E/π. By day this is thousandths of the sky; at night hundreds of times brighter than it.
     */
    static double cloudGlow(double b, double r, double h, double exposure) {
        double k = r / h;
        return Math.min(1, CLOUD_ALBEDO * b * k * k * exposure);
    }

    /**
     * Which share of a clump (centre at height h above the base, radius r) is visible above the terrain line
     * {@code line} (0 — the place is open); the part below the base is in the ground and does not count.
     * Smoothed: the clump goes behind the ridge gradually.
     */
    public static double visible(double h, double r, double line) {
        return ua.zentix.incoming.nuclear.world.ThermalShadow.discShare(h, r, line);
    }

    static boolean isEmpty() {
        return EVENTS.isEmpty();
    }

    static void reset() {
        for (Event e : EVENTS) {
            e.alive = false;
            e.model.cancel();
        }
        EVENTS.clear();
        SOUNDS.clear();
        lastHeard = null;
    }

    /**
     * For the {@code SCENARIO} line: the last blast — place, material beneath it and water column
     * (height, m; none — 0).
     */
    public static String describeLast() {
        Event e = EVENTS.peekLast();
        if (e == null) return "none";
        BlastTarget t = e.model.target;
        return String.format(Locale.ROOT, "at %.1f %.1f %.1f, %s, %s%s, charge %.1f kg, water column %.1f m", e.x, e.y, e.z, e.ground,
                t.family().name().toLowerCase(Locale.ROOT), t.slab() > 0 ? String.format(Locale.ROOT, " %.1f m, hole %.1f m", t.slab(), t.hole()) : "",
                e.source.chargeKg(), e.water == null ? 0 : e.water.height);
    }

    /**
     * For the scenario log (once a second): how many distant blasts are alive and the last distant sound —
     * delay from the packet to the ear (and d / 17.15 — when the front should have arrived), volume, audibility
     * margin and losses on the lows (barrier, shadow, rain), how much the highs are quieter than the lows and how
     * much of that is from the ground. If nothing distant has happened yet — an empty line.
     */
    public static String describe() {
        String light = BRIGHTEST[4] <= 0 ? "" : String.format(Locale.ROOT, "; brightest: core %.1f px, overexposure %.0f, glare %.1f px, veil %.1f px, "
                + "visible %.2f", BRIGHTEST[0], BRIGHTEST[3], BRIGHTEST[1], BRIGHTEST[2], BRIGHTEST[4]);
        if (lastHeard == null) return EVENTS.isEmpty() ? "" : "blasts " + EVENTS.size() + light;
        Outdoor.Heard h = lastHeard;
        return String.format(Locale.ROOT, "blasts %d; sound: %.0f blocks, delay %d ticks (front %.1f ticks), volume %.3f, margin %.1f dB, barrier %.1f dB, "
                        + "shadow %.1f dB, rain %.1f dB, highs %.1f dB, of which ground %.1f dB", EVENTS.size(), lastDistance, lastDelay,
                lastDistance / Acoustics.SPEED, h.volume(), h.margin(), h.barrier(), h.shadow(), h.masking(), 20 * Math.log10(Math.max(1e-6, h.highs())),
                -h.ground()) + light;
    }

    private static Vec3 camera() {
        return Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
    }

    private static double smoothstep(double a, double b, double x) {
        double t = Math.max(0, Math.min(1, (x - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }


    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private final java.util.Map<Event, Optics> optics = new java.util.IdentityHashMap<>();

        private static final class Optics {
            double hidden, path;
            float open = 1;
            boolean glows = true;
            long traced = -RETRACE;

            void swap(Event e) {
                double h = e.hidden; e.hidden = hidden; hidden = h;
                double p = e.path; e.path = path; path = p;
                float o = e.open; e.open = open; open = o;
                boolean g = e.glows; e.glows = glows; glows = g;
                long t = e.traced; e.traced = traced; traced = t;
            }
        }
        private ViewRays viewRays = new ViewRays(TRACES_PER_TICK, CLEARS_PER_TICK);
        private double[] BRIGHTEST = new double[5];
        /** This view's volume slots: a feed chooses and fades its own, at its own camera, and leaves the main view's alone. */
        private final Slots<Event> slots = new Slots<>();
        private long heroNanos, fallbackNanos;
        private int heroesShown;
        /** And its own ribbon fallback ({@link MatterRows#fallback}): a feed without the volume leaves the main view's alone. */
        private double fallback;

        public void swap() {
            ViewRays oldRays = FarBlasts.viewRays; FarBlasts.viewRays = viewRays; viewRays = oldRays;
            optics.keySet().removeIf(e -> !e.alive);
            for (Event e : EVENTS) optics.computeIfAbsent(e, ignored -> new Optics()).swap(e);
            double[] oldBRIGHTEST = FarBlasts.BRIGHTEST;
            FarBlasts.BRIGHTEST = BRIGHTEST;
            BRIGHTEST = oldBRIGHTEST;
            slots.swap(EVENTS, e -> e.slot, (e, s) -> e.slot = s, e -> e.alive);
            long nanos = FarBlasts.heroNanos; FarBlasts.heroNanos = heroNanos; heroNanos = nanos;
            int shown = FarBlasts.heroesShown; FarBlasts.heroesShown = heroesShown; heroesShown = shown;
            double f = MatterRows.fallback; MatterRows.fallback = fallback; fallback = f;
            long fn = MatterRows.fallbackNanos; MatterRows.fallbackNanos = fallbackNanos; fallbackNanos = fn;
        }
    }

    /** A cloud's volume slot in one view ({@link #heroSlots}): its share, held (fading in or out), wanted this frame, volume share. */
    static final class Slot {
        /** Slot share 0..1 ({@link #heroes}); the matter rows of its volume parts take the rest. */
        double hero;
        /** Holds a slot (fading in or out). */
        boolean heroSlot;
        /** The selection wants it this frame. */
        boolean heroWanted;
        /** This frame's share of the cloud its volume draws (set before it emits, {@link #heroSlots}); the rest is matter rows. */
        double volumeShare;

        Slot copy() {
            Slot s = new Slot();
            s.hero = hero;
            s.heroSlot = heroSlot;
            s.heroWanted = heroWanted;
            s.volumeShare = volumeShare;
            return s;
        }
    }

    /**
     * One secondary view's slots per cloud, swapped in at its scope's start and out at its end ({@link ViewState#swap}): shared
     * slots let a camera feed choose the slots by its own screen and fade the main view's clouds in and out. A cloud the view
     * meets for the first time starts from the main view's slot (a feed opens without fading every volume in); one born inside
     * the view's scope leaves the main view a fresh slot.
     */
    static final class Slots<K> {
        private final java.util.Map<K, Slot> held = new java.util.IdentityHashMap<>();
        private boolean inside;

        void swap(Iterable<K> clouds, java.util.function.Function<K, Slot> get, java.util.function.BiConsumer<K, Slot> set,
                  java.util.function.Predicate<K> alive) {
            inside = !inside;
            held.keySet().removeIf(alive.negate());
            for (K k : clouds) {
                Slot current = get.apply(k), other = held.get(k);
                if (other == null) other = inside ? current.copy() : new Slot();
                held.put(k, current);
                set.accept(k, other);
            }
        }
    }
}
