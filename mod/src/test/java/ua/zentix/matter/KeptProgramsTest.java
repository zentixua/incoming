package ua.zentix.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.matter.blocks.ClientGas;
import ua.zentix.matter.blocks.Land;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * With the effects switched off a detonation's cloud is drawn all the same, so its programs are made where nobody waits for them: while the game loads, and what is left of them while the missile
 * flies, not in the burst's own ticks. There is no card here: that they are asked for is seen by the one that was refused, which the pass tells of when it is asked.
 */
class KeptProgramsTest {
    /** The effects are switched off. */
    private static final class Off implements Surroundings {
        final List<Failure> told = new ArrayList<>();
        @Override public double now(float partial) { return 0; }
        @Override public Wind wind(ClientLevel level, double ago) { return new Wind(0, 0); }
        @Override public Sky sky(Matter.Frame frame) { throw new AssertionError("nothing is lit"); }
        @Override public boolean on() { return false; }
        @Override public void off(Failure why) { told.add(why); }
    }

    private Object was; private Land land; private Card driver;
    private static Field field(Class<?> of, String name) throws Exception { Field f = of.getDeclaredField(name); f.setAccessible(true); return f; }
    @BeforeEach void own() throws Exception { was = field(Matter.class, "only").get(null); land = ClientGas.land(); driver = Card.here; field(Matter.class, "only").set(null, null); }
    @AfterEach void back() throws Exception { field(Matter.class, "only").set(null, was); ClientGas.land(land); Card.here = driver; }

    @Test
    void theGamesLoadingMakesThem() throws Exception {
        Card.here = new Card(false, "", "", "4.1");       // nothing is compiled in this test
        Matter matter = new Matter(new Off()); matter.load();
        assertNotNull(field(MatterDraw.class, "loaded").get(field(Matter.class, "pass").get(matter)), "the driver is given them as with the effects on");
    }

    @Test
    void aMissileInFlightAsksForThemAndAFireThatIsNotDrawnDoesNot() throws Exception {
        Card.here = new Card(true, "", "", "4.3");
        Off off = new Off(); Matter matter = new Matter(off);
        field(MatterDraw.class, "refused").set(field(Matter.class, "pass").get(matter), new IllegalStateException("refused, for this test"));
        MatterSource cloud = MatterSource.of(List.of(Emitter.steady(Amounts.matter(5, 10, 0, 0), 0, 1, Shape.ball(0, 0, 0, 2), Dust.EARTH, 0, 1)));
        matter.tick(null);
        matter.expect(List.of(matter.plan(cloud, Vec3.ZERO, 0, 7, false)), 20); matter.tick(null);
        assertEquals(List.of(), off.told, "nothing is made for what nobody will see");
        // what the game says of a missile on its way
        Detonation d = new Detonation(7, new Vec3(-39.5, 67.1, -440.5), 67.1, 15, true, 1234, -.7331f, 10.08f, 5000, -1327479407486044401L, .5f, true, .6f, 6000, false);
        matter.expect(new Detonated(d, false, Ground.TURF, Detonated.cap(d)).coming(matter::plan), 20); matter.tick(null);
        assertEquals(List.of(Surroundings.Failure.BROKEN), off.told);
    }
}
