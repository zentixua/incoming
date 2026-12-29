package ua.zentix.lab;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.registration.NetworkRegistry;
import ua.zentix.base.Base;
import ua.zentix.base.inside.Grains;
import ua.zentix.blast.run.Takeover;
import ua.zentix.destruction.DestructionMod;
import ua.zentix.destruction.api.Destruction;

/**
 * A city as people build one, and dynamite under its tallest house: {@code LAB_CITY=<blocks of TNT> ./gradlew runPartsServer} prints what every house lost,
 * what fell of itself and what the ticks took, then stops. Round a tower of thirty storeys stand houses of four to fifteen, five blocks away and farther;
 * the roofs and the streets between the houses are of concrete powder with nothing under it, as map makers leave it. {@code LAB_CELLAR=true}:
 * instead of those streets one slab over one cellar joins the whole city, and the TNT lies in it; {@code LAB_HEAPS}: in how many heaps, six blocks apart. Two players stand in the street, or nobody would be told of anything.
 */
@Mod(Base.ID)
public final class City {
    private static final int TNT = Integer.getInteger("lab.city", 0), HEAPS = Math.max(1, Integer.getInteger("lab.heaps", 1));
    private static final boolean CELLAR = Boolean.getBoolean("lab.cellar");
    /** Blocks from the middle to the edge, and between the houses' middles. */
    private static final int HALF = 135, STEP = 27, LASTS = 1800;
    private static final int KEEP = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private record Home(int x, int z, int wide, int storeys, String of) {
        int gap() {
            int dx = Math.max(0, Math.abs(x) - wide / 2 - 9), dz = Math.max(0, Math.abs(z) - wide / 2 - 9);
            return (int) Math.round(Math.hypot(dx, dz));
        }
    }

    private static final List<EmbeddedChannel> WIRES = new ArrayList<>();
    private final List<Home> homes = new ArrayList<>();
    private final double[] ms = new double[400 + LASTS];
    private int[] stood;
    /** Grains that began to fall in this tick, and how many fell by the game's own rule, which goes on from each to its neighbours. */
    private final List<FallingBlockEntity> fresh = new ArrayList<>();
    private int tick, from, grains, wild, most, items;
    private long began;
    private BlockPos o;

    public City() {
        if (TNT == 0) return;
        org.apache.logging.log4j.core.config.Configurator.setLevel(DestructionMod.LOG.getName(), org.apache.logging.log4j.Level.DEBUG);
        new Takeover(Base.id("lab_city"), x -> true).register(NeoForge.EVENT_BUS);
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> began = System.nanoTime());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (ServerTickEvent.Post e) -> after(e.getServer().overworld()));
        NeoForge.EVENT_BUS.addListener((EntityJoinLevelEvent e) -> {
            if (from > 0 && e.getEntity() instanceof FallingBlockEntity g) {
                grains++;
                fresh.add(g);
            }
        });
    }

    private void set(ServerLevel l, int x, int y, int z, Block b) {
        l.setBlock(o.offset(x, y, z), b.defaultBlockState(), KEEP);
    }

    private void build(ServerLevel l) {
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) {
            if (CELLAR) {
                set(l, x, -6, z, Blocks.SMOOTH_STONE);
                for (int y = -5; y < 0; y++) set(l, x, y, z, Math.floorMod(x, 6) == 0 && Math.floorMod(z, 6) == 0 ? Blocks.SMOOTH_STONE : Blocks.AIR);
                set(l, x, 0, z, Blocks.SMOOTH_STONE);
                continue;
            }
            // streets of powder over a hollow one block deep
            set(l, x, -2, z, Blocks.DIRT);
            set(l, x, -1, z, Blocks.AIR);
            set(l, x, 0, z, Blocks.BLACK_CONCRETE_POWDER);
        }
        homes.add(new Home(0, 0, 19, 30, "gray concrete"));
        for (int i = -4; i <= 4; i++) for (int k = -4; k <= 4; k++) if (i != 0 || k != 0) {
            int n = Math.floorMod(i * 31 + k * 17, 12);
            homes.add(new Home(i * STEP, k * STEP, 13, 4 + n, n % 3 == 0 ? "bricks" : n % 3 == 1 ? "gray concrete" : "glass front"));
        }
        for (Home h : homes) house(l, h);
        // the game lets powder fall as it is laid: a map's has stood for years
        l.getBlockTicks().clearArea(new BoundingBox(-HALF, l.getMinBuildHeight(), -HALF, HALF, l.getMaxBuildHeight(), HALF));
    }

    private void house(ServerLevel l, Home h) {
        Block wall = h.of.equals("bricks") ? Blocks.BRICKS : Blocks.GRAY_CONCRETE;
        boolean front = h.of.equals("glass front");
        int r = h.wide / 2;
        for (int i = -r; i <= r; i++) for (int k = -r; k <= r; k++) {
            boolean out = Math.abs(i) == r || Math.abs(k) == r, post = (i + r) % 6 == 0 && (k + r) % 6 == 0, across = (i + r) % 6 == 0 && k != 0;
            // walls go down to the cellar's floor, with ways through
            if (!CELLAR) set(l, h.x + i, -1, h.z + k, Blocks.SMOOTH_STONE);
            else if (out && (i + k & 3) != 0) for (int y = -5; y < 0; y++) set(l, h.x + i, y, h.z + k, wall);
            set(l, h.x + i, 0, h.z + k, Blocks.SMOOTH_STONE);
            for (int s = 0; s < h.storeys; s++) {
                for (int y = 1; y <= 3; y++) {
                    boolean door = s == 0 && y < 3 && k == -r && i == 1, window = out && !post && (front || y == 2 && (i + k & 3) > 1);
                    if (!door && (out || post || !front && across)) set(l, h.x + i, 4 * s + y, h.z + k, window ? Blocks.GLASS : wall);
                }
                set(l, h.x + i, 4 * s + 4, h.z + k, Blocks.SMOOTH_STONE);
            }
        }
        // a roof of powder on a rim, over a loft, with a light in it and a carpet on it
        int top = 4 * h.storeys + 5;
        for (int i = -r; i <= r; i++) for (int k = -r; k <= r; k++) {
            if (Math.abs(i) == r || Math.abs(k) == r) set(l, h.x + i, top, h.z + k, wall);
            else {
                set(l, h.x + i, top, h.z + k, i == 0 && Math.abs(k) < 3 ? Blocks.GLASS : Blocks.BLACK_CONCRETE_POWDER);
                if ((i + k & 7) == 1 && i != 0) set(l, h.x + i, top + 1, h.z + k, Blocks.GRAY_CARPET);
            }
        }
    }

    /** Heaps on the ground floor, or in the cellar, as strips three wide. */
    private void light(ServerLevel l) {
        int side = (int) Math.ceil(Math.sqrt(HEAPS)), left = TNT, floor = CELLAR ? -5 : 1;
        BlockPos first = null;
        for (int n = 0; n < HEAPS; n++) {
            int cx = (n % side) * 6 - 3 * (side - 1), cz = (n / side) * 6 - 3 * (side - 1), here = left / (HEAPS - n);
            left -= here;
            for (int i = 0; i < here; i++) {
                BlockPos p = o.offset(cx + i % 5 - 2, floor + i / 25 % 3, cz + i / 5 % 5 - 2);
                if (i >= 75) p = o.offset(cx + i % 13 - 6, floor + (i - 75) / 169, cz + (i - 75) / 13 % 13 - 6);
                l.setBlock(p, Blocks.TNT.defaultBlockState(), KEEP);
                if (first == null) first = p;
            }
        }
        PrimedTnt t = new PrimedTnt(l, first.getX() + .5, first.getY() + 1, first.getZ() + .5, null);
        t.setFuse(1);
        l.addFreshEntity(t);
    }

    private int[] blocks(ServerLevel l) {
        int[] n = new int[homes.size()];
        for (int i = 0; i < n.length; i++) {
            Home h = homes.get(i);
            int r = h.wide / 2;
            for (BlockPos p : BlockPos.betweenClosed(o.offset(h.x - r, 1, h.z - r), o.offset(h.x + r, 4 * h.storeys + 5, h.z + r))) {
                BlockState s = l.getBlockState(p);
                if (!s.isAir() && !s.is(Blocks.GLASS)) n[i]++;
            }
        }
        return n;
    }

    private static void player(ServerLevel l, BlockPos at, int n) {
        GameProfile who = new GameProfile(new UUID(7, n), "lab" + n);
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        WIRES.add(new EmbeddedChannel(c));
        NetworkRegistry.configureMockConnection(c);
        ServerPlayer p = new ServerPlayer(l.getServer(), l, who, ClientInformation.createDefault());
        l.getServer().getPlayerList().placeNewPlayer(c, p, CommonListenerCookie.createInitial(who, false));
        p.setGameMode(GameType.SPECTATOR);
        p.teleportTo(at.getX() + .5, at.getY(), at.getZ() + .5);
    }

    private void after(ServerLevel l) {
        ms[tick] = (System.nanoTime() - began) / 1e6;
        tick++;
        for (FallingBlockEntity g : fresh) if (!Grains.ours(g)) {
            if (wild++ < 5) System.out.println("CITY a grain falls by the game's own rule at " + g.getStartPos().subtract(o).toShortString() + ", tick " + (tick - from));
        }
        fresh.clear();
        // nobody reads what the players are sent
        for (EmbeddedChannel w : WIRES) w.releaseOutbound();
        if (tick == 20) {
            o = new BlockPos(0, l.getMinBuildHeight() + (CELLAR ? 10 : 5), 0);
            for (int x = -HALF - 40 >> 4; x <= HALF + 40 >> 4; x++) for (int z = -HALF - 40 >> 4; z <= HALF + 40 >> 4; z++) {
                l.setChunkForced(x, z, true);
                l.getChunk(x, z);
            }
            build(l);
            for (int n = 0; n < 2; n++) player(l, o.offset(-40, 30, 40 + 8 * n), n);
        }
        if (tick == 300) {
            stood = blocks(l);
            from = tick;
            light(l);
        }
        if (from == 0) return;
        int falling = l.getEntities(EntityType.FALLING_BLOCK, e -> true).size();
        most = Math.max(most, falling);
        if (tick % 100 == 0) items = Math.max(items, l.getEntities(EntityType.ITEM, e -> true).stream().mapToInt(e -> 1).sum());
        if (tick < ms.length && (tick < from + 200 || Destruction.falls(l, o, 200) || falling > 0)) return;
        print(l);
        if (jdk.jfr.FlightRecorder.isInitialized()) jdk.jfr.FlightRecorder.getFlightRecorder().getRecordings().forEach(jdk.jfr.Recording::stop);
        Runtime.getRuntime().halt(0);
    }

    private void print(ServerLevel l) {
        int[] now = blocks(l);
        for (int i = 0; i < now.length; i++) {
            Home h = homes.get(i);
            if (stood[i] - now[i] > stood[i] / 50) System.out.printf("CITY house at %d %d, %s, %d storeys, %d blocks from the tower: lost %d of %d (%d%%)%n", h.x, h.z, h.of, h.storeys, h.gap(), stood[i] - now[i], stood[i], 100 * (stood[i] - now[i]) / stood[i]);
        }
        int far = 0;
        for (int x = -HALF; x <= HALF; x++) for (int z = -HALF; z <= HALF; z++) if (Math.max(Math.abs(x), Math.abs(z)) > 70 && l.getBlockState(o.offset(x, 0, z)).isAir()) far++;
        double[] run = Arrays.copyOfRange(ms, from, tick), rest = Arrays.copyOfRange(ms, from - 60, from);
        double worst = 0, sum = 0;
        for (int i = 0; i < run.length; i++) {
            sum += run[i] - (i >= 200 ? run[i - 200] : 0);
            if (i >= 199) worst = Math.max(worst, sum / 200);
        }
        StringBuilder slow = new StringBuilder();
        for (int i = 0; i < run.length; i++) if (run[i] > 100) slow.append(String.format(" %d:%.0f", i, run[i]));
        System.out.println("CITY ticks over 100 ms, number:ms" + slow);
        Arrays.sort(run);
        System.out.printf("CITY %d TNT in %d heaps %s: %.1f s; tick %.1f ms on average, %.1f in the worst 10 s, 95%% %.1f, worst %.0f; at rest %.1f; %d grain blocks fell of themselves, %d of them by the game's own rule, %d at once, streets beyond 70 blocks lost %d; %d item entities at most%n", TNT, HEAPS, CELLAR ? "in the common cellar" : "on the ground", run.length / 20.,
                Arrays.stream(run).average().orElse(0), worst, run[run.length * 95 / 100], run[run.length - 1], Arrays.stream(rest).average().orElse(0), grains, wild, most, far, items);
        System.out.flush();
    }
}
