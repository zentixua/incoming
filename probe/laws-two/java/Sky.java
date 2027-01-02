package ua.zentix.destruction.law;

/** The air of a box of blocks, whoever works it: {@link SlowAir} is the frozen law's, {@link QuickAir} that of #1701. Places outside the box, and -1, are the open air. */
interface Sky {
    int at(int x, int y, int z);
    /** Pa over the open air's. */
    double over(int i);
    double can(int i);
    void pays(int i, double joules);
    /** The gas of the charges of one moment, that burns on together. */
    Object fuel();
    void burnt(Object fuel);
    void give(int i, double joules, double kg, Object fuel);
    double burn(Object fuel, double joules);
    /** Goes on by so long, s. */
    void on(double dt);
    /** Blocks have gone. */
    void opens(Stand s, int[] went, int many, Gas.Land l);
    /** Where what comes to the rim comes from: x, y, z, kg of each charge that has gone off. */
    void from(double[][] of);
    double energy();
    /** As cold as the open air at the pressure it has, its motion's energy as it was: what is hot gives its warmth to walls and to air drawn in. */
    void cools();
    void fine(double f);
    default void swing(double tau) {}
    long steps();

    /**
     * How far off and how aslant at a place of the rim the open air outside is moved. One charge: its distance and the cosine of its way to the face. Several: what each moves there adds up, a ball's pressure falling as kg / r and
     * its flow as kg / r², so the rim of a box with two houses in it is right beside either.
     */
    static double[] rim(double[][] of, double x, double y, double z, int k) {
        double w = 0, c = 0, a = 0;
        for (double[] q : of) {
            double[] d = {x - q[0], y - q[1], z - q[2]};
            double l = Math.max(1, Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2])), s = Math.max(.2, Math.abs(d[k]) / l);
            if (of.length == 1) return new double[]{l, s};
            double v = q[3] / l;
            w += v; c += v * s; a += v * s / l;
        }
        return new double[]{c / a, c / w};
    }
}
