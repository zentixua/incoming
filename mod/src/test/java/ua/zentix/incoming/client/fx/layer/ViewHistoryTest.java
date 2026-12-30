package ua.zentix.incoming.client.fx.layer;

import org.joml.Matrix4f;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.nuclear.NukeLight;

import java.lang.reflect.Field;
import ua.zentix.scene.view.SceneDepth;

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
    void nestedViewsDoNotChangePrimaryDepth() throws ReflectiveOperationException {
        Field current = field(SceneDepth.class, "current"), valid = field(SceneDepth.class, "previousValid");
        int originalCurrent = current.getInt(null);
        boolean originalValid = valid.getBoolean(null);
        var a = new SceneDepth.ViewState();
        var b = new SceneDepth.ViewState();
        try {
            current.setInt(null, 1);
            valid.setBoolean(null, true);
            a.swap();
            current.setInt(null, 7);
            b.swap();
            current.setInt(null, 9);
            b.swap();
            assertEquals(7, current.getInt(null));
            a.swap();
            assertEquals(1, current.getInt(null));
            assertTrue(valid.getBoolean(null));
        } finally {
            current.setInt(null, originalCurrent);
            valid.setBoolean(null, originalValid);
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
