package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The passes of the layer keep what lies on the card by the thing it was taken from: a left world's bursts, with maps of a megabyte and more, must not stay for it. */
class LeftWorldTest {
    @Test
    void theLastBurstsMapsGoWithTheWorld() throws ReflectiveOperationException {
        Object[] water = held(null, WaterDecal.class, "LAID"), fires = held(null, NukePass.class, "FIRE_SOURCE");
        Object view = field(WaterDecal.class, "S").get(null);
        Object[] rings = held(view, view.getClass(), "KNOWN");
        WaterDecal.Waters map = new WaterDecal.Waters() {
            @Override public double half() { return 1; }

            @Override public int version() { return 1; }

            @Override public float water(int i) { return 1; }
        };
        Arrays.fill(water, map);
        Arrays.fill(rings, map);
        Arrays.fill(fires, map);
        FxLayer.reset();
        for (Object[] all : new Object[][]{water, rings, fires}) assertTrue(Arrays.stream(all).allMatch(Objects::isNull), Arrays.toString(all));
    }

    private static Object[] held(Object in, Class<?> of, String name) throws ReflectiveOperationException { return (Object[]) field(of, name).get(in); }

    private static Field field(Class<?> of, String name) throws ReflectiveOperationException {
        Field f = of.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }
}
