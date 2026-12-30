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
        Field view = field(NukeLight.class, "view"), prepared = field(view.getType(), "prepared"), exposure = field(view.getType(), "exposure");
        Object primary = view.get(null);
        boolean was = prepared.getBoolean(primary);
        double old = exposure.getDouble(primary);
        var secondary = new NukeLight.ViewState();
        try {
            prepared.setBoolean(primary, true);
            exposure.setDouble(primary, 0.123456789);
            secondary.swap();
            NukeLight.newView();
            assertFalse(prepared.getBoolean(view.get(null)));
            exposure.setDouble(view.get(null), 0.9);
            prepared.setBoolean(view.get(null), true);
            secondary.swap();
            assertSame(primary, view.get(null));
            assertTrue(prepared.getBoolean(primary));
            assertEquals(0.123456789, exposure.getDouble(primary));
            secondary.swap();
            assertEquals(0.9, exposure.getDouble(view.get(null)));
            secondary.swap();
        } finally {
            prepared.setBoolean(primary, was);
            exposure.setDouble(primary, old);
        }
    }
}
