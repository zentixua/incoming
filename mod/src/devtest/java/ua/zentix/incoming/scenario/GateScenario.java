package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.destruction.client.DestructionClient;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.screen.MapScreen;
import ua.zentix.incoming.client.screen.SettingsScreen;

import java.util.ArrayList;
import java.util.List;

/** The gate's run of main on a dedicated server: strike, raid of 30, a house under TNT, map and settings, 15 kt, leaving and entering. Steps by the wall clock, for a client on the processor is slow. */
final class GateScenario {
    private record Step(double at, Runnable run) {}

    private static final String ADDRESS = "127.0.0.1:" + System.getProperty("incoming.mp.port", "25599");
    private final boolean alpha;
    private final List<Step> steps = new ArrayList<>();
    private int next, most, enters, menu;
    private long start, connected, back;
    private boolean in;

    GateScenario(boolean alpha) {
        this.alpha = alpha;
        if ("far".equals(System.getenv("INCOMING_GATE"))) far();
        else if ("build".equals(System.getenv("INCOMING_GATE"))) built();
        else if (alpha) alpha();
        else {
            if (System.getenv("INCOMING_GATE") == null) at(45, this::leave);
            for (int t = 80; t <= 170; t += 30) shot(t);
            at(180, this::finish);
        }
        steps.sort(java.util.Comparator.comparingDouble(Step::at));
        NeoForge.EVENT_BUS.addListener(this::tick);
    }

    private void alpha() {
        if ("nuke".equals(System.getenv("INCOMING_GATE"))) {
            cmd(0, "gamerule doDaylightCycle false", "time set noon", "gamemode spectator @a", "tp @a 16 -30 1500 180 -8");
            cmd(20, "incoming nuke now at 16 -60 -600 15 ground");
            for (int t = 30; t <= 180; t += 15) shot(t);
            at(185, this::finish);
            return;
        }
        cmd(0, "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "time set noon", "gamemode spectator @a", "tp @a 16 -44 62 180 8");
        at(3, () -> {
            for (int s = 0; s < 9; s++) {
                int y = -60 + 4 * s;
                for (int z : new int[]{0, 12}) fill(0, y, z, 32, y + 2, z, "bricks");
                for (int x = 0; x < 33; x += 8) fill(x, y, 0, x, y + 2, 12, "bricks");
                fill(0, y + 3, 0, 32, y + 3, 12, "smooth_stone");
            }
            for (int x = -80; x < -30; x += 14) { fill(x, -60, 0, x + 8, -55, 8, "oak_planks hollow"); }
        });
        cmd(8, "incoming salvo missile 1 0 at 70 -60 -20", "incoming salvo drone 30 40 at 60 -60 -70");
        shot(9);
        at(10, () -> { for (int x = 1; x < 32; x += 8) fill(x, -60, 5, x + 6, -59, 7, "tnt"); send("summon tnt 4 -58 6 {fuse:10}"); });
        for (int t : new int[]{13, 17, 23, 30, 40}) shot(t);
        at(48, () -> screen(new MapScreen()));
        shot(50);
        shot(55);
        at(56, () -> ModList.get().getModContainerById(Incoming.MOD_ID).ifPresent(c -> screen(new SettingsScreen(c, null))));
        shot(59);
        at(60, () -> screen(null));
        for (int t : new int[]{65, 75, 85, 95, 105}) shot(t);
        cmd(108, "incoming nuke now at 16 -60 -600 15 ground");
        for (int t : new int[]{109, 111, 114, 120, 128, 136}) shot(t);
        at(138, this::leave);
        for (int t : new int[]{152, 160, 172}) shot(t);
        at(176, this::finish);
    }

    private static final String[] KINDS = {"stone", "granite", "diorite", "andesite", "oak_planks", "birch_planks", "glowstone", "sea_lantern", "sand", "gravel", "gold_block", "iron_block", "white_wool", "red_wool", "blue_wool",
            "green_wool", "bookshelf", "obsidian", "ice", "netherrack", "clay", "pumpkin", "melon", "hay_block", "nether_bricks", "quartz_block", "prismarine", "purpur_block", "terracotta", "packed_ice"};

    private void tower() {
        for (int s = 0; s < 9; s++) {
            int y = -60 + 4 * s;
            for (int z : new int[]{0, 12}) fill(0, y, z, 32, y + 2, z, "bricks");
            for (int x = 0; x < 33; x += 8) fill(x, y, 0, x, y + 2, 12, "bricks");
            fill(0, y + 3, 0, 32, y + 3, 12, "smooth_stone");
        }
    }
    private void blow() { for (int x = 1; x < 32; x += 8) fill(x, -60, 5, x + 6, -59, 7, "tnt"); send("summon tnt 4 -58 6 {fuse:10}"); }

    /** A tower falls, blocks of 30 kinds come into its place while it goes, both players build there, leave, come back; then it falls again beside 15 kt. */
    private void built() {
        int cx = alpha ? 8 : 24;
        if (alpha) {
            cmd(0, "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule randomTickSpeed 0", "time set noon", "gamemode spectator @a", "tp @a 16 -44 62 180 8");
            at(3, this::tower);
            at(10, this::blow);
            for (int i = 0; i < KINDS.length; i++) { int k = i; at(11 + .5 * i, () -> send("setblock " + (1 + k) + " " + (-58 + k) + " 3 " + KINDS[k])); }
            at(40, () -> { fill(6, -41, 4, 10, -41, 8, "glass"); fill(22, -41, 4, 26, -41, 8, "glass"); });
            cmd(42, "gamemode creative @a", "tp Alpha 8.5 -40 6.5 180 20", "tp Bravo 24.5 -40 6.5 180 20");
        }
        for (int t : new int[]{12, 14, 17, 23, 32}) shot(t);
        for (int i = 0; i < 24; i++) {
            int c = i < 12 ? i : i + 1, x = cx - 2 + c % 5, z = 4 + c / 5; String kind = KINDS[alpha ? i : KINDS.length - 1 - i];
            at(50 + .6 * i, () -> place(new net.minecraft.core.BlockPos(x, -41, z), kind));
        }
        shot(66);
        at(68, () -> state("built"));
        if (alpha) cmd(69, "gamemode spectator @a", "tp @a 16 -44 62 180 8");
        shot(74);
        at(76, () -> state("seen from afar"));
        at(alpha ? 78 : 82, this::leave);
        shot(110);
        at(112, () -> state("entered anew"));
        if (alpha) { at(118, this::tower); at(126, this::blow); cmd(127, "incoming nuke now at 16 -60 -600 15 ground"); }
        for (int t : new int[]{128, 130, 133, 138, 145, 155}) shot(t);
        at(160, () -> state("after 15 kt, early"));
        at(175, () -> state("after 15 kt"));
        at(alpha ? 178 : 180, this::leave);
        at(215, () -> state("entered anew after 15 kt"));
        shot(216);
        at(alpha ? 220 : 218, this::finish);
    }

    // ---- a town, one player near it and one 2 km off who dies, leaves and comes back, after a burst without a flight and after one with it ----

    /** The far picture of this client by chunk, the highest block: it stands in for Voxy, which no machine without a card can run ({@link LinePlayer}). */
    private static final java.util.Map<Long, int[]> PICTURE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger GOT = new java.util.concurrent.atomic.AtomicInteger();

    private static Object world(net.minecraft.world.level.Level level) { return level; }
    private static boolean ingest(Object world, net.minecraft.world.level.chunk.LevelChunkSection blocks, int x, int y, int z, net.minecraft.world.level.chunk.DataLayer block, net.minecraft.world.level.chunk.DataLayer sky) {
        GOT.incrementAndGet();
        int[] tops = PICTURE.computeIfAbsent(net.minecraft.world.level.ChunkPos.asLong(x, z), c -> new int[24]);
        int top = 0;
        if (!blocks.hasOnlyAir()) for (int h = 15; h >= 0 && top == 0; h--) for (int i = 0; i < 256; i++) if (!blocks.getBlockState(i & 15, h, i >> 4).isAir()) { top = h + 1; break; }
        if (y + 4 >= 0 && y + 4 < tops.length) tops[y + 4] = top;
        return true;
    }
    private static void stand(String field, Object with) { net.neoforged.fml.util.ObfuscationReflectionHelper.setPrivateValue(ua.zentix.incoming.client.VoxyIngest.class, null, with, field); }

    private void voxy() {
        try {
            var lookup = java.lang.invoke.MethodHandles.lookup();
            stand("worldOf", lookup.findStatic(GateScenario.class, "world", java.lang.invoke.MethodType.methodType(Object.class, net.minecraft.world.level.Level.class)));
            stand("rawIngest", lookup.findStatic(GateScenario.class, "ingest", java.lang.invoke.MethodType.methodType(boolean.class, Object.class, net.minecraft.world.level.chunk.LevelChunkSection.class, int.class, int.class, int.class,
                    net.minecraft.world.level.chunk.DataLayer.class, net.minecraft.world.level.chunk.DataLayer.class)));
            stand("instanceOf", java.lang.invoke.MethodHandles.constant(Object.class, GOT));
            stand("ingestService", java.lang.invoke.MethodHandles.identity(Object.class));
            stand("taskCount", java.lang.invoke.MethodHandles.dropArguments(java.lang.invoke.MethodHandles.constant(int.class, 0), 0, Object.class));
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ChunkEvent.Load e) -> {
            if (e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk c && c.getLevel().isClientSide) for (int i = 0; i < c.getSectionsCount(); i++) ingest(c, c.getSection(i), c.getPos().x, c.getMinSection() + i, c.getPos().z, null, null);
        });
    }

    /** Houses of the town that stand in this client's far picture, and what it has in its world of the town. */
    private void town(String when) {
        int known = 0, stand = 0, here = 0;
        for (int i = 0; i < 8; i++) for (int k = 0; k < 8; k++) {
            int[] t = PICTURE.get(net.minecraft.world.level.ChunkPos.asLong(i, k));
            if (Minecraft.getInstance().level.getChunkSource().hasChunk(i, k)) here++;
            if (t == null) continue;
            known++;
            int top = Integer.MIN_VALUE;
            for (int y = t.length - 1; y >= 0; y--) if (t[y] > 0) { top = (y - 4) * 16 + t[y]; break; }
            if (top >= -50) stand++;
        }
        Incoming.LOG.info("SCENARIO gate far {}: of 64 houses known {}, standing in the far picture {}; chunks of the town here {}; sections got {}", when, known, stand, here, GOT.get());
    }

    private void far() {
        boolean old = System.getenv("INCOMING_GATE_WORLD") != null;
        voxy();
        if (alpha) {
            cmd(0, "gamerule doMobSpawning false", "gamerule doDaylightCycle false", "gamerule randomTickSpeed 0", "gamerule doImmediateRespawn true", "time set noon", "gamemode spectator @a", "tp @a 64 -30 64 180 20");
            if (!old) for (int i = 0; i < 64; i++) { int x = 16 * (i % 8) + 3, z = 16 * (i / 8) + 3; at(6 + .1 * i, () -> { fill(x, -60, z, x + 9, -49, z + 9, "bricks hollow"); }); }
            // away and back: the far picture takes the houses as the chunks come
            cmd(14, "tp @a 1400 -30 64 180 20");
            cmd(20, "tp @a 64 -30 64 180 20");
            cmd(33, "tp Alpha 64 -30 560 180 10", "gamemode creative Bravo", "tp Bravo 2100 -60 64", "spawnpoint Bravo 2100 -60 64");
            cmd(45, "incoming nuke now at 64 -60 -300 15 ground");
            cmd(50, "kill Bravo");
            cmd(125, "incoming nuke at 64 -60 420 15 ground");
            cmd(132, "kill Bravo");
            cmd(232, "gamemode spectator @a", "tp @a 64 -20 120 180 45");
        } else { at(58, this::leave); at(140, this::leave); }
        at(31, () -> { town("before"); place0("before"); });
        for (int t : new int[]{44, 52, 75, 95, 120, 160, 190, 215, 230}) at(t, () -> town("at " + t));
        for (int t : new int[]{31, 44, 47, 52, 95, 160, 215}) shot(t);
        at(245, () -> { town("both in the town"); place0("both in the town"); });
        // light that only came late is gone by now, a dark spot is not
        for (int t : new int[]{255, 265, 280}) { at(t, () -> place0("in the town at " + t)); shot(t + 1); }
        at(alpha ? 284 : 287, this::leave);
        at(311, () -> { town("entered anew"); place0("entered anew"); });
        shot(312);
        at(alpha ? 318 : 316, this::finish);
    }

    private void place0(String when) { var mc = Minecraft.getInstance(); state(when, 0, 0, 127, 127); }

    private void place(net.minecraft.core.BlockPos on, String kind) {
        Minecraft mc = Minecraft.getInstance(); var inv = mc.player.getInventory();
        var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(kind)));
        inv.setItem(inv.selected, stack);
        mc.gameMode.handleCreativeModeItemAdd(stack, 36 + inv.selected);
        var how = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(on).add(0, .5, 0), net.minecraft.core.Direction.UP, on, false));
        if (!how.consumesAction()) Incoming.LOG.info("SCENARIO gate not placed {} on {}: {}", kind, on, how);
    }

    /** What this client has in the place of the tower: blocks, kinds, light, and places under the open sky that are dark. */
    private void state(String when) { state(when, -30, -25, 62, 37); }
    private void state(String when, int x0, int z0, int x1, int z1) {
        var level = Minecraft.getInstance().level; int n = 0, dark = 0; long hash = 0, light = 0; var at = new StringBuilder(); var kinds = new java.util.HashSet<net.minecraft.world.level.block.Block>();
        for (var p : net.minecraft.core.BlockPos.betweenClosed(x0, -62, z0, x1, -15, z1)) {
            var b = level.getBlockState(p);
            int sky = level.getBrightness(net.minecraft.world.level.LightLayer.SKY, p), lamp = level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p);
            if (!b.isAir()) { n++; kinds.add(b.getBlock()); hash = hash * 31 + p.asLong() * 17 + b.toString().hashCode(); }
            light = light * 31 + sky * 16 + lamp;
            if (b.isAir() && sky < 15 && p.getY() >= level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, p.getX(), p.getZ()) && dark++ < 30) at.append(' ').append(p.toShortString().replace(" ", "")).append('=').append(sky);
        }
        Incoming.LOG.info("SCENARIO gate state {}: {} blocks {} kinds {} light {} dark under the sky {}{}", when, n, kinds.size(), Long.toHexString(hash), Long.toHexString(light), dark, at);
    }

    private void at(double t, Runnable r) { steps.add(new Step(t, r)); }
    private void cmd(double t, String... c) { at(t, () -> { for (String s : c) send(s); }); }
    private void fill(int x, int y, int z, int x2, int y2, int z2, String b) { Minecraft.getInstance().player.connection.sendCommand("fill " + x + " " + y + " " + z + " " + x2 + " " + y2 + " " + z2 + " " + b); }
    private void send(String c) { Minecraft.getInstance().player.connection.sendCommand(c); Incoming.LOG.info("SCENARIO /{}", c); }
    private void screen(net.minecraft.client.gui.screens.Screen s) { Minecraft.getInstance().setScreen(s); Incoming.LOG.info("SCENARIO gate screen {}", s == null ? "none" : s.getClass().getSimpleName()); }
    private void shot(double t) {
        at(t, () -> {
            Minecraft mc = Minecraft.getInstance();
            Screenshot.grab(mc.gameDirectory, String.format(java.util.Locale.ROOT, "t%03.0f.png", t), mc.getMainRenderTarget(), m -> {});
            Incoming.LOG.info("SCENARIO gate shot {} fps {} flights {} pieces {} (most {}) blasts {} sky {}", (int) t, mc.getFps(), ClientFlights.all().size(), DestructionClient.shown().pieces, most,
                    ua.zentix.incoming.client.far.FarBlasts.describe(), ua.zentix.incoming.client.nuclear.BurstProbe.sky());
        });
    }

    private void leave() {
        Minecraft mc = Minecraft.getInstance();
        Incoming.LOG.info("SCENARIO gate leave");
        back = System.currentTimeMillis() + 8000;
        mc.level.disconnect();
        mc.disconnect(new TitleScreen());
    }

    private void finish() { Incoming.LOG.info("SCENARIO gate done, most pieces {}, enters {}", most, enters); Minecraft.getInstance().stop(); }

    private void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        long now = System.currentTimeMillis();
        if (mc.player == null || mc.level == null) {
            in = false;
            // a player is in the menu for a while: the smoke engine meets its programs there
            if (enters == 0 && ++menu < ("nuke".equals(System.getenv("INCOMING_GATE")) && alpha ? 1000 : 200)) return;
            if (now < back || mc.screen == null || mc.screen instanceof ConnectScreen || now - connected < 15_000 || next >= steps.size()) return;
            connected = now;
            ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(ADDRESS), new ServerData("gate", ADDRESS, ServerData.Type.OTHER), false, null);
            return;
        }
        if (!in) {
            in = true;
            enters++;
            Incoming.LOG.info("SCENARIO mp joined as {} ({})", mc.player.getGameProfile().getName(), enters);
        }
        if (mc.player.isDeadOrDying()) { if (mc.player.deathTime % 20 == 0) Incoming.LOG.info("SCENARIO gate dead, asks to stand up"); mc.player.respawn(); }
        most = Math.max(most, DestructionClient.shown().pieces);
        if (start == 0 && mc.getConnection().getPlayerInfo(alpha ? "Bravo" : "Alpha") != null) start = now + 3000;
        if (start != 0 && next < steps.size() && (now - start) / 1000. >= steps.get(next).at) steps.get(next++).run.run();
    }
}
