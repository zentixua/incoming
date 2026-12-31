package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.Fragility;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.incoming.nuclear.model.WaterModel;
import ua.zentix.incoming.nuclear.world.RuinPlanner;
import ua.zentix.base.api.StandardAtmosphere;

import java.util.Arrays;
import java.util.List;
import java.util.function.DoublePredicate;

/**
 * Dust a detonation's wind lifts from the ground, by distance and by kind of ground (a charge's: {@code LandBlast.wave}): straight between nodes of distance, so its total
 * over uniform ground is exact ({@link Front#total}). The mass is {@link DustModel}'s (Gaj and Small's entrainment, Kuhl's layer).
 * <p>
 * The wind lifts dust only where the wave passes over open ground. The engine gives a column of ground its dust on the first surface
 * under open sky and nowhere else, so nothing rises inside a closed house; smoke and dust still blow in through an opening with the air.
 */
public final class GroundWave {
    private GroundWave() {}

    static final int NODES = 48;
    /** No wave weaker than this lifts seen dust, psi: the search for its reach starts here. */
    private static final double WEAKEST_PSI = 0.1;
    /** Spray of a nuclear wave's wind over water, 1/m where it stands as a wall: one sees 60 m in it (est.). */
    private static final double SPRAY = 3.912 / 60;
    /** Buoyancy of heated ground over the square of the layer height it gives, 1/s³. */
    private static final double KINEMATIC = Grains.G / StandardAtmosphere.T0 * DustModel.LAPSE / (2 * (1 + 2 * DustModel.ENTRAIN));

    /** Wave of a nuclear burst of {@code kt} kilotons in air of visibility {@code visibilityM}, out to where its dust is seen; {@code sea}: it comes over water alone. */
    static Front nuclear(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner, boolean sea) {
        double inside = Math.max(inner, 1), outer = reach(kt, hob, surfaceBurst, visibilityM);
        if (!(outer > inside)) outer = inside * 2;
        int kinds = Ground.values().length;
        double[] sprays = new double[NODES], r = new double[NODES], arrival = new double[NODES], duration = new double[NODES], top = new double[NODES], heat = new double[NODES], up = new double[NODES];
        double[][] fine = new double[kinds][NODES], coarse = new double[kinds][NODES], mist = new double[kinds][NODES];
        for (int i = 0; i < NODES; i++) {
            r[i] = inside * Math.pow(outer / inside, i / (NODES - 1.0));
            arrival[i] = HobBlast.arrivalSeconds(r[i], hob, kt);
            DustModel.Place at = new DustModel.Place(r[i], hob, kt, surfaceBurst, visibilityM);
            duration[i] = at.positive();
            // the last node ends the table: nothing beyond it, and no step there
            if (i == NODES - 1) continue;
            // the layer over heated ground grows to b² = 2(1 + 2A)·H/(ρ·c_p·Γ): the heat H back from its top b
            heat[i] = KINEMATIC * at.buoyant() * at.buoyant();
            double wind = BlastModel.windSpeed(HobBlast.psi(r[i], hob, kt) * BlastModel.KPA_PER_PSI) * Math.sqrt(HobBlast.alongGround(r[i], hob, kt));
            top[i] = crest(wind, duration[i]);
            up[i] = thrown(wind);
            double litter = LITTER * DustModel.destroyed(HobBlast.psi(r[i], hob, kt)), bared = bared(r[i], hob, kt, surfaceBurst, visibilityM);
            for (Ground g : Ground.values()) {
                DustModel.Surface s = g.nuclear();
                if (g != Ground.WATER && s == null) continue;
                double kg = g == Ground.WATER ? 0 : g == Ground.SOIL ? at.mass(s) + (at.mass(DustModel.Surface.COVERED) - at.mass(s)) * bared : at.mass(s);
                // spray comes as optical depth already
                double spray = sprays[i] = SPRAY * WaterModel.spray(wind) * WaterModel.sprayHeight(wind);
                Amounts a = g == Ground.WATER ? Amounts.matter(0, spray, 0, 0) : g.dust(kg * Grains.MIX_FINE, kg * Grains.MIX_COARSE);
                double loose = g == Ground.TURF ? litter : g == Ground.SOIL ? litter * bared : g == Ground.WATER ? litter * SHORE : 0;
                loose = Math.max(loose, left(top[i]) * (g == Ground.WATER ? SHORE : 1) - a.fine() - a.coarse());
                int k = g.ordinal();
                fine[k][i] = a.fine() + loose * HANGS;
                coarse[k][i] = a.coarse() + loose * (1 - HANGS);
                mist[k][i] = a.mist();
            }
        }
        return new Front(r, arrival, duration, top, Ground.DUSTS, fine, coarse, mist, heat, DustModel.RISE_S).thrown(up, up).of(DUSTS).over(new Front.Water(Ground.WATER.dust, Ground.WATER.dust, sprays, KEEPS, sea));
    }

    /**
     * Dust of each kind of ground in a wave: dark damp earth with its litter, a town's crumbs with soot and earth in them, not the pale fines a crater throws. presentation: the
     * wall of the reference is of one dark colour over fields and houses: a grey town beside a brown field was a patchwork. Its orange is that evening's light, not the dust: on film by day dust at a foot
     * is grey brown, so no more hue than here. The sun's light and the haze double what hue it has. Dark, and its blue under .68 of its red: by that the engine knows it (`brown`, march.csh). Over water
     * it is dust of the shore the wave has come over, for clean spray stood as a white cloud beside the dark wall over the land. Snow is as it is.
     */
    private static final List<Dust> DUSTS = Arrays.stream(Ground.values()).map(g -> switch (g) {
        case TURF, SOIL -> Dust.of("wave", .27, .235, .2);
        case TOWN, STONE -> Dust.of("wave town", .28, .245, .208);
        case BRICK -> Dust.of("wave brick", .28, .242, .205);
        case WOOD -> Dust.of("wave wood", .27, .235, .2);
        case SAND -> Dust.of("wave sand", .42, .35, .265);
        case WATER -> Dust.of("wave silt", .27, .235, .205, false, false, Dust.DAMP);
        case SNOW -> g.dust;
    }).toList();

    /** The dust of ground {@code g} in the wave, of the walls it breaks, and in all that stands up behind it. */
    static Dust dust(Ground g) { return DUSTS.get(g.ordinal()); }

    /**
     * Depth from above of what the wave takes from a meadow or a wood besides the soil its roots hold: dead grass, leaf mould, ash of the flash, crumbs of torn turf, where all
     * that stands breaks ({@link DustModel#destroyed}, the law of a town's debris). presentation: the wall of the reference is opaque over grass and trees alike. Some three quarters of a
     * millimetre of ground. Most of it is coarse and falls within a minute; share {@code HANGS} is the haze that stays: an eye in it sees 10 to 30 m for the first half minute, as there.
     */
    static final double LITTER = 15, HANGS = .3;
    /**
     * Depth from above of the dust a wall {@code crest} m high leaves on any ground at least. presentation: what is drawn as a wall is there when it has passed. By the law of what breaks the dust ends far sooner than the wall: 4 km from 20 kt one of ten metres went by
     * and left grass. No more than {@link #MOST_LEFT}: near a burst and by a great one the law gives more; a wall as low as grass leaves none.
     */
    static double left(double crest) { double x = Math.clamp((crest - 2) / 6, 0, 1); return Math.min(LEAVES * crest, MOST_LEFT) * x * x * (3 - 2 * x); }
    private static final double LEAVES = .25, MOST_LEFT = 5;
    /** presentation: so much of that the wave still carries where it has come from land over a lake or a river. With the spray alone, a fifth of a meadow's dust, the wall over water had holes and blue water shone through it. */
    static final double SHORE = .8;
    /** presentation: so many metres out over water the wall still has the dust of the shore, and after as many more it is all spray. So a lake is crossed as earth: a white cloud stood beside the dark wall over its shores. */
    static final double KEEPS = 600;
    /**
     * Fastest throw of the dust behind the front, m/s (est.: nearer to the burst the wind outruns what grains can follow in the tenths of a second it takes), and for what share of
     * the positive phase it flies up. presentation: the reference has 50 m/s and .5 s where the law gives 50 m/s and .86 s.
     */
    private static final double FASTEST = 90, FLIES = .58;

    /** Speed the dust is thrown with, along the wave and then up, by the wind at the ground behind the front, m/s. */
    static double thrown(double wind) {
        return wind / Math.pow(1 + Math.pow(wind / FASTEST, 4), .25);
    }

    /** Crest of the wall the throw leaves, m. */
    static double crest(double wind, double positive) {
        return Math.max(1, FLIES * positive * thrown(wind));
    }

    /** Share of a meadow that is bare earth without any burst (est.). */
    private static final double BARE = .01;

    /**
     * Share of the bare earth met at {@code r} m that was turf until this same burst's light or wave bared it ({@link RuinPlanner#BURN_Q}, {@link RuinPlanner#STRIP_PSI}): the
     * client learns of it before the wave is there. Its roots still hold it, so it gives turf's dust: as a dry field it hid a meadow a kilometre from 15 kt for minutes in
     * dust fifty times as thick. (est.: a ploughed field that near is taken for turf too.)
     */
    static double bared(double r, double hob, double kt, boolean surfaceBurst, double visibilityM) {
        double q = ThermalModel.fluenceCalPerCm2(Math.max(1, Math.hypot(r, hob)), kt, surfaceBurst, visibilityM);
        double of = Math.max(Fragility.probability(q, RuinPlanner.BURN_Q, RuinPlanner.BURN_BETA), Fragility.probability(HobBlast.psi(r, hob, kt), RuinPlanner.STRIP_PSI, RuinPlanner.STRIP_BETA));
        return of / (of + BARE);
    }

    /**
     * Farthest distance at which the dust over sand or a town is seen, m. Searched from outside in: under an air burst the wind blows down,
     * not along the ground, so the middle may give no dust while the ring round it does.
     */
    private static double reach(double kt, double hob, boolean surfaceBurst, double visibilityM) {
        DoublePredicate seen = r -> {
            DustModel.Place at = new DustModel.Place(r, hob, kt, surfaceBurst, visibilityM);
            return at.lifted(Ground.SAND.nuclear()) >= CloudModel.SEEN || at.lifted(Ground.TOWN.nuclear()) >= CloudModel.SEEN;
        };
        double far = HobBlast.rangeFor(WEAKEST_PSI, hob, kt), near = far;
        while (near > 1 && !seen.test(near)) {
            far = near;
            near *= 0.95;
        }
        for (int i = 0; i < 20 && near > 1; i++) {
            double mid = 0.5 * (near + far);
            if (seen.test(mid)) near = mid;
            else far = mid;
        }
        return far;
    }

    /**
     * What is left of it in the air at age {@code age}, s, as a wave that lifts this at once: for a viewer who did not see it lifted. The
     * layers have grown to their tops, the grains settle and the fines thin by {@link DustModel.Column}'s law; spray is gone.
     */
    public static Front left(Front w, double age) {
        double[] arrival = w.arrival(), duration = w.duration(), top = w.top(), heat = w.heat();
        double[][] fine = w.fine(), coarse = w.coarse(), mist = w.mist();
        int n = arrival.length, water = Ground.WATER.ordinal();
        double[] when = new double[n], lasts = new double[n], high = new double[n];
        double[][] f = new double[fine.length][n], c = new double[fine.length][n], m = new double[fine.length][n];
        for (int i = 0; i < n; i++) {
            lasts[i] = 1;
            double since = age - arrival[i];
            DustModel.Column layer = new DustModel.Column(Math.max(duration[i], 1e-3), 1, 0, Math.max(top[i], 1), Math.sqrt(heat[i] / KINEMATIC), 0, 0, 0, 0, 1);
            high[i] = layer.height(Math.max(since, duration[i] + 1e-3));
            double fines = layer.remains(0, Grains.FINE_BINS, since), coarser = layer.remains(Grains.FINE_BINS, DustModel.bins(), since);
            for (int k = 0; k < fine.length; k++) {
                f[k][i] = fine[k][i] * fines;
                c[k][i] = coarse[k][i] * coarser;
                m[k][i] = k == water ? 0 : mist[k][i] * fines;
            }
        }
        return new Front(w.r(), when, lasts, high, w.kinds(), f, c, m, new double[n], w.warm()).of(w.dusts()).over(w.water() == null ? null : new Front.Water(w.water().kind(), w.water().spray(), new double[n], w.water().keeps(), w.water().begins()));
    }
}
