package ua.zentix.scene.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SceneDepthTelemetryTest {
    @Test
    void ordinaryLodDescriptionNeedsNoGraphicsContext() {
        assertFalse(Boolean.getBoolean("incoming.nukeDiag"), "exercise the default timing probe");
        var view = new SceneDepth.ViewState();
        view.swap();
        try {
            // A valid-sized LOD frame used to make the ordinary timing label read its texture back from GL.
            // This JVM has no graphics context: attempting that readback must fail the regression.
            var now = SceneDepth.now();
            now.last = 2;
            now.width = now.height = 2;
            now.texture = 1;
            String label = assertDoesNotThrow(SceneDepth::describe);
            assertTrue(label.startsWith("world and LOD ("));
        } finally {
            view.swap();
        }
    }

    @Test
    void nestedViewsDoNotChangePrimaryDepth() {
        var primary = SceneDepth.now();
        var a = new SceneDepth.ViewState();
        var b = new SceneDepth.ViewState();
        a.swap();
        var outer = SceneDepth.now();
        b.swap();
        b.swap();
        assertSame(outer, SceneDepth.now());
        a.swap();
        assertSame(primary, SceneDepth.now());
    }
}
