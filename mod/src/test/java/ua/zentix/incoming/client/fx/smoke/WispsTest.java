package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.util.Air;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Wisps move as the effects particles they replace did, hold their opacity as matter, and each burst is one part. */
class WispsTest {
    /** The particles' tick (velocity plus push, moved, scaled by drag) against the closed form, at whole and fractional ticks. */
    @Test
    void closedFormMatchesTheTick() {
        for (double d : new double[]{0.5, 0.82, 0.98, 1}) {
            double v = 0.3, a = -0.004, x = 0;
            for (int n = 1; n <= 60; n++) {
                v += a;
                x += v;
                v *= d;
                assertEquals(x, Wisps.moved(0.3, -0.004, d, n), 1e-9, "drag " + d + " tick " + n);
            }
        }
        // between ticks it lies between them
        double a5 = Wisps.moved(0.3, 0, 0.82, 5), a6 = Wisps.moved(0.3, 0, 0.82, 6), mid = Wisps.moved(0.3, 0, 0.82, 5.5);
        assertTrue(mid > a5 && mid < a6);
    }

    record Blob(double x, double y, double z, double sigma, double dust, double water) {}

    static List<Object> emitted(Wisps w, double seconds) {
        List<Object> out = new ArrayList<>();
        w.emit(seconds, new SmokeGrid.Sink() {
            @Override public void part() { out.add("part"); }
            @Override public void segment(double x, double y, double z, double ax, double ay, double az, double sh, double sv, double soot,
                                          double dust, double water, float r, float g, float b, double k, double rise) {
                out.add(new Blob(x, y, z, sh, dust, water));
            }
        });
        return out;
    }

    @Test
    void opacityIsTheCentreDepthAndBurstsArePartsAndDelaysHide() {
        Wisps w = Wisps.shared(null, 1, true);
        double t0 = SmokeGrid.seconds(0);
        w.burst();
        Wisps.spec().size(1, 1).life(40).alpha(0.5).fadeFrom(0.9).color(0xC0B0A0).add(w, 0, 70, 0, Air.CALM);
        Wisps.spec().size(1, 1).life(40).alpha(0.5).fadeFrom(0.9).color(0xC0B0A0).add(w, 1, 70, 0, Air.CALM);
        w.burst();
        Wisps.spec().size(2, 2).life(40).alpha(0.5).fadeIn(1, 10).water().add(w, 50, 70, 0, Air.CALM);
        List<Object> at = emitted(w, t0 + 0.4);
        assertEquals(List.of("part", Blob.class, Blob.class, "part", Blob.class), at.stream().map(o -> o instanceof Blob ? Blob.class : o).toList());
        Blob b = (Blob) at.get(1);
        assertEquals(0.5, b.sigma(), 1e-9, "σ: half-size over two");
        float al = SmokeGrid.dustAlbedo(0xC0 / 255f), ag = SmokeGrid.dustAlbedo(0xB0 / 255f), ab = SmokeGrid.dustAlbedo(0xA0 / 255f);
        double tau = SmokeGrid.dustK(al, ag, ab) * b.dust() / (2 * Math.PI * b.sigma() * b.sigma());
        assertEquals(-Math.log(0.5), tau, 1e-6, "centre optical depth of opacity 0.5");
        Blob hidden = (Blob) at.get(4);
        assertEquals(0, hidden.water(), 0, "unseen during its delay");
        Blob shown = (Blob) emitted(w, t0 + 0.6).get(4);
        assertTrue(shown.water() > 0, "water matter once seen");
        assertTrue(emitted(w, t0 + 2.1).isEmpty(), "gone at the end of its life");
        assertTrue(w.ended());
    }

    /** A burst stays its own part when its first wisp has ended: two launches far apart never share a capsule. */
    @Test
    void aBurstStaysItsOwnPartAfterItsFirstWispEnds() {
        Wisps w = Wisps.shared(null, 2, true);
        double t0 = SmokeGrid.seconds(0);
        w.burst();
        Wisps.spec().life(40).add(w, 0, 70, 0, Air.CALM);
        w.burst();
        Wisps.spec().life(10).add(w, 500, 70, 0, Air.CALM);
        Wisps.spec().life(40).add(w, 501, 70, 0, Air.CALM);
        List<Object> at = emitted(w, t0 + 1);
        assertEquals(List.of("part", Blob.class, "part", Blob.class), at.stream().map(o -> o instanceof Blob ? Blob.class : o).toList());
    }
}
