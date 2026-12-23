package ua.zentix.incoming.client.matter.source;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Front;
import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.nuclear.model.BlastLitter;
import ua.zentix.incoming.nuclear.model.BlastModel;
import ua.zentix.incoming.nuclear.model.ChemicalFront;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.HobBlast;
import ua.zentix.incoming.nuclear.model.WaterModel;
import ua.zentix.base.api.StandardAtmosphere;

import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.DoublePredicate;
import java.util.function.Function;

/**
 * Dust the blast wave's wind lifts from the ground, by distance and by kind of ground: straight between nodes of distance, so its total
 * over uniform ground is exact ({@link Front#total}). The mass is {@link DustModel}'s (Gaj and Small's entrainment, Kuhl's layer).
 * <p>
 * The wind lifts dust only where the wave passes over open ground. The engine gives a column of ground its dust on the first surface
 * under open sky and nowhere else, so nothing rises inside a closed house; smoke and dust still blow in through an opening with the air.
 * No push goes with it: behind a conventional front the air moves by about a decimetre and returns, below any grid cell.
 */
public final class GroundWave {
    private GroundWave() {}

    static final int NODES = 48;
    /** No wave weaker than this lifts seen dust, psi: the search for its reach starts here. */
    private static final double WEAKEST_PSI = 0.1;
    /**
     * Share of the entrainment law's dust a conventional wave leaves in the air (est.). The law is held to winds of a second and more; behind a
     * conventional front they last hundredths of one, and most of what they stir falls back. Whole, it gave ten times the dust of the burst
     * itself, a bright floor that footage of strikes on sand does not show: there the main mass is the burst's.
     */
    private static final double SHORT = 0.2;
    /** Inner edge of the wave's dust, m, and the surface overpressure below which the wind behind the front no longer entrains soil, psi (est.). */
    private static final double INNER = 0.1, OUTER_PSI = 0.3;

    /** Spray of a nuclear wave's wind over water, 1/m where it stands as a wall: one sees 60 m in it (est.). */
    private static final double SPRAY = 3.912 / 60;
    /** Buoyancy of heated ground over the square of the layer height it gives, 1/s³. */
    private static final double KINEMATIC = Grains.G / StandardAtmosphere.T0 * DustModel.LAPSE / (2 * (1 + 2 * DustModel.ENTRAIN));
    private static final DustModel.Column NO_SOIL = new DustModel.Column(1, 0, 0, 1, 0, 0, 0, 0, 0, 1);

    private record Key(double tnt, double hob, double inner) {}

    /** The last waves of conventional charges: a salvo's hits on the ground are the same wave, and nothing writes into a wave once it is made. */
    private static final int KEPT = 32;
    private static final Map<Key, Front> WAVES = new LinkedHashMap<>(KEPT, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Front> eldest) {
            return size() > KEPT;
        }
    };

    /** Wave of {@code tnt} kg TNT at {@code hob} m above the ground, from {@code inner} m (the crater's edge) out. */
    static Front chemical(double tnt, double hob, double inner) {
        Key key = new Key(tnt, hob, inner);
        synchronized (WAVES) {
            Front w = WAVES.get(key);
            if (w != null) return w;
        }
        Front made = make(tnt, hob, inner);
        synchronized (WAVES) {
            WAVES.put(key, made);
        }
        return made;
    }

    private static Front make(double tnt, double hob, double inner) {
        double kt = CloudModel.equivalentKt(tnt), outer = HobBlast.rangeFor(OUTER_PSI, hob, kt);
        double ball = Burst.BALL_R * Math.cbrt(tnt);
        ChemicalFront front = ChemicalFront.cached(tnt, hob <= ball);
        // grounds share few surfaces, and most are held to loose soil: a column is found once for each at a node
        Map<DustModel.Surface, DustModel.Column> node = new IdentityHashMap<>();
        double[] at = {Double.NaN};
        return build(hob, kt, Math.max(inner, INNER), outer, (g, r, top) -> {
            if (at[0] != r) node.clear();
            at[0] = r;
            Function<DustModel.Surface, DustModel.Column> column =
                    s -> node.computeIfAbsent(s, one -> DustModel.chemical(r, hob, kt, ball, one, top));
            if (g.hard()) {
                // the wind that lifts loose soil takes what lies there, and no more
                DustModel.Column c = column.apply(DustModel.Surface.FIELD);
                return new Node(Math.min(SHORT * c.mass(), Ground.SETTLED), c);
            }
            if (g.surface == null) return null;
            DustModel.Column c = column.apply(g.surface);
            if (g != Ground.TURF) return new Node(SHORT * c.mass(), c);
            // grass gives a little of the soil it held, by how hard the front tears it
            double tears = BlastLitter.tearing(front, r, hob);
            double torn = tears > 0 ? tears * Math.min(Ground.TORN, column.apply(DustModel.Surface.FIELD).mass()) : 0;
            return new Node(torn, c);
        });
    }

    /** Wave of a nuclear burst of {@code kt} kilotons in air of visibility {@code visibilityM}, out to where its dust is seen. */
    static Front nuclear(double kt, double hob, boolean surfaceBurst, double visibilityM, double inner) {
        return build(hob, kt, Math.max(inner, 1), reach(kt, hob, surfaceBurst, visibilityM), (g, r, top) -> {
            if (g == Ground.WATER) {
                double wind = BlastModel.windSpeed(HobBlast.psi(r, hob, kt) * BlastModel.KPA_PER_PSI) * Math.sqrt(HobBlast.alongGround(r, hob, kt));
                return new Node(SPRAY * WaterModel.spray(wind) * WaterModel.sprayHeight(wind), NO_SOIL);
            }
            DustModel.Surface s = g.nuclear();
            if (s == null) return null;
            DustModel.Column c = DustModel.column(r, hob, kt, surfaceBurst, visibilityM, s);
            return new Node(c.mass(), c);
        });
    }

    /**
     * Farthest distance at which the dust over sand or a town is seen, m. Searched from outside in: under an air burst the wind blows down,
     * not along the ground, so the middle may give no dust while the ring round it does.
     */
    private static double reach(double kt, double hob, boolean surfaceBurst, double visibilityM) {
        DoublePredicate seen = r -> DustModel.column(r, hob, kt, surfaceBurst, visibilityM, Ground.SAND.nuclear()).lifted() >= CloudModel.SEEN
                || DustModel.column(r, hob, kt, surfaceBurst, visibilityM, Ground.TOWN.nuclear()).lifted() >= CloudModel.SEEN;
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

    private record Node(double kg, DustModel.Column column) {}

    private interface Law {
        /** Dust of ground {@code g} at {@code r}, where the wave's layer reaches {@code top} m; null: it gives none. */
        Node at(Ground g, double r, double top);
    }

    private static Front build(double hob, double kt, double inner, double outer, Law law) {
        if (!(outer > inner)) outer = inner * 2;
        int kinds = Ground.values().length;
        double[] r = new double[NODES], arrival = new double[NODES], duration = new double[NODES], top = new double[NODES], heat = new double[NODES];
        double[][] fine = new double[kinds][NODES], coarse = new double[kinds][NODES], mist = new double[kinds][NODES];
        for (int i = 0; i < NODES; i++) {
            r[i] = inner * Math.pow(outer / inner, i / (NODES - 1.0));
            arrival[i] = HobBlast.arrivalSeconds(r[i], hob, kt);
            duration[i] = HobBlast.positivePhaseSeconds(r[i], hob, kt);
            top[i] = DustModel.waveTop(r[i], hob, kt, duration[i]);
            // the last node ends the table: nothing beyond it, and no step there
            boolean last = i == NODES - 1;
            for (Ground g : Ground.values()) {
                Node n = last ? null : law.at(g, r[i], top[i]);
                if (n == null) continue;
                // spray comes as optical depth already
                Amounts a = g == Ground.WATER ? Amounts.matter(0, 0, 0, n.kg) : g.dust(n.kg * Grains.MIX_FINE, n.kg * Grains.MIX_COARSE);
                int k = g.ordinal();
                fine[k][i] = a.fine();
                coarse[k][i] = a.coarse();
                mist[k][i] = a.mist();
                // the layer over heated ground grows to b² = 2(1 + 2A)·H/(ρ·c_p·Γ): the heat H back from its top b
                if (g == Ground.SOIL) heat[i] = KINEMATIC * n.column.buoyant() * n.column.buoyant();
            }
        }
        return new Front(r, arrival, duration, top, Ground.DUSTS, fine, coarse, mist, heat, DustModel.RISE_S);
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
        return new Front(w.r(), when, lasts, high, w.kinds(), f, c, m, new double[n], w.warm());
    }
}
