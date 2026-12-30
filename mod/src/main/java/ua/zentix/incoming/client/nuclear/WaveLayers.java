package ua.zentix.incoming.client.nuclear;

import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.DustModel;
import ua.zentix.incoming.nuclear.model.HobBlast;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executor;
import java.util.concurrent.FutureTask;

/**
 * Dust a wave lofts, by distance from ground zero: the tables of its head ({@link BlastWall}) and of the pall behind it ({@link PallField}). They hang on the burst's height,
 * yield and air alone, which every client is told while the missile falls ({@code S2C.NukeApproach}), and took several ms of the frame of the flash: so a worker
 * makes them in flight ({@link #foretell}). A burst nobody saw coming makes them at once, the same.
 */
final class WaveLayers {
    /** Nodes of the head's table. */
    static final int NODES = 256;

    /** All that the tables hang on. */
    private record Law(double hobM, double yieldKt, boolean surface, double visibilityM, double scale, boolean fires) {
        static Law of(Detonation d) {
            return new Law(Math.max(0, d.hobMetres()), d.yieldKt(), d.surface(), d.visibility(), d.scale(), d.fires());
        }
    }

    /** Reach of the head's table, m; the rest per node from 0 to it: {@link BlastWall}. */
    final double wallM;
    final double[] lifted = new double[NODES], paved = new double[NODES], prompt = new double[NODES], positive = new double[NODES];
    /** The highest top of the layer at its phase end, m. */
    final double first;
    /** Reach of the pall, blocks; the rest per node of it: {@link PallField}. */
    final double pallReach;
    final DustModel.Column[] columns = new DustModel.Column[PallField.BINS];
    /** Dust over hard ground relative to soil, and seconds until the layer has settled. */
    final double[] hard = new double[PallField.BINS], settled = new double[PallField.BINS];

    private WaveLayers(Detonation d) {
        double hob = Math.max(0, d.hobMetres()), y = d.yieldKt();
        wallM = Math.max(1, HobBlast.rangeFor(0.2, hob, y));
        double highest = 0;
        for (int i = 0; i < NODES; i++) {
            DustModel.Place at = new DustModel.Place(wallM * i / (NODES - 1), hob, y, d.surface(), d.visibility());
            lifted[i] = at.lifted(DustModel.Surface.REFERENCE);
            paved[i] = at.lifted(DustModel.Surface.PAVED);
            prompt[i] = at.prompt(DustModel.Surface.REFERENCE);
            positive[i] = at.positive();
            highest = Math.max(highest, at.first());
        }
        first = highest;
        DustModel.Surface surface = DustModel.Surface.REFERENCE;
        double dustM = DustModel.reach(hob, y, d.surface(), d.visibility(), surface, PallField.GONE_DEPTH);
        pallReach = Math.max(1, d.blocks(Math.max(dustM, PallField.parcels(d).fireRadiusM())) * 1.02);
        for (int i = 0; i < columns.length; i++) {
            DustModel.Place at = new DustModel.Place(d.metres(PallField.radius(i, pallReach)), hob, y, d.surface(), d.visibility());
            columns[i] = at.column(surface);
            double soil = columns[i].mass();
            hard[i] = soil > 0 ? Math.min(1, at.mass(DustModel.Surface.PAVED) / soil) : 1;
            settled[i] = PallField.settledBy(columns[i]);
        }
    }

    /** The last few bursts' tables. */
    private static final int KEPT = 4;
    private static final Map<Law, FutureTask<WaveLayers>> MADE = new LinkedHashMap<>(8, .75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Law, FutureTask<WaveLayers>> e) {
            return size() > KEPT;
        }
    };

    private static FutureTask<WaveLayers> task(Detonation d) {
        synchronized (MADE) {
            return MADE.computeIfAbsent(Law.of(d), k -> new FutureTask<>(() -> new WaveLayers(d)));
        }
    }

    /** Tables of {@code d}: those made in flight, waited for if a worker is at them, else made here. */
    static WaveLayers of(Detonation d) {
        FutureTask<WaveLayers> t = task(d);
        t.run();
        try {
            return t.get();
        } catch (InterruptedException | ExecutionException e) {
            throw new IllegalStateException("tables of a wave's dust", e);
        }
    }

    /** A burst of this kind is on its way. */
    static void foretell(Detonation d, Executor workers) {
        FutureTask<WaveLayers> t = task(d);
        if (!t.isDone()) workers.execute(t);
    }

    /** Makes the tables anew, whether or not they are kept ({@link ClientNuclear#warm}). */
    static WaveLayers fresh(Detonation d) {
        return new WaveLayers(d);
    }
}
