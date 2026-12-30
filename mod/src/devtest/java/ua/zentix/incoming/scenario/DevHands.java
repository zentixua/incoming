package ua.zentix.incoming.scenario;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.scene.view.FxViews;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;
import ua.zentix.scene.view.SceneDepth;

/**
 * The agent's hands in the standard dev client (tools/dev_client.sh): what a person does at the keyboard of a running
 * {@code runClient}. The headless display passes no keyboard or mouse input to the game (XTEST events never reach an
 * Xwayland window inside a nested KWin {@code --virtual}), so the keys come as files: each {@code <id>.cmd} in the folder of
 * {@code incoming.dev.inbox} holds one line, its answer goes to {@code <id>.done} ("ok …" or "error …"):
 * <ul>
 *   <li>{@code cmd <command>} — a chat command, as typed after "/", answered with what the game said ("error" for a refused one);</li>
 *   <li>{@code reload} — F3+T: resources and the mod's shaders, answered when the reload has finished;</li>
 *   <li>{@code shot <name>} — F2: the frame to {@code screenshots/<name>.png}, answered once the file is written;</li>
 *   <li>{@code hud on|off} — F1;</li>
 *   <li>{@code press <button text>} — a click on that button of the open screen (a one-time world warning); answered
 *       "ok none" once the player is in the world without such a screen;</li>
 *   <li>{@code hand <words>} — a player's hands and eyes: {@code key:<mapping>:down|up|tap}, {@code slot:1-9}, {@code look:<yaw>,<pitch>},
 *       {@code wheel:±n} (binoculars); {@code see} — the open screen's buttons and the line over the hotbar, in words;</li>
 *   <li>{@code join <address>} — a server;</li>
 *   <li>{@code replay <words>} — a Flashback recording ({@link DevReplay}); {@code land <x> <z> <r>} — what this client has there, in words two clients can compare; {@code falls} — whether something falls;
 *       {@code lod} — the far land's depth as the effects read it, at nine places of the frame;</li>
 *   <li>{@code ready} — answered once the player stands in the world with every section in view built, HUD hidden;</li>
 *   <li>{@code leave}, {@code open <save>} — save and quit to the title, and a world from there (answered as {@code ready});</li>
 *   <li>{@code fps now|flash <seconds> <warm s> <command>} — the command, then frames by second ({@link DevTake});</li>
 *   <li>{@code variants <age s> <s a way> <command>} — a nuclear burst held at that age, its light drawn in several ways ({@link DevVariants});</li>
 *   <li>{@code way <name>} — a nuclear ball's light drawn in that way from now on ({@code BallTimes.Way});</li>
 *   <li>{@code gap <way> <seconds> <name> <command>} — a whole burst drawn in one way, its frames in pieces without a gap ({@link DevGap});</li>
 *   <li>{@code film now|flash <seconds> <fps> <ticks/s> <command>} — the same as frames of a clip in {@code film/}.</li>
 * </ul>
 * Off unless the property is set (the {@code client} run sets it with {@code -PhotSwap}).
 */
@Mod(value = Incoming.MOD_ID, dist = Dist.CLIENT)
public final class DevHands {
    private final Path inbox;
    /** Waiting {@code press} lines with their first tick. */
    private final List<Object[]> presses = new ArrayList<>();
    /** {@code skip}: answer once the client has rebuilt the detonations at their new age (id, due tick, answer). */
    private final List<Object[]> skips = new ArrayList<>();
    private long tick;
    /** {@code ready}, {@code open}: who waits for the world, since when, and for how many ticks nothing was left to build. */
    private @Nullable String readyId, lod;
    private long readySince;
    private int settled;
    /** What the game said in the chat since the last {@code cmd}, and the {@code cmd} that waits for it: a refused command is an error. */
    private final List<String> said = new ArrayList<>();
    private @Nullable String cmdId;
    private long cmdDue;
    /** The running {@code fps} or {@code film}. */
    private volatile @Nullable DevTake take;

    public DevHands() {
        String dir = System.getProperty("incoming.dev.inbox");
        inbox = dir == null ? null : Path.of(dir);
        // -Dincoming.dev.smoke=true: the smoke log from the start, in any client with the scenario jar (a Flashback export too)
        if (Boolean.getBoolean("incoming.dev.smoke")) {
            smoke = true;
            if (inbox == null) NeoForge.EVENT_BUS.addListener(this::tick);
        }
        if (inbox == null) return;
        NeoForge.EVENT_BUS.addListener(this::tick);
        NeoForge.EVENT_BUS.addListener(this::opened);
        NeoForge.EVENT_BUS.addListener(this::frame);
        // the far land's depth is a frame's own
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, (net.neoforged.neoforge.client.event.RenderLevelStageEvent e) -> {
            if (lod == null || e.getStage() != net.neoforged.neoforge.client.event.RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
            String id = lod;
            lod = null;
            try {
                done(id, "ok " + DevReplay.lod());
            } catch (RuntimeException ex) {
                done(id, "error " + ex);
            }
        });
        NeoForge.EVENT_BUS.addListener((ClientChatReceivedEvent.System e) -> {
            if (e.isOverlay()) {
                Incoming.LOG.info("DEV overlay {}", e.getMessage().getString());
                return;
            }
            boolean refused = TextColor.fromLegacyFormat(ChatFormatting.RED).equals(e.getMessage().getStyle().getColor());
            said.add((refused ? "refused: " : "") + e.getMessage().getString());
            DevTake t = take;
            if (refused && t != null) t.refuse(e.getMessage().getString());
        });
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Pre e) -> serverTick(true));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> serverTick(false));
        Incoming.LOG.info("DEV hands: commands from {}", inbox);
    }

    /**
     * {@code watch on}: every frame's three upper pixels (1/8, 1/2, 7/8 of the width at 0.3 of the height from the top), a frame
     * where two of them jump by more than 40 of 255 logged: a whole-frame dropout of an effect against the sky moves them by
     * 60–150, the dust's own flicker by under 5. Three synchronous reads stall the GPU every frame: frame times under watch are
     * not the game's.
     */
    private boolean watch;
    /** {@code smoke on}: every smoke source's state twice a second ({@code DEV smoke}). */
    private boolean smoke;
    private final float[] lastLuma = new float[3];
    private long frames;
    private final java.nio.ByteBuffer px = org.lwjgl.BufferUtils.createByteBuffer(4);

    private void serverTick(boolean start) {
        DevTake t = take;
        if (t != null) t.serverTick(start);
    }

    /** A world is ready when the player is in it, no screen is over it and for two seconds no section in view waited to be built. */
    private void ready(Minecraft mc) {
        if (readyId == null) return;
        // vanilla's warning for a world with experimental settings
        if (mc.screen != null) press(mc, "I know what I'm doing!");
        boolean now = mc.player != null && mc.level != null && mc.screen == null && mc.getOverlay() == null
                && mc.level.getChunkSource().hasChunk(mc.player.chunkPosition().x, mc.player.chunkPosition().z)
                && mc.levelRenderer.hasRenderedAllSections();
        settled = now ? settled + 1 : 0;
        String result = settled >= 40 ? String.format(Locale.ROOT, "ok in the world, %.1f s", (System.nanoTime() - readySince) / 1e9)
                : System.nanoTime() - readySince > 900_000_000_000L ? "error no world within 900 s" : null;
        if (result == null) return;
        mc.options.hideGui = true;
        // the hands may command any world they open, one made without cheats too
        var server = mc.getSingleplayerServer();
        if (server != null) server.execute(() -> {
            server.getPlayerList().setAllowCommandsForAllPlayers(true);
            server.getPlayerList().getPlayers().forEach(server.getPlayerList()::sendPlayerPermissionLevel);
        });
        done(readyId, result);
        readyId = null;
    }

    private void awaitWorld(String id) {
        if (readyId != null) throw new IllegalStateException("already waiting for a world");
        readyId = id;
        readySince = System.nanoTime();
        settled = 0;
    }

    private void frame(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        DevTake t0 = take;
        if (t0 != null) {
            boolean over;
            try {
                over = t0.frame(mc);
            } catch (RuntimeException ex) {
                Incoming.LOG.error("DEV take failed", ex);
                t0.fail(ex);
                over = true;
            }
            if (over) take = null;
        }
        if (!watch) return;
        var t = mc.getMainRenderTarget();
        frames++;
        int read = org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER_BINDING);
        // into client memory: no pixel pack buffer bound (as SceneDepth reads)
        com.mojang.blaze3d.platform.GlStateManager._glBindBuffer(org.lwjgl.opengl.GL21.GL_PIXEL_PACK_BUFFER, 0);
        com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, t.frameBufferId);
        float[] l = new float[3];
        int jumps = 0;
        for (int i = 0; i < 3; i++) {
            px.clear();
            org.lwjgl.opengl.GL11.glReadPixels(t.width * (1 + 3 * i) / 8, t.height * 7 / 10, 1, 1, org.lwjgl.opengl.GL11.GL_RGBA,
                    org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE, px);
            l[i] = 0.2126f * (px.get(0) & 255) + 0.7152f * (px.get(1) & 255) + 0.0722f * (px.get(2) & 255);
            if (Math.abs(l[i] - lastLuma[i]) > 40) jumps++;
        }
        com.mojang.blaze3d.platform.GlStateManager._glBindFramebuffer(org.lwjgl.opengl.GL30.GL_READ_FRAMEBUFFER, read);
        if (jumps >= 2 && frames > 2) {
            Incoming.LOG.info(String.format(Locale.ROOT, "DEV pop frame %d luma %.0f/%.0f/%.0f -> %.0f/%.0f/%.0f; pall %s", frames,
                    lastLuma[0], lastLuma[1], lastLuma[2], l[0], l[1], l[2], ua.zentix.incoming.client.fx.layer.NukePass.describe()));
        }
        System.arraycopy(l, 0, lastLuma, 0, 3);
    }

    /** Every screen that opens, by class and title: the script's view of where the game stands. */
    private void opened(ScreenEvent.Opening e) {
        Screen s = e.getNewScreen();
        Incoming.LOG.info("DEV screen {} \"{}\"", s.getClass().getSimpleName(), s.getTitle().getString());
    }

    /** Client tick, paused or not (a pausing screen is exactly where {@code press} is needed). */
    private void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        tick++;
        if (smoke && tick % 10 == 0 && mc.level != null)
            Incoming.LOG.info("DEV smoke t {} fps {} | {}", mc.level.getGameTime(), mc.getFps(),
                    ua.zentix.incoming.client.far.FarRenderer.describeSmoke());
        for (var it = presses.iterator(); it.hasNext(); ) {
            Object[] p = it.next();
            String result = press(mc, (String) p[1]);
            if (result == null && tick - (long) p[2] > 20 * 900) result = "error no button \"" + p[1] + "\" within 900 s";
            if (result != null) {
                it.remove();
                done((String) p[0], result);
            }
        }
        for (var it = skips.iterator(); it.hasNext(); ) {
            Object[] k = it.next();
            if (tick < (long) k[1]) continue;
            it.remove();
            ua.zentix.incoming.client.nuclear.ClientNuclear.rewound();
            done((String) k[0], (String) k[2]);
        }
        ready(mc);
        if (cmdId != null && (tick >= cmdDue || !said.isEmpty())) {
            String all = String.join(" | ", said);
            done(cmdId, (all.contains("refused: ") ? "error " : "ok ") + all);
            cmdId = null;
        }
        // one command at a time: the next waits for the answer of this one
        if (cmdId != null) return;
        if (inbox == null || tick % 4 != 0) return;
        List<Path> files;
        try (Stream<Path> list = Files.list(inbox)) {
            files = list.filter(f -> f.getFileName().toString().endsWith(".cmd")).sorted().toList();
        } catch (IOException ex) {
            return;
        }
        for (Path f : files) {
            String id = f.getFileName().toString().replaceFirst("\\.cmd$", "");
            String line;
            try {
                line = Files.readString(f).strip();
                Files.delete(f);
            } catch (IOException ex) {
                continue;
            }
            Incoming.LOG.info("DEV {} {}", id, line);
            try {
                run(mc, id, line);
            } catch (RuntimeException ex) {
                done(id, "error " + ex);
            }
        }
    }

    private static void hand(Minecraft mc, String word) {
        String[] w = word.split(":");
        switch (w[0]) {
            case "key" -> {
                var key = java.util.Arrays.stream(mc.options.keyMappings).filter(k -> k.getName().equals(w[1])).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("no key " + w[1]));
                if (w[2].equals("tap")) net.minecraft.client.KeyMapping.click(key.getKey());
                else key.setDown(w[2].equals("down"));
            }
            case "slot" -> mc.player.getInventory().selected = Integer.parseInt(w[1]) - 1;
            case "look" -> {
                String[] a = w[1].split(",");
                mc.player.setYRot(Float.parseFloat(a[0]));
                mc.player.setXRot(Float.parseFloat(a[1]));
            }
            case "wheel" -> ua.zentix.incoming.client.aim.Designator.scroll(Double.parseDouble(w[1]));
            default -> throw new IllegalArgumentException("hand key:|slot:|look:|wheel:");
        }
    }

    private static String see(Minecraft mc) {
        StringBuilder b = new StringBuilder(mc.screen == null ? "no screen" : mc.screen.getClass().getSimpleName() + " " + mc.screen.width + "x" + mc.screen.height);
        if (mc.screen != null) for (var c : mc.screen.children()) {
            if (c instanceof net.minecraft.client.gui.components.AbstractWidget w && w.visible) b.append(" [").append(w.getMessage().getString())
                    .append(w.active ? "" : " (off)").append(' ').append(w.getX()).append(',').append(w.getY()).append(' ').append(w.getWidth()).append('x').append(w.getHeight()).append(']');
        }
        return b.toString();
    }

    private void run(Minecraft mc, String id, String line) {
        int space = line.indexOf(' ');
        String verb = space < 0 ? line : line.substring(0, space), arg = space < 0 ? "" : line.substring(space + 1).strip();
        switch (verb) {
            case "cmd" -> {
                if (mc.player == null) throw new IllegalStateException("not in a world");
                said.clear();
                mc.player.connection.sendCommand(arg.startsWith("/") ? arg.substring(1) : arg);
                cmdId = id;
                cmdDue = tick + 10;
            }
            // the console as the sandbox's `ui` shows it, on this world's own ground: places are from the player
            case "ui" -> {
                ua.zentix.incoming.scenario.UiScene.show(mc, mc.player.position(), java.util.List.of(arg.split(" +")));
                done(id, "ok");
            }
            case "hand" -> {
                for (String word : arg.split(" +")) hand(mc, word);
                done(id, "ok");
            }
            case "join" -> {
                // a server by its address, from the title screen or after a disconnect
                if (mc.level != null) throw new IllegalStateException("leave first");
                net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new net.minecraft.client.gui.screens.TitleScreen(), mc,
                        net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(arg),
                        new net.minecraft.client.multiplayer.ServerData("dev", arg, net.minecraft.client.multiplayer.ServerData.Type.OTHER), false, null);
                done(id, "ok");
            }
            case "see" -> done(id, "ok " + see(mc));
            case "reload" -> {
                long t0 = System.nanoTime();
                mc.reloadResourcePacks().thenRun(() -> mc.execute(() ->
                        done(id, String.format(Locale.ROOT, "ok reload %.1f s", (System.nanoTime() - t0) / 1e9))));
            }
            case "shot" -> {
                if (!arg.matches("[A-Za-z0-9_][A-Za-z0-9_.-]*")) throw new IllegalArgumentException("shot name: letters, digits, _ . -");
                Screenshot.grab(mc.gameDirectory, arg + ".png", mc.getMainRenderTarget(), message -> done(id, "ok " + arg + ".png"));
            }
            case "hud" -> {
                mc.options.hideGui = arg.equals("off");
                done(id, "ok");
            }
            case "ready" -> awaitWorld(id);
            case "leave" -> {
                // whoever waited for this world to be built waits no more: ruins that go on settling never let it be
                if (readyId != null) done(readyId, "error left");
                readyId = null;
                // PauseScreen.onDisconnect in single player: disconnect waits until the server has saved and stopped
                if (mc.level != null) {
                    mc.level.disconnect();
                    mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
                    mc.setScreen(new TitleScreen());
                }
                done(id, "ok");
            }
            case "open" -> {
                if (mc.level != null) throw new IllegalStateException("leave the world first");
                awaitWorld(id);
                mc.createWorldOpenFlows().openWorld(arg, () -> {
                    if (id.equals(readyId)) readyId = null;
                    done(id, "error world " + arg + " did not open");
                });
            }
            case "cap" -> {
                DevTake.cap(DevTake.IDLE_FPS);
                done(id, "ok");
            }
            case "fps", "film" -> {
                if (mc.player == null) throw new IllegalStateException("not in a world");
                if (take != null) throw new IllegalStateException("a try is running");
                boolean film = verb.equals("film");
                String[] a = arg.split(" ", film ? 5 : 4);
                if (a.length < (film ? 5 : 4)) throw new IllegalArgumentException("fps now|flash <s> <warm s> <command>, film now|flash <s> <fps> <ticks/s> <command>");
                Path dir = mc.gameDirectory.toPath();
                take = film ? new DevTake(a[0], Double.parseDouble(a[1]), 0, Integer.parseInt(a[2]), Float.parseFloat(a[3]), a[4], dir.resolve("film"), res -> done(id, res))
                        : new DevTake(a[0], Double.parseDouble(a[1]), Double.parseDouble(a[2]), 0, 0, a[3], dir.resolve("fps/" + id + ".csv"), res -> done(id, res));
            }
            case "variants", "live" -> {
                if (mc.player == null) throw new IllegalStateException("not in a world");
                if (take != null) throw new IllegalStateException("a try is running");
                String[] a = arg.split(" ", 3);
                if (a.length < 3) throw new IllegalArgumentException("variants <age s> <s a way> <command>");
                take = new DevVariants(verb.equals("live"), Double.parseDouble(a[0]), Double.parseDouble(a[1]), a[2], mc.gameDirectory.toPath().resolve("fps/" + id + ".csv"), res -> done(id, res));
            }
            case "way" -> {
                ua.zentix.incoming.client.fx.layer.BallTimes.way = ua.zentix.incoming.client.fx.layer.BallTimes.Way.valueOf(arg.toUpperCase(Locale.ROOT));
                done(id, "ok " + arg);
            }
            case "gap" -> {
                if (mc.player == null) throw new IllegalStateException("not in a world");
                if (take != null) throw new IllegalStateException("a try is running");
                String[] a = arg.split(" ", 4);
                if (a.length < 4) throw new IllegalArgumentException("gap <way> <seconds> <name> <command>");
                take = new DevGap(ua.zentix.incoming.client.fx.layer.BallTimes.Way.valueOf(a[0].toUpperCase(Locale.ROOT)), Double.parseDouble(a[1]), a[3], mc.gameDirectory.toPath().resolve("gap/" + a[2] + ".tsv"), res -> done(id, res));
            }
            case "bench" -> {
                if (mc.player == null) throw new IllegalStateException("not in a world");
                if (take != null) throw new IllegalStateException("a try is running");
                String[] a = arg.split(" ", 5);
                if (a.length < 4) throw new IllegalArgumentException("bench <name> now|flash <from s> <seconds> [<command>[;; @<s> <command>]…]");
                take = new DevBench(a[1], Double.parseDouble(a[2]), Double.parseDouble(a[3]), a.length < 5 ? "" : a[4], mc.gameDirectory.toPath().resolve("bench/" + a[0] + ".tsv"), res -> done(id, res));
            }
            case "press" -> presses.add(new Object[] {id, arg, tick});
            case "light" -> done(id, "ok " + ua.zentix.incoming.client.nuclear.NukeLight.describe() + "; view secondary " + FxViews.secondary()
                    + " skipped " + FxViews.skipped() + ", target " + mc.getMainRenderTarget().width + "x" + mc.getMainRenderTarget().height);
            case "age" -> {
                // the newest detonation's shown age, its front's ground radius and the eye's ground distance (a hold at a
                // front distance needs them: /tick step's pace varies with the frame rate)
                var all = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
                if (all.isEmpty() || mc.player == null) throw new IllegalStateException("no detonation");
                var a = all.getLast();
                double t = a.seconds(0);
                var e = mc.gameRenderer.getMainCamera().getPosition();
                done(id, String.format(Locale.ROOT, "ok age %.2f front %.0f eye %.0f", t, a.wall.reach(t),
                        Math.hypot(e.x - a.d.burst().x, e.z - a.d.burst().z)));
            }
            case "skip" -> {
                // the newest detonation becomes that many seconds old: the server's game time moves there (no day-time step, so
                // the strike's clocks take the skipped span as real time, as at a 24-hour day) and the client rebuilds every
                // detonation at its new age, as a replay seek does (ClientScenario.fsSkip); answers with the burst and its wind
                var all = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
                var server = mc.getSingleplayerServer();
                if (all.isEmpty() || server == null) throw new IllegalStateException("no detonation or not single player");
                var d = all.getLast().d;
                long target = d.gameTime() + Math.round(Double.parseDouble(arg) * 20);
                server.execute(() -> {
                    var level = server.overworld();
                    ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(target);
                    server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(),
                            level.getDayTime(), level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DAYLIGHT)));
                });
                skips.add(new Object[] {id, tick + 15, String.format(Locale.ROOT, "ok burst %.0f %.0f %.0f wind %.3f rad %.1f m/s",
                        d.burst().x, d.burst().y, d.burst().z, d.windDir(), d.windSpeed())});
            }
            case "replay" -> {
                try {
                    done(id, "ok " + DevReplay.run(mc, arg.split(" +")));
                } catch (ReflectiveOperationException | IOException ex) {
                    done(id, "error " + (ex instanceof java.lang.reflect.InvocationTargetException t ? t.getCause() : ex));
                }
            }
            case "lod" -> {
                if (mc.level == null) done(id, "error no world");
                else lod = id;
            }
            case "falls" -> done(id, "ok falls " + (ua.zentix.destruction.client.DestructionClient.shown().busy() ? "go on, " : "none, ") + ua.zentix.destruction.client.DestructionClient.shown().pieces + " pieces");
            case "land" -> {
                String[] a = arg.split(" +");
                done(id, "ok " + DevReplay.land(mc.level, Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2])));
            }
            case "describe" -> {
                // what a client scenario's shot logs before its grab (ClientScenario.shot): the same calls at the same point
                Incoming.LOG.info("DEV describe pall {}", ua.zentix.incoming.client.fx.layer.NukePass.describe());
                if (!ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().isEmpty()) {
                    Incoming.LOG.info("DEV describe nuke {}", ua.zentix.incoming.client.nuclear.NukePall.describe());
                    Incoming.LOG.info("DEV describe wall {}", ua.zentix.incoming.client.nuclear.WallProbe.describe());
                }
                done(id, "ok");
            }
            case "smoke" -> {
                // the thin smoke's state, now and twice a second while on
                smoke = arg.equals("on");
                Incoming.LOG.info("DEV smoke {}", ua.zentix.incoming.client.far.FarRenderer.describeSmoke());
                done(id, "ok");
            }
            case "watch" -> {
                watch = arg.equals("on");
                frames = 0;
                done(id, "ok " + frames);
            }
            case "diag" -> {
                DiagSteps.apply(arg);
                done(id, "ok");
            }
            default -> throw new IllegalArgumentException("unknown: " + line + " (cmd, reload, shot, hud, press, ready, leave, open, fps, film, variants, way, gap, bench, diag, age, skip, watch, smoke, describe)");
        }
    }

    /** {@code press}: the button's result, or null while neither the button nor the world is there. */
    private static String press(Minecraft mc, String text) {
        if (mc.screen != null) {
            for (AbstractButton b : buttons(mc.screen)) {
                if (b.getMessage().getString().equals(text) && b.active) {
                    b.onPress();
                    return "ok pressed";
                }
            }
        }
        return mc.screen == null && mc.player != null ? "ok none" : null;
    }

    private static List<AbstractButton> buttons(ContainerEventHandler parent) {
        List<AbstractButton> out = new ArrayList<>();
        for (GuiEventListener c : parent.children()) {
            if (c instanceof AbstractButton b) out.add(b);
            if (c instanceof ContainerEventHandler nested) out.addAll(buttons(nested));
        }
        return out;
    }

    private void done(String id, String result) {
        try {
            Path tmp = inbox.resolve(id + ".done.tmp");
            Files.writeString(tmp, result + "\n");
            Files.move(tmp, inbox.resolve(id + ".done"), StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException ex) {
            Incoming.LOG.warn("DEV {}: no answer file", id, ex);
        }
    }
}
