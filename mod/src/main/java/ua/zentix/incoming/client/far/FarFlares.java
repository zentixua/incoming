package ua.zentix.incoming.client.far;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.guidance.Ballistics;
import ua.zentix.incoming.strike.WeaponSpec;

import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleSupplier;

/**
 * Decoy flares a weapon drops near its target ({@link WeaponSpec.Decoys}): seen from the flight's track alone, so the server sends
 * nothing for them. A pair every {@code gap} ticks of the flight, thrown to both sides and down: burning magnesium that sinks and
 * burns out in some three seconds. They burn hundreds of blocks from the eye, beyond where particles are drawn, so near and far
 * they are bright points of the distant picture ({@link FarSprites#light}), glare in a dark-adapted eye included.
 */
public final class FarFlares {
    /** Burn time, ticks, and its spread (est.: decoy flares burn 3–5 s). */
    static final int LIFE = 60, LIFE_SPREAD = 20;
    /** Radius of the burning body, blocks (est.). */
    private static final double RADIUS = 0.15;
    /** Its light against a white screen by day (est.: some 3·10⁵ cd from a body of this size, against 10⁴ cd/m²). */
    private static final double BRIGHTNESS = 400;
    /** Burning magnesium, slightly warm. */
    private static final float R = 1, G = 0.92f, B = 0.78f;
    /** Air drag on a flare, 1/tick (est.): it sinks at {@code g / DRAG}, some 12 m/s. */
    static final double DRAG = 0.04;
    /** Share of life after which it burns out. */
    private static final double FADE_FROM = 0.85;
    /** Lines of sight checked a tick, in turn, however many burn. */
    static final int RAYS_PER_TICK = 8;

    private static final List<Flare> FLARES = new ArrayList<>();
    @Nullable
    private static ClientLevel level;
    private static int cursor;
    private static final double[] POS = new double[3], LIGHT = new double[5];

    private FarFlares() {}

    /** One flare: where and with what velocity it was thrown, its own age and life, ticks; the eye's open line to it. */
    static final class Flare {
        final Vec3 from, v;
        final int life;
        int age;
        float open = 1, openPrev = 1;

        Flare(Vec3 from, Vec3 v, int life) {
            this.from = from;
            this.v = v;
            this.life = life;
        }
    }

    /** Once per client tick after {@code FlightTracks.tick}, while the level runs. */
    public static void tick() {
        var mc = Minecraft.getInstance();
        if (mc.level != level) {
            reset();
            level = mc.level;
        }
        if (level == null) return;
        FLARES.removeIf(f -> ++f.age >= f.life);
        long t = FlightTracks.now() - 1;
        for (FlightTrack track : FlightTracks.all()) {
            WeaponSpec.Decoys d = track.weapon == null ? null : track.weapon.spec().decoys();
            if (d == null || track.isDead() || !track.covers(t) || !route(FlightPhase.byId(track.phase(t)))) continue;
            if ((long) track.age(t) % d.gap() != 0) continue;
            track.at(t, POS);
            Vec3 at = new Vec3(POS[0], POS[1], POS[2]), aim = track.aim(t);
            if (d.dropping(Math.hypot(aim.x - at.x, aim.z - at.z))) pair(at, track.velocity(t), level.random::nextDouble);
        }
        // depth hides the burning point behind blocks, not its glare in the eye
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        for (Flare f : FLARES) f.openPrev = f.open;
        for (int i = 0, n = FLARES.size(); i < Math.min(n, RAYS_PER_TICK); i++) {
            Flare f = FLARES.get(cursor = (cursor + 1) % n);
            at(f, f.age, POS);
            f.open = FarFlightView.open(eye, POS[0], POS[1], POS[2], mc.options.getEffectiveRenderDistance() * 16.0) ? 1 : 0;
        }
    }

    /** Past its launch and not yet spent. */
    private static boolean route(FlightPhase ph) {
        return ph == FlightPhase.CRUISE || ph == FlightPhase.POP_UP || ph == FlightPhase.TERMINAL;
    }

    /** A pair thrown by a weapon at {@code at} flying at {@code v}: the air takes most of its speed at once (est.). */
    static void pair(Vec3 at, Vec3 v, DoubleSupplier r) {
        Vec3 flat = new Vec3(-v.z, 0, v.x);
        Vec3 side = flat.lengthSqr() < 1e-8 ? new Vec3(1, 0, 0) : flat.normalize();
        for (int s = -1; s <= 1; s += 2) {
            Vec3 out = v.scale(0.35).add(side.scale(s * (0.35 + 0.15 * r.getAsDouble()))).add(0, -0.15 - 0.1 * r.getAsDouble(), 0);
            FLARES.add(new Flare(at, out, LIFE + (int) (LIFE_SPREAD * r.getAsDouble())));
        }
    }

    /** Its place at {@code age} ticks: a body slowed by the air and pulled down. */
    static void at(Flare f, double age, double[] into) {
        double gone = (1 - Math.exp(-DRAG * age)) / DRAG;
        into[0] = f.from.x + f.v.x * gone;
        into[1] = f.from.y + f.v.y * gone - Ballistics.GRAVITY / DRAG * (age - gone);
        into[2] = f.from.z + f.v.z * gone;
    }

    static List<Flare> burning() {
        return FLARES;
    }

    static void collect(FarView view, FarSprites out) {
        Vec3 cam = view.camera();
        // presentation: a dark-adapted eye takes the string as one light: all together veil it like one pair, else by night they
        // melt into a blob; by day there is no veil to share
        double each = Math.min(1, Math.max(2.0 / Math.max(1, FLARES.size()), 1 / view.exposure()));
        for (Flare f : FLARES) {
            double age = f.age + view.partial();
            if (age >= f.life) continue;
            at(f, age, POS);
            double dx = POS[0] - cam.x, dy = POS[1] - cam.y, dz = POS[2] - cam.z, t = view.air(Math.sqrt(dx * dx + dy * dy + dz * dz), dy);
            double burn = Math.min(1, (1 - age / f.life) / (1 - FADE_FROM)), open = Mth.lerp(view.partial(), f.openPrev, f.open);
            out.light(dx, dy, dz, RADIUS, BRIGHTNESS * burn * view.exposure() * t, t, view.pixel(), R, G, B, open, open * each, LIGHT);
        }
    }

    static void reset() {
        FLARES.clear();
        level = null;
    }
}
