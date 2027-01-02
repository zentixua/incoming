package ua.zentix.incoming.exam;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import ua.zentix.destruction.api.Destruction;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.strike.StrikeWorld;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.CRC32;

/**
 * What players do by hand in an hour of play (tools/exam.py hour), off without {@code -Dincoming.exam.hands=true}: {@code /exam house <plan> <pos>} builds a house as it was planned and remembers it, {@code whole <pos>} whether it stands so, {@code hangs <from> <to>} what there is joined to nothing, {@code /exam mend <player>
 * <pos>} has a player clear what lies in it and put back block by block what is gone, {@code /exam dig <player> <from> <to>} mines, {@code /exam sleep <player> <pos>} lies down in a bed, {@code /exam light <player> <pos>}
 * strikes a flint, {@code /exam land <from> <to>} tells what stands there, as the client's word {@code land} does from its own side, {@code /exam busy <pos>} whether anything still falls.
 */
@Mod(Incoming.MOD_ID)
public final class Hands {
    private final Map<BlockPos, Map<BlockPos, BlockState>> houses = new HashMap<>();

    public Hands() {
        if (!Boolean.getBoolean("incoming.exam.hands")) return;
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("exam").requires(s -> s.hasPermission(2))
                .then(Commands.literal("house").then(Commands.argument("plan", StringArgumentType.word()).then(pos("at").executes(c -> say(c, house(c.getSource().getLevel(), StringArgumentType.getString(c, "plan"), at(c, "at")))))))
                .then(Commands.literal("mend").then(who().then(pos("at").then(Commands.argument("most", IntegerArgumentType.integer(1)).executes(c -> say(c, mend(EntityArgument.getPlayer(c, "who"), at(c, "at"), IntegerArgumentType.getInteger(c, "most"))))))))
                .then(Commands.literal("dig").then(who().then(pos("from").then(pos("to").executes(c -> say(c, dig(EntityArgument.getPlayer(c, "who"), at(c, "from"), at(c, "to"))))))))
                .then(Commands.literal("sleep").then(who().then(pos("at").executes(c -> {
                    ServerPlayer p = EntityArgument.getPlayer(c, "who");
                    return say(c, p.startSleepInBed(at(c, "at")).map(Object::toString, u -> "sleeps"));
                }))))
                .then(Commands.literal("light").then(who().then(pos("at").executes(c -> say(c, use(EntityArgument.getPlayer(c, "who"), new ItemStack(net.minecraft.world.item.Items.FLINT_AND_STEEL), at(c, "at")))))))
                .then(Commands.literal("land").then(pos("from").then(pos("to").executes(c -> say(c, land(c.getSource().getLevel(), at(c, "from"), at(c, "to")))))))
                .then(Commands.literal("hangs").then(pos("from").then(pos("to").executes(c -> say(c, hangs(c.getSource().getLevel(), at(c, "from"), at(c, "to")))))))
                .then(Commands.literal("whole").then(pos("at").executes(c -> say(c, whole(c.getSource().getLevel(), at(c, "at"))))))
                .then(Commands.literal("busy").then(pos("at").executes(c -> say(c, "busy=" + (!StrikeWorld.get(c.getSource().getLevel()).idle() || Destruction.falls(c.getSource().getLevel(), at(c, "at"), 200))))))));
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> pos(String name) {
        return Commands.argument(name, BlockPosArgument.blockPos());
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<CommandSourceStack, ?> who() {
        return Commands.argument("who", EntityArgument.player());
    }

    private static BlockPos at(CommandContext<CommandSourceStack> c, String name) {
        return BlockPosArgument.getBlockPos(c, name);
    }

    private static int say(CommandContext<CommandSourceStack> c, String what) {
        c.getSource().sendSuccess(() -> Component.literal(what), false);
        return 1;
    }

    private String house(ServerLevel l, String plan, BlockPos at) {
        int[] size = Plans.size(plan);
        // on a floor of its own, in air of its own
        for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, 0, -4), at.offset(size[0] + 3, size[1] + 3, size[2] + 3))) l.setBlock(p, Blocks.AIR.defaultBlockState(), Stage.KEEP);
        for (int y = 1; y < 5; y++) for (BlockPos p : BlockPos.betweenClosed(at.offset(-4, -y, -4), at.offset(size[0] + 3, -y, size[2] + 3))) l.setBlock(p, (y == 1 ? Blocks.GRASS_BLOCK : Blocks.STONE).defaultBlockState(), Stage.KEEP);
        Map<BlockPos, BlockState> house = new HashMap<>();
        for (BlockPos p : Plans.build(new Stage(l, at, Way.chosen()), plan, 0, 0, 0)) house.put(p, l.getBlockState(p));
        houses.put(at, house);
        return "built " + house.size();
    }

    /** Lowest first, by the hand of a player who stands beside it: what lies in the wrong place is broken, what is gone is placed. */
    private String mend(ServerPlayer p, BlockPos at, int most) {
        Map<BlockPos, BlockState> house = houses.get(at);
        if (house == null) return "no house there";
        ServerLevel l = p.serverLevel();
        int cleared = 0, placed = 0, refused = 0;
        for (BlockPos b : house.keySet().stream().sorted().toList()) {
            BlockState is = l.getBlockState(b), was = house.get(b);
            if (is.getBlock() == was.getBlock() || cleared + placed >= most) continue;
            if (!is.isAir()) {
                p.gameMode.destroyBlock(b);
                cleared++;
            }
            l.setBlockAndUpdate(b, was);
            if (l.getBlockState(b).getBlock() == was.getBlock()) placed++;
            else refused++;
        }
        return "cleared " + cleared + " placed " + placed + " refused " + refused;
    }

    private String whole(ServerLevel l, BlockPos at) {
        Map<BlockPos, BlockState> house = houses.get(at);
        if (house == null) return "no house there";
        var wrong = house.keySet().stream().filter(b -> l.getBlockState(b).getBlock() != house.get(b).getBlock()).sorted().toList();
        return wrong.size() + " of " + house.size() + " are others: " + wrong.stream().limit(5).map(b -> b.toShortString() + " " + l.getBlockState(b)).toList();
    }

    private static String hangs(ServerLevel l, BlockPos a, BlockPos b) {
        Land land = new Land(a, b.getX() - a.getX() + 1, b.getY() - a.getY() + 1, b.getZ() - a.getZ() + 1);
        land.read(l);
        var free = land.hanging(new java.util.BitSet());
        return free.cardinality() + " hang: " + free.stream().limit(5).mapToObj(i -> land.pos(i).toShortString() + " " + Land.state(land.ids[i]).getBlock()).toList();
    }

    private static String dig(ServerPlayer p, BlockPos from, BlockPos to) {
        int n = 0;
        for (BlockPos b : BlockPos.betweenClosed(from, to)) if (!p.serverLevel().getBlockState(b).isAir() && p.gameMode.destroyBlock(b.immutable())) n++;
        return "dug " + n;
    }

    private static String use(ServerPlayer p, ItemStack with, BlockPos on) {
        ItemStack held = p.getMainHandItem();
        p.setItemInHand(InteractionHand.MAIN_HAND, with);
        var r = p.gameMode.useItemOn(p, p.serverLevel(), with, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(on), Direction.UP, on, false));
        p.setItemInHand(InteractionHand.MAIN_HAND, held);
        return "used " + r;
    }

    /** One line that is the same on the server and on a client who sees the same. */
    public static String land(Level l, BlockPos a, BlockPos b) {
        CRC32 sum = new CRC32();
        Map<String, Integer> of = new TreeMap<>();
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(a, b)) {
            if (!l.isLoaded(p)) return "not loaded";
            BlockState s = l.getBlockState(p);
            String name = s.isAir() ? "" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            sum.update(name.hashCode() >>> 16);
            sum.update(name.hashCode());
            if (s.isAir()) continue;
            n++;
            of.merge(name, 1, Integer::sum);
        }
        return String.format(Locale.ROOT, "land %x of %d: ", sum.getValue(), n) + of.entrySet().stream().sorted((x, y) -> y.getValue() - x.getValue()).limit(6).map(e -> e.getKey() + "=" + e.getValue()).toList();
    }

}
