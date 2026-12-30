package ua.zentix.incoming.client.nuclear;

import io.netty.buffer.Unpooled;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.Detonation;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Tables of a wave's dust made while the missile flies ({@link WaveLayers}): the flash finds them made, and they are those it would make. */
class WaveLayersTest {
    /** What {@code NuclearWarhead.geometry} says of a burst, as a client reads it in {@code S2C.NukeApproach}. */
    private static Detonation told(double yieldKt, double hob) {
        var bytes = Unpooled.buffer();
        Detonation.STREAM_CODEC.encode(bytes, new Detonation(-1, new Vec3(10.25, 64 + hob, -3.5), 64, yieldKt, hob < 50, 0, 0, 0, 20_000, 0, 1, false, .6f));
        return Detonation.STREAM_CODEC.decode(bytes);
    }

    /** The burst itself: its number, tick, wind and seed are known only now. */
    private static Detonation burst(double yieldKt, double hob) {
        return new Detonation(31, new Vec3(10.25, 64 + hob, -3.5), 64, yieldKt, hob < 50, 77_000, 1.3f, 6, 20_000, 99, 1, true, .6f, 6000, true, true, true);
    }

    @Test
    void theFlashFindsWhatWasMadeInFlight() {
        for (double hob : new double[]{0, 540}) {
            List<Runnable> given = new ArrayList<>();
            WaveLayers.foretell(told(17, hob), given::add);
            assertEquals(1, given.size());
            given.getFirst().run();
            WaveLayers made = WaveLayers.of(told(17, hob));
            assertSame(made, WaveLayers.of(burst(17, hob)), "the same tables");
            WaveLayers.foretell(told(17, hob), given::add);
            assertEquals(1, given.size(), "made once");
        }
    }

    /** No worker came to it before the flash: they are made there. */
    @Test
    void whatNoWorkerBeganIsMadeAtTheFlash() {
        List<Runnable> given = new ArrayList<>();
        WaveLayers.foretell(told(19, 0), given::add);
        WaveLayers made = WaveLayers.of(burst(19, 0));
        given.getFirst().run();
        assertSame(made, WaveLayers.of(burst(19, 0)), "a late worker changes nothing");
        WaveLayers anew = WaveLayers.fresh(burst(19, 0));
        assertArrayEquals(anew.lifted, made.lifted);
        assertArrayEquals(anew.positive, made.positive);
        assertArrayEquals(anew.settled, made.settled);
        assertEquals(anew.pallReach, made.pallReach);
    }

    /** Another yield, height, air: other tables. */
    @Test
    void anotherBurstHasItsOwn() {
        assertNotSame(WaveLayers.of(burst(15, 0)), WaveLayers.of(burst(16, 0)));
        assertNotSame(WaveLayers.of(burst(15, 0)), WaveLayers.of(burst(15, 200)));
    }
}
