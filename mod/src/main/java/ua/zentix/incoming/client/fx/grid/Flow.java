package ua.zentix.incoming.client.fx.grid;

/**
 * The prescribed flow that moves the matter grid's cells ({@code docs/design/smoke-options.md} section 3, "Flow"): air
 * velocity, m/s, and eddy diffusivity, m^2/s, at a world point and motion age. A pure function of shared inputs (the
 * world wind law, the strikes' cloud models), never of the observer. Minecraft-free.
 */
public interface Flow {
    /** Air velocity at (x, y, z) at time t, s: {@code out[0..2]}. */
    void velocity(double x, double y, double z, double t, double[] out);

    /** Horizontal and vertical eddy diffusivity at (x, y, z) at time t for cells of size {@code cell}: {@code out[0..1]}. */
    void diffusivity(double x, double y, double z, double t, double cell, double[] out);

    /** Upper bound of |velocity| per axis anywhere at time t (sets the CFL sub-steps from shared inputs only). */
    double maxSpeed(double t);

    /** Upper bound of the diffusivity anywhere at time t for cells of size {@code cell}. */
    double maxDiffusivity(double t, double cell);

    /**
     * Upper bound of a velocity gradient along its own axis (|du/dx|, 1/s) anywhere at time t: a split pass compresses or
     * stretches a line by it, so the large-Courant scheme keeps it times the sub-step within {@link MatterGrid#STRAIN}.
     */
    default double maxStrain(double t) {
        return 0;
    }

    /**
     * This flow restricted to the box [x0, x1] x [y0, y1] x [z0, z1] at time t: the same values inside it, possibly
     * cheaper (a raid's flow keeps only the strikes that reach the box). The grid asks once per brick and pass.
     */
    default Flow near(double x0, double y0, double z0, double x1, double y1, double z1, double t) {
        return this;
    }

    /** No air motion, no mixing. */
    Flow STILL = new Flow() {
        @Override
        public void velocity(double x, double y, double z, double t, double[] out) {
            out[0] = out[1] = out[2] = 0;
        }

        @Override
        public void diffusivity(double x, double y, double z, double t, double cell, double[] out) {
            out[0] = out[1] = 0;
        }

        @Override
        public double maxSpeed(double t) {
            return 0;
        }

        @Override
        public double maxDiffusivity(double t, double cell) {
            return 0;
        }
    };
}
