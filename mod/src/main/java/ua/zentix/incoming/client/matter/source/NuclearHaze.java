package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.FireStormLaw;
import ua.zentix.incoming.nuclear.model.SmokeParcels;

import java.util.ArrayList;
import java.util.List;

/**
 * The nuclear haze blanket's causes: dust the wave lifts out to kilometres, with the heat the flash left in the ground under it, and the
 * smoke of the burning zone. How the blanket spreads, thins and settles is the air's.
 */
public final class NuclearHaze {
    static final double UNEVEN = 0.6;
    /** Moments of the fire's day, strike-clock s. */
    static final int KEYS = 48;

    private NuclearHaze() {}

    /** Wave of {@code kt} kilotons {@code hob} m above the ground, air visibility {@code visibilityM}, from the crater's edge {@code inner} m out. */
    public static MatterSource wave(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner) {
        return new MatterSource(List.of(), GroundWave.nuclear(kt, Math.max(0, hob), surfaceBurst, visibilityM, inner));
    }

    /** The wave of a detonation in the game: its front, its map scale, its ground. */
    public static MatterSource wave(Detonation d) {
        return new MatterSource(List.of(), metres(d).scaled(d.scale(), r -> d.arrivalTicks(d.slantOf(r)) / 20));
    }

    /** Its dust still in the air at age {@code age}, s, for a viewer who comes then ({@link GroundWave#left}): lifted at once at that age. */
    public static Front left(Detonation d, double age) {
        return GroundWave.left(metres(d), age / d.scale()).scaled(d.scale(), r -> age);
    }

    private static Front metres(Detonation d) {
        return wave(d.yieldKt(), d.hobMetres(), d.surface(), d.visibility(), d.surface() ? CraterModel.radius(d.yieldKt(), CraterModel.Soil.DRY) : 1).wave();
    }

    /**
     * Smoke of the fire zone: what keeps {@link SmokeParcels}' full-strength haze over it while its wind carries the haze off, the depth
     * times the zone's width times the wind, in the course of {@link FireStormLaw#smoke}. Ages are the strike clock's, amounts for each
     * second of it: the engine gives them at the fire's strength then for each second of real time ({@code Release.of}), as the parcels are. {@code scale}: blocks to a metre. The haze is the
     * smoke that stays low, so no heat goes with it (est.: the mass fire's own column is the fires').
     */
    public static MatterSource fires(SmokeParcels zone, double scale) {
        double r = zone.fireRadiusM() * scale;
        if (!(r > 0)) return MatterSource.NONE;
        double[] sum = new double[KEYS + 1];
        double end = FireStormLaw.OUT_S;
        for (int i = 1; i <= KEYS; i++) {
            sum[i] = sum[i - 1];
            for (int k = 0; k < 10; k++) {
                double from = at((i - 1 + k / 10.0) / KEYS), to = at((i - 1 + (k + 1) / 10.0) / KEYS);
                sum[i] += FireStormLaw.smoke(0.5 * (from + to) * end, FireStormLaw.PEAK_S) * (to - from);
            }
        }
        List<Emitter.Key> keys = new ArrayList<>();
        Shape shape = Shape.disc(0, 0, 0, r, zone.topM() * scale);
        for (int i = 0; i <= KEYS; i++) keys.add(new Emitter.Key(at((double) i / KEYS) * end, i == KEYS ? 1 : sum[i] / sum[KEYS], shape));
        double area = zone.depth() * 2 * r * zone.wind() * sum[KEYS] * end;
        return MatterSource.of(List.of(new Emitter(Amounts.matter(area, 0, 0, 0), keys, Ground.TOWN.dust, UNEVEN, Double.hashCode(r))));
    }

    /** Share of the day at share {@code f} of the keys: closer together at the start, where the fires grow. */
    private static double at(double f) {
        return f * f;
    }
}
