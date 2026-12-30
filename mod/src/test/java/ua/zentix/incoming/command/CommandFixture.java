package ua.zentix.incoming.command;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.fml.config.IConfigSpec;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.GameRegistries;

import java.nio.file.Path;

import static org.mockito.Mockito.mock;

/** The registered {@code /incoming} tree over an in-memory server config, without a server. */
public final class CommandFixture {
    private CommandFixture() {}

    /** Once per test class: vanilla registries. */
    public static void bootstrap() {
        GameRegistries.start();
    }

    /**
     * The default server config, attached in memory. ILoadedConfig is sealed and its only implementation is
     * package-private: attach an instance without starting the loader, writing a config file or changing any production
     * permission predicate. Undo with {@link #unloadConfig}.
     */
    public static void loadConfig() throws ReflectiveOperationException {
        CommentedConfig config = CommentedConfig.inMemory();
        IncomingConfig.SERVER_SPEC.correct(config);
        var constructor = Class.forName("net.neoforged.fml.config.LoadedConfig")
                .getDeclaredConstructor(CommentedConfig.class, Path.class, ModConfig.class);
        constructor.setAccessible(true);
        IConfigSpec.ILoadedConfig loaded = (IConfigSpec.ILoadedConfig) constructor.newInstance(config, null, null);
        IncomingConfig.SERVER_SPEC.acceptConfig(loaded);
    }

    public static void unloadConfig() {
        IncomingConfig.SERVER_SPEC.acceptConfig(null);
    }

    /** A dispatcher holding only {@link IncomingCommand}'s tree. */
    static CommandDispatcher<CommandSourceStack> dispatcher() {
        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
        IncomingCommand.register(new RegisterCommandsEvent(d, Commands.CommandSelection.ALL, mock(CommandBuildContext.class)));
        return d;
    }
}
