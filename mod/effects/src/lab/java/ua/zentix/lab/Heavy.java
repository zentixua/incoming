package ua.zentix.lab;

import com.mojang.authlib.GameProfile;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.ChannelPromise;
import io.netty.channel.embedded.EmbeddedChannel;
import io.netty.util.ReferenceCountUtil;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.base.Base;
import ua.zentix.base.api.WorkBudget;
import ua.zentix.blast.run.Takeover;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;

/**
 * What a huge fall costs a dedicated server while it goes on and while its items lie: {@code LAB_HEAVY=<scene> ./gradlew runPartsServer}. Lived-in houses of
 * {@link #house} are blown up by the game's own explosions along two sides of the ground floor, two players walk near. {@code corner}: a house of 25 by 25 by 40;
 * {@code tower}: some 70 000 blocks; {@code five}: five houses at once; {@code city}: five towers at once, some 400 000 blocks; {@code cottage}: one TNT at a small wooden house, what a player's own demolition gives.
 * {@code LAB_AFTER}: seconds it goes on once the last piece lies, 300 without it. Prints ticks, items by whoever dropped them, entities and memory.
 */
@Mod(Base.ID)
public final class Heavy {
    private static final String SCENE = System.getProperty("lab.heavy", "");
    private static final int AFTER = Integer.getInteger("lab.after", 300) * 20, READY = 400, FAR = 110;

    private record Plan(int x, int z, int storeys) {}

    private final Plan plan = switch (SCENE) {
        case "corner" -> new Plan(25, 25, 10);
        case "tower" -> new Plan(37, 37, 21);
        case "five" -> new Plan(29, 29, 18);
        case "city" -> new Plan(37, 37, 25);
        default -> new Plan(9, 7, 1);
    };
    private final int houses = SCENE.equals("five") || SCENE.equals("city") ? 5 : 1;
    private final List<ServerPlayer> players = new ArrayList<>();
    private final List<Double> ms = new ArrayList<>();
    private final Map<String, int[]> dropped = new TreeMap<>();
    private long began, over, second, blew, gcBefore;
    private int tick, ended, inSecond, slow, items, entities, falling, chest;
    private long memory;

    public Heavy() {
        if (SCENE.isEmpty()) return;
        org.apache.logging.log4j.core.config.Configurator.setLevel(DestructionMod.LOG.getName(), org.apache.logging.log4j.Level.DEBUG);
        new Takeover(Base.id("lab_heavy"), x -> true).register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> {
            began = System.nanoTime();
            act(e.getServer().overworld());
        });
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (tick < READY || e.getLevel().isClientSide || !(e.getEntity() instanceof ItemEntity || e.getEntity() instanceof FallingBlockEntity)) return;
            int[] n = dropped.computeIfAbsent(who(e.getEntity()), k -> new int[2]);
            n[0]++;
            n[1] += e.getEntity() instanceof ItemEntity i ? i.getItem().getCount() : 1;
        });
    }

    /** The code that let it into the world: the frames that are neither the game's way of adding it nor ours of counting. */
    private static String who(Entity e) {
        List<String> all = StackWalker.getInstance().walk(s -> s.limit(40).map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName()).collect(Collectors.toList()));
        String kind = e instanceof ItemEntity ? "item " : "falling block ";
        for (String by : new String[]{"Wreck.spill", "Wreck.drop", "FallingBlockEntity.tick", "BlockWriter.exploded", "BlockWriter.wake", "BlockWriter.set", "ServerLevel.tickBlock"}) if (all.contains(by)) return kind + by;
        return kind + all.stream().filter(f -> !f.startsWith("Heavy") && !f.contains("vent") && !f.startsWith("ServerLevel") && !f.startsWith("Level.") && !f.startsWith("Persistent")).findFirst().orElse("?");
    }

    private BlockPos place(ServerLevel l, int i) {
        return new BlockPos(i % 3 * FAR, l.getMinBuildHeight() + 4, i / 3 * FAR);
    }

    // ---- the house ----

    private static void set(ServerLevel l, BlockPos o, int x, int y, int z, BlockState s) {
        l.setBlock(o.offset(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** One storey of a house as people build and furnish them: concrete floors, brick fronts with glass, partitions, carpets, powder underfoot, signs, lamps, chests. */
    static void house(ServerLevel l, BlockPos o, int w, int d, int s) {
        int y = s * 4;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean side = x == 0 || z == 0 || x == w - 1 || z == d - 1, wall = x % 6 == 0 && z % 6 != 3 || z % 6 == 0 && x % 6 != 3;
            int n = (x * 31 + z * 17 + s * 7) % 100, room = (x / 6 * 5 + z / 6 * 3 + s) % 4;
            if (side || wall) for (int k = 0; k < 3; k++)
                set(l, o, x, y + k, z, (side ? k > 0 && (x + z) % 6 > 1 ? Blocks.GLASS : x % 6 == 0 && z % 6 == 0 ? Blocks.GRAY_CONCRETE : Blocks.BRICKS : Blocks.WHITE_CONCRETE).defaultBlockState());
            else {
                boolean by = x % 6 == 1 && z % 6 != 3;
                if (room == 0) set(l, o, x, y, z, Blocks.SAND.defaultBlockState());
                else if (room == 1 || n < 20) set(l, o, x, y, z, Blocks.RED_CARPET.defaultBlockState());
                else if (n < 26) set(l, o, x, y, z, Blocks.OAK_STAIRS.defaultBlockState());
                else if (n < 30) set(l, o, x, y, z, Blocks.BOOKSHELF.defaultBlockState());
                else if (n < 32) set(l, o, x, y, z, Blocks.POTTED_FERN.defaultBlockState());
                else if (n < 33) {
                    set(l, o, x, y, z, Blocks.CHEST.defaultBlockState());
                    if (l.getBlockEntity(o.offset(x, y, z)) instanceof ChestBlockEntity c) c.setItem(0, new ItemStack(Items.DIAMOND, 5));
                }
                if (by && n % 3 == 0) set(l, o, x, y + 1, z, Blocks.OAK_WALL_SIGN.defaultBlockState().setValue(WallSignBlock.FACING, Direction.EAST));
                if (by && n % 3 == 1) set(l, o, x, y + 1, z, Blocks.WALL_TORCH.defaultBlockState().setValue(WallTorchBlock.FACING, Direction.EAST));
                if (x % 6 == 3 && z % 6 == 3) set(l, o, x, y + 2, z, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
            set(l, o, x, y + 3, z, (x % 6 == 0 || z % 6 == 0 ? Blocks.GRAY_CONCRETE : Blocks.LIGHT_GRAY_CONCRETE).defaultBlockState());
            // powder a builder has laid on the roof and never wetted
            if (s % 5 == 4 && !side && room == 3 && !wall && n != 32) set(l, o, x, y, z, Blocks.WHITE_CONCRETE_POWDER.defaultBlockState());
        }
    }

    // ---- players ----

    /** Somebody the server believes to be there: he is told everything, and his client answers. */
    private static ServerPlayer join(ServerLevel l, String name, BlockPos at) {
        MinecraftServer server = l.getServer();
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(new GameProfile(UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name), false);
        ServerPlayer p = new ServerPlayer(server, l, cookie.gameProfile(), cookie.clientInformation());
        Connection line = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(new ChannelOutboundHandlerAdapter() {
            @Override
            public void write(ChannelHandlerContext c, Object packet, ChannelPromise done) {
                ReferenceCountUtil.release(packet);
                done.setSuccess();
            }
        }, line);
        NetworkRegistry.configureMockConnection(line);
        server.getPlayerList().placeNewPlayer(line, p, cookie);
        p.setGameMode(GameType.CREATIVE);
        p.teleportTo(at.getX(), at.getY(), at.getZ());
        return p;
    }

    /** As a packet of his movement does it, each tick. */
    private void walk(ServerLevel l) {
        for (int i = 0; i < players.size(); i++) {
            ServerPlayer p = players.get(i);
            p.connection.chunkSender.onChunkBatchReceivedByClient(64);
            double a = tick * .02;
            BlockPos o = place(l, 0);
            p.absMoveTo(o.getX() - 30 + 8 * Math.cos(a), o.getY(), o.getZ() + i * (plan.z + 25) - 10 + 8 * Math.sin(a), p.getYRot(), 0);
            l.getChunkSource().move(p);
        }
    }

    // ---- the run ----

    private void act(ServerLevel l) {
        if (tick >= 20 && tick < 20 + houses) for (int x = -7; x <= 9; x++) for (int z = -7; z <= 9; z++) {
            BlockPos o = place(l, tick - 20);
            l.setChunkForced((o.getX() >> 4) + x, (o.getZ() >> 4) + z, true);
            l.getChunk((o.getX() >> 4) + x, (o.getZ() >> 4) + z);
        }
        int s = tick - 40;
        if (s >= 0 && s < plan.storeys) for (int i = 0; i < houses; i++) {
            if (SCENE.equals("cottage")) House.cottage(l, place(l, i));
            else house(l, place(l, i), plan.x, plan.z, s);
        }
        if (tick == 200) for (int i = 0; i < 2; i++) players.add(join(l, "lab_" + i, place(l, 0).offset(-30, 0, i * 20)));
        walk(l);
        if (tick < READY) return;
        if (tick == READY) {
            int n = 0;
            for (BlockPos p : BlockPos.betweenClosed(place(l, 0), place(l, 0).offset(plan.x, plan.storeys * 4 + 9, plan.z))) {
                if (!l.getBlockState(p).isAir()) n++;
            }
            chest = inChests(l);
            second = blew = System.nanoTime();
            System.out.println("HEAVY " + SCENE + ": " + houses + " of " + n + " blocks, " + chest + " diamonds in chests");
        }
        // along the west and the north side of the ground floor, one every other tick
        int t = tick - READY, k = t / 2 * 6 + 2;
        for (int i = 0; t % 2 == 0 && i < houses; i++) {
            BlockPos o = place(l, i);
            if (SCENE.equals("cottage")) {
                if (t == 0) l.explode(null, o.getX() + 4.5, o.getY() + .5, o.getZ() + 3.5, 4, Level.ExplosionInteraction.TNT);
                continue;
            }
            if (k < plan.z) l.explode(null, o.getX() + 3.5, o.getY() + 1, o.getZ() + k + .5, 12, Level.ExplosionInteraction.TNT);
            if (k < plan.x) l.explode(null, o.getX() + k + .5, o.getY() + 1, o.getZ() + 3.5, 12, Level.ExplosionInteraction.TNT);
        }
    }

    private static double spent(ServerLevel l, String lane) {
        return WorkBudget.spent(l.getServer(), Base.id(lane)).nanos() / 1e6;
    }

    private static long collected() {
        return ManagementFactory.getGarbageCollectorMXBeans().stream().mapToLong(b -> Math.max(0, b.getCollectionTime())).sum();
    }

    private void after(ServerLevel l) {
        double took = (System.nanoTime() - began) / 1e6;
        if (tick++ < READY) return;
        ms.add(took);
        long gc = collected(), own = WorkBudget.ownNanos(l.getServer().getTickCount());
        if (took > 50) System.out.printf("HEAVY tick %d: %.0f ms, before it %.0f ms from the last one's end; the lanes %.1f (blasts %.1f, falls %.1f, glass %.1f), memory collected %d ms%n", ms.size(), took, (began - over) / 1e6, own / 1e6, spent(l, "blast"), spent(l, "falls"), spent(l, "glass"), gc - gcBefore);
        gcBefore = gc;
        over = System.nanoTime();
        inSecond++;
        if (System.nanoTime() - second >= 1_000_000_000L) {
            if (inSecond < 19) slow++;
            inSecond = 0;
            second = System.nanoTime();
        }
        int on = ms.size();
        if (on % 20 == 0) count(l);
        if (on % 200 == 0) System.out.printf("HEAVY at %d: tick %.1f ms on average of the last 200, worst %.1f; %d items, %d entities%n", on, last(200).average().orElse(0), last(200).max().orElse(0), items, entities);
        boolean busy = false;
        for (int i = 0; i < houses; i++) busy |= Destruction.falls(l, place(l, i), 90);
        if (busy || on < 100) return;
        if (ended == 0) {
            ended = on;
            print(l, "while it falls", 0, on);
        }
        if (on - ended < AFTER) return;
        print(l, "after it", ended, on);
        System.out.flush();
        // halt leaves no time to write a recording asked for by LAB_JVM
        if (jdk.jfr.FlightRecorder.isInitialized()) jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings().forEach(jdk.jfr.Recording::stop);
        Runtime.getRuntime().halt(0);
    }

    private java.util.stream.DoubleStream last(int n) {
        return ms.subList(Math.max(0, ms.size() - n), ms.size()).stream().mapToDouble(d -> d);
    }

    private void count(ServerLevel l) {
        items = entities = 0;
        int f = 0;
        for (Entity e : l.getAllEntities()) {
            entities++;
            if (e instanceof ItemEntity) items++;
            if (e instanceof FallingBlockEntity) f++;
        }
        falling = Math.max(falling, f);
        memory = Math.max(memory, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory());
    }

    private int inChests(ServerLevel l) {
        int n = 0;
        for (int i = 0; i < houses; i++) for (BlockPos p : BlockPos.betweenClosed(place(l, i), place(l, i).offset(plan.x, plan.storeys * 4 + 9, plan.z))) if (l.getBlockEntity(p) instanceof ChestBlockEntity c) n += c.countItem(Items.DIAMOND);
        return n;
    }

    private void print(ServerLevel l, String when, int from, int to) {
        count(l);
        double[] run = ms.subList(from, to).stream().mapToDouble(d -> d).toArray();
        double sum = Arrays.stream(run).sum();
        long slowest = Arrays.stream(run).filter(m -> m > 50).count();
        Arrays.sort(run);
        int diamonds = 0, stacks = 0;
        for (Entity e : l.getAllEntities()) if (e instanceof ItemEntity i) {
            stacks += i.getItem().getCount();
            if (i.getItem().is(Items.DIAMOND)) diamonds += i.getItem().getCount();
        }
        int lie = diamonds;
        diamonds += inChests(l);
        System.out.printf("HEAVY %s %s: %d ticks, %.0f s since the blast; tick %.1f ms on average, median %.1f, 95%% %.1f, worst %.1f, %d over 50 ms, %d seconds under 20 TPS so far%n", SCENE, when, run.length, (System.nanoTime() - blew) / 1e9,
                sum / run.length, run[run.length / 2], run[run.length * 95 / 100], run[run.length - 1], slowest, slow);
        System.out.printf("HEAVY %s %s: %d items on the ground (%d in them), %d entities, %d falling blocks at most, %d MB at most, %d of %d diamonds there, %d of them on the ground%n", SCENE, when, items, stacks, entities, falling, memory >> 20, diamonds, chest, lie);
        dropped.forEach((k, n) -> System.out.println("HEAVY   " + k + ": " + n[0] + " entities, " + n[1] + " things"));
    }
}
