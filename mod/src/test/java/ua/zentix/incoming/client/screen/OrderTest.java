package ua.zentix.incoming.client.screen;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.map.MapTarget;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.WeaponType;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/** The order the map opens with: what this world allows, at the place already picked, whatever the remote was left in. */
class OrderTest {
    @BeforeAll
    static void bootstrap() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

    @BeforeEach
    void loadConfig() throws ReflectiveOperationException {
        CommentedConfig config = CommentedConfig.inMemory();
        IncomingConfig.SERVER_SPEC.correct(config);
        var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig")
                .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        IncomingConfig.SERVER_SPEC.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null));
    }

    @AfterEach
    void unloadConfig() {
        IncomingConfig.SERVER_SPEC.acceptConfig(null);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 1})
    void savedYieldIsLimitedByThisWorld(int aboveCap) throws Exception {
        int cap = IncomingConfig.SERVER.nukeMaxYield.get();
        Loadout saved = Loadout.DEFAULT.withWeapon(WeaponType.NUKE).withMode(TargetMode.MAP);
        Field detached = Order.class.getDeclaredField("detached");
        detached.setAccessible(true);
        Object previous = detached.get(null);
        Minecraft client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        when(client.level.dimension()).thenReturn(Level.OVERWORLD);
        try (var minecraft = mockStatic(Minecraft.class)) {
            detached.set(null, saved.withNuke(saved.nuke().withYield(cap + aboveCap)));
            minecraft.when(Minecraft::getInstance).thenReturn(client);
            Order order = new Order();
            assertEquals(cap, order.loadout().nuke().yieldKt());
            assertNull(order.problem(Vec3.ZERO, new Vec3(20, 0, 20)));
            assertNotNull(order.problem(Vec3.ZERO, null), "no target");
            assertNotNull(order.problem(Vec3.ZERO, new Vec3(IncomingConfig.SERVER.mapRange.get() + 1, 0, 0)), "out of range");
        } finally {
            detached.set(null, previous);
            MapTarget.reset();
        }
    }

    @ParameterizedTest
    @EnumSource(value = TargetMode.class, names = {"AIRCRAFT", "PLAYER", "MAP"})
    void nobodyPickedMeansThePlaceAlreadyPicked(TargetMode left) throws Exception {
        Minecraft client = mock(Minecraft.class);
        client.level = mock(ClientLevel.class);
        when(client.level.dimension()).thenReturn(Level.OVERWORLD);
        Field detached = Order.class.getDeclaredField("detached");
        detached.setAccessible(true);
        Object previous = detached.get(null);
        try (var minecraft = mockStatic(Minecraft.class)) {
            minecraft.when(Minecraft::getInstance).thenReturn(client);
            MapTarget.set(client.level, new MapTarget.Place(20, 20));
            detached.set(null, Loadout.DEFAULT.withMode(left));
            MapScreen map = new MapScreen();
            var packet = MapScreen.class.getDeclaredMethod("packet");
            packet.setAccessible(true);
            C2S.Fire order = (C2S.Fire) packet.invoke(map);
            assertEquals(Loadout.DEFAULT.withMode(TargetMode.MAP), order.loadout());
            assertEquals(20, order.aim().orElseThrow().point().x);
        } finally {
            detached.set(null, previous);
            MapTarget.reset();
        }
    }
}
