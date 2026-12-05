package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;

import java.nio.file.Path;

/** World flight scale for unit tests: a server config in memory (CUSTOM preset), without starting a server. */
public final class TestFlightScale {
    private TestFlightScale() {}

    /** Attach the default server config with flight scale {@code x}; undo with {@link #unload}. */
    public static void set(double x) {
        CommentedConfig config = CommentedConfig.inMemory();
        IncomingConfig.SERVER_SPEC.correct(config);
        try {
            // ILoadedConfig is sealed and its only implementation is package-private (as in CommandFixture).
            var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
            constructor.setAccessible(true);
            IncomingConfig.SERVER_SPEC.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        IncomingConfig.SERVER.scalePreset.set(IncomingConfig.ScalePreset.CUSTOM);
        IncomingConfig.SERVER.flightSpeed.set(x);
    }

    public static void unload() {
        IncomingConfig.SERVER_SPEC.acceptConfig(null);
    }
}
