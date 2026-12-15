package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class FlowFieldTest {
    /** A missile's thermal at 15 s: centre 117 m over the floor, radius 48 m, rising 5.5 m/s, growing 1.4 m/s. */
    static double[] thermal() {
        double[] th = new double[FlowField.FIELDS];
        th[FlowField.CY] = 117;
        th[FlowField.A] = 48;
        th[FlowField.U] = 5.5;
        th[FlowField.ADOT] = 1.4;
        return th;
    }

    static double vy(double y, double[] th) {
        double[] v = new double[3];
        FlowField.velocity(0, y, 0, th, 0, v);
        return v[1];
    }

    /**
     * Along the axis the stem's air never slows toward the ball: where it slowed (the column faded under the ring) the
     * stem's matter piled up there into one lump below the cap.
     */
    @Test
    void theStemsRiseNeverSlowsTowardTheBall() {
        double[] th = thermal();
        double bottom = th[FlowField.CY] - th[FlowField.A], prev = vy(1, th);
        assertTrue(prev > 0, "the column lifts the floor's dust: " + prev);
        for (double y = 2; y < bottom; y += 1) {
            double v = vy(y, th);
            assertTrue(v >= prev - 1e-9, "the rise slows at " + y + " m: " + prev + " to " + v);
            prev = v;
        }
    }

    /**
     * Matter the column brings to the ball's rear pole enters it: inside, the axis moves faster than the pole itself (the
     * ideal vortex's pole moves with its boundary, so matter sat on it as a lump under the cap).
     */
    @Test
    void matterAtTheRearPoleEntersTheBall() {
        double[] th = thermal();
        double pole = th[FlowField.U] - th[FlowField.ADOT], bottom = th[FlowField.CY] - th[FlowField.A];
        for (double d : new double[] {0.01, 1, 5, 10})
            assertTrue(vy(bottom + d, th) > pole + 0.5, "at " + d + " m inside the pole: " + vy(bottom + d, th) + " against " + pole);
        assertTrue(vy(bottom - 0.01, th) > pole, "just under the pole");
    }

    /** Beside the ball the ground's low dust stays: no rise through the floor. */
    @Test
    void noRiseAtTheFloorBesideTheColumn() {
        double[] th = thermal(), v = new double[3];
        FlowField.velocity(80, 0, 0, th, 0, v);
        assertEquals(0, v[1], 1e-12);
    }
}
