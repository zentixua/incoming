package ua.zentix.incoming.command;

import com.mojang.brigadier.CommandDispatcher;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import static org.mockito.Mockito.mock;

/** The registered {@code /incoming} tree, without a server. */
final class CommandFixture {
    private CommandFixture() {}

    /** A dispatcher holding only {@link IncomingCommand}'s tree. */
    static CommandDispatcher<CommandSourceStack> dispatcher() {
        CommandDispatcher<CommandSourceStack> d = new CommandDispatcher<>();
        IncomingCommand.register(new RegisterCommandsEvent(d, Commands.CommandSelection.ALL, mock(CommandBuildContext.class)));
        return d;
    }
}
