package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** Arrays of the half-resolution pass grow together, so a camera feed takes all of them or none (a feed beside a strike crashed the game). */
class HalfPassViewsTest {
    @Test
    void aFeedHasEveryArrayOfItsOwn() {
        List<String> own = Arrays.stream(HalfPass.ViewState.class.getDeclaredFields()).map(Field::getName).toList();
        assertEquals(List.of(), Arrays.stream(HalfPass.class.getDeclaredFields())
                .filter(f -> f.getType().isArray() && Modifier.isStatic(f.getModifiers()) && !Modifier.isFinal(f.getModifiers()))
                .map(Field::getName).filter(n -> !own.contains(n)).toList());
    }
}
