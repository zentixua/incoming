package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.entity.DebrisEntity;
import ua.zentix.incoming.entity.WreckPart;
import ua.zentix.incoming.strike.StrikeRules;

import java.util.Locale;
import java.util.concurrent.atomic.AtomicLongArray;

/**
 * Tick cost of kept wrecks at rest ({@code INCOMING_SCENARIO=wreck-rest}): 60 weapon parts (Shahed-136, cruise missile and
 * Lancet pieces, as a raid leaves them) dropped onto a 12 × 10 stone pad in view, then {@value #MEASURE} ticks of measurement once
 * they all lie. The time inside {@code DebrisEntity.tick} is summed from {@code EntityTickEvent.Pre} to {@code Post} per thread
 * (server and client) and logged as ms per second of wall time ({@code SCENARIO wreckrest}), with the count of wrecks and of
 * resting ones. Raid scale is {@code INCOMING_WRECKS} (default 60).
 */
final class WreckRest {
    private static final int SETUP = 40, SPAWN = 200, SETTLE = 300, MEASURE = 1200;

    /** Client ticks; only the client thread touches it (lambdas for the server get a copy). */
    private int tick;
    private volatile BlockPos pad;
    /** Set on the client thread, read by the server thread's {@link #onPost}. */
    private volatile long measureFrom = -1;
    /** Index 0 server thread, 1 client thread: each thread writes only its own {@code pre} slot. */
    private final long[] pre = new long[2];
    /** Summed by each side's thread, read and reset by the client thread: atomic, the server thread writes slot 0. */
    private final AtomicLongArray nanos = new AtomicLongArray(2), total = new AtomicLongArray(2), ticked = new AtomicLongArray(2);
    /** Client thread only. */
    private final long[] secStart = new long[2], allStart = new long[2];

    WreckRest() {
        Incoming.LOG.info("SCENARIO wreckrest start epoch={}", System.currentTimeMillis());
        NeoForge.EVENT_BUS.addListener(this::onClientTick);
        NeoForge.EVENT_BUS.addListener(this::onPre);
        NeoForge.EVENT_BUS.addListener(this::onPost);
    }

    private boolean measuring() {
        return measureFrom >= 0;
    }

    private void onPre(EntityTickEvent.Pre e) {
        if (e.getEntity() instanceof DebrisEntity) pre[e.getEntity().level().isClientSide ? 1 : 0] = System.nanoTime();
    }

    private void onPost(EntityTickEvent.Post e) {
        if (!(e.getEntity() instanceof DebrisEntity) || !measuring()) return;
        int side = e.getEntity().level().isClientSide ? 1 : 0;
        long d = System.nanoTime() - pre[side];
        nanos.addAndGet(side, d);
        total.addAndGet(side, d);
        ticked.incrementAndGet(side);
    }

    private void onClientTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        MinecraftServer server = mc.getSingleplayerServer();
        if (mc.player == null || mc.level == null || server == null) return;
        tick++;
        if (tick == SETUP) {
            mc.options.hideGui = true;
            cmd("gamemode creative");
            cmd("time set 6000");
            cmd("weather clear");
            cmd("gamerule doDaylightCycle false");
            cmd("gamerule doMobSpawning false");
            server.execute(() -> build(server.overworld(), mc.player.blockPosition()));
        }
        if (tick == SPAWN && pad != null) {
            BlockPos p = pad;
            cmd(String.format(Locale.ROOT, "tp @s %.1f %.1f %.1f facing %.1f %.1f %.1f", p.getX() + 6.5, p.getY() + 8.0, p.getZ() - 10.0,
                    p.getX() + 6.5, p.getY() + 1.0, p.getZ() + 5.5));
            server.execute(() -> spawn(server.overworld(), p));
        }
        if (tick == SETTLE) {
            long now = System.nanoTime();
            for (int s = 0; s < 2; s++) {
                secStart[s] = allStart[s] = now;
                nanos.set(s, 0);
                total.set(s, 0);
                ticked.set(s, 0);
            }
            measureFrom = tick;
            int from = tick;
            server.execute(() -> Incoming.LOG.info("SCENARIO wreckrest measure from tick {} {}", from, census(server.overworld())));
        }
        if (measuring() && (tick - measureFrom) % 20 == 0 && tick > measureFrom) {
            long now = System.nanoTime();
            server.execute(() -> Incoming.LOG.info("SCENARIO wreckrest {}", census(server.overworld())));
            Incoming.LOG.info(String.format(Locale.ROOT, "SCENARIO wreckrest sec tick=%d server_ms_s=%.2f client_ms_s=%.2f server_ticks=%d client_ticks=%d",
                    tick, nanos.getAndSet(0, 0) / 1e6 / ((now - secStart[0]) / 1e9), nanos.getAndSet(1, 0) / 1e6 / ((now - secStart[1]) / 1e9),
                    ticked.getAndSet(0, 0), ticked.getAndSet(1, 0)));
            secStart[0] = secStart[1] = now;
        }
        if (measuring() && tick == measureFrom + MEASURE) {
            double wall = (System.nanoTime() - allStart[0]) / 1e9;
            Incoming.LOG.info(String.format(Locale.ROOT, "SCENARIO wreckrest total wall=%.1fs server_ms_s=%.2f client_ms_s=%.2f client_wrecks=%d",
                    wall, total.get(0) / 1e6 / wall, total.get(1) / 1e6 / wall, clientWrecks(mc)));
            Incoming.LOG.info("SCENARIO done");
            mc.stop();
        }
    }

    private static int clientWrecks(Minecraft mc) {
        int n = 0;
        for (var en : mc.level.entitiesForRendering()) if (en instanceof DebrisEntity) n++;
        return n;
    }

    private static String census(ServerLevel level) {
        int all = 0, lying = 0, resting = 0;
        for (var en : level.getAllEntities()) {
            if (!(en instanceof DebrisEntity d)) continue;
            all++;
            if (d.lying()) lying++;
            if (resting(d)) resting++;
        }
        return "wrecks=" + all + " lying=" + lying + " resting=" + resting;
    }

    /** By reflection: the same scenario measures a build without wreck sleep (no wreck counts as resting there). */
    private static boolean resting(DebrisEntity d) {
        try {
            return (boolean) DebrisEntity.class.getMethod("resting").invoke(d);
        } catch (ReflectiveOperationException ex) {
            return false;
        }
    }

    private static void cmd(String c) {
        Minecraft.getInstance().player.connection.sendCommand(c);
        Incoming.LOG.info("SCENARIO /{}", c);
    }

    /** A 12 × 10 stone pad on the ground 12 blocks north of the player, cleared 6 blocks up. */
    private void build(ServerLevel level, BlockPos player) {
        int x0 = player.getX() - 6, z0 = player.getZ() - 22;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + 6, z0 + 5);
        for (int x = 0; x < 12; x++) {
            for (int z = 0; z < 10; z++) {
                level.setBlock(new BlockPos(x0 + x, y - 1, z0 + z), Blocks.STONE.defaultBlockState(), 2);
                for (int dy = 0; dy < 6; dy++) level.setBlock(new BlockPos(x0 + x, y + dy, z0 + z), Blocks.AIR.defaultBlockState(), 2);
            }
        }
        pad = new BlockPos(x0, y, z0);
        Incoming.LOG.info("SCENARIO wreckrest pad {}", pad);
    }

    private static void spawn(ServerLevel level, BlockPos pad) {
        int n = Integer.parseInt(System.getenv().getOrDefault("INCOMING_WRECKS", "60"));
        WreckPart[] parts = {WreckPart.DRONE_BODY, WreckPart.DRONE_PROP, WreckPart.DRONE_BOOSTER, WreckPart.MISSILE_BODY,
                WreckPart.MISSILE_WING_L, WreckPart.MISSILE_WING_R, WreckPart.MISSILE_INTAKE, WreckPart.MISSILE_BOOSTER,
                WreckPart.LOITER_BODY, WreckPart.LOITER_WINGS, WreckPart.LOITER_PROP};
        java.util.Random r = new java.util.Random(5);
        for (int i = 0; i < n; i++) {
            // anywhere on the pad, so boxes straddle block edges as wrecks in a raid do
            Vec3 at = new Vec3(pad.getX() + 0.5 + r.nextDouble() * 11, pad.getY() + 3, pad.getZ() + 0.5 + r.nextDouble() * 9);
            level.addFreshEntity(DebrisEntity.wreck(level, at, parts[i % parts.length], 0, new Vec3(0, -0.2, 0)).under(StrikeRules.ALL, null));
        }
        Incoming.LOG.info("SCENARIO wreckrest spawned {} wrecks", n);
    }
}
