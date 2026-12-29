package ua.zentix.incoming.client.nuclear;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.nuclear.moment.FlashLaw;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.incoming.client.nuclear.moment.SceneClock;
import ua.zentix.incoming.client.nuclear.moment.Struck;
import ua.zentix.incoming.client.nuclear.moment.Weights;
import ua.zentix.incoming.client.render.ScreenProjection;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

/**
 * The one moment every effect of a nuclear flash reads: what the camera has of each live detonation ({@link Moment}) and what the scene asks now ({@link Weights}, by
 * {@link SceneClock} and the player's {@code atmosphere}). Taken once a frame from the light already sampled for it ({@link NukeLight#camera}); a reader in a tick has the last
 * frame's. Without a nuke it is empty and costs a look at an empty list.
 * <p>
 * In a replay a detonation sought is as good as one played: the scene is a function of its age. In the world one that came with entry, respawn or a portal is no flash.
 */
public final class NukeMoment {
    /** What a detonation keeps of its light at this eye; a seek hands it on. */
    static final class Felt {
        Struck struck = new Struck();
        final FlashLog log = new FlashLog();
        /** When its wave met this camera, s. */
        double met = Double.NaN;
        /** Of this frame, for the clock. */
        private double age, wave, roll;

        double strength() { return struck.strength(); }

        private SceneClock.Flash flash() { return new SceneClock.Flash(age, wave, roll, struck.strength(), struck.ears(), struck.since()); }
    }

    /** The weights move no faster than this, 1/s: faster than anything in the clock itself, so it holds only a cut of the camera or a step out of cover. */
    private static final double QUICKEST = 25;
    /** A camera that moved further than this in a frame, blocks, was put there. */
    private static final double CUT = 64;
    /** An age that goes back by more than this, s, is a replay's seek. */
    private static final double REWOUND = .2;
    /** After the wave the scene is over, s. */
    private static final double AFTER = 1;

    private static List<Moment> all = List.of();
    private static Weights weights = Weights.QUIET;
    private static double last = Double.NaN;
    @Nullable
    private static Entity eye;
    private static Vec3 stood = Vec3.ZERO;

    private NukeMoment() {}

    /** The live detonations whose wave this camera still waits for or has just met, the oldest first. */
    public static List<Moment> all() { return all; }

    /** Of {@link #all} the one the eyes are at now ({@link FlashLaw#lead}): the ball the arm hides, before which the lids are shut; null: none. */
    @Nullable
    public static Moment lead() {
        if (all.size() < 2) return all.isEmpty() ? null : all.getFirst();
        FlashLaw.Seen lead = FlashLaw.lead(seen());
        for (Moment m : all) if (m.id() == lead.id()) return m;
        return null;
    }

    /** {@link #all} as the laws of the track have them. */
    static List<FlashLaw.Seen> seen() {
        List<FlashLaw.Seen> seen = new ArrayList<>(all.size());
        for (Moment m : all) seen.add(new FlashLaw.Seen(m.id(), m.age(), m.felt(), m.met()));
        return seen;
    }

    /** What the scene asks now; {@link Weights#QUIET} when there is none. */
    public static Weights weights() { return weights; }

    /** The blow of detonation {@code id} could not sound. */
    static void unstruck(int id) { for (ClientNuclear.Active a : ClientNuclear.detonations()) if (a.d.id() == id) a.felt.struck.unheard(); }

    /** What is told of detonation {@code id}. */
    static FlashLog log(int id) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) if (a.d.id() == id) return a.felt.log.of(id);
        return new FlashLog();
    }

    /** What the flash of detonation {@code id} alone asks now, among the others ({@link SceneClock#of}); null: it has no scene. */
    @Nullable
    static Weights alone(int id) {
        List<SceneClock.Flash> flashes = new ArrayList<>();
        SceneClock.Flash its = null;
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            if (a.felt.strength() <= 0) continue;
            SceneClock.Flash f = a.felt.flash();
            flashes.add(f);
            if (a.d.id() == id) its = f;
        }
        return its == null ? null : SceneClock.of(its, flashes, devices());
    }

    private static SceneClock.Devices devices() {
        IncomingConfig.Client c = IncomingConfig.CLIENT;
        return new SceneClock.Devices(c.flashEyes.get(), c.flashHand.get(), c.flashDeafness.get(), c.mushroomRoar.get());
    }

    static void reset() {
        all = List.of();
        weights = Weights.QUIET;
        last = Double.NaN;
        eye = null;
    }

    /** The main view's frame, its light sampled. */
    static void frame(float partial) {
        List<ClientNuclear.Active> known = ClientNuclear.detonations();
        if (known.isEmpty()) {
            if (eye != null || weights != Weights.QUIET) reset();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 at = camera.getPosition();
        LocalPlayer p = mc.player;
        Entity through = mc.getCameraEntity();
        boolean cut = eye != null && (through != eye || at.distanceToSqr(stood) > CUT * CUT), replay = Replay.active();
        eye = through;
        stood = at;
        boolean own = p != null && through == p, asleep = own && p.isSleeping();

        List<Moment> now = null;
        for (ClientNuclear.Active a : known) {
            if (!a.live && !replay && a.felt.strength() <= 0) continue;
            double age = a.ticks(partial) / 20;
            double roll = MushroomModel.rollUpSeconds(a.d.yieldKt(), a.d.surface()) * a.d.scale();
            boolean shown = a.live || replay;
            // sought back into the scene: it is seen anew
            if (replay && age < a.felt.age - REWOUND) a.felt.struck = new Struck();
            double wave = Double.NEGATIVE_INFINITY;
            if (shown) {
                wave = a.d.arrivalTicks(at.distanceTo(a.d.burst())) / 20;
                boolean met = a.sounds.heard();
                if (!met) a.felt.met = Double.NaN;
                else if (Double.isNaN(a.felt.met)) a.felt.met = age;
                // the judge of the meeting is FrontMeeting; the law only foretells it
                if (met) wave = Math.min(wave, a.felt.met);
                boolean scene = age < wave + AFTER;
                if (scene || replay && !a.felt.struck.met()) {
                    Moment m = moment(a, camera, at, partial, age, wave, met, asleep);
                    // the ball blinds while it is whole, and no more once it is gone
                    double lit = m.strength() * (1 - smooth(.35 * roll, .8 * roll, age));
                    boolean before = EyeLids.before(m) > 0;
                    // a replay opened or sought behind the flash: as if this eye had stood here since it
                    if (replay && !a.live && !a.felt.struck.met()) a.felt.struck.stood(m.strength(), before);
                    else if (cut && age < .8 * roll) {
                        if (replay) a.felt.struck.stood(lit, before);
                        else a.felt.struck.moved(age, lit, before);
                    }
                    else a.felt.struck.light(age, lit, before);
                    if (scene && now == null) now = new ArrayList<>();
                    if (scene) now.add(new Moment(m.id(), age, m.strength(), a.felt.strength(), a.felt.struck.ears(), m.seen(), m.ball(), m.distance(), m.right(), m.up(), m.x(), m.y(), m.untilWave(), met));
                }
            }
            a.felt.age = age;
            a.felt.wave = wave;
            a.felt.roll = roll;
        }
        all = now == null ? List.of() : now;
        double time = TickTime.at(ClientNuclear.ticked(), partial) / 20;
        double most = Double.isNaN(last) ? 1 : Math.max(0, time - last) * QUICKEST;
        last = time;
        Weights to = Weights.QUIET;
        if (now != null) {
            List<SceneClock.Flash> flashes = new ArrayList<>();
            for (ClientNuclear.Active a : known) if (a.felt.strength() > 0) flashes.add(a.felt.flash());
            to = SceneClock.at(flashes, devices());
            if (!own || asleep || p.isSpectator() || p.isDeadOrDying()) to = to.bodiless();
        }
        if (to == Weights.QUIET && weights == Weights.QUIET) {
            told(known);
            return;
        }
        Weights next = to.near(weights, most);
        weights = to == Weights.QUIET && next.quiet() ? Weights.QUIET : next;
        FlashSounds.frame();
        told(known);
    }

    /** Keeps what the log says of each live flash, and says it when its scene is over. */
    private static void told(List<ClientNuclear.Active> known) {
        ClientNuclear.Active before = null;
        Moment lead = lead();
        for (ClientNuclear.Active a : known) {
            if (!a.live) continue;
            Moment its = null;
            for (Moment m : all) if (m.id() == a.d.id()) its = m;
            if (its == null) a.felt.log.end(a.d.id(), a.felt.met);
            else {
                a.felt.log.begin(its, before == null ? null : before.felt.log, before == null ? 0 : before.felt.age - a.felt.age);
                a.felt.log.frame(its, weights, weights.eyesShut() * EyeLids.before(lead), EyeShields.up(), EyeShields.none(a), FlashSounds.ringing());
            }
            before = a;
        }
    }

    private static final double[] CENTRE = new double[3];

    private static Moment moment(ClientNuclear.Active a, Camera camera, Vec3 at, float partial, double age, double wave, boolean met, boolean asleep) {
        FlashLight.Eye light = NukeLight.camera(a);
        MushroomModel.Shape shape = NukeBall.shape(a, partial);
        Vec3 ball = a.d.burst();
        if (shape != null) {
            NukeBall.centre(a, shape, CENTRE);
            ball = new Vec3(CENTRE[0], CENTRE[1], CENTRE[2]);
        }
        Vec3 to = ball.subtract(at);
        double distance = Math.max(to.length(), 1e-6);
        // the camera's own vectors: read, never changed
        Vector3f look = camera.getLookVector(), left = camera.getLeftVector(), over = camera.getUpVector();
        double depth = to.x * look.x + to.y * look.y + to.z * look.z, right = -(to.x * left.x + to.y * left.y + to.z * left.z);
        double up = to.x * over.x + to.y * over.y + to.z * over.z;
        double angle = Math.toDegrees(Math.acos(Math.clamp(depth / distance, -1, 1)));
        double strength = asleep ? 0 : light.person().strength() * NukeFlash.gaze(angle, true);
        boolean front = depth > 1e-3 * distance;
        return new Moment(a.d.id(), age, strength, 0, 0, light.seen(), ball, distance, Math.toDegrees(Math.atan2(right, depth)), Math.toDegrees(Math.asin(Math.clamp(up / distance, -1, 1))),
                front ? .5 + right / depth * ScreenProjection.horizontalScale() : Double.NaN, front ? .5 - up / depth * ScreenProjection.verticalScale() : Double.NaN,
                wave - age, met);
    }

    private static double smooth(double a, double b, double x) { return MushroomModel.smooth(a, b, x); }

    /** The columns of {@link #describe}. */
    public static final String COLUMNS = "age,until_wave,met,strength,felt,power,eyes_shut,glare,arm_up,arm_held,cut_off,roar,hush,let_go,gone,reveal";

    /** Diagnostics: the lead and the weights as one line of a table, seconds; empty without a scene. */
    public static String describe() {
        Moment m = lead();
        if (m == null) return "";
        Weights w = weights;
        return String.format(java.util.Locale.ROOT, "%.3f,%.3f,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f,%.3f", m.age(), m.untilWave(), m.met() ? 1 : 0, m.strength(), m.felt(),
                w.power(), w.eyesShut(), w.glare(), w.armUp(), w.armHeld(), w.cutOff(), w.roar(), w.hush(), w.letGo(), w.gone(), w.reveal());
    }
}
