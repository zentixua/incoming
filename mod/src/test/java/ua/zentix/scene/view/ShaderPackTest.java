package ua.zentix.scene.view;

import java.lang.reflect.Field;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** An Iris that breaks costs the shader pack's own path, never the frame; a fatal error is not taken for a broken Iris. */
class ShaderPackTest {
    @AfterEach
    void forget() throws ReflectiveOperationException {
        pack().set(null, null);
    }

    @Test
    void aBrokenIrisIsAskedOnce() throws ReflectiveOperationException {
        BooleanSupplier broken = () -> { throw new IllegalStateException("another Iris"); };
        pack().set(null, broken);
        assertFalse(ShaderPack.on());
        assertNotSame(broken, pack().get(null));
        assertFalse(ShaderPack.on());
    }

    @Test
    void aFatalErrorGoesOn() throws ReflectiveOperationException {
        OutOfMemoryError fatal = new OutOfMemoryError("test");
        BooleanSupplier dying = () -> { throw fatal; };
        pack().set(null, dying);
        assertSame(fatal, assertThrows(OutOfMemoryError.class, ShaderPack::on));
        assertSame(dying, pack().get(null));
    }

    private static Field pack() throws NoSuchFieldException {
        Field f = ShaderPack.class.getDeclaredField("pack");
        f.setAccessible(true);
        return f;
    }
}
