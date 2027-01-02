package ua.zentix.sandbox;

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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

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
 * One running game in which anything is played by a command in seconds, code is swapped without a restart, and frames, films and sound are taken
 * ({@code tools/sandbox.sh}, the {@code sandbox} skill). It opens a flat world, keeps the camera, the time, the weather and the scenery, starts an
 * effect and takes it at the exact seconds of the effect's own clock. It knows no mod: what a mod or a library can play it brings itself, with its
 * own words ({@link SandboxPart}). The words everyone has: {@link Words}.
 * <p>
 * Commands come from chat ({@code /fx …}, a client command) or as files {@code fx/inbox/*.cmd} from a script; the result is next to it,
 * {@code *.done}. The client does not exit by itself.
 * <p>
 * The world is flat (bedrock, 124 stone, 3 dirt, grass; top of the grass: {@link #GROUND}), plains without buildings, eternal noon without weather or
 * mobs: the same in every run. An effect that spoils the ground takes a new site each time ({@link #freshSite}), the same ground again.
 */
public final class Sandbox {
    private static final String WORLD = "incoming_sandbox";
    /** Top of the grass of the flat world: 1 + 124 + 3 + 1 layers from −64. */
    public static final int GROUND = 64;
    /** An effect that waits for its start does so for no longer than this many ticks. */
    private static final int START_LIMIT = 12_000;
    /** Game time an effect begins at ({@code air standard}), the same in every run: winds of the mods are functions of it. */
    public static final long STANDARD_TIME = 6000;
    /** {@code air light}: a day of light wind in our mods' air (2.9 m/s at 10 m, toward the north-north-east like the standard 6.6 m/s; unstable at noon). */
    private static final long LIGHT_TIME = 468_000;
    private static final Logger LOG = LoggerFactory.getLogger("sandbox");

    @Nullable
    private static Sandbox open;

    /** What the mods and libraries of this game bring. */
    private final List<SandboxPart> parts = SandboxPart.found();
    /** Whose the last effect is; null: the sandbox's own. */
    @Nullable
    private SandboxPart playing;
    /** Game time an effect begins at ({@code air}). */
    private long airTime = STANDARD_TIME;
    /** {@code air <which> real}: effects that otherwise run in the world as it is take {@link #airTime} too. */
    private boolean airReal;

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
            LOG.info("SANDBOX frames per tick while frames are due: {}", v);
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
     * mixed by OpenAL's own thread in real time, so the WAV does not depend on the frame rate. Saved size and limit, null when not quiet.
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
    public static final Vec3 HOME = new Vec3(0.5, GROUND + 1, 0.5);
    private Vec3 site = HOME;
    /**
     * Sites already taken: this many blocks toward +X from {@link #HOME}.
     */
    private int freshX;
    /** Camera: distance, height above ground, bearing from the point, height of the look point. */
    private double camDist = 60, camHeight = 10, camBearing = 90, camLook = 8;
    /** Camera turn after facing the point, degrees of yaw ({@code cam}'s fifth number; 180 — looking away from it). */
    private double camTurn;
    private boolean overlay;
    /** Zoom ×k ({@code zoom}): 1 — none. */
    private double zoom = 1;
    /** Look follows what the effect names ({@code track}, {@link SandboxPart#followed}). */
    private boolean track;
    /** {@code track beside <x> <y> <z>}: and the eye goes with it, this far off along the world's axes; null: it stays where the camera was put. */
    @Nullable
    private Vec3 beside;
    /**
     * {@code turn <deg/s> [from s] [until s]}: from that effect second the view turns at this rate, by the effect clock (the
     * same yaw in every run at the same effect instant), and holds from {@code until} on (a quick turn that stops, as a flick); 0 — none.
     * Effects and {@code clear} keep it; the start yaw is the view's at the effect's first frame.
     */
    private double turn, turnFrom, turnUntil = Double.POSITIVE_INFINITY;
    /** {@code later}: a box of blocks the server sets, or its command, at an effect second; done — the {@link #plays} it already ran for. */
    private static final class Later {
        Command c;
        int done;
    }
    private final List<Later> laters = new ArrayList<>();
    /** What {@code later} replaced, newest last (server thread only): {@code later off} puts it back. */
    private final java.util.ArrayDeque<java.util.Map.Entry<BlockPos, net.minecraft.world.level.block.state.BlockState>> replaced = new java.util.ArrayDeque<>();
    /** {@code trace}: per-frame state lines from {@code traceStart} until {@code traceUntil} (System.nanoTime). */
    private long traceStart, traceUntil;
    private float turnYaw = Float.NaN;
    @Nullable
    private Command lastEffect;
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
    /** An effect waits to start: asked every tick until it calls {@link #begin()}. */
    @Nullable
    private Runnable pending;
    /** Tick the effect started ({@link #NONE}: none). */
    private int effectTick = NONE;
    /** No effect. Not a negative number: after a client that lost many ticks an effect has begun before tick 0 ({@link #followWorld}). */
    private static final int NONE = Integer.MIN_VALUE;
    /** World game time less {@link #tick}, and the client ticks lost to it since the effect's start ({@link #followWorld}). */
    private long gameOffset;
    private int lost;
    /** How many effects have started: an effect's number. */
    private int plays;
    @Nullable
    private Capture armed, capture;

    private int pendingSince;
    private Command pendingCmd;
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
    /**
     * What the take's second 0 is, written into capture.json ({@code clock}) and every {@code SANDBOX shot} line: the
     * effect's start unless its part says otherwise ({@link #clock(String)}).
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
        /** Time of day of each frame, −1: unchanged ({@link Words#dayTimes}); index of the frame whose time is set. */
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

    /** Opens the sandbox in this client; the second time does nothing. Before the title screen; mods are made side by side, so two may ask at once. */
    public static synchronized void open() {
        if (open == null) open = new Sandbox();
    }

    private Sandbox() {
        LOG.info("SANDBOX parts: {}", parts.stream().map(SandboxPart::name).toList());
        NeoForge.EVENT_BUS.addListener(this::onScreen);
        // a part takes every step on the CPU: the server waits for the client's ticks, which lockstep() counts by frames
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.ServerTickEvent.Pre e) -> {
            if (!EXACT && !filming && !awaiting || !ready) { behind = clientTicks; return; }
            // leaving the world, or a client that broke, must not hold the server for ever: no frame takes two minutes
// the ground comes through the server's thread in what is left of a tick: here that is this wait
            for (int i = 0; i < 12000 && !leaving && behind >= clientTicks; i++) {
                boolean came = false;
                for (net.minecraft.server.level.ServerLevel l : e.getServer().getAllLevels()) came |= l.getChunkSource().pollTask();
                if (came) i--;
                else java.util.concurrent.locks.LockSupport.parkNanos(10_000_000L);
            }
            // ticks a busy server missed are not made up for: it would run ahead of the picture at the first long frame
            behind = Math.max(behind + 1, clientTicks - 4);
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
            LOG.error("SANDBOX: no inbox", e);
        }
    }

    // ---------------------------------------------------------------- world

    private void onScreen(ScreenEvent.Init.Post e) {
        // before the world — which screen is open: a client without a window that stopped on someone else's screen,
        // otherwise it would be impossible to tell
        if (!ready) LOG.info("SANDBOX screen {}", e.getScreen().getClass().getName());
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
                LOG.warn("SANDBOX: old world not deleted", ex);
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

    private static final boolean EXACT = Boolean.getBoolean("zentix.sandbox.exact");
    /** Client ticks, and the last of them the server has answered, where a part takes every step ({@link SandboxPart#everyStep}). */
    private volatile long clientTicks, behind;
    private volatile boolean leaving;
    /** A {@code film} runs: the client's clock goes frame by frame ({@link FrameClock}) and the server's with it; this render is one of its frames. */
    private static volatile boolean filming;
    /** A {@code film} waits for its effect: a tick a frame from here on, or the frame in which it begins runs up to ten, and a rocket was out of the picture before the first was taken. */
    private volatile boolean awaiting;
    private boolean filmFrame;
    /** Ticks to the next render of the film: set when this one is drawn, so its own time does not count. */
    private double filmNext;
    /** The world's game time less {@link #tick} while filming: the server's time packets would move it a tick back and forth. */
    private long filmTime;
    /** The window is being brought to the film's exact size: tries so far, −1 — it is not. */
    private int sizing = -1;
    /** Camera walk ({@code walk}): speed, m/s, seconds from and until, where it began. */
    private double walk, walkFrom, walkUntil;
    private boolean walkAside;
    /** {@code bob}: the sway of a walking player's view, at the step's phase or, NaN, by the way walked. */
    private boolean bobs;
    private double bobPhase;
    @Nullable
    private Vec3 walkAt;
    private static final java.lang.reflect.Field LAST_MS;
    static {
        try { LAST_MS = net.minecraft.client.DeltaTracker.Timer.class.getDeclaredField("lastMs"); LAST_MS.setAccessible(true); }
        catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }
    private static final java.lang.reflect.Field CHUNK_BATCH, CHUNK_NANOS;
    static {
        try {
            CHUNK_BATCH = net.minecraft.client.multiplayer.ClientPacketListener.class.getDeclaredField("chunkBatchSizeCalculator"); CHUNK_BATCH.setAccessible(true);
            CHUNK_NANOS = net.minecraft.client.multiplayer.ChunkBatchSizeCalculator.class.getDeclaredField("aggregatedNanosPerChunk"); CHUNK_NANOS.setAccessible(true);
        } catch (ReflectiveOperationException e) { throw new IllegalStateException(e); }
    }

    /** The game asks for fewer chunks where a batch takes long, and here it is the frames that do: at a few a second new ground would take minutes. */
    private static void chunksAtOnce(Minecraft mc) {
        try { CHUNK_NANOS.setDouble(CHUNK_BATCH.get(mc.getConnection()), 1e5); }
        catch (IllegalAccessException e) { throw new IllegalStateException(e); }
    }

    /** A frame of a part that takes every step moves the game by a tick at most, however long it took to draw. */
    private void lockstep(Minecraft mc) {
        if (filming || awaiting || parts.stream().noneMatch(SandboxPart::everyStep)) return;
        org.lwjgl.opengl.GL11.glFinish();
        try { LAST_MS.setLong(mc.getTimer(), FrameClock.held(LAST_MS.getLong(mc.getTimer()), net.minecraft.Util.getMillis(), (long) mc.level.tickRateManager().millisecondsPerTick())); }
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
        if (!ready) {
            if (tick == 1) setup();
            // ground under the point and the camera at the client
            if (tick < 20 || !mc.level.getChunkSource().hasChunk(BlockPos.containing(site).getX() >> 4, BlockPos.containing(site).getZ() >> 4)) return;
            ready = true;
            double up = (System.currentTimeMillis() - ManagementFactory.getRuntimeMXBean().getStartTime()) / 1000.0;
            LOG.info("SANDBOX ready {} s after JVM start", String.format(Locale.ROOT, "%.1f", up));
            write(dir.resolve("ready"), String.format(Locale.ROOT, "%.1f", up));
        }
        try {
            exactSize(mc);
            if (filming) mc.level.setGameTime(filmTime + tick);
            followWorld();
            laterDue();
            for (SandboxPart p : parts) p.tick(this);
            advance(mc);
            // every step taken: the effect does not depend on the window, so between a take's frames nobody looks at a small one is drawn
            if (EXACT && capture != null && capture.film == null && effectTick != NONE && capture.next < capture.times.length) quiet(capture.times[capture.next] * 20 - (tick - effectTick) > 12);
            if (!busy()) nextFromInbox();
        } catch (RuntimeException ex) {
            LOG.error("SANDBOX failed", ex);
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
        LOG.info("SANDBOX < {}", line.strip());
        try {
            run(Command.parse(line));
        } catch (IllegalArgumentException ex) {
            finish("error " + ex.getMessage());
        }
    }

    /** {@code snap}: the picture asked for, taken by the next frame. */
    @Nullable
    private String snap;
    /** Another camera takes it, not the player's: distance, height, bearing, gaze as {@code cam} has them; null: the player's frame. */
    private double[] snapFrom;

    /** A command is running (from a file or chat): waiting, the effect and its frames, reload — the next one waits. */
    private boolean busy() {
        return running != null || snap != null || pending != null || reloading || waitUntil >= 0 || timeWait >= 0 || capture != null || restoring;
    }

    /** Result of a command from a file (for a command from chat — a line in chat). */
    private void finish(String result) {
        LOG.info("SANDBOX > {}", result);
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
                run(Command.parse(line));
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

    private void run(Command c) {
        Minecraft mc = Minecraft.getInstance();
        SandboxPart whose = whose(c);
        if (whose == null) Words.check(c);
        else whose.check(c);
        if (whose == null ? Words.EFFECTS.contains(c.verb()) : whose.effects().contains(c.verb())) {
            lastEffect = c;
            startEffect(c);
            return;
        }
        if (whose != null) {
            whose.run(c, this);
            finish("ok");
            return;
        }
        switch (c.verb()) {
            case "cam" -> {
                camDist = c.number(0);
                camHeight = c.number(1, camHeight);
                camBearing = c.number(2, camBearing);
                camLook = c.number(3, camLook);
                camTurn = c.number(4, 0);
                placeCamera();
                finish("ok");
            }
            case "stance" -> {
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
            case "graphics" -> {
                String g = c.args().getFirst();
                mc.options.graphicsMode().set(g.equals("fast") ? net.minecraft.client.GraphicsStatus.FAST
                        : g.equals("fancy") ? net.minecraft.client.GraphicsStatus.FANCY : net.minecraft.client.GraphicsStatus.FABULOUS);
                // as the video settings screen does: Fabulous targets made or dropped, chunks rebuilt
                mc.levelRenderer.allChanged();
                finish("ok");
            }
            case "target" -> {
                var target = mc.getMainRenderTarget();
                int was = target.getDepthTextureId();
                // a development game gives textures names by chance, a player's the lowest free ones: with the gaps below taken, the names just freed come back
                boolean chance = net.minecraft.SharedConstants.IS_RUNNING_IN_IDE;
                int[] taken = new int[4096];
                org.lwjgl.opengl.GL11.glGenTextures(taken);
                net.minecraft.SharedConstants.IS_RUNNING_IN_IDE = false;
                try {
                    if (c.args().getFirst().equals("stencil") && !target.isStencilEnabled()) target.enableStencil();
                    // twice: the picture takes the lower of the two free names, the depth the other, and only then do both stay
                    else for (int i = 0; i < 2; i++) target.resize(target.width, target.height, false);
                } finally {
                    net.minecraft.SharedConstants.IS_RUNNING_IN_IDE = chance;
                    org.lwjgl.opengl.GL11.glDeleteTextures(taken);
                }
                finish("ok depth " + was + " is now " + target.getDepthTextureId());
            }
            case "weather" -> {
                boolean rain = c.args().getFirst().equals("rain");
                onServer(false, s -> s.overworld().setWeatherParameters(rain ? 0 : 6000, rain ? 6000 : 0, rain, false));
                finish("ok");
            }
            case "air" -> {
                String a = c.args().getFirst();
                airTime = a.equals("standard") ? STANDARD_TIME : a.equals("light") ? LIGHT_TIME : (long) c.number(0);
                airReal = c.args().size() > 1;
                finish("ok air at game time " + airTime + (airReal ? ", real effects too" : ""));
            }
            case "time" -> {
                String t = c.args().getFirst();
                long day = t.equals("day") ? 6000 : t.equals("night") ? 18000 : (long) c.number(0);
                // the server sends the time to players every 20 ticks: the packet — at once, and the command ends when
                // the time has reached
                // the client — otherwise the effect after it ran its first second in the previous light (frames at 0.1
                // and 0.5 s of “night” were by day)
                onServer(false, s -> {
                    console(s, "time set " + day);
                    var level = s.overworld();
                    s.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(),
                            level.getDayTime(), level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
                });
                timeWait = Math.floorMod(day, 24000L);
                timeSince = tick;
            }
            case "scenery" -> {
                // Deterministic surfaces for the same dust-source comparison on both versions. Only this test world.
                BlockPos s = BlockPos.containing(HOME);
                for (int y = GROUND + 1; y <= GROUND + 24; y += 3) {
                    server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air", s.getX() - 48, y, s.getZ() - 48,
                            s.getX() + 48, y + 2, s.getZ() + 48));
                }
                String kind = c.args().getFirst();
                dressed = !kind.equals("grass");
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
            case "house" -> {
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
            case "pane" -> {
                pane = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                paneDistance = c.number(1, Words.PANE_DISTANCE);
                placeCamera();
                finish("ok");
            }
            case "mob" -> {
                mob = c.args().getFirst().equals("off") ? null : c.args().getFirst();
                mobDistance = c.number(1, 15);
                placeCamera();
                finish("ok");
            }
            case "hud" -> {
                mc.options.hideGui = c.args().getFirst().equals("off");
                finish("ok");
            }
            case "overlay" -> {
                overlay = c.args().getFirst().equals("on");
                finish("ok");
            }
            case "track" -> {
                track = !c.args().getFirst().equals("off");
                beside = c.args().getFirst().equals("beside") ? new Vec3(c.number(1), c.number(2), c.number(3)) : null;
                finish("ok");
            }
            case "zoom" -> {
                zoom = c.number(0);
                finish("ok");
            }
            case "turn" -> {
                turn = c.number(0);
                turnFrom = c.number(1, 0);
                turnUntil = c.number(2, Double.POSITIVE_INFINITY);
                turnYaw = Float.NaN;
                finish("ok");
            }
            case "bob" -> {
                String how = c.args().getFirst();
                bobs = !how.equals("off");
                bobPhase = how.equals("walk") || !bobs ? Double.NaN : c.number(0);
                Minecraft.getInstance().options.bobView().set(true);
                finish("ok");
            }
            case "walk" -> {
                walkAside = c.args().getLast().equals("aside");
                int given = c.args().size() - (walkAside ? 1 : 0);
                walk = c.number(0);
                walkFrom = given > 1 ? c.number(1) : 0;
                walkUntil = given > 2 ? c.number(2) : Double.POSITIVE_INFINITY;
                walkAt = null;
                finish("ok");
            }
            case "later" -> {
                if (c.args().getFirst().equals("off")) {
                    laters.clear();
                    onServer(false, this::putBack);
                } else if (c.args().getFirst().equals("now")) {
                    later(c);
                } else {
                    Later l = new Later();
                    l.c = c;
                    // armed for the following effects, not for one still on the clock
                    l.done = plays;
                    laters.add(l);
                }
                finish("ok");
            }
            case "trace" -> {
                traceStart = System.nanoTime();
                traceUntil = traceStart + (long) (c.number(0) * 1e9);
                finish("ok");
            }
            case "shots", "film" -> {
                boolean film = c.verb().equals("film");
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
                    armed = new Capture(c.args().getFirst(), Words.filmed(c), 0, out);
                    armed.film = new Film(out.resolve("clip.mp4"), c.number(1));
                    pace(20);
                    quiet(false);
                    if (c.args().size() > 4) afterRestore("ok armed " + out);       // at the window's own size
                    else sizing = 0;
                    return;
                }
                armed = new Capture(c.args().getFirst(), Words.times(c), c.number(2, 0), out);
                armed.audioFrom = Words.audioFrom(c);
                armed.days = Words.dayTimes(c);
                // slow before the effect: its first frames (new particles, first draw of a shader) are the slowest
                pace(armed.times.length > 0 ? SOFT_START_RATE : 20);
                quiet(armed.times.length == 0 && armed.wavSeconds > 0);
                // frames only once the window is its size again (a quiet take before it may still be shrinking back)
                if (armed.times.length > 0) afterRestore("ok armed " + out);
                else finish("ok armed " + out);
            }
            case "again" -> {
                if (lastEffect == null) finish("error no effects yet");
                else startEffect(lastEffect);
            }
            case "clear" -> {
                clear();
                // the ground of a past real strike stays behind: cameras and boxes before the next effect mean the home point
                site = HOME;
                finish("ok");
            }
            case "reload" -> {
                reloadStart = System.nanoTime();
                reloading = true;
                reloaded = false;
                mc.reloadResourcePacks().thenRun(() -> reloaded = true);
            }
            case "server" -> { server(String.join(" ", c.args())); finish("ok"); }
            case "size" -> { String[] s = c.args().getFirst().split("x"); mc.getWindow().setWindowed(Integer.parseInt(s[0]), Integer.parseInt(s[1])); finish("ok"); }
            // the pause menu's own screen pauses the integrated server; commands from the file still come (onTick)
            case "pause" -> { mc.setScreen(c.args().getFirst().equals("on") ? new net.minecraft.client.gui.screens.PauseScreen(false) : null); finish("ok"); }
            // as a hidden window under Dynamic FPS: the client ticks, no frame is drawn
            case "hide" -> { mc.noRender = c.args().getFirst().equals("on"); finish("ok"); }
            case "snap" -> {
                snapFrom = c.args().size() == 1 ? null : new double[]{c.number(1), c.number(2, camHeight), c.number(3, camBearing), c.number(4, camLook)};
                snap = c.args().getFirst();
            }
            case "wait" -> waitUntil = tick + (int) c.number(0);
            default -> finish("error " + c);
        }
    }

    /** Clears all effects: each part its own, then what the game itself has: entities and fire at the point. */
    public void clear() {
        filmOver();
        Minecraft.getInstance().setScreen(null);
        // effects that clear first keep an armed frame take slowed
        pace(paced() ? SOFT_START_RATE : 20);
        turnYaw = Float.NaN;
        walkAt = null;
        for (SandboxPart p : parts) p.clear(this);
        server("kill @e[type=!minecraft:player]");
        BlockPos s = BlockPos.containing(site);
        // from under a crater's rim: what burns on its floor
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:air replace minecraft:fire", s.getX() - 20, GROUND - 12, s.getZ() - 20,
                s.getX() + 20, GROUND + 6, s.getZ() + 20));
        // fire ({@code fire}) is on netherrack: the ground is grass again
        server(String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:grass_block replace minecraft:netherrack", s.getX() - 20, GROUND,
                s.getZ() - 20, s.getX() + 20, GROUND, s.getZ() + 20));
        effectTick = NONE;
        capture = null;
        // effects that clear first keep an armed sound-only take quiet
        if (armed == null) quiet(false);
    }

    /** Mob in front of the camera ({@code mob}): entity type, distance; null — none. */
    @Nullable
    private String mob;
    private double mobDistance = 15;

    /** Wall across the view ({@code pane}): block, distance in front of the camera; null — none. */
    @Nullable
    private String pane;
    private double paneDistance = Words.PANE_DISTANCE;
    /** The wall standing now: x0 y0 z0 x1 y1 z1; null — none. */
    private int @Nullable [] paneBox;

    /** House under the point ({@code house}): height and half-width, in blocks; 0 — no house. */
    private final int[] house = new int[2];
    /** Something other than grass is laid out at the home point ({@code scenery}). */
    private boolean dressed;
    /** From one {@code do} to the next, blocks. */
    private static final int DO_STEP = 320;

    private void startEffect(Command c) {
        Minecraft mc = Minecraft.getInstance();
        playing = whose(c);
        pendingCmd = c;
        pendingSince = tick;
        pending = null;
        serverDone = false;
        serverError = null;
        // frames before the effect's start: only where the start is known in advance
        if (armed != null && armed.times.length > 0 && armed.times[0] < 0 && (playing == null || !playing.foreseen(c)))
            throw new IllegalArgumentException("this effect's start is not known in advance: no frames before it");
        if (playing != null) {
            playing.run(c, this);
            return;
        }
        home();
        placeCamera();
        switch (c.verb()) {
            // whatever a mod does by a command of the server, at the point: summon, setblock, its own
            case "do" -> {
                sameAir();
                // it may spoil the ground, but a scenery stands at the home point alone
                if (!dressed && house[0] == 0) freshSite(DO_STEP);
                placeCamera();
                Vec3 at = site.add(0, 1, 0);
                String command = String.join(" ", c.args());
                onSite(null, 0, () -> true, () -> effect(server -> play(server, command, at)));
            }
            case "vanilla" -> {
                // loudness reference: the vanilla sound at the point as the game plays it (TNT: Explosion's
                // ClientboundExplodePacket sound, BLOCKS 4.0 at the mean pitch 0.7; creeper fuse: HOSTILE 1.0, 0.5)
                boolean tnt = c.args().getFirst().equals("tnt");
                Vec3 at = site.add(0, 1, 0);
                mc.level.playLocalSound(at.x, at.y, at.z, tnt ? net.minecraft.sounds.SoundEvents.GENERIC_EXPLODE.value() : net.minecraft.sounds.SoundEvents.CREEPER_PRIMED,
                        tnt ? net.minecraft.sounds.SoundSource.BLOCKS : net.minecraft.sounds.SoundSource.HOSTILE, tnt ? 4 : 1, tnt ? 0.7f : 0.5f, false);
                begin();
            }
            case "fire" -> {
                sameAir();
                int half = (int) c.number(0, 6) / 2;
                BlockPos s = BlockPos.containing(site);
                effect(server -> {
                    console(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:netherrack", s.getX() - half, GROUND, s.getZ() - half,
                            s.getX() + half, GROUND, s.getZ() + half));
                    console(server, String.format(Locale.ROOT, "fill %d %d %d %d %d %d minecraft:fire", s.getX() - half, GROUND + 1, s.getZ() - half,
                            s.getX() + half, GROUND + 1, s.getZ() + half));
                });
            }
            default -> throw new IllegalArgumentException("not an effect: " + c);
        }
    }

    /** The part a command belongs to, null: the sandbox's own word. */
    @Nullable
    private SandboxPart whose(Command c) {
        if (Words.ALL.contains(c.verb())) return null;
        for (SandboxPart p : parts) if (p.effects().contains(c.verb()) || p.actions().contains(c.verb())) return p;
        var all = new java.util.TreeMap<String, java.util.Set<String>>();
        for (SandboxPart p : parts) {
            var words = new java.util.TreeSet<>(p.effects());
            words.addAll(p.actions());
            all.put(p.name(), words);
        }
        throw new IllegalArgumentException("no command " + c.verb() + "; here are " + new java.util.TreeSet<>(Words.ALL) + " and " + all);
    }

    // ---------------------------------------------------------------- what a part plays with

    /** The effect's point: on the ground, first air. */
    public Vec3 site() {
        return site;
    }

    public void site(Vec3 at) {
        site = at;
    }

    /** The point where every effect plays that leaves the ground as it was. */
    public void home() {
        site = HOME;
    }

    /** New ground for an effect that spoils it, {@code step} blocks on: what was before must be out of the frame. Then {@link #onSite}. */
    public void freshSite(int step) {
        freshX += step;
        site = HOME.add(freshX, 0, 0);
    }

    /**
     * Once the ground at the site is at the client: {@code arrived} (what has to be built), {@code settle} ticks for it to reach the client, and when
     * {@code ready} holds, {@code start}, which starts the effect. A take slows the world only from then on: chunks come at full speed.
     */
    public void onSite(@Nullable Runnable arrived, int settle, java.util.function.BooleanSupplier ready, Runnable start) {
        int[] built = {-1, -1};
        pending = () -> {
            if (built[1] < 0) pace(20);
            if (built[0] < 0) {
                if (!arrived()) return;
                built[0] = tick;
                if (arrived != null) arrived.run();
            }
            if (tick - built[0] < settle || !ready.getAsBoolean()) return;
            if (built[1] < 0) {
                built[1] = tick;
                if (paced()) pace(SOFT_START_RATE);
            }
            // the server's new rate is at the client
            if (tick - built[1] >= (paced() ? 2 : 0)) start.run();
        };
    }

    /** The effect is the server's: it begins when {@code task} is done. */
    public void effect(java.util.function.Consumer<MinecraftServer> task) {
        effect(task, this::begin);
    }

    /** The same, but it begins when {@code then}, asked every tick after the task, calls {@link #begin()}. */
    public void effect(java.util.function.Consumer<MinecraftServer> task, Runnable then) {
        serverDone = false;
        onServer(true, task);
        pending = () -> {
            if (!serverDone) return;
            pending = then;
            then.run();
        };
    }

    /** The effect begins when {@code each}, asked every tick, calls {@link #begin()}. */
    public void await(Runnable each) {
        pending = each;
    }

    /** Client ticks of the sandbox. */
    public int tick() {
        return tick;
    }

    /** Seconds since the effect began; negative before it, NaN without one. */
    public double age(float partial) {
        return effectTick == NONE ? Double.NaN : (tick - effectTick + partial) / 20.0;
    }

    /** The number of the effect now on the clock: what is done once per effect remembers it. */
    public int plays() {
        return plays;
    }

    /** What the take's second 0 is, when it is not the effect's start. After {@link #begin(int)}. */
    public void clock(String what) {
        clock = what;
    }

    /** {@code air … real}: the effect should begin at the chosen game time even if it runs in the world as it is. */
    public boolean airReal() {
        return airReal;
    }

    /** The camera as {@code cam} sets it; {@link #placeCamera} puts it there. */
    public void camera(double distance, double height, double bearing, double look) {
        camDist = distance;
        camHeight = height;
        camBearing = bearing;
        camLook = look;
    }

    /**
     * One air for an effect in any run and on any branch: the wind is a function of game time, and {@code time} changes only the time of day. The
     * client takes {@link #airTime} at once, the server with its own task, and sends it to all.
     */
    public void sameAir() {
        long t = airTime;
        Minecraft.getInstance().level.setGameTime(t);
        onServer(false, s -> {
            var world = s.overworld();
            ((net.minecraft.world.level.storage.ServerLevelData) world.getLevelData()).setGameTime(t);
            s.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(world.getGameTime(),
                    world.getDayTime(), world.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        });
    }

    /** Effect started in this tick: frame and sound clocks. */
    public void begin() {
        begin(tick);
    }

    /** Effect starts at tick {@code at} (not before it): frame and sound clocks from it. */
    public void begin(int at) {
        pending = null;
        clock = "effect start";
        effectTick = at;
        plays++;
        gameOffset = Minecraft.getInstance().level.getGameTime() - tick;
        lost = 0;
        LOG.info("SANDBOX effect {} at {} tick {} (now {}) audio {}", pendingCmd, xyz(site), at, tick, audioBytes());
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
                LOG.warn("SANDBOX frames before {} s are already past (the front comes in {} s): taken now, see age",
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
            pending.run();
            if (pending != null && tick - pendingSince > START_LIMIT) {
                pending = null;
                finish("error the effect did not start within " + START_LIMIT + " ticks");
            }
        }
        Capture cap = capture;
        if (cap != null && cap.audioStart < 0 && effectTick != NONE && tick >= cap.audioTick) cap.audioStart = audioBytes();
        if (cap != null && effectTick != NONE && cap.next >= cap.times.length && tick >= cap.audioTick + Math.round(cap.wavSeconds * 20) + 10) {
            capture = null;
            write(cap.out.resolve("capture.json"), json(cap));
            if (cap.film != null) {
                filming = false;
                String error = cap.film.close();
                finish(error == null ? "ok " + cap.out : "error " + error);
                return;
            }
            for (SandboxPart p : parts) p.recorded(this);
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
                if (!back) LOG.error("SANDBOX {}", error);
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
            LOG.info("SANDBOX quiet take: window {}x{} → {}x{}, max fps {} → {}", quiet[0], quiet[1], QUIET_W, QUIET_H, quiet[2], QUIET_FPS);
            mc.options.framerateLimit().set(QUIET_FPS);
            // the client window fills the nested screen and the compositor keeps a maximized window's size: restore first
            org.lwjgl.glfw.GLFW.glfwRestoreWindow(window);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(window, QUIET_W, QUIET_H);
        } else if (!on && quiet != null) {
            LOG.info("SANDBOX quiet take over: window {}x{}, max fps {}", quiet[0], quiet[1], quiet[2]);
            mc.options.framerateLimit().set(quiet[2]);
            org.lwjgl.glfw.GLFW.glfwSetWindowSize(window, quiet[0], quiet[1]);
            quiet = null;
            restoring = true;
            restoreSince = tick;
        }
    }

    /** The ground at the site is at the client. */
    private boolean arrived() {
        Minecraft mc = Minecraft.getInstance();
        chunksAtOnce(mc);
        if (tick - pendingSince < 40 || !aroundLoaded(mc)) return false;
        // a point beyond the draw distance is the server's to load
        return mc.player.position().distanceTo(site) >= mc.options.getEffectiveRenderDistance() * 16 - 32 || loaded(mc, BlockPos.containing(site));
    }

    private static boolean loaded(Minecraft mc, BlockPos at) {
        return mc.level.getChunkSource().hasChunk(at.getX() >> 4, at.getZ() >> 4);
    }

    /**
     * The ground in draw distance around the camera has reached the client (at a new site chunks take a second or two):
     * otherwise the first frames of the effect — without ground, in fog colour.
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

    // ---------------------------------------------------------------- frames

    /**
     * {@code track on}: before a frame the eye looks at what the effect names, where it is in this frame.
     */
    private void onFrameStart(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (filming && mc.level != null) mc.level.setGameTime(filmTime + tick);
        filmFrame = filming && filmDue();
        if (walk != 0 && effectTick != NONE && mc.player != null) {
            if (walkAt == null) walkAt = mc.player.position();
            double t = (tick - effectTick + e.getPartialTick().getGameTimeDeltaPartialTick(true)) / 20.0;
            double yaw = Math.toRadians(mc.player.getYRot()), way = walk * Math.max(0, Math.min(t, walkUntil) - walkFrom);
            stand(mc.player, walkAside ? walkAt.add(-Math.cos(yaw) * way, 0, -Math.sin(yaw) * way) : walkAt.add(-Math.sin(yaw) * way, 0, Math.cos(yaw) * way));
        }
        if (bobs && mc.player != null) {
            // as the game counts it: .6 of a step a metre, the sway full from 2 m/s
            var p = mc.player;
            p.walkDist = p.walkDistO = (float) (!Double.isNaN(bobPhase) ? bobPhase : walkAt == null ? 0 : p.position().distanceTo(walkAt) * .6);
            p.bob = p.oBob = Double.isNaN(bobPhase) && walk == 0 ? 0 : .1f;
        }
        if (turn != 0 && effectTick != NONE && mc.player != null) {
            if (Float.isNaN(turnYaw)) turnYaw = mc.player.getYRot();
            double t = (tick - effectTick + e.getPartialTick().getGameTimeDeltaPartialTick(true)) / 20.0;
            float yaw = (float) (turnYaw + turn * Math.max(0, Math.min(t, turnUntil) - turnFrom));
            mc.player.setYRot(yaw);
            mc.player.yRotO = yaw;
        }
        if (!track || playing == null || mc.player == null) return;
        Vec3 at = playing.followed(e.getPartialTick().getGameTimeDeltaPartialTick(true));
        if (at == null) return;
        if (beside != null) stand(mc.player, at.add(beside).subtract(0, mc.player.getEyeHeight(), 0));
        Vec3 d = beside != null ? beside.scale(-1) : at.subtract(mc.gameRenderer.getMainCamera().getPosition());
        float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z)));
        mc.player.setYRot(yaw);
        mc.player.setXRot(pitch);
        mc.player.yRotO = yaw;
        mc.player.xRotO = pitch;
    }

    /** The player stands there in this frame, not on the way between two ticks. */
    private static void stand(net.minecraft.client.player.LocalPlayer player, Vec3 to) {
        player.setDeltaMovement(Vec3.ZERO);
        player.setPos(to);
        player.xo = player.xOld = to.x;
        player.yo = player.yOld = to.y;
        player.zo = player.zOld = to.z;
    }

    private void onFrame(RenderFrameEvent.Post e) {
        drawn(e);
        awaiting = ready && armed != null && armed.film != null;
        if (awaiting) {
            keepUp();
            filmNext = 1;
        } else if (!filming) return;
        org.lwjgl.opengl.GL11.glFinish();
        // the fraction is set anew at each frame: here it only has to give whole ticks, whatever up to a tick is lost between two frames
        FrameClock.setPartial(.02f);
        FrameClock.advanceNext(filmNext);
    }

    private NativeImage fromAside(Minecraft mc, RenderFrameEvent.Post e, double[] from) {
        double a = Math.toRadians(from[2]), ground = GROUND + 1;
        return OtherEye.look(mc, e.getPartialTick(), new Vec3(site.x - Math.sin(a) * from[0], ground + from[1], site.z + Math.cos(a) * from[0]), new Vec3(site.x, ground + from[3], site.z));
    }

    private void drawn(RenderFrameEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !ready) return;
        lockstep(mc);
        for (SandboxPart p : parts) p.drawn(this);
        if (snap != null) {
            Path to = dir.resolve("out").resolve("snap").resolve(snap + ".png"); snap = null;
            try (NativeImage image = snapFrom == null ? Screenshot.takeScreenshot(mc.getMainRenderTarget()) : fromAside(mc, e, snapFrom)) { Files.createDirectories(to.getParent()); image.writeToFile(to); finish("ok " + to); }
            catch (IOException ex) { finish("error " + ex); }
        }
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(true);
        if (overlay) drawOverlay(mc, partial);
        long now = System.nanoTime();
        if (now < traceUntil && mc.player != null) {
            LOG.info(String.format(Locale.ROOT, "SANDBOX trace %.3f s effect %.2f s yaw %.1f fps %d %s", (now - traceStart) * 1e-9,
                    effectTick != NONE ? (tick - effectTick + partial) / 20.0 : -1, mc.player.getYRot(), mc.getFps(),
                    said(SandboxPart::trace)));
        }
        Capture cap = capture;
        if (cap == null || effectTick == NONE || cap.next >= cap.times.length) return;
        if (cap.film != null) {
            if (!filmFrame) return;
            try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                cap.film.add(image);
            } catch (IOException ex) {
                LOG.error("SANDBOX film {} frame {}", cap.name, cap.next, ex);
                cap.film.failed = ex.getMessage();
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
            LOG.error("SANDBOX frame {} not written", to, ex);
        }
        cap.frames.add(String.format(Locale.ROOT, "{\"t\": %.2f, \"age\": %.3f, \"lost\": %d, \"file\": \"%s\", \"fps\": %d}", t, age,
                lost, file, mc.getFps()));
        LOG.info("SANDBOX shot {} age {} s (t = 0 at {}) fps {} day time {}; {}", file, String.format(Locale.ROOT, "%.3f", age), clock, mc.getFps(),
                mc.level.getDayTime() % 24000, said(SandboxPart::state));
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
        if (soft == null) soft = com.mojang.blaze3d.platform.GlUtil.getRenderer().toLowerCase(Locale.ROOT).matches(".*(llvmpipe|softpipe|swiftshader|software).*");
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
        LOG.info("SANDBOX tick rate {}", String.format(Locale.ROOT, "%.1f", r));
        onServer(false, srv -> srv.tickRateManager().setTickRate((float) r));
    }

    /** Whether this render is the film's next frame; sets the clock to its exact moment, or to a tick on if that is not reached yet. */
    private boolean filmDue() {
        Capture cap = capture;
        if (cap == null || effectTick == NONE || cap.next >= cap.times.length) return false;
        keepUp();
        double partial = effectTick + cap.times[cap.next] * 20 - tick;
        if (partial > 1.0001) {
            filmNext = 1;
            return false;
        }
        FrameClock.setPartial((float) Math.max(0, Math.min(1, partial)));
        // ticks to the next frame's: it lies in (tick, tick + 1]
        filmNext = cap.next + 1 < cap.times.length ? Math.clamp((long) Math.ceil(effectTick + cap.times[cap.next + 1] * 20 - 1e-6) - tick - 1, 0, 1) : 1;
        return true;
    }

    /** A fast card outruns the server's 20 ticks/s: waits for it. */
    private void keepUp() {
        for (int i = 0; i < 5000 && !leaving && clientTicks - behind > 1; i++) java.util.concurrent.locks.LockSupport.parkNanos(1_000_000L);
    }

    /** A film that was cut short: the client's own clock again, ffmpeg ended. */
    private void filmOver() {
        filming = false;
        if (capture != null && capture.film != null) capture.film.close();
    }

    /** The film's frame is exactly the size asked for: a compositor shrinks a window with a title bar under its screen. */
    private void exactSize(Minecraft mc) {
        if (sizing < 0) return;
        String[] want = System.getProperty("zentix.sandbox.frame", "").split("x");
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
            LOG.warn("SANDBOX film: sky clouds where they are", ex);
        }
    }

    /** Frames to ffmpeg as they are taken: a minute at 1920 × 1080 would be 5 GB of PNG. */
    private static final class Film {
        final double fps;
        private final Path to;
        @Nullable
        private Process ffmpeg;
        private boolean closed;
        /** Why a frame was not written: ffmpeg is missing or gone. */
        @Nullable
        private String failed;

        Film(Path to, double fps) {
            this.to = to;
            this.fps = fps;
        }

        void add(NativeImage image) throws IOException {
            if (closed) return;
            if (ffmpeg == null) {
                ffmpeg = new ProcessBuilder("ffmpeg", "-y", "-v", "error", "-f", "rawvideo", "-pix_fmt", "rgba", "-s", image.getWidth() + "x" + image.getHeight(),
                        "-r", String.format(Locale.ROOT, "%.4f", fps), "-i", "-", "-c:v", "libx264", "-preset", "veryfast", "-crf", "0", "-pix_fmt", "yuv444p", to.toString())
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
            if (ffmpeg == null) return failed == null ? "no frames" : failed;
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

    /** Numbers over the frame: the camera, then what each part tells. */
    private void drawOverlay(Minecraft mc, float partial) {
        List<String> lines = new ArrayList<>();
        Vec3 eye = mc.gameRenderer.getMainCamera().getPosition();
        lines.add(String.format(Locale.ROOT, "t %.2f s  eye %.0f m from point  fps %d", effectTick == NONE ? 0 : (tick - effectTick + partial) / 20.0,
                eye.distanceTo(site), mc.getFps()));
        for (SandboxPart p : parts) p.overlay(this, partial, lines::add);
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
     * The wall variants of {@code scenery house} ({@link Words#HOUSE_VARIANTS}) in the house's west wall at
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
        if (effectTick == NONE) return;
        long now = Minecraft.getInstance().level.getGameTime() - tick;
        int d = (int) Math.max(-200, Math.min(200, now - gameOffset));
        gameOffset = now;
        if (d == 0 || Math.abs(d) == 200) return;
        effectTick -= d;
        lost += d;
    }

    /** {@code later}: sets each armed box once per effect at its second; the blocks stay until {@code later off}. */
    private void laterDue() {
        if (effectTick == NONE) return;
        for (Later l : laters) {
            if (l.done == plays || (tick - effectTick) / 20.0 < l.c.number(0)) continue;
            l.done = plays;
            later(l.c);
            LOG.info("SANDBOX {} at effect second {}", l.c, String.format(Locale.ROOT, "%.2f", (tick - effectTick) / 20.0));
        }
    }

    private void later(Command c) {
        if (c.args().get(1).equals("server")) {
            server(String.join(" ", c.args().subList(2, c.args().size())));
            return;
        }
        BlockPos s = BlockPos.containing(site.x, GROUND + 1, site.z);
        BlockPos a = s.offset((int) c.number(1), (int) c.number(2), (int) c.number(3)), b = s.offset((int) c.number(4), (int) c.number(5), (int) c.number(6));
        onServer(false, server -> {
            var level = server.overworld();
            for (BlockPos p : BlockPos.betweenClosed(a, b)) replaced.addLast(java.util.Map.entry(p.immutable(), level.getBlockState(p)));
            console(server, "fill %d %d %d %d %d %d minecraft:%s".formatted(a.getX(), a.getY(), a.getZ(), b.getX(), b.getY(), b.getZ(), c.args().getLast()));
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
     * Camera — at {@link #camDist} from the point at bearing {@link #camBearing}, at {@link #camHeight} above the
     * ground, looking at the point.
     */
    public void placeCamera() {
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

    public void server(String command) {
        onServer(false, s -> console(s, command));
    }

    /** Task for the server thread. */
    public void onServer(java.util.function.Consumer<MinecraftServer> task) {
        onServer(false, task);
    }

    /** {@code effect}: the effect itself, whose end is waited for. */
    private void onServer(boolean effect, java.util.function.Consumer<MinecraftServer> action) {
        MinecraftServer s = Minecraft.getInstance().getSingleplayerServer();
        if (s == null) throw new IllegalStateException("no integrated server");
        s.execute(() -> {
            try {
                action.accept(s);
                if (effect) serverDone = true;
            } catch (RuntimeException ex) {
                LOG.error("SANDBOX server task failed", ex);
                serverError = ex.toString();
            }
        });
    }

    /** A command at the console of the server; server thread. */
    public static void console(MinecraftServer s, String command) {
        LOG.info("SANDBOX /{}", command);
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack(), command);
    }

    /** A command of the server at a place that must work: what went wrong comes back as the effect's error; server thread. */
    private static void play(MinecraftServer s, String command, Vec3 at) {
        LOG.info("SANDBOX /{} at {}", command, xyz(at));
        boolean[] worked = {false};
        List<String> said = new ArrayList<>();
        var from = new net.minecraft.commands.CommandSource() {
            @Override public void sendSystemMessage(Component text) { said.add(text.getString()); }
            @Override public boolean acceptsSuccess() { return true; }
            @Override public boolean acceptsFailure() { return true; }
            @Override public boolean shouldInformAdmins() { return false; }
        };
        s.getCommands().performPrefixedCommand(s.createCommandSourceStack().withSource(from).withPosition(at).withCallback((ok, result) -> worked[0] |= ok), command);
        if (!worked[0]) throw new IllegalStateException("/" + command + ": " + String.join(" ", said));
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
        return String.format(Locale.ROOT, "{\"name\": \"%s\", \"effect\": %s, \"site\": [%.1f, %.1f, %.1f], \"camera\": [%.1f, %.1f, %.1f, %.1f], "
                        + "\"audio\": {\"file\": \"%s\", \"start\": %d, \"from\": %.2f, \"seconds\": %.2f}, \"clock\": \"t = 0 at %s\", \"frames\": [%s]}\n",
                c.name, new com.google.gson.JsonPrimitive(lastEffect.toString()), site.x, site.y, site.z, camDist, camHeight, camBearing, camLook,
                FMLPaths.GAMEDIR.get().resolve("audio.wav").toAbsolutePath(), c.audioStart, (c.audioTick - effectTick) / 20.0, c.wavSeconds,
                clock, String.join(", ", c.frames));
    }

    private static void write(Path file, String text) {
        try {
            Path tmp = file.resolveSibling(file.getFileName() + ".tmp");
            Files.writeString(tmp, text.endsWith("\n") ? text : text + "\n", StandardCharsets.UTF_8);
            Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            LOG.error("SANDBOX: {} not written", file, e);
        }
    }

    /** What each part says, in one line. */
    private String said(java.util.function.Function<SandboxPart, String> what) {
        return String.join("; ", parts.stream().map(what).filter(t -> !t.isEmpty()).toList());
    }

    public static String xyz(Vec3 v) {
        return String.format(Locale.ROOT, "%.1f %.1f %.1f", v.x, v.y, v.z);
    }
}
