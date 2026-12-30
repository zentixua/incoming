package ua.zentix.incoming;

import com.electronwill.nightconfig.core.CommentedConfig;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;

import java.nio.file.Path;

/** The mod's settings at their defaults, in memory, for each test of a class: {@code @ExtendWith(TestConfig.class)}. */
public final class TestConfig implements BeforeEachCallback, AfterEachCallback {
    @Override
    public void beforeEach(ExtensionContext context) throws ReflectiveOperationException {
        load();
    }

    @Override
    public void afterEach(ExtensionContext context) {
        unload();
    }

    static void load() throws ReflectiveOperationException {
        // ILoadedConfig is sealed and its only implementation is package-private
        var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig").getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        for (ModConfigSpec spec : new ModConfigSpec[]{IncomingConfig.CLIENT_SPEC, IncomingConfig.SERVER_SPEC}) {
            CommentedConfig config = CommentedConfig.inMemory();
            spec.correct(config);
            spec.acceptConfig((IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null));
        }
    }

    static void unload() {
        IncomingConfig.CLIENT_SPEC.acceptConfig(null);
        IncomingConfig.SERVER_SPEC.acceptConfig(null);
    }
}
