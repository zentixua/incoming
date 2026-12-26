package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.Front;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;
import ua.zentix.incoming.client.fx.smoke.FirePlume;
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

    /** Wave of {@code kt} kilotons {@code hob} m above the ground, air visibility {@code visibilityM}, from the crater's edge {@code inner} m out; {@code sea}: over water alone. */
    public static MatterSource wave(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner, boolean sea) {
        return new MatterSource(List.of(), GroundWave.nuclear(kt, Math.max(0, hob), surfaceBurst, visibilityM, inner, sea));
    }

    /** The same over land. */
    public static MatterSource wave(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner) {
        return wave(kt, hob, surfaceBurst, visibilityM, inner, false);
    }

    /** The wave of a detonation in the game: its front, its map scale, its ground; {@code sea}: the burst is over water. */
    public static MatterSource wave(Detonation d, boolean sea) {
        return new MatterSource(List.of(), metres(d, sea).scaled(d.scale(), r -> d.arrivalTicks(d.slantOf(r)) / 20));
    }

    /** Its dust still in the air at age {@code age}, s, for a viewer who comes then ({@link GroundWave#left}): lifted at once at that age. */
    public static Front left(Detonation d, boolean sea, double age) {
        return GroundWave.left(metres(d, sea), age / d.scale()).scaled(d.scale(), r -> age);
    }

    private static Front metres(Detonation d, boolean sea) {
        return wave(d.yieldKt(), d.hobMetres(), d.surface(), d.visibility(), d.surface() ? CraterModel.radius(d.yieldKt(), CraterModel.Soil.DRY) : 1, sea).wave();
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

    /** Places the fire zone's columns rise from, across it. */
    private static final int COLUMNS = 8;

    /** Burning cells side by side as one fire: its middle east and south of the zone's, radius, burning area and the smoke fed there, blocks. */
    public record Fire(double x, double z, double r, double burning, double feed) {}

    /**
     * The burning zone as at most {@code across} by {@code across} fires.
     *
     * @param map   per cell the burning share of its area, the smoke it feeds and one more ({@code FireStorm})
     * @param width channels a cell takes in it
     * @param cell  its cell, blocks
     * @param gate  share of the fires that burn at all
     */
    public static List<Fire> gather(float[] map, int width, int side, double cell, double gate, int across) {
        int n = Math.max(1, (side + across - 1) / across); double area = cell * cell * gate, half = .5 * side * cell; List<Fire> all = new ArrayList<>();
        for (int bz = 0; bz < side; bz += n) for (int bx = 0; bx < side; bx += n) {
            double fire = 0, feed = 0, x = 0, z = 0, xx = 0;
            for (int j = bz; j < Math.min(side, bz + n); j++) for (int i = bx; i < Math.min(side, bx + n); i++) {
                int c = (j * side + i) * width; double w = map[c]; if (w <= 0) continue;
                double px = (i + .5) * cell - half, pz = (j + .5) * cell - half; fire += w; feed += map[c + 1]; x += w * px; z += w * pz; xx += w * (px * px + pz * pz);
            }
            if (fire * area < 1) continue;
            x /= fire; z /= fire; all.add(new Fire(x, z, Math.max(cell / 2, Math.sqrt(Math.max(0, 2 * (xx / fire - x * x - z * z)))), fire * area, feed * area));
        }
        return all;
    }

    /**
     * Columns of the burning zone during {@code seconds} s: heat and smoke of its cells, gathered to at most {@link #COLUMNS} places across. How they lean, merge and
     * spread is the air's.
     *
     * @param smoke extinction area of one block of ground at full feed each second, m²
     */
    public static List<Emitter> columns(float[] map, int width, int side, double cell, double gate, double smoke, double seconds, long seed) {
        List<Emitter> all = new ArrayList<>();
        for (Fire f : gather(map, width, side, cell, gate, COLUMNS)) {
            double watts = f.burning * FirePlume.BLOCK_WATTS * FirePlume.CONVECTIVE;
            all.add(Emitter.steady(Amounts.heat(watts * seconds).plus(Amounts.matter(f.feed * smoke * seconds, 0, 0, 0)), 0, seconds, Shape.disc(f.x, 0, f.z, f.r, FLAMES), Ground.TOWN.dust, UNEVEN, seed + all.size()));
        }
        return all;
    }

    /** Heat of a fire whirl over that of the same ground burning without one (est.: whirls burn their fuel three to seven times as fast). */
    private static final double WHIRL = 5;
    /** Optical depth across a whirl: one does not see through it (est.). */
    private static final double DENSE = 3;

    /** A fire whirl during {@code seconds} s: a pillar of hot smoke over its height, which its heat keeps rising at {@code speed} m/s. {@code strength}: 0..1. */
    public static Emitter whirl(double x, double z, double radius, double height, double strength, double speed, double seconds, long seed) {
        double watts = Math.PI * radius * radius * strength * WHIRL * FirePlume.BLOCK_WATTS * FirePlume.CONVECTIVE, smoke = .5 * DENSE * Math.PI * radius * speed * strength;
        return Emitter.steady(Amounts.heat(watts * seconds).plus(Amounts.matter(smoke * seconds, 0, 0, 0)), 0, seconds, Shape.column(x, 0, z, 0, height * strength, 0, radius), Ground.TOWN.dust, UNEVEN, seed);
    }

    /** Height of a burning town's flames, m (est.). */
    public static final double FLAMES = 15;

    /** Share of the day at share {@code f} of the keys: closer together at the start, where the fires grow. */
    private static double at(double f) {
        return f * f;
    }
}
