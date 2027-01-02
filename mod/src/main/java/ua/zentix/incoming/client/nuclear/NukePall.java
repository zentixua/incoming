package ua.zentix.incoming.client.nuclear;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector4f;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.scene.light.Sight;
import ua.zentix.base.api.Sightline;
import ua.zentix.incoming.client.fx.layer.NukePass;
import ua.zentix.scene.sound.SoundFilters;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Client pall after the shock wave ({@link PallField}): the frame's nuclear light for the effects layer ({@link #frame}: fireballs and
 * the storms' fires for {@link NukePass}), and what pall does at the camera — muffles sound ({@link #muffle}) and sheds ash ({@link NukeAsh}). No separate packet:
 * the field follows the detonation model.
 */
public final class NukePall {
    /** Dust density at camera (1/block) → muffling: 0.9 in the densest dust (visibility 40 m). */
    static final double MUFFLE_PER_SIGMA = 25;

    private static final NukePass.Frame FRAME = new NukePass.Frame();
    /** Sun through the air for {@link #sky} (client thread). */
    private static final double[] THROUGH_AIR = new double[3];
    /** Frame light ({@link #frame}). */
    private static final Sky SKY = new Sky();
    /** Camera extinction (1/block), its mist component, and muffling 0..1 for the sound thread. */
    private static volatile float sigma, mist, muffle;
    /** Vertical dust optical depth at camera, above and below down to ground (pall and wall head; {@link #describe}). */
    private static volatile float tauUp, tauDown;
    /** Height of the ground under the camera, or of the level the wave's dust rests on there, this tick's and the last's: it follows the land evenly, or the light under the dust would jump at a cliff. NaN: not asked yet. */
    private static double ground = Double.NaN, groundWas;
    private static final double GROUND_FOLLOWS = .1;
    private static final int BESIDE = 12;
    private static volatile double earX, earY, earZ;

    private NukePall() {}

    /**
     * Whether pall muffles sounds: only while on screen (not OFF), and with "Muffle distant and occluded sounds"
     * enabled (Sound Physics Remastered does not override it: it has no dust knowledge).
     */
    static boolean muffles() {
        return dusty() && IncomingConfig.CLIENT.soundMuffling.get();
    }

    /** Whether the wave's dust is on screen. */
    private static boolean dusty() { return IncomingConfig.CLIENT.effectsQuality.get() != IncomingConfig.Client.EffectsQuality.OFF && !ua.zentix.incoming.client.matter.MatterPass.failed(); }

    /** Client tick: pall at camera — sound and ash. */
    static void tick(ClientLevel level, Vec3 cam, @Nullable Sightline.Heights heights) {
        List<ClientNuclear.Active> all = ClientNuclear.detonations();
        FireStorms.tick(all);
        if (all.isEmpty()) {
            unmuffle();
            sigma = mist = tauUp = tauDown = 0;
            ground = Double.NaN;
            NukeAsh.tick(level, cam, 0, 0, null);
            return;
        }
        double s = 0, wet = 0, densest = 0, dust = 0, up = 0, down = 0;
        // ash and wind from the detonation with densest camera pall
        ClientNuclear.Active nearest = null;
        double under = heights == null ? Double.NaN : heights.at(Mth.floor(cam.x), Mth.floor(cam.z));
        ClientNuclear.Active by = all.getFirst();
        for (ClientNuclear.Active a : all) if (a.d.burst().distanceToSqr(cam) < by.d.burst().distanceToSqr(cam)) by = a;
        // the lowest of the columns round the eye: a roof or a tree one stands on is not the ground
        double stands = under;
        for (int i = 0; i < 4 && heights != null; i++) {
            double beside = heights.at(Mth.floor(cam.x) + (i < 2 ? BESIDE : -BESIDE), Mth.floor(cam.z) + (i % 2 == 0 ? BESIDE : -BESIDE));
            if (!(beside >= stands)) stands = Double.isNaN(beside) ? stands : beside;
        }
        if (Double.isNaN(stands)) stands = by.d.groundY() + by.ground.at(cam.x, cam.z);
        // and where the wave's dust lies level, that level: from a hill each summit in sight, clear over the dust, counted as deep in it and was dark
        double lies = ua.zentix.incoming.client.matter.MatterPass.level(cam.x, cam.z);
        if (!Double.isNaN(lies)) stands = lies;
        groundWas = Double.isNaN(ground) ? stands : ground;
        ground = groundWas + (stands - groundWas) * GROUND_FOLLOWS;
        for (ClientNuclear.Active a : all) {
            double ticks = a.ticks(0);
            Detonation d = a.d;
            double dx = cam.x - d.burst().x, dz = cam.z - d.burst().z;
            // eye above ground zero and the terrain right below it (pall map where the column is unknown)
            double eye = cam.y - d.groundY(), floor = Double.isNaN(under) ? a.ground.at(cam.x, cam.z) : under - d.groundY();
            // dust-wall head at camera — mean, as in the frame (terrain and water below camera from pall map)
            double head = 0, wetHere = 0;
            BlastWall.Head wall = a.wall.head(a.seconds(0));
            if (wall != null) {
                wetHere = a.ground.hasWater() ? a.ground.water(cam.x, cam.z) : 0;
                double hard = a.ground.hasHard() ? a.ground.hard(cam.x, cam.z) : 0;
                head = wall.sigma(dx, dz, eye - floor, wetHere, hard);
                up += wall.tau(dx, dz, eye - floor, Double.POSITIVE_INFINITY, wetHere, hard);
                down += wall.tau(dx, dz, 0, eye - floor, wetHere, hard);
            }
            boolean pall = a.pall.visible(ticks);
            if (!pall && head <= 0) continue;
            PallField.Water water = water(a);
            // over water, head is spray
            double here = head, mist = head * wetHere;
            if (pall) {
                PallField.Over over = a.pall.over(dx, dz, ticks, water);
                here += over.sigma(eye, floor);
                mist += over.mist(eye, floor);
                up += over.tau(eye, Double.POSITIVE_INFINITY, floor);
                down += over.tau(floor, eye, floor);
            }
            if (here > densest) {
                densest = here;
                nearest = a;
            }
            s += here;
            wet += mist;
            dust = Math.max(dust, a.pall.ashRate(dx, dz, ticks, water));
        }
        // no underground dust: at eye use outdoor-air fraction, like the pall ray (sky light / 15, scene/view/OpenAir; all air in a
        // skyless dimension) — in a mine tunnel dust does not muffle sound or clip the ray
        double open = level.dimensionType().hasSkyLight() ? level.getBrightness(LightLayer.SKY, BlockPos.containing(cam)) / 15.0 : 1;
        s *= open;
        wet *= open;
        sigma = (float) s;
        mist = (float) wet;
        tauUp = (float) up;
        tauDown = (float) down;
        if (muffles()) {
            // muffling changes smoothly: pall covers over seconds
            float target = (float) (1 - Math.exp(-MUFFLE_PER_SIGMA * s));
            muffle += (target - muffle) * 0.1f;
        } else {
            unmuffle();
        }
        earX = cam.x;
        earY = cam.y;
        earZ = cam.z;
        // debris comes from dust: spray haze carries none
        NukeAsh.tick(level, cam, dust, s - wet, nearest);
    }

    /** Ash over a place {@code back} ticks before the moment shown, 0..1. */
    static double ash(List<ClientNuclear.Active> all, Vec3 cam, float partial, double back) {
        double most = 0;
        for (ClientNuclear.Active a : all) {
            double ticks = a.ticks(partial) - back;
            if (ticks > 0 && a.pall.visible(ticks)) most = Math.max(most, a.pall.ashRate(cam.x - a.d.burst().x, cam.z - a.d.burst().z, ticks, water(a)));
        }
        return most;
    }

    /** Water and hard-ground fractions beneath detonation pall (dx, dz from ground zero), from its {@link PallGround} map. */
    static PallField.Water water(ClientNuclear.Active a) {
        double x0 = a.d.burst().x, z0 = a.d.burst().z;
        PallGround g = a.ground;
        return new PallField.Water() {
            @Override
            public double at(double dx, double dz) {
                return g.water(x0 + dx, z0 + dz);
            }

            @Override
            public double hard(double dx, double dz) {
                return g.hasHard() ? g.hard(x0 + dx, z0 + dz) : 0;
            }
        };
    }

    static void reset() {
        unmuffle();
        sigma = mist = tauUp = tauDown = 0;
        ground = Double.NaN;
        FRAME.clear();
        NukeAsh.reset();
    }

    /** Clear pall muffling at once (replay seek, logout, setting): loops receive a filter without it. */
    private static void unmuffle() {
        if (muffle > 0.01f) SoundFilters.restoreLoops();
        muffle = 0;
    }

    /**
     * How much pall muffles this sound: 0 — none, up to 0.9 in the densest dust, from ear density and path through dust
     * (not for sound at the ear or UI; pall disabled or distant sound not muffled — {@link #muffles}). Called from
     * the sound thread.
     */
    public static float muffle(SoundInstance sound) {
        float m = muffle;
        if (m <= 0.01f || sound.getSource() == SoundSource.MUSIC || sound.getSource() == SoundSource.RECORDS
                || sound.getSource() == SoundSource.MASTER && sound.isRelative()) return 0;
        double d = sound.isRelative() ? Math.sqrt(sound.getX() * sound.getX() + sound.getY() * sound.getY() + sound.getZ() * sound.getZ())
                : Math.sqrt(Mth.square(sound.getX() - earX) + Mth.square(sound.getY() - earY) + Mth.square(sound.getZ() - earZ));
        return m * (float) (1 - Math.exp(-sigma * Math.max(8, d)));
    }

    /**
     * The frame's nuclear light, null: none. Drawn are up to four detonations with a ball, the nearest to the camera; two storms' fires on the
     * surfaces; the balls that light the world, also from behind the viewer.
     */
    @Nullable
    public static NukePass.Frame frame(ClientLevel level, Vec3 eye, float partial) {
        List<ClientNuclear.Active> all = ClientNuclear.detonations();
        if (all.isEmpty()) return null;
        NukePass.Frame f = FRAME;
        f.clear();
        double range = Sight.range(level.getRainLevel(partial), level.getThunderLevel(partial)), air = Sight.KOSCHMIEDER / range;
        // the air in model meters (all detonations share one scale)
        NukeBall.air(all.getFirst().d, eye, range, f.air);
        light(level, eye, partial, f, all.getFirst().d.burst().x - eye.x, all.getFirst().d.burst().z - eye.z);
        openSky(level, f.openSky, f.faceShade);
        double open = 0.2126 * PallLight.linear(f.openSky.x) + 0.7152 * PallLight.linear(f.openSky.y) + 0.0722 * PallLight.linear(f.openSky.z);
        f.ballsLit = NukeBall.balls(all, eye, partial, air, f.exposure, open, f.balls, f.ballLight, f.ballUnder, f.ballHeld, dusty() ? f.ballDust : null);
        f.ballGround = (float) (Double.isNaN(ground) ? eye.y : Mth.lerp(partial, groundWas, ground) - eye.y);
        flash(all, eye, partial, f);
        List<ClientNuclear.Active> near = new ArrayList<>(all);
        near.sort(Comparator.comparingDouble(a -> a.d.burst().distanceToSqr(eye)));
        float clouds = level.effects().getCloudHeight();
        boolean fires = FireStorms.frame(near, eye, partial, Float.isNaN(clouds) ? 1e6f : (float) (clouds - eye.y), f);
        near.removeIf(a -> !shown(a, partial));
        f.drawn = Math.min(near.size(), NukeBall.BALLS);
        // farthest first
        for (int i = 0; i < f.drawn; i++) NukeBall.write(near.get(f.drawn - 1 - i), i, eye, partial, f);
        boolean flashed = f.flash.x < 1 || f.flash.z > 0;
        return f.drawn > 0 || f.ballsLit || fires || flashed ? f : null;
    }

    /**
     * Open-sky light on a white block as drawn by Minecraft, on screen, into {@code out}: frame lightmap
     * (sky 15, block light 0; time of day, brightness setting, potions, dimension), and dimension block-face shading
     * into {@code shade} (top, bottom, north and south, west and east). Used by frame output to infer world color under ball light:
     * a pixel divided by sky light and its face shading gives the block's own color.
     */
    private static void openSky(ClientLevel level, Vector3f out, Vector4f shade) {
        int c = Minecraft.getInstance().gameRenderer.lightTexture().lightPixels.getPixelRGBA(0, 15);
        out.set((c & 0xFF) / 255f, (c >> 8 & 0xFF) / 255f, (c >> 16 & 0xFF) / 255f);
        shade.set(level.getShade(Direction.UP, true), level.getShade(Direction.DOWN, true), level.getShade(Direction.NORTH, true),
                level.getShade(Direction.EAST, true));
    }

    /** The detonation still has its fireball. */
    private static boolean shown(ClientNuclear.Active a, float partial) {
        ua.zentix.incoming.nuclear.model.MushroomModel.Shape s = NukeBall.shape(a, partial);
        return s != null && NukeBall.left(s.t(), a.d) > 0;
    }

    /**
     * Frame sun and sky. Their light is linear ({@link PallLight}): a white horizontal wall under noon sun and sky is 1, like the top of a white block by day.
     * Sky is Minecraft's drawn sky in linear space ({@link PallLight#SKY}: about a fifth of daylight at noon); the sun supplies the rest to white.
     */
    private static void light(ClientLevel level, Vec3 eye, float partial, NukePass.Frame f, double x, double z) {
        sky(level, eye, partial, litTop(partial), SKY);
        f.sun.set(SKY.sx, SKY.sy, 0);
        f.day = SKY.day;
        f.skyLight.set(SKY.sky[0], SKY.sky[1], SKY.sky[2]);
        f.sunLight.set(SKY.sun[0], SKY.sun[1], SKY.sun[2]);
        // airlight: the sky vanilla draws behind distant matter, without its sun, moon and stars (pall.glsl: pallAirLightOf); it dims with the sky under the flash
        float[] fog = ua.zentix.incoming.client.fx.layer.FxLayer.fogColor(), far = ua.zentix.scene.light.PackAir.far(level, partial, fog, x, z, false);
        float shownDay = (float) PallLight.display(NukeLight.daylight());
        float[] up = far == fog ? SKY.shown : far;      // a pack paints a sky of its own, and only its horizon is known
        f.airSky.set(up[0] * shownDay, up[1] * shownDay, up[2] * shownDay);
        f.airFog.set(far[0] * shownDay, far[1] * shownDay, far[2] * shownDay, Minecraft.getInstance().gameRenderer.getRenderDistance());
        f.exposure = SKY.exposure;
        f.bodyExposure = (float) NukeLight.bodyExposure();
    }

    /** Frame sun and sky ({@link #light}): sun direction and daylight strength, sun and sky light, on-screen sky light. */
    static final class Sky {
        /** Sun direction (x, y; z = 0) and daylight strength 0..1. */
        float sx, sy, day;
        /** Per-channel sun light on the ground and sky light, linear: white horizontal wall at noon = 1. */
        final float[] sun = new float[3], sky = new float[3];
        /**
         * Per-channel sun light above the air ({@link #sunAt} before the air), linear: weather and the remainder to white after sky
         * light; zero once the sun is below the horizon of {@link Sight#SUN_TOP}.
         */
        final float[] top = new float[3];
        /** Share of the sun's beam that weather and the horizon leave; the frame's exposure is not in it. */
        float beam;
        /** Eye altitude above sea level (the world's, {@code Sea.of}), blocks: the shader's sun height is p.y plus it. */
        float eyeUp;

        /**
         * Sun light on matter at altitude {@code height} blocks (= m) above sea level (the world's, {@code Sea.of}: one reference for
         * every detonation, cap, pall and wall), per channel, into {@code into}: {@link #top} through the air of its beam
         * ({@link Sight#sunThroughAir}); the copy in {@code pall.glsl} is {@code pallSunBeam(pallSunHeight(p))}.
         */
        void sunAt(double height, double[] into) {
            if (top[0] <= 0 && top[1] <= 0 && top[2] <= 0) {
                java.util.Arrays.fill(into, 0, 3, 0);
                return;
            }
            Sight.sunThroughAir(sy, height, into);
            for (int c = 0; c < 3; c++) into[c] *= top[c];
        }
        /** Minecraft's sky colour on screen ({@code ClientLevel.getSkyColor}): the sky disc vanilla draws. */
        final float[] shown = new float[3];
        /**
         * Eye adaptation ({@code Sight.adapted}): glow of the ball into the frame.
         */
        float exposure;
    }

    /**
     * Altitude above sea level (the world's, {@code Sea.of}) of the highest matter of all detonations, blocks: the cloud's top by its law, or {@link Sight#SUN_TOP}
     * while one has no cloud. The frame computes sunlight while the sun stands above this height's horizon.
     */
    private static double litTop(float partial) {
        double top = 0;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            ua.zentix.incoming.nuclear.model.MushroomModel.Shape s = NukeBall.shape(a, partial);
            if (s == null) return Sight.SUN_TOP;
            top = Math.max(top, a.d.groundY() - ua.zentix.incoming.client.fx.ClientAir.now().sea() + a.d.blocks(s.top()));
        }
        return Math.min(top, Sight.SUN_TOP);
    }

    /** Sun and sky at {@code eye} into {@code into} (as in {@link #light}), sunlight computed up to {@link Sight#SUN_TOP}. */
    static void sky(ClientLevel level, Vec3 eye, float partial, Sky into) {
        sky(level, eye, partial, Sight.SUN_TOP, into);
    }

    /**
     * Sun and sky at {@code eye} into {@code into}: sunlight above the air while the sun stands above the horizon of altitude
     * {@code top} (blocks above sea level), zero below it.
     */
    static void sky(ClientLevel level, Vec3 eye, float partial, double top, Sky into) {
        into.eyeUp = (float) (eye.y - ua.zentix.incoming.client.fx.ClientAir.now().sea());
        float angle = level.getTimeOfDay(partial) * Mth.TWO_PI;
        into.sx = -Mth.sin(angle);
        into.sy = Mth.cos(angle);
        // clouds of rain and thunder dim the sun everywhere; vanilla's daylight at the eye fades from 10° to −3.4° (smooth)
        float weather = ua.zentix.scene.light.WorldLight.weather(level, partial);
        float day = smooth(-0.06f, 0.18f, into.sy) * weather;
        into.day = day;
        Vec3 skyColor = level.getSkyColor(eye, partial);
        into.shown[0] = (float) skyColor.x;
        into.shown[1] = (float) skyColor.y;
        into.shown[2] = (float) skyColor.z;
        float night = 1 - day;
        // at night, no darker than sky light on wall and mushroom billows (FarView.ambient, 0.17 on screen): night sky color is almost
        // black, so pall behind the front would form a black curtain over the city while the dust wall and world remain visible
        float ambient = FarView.ambient(level, partial);
        float floor = (float) PallLight.linear(nightSky(ambient, night));
        into.sky[0] = skyLight(skyColor.x, floor);
        into.sky[1] = skyLight(skyColor.y, floor);
        into.sky[2] = skyLight(skyColor.z, floor);
        // direct sunlight above the air while it reaches the highest matter (earth's shadow, not the eye's daylight: a cap kilometres
        // up stays sunlit after ground sunset); on the ground, through the air along its slant column (Sight.sunThroughAir: Rayleigh +
        // clear-day haze, every elevation and height), relative to the overhead sun: white at noon, redder and dimmer as it sinks
        boolean up = weather > 0 && Sight.sunAbove(into.sy, top);
        Sight.sunThroughAir(into.sy, 0, THROUGH_AIR);
        for (int c = 0; c < 3; c++) {
            into.top[c] = up ? sunLight(1, into.sky[c], weather) : 0;
            into.sun[c] = (float) (THROUGH_AIR[c] * into.top[c]);
        }
        // mushroom glow is a black body at real brightness (noon white wall = 1): into frame at the frame's one exposure
        // (NukeLight.frameExposure; the ball's own film curve cancels it, so only the light it casts changes)
        into.exposure = (float) NukeLight.frameExposure();
        // daylight on matter under the flash: the same one exposure (DESIGN fireball-light §4.1), 1 without a flash or at night
        float daylight = (float) NukeLight.daylight();
        into.beam = up ? weather : 0;
        for (int c = 0; c < 3; c++) {
            into.sky[c] *= daylight;
            into.top[c] *= daylight;
            into.sun[c] *= daylight;
        }
    }

    /** The eye's veil below this share of white is not drawn (under half a screen step at its peak). */
    static final double VEIL_FLOOR = 0.002;
    /** Copy of the composite's {@code FLASH_VEIL}: Stiles–Holladay 10·E/θ² over a white wall E/π is 31.4·F/θ², × this. */
    static final double FLASH_VEIL = 0.35;
    private static final org.joml.Vector4f COLUMN = new org.joml.Vector4f();

    /**
     * Peak of the composite's eye veil ({@code flashVeil}) this frame: at each ball's disc edge, 31.4·F/θ²·{@link #FLASH_VEIL}
     * with F the ball's light at the eye at the frame's exposure; the brightest ball.
     */
    static double veilPeak(NukePass.Frame f) {
        double peak = 0;
        for (int i = 0; i < 4; i++) {
            f.balls.getColumn(i, COLUMN);
            float r = COLUMN.w;
            if (r <= 0) continue;
            double d2 = COLUMN.x * COLUMN.x + COLUMN.y * COLUMN.y + COLUMN.z * COLUMN.z;
            double disc = Math.toDegrees(Math.atan(r / Math.sqrt(d2)));
            f.ballLight.getColumn(i, COLUMN);
            double light = 0.2126 * COLUMN.x + 0.7152 * COLUMN.y + 0.0722 * COLUMN.z;
            peak = Math.max(peak, FLASH_VEIL * 31.4 / (disc * disc) * light * r * r / Math.max(d2, r * r));
        }
        return peak;
    }

    /**
     * The frame's one exposure for the composite (DESIGN fireball-light §4.1): the daylight multiplier, the daylight share
     * that gives the eye's veil (only while a ball lights the frame), and the strongest amber dome with its direction, whose
     * light the composite keeps out of the daylight dimming.
     */
    static void flash(List<ClientNuclear.Active> all, Vec3 eye, float partial, NukePass.Frame f) {
        float amber = 0;
        Vec3 toward = new Vec3(0, 1, 0);
        for (ClientNuclear.Active a : all) {
            float k = NukeSky.amber(a, eye, partial);
            if (k > amber) {
                amber = k;
                toward = a.d.burst().subtract(eye).normalize();
            }
        }
        // the eye's veil only while it can show: its peak (at the ball's disc) above VEIL_FLOOR of white, else the composite
        // skips its per-pixel term (+0.24 ms at 1080p while it runs, RTX 4060 under the shader pack)
        boolean veil = f.ballsLit && NukeLight.reached() > 0 && veilPeak(f) >= VEIL_FLOOR;
        f.flash.set((float) NukeLight.daylight(), veil ? (float) (NukeLight.day() * NukeLight.reached()) : 0, amber, 0);
        f.amber.set((float) toward.x, (float) toward.y, (float) toward.z);
    }

    /** Channel sky light: Minecraft screen sky color converted to linear, fraction {@link PallLight#SKY}, at least floor. */
    static float skyLight(double display, float floor) {
        return Math.max((float) (PallLight.SKY * PallLight.linear(display)), floor);
    }

    /**
     * Channel sun light above the air: remainder up to white after sky light {@code sky}, colour factor {@code red} (on screen),
     * strength {@code weather} (rain and thunder clouds); {@link Sky#sunAt} passes it through the air ({@link Sight#sunThroughAir}).
     */
    static float sunLight(double red, float sky, float weather) {
        return weather * (float) (PallLight.linear(red) * Math.max(1 - sky, 0));
    }

    /** On-screen sky light on pall at night is at least this ({@code night} — night fraction 0..1): like sky light on wall billows. */
    static float nightSky(float ambient, float night) {
        return ambient * night;
    }

    private static float smooth(float e0, float e1, float x) {
        float t = Mth.clamp((x - e0) / (e1 - e0), 0, 1);
        return t * t * (3 - 2 * t);
    }

    /** Firestorm in frame on or off: client scenario measures pall with and without it (always on in game). */
    public static void firestorm(boolean on) {
        FireStorms.enabled = on;
    }

    /** Scenario line: pall at camera and in frame. */
    public static String describe() {
        NukePass.Frame f = FRAME;
        return String.format(java.util.Locale.ROOT, "sigma at camera %.4f /block (visibility %.0f blocks; mist %.4f), depth up %.2f down %.2f, muffle %.2f, ash %d, "
                        + "light: sun %.2f° day %.3f, sky %.4f %.4f %.4f, sun above air %.4f %.4f %.4f, on ground %.4f %.4f %.4f, "
                        + "%s: drawn %d, lit %b, exposure %.6g, body %.6g; firestorm: %s; nuclear camera: %s",
                sigma, sigma > 1e-5f ? 3.912 / sigma : Double.POSITIVE_INFINITY, mist, tauUp, tauDown, muffle, NukeAsh.alive(),
                Math.toDegrees(Math.asin(Mth.clamp(SKY.sy, -1, 1))), SKY.day, SKY.sky[0], SKY.sky[1], SKY.sky[2], SKY.top[0], SKY.top[1], SKY.top[2],
                SKY.sun[0], SKY.sun[1], SKY.sun[2], NukePass.describe(), f.drawn, f.ballsLit, f.exposure, f.bodyExposure, FireStorms.describe(), NukeLight.describe());
    }

    /**
     * The sun of {@link #light} for the matter engine: into {@code out} sun x, y (z = 0), the share of its beam that weather and the
     * horizon of a detonation's top leave, and the share of all daylight, the sky's too, that the frame shows under a flash (at the ground the sun may be down already: {@code Daylight} sees to it). Its colour and the sky's: {@link ua.zentix.scene.light.Daylight}.
     * Changes no frame.
     */
    public static void sun(ClientLevel level, Vec3 eye, float partial, float[] out) {
        double top = litTop(partial);
        Sky s = new Sky();
        sky(level, eye, partial, top, s);
        out[0] = s.sx;
        out[1] = s.sy;
        out[2] = s.beam;
        out[3] = (float) NukeLight.daylight();
    }
}
