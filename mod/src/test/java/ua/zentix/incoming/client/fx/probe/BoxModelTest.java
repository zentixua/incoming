package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BoxModelTest {
    @Test
    void constantOutdoorFillsAsTheOdeSays() {
        double k = BoxModel.rate(75, 2, 5);
        assertEquals(0.25 / 75, k, 1e-12);
        // a step is linear between history nodes in the model: within a node's share of the rate
        for (double t : new double[] {10, 100, 208, 400}) {
            double in = BoxModel.indoor(k, BoxModel.stepFor(t, 1));
            assertEquals(1 - Math.exp(-k * t), in, k * BoxModel.NODE, "after " + t + " s");
        }
        assertEquals(0.5, BoxModel.indoor(k, BoxModel.stepFor(BoxModel.halfTime(k), 1)), 2e-3);
    }

    @Test
    void sealedRoomStaysClean() {
        assertEquals(0, BoxModel.rate(75, 0, 5));
        assertEquals(0, BoxModel.indoor(0, ago -> 1));
    }

    @Test
    void roomAirsOutAfterTheCloudPasses() {
        double k = BoxModel.rate(75, 2, 5);
        // outdoor 1 from 300 s ago until 100 s ago, then clean: indoor decays from its peak
        double in = BoxModel.indoor(k, ago -> ago >= 100 && ago <= 300 ? 1 : 0);
        double peak = 1 - Math.exp(-k * 200), expected = peak * Math.exp(-k * 100);
        assertEquals(expected, in, 5e-3);
    }

    @Test
    void varyingOutdoorMatchesAFineOdeIntegration() {
        double k = 0.02;
        java.util.function.DoubleUnaryOperator c = ago -> 1 + Math.sin(ago / 40);
        double y = 0, dt = 0.001;
        // integrate dy/dt = k (c − y) forward from 600 s ago to now
        for (double ago = 600; ago > 0; ago -= dt) y += k * (c.applyAsDouble(ago) - y) * dt;
        assertEquals(y, BoxModel.indoor(k, c), 0.01);
    }
}
