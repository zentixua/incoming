package ua.zentix.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** An event that burst before the player's eyes and waited ten seconds for the engine, as in the first minute of a first start: it is kept whole, and its past is run up to now instead of being given from its present age on. */
class LateProgramsTest {
    /** Air whose engine may not begin yet, as while the programs are missing: without a card those cannot be asked for. */
    private static final class Air implements Surroundings {
        double now;
        @Override public double now(float partial) { return now; }
        @Override public Wind wind(ClientLevel level, double ago) { return new Wind(0, 0); }
        @Override public MatterSettings settings() { return MatterSettings.MEDIUM; }
        @Override public Sky sky(Matter.Frame frame) { throw new UnsupportedOperationException(); }
        @Override public boolean waits() { return true; }
    }

    /** A client has one: the test has its own for a while. */
    private Object was; private Object land;
    private static Field only() throws Exception { Field f = Matter.class.getDeclaredField("only"); f.setAccessible(true); return f; }
    @BeforeEach void own() throws Exception { was = only().get(null); land = ua.zentix.matter.blocks.ClientGas.land(); only().set(null, null); }
    @AfterEach void back() throws Exception { only().set(null, was); ua.zentix.matter.blocks.ClientGas.land((ua.zentix.matter.blocks.Land) land); }

    private static MatterSource source(double end) { return MatterSource.of(List.of(Emitter.steady(Amounts.matter(5, 10, 0, 0), 0, end, Shape.ball(0, 0, 0, 2), Dust.EARTH, 0, 1))); }

    @Test
    void whatWaitedForTheEngineIsRunFromItsBeginning() {
        Air air = new Air(); Matter matter = new Matter(air); Matter.Event burst = matter.add(source(1), Vec3.ZERO, 0, 0, 7), blast = matter.add(source(.2), new Vec3(40, 0, 0), 0, 3, 8);
        for (int frame = 1; frame < 9 * 60; frame++) { air.now = frame / 60.; matter.advance(null, Vec3.ZERO, 0, true); }
        assertNull(matter.engine); assertEquals(List.of(burst, blast), List.copyOf(matter.events()), "what is over by its own time has still given nothing");
        for (Matter.Event e : List.of(burst, blast)) { assertTrue(e.live() && e.late(), "who stands in for it goes on"); assertEquals(0, e.seen()); }
        assertTrue(Matter.past(air.now - burst.born(), true), "though it was seen to burst: given from its present age it would have no wave and no stem");
        assertTrue(Matter.missed(burst.source(), false, air.now - burst.born())); assertTrue(Matter.missed(blast.source(), false, air.now - blast.born()));
    }
}
