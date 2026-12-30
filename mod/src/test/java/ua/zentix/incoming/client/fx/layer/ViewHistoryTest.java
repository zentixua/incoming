package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.NukeLight;

import java.lang.reflect.Field;

import static org.junit.jupiter.api.Assertions.*;

/** Actual renderer histories survive primary -> secondary -> nested secondary -> primary. */
class ViewHistoryTest {
    private static Field field(Class<?> owner, String name) throws ReflectiveOperationException {
        Field field = owner.getDeclaredField(name);
        field.setAccessible(true);
        return field;
    }

    @Test
    void secondaryBloomAllocatesItsOwnTexturesAndFramebuffers() throws ReflectiveOperationException {
        Object secondary = field(FxBloom.ViewState.class, "own").get(new FxBloom.ViewState());
        for (String name : new String[]{"LEVEL", "LEVEL_FBO"}) {
            int[] ids = (int[]) field(secondary.getClass(), name).get(secondary);
            for (int id : ids) assertEquals(-1, id, "zero would bind the default target instead of allocating " + name);
        }
    }

    @Test
    void secondaryPreparationDoesNotConsumePrimaryExposure() throws ReflectiveOperationException {
        Field prepared = field(NukeLight.class, "prepared"), exposure = field(NukeLight.class, "exposure");
        boolean was = prepared.getBoolean(null);
        double old = exposure.getDouble(null);
        var secondary = new NukeLight.ViewState();
        try {
            prepared.setBoolean(null, true);
            exposure.setDouble(null, 0.123456789);
            secondary.swap();
            NukeLight.newView();
            assertFalse(prepared.getBoolean(null));
            exposure.setDouble(null, 0.9);
            prepared.setBoolean(null, true);
            secondary.swap();
            assertTrue(prepared.getBoolean(null));
            assertEquals(0.123456789, exposure.getDouble(null));
            secondary.swap();
            assertEquals(0.9, exposure.getDouble(null));
            secondary.swap();
        } finally {
            prepared.setBoolean(null, was);
            exposure.setDouble(null, old);
        }
    }
}
