package ua.zentix.incoming.client.screen;

import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.dimension.DimensionType;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.TargetMode;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The map fires at its stored location whatever target mode the console was left in (player or aircraft not picked). */
class MapStoredLocationTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @Test
    void mapShortcutCanFireAtStoredLocationWhenConsoleHasNoAircraft() throws Exception {
        assertCanFireAtStoredLocation(TargetMode.AIRCRAFT);
    }

    @Test
    void mapShortcutCanFireAtStoredLocationWhenConsoleHasNoPlayer() throws Exception {
        assertCanFireAtStoredLocation(TargetMode.PLAYER);
    }

    @Test
    void mapShortcutCanFireWhenConsoleAlreadyUsesMapMode() throws Exception {
        assertCanFireAtStoredLocation(TargetMode.MAP);
    }

    private static void assertCanFireAtStoredLocation(TargetMode remoteMode) throws Exception {
        Minecraft client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        when(client.level.dimension()).thenReturn(Level.OVERWORLD);
        when(client.level.dimensionType()).thenReturn(mock(DimensionType.class));

        var detached = Order.class.getDeclaredField("detached");
        detached.setAccessible(true);
        Object previous = detached.get(null);
        try (var minecraft = mockStatic(Minecraft.class)) {
            minecraft.when(Minecraft::getInstance).thenReturn(client);
            MapTarget.set(client.level, new MapTarget.Place(20, 20));
            detached.set(null, Loadout.DEFAULT.withMode(remoteMode));
            MapScreen map = new MapScreen();
            var packet = MapScreen.class.getDeclaredMethod("packet");
            packet.setAccessible(true);
            C2S.Fire order = (C2S.Fire) packet.invoke(map);
            assertEquals(Loadout.DEFAULT.withMode(TargetMode.MAP), order.loadout(), "the already selected map location");
            assertEquals(20, order.aim().orElseThrow().point().x);
        } finally {
            detached.set(null, previous);
            MapTarget.reset();
        }
    }
}
