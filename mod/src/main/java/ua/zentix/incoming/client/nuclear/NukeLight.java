package ua.zentix.incoming.client.nuclear;

import ua.zentix.base.api.Sightline;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.far.FarBlasts;
import ua.zentix.incoming.client.far.FarTerrain;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.base.api.BlackBody;
import ua.zentix.incoming.nuclear.model.FireballModel;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.util.Terrain;

import java.util.IdentityHashMap;
import java.util.Map;

/** One nuclear light sample and camera exposure per rendered frame, before fog, sky and effects. */
public final class NukeLight {
    private static Map<ClientNuclear.Active, FlashLight.Eye> CAMERA = new IdentityHashMap<>();
    private static final double PEAK = BlackBody.luminance(FireballModel.PEAK_K);
    private static long ticks;
    private static double last = Double.NaN, exposure = 1, bodyExposure = 1, day = 1, sky = 1;
    /** {@link #exposure} as it comes with the flash on, whatever the setting: the daylight dims by it ({@link #daylight}). */
    private static double dimming = 1;
    /**
     * The eye's slow adaptation, 0..1: how far it has adapted to a lasting light, growing with {@link #SLOW_UP_S} while the
     * ball's light exceeds the daylight and fading at that pace once it no longer does ({@link #adapt}).
     */
    private static double slow;
    /** What the land on the picture gives back of the balls' light against {@link #FIELD}: as the meter last told, and as the frame is held by it now. */
    private static double told = 1, shown = 1;
    /** The show the meter is asked in: an answer of the world before is none. */
    private static int show;
    /** A state rebuilt under a ball (a replay put to a moment, held there too, or an entry) waits for its first answer: that is taken whole, to be as bright as in play. */
    private static boolean first;
    /** A ball that gives the eye less than this in free sight, noon whites, leaves the frame as it is, whatever the meter says (est.). */
    private static final double OVER = 0.01;
    /** Game time of the meter's last question, s, and between two of them: by the show's own time, so that a video export, whose frames take as long as they take, asks at the same moments as play. */
    private static double asked = Double.NaN;
    private static final double APART = 0.04;
    /**
     * Share of the flash the frame follows by day (presentation, marked): the frame's exposure is the unflashed one times
     * r^{@value}, r = flash exposure / unflashed exposure (DESIGN fireball-light §4.1). A frame fully adapted to the ball's light
     * turned the day black (mock round 2); one that keeps the daylight exposure showed the brightest thing in the world as a
     * mid-grey disc on an ordinary day ({@code main} before this change: the glow ring at 2 radii as bright as the sky).
     */
    static final double FOLLOW_DAY = 0.5;
    /**
     * Share of the flash the frame follows once the eye has had time to adapt to a lasting light (presentation, est.): the
     * square root holds for a flash, and an eye or a camera held for seconds in a light tens of noons strong adapts most of
     * the way (cone light adaptation, auto-exposure). At {@value #FOLLOW_DAY} through a megaton's ten-second pulse the world
     * and the dust the ball lights stand at 3–9 whites for 15 s at 4.5 km from 1 Mt, one flat white and orange fill. Below
     * 1: the sun-lit day keeps a dim share beside the ball's light.
     */
    static final double FOLLOW_LASTING = 0.85;
    /**
     * presentation: whites at which what faces the ball by day begins to hold: over them the frame follows the light almost whole. At a kilometre from 15 kt the square root left it at 25 whites, and
     * a twentieth of that, which lit land throws into every shade, was itself white: no shadow of the ball showed on the screen at all until the second second. On film of a burst by day what faces the ball
     * is blinding and what is turned away is dark brown at once as the first white leaves.
     */
    static final double BLINDING = 6;
    /**
     * What an open field gives back of the light of a ball on the ground, in shares of a white wall that faces it: by it {@link #BLINDING} was set. The frame is held by what the land on the picture gives back
     * ({@link #shown}), as a camera meters it: the logarithmic mean over the picture (Reinhard et al. 2002, Photographic Tone Reproduction for Digital Images, eq. 1). By the wall that faces the ball alone
     * a street of walls that stand along the light, a quarter as bright as a field, was held as dark as a field, and land that a shader pack draws bright was let burn out.
     */
    static final double FIELD = 0.052;
    /** The ends of the meter against {@link #FIELD} (est., as the least and the most exposure of a camera): a cave's mouth is not turned to day, snow stays brighter than grass. */
    static final double DARKEST = 0.1, BRIGHTEST = 2;
    /** Share of the picture that must be land for the meter to be believed whole: a look at the sky keeps the field's. */
    private static final double ENOUGH = 0.15;
    /**
     * Time constant of that slow adaptation (presentation, est.): a flash under a second long (15 kt) keeps nearly the square
     * root, a pulse of seconds (100 kt and more) is followed to {@link #FOLLOW_LASTING} within a few seconds.
     */
    static final double SLOW_UP_S = 4.0;
    /** {@link FarView#ambient} of a clear night: the one-exposure change fades out toward it (night stays as it was). */
    static final double NIGHT_AMBIENT = 0.17;
    /**
     * presentation: with the flash switched off ({@code flash} 0, for a player whom it blinds or harms) a ball's light on the world never passes this share of a white wall at noon, however near the
     * ball the land is ({@code ballGentle}), and that ceiling rises over the ball's first {@link #GENTLE_S} s: the frame's exposure alone needs {@link NukeExposure#ADAPT_S}, and until then a night was white.
     */
    static final double GENTLE = 0.5, GENTLE_S = 0.5;
    /** This frame's {@link #flashSetting}, read by the frame (the law itself takes no game state). */
    static double setting = 1;
    private static boolean prepared;
    /** The game time (ticks plus partial tick) the frame's light was last sampled at. */
    private static double preparedAt = Double.NaN;

    private NukeLight() {}

    /**
     * Whether a fog-colour call at game time {@code at} must sample the light again: once per frame event, and on any new game
     * time. A Flashback video export draws its frames directly, without the frame events (replay.md): sampled per frame
     * event alone, an export keeps its pre-export exposure and shows the ball's light at the unflashed one, the world white.
     */
    static boolean fresh(boolean prepared, double preparedAt, double at) {
        return !prepared || at != preparedAt;
    }

    public static void begin(RenderFrameEvent.Pre e) {
        prepared = false;
    }

    /** A secondary invocation samples its own light, without resetting the primary prepared flag. */
    public static void newView() { prepared = false; }

    /** Camera setup is complete here; RenderFrameEvent.Pre still has the previous frame's camera position. */
    public static void frame(ViewportEvent.ComputeFogColor e) {
        ua.zentix.scene.view.FxViews.begin(e.getCamera());
        if (ua.zentix.scene.view.FxViews.skipped()) return;
        float partial = (float) e.getPartialTick();
        double at = TickTime.at(ticks, partial);
        if (!fresh(prepared, preparedAt, at)) return;
        prepared = true;
        preparedAt = at;
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        Vec3 camera = e.getCamera().getPosition();
        double now = at / 20, fire = 0, clear = 0;
        double ambient = FarView.ambient(level, partial);
        CAMERA.clear();
        var all = ClientNuclear.detonations();
        setting = flashSetting();
        double[] lights = new double[all.size()], ages = new double[all.size()];
        int i = 0;
        for (ClientNuclear.Active a : all) {
            FlashLight.Eye eye = sample(level, a, camera, partial);
            if (setting <= 0 && !ua.zentix.scene.view.FxViews.secondary()) eye = eased(a, eye, camera, partial, Double.isNaN(last) ? 1e9 : now - last);
            CAMERA.put(a, eye);
            fire += eye.light();
            clear += unhidden(a, camera, partial);
            lights[i] = eye.light();
            ages[i++] = a.seconds(partial);
        }
        reached = reach(reached, fire > 0 || level.getBrightness(LightLayer.SKY, BlockPos.containing(camera)) > 0, Double.isNaN(last) ? Double.NaN : Math.max(0, now - last));
        double lasting = lasting(ambient, lights, ages);
        update(now, ambient, fire, lasting, clear);
        if (!ua.zentix.scene.view.FxViews.secondary()) {
            NukeFlash.frame();
            NukeAsh.frame(level, camera, all, partial);
        }
    }

    /** Advance the one exposure state from a frame's summed illumination; no wall clock. */
    static void update(double now, double ambient, double fire) {
        update(now, ambient, fire, 0);
    }

    /**
     * How long the light has lasted, for a rebuilt state: the oldest age among the sources whose own light stands over the
     * daylight by {@link #ABOVE_DAY} (a cooled cloud of an earlier burst still emits a little and stays in the list for
     * minutes; its age is not the lasting light's).
     */
    static double lasting(double ambient, double[] lights, double[] ages) {
        double unflashed = Sight.exposure(ambient, 0), most = 0;
        for (int i = 0; i < lights.length; i++)
            if (Math.log(unflashed / Sight.exposure(ambient, lights[i])) > ABOVE_DAY) most = Math.max(most, ages[i]);
        return most;
    }

    /** As above; lasting: seconds the light has lasted ({@link #lasting}), for a rebuilt state. */
    static void update(double now, double ambient, double fire, double lasting) {
        update(now, ambient, fire, lasting, fire);
    }

    /** As above; clear: the balls' light at the eye if nothing stood before them. */
    static void update(double now, double ambient, double fire, double lasting, double clear) {
        sky = dayShare(ambient);
        day = sky * setting;
        bodyExposure = Sight.exposure(ambient, 0);
        double target = Sight.exposure(ambient, fire);
        double dt = Double.isNaN(last) ? 0 : Math.max(0, now - last);
        exposure = Double.isNaN(last) ? target : FlashLight.follow(exposure, target, dt, NukeExposure.ADAPT_S);
        dimming = Double.isNaN(last) ? target : FlashLight.follow(dimming, target, dt, NukeExposure.ADAPT_S);
        // the flash off: no moment of a frame not used to the light yet, in which shaded walls swelled pale and sank again
        if (setting <= 0) exposure = Math.min(exposure, target);
        double x = Math.log(1 / ratio(dimming, bodyExposure));
        // a rebuilt state (seek, world entry, sync, respawn) takes the adaptation of an eye that watched the light since it began
        slow = Double.isNaN(last) ? (x > ABOVE_DAY ? 1 - Math.exp(-Math.max(lasting, 0) / SLOW_UP_S) : 0) : adapt(slow, x, dt);
        // no ball shines any more: the next one starts by the field's measure, and no late answer is its own. A ball behind a trunk still shines on the land, and the meter goes on
        boolean shines = clear > OVER;
        if (!shines) { told = 1; show++; }
        first = shines && (first || Double.isNaN(last));
        shown = Double.isNaN(last) ? told : FlashLight.follow(shown, told, dt, NukeExposure.ADAPT_S);
        last = now;
    }

    /** What the land gives back, as the frame is held by it now. */
    static double shown() { return shown; }

    /** Whether the meter is to be asked in this frame. */
    public static boolean meterDue() { return first || !(Math.abs(last - asked) < APART); }

    /** For the meter's question of this frame ({@code BallMeter}). */
    public static int meterOf() {
        asked = last;
        return show;
    }

    /** The meter's answer to a question asked in {@code of}: what each place of the picture gives back ({@code ballMetered} in {@code fx_nuke}), below 0: no land there. */
    public static void metered(float[] places, int of) {
        if (of != show) return;
        told = back(places);
        boolean land = false;
        for (float p : places) land |= p >= 0;
        // before the land of an entered world is drawn there is nothing to go by
        if (!land) return;
        if (first) shown = told;
        first = false;
    }

    /** What the land in these places gives back against {@link #FIELD}, by the logarithmic mean. */
    static double back(float[] places) {
        double sum = 0;
        int land = 0;
        for (float p : places) {
            if (!(p >= 0)) continue;
            sum += Math.log(p + 1e-4);
            land++;
        }
        if (land == 0) return 1;
        double believed = Math.min(1, land / (ENOUGH * places.length));
        return Math.pow(Math.clamp(Math.exp(sum / land) / FIELD, DARKEST, BRIGHTEST), believed);
    }

    /**
     * The light counts as lasting while it stands over the daylight by more than this, ln(1/r) (est.: a tenth brighter than
     * the day; below that the frame's exposure is within 8 % of the unflashed one whatever the follow share).
     */
    static final double ABOVE_DAY = 0.1;

    /**
     * The slow adaptation a after dt seconds under a light x = ln(1/r) over the daylight: it grows while the light lasts and
     * fades at the same pace once it is gone (an eye readapts to the dark no faster than to the light), so the ball hidden
     * for a moment behind a tree keeps the adapted look.
     */
    static double adapt(double a, double x, double dt) {
        double k = Math.exp(-dt / SLOW_UP_S);
        return x > ABOVE_DAY ? 1 - (1 - a) * k : a * k;
    }

    /** Share of its light a ball {@code age} s old shows, linear: with the flash off it rises evenly on screen, each ball by its own age, whatever the eye sees of it; else whole. */
    static double rise(double age) {
        return setting > 0 ? 1 : Math.pow(Math.clamp(age / GENTLE_S, 0, 1), 2.2);
    }

    static double rise(ClientNuclear.Active a, float partial) { return rise(a.seconds(partial) * a.d.scale()); }

    /** Ceiling of the light of a ball {@code age} s old on the world, 0: none ({@link #GENTLE}). */
    public static double ceiling(double age) { return setting > 0 ? 0 : Math.max(GENTLE * rise(age), 1e-6); }

    /** What the eye takes of a ball's light changes by no more than this many times e a second with the flash off, and is not asked below {@link #LEAST} of it (presentation). */
    static final double EASE = 8, LEAST = 1e-3;

    /** The next share of a ball's light at the eye, {@code now} the one it has: evenly on screen, so that a trunk before the ball, or a far hill just read, is no blink. */
    static double ease(double shown, double now, double dt) {
        double most = EASE * Math.max(0, Math.min(dt, 10)), step = Math.log(Math.max(now, LEAST) / Math.max(shown, LEAST));
        return Math.max(shown, LEAST) * Math.exp(Math.clamp(step, -most, most));
    }

    /** The share {@link #ease} came to as light: at its {@link #LEAST} exactly none, or a thousandth of a ball filled a sealed shelter with amber fog. */
    static double taken(double shown) { return Math.max(0, (shown - LEAST) / (1 - LEAST)); }

    /** With the flash off: the light at the eye by the share {@link #ease} allows. */
    private static FlashLight.Eye eased(ClientNuclear.Active a, FlashLight.Eye eye, Vec3 camera, float partial, double dt) {
        double clear = unhidden(a, camera, partial);
        if (clear <= 0) return eye;
        double share = Math.min(1, eye.light() / clear);
        a.eyeShare = a.eyeShare < 0 ? Math.max(share, LEAST) : ease(a.eyeShare, share, dt);
        return new FlashLight.Eye(clear * taken(a.eyeShare), eye.peakLight(), eye.fluence(), eye.transmitted(), eye.seen(), eye.person());
    }

    /** The ball's light at {@code eye} with nothing before it. */
    private static double unhidden(ClientNuclear.Active a, Vec3 eye, float partial) {
        MushroomModel.Shape shape = NukeBall.shape(a, partial);
        if (shape == null) return 0;
        double[] centre = new double[3], rgb = new double[4];
        NukeBall.centre(a, shape, centre);
        FlashLight.world(shape, a.d.yieldKt(), a.d.surface(), rgb);
        double distance = a.d.metres(new Vec3(centre[0], centre[1], centre[2]).distanceTo(eye));
        return rgb[3] * FlashLight.dilution(shape.capR(), distance) * ThermalModel.transmittance(distance, a.d.visibility());
    }

    /** Pre-flash state, before the first live source starts to brighten the frame. */
    static void detonation(ClientLevel level) {
        if (Double.isNaN(last)) {
            exposure = dimming = bodyExposure = Sight.exposure(FarView.ambient(level, 0), 0);
            slow = 0;
            last = ticks / 20.0;
        }
    }

    static void tick() { ticks++; }
    /** The eye's flash exposure (dazzle, glare): ball light seen at this exposure is in eye units. */
    static double exposure() { return exposure; }
    static double bodyExposure() { return bodyExposure; }
    /** This frame's daylight share of the sky ({@link #dayShare}), without the Flash setting. */
    static double daySky() { return sky; }
    /** This frame's daylight share of the sky ({@link #dayShare}) times the Flash setting ({@link #flashSetting}). */
    public static double day() { return day; }

    /**
     * The player's Flash brightness setting, capped in calm mode (vanilla Hide Lightning Flashes, {@code Flash.calm}): it scales
     * how far over the eye's exposure the balls' light is shown and the eye's veil, like every other flash path. The daylight dims by the light alone,
     * whatever the setting ({@link #daylight}): it is for eyes that cannot bear the white, and a dark sky is none. Between full day and night (dusk) the
     * frame's exposure moves log-linearly between the unflashed one and r^{@value #FOLLOW_DAY} of it.
     */
    static double flashSetting() {
        double k = ua.zentix.incoming.IncomingConfig.CLIENT.flash.get();
        return ua.zentix.incoming.client.fx.Flash.calm() ? Math.min(k, ua.zentix.incoming.client.fx.Flash.CALM) : k;
    }

    /** Daylight share of the sky's ambient light: 1 by day, 0 at a clear night or darker. */
    static double dayShare(double ambient) {
        return Math.clamp((ambient - NIGHT_AMBIENT) / (1 - NIGHT_AMBIENT), 0, 1);
    }

    /** Flash exposure against the unflashed one, r ≤ 1. */
    static double ratio(double exposure, double bodyExposure) {
        return Math.min(1, exposure / Math.max(bodyExposure, 1e-30));
    }

    /**
     * The frame's one exposure for the ball's light (world, pall, mushroom, amber sky), relative to the eye's: by day the frame
     * follows the flash only partly ({@link #FOLLOW_DAY}, deepening toward {@link #FOLLOW_LASTING} as the eye adapts to a lasting
     * light: slow, the adaptation's share), so what the ball lights shows brighter than at the eye's full adaptation; at night 1,
     * as before. The ball's light is in eye units (× E = E0·r): at the frame's exposure E0·(daylight gain) it is × (daylight
     * gain) / r^day, and the change fades out with day.
     */
    static double ballGain(double ratio, double day, double slow, double shown) {
        return daylightGain(ratio, day, slow, shown) * Math.pow(Math.max(ratio, 1e-30), -day);
    }

    static double ballGain(double ratio, double day, double slow) {
        return ballGain(ratio, day, slow, 1);
    }

    static double ballGain(double ratio, double day) {
        return ballGain(ratio, day, 0);
    }

    /**
     * The same exposure for daylight terms (vanilla world, sky, clouds, the pall's sun and sky light), ≤ 1:
     * r^(f·day), f moving from {@link #FOLLOW_DAY} to {@link #FOLLOW_LASTING} with the slow adaptation's share, and less where that leaves what the picture shows far over white
     * ({@link #BLINDING}); {@code shown}: how much of the light the land on it gives back, a field's 1 ({@link #FIELD}).
     */
    static double daylightGain(double ratio, double day, double slow, double shown) {
        double f = FOLLOW_DAY + (FOLLOW_LASTING - FOLLOW_DAY) * Math.clamp(slow, 0, 1), r = Math.max(Math.min(ratio, 1), 1e-30), gain = Math.pow(r, f * day);
        // what faces the ball stands at so many whites; where that of it which the land gives back is far over white the frame follows the rest of the way
        return gain / (1 + (gain * Math.pow(r, -day) - 1) * shown / BLINDING);
    }

    static double daylightGain(double ratio, double day, double slow) {
        return daylightGain(ratio, day, slow, 1);
    }

    static double daylightGain(double ratio, double day) {
        return daylightGain(ratio, day, 0);
    }

    /** {@link #exposure} as the frame shows the ball's light: the one frame exposure (DESIGN fireball-light §4.1). */
    public static double frameExposure() {
        return exposure * ballGain(ratio(exposure, bodyExposure), day, slow, shown);
    }

    /** This frame's daylight multiplier under a ball's light, linear, ≤ 1 (1 without a ball or at night); the same with the flash off. */
    public static double daylight() {
        return daylightGain(ratio(dimming, bodyExposure), sky, slow, shown);
    }
    /**
     * Share of the eye's veil the camera has, 0..1: none in a mine, where no light comes, neither the ball's nor the sky's; it comes and goes within
     * {@link #REACH_S} at its mouth.
     */
    static double reached() { return reached; }

    private static final double REACH_S = 0.3;
    private static double reached = 1;

    /** One frame of {@link #reached}, {@code dt} s after the last (NaN: the first). */
    static double reach(double before, boolean light, double dt) {
        double to = light ? 1 : 0;
        return Double.isNaN(dt) ? to : before + Math.clamp(to - before, -dt / REACH_S, dt / REACH_S);
    }

    static FlashLight.Eye camera(ClientNuclear.Active a) { return CAMERA.getOrDefault(a, FlashLight.Eye.DARK); }

    /** Same light law for the player's eye at pulse acquisition and the frame camera at render time. */
    static FlashLight.Eye sample(ClientLevel level, ClientNuclear.Active a, Vec3 eye, float partial) {
        Detonation d = a.d;
        MushroomModel.Shape shape = NukeBall.shape(a, partial);
        if (shape == null && a.seconds(partial) > 0) return FlashLight.Eye.DARK;
        double radius = FireballModel.maxRadius(d.yieldKt(), d.surface());
        Vec3 source = d.burst();
        double light = 0;
        if (shape != null) {
            double[] centre = new double[3], rgb = new double[4];
            NukeBall.centre(a, shape, centre);
            source = new Vec3(centre[0], centre[1], centre[2]);
            FlashLight.world(shape, d.yieldKt(), d.surface(), rgb);
            light = rgb[3] * FlashLight.dilution(shape.capR(), d.metres(source.distanceTo(eye)));
        }
        double distance = d.metres(source.distanceTo(eye));
        double total = ThermalModel.transmittance(distance, d.visibility());
        // Use the same uniform-air path for beam and total, as world relight; subtracting an altitude-thinned
        // beam from a sea-level total would erase scattered light at an elevated burst.
        double beam = Math.exp(-Sight.KOSCHMIEDER * distance / d.visibility());
        double ballRadius = shape != null ? d.blocks(shape.capR()) : d.blocks(radius);
        double share = visible(level, eye, source, d.groundY(), ballRadius);
        // glare and dazzle keep a yes/no source: seen while most of the disc is
        boolean seen = share >= 0.5;
        int sky = level.getBrightness(LightLayer.SKY, BlockPos.containing(eye));
        double through = FlashLight.transmission(share, sky, total, beam);
        // Fluence/peak use original burst geometry; current illumination follows the rising and drifting cap.
        double burstDistance = d.metres(d.burst().distanceTo(eye));
        double burstTotal = ThermalModel.transmittance(burstDistance, d.visibility());
        double burstBeam = Math.exp(-Sight.KOSCHMIEDER * burstDistance / d.visibility());
        double burstThrough = FlashLight.transmission(share, sky, burstTotal, burstBeam);
        double peak = PEAK * FlashLight.dilution(radius, burstDistance), fluence = d.fluence(eye);
        return new FlashLight.Eye(light * through, peak * burstThrough, fluence * burstThrough / Math.max(burstTotal, 1e-30), burstThrough, seen,
                FlashLight.Person.of(FlashLight.finds(share, sky), fluence, burstTotal, peak * burstTotal));
    }

    /**
     * Visible share of the ball disc: loaded near blocks plus the existing bounded distant terrain ray, never chunk
     * loading. The near 48 blocks stay a yes/no test (a wall at the eye hides everything); beyond them the terrain line
     * covers the ball from below as for conventional fireballs ({@link FarBlasts#visible}). A single ray to the centre
     * of a ground ball, which sits at ground level for its first seconds, was hidden by tree crowns 2 km out while
     * 94–98 % of the disc was open, and dropped the light 3.5 times (Zearth audit 09.11.2026).
     */
    static double visible(ClientLevel level, Vec3 eye, Vec3 source, double groundY, double radius) {
        Vec3 delta = source.subtract(eye);
        // Same 48-block near ray as NuclearWarhead.sees; the terrain ray handles the remaining distance.
        Vec3 near = eye.add(delta.scale(Math.min(1, 48 / Math.max(delta.length(), 1e-3))));
        if (!Terrain.readyAlong(level, eye, near)) return 0;
        if (level.clip(new ClipContext(eye, near, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE,
                Minecraft.getInstance().getCameraEntity())).getType() != HitResult.Type.MISS) return 0;
        return share(FarTerrain.of(level), near, source, groundY, radius);
    }

    /**
     * Share of a ball (centre {@code centre}, radius blocks, standing on {@code groundY}) above the terrain line seen
     * from {@code from}: the ray runs from the ground under the centre, so the line is its height above that ground.
     */
    static double share(Sightline.Heights heights, Vec3 from, Vec3 centre, double groundY, double radius) {
        double line = Sightline.trace(heights, centre.x, groundY, centre.z, from.x, from.y, from.z).hidden();
        return FarBlasts.visible(centre.y - groundY, Math.max(radius, 1), line);
    }

    /** Diagnostic only; samples and clock are not advanced by readers. */
    public static String describe() {
        double fire = 0;
        for (FlashLight.Eye eye : CAMERA.values()) fire += eye.light();
        return String.format(java.util.Locale.ROOT, "time %.3f s, eye %.6g, exposure %.6g, body %.6g, day %.2f, slow %.3f, given back %.3f (told %.3f), frame %.6g, daylight %.4f, sources %d",
                last, fire, exposure, bodyExposure, day, slow, shown, told, frameExposure(), daylight(), CAMERA.size());
    }

    static void reset() {
        CAMERA.clear();
        ticks = 0;
        last = Double.NaN;
        exposure = dimming = bodyExposure = 1;
        day = sky = 1;
        slow = 0;
        told = shown = 1;
        show++;
        first = false;
        asked = Double.NaN;
        setting = 1;
        reached = 1;
        prepared = false;
        preparedAt = Double.NaN;
    }

    /** Saved only for secondary views; swapping leaves the primary draw path and operation order unchanged. */
    public static final class ViewState {
        private Map<ClientNuclear.Active, FlashLight.Eye> CAMERA = new IdentityHashMap<>();
        private double last = Double.NaN;
        private double exposure = 1;
        private double bodyExposure = 1;
        private double dimming = 1;
        private double day = 1;
        private double sky = 1;
        private double slow, reached = 1, told = 1, shown = 1;
        private int show;
        private boolean first;
        private boolean prepared;
        private double preparedAt = Double.NaN;

        public void swap() {
            Map<ClientNuclear.Active, FlashLight.Eye> oldCAMERA = NukeLight.CAMERA;
            NukeLight.CAMERA = CAMERA;
            CAMERA = oldCAMERA;
            double oldlast = NukeLight.last;
            NukeLight.last = last;
            last = oldlast;
            double oldexposure = NukeLight.exposure;
            NukeLight.exposure = exposure;
            exposure = oldexposure;
            double oldbodyExposure = NukeLight.bodyExposure;
            NukeLight.bodyExposure = bodyExposure;
            bodyExposure = oldbodyExposure;
            double olddimming = NukeLight.dimming;
            NukeLight.dimming = dimming;
            dimming = olddimming;
            double oldday = NukeLight.day;
            NukeLight.day = day;
            day = oldday;
            double oldsky = NukeLight.sky;
            NukeLight.sky = sky;
            sky = oldsky;
            double oldslow = NukeLight.slow;
            NukeLight.slow = slow;
            slow = oldslow;
            double oldtold = NukeLight.told;
            NukeLight.told = told;
            told = oldtold;
            int oldshow = NukeLight.show;
            NukeLight.show = show;
            show = oldshow;
            boolean oldfirst = NukeLight.first;
            NukeLight.first = first;
            first = oldfirst;
            double oldshown = NukeLight.shown;
            NukeLight.shown = shown;
            shown = oldshown;
            double oldreached = NukeLight.reached;
            NukeLight.reached = reached;
            reached = oldreached;
            boolean oldprepared = NukeLight.prepared;
            NukeLight.prepared = prepared;
            prepared = oldprepared;
            double oldpreparedAt = NukeLight.preparedAt;
            NukeLight.preparedAt = preparedAt;
            preparedAt = oldpreparedAt;
        }
    }
}
