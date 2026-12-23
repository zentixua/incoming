package ua.zentix.incoming.scenario;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.flat.FlatLayerInfo;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.IncomingClient;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.net.ClientHooks;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.warhead.GroundMaterial;

import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.stream.Stream;

/**
 * Effects sandbox (client scenario {@code sandbox}, tools/sandbox.sh): a client with only the mod (optionally Iris and
 * the host's shaderpack) in a flat world; an effect — blast, launch, flight, fire — is played by a command in seconds,
 * without flying across half the map; frames at set seconds from its start, and sound, are written to {@code
 * fx/out/<name>/}. Commands — {@link SandboxCommand}: in chat {@code /fx …} (a client command, present only in this
 * scenario) or as files {@code fx/inbox/*.cmd} from a script (the result — next to it, {@code *.done}). The client does
 * not exit by itself: code changes by hot swap (agent {@code ua.zentix.hotswap.HotswapAgent}), resources — {@code fx
 * reload}.
 * <p>
 * The world is flat (bedrock, 124 stone, 3 dirt, grass; top of the grass — {@link #GROUND}), plains without buildings,
 * eternal noon without weather or mobs: the same on every run, and the site of a new real blast ({@code real}, {@code
 * nuke}) — the same ground as the previous one.
 * <p>
 * The nuke near the camera ({@code nuke <kt> [air|ground] near [m]}) — what the {@code debris} scenario
 * (ClientScenario) films, in seconds: houses and oaks of the same layout at a new site, detonation {@code m} north,
 * effect timing — from the front's arrival at the houses. The wave is the same as in client scenarios (1.0 speed of
 * sound, {@code TestScale}): at 15 kt the front reaches houses 2 km away in ~4 s of game time. Differences from the
 * scenario: oaks — even crowns of blocks, not of the random shape of {@code place feature}; ground — flat grass, not a
 * generator plain. The site at each run is new, but the spread of block thresholds ({@code BlockResponse.jitterAt}, the
 * site's hash) there is the same ({@link #nearSite}), the detonation number is the same ({@link #NEAR_ID}: the
 * scenario's detonation seed — by it), and the game time at the moment of detonation is the same ({@link
 * #NEAR_GAME_TIME}: the world's wind — by it, {@code Wind.at}) — the same blocks break in the same wind; other
 * randomness of ruins and trails by world site (trail noise, debris sampling) is per site, as for two scenario runs on
 * different maps.
 */
final class Sandbox {
    static final String WORLD = "incoming_sandbox";
    /** Top of the grass of the flat world: 1 + 124 + 3 + 1 layers from −64. */
    static final int GROUND = 64;
    /**
     * A new site of a real blast — beyond draw distance from the previous one (fires and the crater are not in frame).
     */
    static final int REAL_STEP = 320, NUKE_STEP = 6000;
    /** Burst of an air-defence missile ({@code airburst}) — this many blocks above the ground at the point. */
    static final double AIRBURST_HEIGHT = 30;
    /** Launch and flyby: wait for the projectile no longer than this many ticks. */
    static final int FLIGHT_LIMIT = 1800;
    /**
     * {@code sam}: the Shahed comes from this many blocks north of the SAM and aims this far south (as the {@code
     * sam-side} probe scene).
     */
    static final int SAM_FROM = 1400, SAM_PAST = 250;
    /**
     * The nuke near the camera: the site of the k-th run — (X0 + k·DX, Z0 + k·DZ). The site hash {@code
     * Long.hashCode(BlockPos.asLong())} — the high 32 bits (x << 6 and up) XOR the low bits (z << 12 | y): shifting x
     * by k·2¹⁶ and z by k·2¹⁰ puts k into both words at the same spot (bit 22), and XOR cancels it: for a house with x
     * in [X0 − 2¹⁵, X0 + 2¹⁵) and z in [Z0 − 2⁹, Z0 + 2⁹) the hash, and with it the spread of thresholds, is the same
     * at any site. k up to 450: x no farther than the world edge (3·10⁷).
     */
    static final int NEAR_X0 = 1 << 15, NEAR_Z0 = 1 << 9, NEAR_DX = 1 << 16, NEAR_DZ = 1 << 10, NEAR_RUNS = 450;
    /**
     * Detonation number near the camera: the scenario's detonation seed — by number ({@code NuclearWarhead}), the same
     * for every run.
     */
    static final int NEAR_ID = 9000;
    /**
     * Game time at the moment of detonation near the camera: the world's wind — a function of game time ({@code
     * Wind.at}), the same for every run.
     */
    static final long NEAR_GAME_TIME = 6000;
    /**
     * Game time of a light wind ({@code air light}): 2.9 m/s at 10 m, toward the north-north-east like the standard
     * air's 6.6 m/s ({@code Wind.at}: 4.6 m/s at 1000 m, between two days' winds), unstable at noon.
     */
    static final long LIGHT_GAME_TIME = 468_000;
    /** Game time {@code blast}, {@code raid}, {@code fire} and {@code sam} take their air at ({@code air}). */
    private long airTime = NEAR_GAME_TIME;
    /** {@code air <which> real}: {@code real} strikes and launches take {@link #airTime} too, strikes a fixed seed (set once per strike, {@link #airSetFor}). */
    private boolean airReal;
    private static final long REAL_SEED = 0x4d415454L;
    private int airSetFor = Integer.MIN_VALUE;

    private final Path dir = FMLPaths.GAMEDIR.get().resolve("fx");
    private final Path inbox = dir.resolve("inbox");
    private boolean started, ready;
    private int tick = -1;
    /** CPU renderer (Mesa llvmpipe, tools/soft_gl.sh): frames pace the world ({@link #paceFrame}). */
    private Boolean soft;
    /** Frames per tick while frames are due on a CPU renderer: a frame lands within half a tick of its second. */
    private static final double FRAMES_PER_TICK = framesPerTick(2);
    /**
     * Frames per tick while frames are due on a GPU: a frame is taken at the first render whose age reaches its second, so
     * it lands within a few milliseconds of it, also after a frame that wrote its PNG (~0.1 s on the render thread); at whole
     * ticks a 30 fps take's frames advanced 25–28 ms with a 45–145 ms jump
     * every half second, and every moving thing in the clip lurched at ~2 Hz.
     */
    private static final double GPU_FRAMES_PER_TICK = framesPerTick(48);

    /**
     * Probe override of the frames per tick while frames are due ({@code fx/frames_per_tick} in the sandbox directory): a time
     * lapse at 1 frame/s needs no 48 renders a tick, which stretched 10 game minutes over hours.
     */
    private static double framesPerTick(double otherwise) {
        try {
            double v = Double.parseDouble(java.nio.file.Files.readString(java.nio.file.Path.of("fx/frames_per_tick")).trim());
            Incoming.LOG.info("SANDBOX frames per tick while frames are due: {}", v);
            return v;
        } catch (Exception e) {
            return otherwise;
        }
    }
    /** Seconds before a due frame from which the CPU renderer's world is slowed ({@link #paceFrame}). */
    private static final double PACE_LEAD = 2;
    /**
     * Far from the next frame: at most 8 ticks a frame. The client runs at most 10 a frame and drops the rest, while the
     * server's time packets carry its game time on: clouds and fronts then ran seconds ahead of the frames' seconds.
     */
    private static final double FAR_FRAMES_PER_TICK = 1 / 8.0;
    /** Rate from arming to the first measured frames (≈ 2 frames per tick at 4 frames/s, the smoke-filled llvmpipe rate). */
    private static final double SOFT_START_RATE = 2;
    private double paceRate = 20, paceFrameS;
    /**
     * Sound-only take ({@code shots <name> none… <s>}): nobody looks at its frames, yet llvmpipe drew full 1280×720 frames
     * at 4–5 cores the whole take (a GPU client spends 1.6 cores on unlimited frames). The window shrinks to {@link #QUIET_W}×{@link #QUIET_H} and the
     * frame limit drops to {@link #QUIET_FPS} (standard window and {@code maxFps} options) until the take ends; sound is
     * mixed by OpenAL's own thread in real time and our voices start at their exact offset ({@code OwnSources}: a voice
     * later than 30 ms seeks), so the WAV does not depend on the frame rate. Saved size and limit, null when not quiet.
     */
    private int[] quiet;
    /**
     * Window being restored after a quiet take: a frame take's {@code ok armed} and the sound take's own result wait until
     * the frame is its size again ({@link #afterRestore}); restoreSince is the tick of the request.
     */
    private boolean restoring;
    private int restoreSince;
    private String restoreResult;
    static final int QUIET_W = 160, QUIET_H = 90, QUIET_FPS = 20;
    private long paceLast;
    /** Point of effects that do not touch the ground (on the ground), and the current effect's point. */
    private static final Vec3 HOME = new Vec3(0.5, GROUND + 1, 0.5);
    private Vec3 site = HOME;
    /**
     * Real blasts and detonations — each on untouched ground: this many blocks toward +X from {@link #HOME} are already
     * taken.
     */
    private int freshX;
    /** Camera: distance, height above ground, bearing from the point, height of the look point. */
    private double camDist = 60, camHeight = 10, camBearing = 90, camLook = 8;
    /** Camera turn after facing the point, degrees of yaw ({@code cam}'s fifth number; 180 — looking away from it). */
    private double camTurn;
    private boolean overlay;
    /** Zoom ×k ({@code zoom}): 1 — none. */
    private double zoom = 1;
    /** Look follows the effect's projectile ({@code track}). */
    private boolean track;
    /**
     * {@code turn <deg/s> [from s] [until s]}: from that effect second the view turns at this rate, by the effect clock (the
     * same yaw in every run at the same effect instant), and holds from {@code until} on (a quick turn that stops, as a flick); 0 — none.
     * Effects and {@code clear} keep it; the start yaw is the view's at the effect's first frame.
     */
    private double turn, turnFrom, turnUntil = Double.POSITIVE_INFINITY;
    /** {@code rejoin}: kind (null — off), effect second, and the effect it already ran for. */
    private String rejoin;
    private double rejoinAt;
    private int rejoinDone = -1;
    /** {@code later}: a box of blocks the server sets, or its command, at an effect second; done — the effect it already ran for. */
    private static final class Later {
        SandboxCommand c;
        int done;
    }
    private final List<Later> laters = new ArrayList<>();
    /** What {@code later} replaced, newest last (server thread only): {@code later off} puts it back. */
    private final java.util.ArrayDeque<java.util.Map.Entry<BlockPos, net.minecraft.world.level.block.state.BlockState>> replaced = new java.util.ArrayDeque<>();
    /** {@code trace}: per-frame state lines from {@code traceStart} until {@code traceUntil} (System.nanoTime). */
    private long traceStart, traceUntil;
    private float turnYaw = Float.NaN;
    @Nullable
    private SandboxCommand lastEffect;
    /** Command from a file that is still running, and its result file. */
    @Nullable
    private Path running;
    /** Tick when a command without an effect ends by itself ({@code wait}); −1 — none. */
    private int waitUntil = -1;
    /**
     * Time of day (0–23999) that the {@code time} command waits for at the client; −1 — none; from which tick it waits.
     */
    private long timeWait = -1;
    private int timeSince;
    /** Effect waits to start: what to wait for (launch, flyby, server) and from which tick. */
    @Nullable
    private Pending pending;
    /** Tick the effect started (−1 — none) and a snapshot. */
    private int effectTick = -1;
    /** World game time less {@link #tick}, and the client ticks lost to it since the effect's start ({@link #followWorld}). */
    private long gameOffset;
    private int lost;
    @Nullable
    private Capture armed, capture;

    private enum Pending { SERVER, LAUNCH, FLIGHT, APPROACH, SITE, NUKE, SAM, POND }

    private int pendingSince;
    private SandboxCommand pendingCmd;
    /** The server ran the effect's own task (blast, detonation, fire) — not the camera's or other commands'. */
    private volatile boolean serverDone;
    /**
     * Resources reload ({@code reload}): the next command runs on the new ones. Done — when loading has ended, the
     * loading screen is gone and pause lifted: during a reload the single-player game is paused, and the loading screen
     * fades out ~1 s after it (an effect started at that time would stall while the sandbox clock keeps running).
     */
    private boolean reloading;
    private volatile boolean reloaded;
    private long reloadStart;
    @Nullable
    private volatile String serverError;
    /** Launch and flyby: the projectile at the client, where it was seen, closest to the point. */
    @Nullable
    /**
     * Path of the effect's projectile: by entity nearby and by server packets far away, where the client has no entity.
     */
    private FlightTrack projectile;
    /**
     * Nuke: detonations the client knew before the command. The start is the packet of a new detonation at the client,
     * not a server task: the detonation site, whose ground is still loading, the server defers ({@code
     * NuclearStrikes.detonateNow}).
     */
    private final java.util.Set<Integer> knownNukes = new java.util.HashSet<>();
    /** {@code nuke … also}: (client tick due, server command) of detonations still to fire. */
    private final List<Object[]> also = new java.util.ArrayList<>();
    private Vec3 firstSeen = Vec3.ZERO;
    private double closest = Double.MAX_VALUE;
    /** Nuke near the camera: how many runs there were (site — {@link #nearSite}). */
    private int nearRuns;
    /**
     * What the take's second 0 is, written into capture.json ({@code clock}) and every {@code SANDBOX shot} line: the
     * effect's start, or for {@code nuke … near} the front's arrival at the houses, the burst that many seconds earlier.
     * A frame time read as seconds after the burst misled a review (20.11: "stale puffs" that were the burst's own dust).
     */
    private String clock = "effect start";

    /** Effect snapshot: frames at the seconds {@code times}, sound {@code wavSeconds}. */
    private static final class Capture {
        final String name;
        final double[] times;
        final double wavSeconds;
        final Path out;
        int next;
        long audioStart = -1;
        /** Tick sound starts: the first frame, if it is before the effect's start, otherwise the effect's start. */
        int audioTick;
        /** Second sound starts from, relative to the effect (≤ 0): the first frame's, or a sound-only take's own. */
        double audioFrom;
        /** Time of day of each frame, −1: unchanged ({@link SandboxCommand#dayTimes}); index of the frame whose time is set. */
        long[] days = new long[0];
        int daySet = -1;
        final List<String> frames = new ArrayList<>();
        @Nullable
        Film film;

        Capture(String name, double[] times, double wavSeconds, Path out) {
            this.name = name;
            this.times = times;
            this.wavSeconds = wavSeconds;
            this.out = out;
        }
    }

    Sandbox() {
        NeoForge.EVENT_BUS.addListener(this::onScreen);
        // the matter engine takes every step on the CPU: the server waits for the client's ticks, which lockstep() counts by frames
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) -> {
            if (!EXACT && !filming || !ready) { behind = clientTicks; return; }
            // leaving the world, or a client that broke, must not hold the server for ever: no frame takes two minutes
            for (int i = 0; i < 12000 && !leaving && behind >= clientTicks; i++) java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
            behind++;
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut e) -> leaving = true);
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn e) -> leaving = false);
        NeoForge.EVENT_BUS.addListener(this::onTick);
        NeoForge.EVENT_BUS.addListener(this::onFrame);
        NeoForge.EVENT_BUS.addListener(this::onCommands);
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::onFov);
        NeoForge.EVENT_BUS.addListener(this::onFrameStart);
        try {
            Files.createDirectories(inbox);
            // commands of a previous run — not for this client
            try (Stream<Path> old = Files.list(inbox)) {
                old.forEach(p -> p.toFile().delete());
            }
            Files.deleteIfExists(dir.resolve("ready"));
        } catch (IOException e) {
            Incoming.LOG.error("SANDBOX: no inbox", e);
        }
    }

    // ---------------------------------------------------------------- world

    private void onScreen(ScreenEvent.Init.Post e) {
        // before the world — which screen is open: a client without a window that stopped on someone else's screen,
        // otherwise it would be impossible to tell
        if (!ready) Incoming.LOG.info("SANDBOX screen {}", e.getScreen().getClass().getName());
        if (started || !(e.getScreen() instanceof TitleScreen)) return;
        started = true;
        createWorld(e.getScreen());
    }

    /** Flat world anew: every run is the same (the previous one is deleted). */
    private static void createWorld(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        Path old = mc.gameDirectory.toPath().resolve("saves").resolve(WORLD);
        if (Files.isDirectory(old)) {
            try (Stream<Path> walk = Files.walk(old)) {
                walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException ex) {
                Incoming.LOG.warn("SANDBOX: old world not deleted", ex);
            }
        }
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.SPECTATOR, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20261022L, false, false), registries -> {
            var biomes = registries.lookupOrThrow(Registries.BIOME);
            FlatLevelGeneratorSettings flat = FlatLevelGeneratorSettings.getDefault(biomes, registries.lookupOrThrow(Registries.STRUCTURE_SET),
                    registries.lookupOrThrow(Registries.PLACED_FEATURE)).withBiomeAndLayers(List.of(new FlatLayerInfo(1, Blocks.BEDROCK),
                    new FlatLayerInfo(124, Blocks.STONE), new FlatLayerInfo(3, Blocks.DIRT), new FlatLayerInfo(1, Blocks.GRASS_BLOCK)),
                    Optional.empty(), biomes.getOrThrow(Biomes.PLAINS));
            WorldDimensions dims = WorldPresets.createNormalWorldDimensions(registries);
            return dims.replaceOverworldGenerator(registries, new FlatLevelSource(flat));
        }, parent);
    }

    // ---------------------------------------------------------------- tick

    private static final boolean EXACT = Boolean.getBoolean("matter.exact") || Boolean.getBoolean("incoming.matter.exact");
    /** Client ticks, and the last of them the server has answered, where the matter engine runs exactly. */
    private volatile long clientTicks, behind;
    private volatile boolean leaving;
    /** A {@code film} runs: the client's clock goes frame by frame ({@link FrameClock}) and the server's with it; this render is one of its frames. */
    private static volatile boolean filming;
    private boolean filmFrame;
    /** Ticks to the next render of the film: set when this one is drawn, so its own time does not count. */
    private double filmNext;
    /** The world's game time less {@link #tick} while filming: the server's time packets would move it a tick back and forth. */
    private long filmTime;
    /** The window is being brought to the film's exact size: tries so far, −1 — it is not. */
    private int sizing = -1;
    /** Camera walk ({@code walk}): speed, m/s, seconds from and until, where it began. */
    private double walk, walkFrom, walkUntil;
    @Nullable
    private Vec3 walkAt;
    private static final java.lang.reflect.Field LAST_MS;
    static {
        try { LAST_MS = net.minecraft.client.DeltaTracker.Timer.class.getDeclaredField("lastMs"); LAST_MS.setAccessible(true); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    /** A frame with the matter engine's exact steps moves the game by a tick, however long it took to draw. */
    private static void lockstep(Minecraft mc) {
        if (filming || !ua.zentix.incoming.client.matter.MatterGame.exact()) return;
        org.lwjgl.opengl.GL11.glFinish();
        try { LAST_MS.setLong(mc.getTimer(), net.minecraft.Util.getMillis() - (long) mc.level.tickRateManager().millisecondsPerTick()); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    private void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isPaused()) clientTicks++;      // a paused server answers none
        if (mc.player == null || mc.level == null) return;
        if (reloading && reloaded && mc.getOverlay() == null && !mc.isPaused()) {
            reloading = false;
            finish(String.format(Locale.ROOT, "ok reloaded in %.1f s", (System.nanoTime() - reloadStart) / 1e9));
        }
        // effect clocks are world ticks: paused (resource reload, menu), effects stand still and frames wait
        if (mc.isPaused()) {
            if (waitUntil >= 0 && --waitUntil <= tick) { waitUntil = -1; finish("ok"); }
            if (ready && !busy()) nextFromInbox();
            return;
        }
        tick++;
        for (var it = also.iterator(); it.hasNext(); ) {
            Object[] a = it.next();
            if ((int) a[0] > tick) continue;
            it.remove();
            onServer(false, server -> run(server, (String) a[1]));
        }
        if (!ready) {
            if (tick == 1) setup();
            // ground under the point and the camera at the client
            if (tick < 20 || !mc.level.getChunkSource().hasChunk(BlockPos.containing(site).getX() >> 4, BlockPos.containing(site).getZ() >> 4)) return;
            ready = true;
            double up = (System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().getStartTime()) / 1000.0;
            Incoming.LOG.info("SANDBOX ready {} s after JVM start", String.format(Locale.ROOT, "%.1f", up));
            write(dir.resolve("ready"), String.format(Locale.ROOT, "%.1f", up));
        }
        try {
            exactSize(mc);
            if (filming) mc.level.setGameTime(filmTime + tick);
            followWorld();
            rejoinDue();
            laterDue();
            ArrivalScene.tick();
            raidNext(mc);
            advance(mc);
            // exact matter: the matter does not depend on the window, so between a take's frames nobody looks at a small one is drawn
            if (EXACT && capture != null && effectTick >= 0 && capture.next < capture.times.length) quiet(capture.times[capture.next] * 20 - (tick - effectTick) > 12);
            if (!busy()) nextFromInbox();
        } catch (RuntimeException ex) {
            Incoming.LOG.error("SANDBOX failed", ex);
            finish("error " + ex);
        }
    }

    private void setup() {
        String me = Minecraft.getInstance().player.getGameProfile().getName();
        server("gamemode spectator " + me);
        server("time set 6000");
        server("weather clear 1000000");
        server("gamerule doFireTick true");
        Minecraft.getInstance().options.hideGui = true;
        placeCamera();
    }

    private void nextFromInbox() {
        Path cmd;
        try (Stream<Path> files = Files.list(inbox)) {
            cmd = files.filter(p -> p.getFileName().toString().endsWith(".cmd")).sorted().findFirst().orElse(null);
        } catch (IOException e) {
            return;
        }
        if (cmd == null) return;
        String line;
        try {
            line = Files.readString(cmd, StandardCharsets.UTF_8);
            Files.delete(cmd);
        } catch (IOException e) {
            return;
        }
        String name = cmd.getFileName().toString();
        running = cmd.resolveSibling(name.substring(0, name.length() - ".cmd".length()) + ".done");
        Incoming.LOG.info("SANDBOX < {}", line.strip());
        try {
            run(SandboxCommand.parse(line));
        } catch (IllegalArgumentException ex) {
            finish("error " + ex.getMessage());
        }
    }

    /** A command is running (from a file or chat): waiting, the effect and its frames, reload — the next one waits. */
    /** {@code feed}: where the camera and the television stand, and the feed once the client has both. */
    private static final BlockPos FEED_CAMERA = new BlockPos(35, 66, 0), FEED_SCREEN = new BlockPos(-1, 66, 42);
    private boolean feedWanted;
    @Nullable
    private Object feed;

    /** {@code snap}: the picture asked for, taken by the next frame. */
    @Nullable
    private String snap;

    private boolean busy() {
        return running != null || snap != null || pending != null || reloading || waitUntil >= 0 || timeWait >= 0 || capture != null || restoring;
    }

    /** Result of a command from a file (for a command from chat — a line in chat). */
    private void finish(String result) {
        Incoming.LOG.info("SANDBOX > {}", result);
        if (result.startsWith("error")) failed();
        if (running != null) write(running, result);
        else if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.displayClientMessage(Component.literal("fx: " + result), false);
        running = null;
    }

    // ---------------------------------------------------------------- commands

    private void onCommands(RegisterClientCommandsEvent e) {
        e.getDispatcher().register(Commands.literal("fx").then(Commands.argument("line", StringArgumentType.greedyString()).executes(ctx -> {
            String line = StringArgumentType.getString(ctx, "line");
            if (busy()) {
                ctx.getSource().sendFailure(Component.literal("fx: busy"));
                return 0;
            }
            try {
                run(SandboxCommand.parse(line));
            } catch (IllegalArgumentException ex) {
                ctx.getSource().sendFailure(Component.literal("fx: " + ex.getMessage()));
                failed();
                return 0;
            }
            return 1;
        })));
    }

    /**
     * Zoom ×k: the world's field of view is k times narrower by the tangent of the half-angle, last of all who change
     * it — as Ok Zoomer changes it at the output of {@code getFov} (the world frame and its matrix — with zoom).
     */
    private void onFov(ViewportEvent.ComputeFov e) {
        if (zoom <= 1 || !e.usedConfiguredFov()) return;
        e.setFOV(2 * Math.toDegrees(Math.atan(Math.tan(Math.toRadians(e.getFOV() / 2)) / zoom)));
    }

    private void run(SandboxCommand c) {
        Minecraft mc = Minecraft.getInstance();
        if (c.effect()) {
            lastEffect = c;
            startEffect(c);
            return;
        }
        switch (c.verb()) {
            case CAM -> {
                camDist = c.number(0);
                camHeight = c.number(1, camHeight);
                camBearing = c.number(2, camBearing);
                camLook = c.number(3, camLook);
                camTurn = c.number(4, 0);
                placeCamera();
                finish("ok");
            }
            case STANCE -> {
                boolean stand = c.args().getFirst().equals("stand");
                // Only the player in their own dev sandbox: in spectator they fly, and the body's leg sway is not
                // visible.
                var id = mc.player.getUUID();
                onServer(false, s -> {
                    var p = s.getPlayerList().getPlayer(id);
                    if (p == null) return;
                    p.setGameMode(stand ? GameType.CREATIVE : GameType.SPECTATOR);
                    p.getAbilities().flying = !stand;
                    p.onUpdateAbilities();
                });
                finish("ok");
            }
            case COLLAPSE -> {
                boolean on = c.args().getFirst().equals("on");
                onServer(false, s -> ua.zentix.incoming.IncomingConfig.SERVER.collapse.set(on));
                finish("ok");
            }
            case GRAPHICS -> {
                String g = c.args().getFirst();
                mc.options.graphicsMode().set(g.equals("fast") ? net.minecraft.client.GraphicsStatus.FAST
                        : g.equals("fancy") ? net.minecraft.client.GraphicsStatus.FANCY : net.minecraft.client.GraphicsStatus.FABULOUS);
                // as the video settings screen does: Fabulous targets made or dropped, chunks rebuilt
                mc.levelRenderer.allChanged();
                finish("ok");
            }
            case WEATHER -> {
                boolean rain = c.args().getFirst().equals("rain");
                onServer(false, s -> s.overworld().setWeatherParameters(rain ? 0 : 6000, rain ? 6000 : 0, rain, false));
                finish("ok");
            }
            case AIR -> {
                String a = c.args().getFirst();
                airTime = a.equals("standard") ? NEAR_GAME_TIME : a.equals("light") ? LIGHT_GAME_TIME : (long) c.number(0);
                airReal = c.args().size() > 1;
                finish("ok air at game time " + airTime + (airReal ? ", real strikes too" : ""));
            }
            case TIME -> {
                String t = c.args().getFirst();
                long day = t.equals("day") ? 6000 : t.equals("night") ? 18000 : (long) c.number(0);
                // the server sends the time to players every 20 ticks: the packet — at once, and the command ends when
                // the time has reached
                // the client — otherwise the effect after it ran its first second in the previous light (frames at 0.1
                // and 0.5 s of “night” were by day)
                onServer(false, s -> {
                    run(s, "time set " + day);
                    var level = s.overworld();
                    s.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(),
                            level.getDayTime(), level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
                });
                timeWait = Math.floorMod(day, 24000L);
                timeSince = tick;
            }
            case SCENERY -> {
                // Deterministic surfaces for the same dust-source comparison on both versions. Only this test world.
                BlockPos s = BlockPos.containing(HOME);
                for (int y = GROUND + 1; y <= GROUND + 24; y += 3) {
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", s.getX() - 48, y, s.getZ() - 48,
                            s.getX() + 48, y + 2, s.getZ() + 48));
                }
                String kind = c.args().getFirst();
                server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", s.getX() - 48, GROUND, s.getZ() - 48,
                        s.getX() + 48, GROUND, s.getZ() + 48, kind.equals("paved") ? "stone" : kind.equals("sand") || kind.equals("dirt") ? kind : "grass_block"));
                if (kind.equals("roof")) {
                    // room 21×21: a box of stone brick (in hollow both floor and ceiling are stone), the ceiling
                    // replaced
                    // by a metre of planks at 5 m height (top — 6 m above the grass), under it — a 3 m void: strike
                    // blast <weapon> 1 5 — into
                    // the roof over the void
                    int x0 = s.getX() - 10, z0 = s.getZ() - 10, x1 = s.getX() + 10, z1 = s.getZ() + 10;
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks hollow", x0, GROUND + 1, z0, x1, GROUND + 5, z1));
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_planks", x0, GROUND + 5, z0, x1, GROUND + 5, z1));
                }
                if (kind.equals("house")) {
                    // beside the point, east: walls of stone brick, a plank roof, a doorway and two window holes toward the point
                    int x0 = s.getX() + 10, z0 = s.getZ() - 6, x1 = s.getX() + 21, z1 = s.getZ() + 2;
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks hollow", x0, GROUND + 1, z0, x1, GROUND + 6, z1));
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_planks", x0, GROUND + 6, z0, x1, GROUND + 6, z1));
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x0, GROUND + 1, s.getZ() - 1, x0, GROUND + 2, s.getZ()));
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x0, GROUND + 3, s.getZ() - 5, x0, GROUND + 4, s.getZ() - 4));
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x0, GROUND + 3, s.getZ() + 1, x0, GROUND + 4, s.getZ() + 1));
                    if (c.args().size() > 1) houseVariant(c.args().get(1), s, x0);
                }
                if (kind.equals("street")) {
                    // a street along the standard wind (east) through the point: two rows of 8 m stone brick blocks, 9 m apart
                    // (z −4..+4 open), from 48 m west to 48 m east, gaps of 3 m between 12 m blocks (side streets)
                    for (int x = s.getX() - 48; x <= s.getX() + 36; x += 15) {
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x, GROUND + 1, s.getZ() - 12, x + 11,
                                GROUND + 8, s.getZ() - 5));
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x, GROUND + 1, s.getZ() + 5, x + 11,
                                GROUND + 8, s.getZ() + 12));
                    }
                }
                if (kind.equals("hill")) {
                    // a ridge across the view south of the point: 20 m high, slopes of one block per block
                    for (int h = 1; h <= 20; h++) {
                        int z0 = s.getZ() + 28 + Math.max(0, h - 12), z1 = s.getZ() + 44 - Math.max(0, h - 12);
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone", s.getX() - 48, GROUND + h, z0, s.getX() + 48,
                                GROUND + h, z1));
                    }
                }
                if (kind.equals("forest")) {
                    for (int x = -40; x <= 40; x += 8) for (int z = -40; z <= 40; z += 8) {
                        if (x * x + z * z < 64) continue;
                        int tx = s.getX() + x, tz = s.getZ() + z;
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_log", tx, GROUND + 1, tz, tx, GROUND + 5, tz));
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_leaves[persistent=true]", tx - 3, GROUND + 4, tz - 3,
                                tx + 3, GROUND + 6, tz + 3));
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:oak_leaves[persistent=true]", tx - 2, GROUND + 7, tz - 2,
                                tx + 2, GROUND + 7, tz + 2));
                    }
                }
                finish("ok");
            }
            case HOUSE -> {
                // the previous house — gone, the new one — solid stone brick from the grass to the height (the roof is
                // on it)
                BlockPos s = BlockPos.containing(HOME);
                if (house[0] > 0) {
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", s.getX() - house[1], GROUND + 1, s.getZ() - house[1],
                            s.getX() + house[1], GROUND + house[0], s.getZ() + house[1]));
                }
                house[0] = (int) c.number(0);
                house[1] = (int) c.number(1, 10);
                if (house[0] > 0) {
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", s.getX() - house[1], GROUND + 1, s.getZ() - house[1],
                            s.getX() + house[1], GROUND + house[0], s.getZ() + house[1]));
                    if (c.args().size() > 2) {
                        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", s.getX() - house[1], GROUND + house[0], s.getZ() - house[1],
                                s.getX() + house[1], GROUND + house[0], s.getZ() + house[1], c.args().get(2)));
                    }
                }
                finish("ok");
            }
            case PANE -> {
                pane = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                paneDistance = c.number(1, SandboxCommand.PANE_DISTANCE);
                placeCamera();
                finish("ok");
            }
            case MOB -> {
                mob = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                mobDistance = c.number(1, 15);
                placeCamera();
                finish("ok");
            }
            case DIAG -> {
                PallSteps.apply(c.args().getFirst());
                finish("ok");
            }
            case HUD -> {
                mc.options.hideGui = c.args().getFirst().equals("off");
                finish("ok");
            }
            case OVERLAY -> {
                overlay = c.args().getFirst().equals("on");
                finish("ok");
            }
            case TRACK -> {
                track = c.args().getFirst().equals("on");
                finish("ok");
            }
            case ZOOM -> {
                zoom = c.number(0);
                finish("ok");
            }
            case TURN -> {
                turn = c.number(0);
                turnFrom = c.number(1, 0);
                turnUntil = c.number(2, Double.POSITIVE_INFINITY);
                turnYaw = Float.NaN;
                finish("ok");
            }
            case WALK -> {
                walk = c.number(0);
                walkFrom = c.number(1, 0);
                walkUntil = c.number(2, Double.POSITIVE_INFINITY);
                walkAt = null;
                finish("ok");
            }
            case LATER -> {
                if (c.args().getFirst().equals("off")) {
                    laters.clear();
                    onServer(false, this::putBack);
                } else if (c.args().getFirst().equals("now")) {
                    later(c);
                } else {
                    Later l = new Later();
                    l.c = c;
                    // armed for the following effects, not for one still on the clock
                    l.done = effectTick;
                    laters.add(l);
                }
                finish("ok");
            }
            case REJOIN -> {
                rejoin = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                rejoinAt = rejoin == null ? 0 : c.number(1);
                // armed for the following effects, not for one still on the clock
                rejoinDone = effectTick;
                finish("ok");
            }
            case TRACE -> {
                traceStart = System.nanoTime();
                traceUntil = traceStart + (long) (c.number(0) * 1e9);
                finish("ok");
            }
            case SHOTS, FILM -> {
                boolean film = c.verb() == SandboxCommand.Verb.FILM;
                Path out = dir.resolve("out").resolve(c.args().getFirst());
                try {
                    if (Files.isDirectory(out)) {
                        try (Stream<Path> walk = Files.walk(out)) {
                            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
                        }
                    }
                    Files.createDirectories(out);
                } catch (IOException ex) {
                    finish("error " + ex);
                    return;
                }
                if (film) {
                    armed = new Capture(c.args().getFirst(), c.filmed(), 0, out);
                    armed.film = new Film(out.resolve("clip.mp4"), c.number(1));
                    pace(20);
                    quiet(false);
                    sizing = 0;
                    return;
                }
                armed = new Capture(c.args().getFirst(), c.times(), c.number(2, 0), out);
                armed.audioFrom = c.audioFrom();
                armed.days = c.dayTimes();
                // slow before the effect: its first frames (new particles, first draw of a shader) are the slowest
                pace(armed.times.length > 0 ? SOFT_START_RATE : 20);
                quiet(armed.times.length == 0 && armed.wavSeconds > 0);
                // frames only once the window is its size again (a quiet take before it may still be shrinking back)
                if (armed.times.length > 0) afterRestore("ok armed " + out);
                else finish("ok armed " + out);
            }
            case AGAIN -> {
                if (lastEffect == null) finish("error no effects yet");
                else startEffect(lastEffect);
            }
            case CLEAR -> {
                clear();
                // the ground of a past real strike stays behind: cameras and boxes before the next effect mean the home point
                site = HOME;
                finish("ok");
            }
            case RELOAD -> {
                reloadStart = System.nanoTime();
                reloading = true;
                reloaded = false;
                mc.reloadResourcePacks().thenRun(() -> reloaded = true);
            }
            case SERVER -> { server(String.join(" ", c.args())); finish("ok"); }
            case SIZE -> { String[] s = c.args().getFirst().split("x"); mc.getWindow().setWindowed(Integer.parseInt(s[0]), Integer.parseInt(s[1])); finish("ok"); }
            // the pause menu's own screen pauses the integrated server; commands from the file still come (onTick)
            case PAUSE -> { mc.setScreen(c.args().getFirst().equals("on") ? new net.minecraft.client.gui.screens.PauseScreen(false) : null); finish("ok"); }
            case FEED -> {
                boolean on = c.args().getFirst().equals("on"); feed = null; feedWanted = on;
                server("setblock " + FEED_CAMERA.below().toShortString().replace(",", "") + (on ? " minecraft:stone" : " minecraft:air"));
                server("setblock " + FEED_CAMERA.toShortString().replace(",", "") + (on ? " vista:viewfinder{UUID:[I;1,2,3,4],yaw:-90f,pitch:-8f}" : " minecraft:air"));
                server("setblock " + FEED_SCREEN.below().toShortString().replace(",", "") + (on ? " minecraft:redstone_block" : " minecraft:air"));
                server("setblock " + FEED_SCREEN.toShortString().replace(",", "") + (on ? " vista:television[facing=south,powered=direct]" : " minecraft:air"));
                finish("ok");
            }
            case SNAP -> snap = c.args().getFirst();
            case WAIT -> waitUntil = tick + (int) c.number(0);
            default -> finish("error " + c);
        }
    }

    /**
     * Clear all effects: at the client — as on leaving the world, at the server — projectiles and fire at the point.
     */
    private void clear() {
        filmOver();
        Minecraft.getInstance().setScreen(null);
        // effects that clear first (nuke … near, camera moves) keep an armed frame take slowed
        pace(paced() ? SOFT_START_RATE : 20);
        raid.clear();
        ArrivalScene.reset();
        turnYaw = Float.NaN;
        walkAt = null;
        IncomingClient.resetSession();
        server("incoming clear");
        server("kill @e[type=!minecraft:player]");
        // the world's list of past strikes and burning craters: the next strike would send it all back to the client
        onServer(false, server -> {
            server.overworld().removeData(ua.zentix.incoming.registry.ModAttachments.STRIKE_CLOUDS.get());
            server.overworld().removeData(ua.zentix.incoming.registry.ModAttachments.FUEL_FIRES.get());
        });
        BlockPos s = BlockPos.containing(site);
        // from under the crater's rim: its fuel burns on the crater floor
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air replace minecraft:fire", s.getX() - 20, GROUND - 12, s.getZ() - 20,
                s.getX() + 20, GROUND + 6, s.getZ() + 20));
        // SAM ({@code sam}) — gone: loaded, it would shoot down the projectiles of the next effects
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air replace incoming:sam", s.getX() - 20, GROUND + 1, s.getZ() - 20,
                s.getX() + 20, GROUND + 1, s.getZ() + 20));
        // fire ({@code fire}) — on netherrack: the ground is grass again
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block replace minecraft:netherrack", s.getX() - 20, GROUND,
                s.getZ() - 20, s.getX() + 20, GROUND, s.getZ() + 20));
        // pond ({@code blast … water}, always at the source point) — ground and grass again; the bridge bed {@code real
        // … deck} — at
        // its place, its water stays
        BlockPos p = BlockPos.containing(HOME);
        int half = SandboxCommand.POND / 2;
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:dirt replace minecraft:water", p.getX() - half, GROUND - SandboxCommand.POND_DEPTH + 1,
                p.getZ() - half, p.getX() + half, GROUND - 1, p.getZ() + half));
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block replace minecraft:water", p.getX() - half, GROUND, p.getZ() - half,
                p.getX() + half, GROUND, p.getZ() + half));
        effectTick = -1;
        capture = null;
        // effects that clear first (nuke … near) keep an armed sound-only take quiet
        if (armed == null) quiet(false);
    }

    /** Mob in front of the camera ({@code mob}): entity type, distance; null — none. */
    @Nullable
    private String mob;
    private double mobDistance = 15;

    /** Wall across the view ({@code pane}): block, distance in front of the camera; null — none. */
    @Nullable
    private String pane;
    private double paneDistance = SandboxCommand.PANE_DISTANCE;
    /** The wall standing now: x0 y0 z0 x1 y1 z1; null — none. */
    private int @Nullable [] paneBox;

    /** House under the point ({@code house}): height and half-width, in blocks; 0 — no house. */
    private final int[] house = new int[2];
    /** Tick when the paving under {@code real … masonry} is already placed; −1 — not yet. */
    private int paved = -1;

    /** Raid blasts ({@code raid}) still ahead: tick, x, z (double bits), seed. */
    private final List<long[]> raid = new ArrayList<>();
    /** Raid weapon. */
    private WeaponType raidWeapon = WeaponType.DRONE;

    /** Raid blasts whose tick has come: a blast packet only at the client, as {@code blast}. */
    private void raidNext(Minecraft mc) {
        while (!raid.isEmpty() && raid.getFirst()[0] <= tick) {
            long[] r = raid.removeFirst();
            Vec3 pos = new Vec3(Double.longBitsToDouble(r[1]), GROUND + 1, Double.longBitsToDouble(r[2]));
            // a camera far away has no chunks of the raid (sampling them gives the unloaded default): the flat world is grass there
            BlockPos ground = BlockPos.containing(pos);
            GroundMaterial mat = ua.zentix.incoming.util.Terrain.ready(mc.level, ground) ? GroundMaterial.sample(mc.level, ground)
                    : java.util.Objects.requireNonNull(GroundMaterial.of(net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState()));
            ClientHooks.get().blast(new S2C.Blast(blastKind(raidWeapon), pos, mat.ordinal(), (float) pos.y, r[3], Optional.empty(), raidWeapon.id(),
                    S2C.Blast.DOWN));
        }
    }

    /** Blast packet kind by weapon. */
    private static int blastKind(WeaponType w) {
        return switch (w.spec().blast()) {
            case MISSILE -> S2C.Blast.MISSILE;
            case ROCKET -> S2C.Blast.ROCKET;
            case DRONE, NONE -> S2C.Blast.DRONE;
        };
    }

    /** Raid ({@code raid}): blasts in a circle at an interval, the first one now. */
    private void raidStart(Minecraft mc, SandboxCommand c) {
        int n = (int) c.number(0, 16);
        double radius = c.number(1, 120), every = c.number(2, 3);
        java.util.Random rnd = new java.util.Random(7);
        raid.clear();
        ArrivalScene.reset();
        raidWeapon = c.raidWeapon();
        for (int i = 0; i < n; i++) {
            double a = 2 * Math.PI * rnd.nextDouble(), r = radius * Math.sqrt(rnd.nextDouble());
            raid.add(new long[]{tick + Math.round(i * every * 20), Double.doubleToLongBits(site.x + r * Math.cos(a)),
                    Double.doubleToLongBits(site.z + r * Math.sin(a)), i + 1});
        }
        raidNext(mc);
        begin();
    }

    /**
     * Pond at the point ({@code blast … water}, {@code raid … water}) — at the server; the effect — when the client
     * sees water under the point.
     */
    private void pond() {
        BlockPos s = BlockPos.containing(site);
        int half = SandboxCommand.POND / 2;
        onServer(false, server -> run(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:water", s.getX() - half,
                GROUND - SandboxCommand.POND_DEPTH + 1, s.getZ() - half, s.getX() + half, GROUND, s.getZ() + half)));
        pending = Pending.POND;
    }

    private void startEffect(SandboxCommand c) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        pendingCmd = c;
        pendingSince = tick;
        serverDone = false;
        serverError = null;
        projectile = null;
        closest = Double.MAX_VALUE;
        // the crater and fires of a real blast stay in place, the rest — again on an untouched point
        if (c.verb() != SandboxCommand.Verb.REAL && c.verb() != SandboxCommand.Verb.NUKE && c.verb() != SandboxCommand.Verb.SURFACE
                && c.verb() != SandboxCommand.Verb.LAB) site = HOME;
        // frames before the effect's start — only where the start is known in advance (the front's arrival at the
        // houses)
        if (armed != null && armed.times.length > 0 && armed.times[0] < 0 && !c.near()) throw new IllegalArgumentException("frames before the effect's start — only for nuke … near");
        switch (c.verb()) {
            case LAB -> {
                SandboxLab.scene(c.args().getFirst());
                sameAir(mc);
                freshX += REAL_STEP;
                site = HOME.add(freshX, 0, 0);
                if (c.args().size() > 1) placeCamera();
                else server(SandboxLab.eye(c.args().getFirst(), mc.player.getGameProfile().getName(), BlockPos.containing(site)));
                paved = -1;
                pending = Pending.SITE;
            }
            case ICBM -> {
                placeCamera();
                Vec3 pad = new Vec3(site.x, GROUND + 1, site.z);
                onServer(true, server -> {
                    var l = server.overworld();
                    var icbm = ua.zentix.incoming.registry.ModEntities.ICBM.get().create(l);
                    icbm.prepare(pad, pad.add(0, 0, -40_000), null);
                    l.addFreshEntity(icbm);
                });
                pending = Pending.SERVER;
            }
            case ARRIVAL -> {
                placeCamera();
                ArrivalScene.start(site, (int) c.number(0, 1), c.args().contains("flash"));
                begin();
            }
            case UI -> {
                var loadout = ua.zentix.incoming.strike.Loadout.DEFAULT.withWeapon(WeaponType.NUKE)
                        .withMode(ua.zentix.incoming.strike.TargetMode.MAP)
                        .withNuke(new ua.zentix.incoming.strike.Loadout.Nuke(15, c.args().getFirst().contains("air")));
                var stack = new net.minecraft.world.item.ItemStack(ua.zentix.incoming.registry.ModItems.DESIGNATOR.get());
                stack.set(ua.zentix.incoming.registry.ModDataComponents.LOADOUT.get(), loadout);
                mc.player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
                var target = site.add(1000, 0, -1000);
                ua.zentix.incoming.client.map.MapTarget.set(level, new ua.zentix.incoming.client.map.MapTarget.Place(target.x, target.z));
                var remote = new ua.zentix.incoming.client.screen.RemoteScreen();
                String which = c.args().getFirst();
                if (which.equals("remote")) mc.setScreen(remote);
                else if (which.equals("map") || which.equals("mapair")) {
                    var map = new ua.zentix.incoming.client.screen.MapScreen(remote);
                    mc.setScreen(map);
                    map.mouseClicked(30, 30, 0);
                    map.mouseReleased(30, 30, 0);
                } else {
                    var order = new ua.zentix.incoming.net.C2S.Fire(loadout, Optional.empty(), Optional.empty(),
                            ua.zentix.incoming.strike.Waypoints.NONE, Optional.empty());
                    var screen = new ua.zentix.incoming.client.screen.NuclearReviewScreen(new S2C.NuclearReview(
                            java.util.UUID.randomUUID(), order, target, 20000, 1));
                    mc.setScreen(screen);
                    if (which.equals("keyboard")) {
                        screen.setFocused(screen.children().getFirst());
                        screen.tick(); // opening-key guard sees released native keys
                        screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0);
                        try {
                            var holding = screen.getClass().getDeclaredField("holding");
                            holding.setAccessible(true);
                            if (!holding.getBoolean(screen)) throw new IllegalStateException("focused Space did not start hold");
                            screen.keyReleased(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0);
                            if (holding.getBoolean(screen)) throw new IllegalStateException("Space release did not cancel hold");
                            Incoming.LOG.info("SANDBOX nuclear review keyboard: focused Space begins hold, release cancels; no commitment");
                        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
                    }
                }
                begin();
            }
            case BLAST -> {
                sameAir(mc);
                placeCamera();
                WeaponType w = c.weapon();
                if (w == WeaponType.BUNKER) throw new IllegalArgumentException("a bomb without a server does not detonate: flight bunker");
                // pond — at the server (water reaches the client with the chunk), blast — when the client sees water
                // under the point
                if (c.water()) pond();
                else blast(level, c);
            }
            case RAID -> {
                sameAir(mc);
                placeCamera();
                if (c.water()) pond();
                else raidStart(mc, c);
            }
            case VANILLA -> {
                // loudness reference: the vanilla sound at the point as the game plays it (TNT: Explosion's
                // ClientboundExplodePacket sound, BLOCKS 4.0 at the mean pitch 0.7; creeper fuse: HOSTILE 1.0, 0.5)
                placeCamera();
                boolean tnt = c.args().getFirst().equals("tnt");
                Vec3 at = site.add(0, 1, 0);
                level.playLocalSound(at.x, at.y, at.z, tnt ? net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value() : net.minecraft.sounds.SoundEvents.CREEPER_PRIMED,
                        tnt ? net.minecraft.sounds.SoundSource.BLOCKS : net.minecraft.sounds.SoundSource.HOSTILE, tnt ? 4 : 1, tnt ? 0.7f : 0.5f, false);
                begin();
            }
            case AIRBURST -> {
                placeCamera();
                long seed = c.args().isEmpty() ? 1 : c.seed();
                ClientHooks.get().intercept(new S2C.Intercept(site.add(0, AIRBURST_HEIGHT, 0), false, Optional.empty(), seed));
                begin();
            }
            case REAL, NUKE, SURFACE -> {
                if (c.near() || c.flashCamera()) {
                    // the previous detonation near the camera is forgotten (sameDetonationNumber): this one's number
                    // and game time are the same ({@link #NEAR_ID})
                    clear();
                    nearRuns = nearRuns % NEAR_RUNS + 1;
                    site = nearSite(nearRuns);
                } else {
                    freshX += c.verb() == SandboxCommand.Verb.NUKE ? NUKE_STEP : REAL_STEP;
                    site = HOME.add(freshX, 0, 0);
                }
                if (c.flashCamera()) flashCameraSetup(c);
                else placeCamera();
                pending = Pending.SITE;
            }
            case LAUNCH, FLIGHT, APPROACH, INBOUND -> {
                if (airReal) sameAir(mc);
                placeCamera();
                // own launch — on behalf of the player: the server takes the owner from the command's source
                String as = c.own() ? "execute as " + mc.player.getGameProfile().getName() + " run " : "";
                server(as + c.order((int) Math.floor(site.x), (int) Math.floor(site.z)));
                pending = switch (c.verb()) {
                    case LAUNCH, INBOUND -> Pending.LAUNCH;
                    case APPROACH -> Pending.APPROACH;
                    default -> Pending.FLIGHT;
                };
            }
            case SAM -> {
                // One air for comparing different branches: Wind depends on gameTime, and /time changes only dayTime.
                onServer(false, s -> {
                    var world = s.overworld();
                    ((net.minecraft.world.level.storage.ServerLevelData) world.getLevelData()).setGameTime(airTime);
                    s.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(world.getGameTime(),
                            world.getDayTime(), world.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
                });
                placeCamera();
                int x = (int) Math.floor(site.x), z = (int) Math.floor(site.z);
                // SAM loaded (4 missiles), the Shahed comes from the north through the point to the south: the radar
                // takes it, the missile launches at the point
                // anew (again without clear): at the site of the previous SAM, setblock would not have changed the
                // block, and the missiles would not have been refilled
                server(String.format(Locale.ROOT, "setblock %d %d %d minecraft:air", x, GROUND + 1, z));
                server(String.format(Locale.ROOT, "setblock %d %d %d incoming:sam{ready:4}", x, GROUND + 1, z));
                server(String.format(Locale.ROOT, "incoming salvo drone 1 0 at %d %d from %d %d", x, z + SAM_PAST, x, z - SAM_FROM));
                pending = Pending.SAM;
            }
            case SPENT -> {
                placeCamera();
                WeaponType w = c.weapon();
                Vec3 at = new Vec3(site.x, GROUND + 1 + c.number(1, 20), site.z);
                // /summon is closed for the accelerator (the entity is not summoned): by hand, as the projectile
                // separates it
                onServer(true, server -> {
                    net.minecraft.server.level.ServerLevel l = server.overworld();
                    var e = new ua.zentix.incoming.entity.SpentBoosterEntity(ua.zentix.incoming.registry.ModEntities.SPENT_BOOSTER.get(), l);
                    net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
                    tag.putByte("weapon", (byte) w.id());
                    e.load(tag);
                    e.moveTo(at.x, at.y, at.z, 0, 0);
                    l.addFreshEntity(e);
                });
                pending = Pending.SERVER;
            }
            case FIRE -> {
                sameAir(mc);
                placeCamera();
                int half = (int) c.number(0, 6) / 2;
                BlockPos s = BlockPos.containing(site);
                onServer(true, server -> {
                    run(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:netherrack", s.getX() - half, GROUND, s.getZ() - half,
                            s.getX() + half, GROUND, s.getZ() + half));
                    run(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:fire", s.getX() - half, GROUND + 1, s.getZ() - half,
                            s.getX() + half, GROUND + 1, s.getZ() + half));
                });
                pending = Pending.SERVER;
            }
            default -> throw new IllegalArgumentException("not an effect: " + c);
        }
    }

    /**
     * One air for {@code blast}, {@code raid} and {@code fire} in any run and on any branch: wind and stability — a
     * function of game time ({@code Wind.at}, at the client — {@code ClientAir}), and {@code time} changes only the
     * time of day. The client takes {@link #airTime} ({@link #NEAR_GAME_TIME} unless {@code air} chose another) at once (the blast packet — in this same tick), the server
     * — with its own task, and sends it to all.
     */
    private void sameAir(Minecraft mc) {
        long t = airTime;
        mc.level.setGameTime(t);
        onServer(false, s -> {
            var world = s.overworld();
            ((net.minecraft.world.level.storage.ServerLevelData) world.getLevelData()).setGameTime(t);
            s.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(world.getGameTime(),
                    world.getDayTime(), world.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        });
    }

    /**
     * Blast packet {@code blast} only at the client, through the same entry as from the server; ground — whatever is
     * under the point (grass or pond).
     */
    private void blast(ClientLevel level, SandboxCommand c) {
        WeaponType w = c.weapon();
        int kind = blastKind(w);
        int n = c.args().size() - (c.water() ? 1 : 0);
        Vec3 ground = new Vec3(site.x, GROUND + 1, site.z), pos = ground.add(0, n > 2 ? c.number(2) : 0, 0);
        // material — as at the server: at the strike point (roof, paving), by the server's world (the client has no far
        // chunk — the
        // server has it, and the packet carries its material)
        GroundMaterial mat = sampleOnServer(level, BlockPos.containing(pos));
        long seed = n > 1 ? c.seedAt(1) : 1;
        // the same entry as the server's packet (ClientHooks): the blast picture and sound — as in the game
        ClientHooks.get().blast(new S2C.Blast(kind, pos, mat.ordinal(), (float) ground.y, seed, Optional.empty(), w.id(), S2C.Blast.DOWN, false,
                supportOnServer(pos, w.spec().charge()), ua.zentix.incoming.warhead.StrikeShow.NONE, aroundOnServer(pos)));
        begin();
    }

    /**
     * Support along the strike axis, as the server sends it in the blast packet ({@code Warheads.support}: a roof over
     * a void — a slab): at the integrated server — its task; without it — none (picture by material).
     */
    private static Optional<S2C.Blast.Support> supportOnServer(Vec3 pos, double tnt) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null || !(tnt > 0)) return Optional.empty();
        try {
            return server.submit(() -> ua.zentix.incoming.warhead.Warheads.support(server.overworld(), pos, tnt, S2C.Blast.DOWN, null))
                    .get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * The surroundings the server sends with a blast ({@code StrikeClouds.around}: the columns around it as the server has them;
     * the client's own chunks first): at the integrated server — its task; without it — none.
     */
    private static Optional<S2C.Blast.Around> aroundOnServer(Vec3 pos) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return Optional.empty();
        try {
            return server.submit(() -> ua.zentix.incoming.strike.StrikeClouds.around(server.overworld(), pos)).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return Optional.empty();
        }
    }

    /**
     * Material under the point, as the server takes it ({@code GroundMaterial.sample} in the server thread): at the
     * integrated server — its task (the client waits a tick); without it — by the client's world.
     */
    private static GroundMaterial sampleOnServer(ClientLevel level, BlockPos at) {
        net.minecraft.client.server.IntegratedServer server = Minecraft.getInstance().getSingleplayerServer();
        if (server == null) return GroundMaterial.sample(level, at);
        try {
            return server.submit(() -> GroundMaterial.sample(server.overworld(), at)).get(2, java.util.concurrent.TimeUnit.SECONDS);
        } catch (Exception e) {
            return GroundMaterial.sample(level, at);
        }
    }

    /** Effect started in this tick: frame and sound clocks. */
    private void begin() {
        begin(tick);
    }

    /** Effect starts at tick {@code at} (not before it): frame and sound clocks from it. */
    private void begin(int at) {
        pending = null;
        clock = "effect start";
        effectTick = at;
        gameOffset = Minecraft.getInstance().level.getGameTime() - tick;
        lost = 0;
        Incoming.LOG.info("SANDBOX effect {} at {} tick {} (now {}) audio {}", pendingCmd, xyz(site), at, tick, audioBytes());
        capture = armed;
        armed = null;
        if (capture != null && capture.film != null) {
            sameSky();
            filmTime = gameOffset;
            filming = true;
        }
        if (capture != null) {
            // the first frame is already in the past (the detonation is closer than the frames before the front) —
            // sound from this tick, frames — now (their
            // real time — age in capture.json)
            int first = at + (int) Math.round(capture.audioFrom * 20);
            if (first < tick) {
                Incoming.LOG.warn("SANDBOX frames before {} s are already past (the front comes in {} s): taken now, see age",
                        String.format(Locale.ROOT, "%.2f", (tick - at) / 20.0), String.format(Locale.ROOT, "%.2f", (at - tick) / 20.0));
            }
            capture.audioTick = Math.max(tick, first);
            if (tick >= capture.audioTick) capture.audioStart = audioBytes();
        } else {
            finish("ok " + pendingCmd);
        }
    }

    private void advance(Minecraft mc) {
        if (waitUntil >= 0 && tick >= waitUntil) {
            waitUntil = -1;
            finish("ok");
        }
        // time has come (a packet without a day change writes 0 as 1 — tolerance of a tick)
        if (timeWait >= 0 && Math.floorMod(mc.level.getDayTime() - timeWait, 24000L) <= 1) {
            timeWait = -1;
            finish("ok");
        } else if (timeWait >= 0 && tick - timeSince > 40) {
            // the packet takes a tick or two; not arrived within 2 s — the day change was switched on or the server did
            // not accept the command
            timeWait = -1;
            finish("error time did not reach the client within 2 s: " + mc.level.getDayTime() % 24000);
        }
        if (pending != null) {
            if (serverError != null) {
                pending = null;
                finish("error " + serverError);
                return;
            }
            switch (pending) {
                case SITE -> siteReady(mc);
                case SERVER -> {
                    if (serverDone) {
                        if (pendingCmd.verb() == SandboxCommand.Verb.NUKE) pending = Pending.NUKE;
                        else begin();
                    }
                }
                case NUKE -> {
                    var fresh = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().stream().filter(a -> !knownNukes.contains(a.d.id())).findFirst();
                    if (fresh.isPresent()) {
                        if (pendingCmd.near()) frontAtHouses(fresh.get());
                        else begin();
                    }
                }
                case LAUNCH, FLIGHT -> watchFlight(mc);
                case APPROACH -> watchApproach();
                case SAM -> watchSam();
                case POND -> {
                    if (mc.level.getFluidState(BlockPos.containing(site).atY(GROUND)).isSource()) {
                        if (pendingCmd.verb() == SandboxCommand.Verb.RAID) raidStart(mc, pendingCmd);
                        else blast(mc.level, pendingCmd);
                    }
                }
            }
            if (pending != null && tick - pendingSince > FLIGHT_LIMIT) {
                pending = null;
                finish("error did not wait for the effect to start within " + FLIGHT_LIMIT + " ticks");
            }
        }
        Capture cap = capture;
        if (cap != null && cap.audioStart < 0 && effectTick >= 0 && tick >= cap.audioTick) cap.audioStart = audioBytes();
        if (cap != null && effectTick >= 0 && cap.next >= cap.times.length && tick >= cap.audioTick + Math.round(cap.wavSeconds * 20) + 10) {
            capture = null;
            write(cap.out.resolve("capture.json"), json(cap));
            if (cap.film != null) {
                filming = false;
                String error = cap.film.close();
                finish(error == null ? "ok " + cap.out : "error " + error);
                return;
            }
            // the take's last blast at the ear: what its WAV is measured against
            String sound = ua.zentix.incoming.client.sound.BlastSounds.describe();
            if (!sound.isEmpty()) Incoming.LOG.info("SANDBOX sound {}", sound);
            // the next command may be a frame take: answer once the window is its size again
            quiet(false);
            afterRestore("ok " + cap.out);
        }
        if (restoring) {
            var target = mc.getMainRenderTarget();
            boolean back = target.width == mc.getWindow().getWidth() && target.height == mc.getWindow().getHeight()
                    && mc.getWindow().getWidth() == quietSize[0] && mc.getWindow().getHeight() == quietSize[1];
            if (back || tick - restoreSince > 100) {
                restoring = false;
                String result = restoreResult;
                restoreResult = null;
                String error = "error window not restored to " + quietSize[0] + "x" + quietSize[1] + " after a sound-only take: "
                        + target.width + "x" + target.height + " (tools/sandbox.sh restart)";
                if (!back) Incoming.LOG.error("SANDBOX {}", error);
                if (result != null) finish(back ? result : error);
            }
        }
    }

    /**
     * A command failed, from the inbox or chat (a typo in the effect, an effect that did not start): an armed take would
     * wait for a later, unrelated effect, and a sound-only one would keep the window small.
     */
    private void failed() {
        if (armed == null) return;
        armed = null;
        if (capture == null) {
            quiet(false);
            pace(20);
        }
    }

    /**
     * A frame is taken only at the window's own size: after a quiet take (sound only) until the frame is back to the size
     * it had, whatever path armed the take; a frame due meanwhile waits for the restored size.
     */
    private boolean fullSize(Minecraft mc) {
        if (quiet == null && quietSize[0] == 0) return true;
        var target = mc.getMainRenderTarget();
        return quiet == null && target.width == quietSize[0] && target.height == quietSize[1];
    }

    /** Result now, or once a window restore in progress ends ({@link #restoring}). */
    private void afterRestore(String result) {
        if (restoring) restoreResult = result;
        else finish(result);
    }

    /** Window size and frame limit to return to after a quiet take. */
    private final int[] quietSize = new int[2];
    private int quietFps;

    /** Sound-only take: minimal window and frame limit ({@link #quiet}); false restores both. */
    private void quiet(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        long window = mc.getWindow().getWindow();
        if (on && quiet == null) {
            // still shrinking back from the previous quiet take: its saved size is the window's own
            quiet = restoring ? new int[] {quietSize[0], quietSize[1], quietFps}
                    : new int[] {mc.getWindow().getWidth(), mc.getWindow().getHeight(), mc.options.framerateLimit().get()};
            quietFps = quiet[2];
            restoring = false;
            quietSize[0] = quiet[0];
            quietSize[1] = quiet[1];
            Incoming.LOG.info("SANDBOX quiet take: window {}x{} → {}x{}, max fps {} → {}", quiet[0], quiet[1], QUIET_W, QUIET_H, quiet[2], QUIET_FPS);
            mc.options.framerateLimit().set(QUIET_FPS);
            // the client window fills the nested screen and the compositor keeps a maximized window's size: restore first
            org.lwjgl.glfw.GLFW.glfwRestoreWindow(window);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(window, QUIET_W, QUIET_H);
        } else if (!on && quiet != null) {
            Incoming.LOG.info("SANDBOX quiet take over: window {}x{}, max fps {}", quiet[0], quiet[1], quiet[2]);
            mc.options.framerateLimit().set(quiet[2]);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(window, quiet[0], quiet[1]);
            quiet = null;
            restoring = true;
            restoreSince = tick;
        }
    }

    /** Fixed eye-height view and shelter in the sandbox only; shared unchanged by main/branch captures. */
    private void flashCameraSetup(SandboxCommand c) {
        String shelter = c.args().get(2);
        boolean buried = shelter.equals("sealed") || shelter.equals("torch");
        int x = (int) site.x, z = (int) site.z, floor = buried ? GROUND - 6 : GROUND;
        camDist = 0;
        camHeight = floor - GROUND + 1.62;
        camBearing = 0;
        camLook = 8;
        onServer(false, server -> {
            String me = Minecraft.getInstance().player.getGameProfile().getName();
            run(server, "gamemode spectator " + me);
            run(server, "tp %s %.2f %.2f %.2f 180 -12".formatted(me, site.x + 0.5, floor + 1.0, site.z + 0.5));
        });
        paved = -1;
        Minecraft.getInstance().options.hideGui = false;
    }

    /**
     * New site of a real blast: wait until the ground is ready at the client and at the server — then the blast or
     * detonation.
     */
    private void siteReady(Minecraft mc) {
        if (tick - pendingSince < 40 || !aroundLoaded(mc)) return;
        // the point is in draw distance — and its ground is at the client; the nuke beyond draw distance the server
        // loads itself (NuclearTickets)
        BlockPos s = BlockPos.containing(site);
        if (mc.player.position().distanceTo(site) < mc.options.getEffectiveRenderDistance() * 16 - 32 && !loaded(mc, s)) return;
        SandboxCommand c = pendingCmd;
        if (c.verb() == SandboxCommand.Verb.LAB) {
            if (paved < 0) {
                paved = tick;
                onServer(false, server -> SandboxLab.scene(c.args().getFirst()).build(server.overworld(), s));
            } else if (tick - paved >= 40 && mc.levelRenderer.hasRenderedAllSections()) {
                paved = -1;
                pending = Pending.SERVER;
                onServer(true, server -> SandboxLab.scene(c.args().getFirst()).start(server.overworld(), s));
            }
            return;
        }
        if (airReal && c.verb() == SandboxCommand.Verb.REAL && airSetFor != pendingSince) {
            // {@code air … real}: the server strike in the same air in every run and on every branch (seek and
            // late-join takes compare with a live take of another run)
            airSetFor = pendingSince;
            sameAir(mc);
        }
        if (c.flashCamera()) {
            if (paved < 0) {
                paved = tick;
                String shelter = c.args().get(2);
                boolean buried = shelter.equals("sealed") || shelter.equals("torch");
                int x = (int) site.x, z = (int) site.z, floor = buried ? GROUND - 6 : GROUND;
                onServer(false, server -> {
            // Six-block shell puts the chamber ceiling three full blocks below the grass surface.
            if (!shelter.equals("open")) {
                run(server, "fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x - 5, floor, z - 5, x + 5, floor + 5, z + 5));
                run(server, "fill %d %d %d %d %d %d minecraft:air".formatted(x - 3, floor + 1, z - 3, x + 3, floor + 3, z + 3));
                if (shelter.equals("window")) run(server, "fill %d %d %d %d %d %d minecraft:air".formatted(x - 1, floor + 2, z - 5, x + 1, floor + 3, z - 4));
                if (shelter.equals("torch")) run(server, "setblock %d %d %d minecraft:torch".formatted(x + 2, floor + 1, z - 2));
            }
                });
                return;
            }
            if (tick - paved < 40) return;
            // Wait for propagated skylight, not merely block packets; shuttered chamber must be genuinely sealed.
            BlockPos eye = BlockPos.containing(mc.player.getEyePosition());
            int sky = mc.level.getBrightness(net.minecraft.world.level.LightLayer.SKY, eye);
            String shelter = c.args().get(2);
            if ((shelter.equals("sealed") || shelter.equals("torch")) && sky != 0) return;
            if ((shelter.equals("open") || shelter.equals("window")) && sky == 0) return;
            int kt = (int) c.number(0);
            double range = kt == 1000 ? 4550 : 1400, hob = 240 * Math.cbrt(kt);
            var d = new ua.zentix.incoming.nuclear.Detonation(NEAR_ID,
                    new Vec3(site.x, GROUND + 1 + hob, site.z - range), GROUND + 1, kt, false,
                    mc.level.getGameTime(), 0, 5, 20_000, NEAR_ID, 1, false, 0.35f)
                    .withDayTime(mc.level.getDayTime()).withFires(false).withRain(false);
            ClientHooks.get().nukeDetonation(new S2C.NukeDetonation(d, 0));
            Incoming.LOG.info("SANDBOX flash-camera {} sky {} block {} eye {} burst {}", shelter, sky,
                    mc.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK, eye), mc.player.getEyePosition(), d.burst());
            mc.gui.getChat().clearMessages(false);
            paved = -1;
            begin();
            return;
        }
        if ((c.masonry() || c.town() || c.street() || c.substation() || c.block() || c.sealed() || c.on() != null || c.pit() > 0) && paved < 0) {
            // city: paving around, not lawn; a sealed room: its walls and roof; the client must get them before the
            // blast packet (dust ground and sound paths — at the client)
            paved = tick;
            if (c.substation()) {
                server("setblock %d %d %d incoming:substation".formatted(s.getX() + 2, GROUND + 1, s.getZ()));
            } else if (c.sealed()) {
                BlockPos o = BlockPos.containing(site.x, GROUND + 1, site.z);
                onServer(false, server -> buildSealed(server, o));
            } else if (c.pit() > 0) {
                onServer(false, server -> digPit(server, BlockPos.containing(site), c.pit()));
            } else if (c.on() != null) {
                // two fills: 97 × 97 × 3 fits vanilla's fill limit
                for (int y = GROUND; y > GROUND - 6; y -= 3) server("fill %d %d %d %d %d %d minecraft:%s".formatted(
                        s.getX() - 48, y - 2, s.getZ() - 48, s.getX() + 48, y, s.getZ() + 48, c.on()));
            } else {
                server("fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(s.getX() - 48, GROUND, s.getZ() - 48, s.getX() + 48, GROUND, s.getZ() + 48));
            }
            return;
        }
        if ((c.masonry() || c.town() || c.street() || c.substation() || c.block() || c.sealed() || c.on() != null || c.pit() > 0) && tick - paved < 20) return;
        paved = -1;
        pending = Pending.SERVER;
        knownNukes.clear();
        also.clear();
        ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().forEach(a -> knownNukes.add(a.d.id()));
        Vec3 at = c.near() ? new Vec3(site.x, GROUND + 1, site.z - c.nearRange()) : new Vec3(site.x, GROUND + 1, site.z);
        onServer(true, server -> {
            if (c.verb() == SandboxCommand.Verb.SURFACE) {
                BlockPos floor = new BlockPos((int) Math.floor(site.x), GROUND, (int) Math.floor(site.z));
                String material = c.args().size() > 1 && c.args().get(1).equals("gray") ? "gray_concrete" : "black_concrete";
                run(server, "fill %d %d %d %d %d %d minecraft:%s".formatted(
                        floor.getX() - 16, GROUND, floor.getZ() - 5, floor.getX() + 16, GROUND, floor.getZ() + 5, material));
                var world = server.overworld();
                ua.zentix.incoming.warhead.SurfaceDamage.mark(world, floor, world.getBlockState(floor), c.number(0));
                return;
            }
            if (c.verb() == SandboxCommand.Verb.REAL) {
                // {@code air … real}: the same strike in every run, crater and fragments included (warheads seed from the world)
                if (airReal) server.overworld().random.setSeed(REAL_SEED);
                if (c.deck() > 0) buildBridge(server, BlockPos.containing(site), c.deck(), c.concrete() ? "gray_concrete" : "stone");
                if (c.paved()) {
                    BlockPos o = BlockPos.containing(site);
                    run(server, "fill %d %d %d %d %d %d minecraft:black_concrete".formatted(
                            o.getX() - 16, GROUND, o.getZ() - 5, o.getX() + 16, GROUND, o.getZ() + 5));
                }
                // at the plank house: a strike into the ground at its wall facing the camera (house — from x + 4 to x +
                // 12, z ± 3, roof — planks at
                // 5 above the ground) or into the middle of its roof (top of the planks — 6 above the ground)
                // or into the middle of the roof of the stone brick house (x − 12 … x − 4, z ± 4), the roof there is a
                // concrete slab one metre above
                // the room's void (the stone ceiling of the house is removed: with it the roof is 2 m, and the Shahed
                // does not break through it), top — 8 above the ground
                if (c.houses() || c.roof() || c.masonry()) buildHouses(server, BlockPos.containing(site));
                if (c.town()) buildTown(server, BlockPos.containing(site));
                if (c.street()) {
                    buildTown(server, BlockPos.containing(site));
                    lamps(server, BlockPos.containing(site));
                }
                if (c.town() || c.field()) markers(server, BlockPos.containing(site));
                if (c.rounds() > 1) {
                    // a salvo: the rounds at once at the side streets' crossings, none in the marker street (x −3…2)
                    for (int i = 0; i < c.rounds(); i++) SandboxStrikes.detonate(server.overworld(), c.weapon(), at.add(SALVO_AT[i][0], 0, SALVO_AT[i][1]));
                    return;
                }
                if (c.block()) buildBlock(server, BlockPos.containing(site));
                if (c.masonry()) {
                    BlockPos o = BlockPos.containing(site);
                    run(server, "fill %d %d %d %d %d %d minecraft:air".formatted(o.getX() - 11, o.getY() + 6, o.getZ() - 3,
                            o.getX() - 5, o.getY() + 6, o.getZ() + 3));
                    run(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(o.getX() - 12, o.getY() + 7, o.getZ() - 4,
                            o.getX() - 4, o.getY() + 7, o.getZ() + 4));
                }
                for (int i = 1; i < c.pitRounds(); i++)
                    SandboxStrikes.detonate(server.overworld(), c.weapon(), at.add(SALVO_AT[i % SALVO_AT.length][0] * 0.1, -c.pit(), SALVO_AT[i % SALVO_AT.length][1] * 0.1));
                SandboxStrikes.detonate(server.overworld(), c.weapon(),
                        c.houses() ? at.add(8, 0, 5) : c.roof() ? at.add(8, 6, 0) : c.masonry() ? at.add(-8, 8, 0)
                                : c.block() ? at.add(-4, 1, 3.5) : c.pit() > 0 ? at.add(0, -c.pit(), 0) : at);
                return;
            }
            if (c.near()) {
                if (c.nearTown()) {
                    BlockPos o = BlockPos.containing(site);
                    run(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(o.getX() - 48, GROUND, o.getZ() - 48, o.getX() + 48, GROUND, o.getZ() + 48));
                    buildTown(server, o);
                } else {
                    buildHouses(server, BlockPos.containing(site));
                    furnish(server, BlockPos.containing(site));
                }
                if (c.dry()) savanna(server, BlockPos.containing(site), 160);
                sameDetonationNumber(server);
                sameGameTime(server, at);
            }
            run(server, String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d %s", at.x, at.y, at.z, (int) c.number(0),
                    c.air() ? "air" : "ground"));
        });
        // nuke … also: the further detonations on the client's tick clock (world ticks: a paused client waits with them)
        for (double[] a : c.also()) {
            String order = String.format(Locale.ROOT, "incoming nuke now at %.1f %.1f %.1f %d %s", at.x + a[0], at.y, at.z + a[1],
                    (int) c.number(0), c.air() ? "air" : "ground");
            also.add(new Object[] {tick + (int) Math.round(a[2] * 20), order});
        }
    }

    /**
     * The bowl of {@code real … pit <d>} at floor point {@code o}: a spherical cap d deep and 1.5 d in radius, each column dug
     * down to it, 20 ticks before the charge (the client holds the crater, as after earlier bombs on one spot).
     */
    private static void digPit(MinecraftServer server, BlockPos o, int d) {
        double r = 1.5 * d, sphere = (r * r + d * d) / (2.0 * d);
        for (int x = -(int) r; x <= r; x++)
            for (int z = -(int) r; z <= r; z++) {
                double q = x * x + z * z;
                if (q > r * r) continue;
                int floor = (int) Math.round(GROUND - d + sphere - Math.sqrt(sphere * sphere - q));
                if (floor < GROUND) run(server, "fill %d %d %d %d %d %d minecraft:air".formatted(o.getX() + x, floor + 1, o.getZ() + z,
                        o.getX() + x, GROUND, o.getZ() + z));
            }
    }

    /** Closed room for {@code real … sealed} around floor point {@code o} (the charge): see {@link SandboxCommand#sealed}. */
    private static void buildSealed(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        for (String cmd : List.of(
                "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(x - 6, y - 1, z - 6, x + 6, y + 3, z + 6),
                "fill %d %d %d %d %d %d minecraft:stone".formatted(x - 6, y + 4, z - 6, x + 6, y + 11, z + 6),
                "fill %d %d %d %d %d %d minecraft:air".formatted(x - 4, y, z - 4, x + 4, y + 3, z + 4))) {
            run(server, cmd);
        }
    }

    /**
     * Bridge for {@code real … deck}: a bed along X (13 m wide, water on the bottom) and across it a deck of stone,
     * thickness {@code deck} m, and 9 m wide flush with the ground; the strike — into the middle of the deck (the blast
     * point — on its top face).
     */
    private static void buildBridge(MinecraftServer server, BlockPos o, int deck, String material) {
        int x = o.getX(), y = GROUND, z = o.getZ();
        for (String c : List.of(
                "fill %d %d %d %d %d %d minecraft:air".formatted(x - 30, y - deck - 6, z - 6, x + 30, y, z + 6),
                "fill %d %d %d %d %d %d minecraft:water".formatted(x - 30, y - deck - 6, z - 6, x + 30, y - deck - 5, z + 6),
                "fill %d %d %d %d %d %d minecraft:%s".formatted(x - 4, y - deck + 1, z - 7, x + 4, y, z + 7, material))) {
            run(server, c);
        }
    }

    /**
     * Site of the k-th run of the nuke near the camera (point — midway between the houses, on the ground): the
     * threshold spread there is the same.
     */
    static Vec3 nearSite(int k) {
        return new Vec3(NEAR_X0 + (long) k * NEAR_DX + 0.5, GROUND + 1, NEAR_Z0 + (long) k * NEAR_DZ + 0.5);
    }

    /**
     * Houses and oaks of the {@code debris} scene (ClientScenario.debrisEvents): a stone brick house with glass panels
     * facing the viewer and the blast, and a plank roof; a plank house with glass; oaks — even crowns (in the scenario
     * — {@code place feature}: random shape).
     */
    private static void buildHouses(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        List<String> build = new ArrayList<>(List.of(
                "fill %d %d %d %d %d %d minecraft:stone_bricks hollow".formatted(x - 12, y, z - 4, x - 4, y + 6, z + 4),
                "fill %d %d %d %d %d %d minecraft:glass_pane".formatted(x - 10, y + 2, z + 4, x - 6, y + 3, z + 4),
                "fill %d %d %d %d %d %d minecraft:glass_pane".formatted(x - 10, y + 2, z - 4, x - 6, y + 3, z - 4),
                "fill %d %d %d %d %d %d minecraft:oak_planks".formatted(x - 12, y + 7, z - 4, x - 4, y + 7, z + 4),
                "fill %d %d %d %d %d %d minecraft:oak_planks hollow".formatted(x + 4, y, z - 3, x + 12, y + 5, z + 3),
                "fill %d %d %d %d %d %d minecraft:glass".formatted(x + 6, y + 2, z + 3, x + 10, y + 3, z + 3),
                "fill %d %d %d %d %d %d minecraft:glass".formatted(x + 6, y + 2, z - 3, x + 10, y + 3, z - 3)));
        for (int[] t : new int[][]{{x - 8, z + 12}, {x + 8, z + 12}, {x, z - 14}}) build.addAll(oak(t[0], y, t[1]));
        for (String c : build) run(server, c);
    }

    /**
     * Dry fuel at the {@code nuke … near} houses ({@link #buildHouses}): bookshelves and wool two blocks behind the stone house's
     * north (blast-facing) panes at pane height, wool behind the plank house's north glass, and hay bales in the open — what the
     * flash can set burning ({@code Kindling}); the rest of the scene is green turf, oaks and wood.
     */
    private static void furnish(MinecraftServer server, BlockPos o) {
        int x = o.getX(), y = o.getY(), z = o.getZ();
        for (String c : List.of(
                "fill %d %d %d %d %d %d minecraft:bookshelf".formatted(x - 10, y + 1, z - 2, x - 8, y + 2, z - 2),
                "fill %d %d %d %d %d %d minecraft:white_wool".formatted(x - 7, y + 1, z - 2, x - 6, y + 2, z - 2),
                "fill %d %d %d %d %d %d minecraft:oak_planks".formatted(x + 6, y + 1, z - 1, x + 10, y + 1, z - 1),
                "fill %d %d %d %d %d %d minecraft:red_wool".formatted(x + 6, y + 2, z - 1, x + 10, y + 2, z - 1),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 2, y + 1, z + 8),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 2, y + 1, z + 9),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 16, y + 1, z + 6),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 16, y + 1, z + 6),
                "setblock %d %d %d minecraft:hay_block".formatted(x - 18, y + 1, z - 8),
                "setblock %d %d %d minecraft:hay_block".formatted(x + 18, y + 1, z - 8))) run(server, c);
    }

    /** Savanna (cured grass) over a square of half-side {@code r} around {@code o}, like {@code /fillbiome} without its volume limit. */
    private static void savanna(MinecraftServer server, BlockPos o, int r) {
        var level = server.overworld();
        var biome = level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                .getHolderOrThrow(net.minecraft.world.level.biome.Biomes.SAVANNA);
        List<net.minecraft.world.level.chunk.ChunkAccess> changed = new ArrayList<>();
        for (int cx = (o.getX() - r) >> 4; cx <= (o.getX() + r) >> 4; cx++) {
            for (int cz = (o.getZ() - r) >> 4; cz <= (o.getZ() + r) >> 4; cz++) {
                var chunk = level.getChunk(cx, cz);
                chunk.fillBiomesFromNoise((x, y, z, sampler) -> biome, level.getChunkSource().randomState().sampler());
                chunk.setUnsaved(true);
                changed.add(chunk);
            }
        }
        level.getChunkSource().chunkMap.resendBiomesForChunks(changed);
        Incoming.LOG.info("SANDBOX savanna: {} chunks", changed.size());
    }

    /**
     * Block {@code real … town}: stone brick houses 10×10 m and 12 m high, streets 6 m wide along X and Z, the point —
     * at the crossroads (streets — at ±3 m from it), ±48 m.
     */
    private static void buildTown(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        for (int i = -3; i <= 2; i++) {
            for (int j = -3; j <= 2; j++) {
                int x0 = o.getX() + 3 + 16 * i, z0 = o.getZ() + 3 + 16 * j;
                run(server, "fill %d %d %d %d %d %d minecraft:stone_bricks".formatted(x0, y, z0, x0 + 9, y + 11, z0 + 9));
            }
        }
    }

    /**
     * Rounds of {@code real … town|field <count>} from the point: crossings of the side streets (x ±16) with the cross
     * streets and the main street's far ends, 16 m and more from the marker street, around the camera 15 m south: a B-2
     * salvo's dust around the eye with the markers standing.
     */
    private static final double[][] SALVO_AT = {{-16, 0}, {16, 0}, {-16, 16}, {16, 16}, {-16, -16}, {16, -16}, {-32, 0}, {32, 0},
            {-16, 32}, {16, 32}, {-16, -32}, {16, -32}};

    /** Lamp posts on the kerbs of the two streets through {@code o}, 16 m apart, none within 16 m of it. */
    private static void lamps(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        for (int d = -44; d <= 44; d += 16) {
            if (Math.abs(d) < 16) continue;
            for (int[] at : new int[][] {{-3, d}, {2, d}, {d, -3}, {d, 2}}) {
                run(server, "fill %d %d %d %d %d %d minecraft:chain".formatted(o.getX() + at[0], y, o.getZ() + at[1], o.getX() + at[0], y + 3, o.getZ() + at[1]));
                run(server, "setblock %d %d %d minecraft:lantern".formatted(o.getX() + at[0], y + 4, o.getZ() + at[1]));
            }
        }
    }

    /** Contrast markers of {@code real … town|field}. */
    private static void markers(MinecraftServer server, BlockPos o) {
        int y = GROUND + 1;
        // contrast markers along the street x −3…2 for the camera 15 m south ({@code cam 15 1.6 0 1.6}): a white and a black
        // concrete column side by side, 3 m tall, faces 4.5, 9.5, 24.5, 39.5 and 59.5 m from the eye, on the right (x 1, 2)
        // and left (x −3, −2) kerb and the farthest mid-street (x −1, 0), none hiding another; their contrast against
        // clear air gives the transmittance by distance inside the dust
        int[][] markers = {{10, 1}, {5, -3}, {-10, 1}, {-25, -3}, {-45, -1}};
        for (int[] m : markers) {
            int x = o.getX() + m[1], z = o.getZ() + m[0];
            run(server, "fill %d %d %d %d %d %d minecraft:white_concrete".formatted(x, y, z, x, y + 2, z));
            run(server, "fill %d %d %d %d %d %d minecraft:black_concrete".formatted(x + 1, y, z, x + 1, y + 2, z));
        }
    }

    /**
     * Block {@code real … block}: four storeys of 4 m (3 m of brick wall, a concrete slab) over x − 8 … x + 7, z … z + 7, a
     * brick cross wall at x, glass windows every third metre of the long walls; the same block as {@code CollapseGameTests}.
     */
    private static void buildBlock(MinecraftServer server, BlockPos o) {
        int x0 = o.getX() - 8, x1 = o.getX() + 7, z0 = o.getZ(), z1 = o.getZ() + 7;
        for (int s = 0; s < 4; s++) {
            int b = GROUND + 4 * s;
            run(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z0, x1, b + 3, z0));
            run(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z1, x1, b + 3, z1));
            run(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x0, b + 1, z0, x0, b + 3, z1));
            run(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(x1, b + 1, z0, x1, b + 3, z1));
            run(server, "fill %d %d %d %d %d %d minecraft:bricks".formatted(o.getX(), b + 1, z0, o.getX(), b + 3, z1));
            for (int x = x0 + 2; x < x1; x += 3) {
                run(server, "setblock %d %d %d minecraft:glass".formatted(x, b + 2, z0));
                run(server, "setblock %d %d %d minecraft:glass".formatted(x, b + 2, z1));
            }
            run(server, "fill %d %d %d %d %d %d minecraft:gray_concrete".formatted(x0, b + 4, z0, x1, b + 4, z1));
        }
    }

    /**
     * Oak of 5 logs: two layers of 5×5 crown without corners on the 3rd and 4th log, on top 3×3 and a cross — as the
     * vanilla oak.
     */
    private static List<String> oak(int x, int y, int z) {
        String leaves = "minecraft:oak_leaves[persistent=true]";
        return List.of(
                "fill %d %d %d %d %d %d %s".formatted(x - 2, y + 3, z - 1, x + 2, y + 4, z + 1, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 3, z - 2, x + 1, y + 4, z + 2, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 5, z - 1, x + 1, y + 5, z + 1, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x - 1, y + 6, z, x + 1, y + 6, z, leaves),
                "fill %d %d %d %d %d %d %s".formatted(x, y + 6, z - 1, x, y + 6, z + 1, leaves),
                "fill %d %d %d %d %d %d minecraft:oak_log".formatted(x, y, z, x, y + 4, z));
    }

    /**
     * Number of the next detonation — {@link #NEAR_ID}: wind and the scenario's detonation seed — by number, the same
     * for every run. The counter is closed ({@code NuclearEvents.nextId}, the game does not need a foreign number) —
     * only here, by reflection. An operator's {@code incoming clear} keeps earlier detonations' ruins settling under
     * their numbers ({@code NuclearEvents.Cleared}), so the take first forgets them as a fresh world
     * ({@code NuclearStrikes.resetForTest}): the number then matches nobody's, and the take's fires and settlement pass
     * are its own.
     */
    private static void sameDetonationNumber(MinecraftServer server) {
        ua.zentix.incoming.nuclear.NuclearStrikes.resetForTest(server.overworld());
        try {
            var f = ua.zentix.incoming.nuclear.NuclearEvents.class.getDeclaredField("nextId");
            f.setAccessible(true);
            f.setInt(ua.zentix.incoming.nuclear.NuclearEvents.get(server.overworld()), NEAR_ID);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("detonation number not set", e);
        }
    }

    /**
     * Game time — {@link #NEAR_GAME_TIME} (to all players — a time packet, as in the {@code firestorm} scenario skip),
     * and the ground of the epicentre — ready now (flat world, milliseconds; a sandbox, not the game): the detonation
     * runs in this same tick ({@code NuclearStrikes.detonateNow}), not deferred until the ground loads — and the wind
     * at the moment of detonation is the same.
     */
    private static void sameGameTime(MinecraftServer server, Vec3 burst) {
        var level = server.overworld();
        level.getChunk(BlockPos.containing(burst));
        ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(NEAR_GAME_TIME);
        server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(),
                level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
    }

    /**
     * The detonation near the camera has come: the effect's start — the front's arrival at the houses by the client's
     * detonation clock, as in the {@code debris} scenario.
     */
    private void frontAtHouses(ua.zentix.incoming.client.nuclear.ClientNuclear.Active a) {
        Vec3 houses = site.add(0, 2, 0);
        double wait = a.d.arrivalTicks(houses.distanceTo(a.d.burst())) - a.ticks(0);
        Incoming.LOG.info("SANDBOX near: burst {}, wave {} of sound, front at the houses in {} ticks", xyz(a.d.burst()), a.d.wave(), Math.round(wait));
        begin(tick + (int) Math.round(wait));
        clock = String.format(Locale.ROOT, "front at the houses (burst %.2f s earlier)", (wait + a.ticks(0)) / 20.0);
    }

    private static boolean loaded(Minecraft mc, BlockPos at) {
        return mc.level.getChunkSource().hasChunk(at.getX() >> 4, at.getZ() >> 4);
    }

    /**
     * The ground in draw distance around the camera has reached the client (at a new site chunks take a second or two):
     * otherwise the first frames of the effect — without ground, in fog colour (nuke frames at 0.5–1 s).
     */
    private static boolean aroundLoaded(Minecraft mc) {
        BlockPos at = mc.player.blockPosition();
        int r = Math.max(1, mc.options.getEffectiveRenderDistance() - 1);
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz <= r * r && !mc.level.getChunkSource().hasChunk((at.getX() >> 4) + dx, (at.getZ() >> 4) + dz)) return false;
            }
        }
        return true;
    }

    /** Launch of the SAM air-defence missile ({@code sam}): from its first movement; {@code track on} follows it. */
    private void watchSam() {
        double[] at = new double[3];
        if (projectile == null) {
            for (FlightTrack t : FlightTracks.interceptors()) {
                if (t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
                projectile = t;
                firstSeen = new Vec3(at[0], at[1], at[2]);
                Incoming.LOG.info("SANDBOX interceptor seen at {}", xyz(firstSeen));
                break;
            }
            return;
        }
        if (projectile.predict(FlightTracks.now() - 1, at) && firstSeen.distanceTo(new Vec3(at[0], at[1], at[2])) > 0.3) begin();
    }

    /** Launch — from the projectile's first movement at the point; flyby — at the moment it is closest to it. */
    private void watchFlight(Minecraft mc) {
        double[] at = new double[3];
        if (projectile == null || projectile.isDead()) {
            projectile = null;
            double best = Double.MAX_VALUE;
            for (FlightTrack t : FlightTracks.all()) {
                if (t.weapon != pendingCmd.weapon() || t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
                double d = site.distanceToSqr(at[0], at[1], at[2]);
                if (d < best) {
                    best = d;
                    projectile = t;
                }
            }
            if (projectile == null || !projectile.predict(FlightTracks.now() - 1, at)) return;
            firstSeen = new Vec3(at[0], at[1], at[2]);
            Incoming.LOG.info("SANDBOX projectile seen at {}", xyz(firstSeen));
        }
        if (!projectile.predict(FlightTracks.now() - 1, at)) return;
        Vec3 pos = new Vec3(at[0], at[1], at[2]);
        if (pending == Pending.LAUNCH) {
            if (pos.distanceTo(firstSeen) > 0.3) begin();
            return;
        }
        double d = pos.distanceTo(site);
        if (d > closest + 0.5 && closest < 400) {
            Incoming.LOG.info("SANDBOX closest {} blocks", String.format(Locale.ROOT, "%.0f", closest));
            begin();
        }
        closest = Math.min(closest, d);
    }

    /** {@code approach}: the clock starts when the nearest round of the weapon is within {@link SandboxCommand#APPROACH_LEG} of the point. */
    private void watchApproach() {
        double[] at = new double[3];
        for (FlightTrack t : FlightTracks.all()) {
            if (t.weapon != pendingCmd.weapon() || t.isDead() || !t.predict(FlightTracks.now() - 1, at)) continue;
            if (Math.hypot(at[0] - site.x, at[2] - site.z) <= SandboxCommand.APPROACH_LEG) {
                projectile = t;
                Incoming.LOG.info("SANDBOX approach: first round within {} blocks", SandboxCommand.APPROACH_LEG);
                begin();
                return;
            }
        }
    }

    // ---------------------------------------------------------------- frames

    /**
     * {@code track on}: before a frame the eye looks at the effect's projectile where it is on its path in this frame.
     */
    private void onFrameStart(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (filming && mc.level != null) mc.level.setGameTime(filmTime + tick);
        filmFrame = filming && filmDue();
        if (walk != 0 && effectTick >= 0 && mc.player != null) {
            if (walkAt == null) walkAt = mc.player.position();
            double t = (tick - effectTick + e.getPartialTick().getGameTimeDeltaPartialTick(true)) / 20.0;
            double yaw = Math.toRadians(mc.player.getYRot()), way = walk * Math.max(0, Math.min(t, walkUntil) - walkFrom);
            Vec3 to = walkAt.add(-Math.sin(yaw) * way, 0, Math.cos(yaw) * way);
            mc.player.setDeltaMovement(Vec3.ZERO);
            mc.player.setPos(to);
            mc.player.xo = mc.player.xOld = to.x;
            mc.player.yo = mc.player.yOld = to.y;
            mc.player.zo = mc.player.zOld = to.z;
        }
        if (turn != 0 && effectTick >= 0 && mc.player != null) {
            if (Float.isNaN(turnYaw)) turnYaw = mc.player.getYRot();
            double t = (tick - effectTick + e.getPartialTick().getGameTimeDeltaPartialTick(true)) / 20.0;
            float yaw = (float) (turnYaw + turn * Math.max(0, Math.min(t, turnUntil) - turnFrom));
            mc.player.setYRot(yaw);
            mc.player.yRotO = yaw;
        }
        FlightTrack p = projectile;
        if (!track || p == null || mc.player == null) return;
        double[] at = new double[3];
        if (!p.predict(FlightTracks.now() - 1 + e.getPartialTick().getGameTimeDeltaPartialTick(true), at)) return;
        Vec3 d = new Vec3(at[0], at[1], at[2]).subtract(mc.gameRenderer.getMainCamera().getPosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    private void onFrame(RenderFrameEvent.Post e) {
        drawn(e);
        if (!filming) return;
        org.lwjgl.opengl.GL11.glFinish();
        // the fraction is set anew at each frame: here it only has to give whole ticks, whatever up to a tick is lost between two frames
        ua.zentix.incoming.scenario.trailer.FrameClock.setPartial(.02f);
        ua.zentix.incoming.scenario.trailer.FrameClock.advanceNext(filmNext);
    }

    private void drawn(RenderFrameEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ready) return;
        lockstep(mc);
        if (feedWanted && feed == null) feed = VistaFeeds.connect(mc.level, FEED_CAMERA, FEED_SCREEN);
        if (feed != null) VistaFeeds.draw(feed);
        if (snap != null) {
            Path to = dir.resolve("out").resolve("snap").resolve(snap + ".png"); snap = null;
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) { Files.createDirectories(to.getParent()); image.writeToFile(to); finish("ok " + to); }
            catch (IOException ex) { finish("error " + ex); }
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        if (overlay) drawOverlay(mc, partial);
        long now = System.nanoTime();
        if (now < traceUntil && mc.player != null) {
            Incoming.LOG.info(String.format(Locale.ROOT, "SANDBOX trace %.3f s effect %.2f s yaw %.1f fps %d pall: %s", (now - traceStart) * 1e-9,
                    effectTick >= 0 ? (tick - effectTick + partial) / 20.0 : -1, mc.player.getYRot(), mc.getFps(),
                    ua.zentix.incoming.client.fx.layer.PallPass.trace()));
        }
        Capture cap = capture;
        if (cap == null || effectTick < 0 || cap.next >= cap.times.length) return;
        if (cap.film != null) {
            if (!filmFrame) return;
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                cap.film.add(image);
            } catch (IOException ex) {
                Incoming.LOG.error("SANDBOX film {} frame {}", cap.name, cap.next, ex);
            }
            cap.frames.add(String.format(Locale.ROOT, "{\"t\": %.3f, \"age\": %.3f, \"lost\": %d}", cap.times[cap.next], (tick - effectTick + partial) / 20.0, lost));
            cap.next++;
            return;
        }
        double t = cap.times[cap.next];
        if (cap.next < cap.days.length && cap.days[cap.next] >= 0 && cap.daySet != cap.next) {
            // this frame's time of day, set right after the previous frame: client at once, server so its periodic packet agrees
            cap.daySet = cap.next;
            long day = cap.days[cap.next];
            mc.level.setDayTime(day);
            onServer(false, s -> s.overworld().setDayTime(day));
        }
        // the first render whose age reaches the frame's second (at whole ticks frames jittered by a render interval)
        if ((tick - effectTick + partial) / 20.0 < t - 1e-4 || !fullSize(mc)) {
            // far from the next frame the world runs at full rate: pacing a whole 130 s take on llvmpipe (1–3 frames/s
            // with a mushroom in view) stretches it to tens of minutes; the last PACE_LEAD seconds settle the rate
            if (effectTick + Math.round(t * 20) - tick > PACE_LEAD * 20) paceFrame(FAR_FRAMES_PER_TICK);
            else paceFrame();
            return;
        }
        double age = (tick - effectTick + partial) / 20.0;
        String file = String.format(Locale.ROOT, "%s_%06.2fs.png", cap.name, t);
        NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
        Path to = cap.out.resolve(file);
        // written here, before the take can report done: an asynchronous write let `fx` return while the last PNG was
        // still being written, and a copy right after it was truncated (20.11, dusk-light-law); ~0.1 s per 1280×720 frame
        // on the render thread, after the frame's age is taken
        try (image) {
            image.writeToFile(to);
        } catch (IOException ex) {
            Incoming.LOG.error("SANDBOX frame {} not written", to, ex);
        }
        cap.frames.add(String.format(Locale.ROOT, "{\"t\": %.2f, \"age\": %.3f, \"lost\": %d, \"file\": \"%s\", \"fps\": %d}", t, age,
                lost, file, mc.getFps()));
        Incoming.LOG.info("SANDBOX shot {} age {} s (t = 0 at {}) fps {} day time {}; layer: {}; smoke: {}; flight: {}; air: {}; pall: {}", file, String.format(Locale.ROOT, "%.3f", age), clock, mc.getFps(),
                mc.level.getDayTime() % 24000,
                ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming(), ua.zentix.incoming.client.far.FarRenderer.describeSmoke(),
                ua.zentix.incoming.client.far.FarFlightView.describe(), ua.zentix.incoming.client.fx.ClientAir.now(),
                ua.zentix.incoming.client.nuclear.NukePall.describe());
        cap.next++;
        if (cap.next >= cap.times.length) pace(20);
        else paceFrame();
    }

    /**
     * CPU renderer (llvmpipe: 3–5 frames/s inside smoke): ticks would run ahead of frames, and a frame meant for second 1.0
     * came 0.29 s late. While frames are due the world runs at {@code /tick rate} giving about {@link #FRAMES_PER_TICK} frames
     * per tick from the measured frame time (the client follows a slower server rate); game time, physics and effects
     * are the same, only wall time stretches. GPU renderers are left at 20 ticks/s.
     */
    private void paceFrame() {
        paceFrame(Boolean.TRUE.equals(soft) ? FRAMES_PER_TICK : GPU_FRAMES_PER_TICK);
    }

    private void paceFrame(double framesPerTick) {
        if (!paced()) return;
        long now = System.nanoTime();
        if (paceLast != 0) {
            double frame = (now - paceLast) / 1e9;
            paceFrameS = paceFrameS == 0 ? frame : paceFrameS * 0.7 + frame * 0.3;
            pace(1 / (framesPerTick * paceFrameS));
        }
        paceLast = now;
    }

    /** Frames are due (armed or capturing), whatever the current rate: a fast stretch may have raised it to 20. */
    private boolean paced() {
        return armed != null && armed.film == null && armed.times.length > 0 || capture != null && capture.film == null && capture.next < capture.times.length;
    }

    /**
     * World rate, ticks/s (20 restores); command only on a change of more than a tenth. Any renderer: a GPU take with a frame
     * every 1/30 s writes each PNG on the render thread, and unpaced its effect runs several times ahead of the frames'
     * seconds; the preset arming rate holds the first frames too, before a measured rate exists (at 20 ticks/s the second
     * frame of a take whose first is due at once lands ~67 ms late).
     */
    private void pace(double rate) {
        // render thread: the GL context answers only there, and only after the window exists
        if (soft == null) soft = ua.zentix.matter.GpuWatch.software(com.mojang.blaze3d.platform.GlUtil.getRenderer());
        double r = Math.max(1, Math.min(20, rate));
        if (r == 20) {
            // leaving the pacing window: the next due frame measures afresh, not across the idle gap
            paceLast = 0;
            paceFrameS = 0;
        }
        if (r < 20 && Math.abs(r - paceRate) <= paceRate * 0.1) return;
        if (r == 20 && paceRate == 20) return;
        paceRate = r;
        // the manager itself, not /tick rate: the command's feedback would print into the frames' chat
        Incoming.LOG.info("SANDBOX tick rate {}", String.format(Locale.ROOT, "%.1f", r));
        onServer(false, srv -> srv.tickRateManager().setTickRate((float) r));
    }

    /** Whether this render is the film's next frame; sets the clock to its exact moment, or to a tick on if that is not reached yet. */
    private boolean filmDue() {
        Capture cap = capture;
        if (cap == null || effectTick < 0 || cap.next >= cap.times.length) return false;
        // a fast card outruns the server's 20 ticks/s: wait for it
        for (int i = 0; i < 5000 && !leaving && clientTicks - behind > 1; i++) java.util.concurrent.locks.LockSupport.parkNanos(1_000_000L);
        double partial = effectTick + cap.times[cap.next] * 20 - tick;
        if (partial > 1.0001) {
            filmNext = 1;
            return false;
        }
        ua.zentix.incoming.scenario.trailer.FrameClock.setPartial((float) Math.max(0, Math.min(1, partial)));
        // ticks to the next frame's: it lies in (tick, tick + 1]
        filmNext = cap.next + 1 < cap.times.length ? Math.clamp((long) Math.ceil(effectTick + cap.times[cap.next + 1] * 20 - 1e-6) - tick - 1, 0, 1) : 1;
        return true;
    }

    /** A film that was cut short: the client's own clock again, ffmpeg ended. */
    private void filmOver() {
        filming = false;
        if (capture != null && capture.film != null) capture.film.close();
    }

    /** The film's frame is exactly the size asked for: a compositor shrinks a window with a title bar under its screen. */
    private void exactSize(Minecraft mc) {
        if (sizing < 0) return;
        String[] want = System.getProperty("incoming.frame", "").split("x");
        int w = Integer.parseInt(want[0]), h = Integer.parseInt(want[1]);
        var target = mc.getMainRenderTarget();
        if (target.width == w && target.height == h) {
            sizing = -1;
            finish("ok armed " + w + "x" + h);
            return;
        }
        long window = mc.getWindow().getWindow();
        if (sizing == 0) org.lwjgl.glfw.GLFW.glfwSetWindowAttrib(window, org.lwjgl.glfw.GLFW.GLFW_DECORATED, org.lwjgl.glfw.GLFW.GLFW_FALSE);
        if (sizing % 20 == 0) org.lwjgl.glfw.GLFW.glfwSetWindowSize(window, w, h);
        if (++sizing > 200) {
            sizing = -1;
            armed = null;
            finish("error the frame is " + target.width + "x" + target.height + ", not " + w + "x" + h + ": is the screen smaller?");
        }
    }

    /** Vanilla's sky clouds drift with the world renderer's own tick count: every film begins them at the same place. */
    private static void sameSky() {
        try {
            var f = net.minecraft.client.renderer.LevelRenderer.class.getDeclaredField("ticks");
            f.setAccessible(true);
            f.setInt(Minecraft.getInstance().levelRenderer, 0);
        } catch (ReflectiveOperationException ex) {
            Incoming.LOG.warn("SANDBOX film: sky clouds where they are", ex);
        }
    }

    /** Frames to ffmpeg as they are taken: a minute at 1920 × 1080 would be 5 GB of PNG. */
    private static final class Film {
        final double fps;
        private final Path to;
        @Nullable
        private Process ffmpeg;
        private boolean closed;

        Film(Path to, double fps) {
            this.to = to;
            this.fps = fps;
        }

        void add(NativeImage image) throws IOException {
            if (closed) return;
            if (ffmpeg == null) {
                ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", image.getWidth() + "x" + image.getHeight(),
                        "-r", String.format(Locale.ROOT, "%.4f", fps), "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-crf", "14", "-pix_fmt", "yuv420p", to.toString())
                        .redirectErrorStream(true).redirectOutput(to.resolveSibling("ffmpeg.log").toFile()).start();
            }
            int[] pixels = image.getPixelsRGBA();
            var bytes = java.nio.ByteBuffer.allocate(pixels.length * 4).order(java.nio.ByteOrder.LITTLE_ENDIAN);
            bytes.asIntBuffer().put(pixels);
            ffmpeg.getOutputStream().write(bytes.array());
        }

        /** Ends the file; what went wrong, or null. */
        @Nullable
        String close() {
            if (closed) return null;
            closed = true;
            if (ffmpeg == null) return "no frames";
            try {
                ffmpeg.getOutputStream().close();
                return ffmpeg.waitFor() == 0 ? null : "ffmpeg: " + to.resolveSibling("ffmpeg.log");
            } catch (IOException ex) {
                return "ffmpeg: " + ex;
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return "interrupted";
            }
        }
    }

    /** Model numbers over the frame: last blast, distant blasts and their sound, sound at the ear, fires, camera. */
    private void drawOverlay(Minecraft mc, float partial) {
        List<String> lines = new ArrayList<>();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        lines.add(String.format(Locale.ROOT, "t %.2f s  eye %.0f m from point  fps %d", effectTick < 0 ? 0 : (tick - effectTick + partial) / 20.0,
                eye.distanceTo(site), mc.getFps()));
        lines.add("blast: " + ua.zentix.incoming.client.far.FarBlasts.describeLast());
        String far = ua.zentix.incoming.client.far.FarBlasts.describe();
        if (!far.isEmpty()) lines.add("far: " + far);
        String sound = ua.zentix.incoming.client.sound.BlastSounds.describe();
        if (!sound.isEmpty()) lines.add("sound: " + sound);
        String fire = ua.zentix.incoming.client.fx.FireSmoke.describe();
        if (!fire.isEmpty()) lines.add("fire: " + fire);
        lines.add("smoke: " + ua.zentix.incoming.client.far.FarRenderer.describeSmoke());
        var nukes = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
        if (!nukes.isEmpty()) {
            var a = nukes.getLast();
            double front = a.d.frontRadius(a.ticks(partial));
            lines.add(String.format(Locale.ROOT, "nuke: front %.0f m past the point, %.0f m past the eye; %.2f psi at the point", front - site.distanceTo(a.d.burst()),
                    front - eye.distanceTo(a.d.burst()), a.d.overpressureKpa(site) / 6.895));
            lines.add("near: " + ua.zentix.incoming.client.nuclear.NukeDust.describe());
        }
        // the interface projection is still set, but vanilla has already removed the view shift along z (−11000):
        // without it the text is outside the projection depth
        var view = com.mojang.blaze3d.systems.RenderSystem.getModelViewStack();
        view.pushMatrix();
        view.translation(0, 0, -11000);
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
        GuiGraphics g = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
        int y = 4, width = mc.getWindow().getGuiScaledWidth() - 8;
        for (String line : lines) {
            for (var part : mc.font.split(Component.literal(line), width)) {
                g.fill(2, y - 1, 6 + mc.font.width(part), y + 9, 0x90000000);
                g.drawString(mc.font, part, 4, y, 0xFFFFFF, false);
                y += 10;
            }
        }
        g.flush();
        view.popMatrix();
        com.mojang.blaze3d.systems.RenderSystem.applyModelViewMatrix();
    }

    // ---------------------------------------------------------------- camera and server

    /**
     * The wall variants of {@code scenery house} ({@link SandboxCommand#HOUSE_VARIANTS}) in the house's west wall at
     * {@code x0}. The hollow box's floor is its bottom layer (y {@code GROUND + 1}), so the room is 10 × 7 × 4 blocks (280 m³,
     * y {@code GROUND + 2..GROUND + 5}); the plain doorway cuts into that floor layer, so the variants wall it and open the
     * doorway one block higher, level with the room floor: 2 wide × 2 high (a double door, 4 m²). Windows (z −5..−4 and z +1,
     * y {@code GROUND + 3..4}) get glass.
     */
    private void houseVariant(String variant, BlockPos s, int x0) {
        String glass = "minecraft:glass";
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d %s", x0, GROUND + 3, s.getZ() - 5, x0, GROUND + 4, s.getZ() - 4, glass));
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d %s", x0, GROUND + 3, s.getZ() + 1, x0, GROUND + 4, s.getZ() + 1, glass));
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:stone_bricks", x0, GROUND + 1, s.getZ() - 1, x0, GROUND + 3, s.getZ()));
        if (variant.equals("glass")) return;
        // a door per column: lower half, then upper half (setblock of a lower half alone leaves no top)
        String open = variant.equals("open") ? "true" : "false";
        for (int z = s.getZ() - 1; z <= s.getZ(); z++) {
            String hinge = z == s.getZ() ? "right" : "left";
            server(String.format(Locale.ROOT, "setblock %d %d %d minecraft:oak_door[facing=west,half=lower,hinge=%s,open=%s]", x0, GROUND + 2, z, hinge, open));
            server(String.format(Locale.ROOT, "setblock %d %d %d minecraft:oak_door[facing=west,half=upper,hinge=%s,open=%s]", x0, GROUND + 3, z, hinge, open));
        }
        if (variant.equals("broken")) {
            // a breach toward the point between the door and the north window: 3 wide (z −4..−2), 3 high from the room floor
            server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", x0, GROUND + 2, s.getZ() - 4, x0, GROUND + 4, s.getZ() - 2));
        }
    }

    /**
     * The effect's clock follows the world's: a client that stalls (first use of a shader on llvmpipe) drops its ticks, then the
     * server's time packet moves its game time on, and clouds and fronts, aged by game time, would run ahead of the frames'
     * seconds. Jumps of ten seconds and more are commands ({@code air}), not stalls.
     */
    private void followWorld() {
        if (effectTick < 0) return;
        long now = Minecraft.getInstance().level.getGameTime() - tick;
        int d = (int) Math.max(-200, Math.min(200, now - gameOffset));
        gameOffset = now;
        if (d == 0 || Math.abs(d) == 200) return;
        int was = effectTick;
        effectTick -= d;
        lost += d;
        // what this effect already did stays done
        for (Later l : laters) if (l.done == was) l.done = effectTick;
        if (rejoinDone == was) rejoinDone = effectTick;
    }

    /** {@code later}: sets each armed box once per effect at its second; the blocks stay until {@code later off}. */
    private void laterDue() {
        if (effectTick < 0) return;
        for (Later l : laters) {
            if (l.done == effectTick || (tick - effectTick) / 20.0 < l.c.number(0)) continue;
            l.done = effectTick;
            later(l.c);
            Incoming.LOG.info("SANDBOX {} at effect second {}", l.c, String.format(Locale.ROOT, "%.2f", (tick - effectTick) / 20.0));
        }
    }

    private void later(SandboxCommand c) {
        if (c.args().get(1).equals("server")) {
            server(String.join(" ", c.args().subList(2, c.args().size())));
            return;
        }
        BlockPos s = BlockPos.containing(site.x, GROUND + 1, site.z);
        BlockPos a = s.offset((int) c.number(1), (int) c.number(2), (int) c.number(3)), b = s.offset((int) c.number(4), (int) c.number(5), (int) c.number(6));
        onServer(false, server -> {
            var level = server.overworld();
            for (BlockPos p : BlockPos.betweenClosed(a, b)) replaced.addLast(java.util.Map.entry(p.immutable(), level.getBlockState(p)));
            run(server, "fill %d %d %d %d %d %d minecraft:%s".formatted(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), c.args().getLast()));
        });
    }

    /** Undoes every {@code later}, the last one first. */
    private void putBack(MinecraftServer server) {
        while (!replaced.isEmpty()) {
            var e = replaced.removeLast();
            server.overworld().setBlock(e.getKey(), e.getValue(), 2 | 16);
        }
    }

    /**
     * {@code rejoin seek|join <s>}: once per effect, at its second {@code s}, the client loses its live smoke state the way a
     * Flashback seek ({@code IncomingClient.rewound}) or a late join ({@code IncomingClient.resetSession}, then the server's
     * cloud list sent as at login: {@code StrikeClouds.fresh(player)}, and what comes with the chunks round the point) loses it. Both are private game entries, reached by
     * reflection: devtest only.
     */
    private void rejoinDue() {
        if (rejoin == null || effectTick < 0 || rejoinDone == effectTick || (tick - effectTick) / 20.0 < rejoinAt) return;
        rejoinDone = effectTick;
        try {
            if (rejoin.equals("seek")) {
                var m = ua.zentix.incoming.client.IncomingClient.class.getDeclaredMethod("rewound");
                m.setAccessible(true);
                m.invoke(null);
            } else {
                ua.zentix.incoming.client.IncomingClient.resetSession();
                java.util.UUID id = Minecraft.getInstance().player.getUUID();
                onServer(false, server -> {
                    try {
                        var sync = ua.zentix.incoming.strike.StrikeClouds.class.getDeclaredMethod("fresh", net.minecraft.server.level.ServerPlayer.class);
                        sync.setAccessible(true);
                        var player = server.getPlayerList().getPlayer(id);
                        sync.invoke(null, player);
                        // what a joiner learns with a chunk: its burning fuel, its substation's oil
                        net.minecraft.world.level.ChunkPos.rangeClosed(new net.minecraft.world.level.ChunkPos(BlockPos.containing(site)), 2).forEach(c -> {
                            var sent = new net.neoforged.neoforge.event.level.ChunkWatchEvent.Sent(player, server.overworld().getChunk(c.x, c.z), server.overworld());
                            ua.zentix.incoming.warhead.FuelFires.onChunkSent(sent);
                            ua.zentix.incoming.grid.Substations.onChunkSent(sent);
                        });
                    } catch (ReflectiveOperationException ex) {
                        Incoming.LOG.warn("SANDBOX rejoin: no server cloud list", ex);
                    }
                });
            }
            Incoming.LOG.info("SANDBOX rejoin {} at effect second {}", rejoin, String.format(Locale.ROOT, "%.2f", (tick - effectTick) / 20.0));
        } catch (ReflectiveOperationException ex) {
            Incoming.LOG.warn("SANDBOX rejoin failed", ex);
        }
    }

    /**
     * Camera — at {@link #camDist} from the point at bearing {@link #camBearing}, at {@link #camHeight} above the
     * ground, looking at the point.
     */
    private void placeCamera() {
        double a = Math.toRadians(camBearing);
        // bearing — as the player's turn: 0 — south (+Z), 90 — west (−X)
        Vec3 eye = site.add(-Math.sin(a) * camDist, 0, Math.cos(a) * camDist);
        double y = GROUND + 1 + camHeight;
        String me = Minecraft.getInstance().player.getGameProfile().getName();
        server(String.format(Locale.ROOT, "tp %s %.2f %.2f %.2f facing %.2f %.2f %.2f", me, eye.x, y - 1.62, eye.z, site.x, GROUND + 1 + camLook, site.z));
        if (camTurn != 0) server(String.format(Locale.ROOT, "execute as %s at @s run tp @s ~ ~ ~ ~%.2f ~", me, camTurn));
        placePane(eye, y);
        placeMob(eye);
    }

    /** The {@code mob}: the previous one gone (clear kills it too), a new one on the ground toward the point. */
    private void placeMob(Vec3 eye) {
        server("kill @e[tag=sandbox_mob]");
        if (mob == null) return;
        double dx = site.x - eye.x, dz = site.z - eye.z, len = Math.max(Math.hypot(dx, dz), 1e-6);
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)) + 180;
        server(String.format(Locale.ROOT, "summon minecraft:%s %.2f %d %.2f {NoAI:1b,Invulnerable:1b,Silent:1b,PersistenceRequired:1b,Tags:[\"sandbox_mob\"],Rotation:[%.1ff,0f]}",
                mob, eye.x + dx / len * mobDistance, GROUND + 1, eye.z + dz / len * mobDistance, yaw));
    }

    /**
     * The {@code pane} wall in front of the eye toward the point: across the main horizontal axis of the view, wide and high
     * enough to fill the frame (the field of view at that distance and a margin); the previous wall is removed.
     */
    private void placePane(Vec3 eye, double y) {
        if (paneBox != null) {
            int[] b = paneBox;
            server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", b[0], b[1], b[2], b[3], b[4], b[5]));
            paneBox = null;
        }
        if (pane == null) return;
        double dx = site.x - eye.x, dz = site.z - eye.z, len = Math.max(Math.hypot(dx, dz), 1e-6);
        int cx = (int) Math.floor(eye.x + dx / len * paneDistance), cz = (int) Math.floor(eye.z + dz / len * paneDistance);
        int half = (int) Math.ceil(Math.max(8, paneDistance * 3)), top = (int) Math.floor(y) + half;
        int[] b = Math.abs(dz) >= Math.abs(dx) ? new int[]{cx - half, GROUND + 1, cz, cx + half, top, cz}
                : new int[]{cx, GROUND + 1, cz - half, cx, top, cz + half};
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:%s", b[0], b[1], b[2], b[3], b[4], b[5], pane));
        paneBox = b;
    }

    private void server(String command) {
        onServer(false, s -> run(s, command));
    }

    /** Task for the server thread; {@code effect} — the effect itself: its end awaits {@link Pending#SERVER}. */
    private void onServer(boolean effect, java.util.function.Consumer<MinecraftServer> action) {
        MinecraftServer s = Minecraft.getInstance().getSingleplayerServer();
        if (s == null) throw new IllegalStateException("no integrated server");
        s.execute(() -> {
            try {
                action.accept(s);
                if (effect) serverDone = true;
            } catch (RuntimeException ex) {
                Incoming.LOG.error("SANDBOX server task failed", ex);
                serverError = ex.toString();
            }
        });
    }

    private static void run(MinecraftServer s, String command) {
        Incoming.LOG.info("SANDBOX /{}", command);
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command);
    }

    // ---------------------------------------------------------------- files

    private long audioBytes() {
        try {
            return Files.size(FMLPaths.GAMEDIR.get().resolve("audio.wav"));
        } catch (IOException e) {
            return -1;
        }
    }

    private String json(Capture c) {
        return String.format(Locale.ROOT, "{\"name\": \"%s\", \"effect\": \"%s\", \"site\": [%.1f, %.1f, %.1f], \"camera\": [%.1f, %.1f, %.1f, %.1f], "
                        + "\"audio\": {\"file\": \"%s\", \"start\": %d, \"from\": %.2f, \"seconds\": %.2f}, \"clock\": \"t = 0 at %s\", \"frames\": [%s]}\n",
                c.name, lastEffect, site.x, site.y, site.z, camDist, camHeight, camBearing, camLook,
                FMLPaths.GAMEDIR.get().resolve("audio.wav").toAbsolutePath(), c.audioStart, (c.audioTick - effectTick) / 20.0, c.wavSeconds,
                clock, String.join(", ", c.frames));
    }

    private static void write(Path file, String text) {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text.endsWith("\n") ? text : text + "\n", StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            Incoming.LOG.error("SANDBOX: {} not written", file, e);
        }
    }

    private static String xyz(Vec3 v) {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f", v.x, v.y, v.z);
    }
}
