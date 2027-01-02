package ua.zentix.world;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import ua.zentix.destruction.law.Doors;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;

/**
 * {@code /why [place]}, for operators: why the block there fell or broke, by {@link Laws#why}. Without a place: the nearest to where one looks of which anything is known, for what fell has left air. The library has no command until a
 * mod asks for it ({@link WorldLaws#command}).
 */
final class Why {
    /** Blocks about the place looked at: a hole in a wall is looked through at what is behind it. */
    private static final int ABOUT = 3;

    private Why() {}

    static void register(RegisterCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("why").requires(Why::may)
                .executes(c -> looks(c.getSource()))
                .then(Commands.argument("place", BlockPosArgument.blockPos()).executes(Why::place)));
    }

    /** As the library's other commands: operators, the console, and the host of an opened world. */
    private static boolean may(CommandSourceStack s) {
        return s.hasPermission(2) || s.getEntity() instanceof ServerPlayer p && p.server.isSingleplayerOwner(p.getGameProfile());
    }

    private static int place(CommandContext<CommandSourceStack> c) throws CommandSyntaxException {
        CommandSourceStack s = c.getSource();
        return says(s, List.of(BlockPosArgument.getLoadedBlockPos(c, "place")));
    }

    private static int looks(CommandSourceStack s) throws CommandSyntaxException {
        Entity who = s.getEntityOrException();
        Vec3 eye = who.getEyePosition(), way = who.getViewVector(1);
        // along the look, for what one means is mostly a hole by now
        double far = who.pick(64, 1, false).getLocation().distanceTo(eye);
        List<BlockPos> at = new ArrayList<>();
        for (double d = 0; d <= far + .1; d += .25) {
            BlockPos p = BlockPos.containing(eye.add(way.scale(d)));
            if (at.isEmpty() || !at.getLast().equals(p)) at.add(p);
        }
        List<BlockPos> line = List.copyOf(at.reversed());
        at = new ArrayList<>(line);
        BlockPos end = line.getFirst();
        List<BlockPos> about = new ArrayList<>();
        for (BlockPos p : BlockPos.withinManhattan(end, ABOUT, ABOUT, ABOUT)) about.add(p.immutable());
        at.addAll(about);
        return says(s, at);
    }

    /** The first of these places of which anything is known. */
    private static int says(CommandSourceStack s, List<BlockPos> places) {
        ServerLevel level = s.getLevel();
        Laws laws = LawsOf.level(level);
        if (laws == null) {
            s.sendFailure(Component.translatable("zentix_effects.why.off"));
            return 0;
        }
        for (BlockPos p : places) {
            List<News> all = laws.why(LawsOf.spot(level, p));
            if (all.isEmpty()) continue;
            for (News n : all) s.sendSuccess(() -> line(level, p, n), false);
            return all.size();
        }
        s.sendFailure(Component.translatable("zentix_effects.why.nothing"));
        return 0;
    }

    /** Whose, what bore on it, what it could bear. */
    static Component line(ServerLevel level, BlockPos p, News n) {
        String how = n.what().equals("struck") ? "struck" : n.text("why").replace(' ', '_');
        MutableComponent c = Component.translatable("zentix_effects.why." + how, p.getX(), p.getY(), p.getZ()).withStyle(ChatFormatting.YELLOW);
        if (n.get("push") > 0) c.append(" ").append(Component.translatable("zentix_effects.why.bore", number(n.get("push")), n.get("pressure") > 0 ? number(n.get("pressure") / 1000) : "?", number(n.get("bears") / 1000)).withStyle(ChatFormatting.WHITE));
        if (!n.text("substance").isEmpty()) c.append(" ").append(Component.translatable("zentix_effects.why.charge", number(n.get("kg") > 0 ? n.get("kg") : n.get("heat") / Doors.TNT), n.text("substance"), number(n.get("away"))).withStyle(ChatFormatting.WHITE));
        ServerPlayer who = n.cause().player() == null ? null : level.getServer().getPlayerList().getPlayer(n.cause().player());
        return c.append(" ").append(Component.translatable("zentix_effects.why.whose", n.cause().mod(), who == null ? "-" : who.getScoreboardName()).withStyle(ChatFormatting.GRAY));
    }

    private static String number(double v) {
        return v >= 100 ? String.format(Locale.ROOT, "%.0f", v) : v >= 1 ? String.format(Locale.ROOT, "%.1f", v) : String.format(Locale.ROOT, "%.2f", v);
    }
}
