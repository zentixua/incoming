package ua.zentix.matter;

import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Shape;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Causes that are one place in the air are asked of once, with all they give; lumps, dust and a roof keep others apart. */
class JoinedTest {
    private static Release ball(double x, double gas, float uneven, int seed, Dust dust) { return new Release((float) x, 5, 0, Shape.ball(0, 0, 0, 20), Amounts.gas(gas), uneven, seed, dust, false); }

    @Test
    void aRingNotYetOpenIsOneBall() {
        List<Release> all = new ArrayList<>(); for (int i = 0; i < 16; i++) all.add(ball(3, 10, 0, i, Dust.GREY));
        all.add(5, new Release(3, 5, 0, Shape.ball(0, 0, 0, 20), Amounts.push(0, 7, 0), 0, 90, Dust.GREY, false));
        List<Release> one = Release.joined(all); assertEquals(1, one.size()); assertEquals(160, one.getFirst().amounts().gas(), 1e-9); assertEquals(7, one.getFirst().amounts().pushY(), 1e-9);
    }

    @Test
    void whatDiffersStaysApart() {
        Release a = ball(3, 10, 0, 1, Dust.GREY);
        List<Release> all = List.of(a, ball(3.5, 10, 0, 1, Dust.GREY), ball(3, 10, 0, 1, Dust.EARTH), a.roof(), ball(3, 10, .4f, 1, Dust.GREY), ball(3, 10, .4f, 2, Dust.GREY));
        assertEquals(all, Release.joined(all));
    }
}
