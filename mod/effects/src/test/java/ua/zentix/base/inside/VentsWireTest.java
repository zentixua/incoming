package ua.zentix.base.inside;

import static org.junit.jupiter.api.Assertions.*;

import io.netty.buffer.Unpooled;
import java.util.List;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Vent;
import ua.zentix.base.api.Vents;

/** Openings on the line: nothing a player could see or hear is lost, and they stay small. */
class VentsWireTest {
    private static final Vent MOUTH = new Vent(new Vec3(-1_255_994.5, -60.25, 29_999_999.875), new Vec3(0, .6, -.8), 12, 3, 840, 310, 1450, .012, .3);

    private static void same(Vent a, Vent b) {
        assertTrue(a.at().distanceTo(b.at()) < .11, a + " " + b);
        assertTrue(a.way().distanceTo(b.way()) < .01);
        double[] x = {a.area(), a.wide(), a.kg(), a.speed(), a.kelvin(), a.soot(), a.dust()}, y = {b.area(), b.wide(), b.kg(), b.speed(), b.kelvin(), b.soot(), b.dust()};
        for (int i = 0; i < x.length; i++) assertEquals(x[i], y[i], Math.abs(x[i]) * .001 + 1e-6);
    }

    @Test
    void anOpeningComesAsItIsTold() {
        byte[] first = VentsWire.one(new Vents.Said(7, MOUTH, .4, 0), true), next = VentsWire.one(new Vents.Said(7, MOUTH.times(-.1), Double.POSITIVE_INFINITY, 0), false);
        Vents.Said a = VentsWire.one(first, k -> null, 50);
        same(MOUTH, a.vent());
        assertEquals(.4, a.fades(), 1e-3);
        assertEquals(50, a.said());
        Vents.Said b = VentsWire.one(next, k -> k == 7 ? a : null, 60);
        assertEquals(-84, b.vent().kg(), .1);
        assertEquals(MOUTH.at().x, b.vent().at().x, .11);
        assertEquals(Double.POSITIVE_INFINITY, b.fades());
        assertNull(VentsWire.one(next, k -> null, 60), "of one that was never told of nothing is made up");
        assertTrue(first.length <= 36 && next.length <= 17, first.length + ", " + next.length);
    }

    @Test
    void aLateJoinerGetsItsAge() {
        FriendlyByteBuf b = new FriendlyByteBuf(Unpooled.buffer());
        VentsWire.all(b, List.of(new Vents.Said(1, MOUTH, .5, 123_456_789), new Vents.Said(2, MOUTH, 60, 123_456_700)));
        List<Vents.Said> got = VentsWire.all(b);
        assertEquals(2, got.size());
        assertEquals(123_456_789, got.getFirst().said());
        assertEquals(MOUTH.kg() * Math.exp(-2), got.getFirst().at(123_456_809).kg(), 1, "a second later");
        assertFalse(b.isReadable());
    }
}
