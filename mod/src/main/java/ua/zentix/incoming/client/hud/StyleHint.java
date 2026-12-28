package ua.zentix.incoming.client.hud;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Atmosphere;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.nuclear.NukeMoment;
import ua.zentix.incoming.client.nuclear.moment.Moment;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.client.screen.SettingsScreen;

/**
 * No question before the first blast: about a minute after the first nuclear flash a player has seen, the wave gone by, one quiet line in the chat says that there is a style to
 * choose, and a click on it opens the choice. Once for a player ({@code shown_hints}), never in a replay.
 */
public final class StyleHint {
    private static final String ID = "style", COMMAND = "incomingstyle";
    /** Less light than this at the eye is no flash to speak of. */
    private static final double SEEN = .3;
    private static final Wait WAIT = new Wait();
    /** The world the flash was seen in. */
    @Nullable
    private static Object joined;

    private StyleHint() {}

    /** Every client tick that is not paused. */
    public static void tick(Minecraft mc) {
        Moment lead = NukeMoment.lead();
        if (lead == null && !WAIT.begun() || mc.player == null) return;
        if (joined != mc.player.connection) {
            joined = mc.player.connection;
            WAIT.reset();
        }
        if (!WAIT.tick(lead != null, lead != null && lead.felt() >= SEEN, mc.screen == null && !mc.options.hideGui)) return;
        WAIT.reset();
        if (Replay.active() || IncomingConfig.CLIENT.scene().isEmpty() || IncomingConfig.CLIENT.shownHints.get().contains(ID)) return;
        FirstUseHints.remember(ID);
        // it was not: who has no device of film on has made the choice
        if (IncomingConfig.CLIENT.scene().stream().noneMatch(s -> Boolean.TRUE.equals(s.get()) || s.get() == Atmosphere.Length.LONG)) return;
        Component open = Component.translatable("incoming.style.open").withStyle(s -> s.withColor(ChatFormatting.WHITE)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/" + COMMAND))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("incoming.style.open.about"))));
        mc.gui.getChat().addMessage(Component.translatable("incoming.style.ask", open).withStyle(ChatFormatting.GRAY));
    }

    /** The click's way: chat can only run a command, and this one never leaves the client. */
    public static void command(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal(COMMAND).executes(c -> {
            // after the chat's own screen has closed
            Minecraft.getInstance().tell(() -> SettingsScreen.style(ModList.get().getModContainerById(Incoming.MOD_ID).orElseThrow()));
            return 1;
        }));
    }

    /** When it is time, in ticks; no Minecraft, for tests. */
    static final class Wait {
        /** From the flash, and of quiet after the last scene: its wave has gone by and the ears have come back to themselves. */
        static final int AFTER = 1200, QUIET = 400;
        private int since = -1, quiet;

        boolean begun() { return since >= 0; }

        void reset() {
            since = -1;
            quiet = 0;
        }

        /** @param scene a flash's scene goes on; {@code seen}: it was seen; {@code free}: nothing covers the chat */
        boolean tick(boolean scene, boolean seen, boolean free) {
            if (since < 0 && !seen) return false;
            since++;
            quiet = scene ? 0 : quiet + 1;
            return free && since >= AFTER && quiet >= QUIET;
        }
    }
}
