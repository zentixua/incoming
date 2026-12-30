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
        if (alpha) alpha();
        else {
            if (System.getenv("INCOMING_GATE") == null) at(45, this::leave);
            for (int t = 80; t <= 170; t += 30) shot(t);
            at(180, this::finish);
        }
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
        most = Math.max(most, DestructionClient.shown().pieces);
        if (start == 0 && mc.getConnection().getPlayerInfo(alpha ? "Bravo" : "Alpha") != null) start = now + 3000;
        if (start != 0 && next < steps.size() && (now - start) / 1000. >= steps.get(next).at) steps.get(next++).run.run();
    }
}
