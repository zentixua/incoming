package ua.zentix.incoming.client.fx.grid;

import ua.zentix.incoming.client.fx.smoke.CloudModel;
import ua.zentix.incoming.client.fx.smoke.ProbeSeeds;

/**
 * One strike in the matter grid on the motion clock: its flow, its sources and its level. The level follows the matter's
 * own scale (section 2: a deviation of about {@link StrikeFlow#SCALE_CELLS} cells per cell, never finer than
 * {@link #FINEST}), and only coarsens, conservatively ({@link MatterGrid#coarser}). Live play steps at the fixed
 * {@link #STEP}; a late join or seek fast-forwards with the same law ({@link #fastForward}): one level coarser while the
 * cloud is young, then {@link #OLD_STEP} steps. Both are functions of the strike's shared inputs only.
 */
public final class GridStrike {
    /** Fixed step of live play, s (20 Hz on motion age). */
    public static final double STEP = 0.05;
    /** Step of the fast-forward after the young minute, s. */
    public static final double OLD_STEP = 1;
    /** Finest cell, m. */
    public static final double FINEST = 0.5;

    public final StrikeFlow flow;
    public final StrikeSource source;
    public MatterGrid grid;
    public double age;
    /** Levels added to the matter's rule (fast-forward's young minute: 1; the young-load rule: its own). */
    final int young;
    final double minCell;
    /** Coarsest cell, m: enclosed air and its surroundings stay at block resolution (section 3, "Walls, rooms, pits"). */
    double maxCell = Double.POSITIVE_INFINITY;

    public GridStrike(CloudModel m, ProbeSeeds.Look look, double x0, double y0, double z0, double floorRel, StrikeFlow.Wind wind,
                      MatterGrid.Blocks blocks, int youngLevels, double minCell) {
        this.flow = new StrikeFlow(m, look, x0, y0, z0, floorRel, wind);
        this.source = new StrikeSource(m, look, x0, y0, z0, floorRel);
        this.young = youngLevels;
        this.minCell = Math.max(FINEST, minCell);
        this.grid = new MatterGrid(cellAt(0), blocks, flow);
        source.emit(grid, 0);
    }

    /** Caps the cell size at {@code cell} m (a strike among blocks). */
    public GridStrike atMost(double cell) {
        maxCell = cell;
        return this;
    }

    /** Cell size the level rule gives at age t, m. */
    public double cellAt(double t) {
        return cellAt(flow, t, young, minCell, maxCell);
    }

    /** The level rule for a strike's flow at age t (the game's grids use it too: {@link GridProbe}). */
    public static double cellAt(StrikeFlow flow, double t, int young, double minCell, double maxCell) {
        double c = Math.max(minCell, FINEST);
        while (c * 2 * StrikeFlow.SCALE_CELLS <= flow.scale(t)) c *= 2;
        if (t < ProbeSeeds.end(flow.m)) for (int i = 0; i < young; i++) c *= 2;
        return Math.min(c, Math.max(maxCell, minCell));
    }

    /** One step of {@code dt} s: transport, then what the model created, then the level. */
    public void step(double dt) {
        flow.prepare(age + dt);
        grid.step(age, dt);
        age += dt;
        source.emit(grid, age);
        double want = Math.max(cellAt(age), grid.cell);
        while (grid.cell < want) grid = grid.coarser(flow);
    }

    /** Live play to age {@code t}. */
    public void live(double t) {
        while (age < t - 1e-9) step(Math.min(STEP, t - age));
    }

    /**
     * Fast-forward to age {@code t}: while young, steps as long as one sub-step allows at this (coarser) level, at most
     * {@link #OLD_STEP}; then {@link #OLD_STEP} steps (the grid sub-steps them as its CFL needs).
     */
    public void fastForward(double t) {
        double youngEnd = ProbeSeeds.end(flow.m);
        while (age < t - 1e-9) {
            double dt;
            if (age < youngEnd) {
                double u = flow.maxSpeed(age) + MatterGrid.SETTLE[MatterGrid.COARSE], k = flow.maxDiffusivity(age, grid.cell);
                double c = grid.cell;
                dt = Math.min(MatterGrid.COURANT * c / Math.max(u, 1e-9), MatterGrid.CFL * c * c / Math.max(2 * k, 1e-9));
                while (dt > STEP && MatterGrid.subSteps(u, k, dt, c) > 1) dt -= STEP;
                dt = Math.min(dt, MatterGrid.STRAIN / Math.max(flow.maxStrain(age), 1e-9));
                dt = Math.max(STEP, Math.floor(dt / STEP) * STEP);
                dt = Math.min(dt, youngEnd - age);
            } else dt = OLD_STEP;
            step(Math.min(dt, t - age));
        }
    }
}
