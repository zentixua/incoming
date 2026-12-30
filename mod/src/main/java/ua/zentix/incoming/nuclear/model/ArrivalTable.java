package ua.zentix.incoming.nuclear.model;

/**
 * Shock front arrival time by slant range from detonation: at the ground — Brode ({@link HobBlast#arrivalSeconds}, ground
 * range at the same slant range); closer than burst height (in air beneath it) — free air
 * ({@link HobBlast#freeAirArrivalSeconds}, joined to Brode beneath the burst). Nodes use a logarithmic grid (1000 from
 * 1 m), linear interpolation between them; beyond the table — sound speed.
 */
public final class ArrivalTable extends FrontTable {
    private static final int NODES = 1000;
    private static final double FIRST_NODE_M = 1.0;

    private ArrivalTable(double[] range, double[] time) {
        super(range, time, BlastModel.SOUND_SPEED);
    }

    /**
     * @param hobM height of burst above ground, m (0 — surface burst)
     */
    public static ArrivalTable of(double yieldKt, double hobM, double maxRangeM) {
        double hob = Math.max(0, hobM), max = Math.max(maxRangeM, FIRST_NODE_M * 2);
        double[] r = new double[NODES + 1];
        double[] t = new double[NODES + 1];
        double step = Math.log(max / FIRST_NODE_M) / (NODES - 1);
        // free air beneath the burst joins ground arrival beneath it (difference of fractions of a percent)
        double stitch = hob <= 0 ? 1 : HobBlast.arrivalSeconds(0, hob, yieldKt) / HobBlast.freeAirArrivalSeconds(hob, yieldKt);
        for (int i = 1; i <= NODES; i++) {
            r[i] = FIRST_NODE_M * Math.exp(step * (i - 1));
            t[i] = r[i] < hob ? HobBlast.freeAirArrivalSeconds(r[i], yieldKt) * stitch
                    : HobBlast.arrivalSeconds(Math.sqrt(r[i] * r[i] - hob * hob), hob, yieldKt);
            t[i] = Math.max(t[i], t[i - 1] + 1e-12);
        }
        return new ArrivalTable(r, t);
    }

    /** Front arrival time at range R, s. */
    public double arrivalSeconds(double rangeM) {
        return arrival(rangeM);
    }
}
