package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.destruction.client.DestructionClient;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.hud.ClientFlights;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Multiplayer (tools/mp_scenario.sh): dedicated server and two clients. {@code mp-a} (Alpha, operator) hits the player
 * Bravo and the point while the shells are flying - leaves and enters again; {@code mp-b} (Bravo, target) comes out in the middle approaching
 *  and returning. It is checked that the server and clients are experiencing this: the shells on the departed target go to the last
 *  point, the owner, after returning, sees his flights again, there are no errors in the logs.
 *  {@code mp-house-a}, {@code mp-house-b} ({@code tools/mp_scenario.sh house}): a cruise missile brings down a section of a block of flats
 *  while both look on; Bravo leaves in the middle of the fall and comes back. What each has in the place of the house when all lies
 *  still must be what the server sends to one who enters anew ({@code SCENARIO mp house}, the same number everywhere).
 *  Time - client tick from the start (also goes to the menu), steps - according to the connection state.
 */
final class MultiplayerScenario {
    private static final String ADDRESS = "127.0.0.1:" + System.getProperty("incoming.mp.port", "25599");

    private final boolean attacker;
    private int tick;
    private int joinedAt = -1;
    private int rejoins;
    private int leftAt = -1;
    private int lastConnect = -1000;
    private boolean fired;
    /** Bravo: tick (from the input) when Alpha appears in the list of players. */
    private int alphaSeen = -1;

    private final boolean house;
    /** Ticks since the fall was seen; -1: none yet. */
    private int falling = -1;
    private int ordered = -1;
    /** Blocks the house had at its fullest. */
    private int most;

    /** {@code burst}: the client comes back so many s after a burst; 0: no burst. */
    private final int burst;
    /** When the burst was ordered, ms. */
    private long flash;
    private String sky = "";

    /** A hundred TNT go off beside Alpha, and Bravo hears and sees them from {@link #OFF} blocks. */
    private final boolean depot;
    private static final int[] OFF = {1000, 2000, 5000};
    /** Ticks for one depot: the sound needs 300 to the farthest. */
    private static final int EACH = 460;

    MultiplayerScenario(boolean attacker, boolean house, boolean depot, int burst) {
        this.depot = depot;
        this.burst = burst;
        if (burst > 0) NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> sky());
        this.attacker = attacker;
        this.house = house;
        NeoForge.EVENT_BUS.addListener(this::onTick);
    }

    private void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        tick++;
        boolean inGame = mc.player != null && mc.level != null;
        if (!inGame) {
            joinedAt = -1;
            // a player is in the menu for a while: the engine meets its programs there
            if (burst > 0 && leftAt < 0 && tick < 1000) return;
            // the server might not be up yet, and after logging out, wait for a pause and log in again
            boolean away = leftAt >= 0 && (burst > 0 ? System.currentTimeMillis() - flash < burst * 1000L : tick - leftAt < (house ? 10 : 200));
            if (!away && mc.screen != null && !(mc.screen instanceof ConnectScreen) && ((house || burst > 0) && leftAt >= 0 || tick - lastConnect > 200)) connect(mc);
            if (tick > 12_000) finish(mc, "didn't login to the server");
            return;
        }
        if (joinedAt < 0) {
            joinedAt = tick;
            alphaSeen = -1;
            Incoming.LOG.info("SCENARIO mp joined as {} (rejoins {})", mc.player.getGameProfile().getName(), rejoins);
        }
        int t = tick - joinedAt;
        if (t % 20 == 0 && !ClientFlights.all().isEmpty()) logFlights();
        // a returning player is a late joiner: the server resends the clouds of strikes that burst while it was away (time rule 10)
        if (rejoins > 0 && t % 200 == 0 && t <= 800) Incoming.LOG.info("SCENARIO mp late clouds at {} t: {}", t, ua.zentix.incoming.client.far.FarBlasts.describe());
        if (burst > 0) burstStep(mc, t);
        else if (depot) depotStep(mc, t);
        else if (house) houseStep(mc, t);
        else if (attacker) attackerStep(mc, t);
        else targetStep(mc, t);
    }

    /** Alpha: waits for Bravo, hits him and a point nearby, leaves in the middle of the approach, returns and survives to the end. */
    private void attackerStep(Minecraft mc, int t) {
        if (!fired && t >= 100 && mc.getConnection().getPlayerInfo("Bravo") != null) {
            fired = true;
            cmd(mc, "gamemode creative");
            cmd(mc, "incoming salvo drone 3 0 Bravo");
            cmd(mc, "incoming salvo missile 3 0 Bravo");
            cmd(mc, String.format(Locale.ROOT, "incoming salvo rocket 6 10 at %.1f %.1f %.1f", mc.player.getX() + 60, mc.player.getY(), mc.player.getZ()));
            leftAt = -1;
        }
        if (fired && rejoins == 0 && t == 260) leave(mc);
        if (rejoins == 1 && t == 1200) finish(mc, "done");
    }

    /** Bravo: enters, waits for Alpha, leaves while shells are flying towards him (Alpha hits through 5 s after entering), returns. */
    private void targetStep(Minecraft mc, int t) {
        if (alphaSeen < 0 && mc.getConnection().getPlayerInfo("Alpha") != null) alphaSeen = t;
        if (rejoins == 0 && alphaSeen >= 0 && t == alphaSeen + 240) leave(mc);
        if (rejoins == 1 && t == 1000) finish(mc, "done");
    }

    private void depotStep(Minecraft mc, int t) {
        // sound goes by the client's ticks, and one without a card loses many
        ua.zentix.base.api.Trace.write("mp.tick", null, t, 0, "");
        boolean both = mc.getConnection().getPlayerInfo(attacker ? "Bravo" : "Alpha") != null;
        if (!attacker) {
            if (both) alphaSeen = t;
            else if (alphaSeen >= 0) finish(mc, "done");
            return;
        }
        if (ordered < 0 && both && t >= 100) {
            ordered = t;
            for (String c : new String[]{"gamemode spectator @a", "time set noon", "gamerule doDaylightCycle false", "tp Alpha 0 -40 90 180 10"}) cmd(mc, c);
        }
        if (ordered < 0) return;
        // one alone first: a processor makes the smoke's programs at the first blast, and the client stands for seconds
        if (t == ordered + 10) cmd(mc, "tp Bravo " + OFF[0] + " -40 0 90 0");
        if (t == ordered + 60) cmd(mc, "summon tnt 0 -60 0 {fuse:20}");
        int of = Math.floorDiv(t - ordered - EACH, EACH), at = Math.floorMod(t - ordered, EACH);
        if (of < 0) return;
        if (of >= OFF.length) finish(mc, "done");
        else if (at == 10) cmd(mc, "tp Bravo " + OFF[of] + " -40 0 90 0");
        else if (at == 110) {
            Incoming.LOG.info("SCENARIO mp depot, {} blocks from Bravo", OFF[of]);
            var dice = new java.util.Random(of);
            for (int i = 0; i < 100; i++) cmd(mc, "summon tnt " + (dice.nextInt(24) - 12) + " -60 " + (dice.nextInt(24) - 12) + " {fuse:" + (20 + dice.nextInt(30)) + "}");
        }
    }

    private void burstStep(Minecraft mc, int t) {
        if (rejoins == 0 && t == 60) for (String c : new String[]{"gamemode spectator @a", "time set noon", "gamerule doDaylightCycle false", "tp @a 0 -58 2500 180 -12"}) cmd(mc, c);
        if (rejoins == 0 && t == 120) {
            cmd(mc, "incoming nuke now at 0 -60 0 15 air");
            flash = System.currentTimeMillis();
        }
        if (rejoins == 0 && t == 130) leave(mc);
        if (rejoins > 0 && System.currentTimeMillis() - flash > (burst + 60) * 1000L) finish(mc, "done");
    }

    /** What is in the sky where the burst is, each time it changes: the screen before the world, the ball and the cloud, tenths. */
    private void sky() {
        Minecraft mc = Minecraft.getInstance();
        if (rejoins == 0 || mc.level == null) return;
        String now = ua.zentix.incoming.client.nuclear.BurstProbe.sky() + ", screen " + (mc.screen == null ? "none" : mc.screen.getClass().getSimpleName());
        if (now.equals(sky)) return;
        sky = now;
        Incoming.LOG.info("SCENARIO mp burst {} s after the flash: {}", String.format(java.util.Locale.ROOT, "%.2f", (System.currentTimeMillis() - flash) / 1000.), now);
    }

    /** First air over the flat world's ground, and the house from there. */
    private static final int Y = -60, W = 33, D = 13, FLOORS = 9;

    private void houseStep(Minecraft mc, int t) {
        if (ordered < 0 && attacker && t >= 100 && mc.getConnection().getPlayerInfo("Bravo") != null) {
            ordered = t;
            cmd(mc, "gamemode spectator @a");
            cmd(mc, "gamerule doMobSpawning false");
            cmd(mc, "tp @a 16 -45 60 180 5");
        }
        // `t` starts anew when a client enters again: the house is built once
        if (rejoins == 0 && ordered >= 0 && t == ordered + 100) build(mc);
        if (rejoins == 0 && ordered >= 0 && t == ordered + 200) {
            house(mc, "built");
            // always at the same place, low in the front: a missile that flew came in high as often as low, and a high hit has nothing over it to fall
            cmd(mc, String.format(Locale.ROOT, "incomingtest hit missile 26.5 %d %d 26.5 %d %d", Y + 34, D + 40, Y, D - 3));
            // a client on a CPU draws a frame in a second: the fall lasts long enough for one to leave in the middle of it
            cmd(mc, "tick rate 8");
        }
        int pieces = DestructionClient.shown().pieces;
        // a slow client may get the whole fall between two of its frames: then only the blocks tell
        if (falling < 0 && t % 40 == 0) {
            int seen = house(mc, null);
            most = Math.max(most, seen);
            if (seen < most) falling = 0;
        }
        if (falling < 0 && pieces > 0) falling = 0;
        else if (falling >= 0) falling++;
        if (attacker && falling == 300) cmd(mc, "tick rate 20");
        if (falling >= 0 && falling < 400 && falling % 20 == 0) Incoming.LOG.info("SCENARIO mp pieces {} at {} of the fall", pieces, falling);
        if (!attacker && rejoins == 0 && falling >= 0 && (pieces > 0 || falling == 200)) {
            Incoming.LOG.info("SCENARIO mp left with {} pieces in the air", pieces);
            leave(mc);
        }
        if (falling == 1200) {
            house(mc, "after the fall");
            leave(mc);
        }
        if (falling == 1400) {
            house(mc, "entered anew");
            finish(mc, "done");
        }
        if (alphaSeen < 0 && mc.getConnection().getPlayerInfo("Alpha") != null) alphaSeen = t;
        if (alphaSeen >= 0 && t == alphaSeen + 2400 && falling < 0) finish(mc, "no fall was seen");
    }

    /** A part of the house: a box of one block, corners included. */
    private interface Part { void at(int x, int y, int z, int x2, int y2, int z2, Block block); }

    private static void design(Part part) {
        for (int s = 0; s < FLOORS; s++) {
            int y = Y + 4 * s;
            for (int z : new int[]{0, D - 1}) part.at(0, y, z, W - 1, y + 2, z, Blocks.BRICKS);
            for (int x = 0; x < W; x += 8) {
                part.at(x, y, 0, x, y + 2, D - 1, Blocks.BRICKS);
                if (x > 0 && x < W - 1) part.at(x, y, D / 2, x, y + 2, D / 2, Blocks.AIR);
            }
            part.at(0, y + 3, 0, W - 1, y + 3, D - 1, Blocks.SMOOTH_STONE);
        }
    }

    private static void build(Minecraft mc) {
        design((x, y, z, x2, y2, z2, block) -> cmd(mc, "fill " + x + " " + y + " " + z + " " + x2 + " " + y2 + " " + z2 + " " + BuiltInRegistries.BLOCK.getKey(block)));
    }

    /** From here on the missile's blast takes no block: it reaches three storeys. */
    private static final int OVER = Y + 4 * 3;
    /** Where the house stands and round it. */
    private static final BoundingBox ROUND = new BoundingBox(-40, Y - 3, -40, W + 40, Y + 40, D + 40);

    /** What this client has there. {@code when}: told in the log, with what became of the house, which {@code tools/mp_scenario.sh} judges. */
    private static int house(Minecraft mc, @org.jetbrains.annotations.Nullable String when) {
        int solid = 0;
        long hash = 0;
        for (BlockPos p : BlockPos.betweenClosed(ROUND.minX(), ROUND.minY(), ROUND.minZ(), ROUND.maxX(), ROUND.maxY(), ROUND.maxZ())) {
            var state = mc.level.getBlockState(p);
            if (state.isAir()) continue;
            solid++;
            hash = hash * 31 + p.asLong() * 17 + state.toString().hashCode();
        }
        if (when != null) Incoming.LOG.info("SCENARIO mp house {}: {} blocks, {}, {}", when, solid, Long.toHexString(hash), Remains.of(mc.level, ROUND, plan(), OVER));
        return solid;
    }

    private static Map<BlockPos, Block> plan() {
        Map<BlockPos, Block> plan = new HashMap<>();
        design((x, y, z, x2, y2, z2, block) -> BlockPos.betweenClosed(x, y, z, x2, y2, z2).forEach(p -> plan.put(p.immutable(), block)));
        plan.values().removeIf(b -> b == Blocks.AIR);
        return plan;
    }

    private void connect(Minecraft mc) {
        lastConnect = tick;
        if (leftAt >= 0) {
            rejoins++;
            leftAt = -1;
        }
        Incoming.LOG.info("SCENARIO mp connect {}", ADDRESS);
        ConnectScreen.startConnecting(new TitleScreen(), mc, ServerAddress.parseString(ADDRESS),
                new ServerData("incoming-mp", ADDRESS, ServerData.Type.OTHER), false, null);
    }

    private void leave(Minecraft mc) {
        Incoming.LOG.info("SCENARIO mp leave, flights {}", ClientFlights.all().size());
        leftAt = tick;
        mc.level.disconnect();
        mc.disconnect(new TitleScreen());
    }

    private void finish(Minecraft mc, String why) {
        Incoming.LOG.info("SCENARIO mp {}", why);
        Incoming.LOG.info("SCENARIO done");
        mc.stop();
    }

    private static void cmd(Minecraft mc, String c) {
        mc.player.connection.sendCommand(c);
        Incoming.LOG.info("SCENARIO /{}", c);
    }

    private static void logFlights() {
        StringBuilder sb = new StringBuilder();
        for (var f : ClientFlights.all()) {
            sb.append(' ').append(f.weapon().name()).append('#').append(f.number).append(' ').append(f.phase().name())
                    .append(f.targetLost() ? " lost" : "").append(" →").append(f.targetLabel() == null ? "point" : f.targetLabel().getString());
        }
        Incoming.LOG.info("SCENARIO mp flights{}", sb);
    }
}
