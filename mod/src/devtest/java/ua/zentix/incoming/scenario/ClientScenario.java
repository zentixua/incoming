package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.far.FarRenderer;
import ua.zentix.incoming.client.sound.ClientSounds;
import ua.zentix.incoming.entity.StrikeProjectile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;
import ua.zentix.sandbox.Sandbox;

/**
 * Client checks that need a whole start of their own (tools/client_scenario.sh), by system property incoming.scenario: a class for
 * each, and here the two that play a list of steps, {@code commands} and {@code replay}. What is judged by eye or ear is tried in the running game.
 */
@Mod(value = Incoming.MOD_ID, dist = Dist.CLIENT)
public final class ClientScenario {
    static final String WORLD = "incoming_scenario";

    private record Step(int at, Runnable action) {}

    private final List<Step> steps = new ArrayList<>();
    /**
     * Scenario commands, {@code wait:nuke}: tick, from which the steps are waiting for the detonation packet ({@code -1} - they are not waiting), and how many
     *  ticks they are already waiting for; the detonations that the client knew when the steps stood up are not the same detonations.
     */
    private int nukeGate = -1, nukeGateWaited, frontGate = -1, frontGateWaited;
    /** {@code wait:blast}: tick, from which steps wait for the next explosion on the embedded server; explosions from launch. */
    private final java.util.ArrayDeque<Integer> blastGates = new java.util.ArrayDeque<>();
    private final java.util.concurrent.atomic.AtomicInteger serverBlasts = new java.util.concurrent.atomic.AtomicInteger();
    private int blastGateSeen = -1, blastGateWaited;
    private final java.util.Set<Integer> nukeGateSeen = new java.util.HashSet<>();
    private boolean started;
    private int tick = -1;
    private Vec3 target = Vec3.ZERO;
    /** {@code incoming.server}: join this dedicated server (host:port) instead of opening a world; null in a world. */
    private static final String JOIN = System.getProperty("incoming.server");

    public ClientScenario(IEventBus modBus) {
        String scenario = System.getProperty("incoming.scenario");
        if (scenario == null) return;
        ua.zentix.incoming.gametest.TestScale.realWaveOnStart();
        // script lines, sandbox and samples write the layer time on the GPU in parts: the sample is always running
        ua.zentix.incoming.client.fx.layer.LayerTimes.always();
        if ("release-check".equals(scenario)) {
            new ReleaseCheckClient();
            return;
        }
        if ("soak".equals(scenario)) {
            new SoakPlayer(); // a player of a server that runs for hours (tools/soak.py)
            return;
        }
        if ("line".equals(scenario)) {
            new LinePlayer(); // the same with a stand-in for Voxy, to measure what a line carries (tools/line.py)
            return;
        }
        if (scenario.startsWith("mp-")) {
            if (scenario.startsWith("mp-gate")) new GateScenario(scenario.endsWith("-a"));
            else
            new MultiplayerScenario(scenario.endsWith("-a"), scenario.startsWith("mp-house"), Integer.getInteger("incoming.mp.burst", 0)); // your own server, without a script world (tools/mp_scenario.sh)
            return;
        }
        if ("leak".equals(scenario)) {
            new LeakCheck(); // entries into the world and memory measurements in the menu are their own (LeakCheck), the world is opened by itself on each entry
            return;
        }
        if ("viewfx".equals(scenario)) {
            new ViewFxScenario();
            return;
        }
        if ("matter-blocks".equals(scenario)) {
            new MatterBlocksScenario(); // gas cells of blocks: cost per brick, a raid's worth, changes (MatterBlocksScenario)
            return;
        }
        if (scenario.startsWith("firstuse")) {
            new FirstUse(); // a new player's first-use screens in the client's language, a fresh flat world
            return;
        }
        if ("sandbox".equals(scenario)) {
            Sandbox.open(); // sandbox effects: your own flat world, commands /fx, hot swap (tools/sandbox.sh)
            return;
        }
        NeoForge.EVENT_BUS.addListener(this::onScreen);
        if ("trailer".equals(scenario)) {
            new ua.zentix.incoming.scenario.trailer.Trailer(); // your script and recording (tools/trailer)
            return;
        }
        if ("guide".equals(scenario)) {
            new GuideShots(); // player Guide Frames (docs/guide, tools/guide_images.sh)
            return;
        }
        NeoForge.EVENT_BUS.addListener(this::onTick);
        switch (scenario) {
            case "replay" -> planReplay();
            case "commands" -> planCommands();
            case "far-land" -> new FarLandCheck(); // Voxy's far land in a Flashback replay
            case "export" -> new ExportCheck(); // a Flashback video begins with what the replay shows there
            default -> throw new IllegalArgumentException("no client scenario " + scenario);
        }
    }

    private void onScreen(ScreenEvent.Init.Post e) {
        // a world copy made with experimental settings (a server's world, Zearth Silo) asks once before loading: the scenario
        // answers "I know what I'm doing" itself (a client without a window has nobody to click)
        if (started && System.getProperty("incoming.world") != null) {
            for (var child : e.getScreen().children()) {
                if (child instanceof net.minecraft.client.gui.components.Button b
                        && b.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                        && t.getKey().equals("selectWorld.backupJoinSkipButton")) {
                    Incoming.LOG.info("SCENARIO world copy with experimental settings: loading it as it is");
                    b.onPress();
                    return;
                }
            }
        }
        // a join that fails or drops leaves the client on the disconnect screen with no world ticks: end the run
        if (started && JOIN != null && e.getScreen() instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
            Incoming.LOG.error("SCENARIO disconnected from {}: {}", JOIN, e.getScreen().getTitle().getString());
            Incoming.LOG.info("SCENARIO done");
            Minecraft.getInstance().stop();
            return;
        }
        if (started || !(e.getScreen() instanceof TitleScreen)) return;
        started = true;
        Minecraft mc = Minecraft.getInstance();
        // a dedicated server instead of a world (incoming.server=host:port, the commands scenario): the player's
        //  multiplayer case, with the server's own JVM elsewhere; the commands go to it as chat commands of an operator
        if (JOIN != null) {
            Incoming.LOG.info("SCENARIO connect {}", JOIN);
            var data = new net.minecraft.client.multiplayer.ServerData("incoming-scenario", JOIN,
                    net.minecraft.client.multiplayer.ServerData.Type.OTHER);
            // the server's recommended resource pack is taken, as a player who answered yes once (no prompt to click)
            data.setResourcePackStatus(net.minecraft.client.multiplayer.ServerData.ServerPackStatus.ENABLED);
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(e.getScreen(), mc,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(JOIN), data, false, null);
            return;
        }
        // player's world copy (tools/prod_client.py --world): open it instead of creating a scenario world
        String world = System.getProperty("incoming.world");
        if (world != null) {
            mc.createWorldOpenFlows().openWorld(world, () -> Incoming.LOG.error("SCENARIO world did not open {}", world));
            return;
        }
        createWorld(e.getScreen());
    }

    /** The scenario world is recreated (the previous one is deleted); {@code parent} - screen where to return if the world is not created. */
    static void createWorld(Screen parent) {
        Minecraft mc = Minecraft.getInstance();
        deleteOldWorld(mc.gameDirectory.toPath().resolve("saves").resolve(WORLD));
        GameRules rules = new GameRules();
        rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
        rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
        rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
        LevelSettings settings = new LevelSettings(WORLD, GameType.CREATIVE, false, Difficulty.PEACEFUL, true, rules, WorldDataConfiguration.DEFAULT);
        mc.createWorldOpenFlows().createFreshLevel(WORLD, settings, new WorldOptions(20260927L, List.of("trailer", "guide").contains(System.getProperty("incoming.scenario")), false),
                WorldPresets::createNormalWorldDimensions, parent);
    }

    private static void deleteOldWorld(Path dir) {
        if (!Files.isDirectory(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException ex) {
            Incoming.LOG.warn("SCENARIO failed to delete old script world", ex);
        }
    }

    private void onTick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null) return;
        tick++;
        if (nukeGate >= 0 && tick >= nukeGate) holdForNuke();
        if (frontGate >= 0 && tick >= frontGate && nukeGate < 0) holdForFront();
        if (!blastGates.isEmpty() && tick >= blastGates.getFirst()) holdForBlast();
        for (Step s : List.copyOf(steps)) {
            if (s.at == tick) s.action.run();
        }
        if (tick % 10 == 0) logSound();
        if (tick % 10 == 0 && (!ua.zentix.incoming.client.hud.ClientFlights.all().isEmpty() || ua.zentix.incoming.client.cam.ProjectileCamera.isActive())) logFlights();
        if (tick % 100 == 0) {
            // the embedded server shares the processor with the client: its tick is next to fps - whose drawdown is it
            var server = mc.getSingleplayerServer();
            if (server == null) Incoming.LOG.info("SCENARIO fps {}", mc.getFps());
            else Incoming.LOG.info("SCENARIO fps {}, server {} ms/tick", mc.getFps(), String.format(java.util.Locale.ROOT, "%.1f", server.getAverageTickTimeNanos() / 1e6));
        }
        if (tick % 20 == 0) {
            String far = FarRenderer.describe();
            if (!far.isEmpty()) Incoming.LOG.info("SCENARIO far {}", far);
            String nuke = ua.zentix.incoming.client.nuclear.NukeSounds.describe();
            if (!nuke.isEmpty()) Incoming.LOG.info("SCENARIO nuke-sound {}", nuke);
            String blast = ua.zentix.incoming.client.sound.BlastSounds.describe();
            if (!blast.isEmpty()) Incoming.LOG.info("SCENARIO blast-sound {}", blast);
            if ("commands".equals(System.getProperty("incoming.scenario"))) Incoming.LOG.info("SCENARIO hearing {}", ua.zentix.incoming.client.nuclear.Deafness.describe());
        }
        // a live detonation in view is not "far": its layer GPU by pass, smoke fill and near dust every half second, from
        // the flash on (the "far" line above starts only once distant blasts exist)
        if (tick % 10 == 0 && !ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().isEmpty())
            Incoming.LOG.info("SCENARIO nuke-layer smoke {}; near {}; layer {}", FarRenderer.describeSmoke(),
                    ua.zentix.incoming.client.nuclear.NukeDust.describe(), ua.zentix.incoming.client.fx.layer.FxLayer.describeTiming());
    }


    /**
     * Epicenter of scenario firestorm: where in 1,6 km around there is the most flammable land by biome ({@link #pickEpicentre}); in the world
     *  scenario, the spawn point has ice, snow and sea, but they don’t burn. We are not looking for a village: there is none closer than 1,6 km, and the search cost
     *  minutes of server flow.
     */
    private volatile int fsX = 0, fsZ = -1000;
    /** The shooting points are 2 km and 800 m south of the epicenter. */
    private static final int FS_FAR = 2000, FS_ROOF = 800;

    /** The client's highest relief is in the 8 blocks around the column (the shooting point is above it, and not in the ice spire nearby). */
    private static int around(int x, int z) {
        int top = 0;
        for (int dx = -8; dx <= 8; dx += 2) {
            for (int dz = -8; dz <= 8; dz += 2) top = Math.max(top, ground(x + dx, z + dz));
        }
        return top;
    }

    /**
     * Is the place on fire according to the biome of the world (without chunks: noise of server biomes): forest, taiga, plains, savannah, jungle, meadows - yes; sea,
     * rivers, beaches, snow and ice, deserts and mountains - no (the storm does not burn water, ice and snow).
     */
    private static boolean burns(net.minecraft.server.level.ServerLevel level, int x, int z) {
        var source = level.getChunkSource();
        var biome = source.getGenerator().getBiomeSource().getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(x), net.minecraft.core.QuartPos.fromBlock(64),
                net.minecraft.core.QuartPos.fromBlock(z), source.randomState().sampler());
        if (biome.value().getBaseTemperature() < 0.3f) return false;
        return biome.is(net.minecraft.tags.BiomeTags.IS_FOREST) || biome.is(net.minecraft.tags.BiomeTags.IS_TAIGA) || biome.is(net.minecraft.tags.BiomeTags.IS_SAVANNA)
                || biome.is(net.minecraft.tags.BiomeTags.IS_JUNGLE) || biome.is(net.minecraft.world.level.biome.Biomes.PLAINS)
                || biome.is(net.minecraft.world.level.biome.Biomes.SUNFLOWER_PLAINS) || biome.is(net.minecraft.world.level.biome.Biomes.MEADOW);
    }

    /** Ground zeros already chosen by {@code site:} (each new one at least {@link #SITE_APART} blocks from them). */
    private final List<int[]> sites = new ArrayList<>();
    private static final int SITE_APART = 40_000;

    /**
     * {@code site:<biomes>}: on a 2 km grid within 120 km, the ground zero whose ring within 2 km and camera line 1–16 km south are most
     * often one of {@code biomes} (ids, or {@code #}tags), at least {@link #SITE_APART} from previous sites; teleports 150 blocks above its ground,
     * facing north. Biomes from the generator (no chunk loading).
     */
    private void pickSite(String biomes) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        int[] best = server.submit(() -> {
            var level = server.overworld();
            var source = level.getChunkSource();
            List<String> want = List.of(biomes.split(","));
            java.util.function.BiPredicate<Integer, Integer> match = (x, z) -> {
                var b = source.getGenerator().getBiomeSource().getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(x), net.minecraft.core.QuartPos.fromBlock(64),
                        net.minecraft.core.QuartPos.fromBlock(z), source.randomState().sampler());
                for (String w : want) {
                    if (w.startsWith("#") ? b.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME,
                            net.minecraft.resources.ResourceLocation.parse(w.substring(1))))
                            : b.is(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.BIOME,
                            net.minecraft.resources.ResourceLocation.parse(w)))) return true;
                }
                return false;
            };
            int bx = 0, bz = 0;
            double bestScore = -1;
            for (int cx = -120_000; cx <= 120_000; cx += 2000) {
                for (int cz = -120_000; cz <= 120_000; cz += 2000) {
                    boolean near = false;
                    for (int[] o : sites) near |= Math.hypot(o[0] - cx, o[1] - cz) < SITE_APART;
                    if (near) continue;
                    int hit = 0, all = 0;
                    for (int r = 0; r <= 2000; r += 1000) {
                        int n = r == 0 ? 1 : 8;
                        for (int i = 0; i < n; i++) {
                            double a = 2 * Math.PI * i / n;
                            all++;
                            if (match.test(cx + (int) (r * Math.cos(a)), cz + (int) (r * Math.sin(a)))) hit++;
                        }
                    }
                    for (int d = 1000; d <= 16_000; d += 1000) {
                        all++;
                        if (match.test(cx, cz + d)) hit++;
                    }
                    double score = (double) hit / all;
                    if (score > bestScore) {
                        bestScore = score;
                        bx = cx;
                        bz = cz;
                    }
                }
            }
            int ground = source.getGenerator().getBaseHeight(bx, bz, Heightmap.Types.WORLD_SURFACE_WG, level, source.randomState());
            Incoming.LOG.info("SCENARIO site {} at {} {} ground {} (biome share {})", biomes, bx, bz, ground, String.format(java.util.Locale.ROOT, "%.2f", bestScore));
            return new int[]{bx, bz, ground};
        }).join();
        sites.add(best);
        cmd(String.format(java.util.Locale.ROOT, "tp @s %d %d %d 180 8", best[0], best[2] + 150, best[1]));
    }

    /**
     * Epicenter: from points through 500 blocks in 4 km from the point of appearance - the one with the most burning places in 1,6 km (rings through
     * 400 blocks), and land under the shooting points in 800 m and 2 km to the south.
     */
    private void pickEpicentre() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        server.submit(() -> {
            var level = server.overworld();
            int bestX = fsX, bestZ = fsZ;
            double best = -1;
            for (int cx = -4000; cx <= 4000; cx += 500) {
                for (int cz = -4000; cz <= 4000; cz += 500) {
                    int hit = 0, all = 0;
                    for (int r = 0; r <= 1600; r += 400) {
                        int n = r == 0 ? 1 : r / 50;
                        for (int i = 0; i < n; i++) {
                            double a = 2 * Math.PI * i / n;
                            all++;
                            if (burns(level, cx + (int) (r * Math.cos(a)), cz + (int) (r * Math.sin(a)))) hit++;
                        }
                    }
                    double score = (double) hit / all + (burns(level, cx, cz + FS_ROOF) ? 0.1 : 0) + (burns(level, cx, cz + FS_FAR) ? 0.1 : 0);
                    if (score > best) {
                        best = score;
                        bestX = cx;
                        bestZ = cz;
                    }
                }
            }
            fsX = bestX;
            fsZ = bestZ;
            Incoming.LOG.info("SCENARIO firestorm epicentre {} {} (burnable land score {})", fsX, fsZ, String.format(java.util.Locale.ROOT, "%.2f", best));
        }).join();
    }

    /** The top of the relief in the client’s column (there is no chunk - 64). */
    private static int ground(int x, int z) {
        var level = Minecraft.getInstance().level;
        if (!level.hasChunk(x >> 4, z >> 4)) return 64;
        return Math.max(level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z), 63);
    }

    /** A {@code diag:} step: one pall-pass diagnostic ({@link DiagSteps}); {@code rdc} also takes a RenderDoc capture. */
    private void pallDiag(String arg) {
        if (arg.strip().equals("rdc")) {
            renderDocCapture();
            Incoming.LOG.info("SCENARIO diag {}", arg);
        } else {
            DiagSteps.apply(arg);
        }
    }

    /**
     * {@code diag:rdc}: RenderDoc takes the next frame. The client runs under {@code renderdoccmd capture} (prod_client.py
     * {@code INCOMING_JAVA_WRAP}); its in-app API ({@code RENDERDOC_GetAPI}, version 1.1.2) is asked from the injected library,
     * so no UI is needed to trigger the capture. Linux only; without RenderDoc in the process the step logs that and does nothing.
     */
    private static void renderDocCapture() {
        if (org.lwjgl.system.Platform.get() != org.lwjgl.system.Platform.LINUX) {
            Incoming.LOG.warn("SCENARIO diag rdc: the RenderDoc trigger is Linux only");
            return;
        }
        long lib = org.lwjgl.system.linux.DynamicLinkLoader.dlopen("librenderdoc.so", 2 | 4); // RTLD_NOW | RTLD_NOLOAD
        if (lib == 0) { Incoming.LOG.warn("SCENARIO diag rdc: RenderDoc is not in the process"); return; }
        long getApi = org.lwjgl.system.linux.DynamicLinkLoader.dlsym(lib, "RENDERDOC_GetAPI");
        try (org.lwjgl.system.MemoryStack stack = org.lwjgl.system.MemoryStack.stackPush()) {
            org.lwjgl.PointerBuffer api = stack.mallocPointer(1);
            int ok = org.lwjgl.system.JNI.invokePI(10102, org.lwjgl.system.MemoryUtil.memAddress(api), getApi);
            if (ok != 1 || api.get(0) == 0) { Incoming.LOG.warn("SCENARIO diag rdc: RENDERDOC_GetAPI returned {}", ok); return; }
            // RENDERDOC_API_1_1_2: TriggerCapture is the 16th entry of the function table
            long trigger = org.lwjgl.system.MemoryUtil.memGetAddress(api.get(0) + 15L * org.lwjgl.system.Pointer.POINTER_SIZE);
            org.lwjgl.system.JNI.invokeV(trigger);
            Incoming.LOG.info("SCENARIO diag rdc: capture triggered");
        } finally {
            org.lwjgl.system.linux.DynamicLinkLoader.dlclose(lib); // the RTLD_NOLOAD open's reference
        }
    }

    /**
     * Time skip to {@code ageSeconds} after the detonation: the server clock goes there (all players get a time packet), the
     *  client has a rewind, like a replay: storm, pall and everything nuclear - according to the new age of the detonation.
     */
    private void fsSkip(double ageSeconds) {
        var server = Minecraft.getInstance().getSingleplayerServer();
        var d = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().getLast().d;
        long target = d.gameTime() + Math.round(ageSeconds * 20);
        Incoming.LOG.info("SCENARIO firestorm skip to {} s after the burst", String.format(java.util.Locale.ROOT, "%.0f", ageSeconds));
        server.execute(() -> {
            var level = server.overworld();
            ((net.minecraft.world.level.storage.ServerLevelData) level.getLevelData()).setGameTime(target);
            server.getPlayerList().broadcastAll(new net.minecraft.network.protocol.game.ClientboundSetTimePacket(level.getGameTime(), level.getDayTime(),
                    level.getGameRules().getBoolean(GameRules.RULE_DAYLIGHT)));
        });
        at(tick + 15, ua.zentix.incoming.client.nuclear.ClientNuclear::rewound);
    }

    /**
     * The same frame without pall (quality OFF for two or three frames; on llvmpipe ticks come in batches between frames - shot via
     * 8 tick): what pall does with the frame - the light of the wall of dust and the world behind it.
     */
    private void offShot(int t, String name) {
        offShot(t, name, 8);
    }

    /** The same, the picture is done using {@code wait} tick (with the shader pack on the software OpenGL the frame is drawn less often). */
    private void offShot(int t, String name, int wait) {
        var quality = ua.zentix.incoming.IncomingConfig.CLIENT.effectsQuality;
        var was = new Object() { ua.zentix.incoming.IncomingConfig.Client.EffectsQuality q; };
        at(t + 2, () -> {
            was.q = quality.get();
            quality.set(ua.zentix.incoming.IncomingConfig.Client.EffectsQuality.OFF);
        });
        shot(t + 2 + wait, "pall_" + name);
        at(t + 3 + wait, () -> quality.set(was.q));
    }





    /** Short flights from afar, without a launcher (for the strike scenario: the projectile arrives in ~5 s). */
    private static void quickFlights() {
        var c = ua.zentix.incoming.IncomingConfig.SERVER;
        c.launchNearPlayer.set(false);
        c.droneFlightTime.set(5);
        c.missileFlightTime.set(5);
        c.bomberFlightTime.set(5);
    }

    /**
     * launch with the player's launcher: a platform in the sky (flat and firm), launcher Shahed turns behind; camera
     *  of the projectile from the launch itself - side view of the launcher, acceleration, accelerator separation, side, impact and flyby of the explosion;
     *  then the same for the cruise missile. The flights were shortened (Shahed 20 s, rocket 12 s) so that the scenario lasted minutes.
     */
    private void planReplay() {
        at(40, () -> {
            cmd("time set 6000");
            cmd("weather clear");
            cmd("tp @s 0 200 0 0 0");
            // the site is longer than the script's rendering range: without this, fill sometimes responds “not loaded”
            cmd("forceload add -32 -48 32 136");
        });
        at(200, () -> {
            var c = ua.zentix.incoming.IncomingConfig.SERVER;
            c.launchNearPlayer.set(true);
            c.droneFlightTime.set(20);
            c.missileFlightTime.set(12);
            // platform in the sky: flat and solid under the launcher, the target is on it in 120 blocks ahead
            cmd("fill -30 199 -40 30 199 130 minecraft:smooth_stone");
            cmd("fill -2 200 118 2 202 122 minecraft:oak_planks");
            cmd("tp @s 0.5 200 0.5 0 5");
            target = new Vec3(0.5, 203, 120.5);
        });
        // launch, and immediately the camera: launch plan from the side, side, hit
        at(230, () -> cmd(String.format(java.util.Locale.ROOT, "incoming drone at %.1f %.1f %.1f", target.x, target.y, target.z)));
        // the server running llvmpipe is lagging behind: the projectile may not be on the list yet - try again
        for (int t = 236; t <= 266; t += 10) {
            at(t, () -> {
                if (!ua.zentix.incoming.client.cam.ProjectileCamera.isActive()) ua.zentix.incoming.client.cam.ProjectileCamera.cycle();
            });
        }
        for (int t = 240; t <= 1000; t += 8) shot(t, "drone");
        // repeat: another nuclear explosion in the recording (1 kt, behind the back in 700 blocks), its rewind is checked by ReplayCheck
        at(1004, () -> cmd("incoming nuke now at 500 100 -500 1 air"));
        at(1010, () -> {
            ua.zentix.incoming.client.cam.ProjectileCamera.exit();
            cmd(String.format(java.util.Locale.ROOT, "incoming missile at %.1f %.1f %.1f", target.x, target.y, target.z));
        });
        at(1016, ua.zentix.incoming.client.cam.ProjectileCamera::cycle);
        for (int t = 1020; t <= 1500; t += 6) shot(t, "missile");
        at(1510, ua.zentix.incoming.client.cam.ProjectileCamera::exit);
        at(1520, () -> {
            new ReplayCheck(); // exit from the world, replay Flashback is saved and opened - then ReplayCheck
        });
    }

    /**
     * Commands from {@code incoming.commands} (semicolon-separated, except semicolons in brackets or quotes —
     * {@link ScenarioCommands}) in the open world or on the joined server ({@code incoming.server}), to check modpack mods respond (e.g. a recording copy:
     * {@code /dh pregen status}, {@code /chunky}); replies go to chat, chat to the client log.
     * Besides commands: {@code wait:N} adds N ticks (0…{@value CommandPlan#MAX_WAIT}); {@code wait:nuke} makes later steps
     * relative to client receipt of a new detonation packet (once per scenario; server may lag the client clock, so a
     * "N ticks after launch" frame would precede detonation); {@code shot:name} takes a screenshot {@code name_tick.png};
     * {@code hud:off}/{@code hud:on} hide/restore the interface (like F1: command-reply chat does not obscure the frame,
     * but goes to the client log as before). Steps run sequentially: 40 ticks after a command ({@code incoming.commands.gap},
     * from 1: count entities once per second), 20 after a screenshot, 1 after {@code hud:} (screenshot takes the already
     * rendered frame; on the same tick it would still have the interface), with {@code wait:N} added to these
     * ({@code cmd;wait:1200;shot:x} captures 1240 ticks after the command). Invalid {@code wait:} is logged and skipped:
     * an exception here would stop mod loading and prevent "SCENARIO done".
     */
    private void planCommands() {
        CommandPlan plan = CommandPlan.parse(System.getProperty("incoming.commands", ""),
                Math.max(1, Integer.getInteger("incoming.commands.gap", 40)));
        for (String w : plan.warnings()) Incoming.LOG.warn("SCENARIO commands: {}", w);
        if (plan.nukeGate() >= 0) nukeGate = plan.nukeGate();
        if (plan.frontGate() >= 0) frontGate = plan.frontGate();
        // wait:blast counts the integrated server's explosions; on a joined server, the blasts whose packet the client received
        blastGates.addAll(plan.blastGates());
        if (!blastGates.isEmpty() && JOIN == null) {
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Start e) -> {
                if (!e.getLevel().isClientSide()) serverBlasts.incrementAndGet();
            });
        }
        for (CommandPlan.Step step : plan.steps()) {
            if (JOIN != null && step.kind().ownServer()) {
                Incoming.LOG.warn("SCENARIO commands: {} needs the world's own server, skipped on {}", step.kind(), JOIN);
                continue;
            }
            switch (step.kind()) {
                case SHOT -> shot(step.tick(), step.arg());
                case HUD_OFF, HUD_ON -> {
                    boolean hide = step.kind() == CommandPlan.Kind.HUD_OFF;
                    at(step.tick(), () -> Minecraft.getInstance().options.hideGui = hide);
                }
                case COMMAND -> at(step.tick(), () -> cmd(step.arg()));
                case STORM -> at(step.tick(), () -> ua.zentix.incoming.client.nuclear.NukePall.firestorm(step.arg().equals("on")));
                case BURNABLE -> at(step.tick(), () -> {
                    pickEpicentre();
                    cmd(String.format(java.util.Locale.ROOT, "tp @s %d 200 %d", fsX, fsZ));
                });
                // on a dedicated server these are its own config (incoming-server.toml there): this client cannot set them
                case MAX_YIELD -> at(step.tick(), () -> {
                    if (JOIN != null) Incoming.LOG.info("SCENARIO maxyield:{} is the server's config on {}", step.arg(), JOIN);
                    else ua.zentix.incoming.IncomingConfig.SERVER.nukeMaxYield.set(Integer.parseInt(step.arg()));
                });
                case SITE -> at(step.tick(), () -> pickSite(step.arg()));
                case WAVE -> at(step.tick(), () -> {
                    if (JOIN != null) {
                        Incoming.LOG.info("SCENARIO wave:{} is the server's config on {}", step.arg(), JOIN);
                        return;
                    }
                    ua.zentix.incoming.IncomingConfig.SERVER.scalePreset.set(ua.zentix.incoming.IncomingConfig.ScalePreset.CUSTOM);
                    ua.zentix.incoming.IncomingConfig.SERVER.nukeWaveSpeed.set(Double.parseDouble(step.arg()));
                });
                case PALL -> at(step.tick(), () -> ua.zentix.incoming.IncomingConfig.CLIENT.effectsQuality.set(
                        ua.zentix.incoming.IncomingConfig.Client.EffectsQuality.valueOf(step.arg())));
                case PAIR -> {
                    shot(step.tick(), step.arg());
                    offShot(step.tick() + 1, step.arg() + "_off", 3);
                }
                case DIAG -> at(step.tick(), () -> pallDiag(step.arg()));
                case PAUSE -> at(step.tick(), () -> pauseGame(step.arg().equals("on")));
                case SLEEP -> at(step.tick(), ClientScenario::sleepInBed);
                case SKIP -> at(step.tick(), () -> fsSkip(Double.parseDouble(step.arg())));
                case FRAMES -> at(step.tick(), () -> frameRun(step.arg()));
                case LEAVE -> at(step.tick(), ReplayCheck::leaveAndStop);
                case RENDER -> at(step.tick(), () -> renderSwitch(step.arg().equals("on")));
                case STALL -> at(step.tick(), () -> {
                    long ms = 50L * Integer.parseInt(step.arg());
                    Incoming.LOG.info("SCENARIO stall {} ms", ms);
                    stallBlast = ua.zentix.incoming.client.fx.BlastTime.ticks();
                    stallServer = serverGameTime();
                    try {
                        Thread.sleep(ms);
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                    }
                    afterGap = 0;
                    renderSwitch(true);
                });
            }
        }
        at(plan.end(), () -> {
            Incoming.LOG.info("SCENARIO done");
            Minecraft.getInstance().stop();
        });
    }

    /**
     * Frames drawn since the last {@code render:on} (-1: none hidden yet) and the frame's start.
     */
    private static int afterGap = -1;
    private static long gapFrameFrom;
    private static boolean gapListening;
    private static final int GAP_FRAMES = 12;

    /**
     * {@code render:off|on}: a hidden game window (client ticks run, {@code Minecraft.noRender} skips the game
     * renderer). The first {@link #GAP_FRAMES} frames after it come back each log their render time.
     */
    private static void renderSwitch(boolean on) {
        Minecraft.getInstance().noRender = !on;
        Incoming.LOG.info("SCENARIO render {}", on ? "on" : "off");
        if (!on) return;
        afterGap = 0;
        if (gapListening) return;
        gapListening = true;
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Pre e) -> {
            if (afterGap < 0 || afterGap >= GAP_FRAMES) return;
            gapFrameFrom = System.nanoTime();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> {
            if (afterGap < 0 || afterGap >= GAP_FRAMES) return;
            long took = System.nanoTime() - gapFrameFrom;
            Incoming.LOG.info(String.format(java.util.Locale.ROOT, "SCENARIO after gap frame %d: render %.1f ms", afterGap, took / 1e6));
            afterGap++;
            if (stallServer >= 0) {
                // how far the effects' clock (blast ages) is behind the server's since the stall began
                long server = serverGameTime() - stallServer, effects = ua.zentix.incoming.client.fx.BlastTime.ticks() - stallBlast;
                Incoming.LOG.info(String.format(java.util.Locale.ROOT,
                        "SCENARIO after stall: server ran %d ticks, effects %d, behind %.2f s (moved %d)", server, effects,
                        (server - effects) / 20.0, ua.zentix.incoming.client.ClientStall.moved()));
            }
        });
    }

    /** At the stall: the effects' clock and the integrated server's game time; -1 none. */
    private static long stallBlast, stallServer = -1;

    /** The integrated server's overworld game time (-1 on a joined server). */
    private static long serverGameTime() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        return server == null ? -1 : server.overworld().getGameTime();
    }



    /**
     * {@code wait:nuke}: until a packet of a new detonation has arrived to the client, all steps after this tick are shifted to tick.
     *  There is no detonation after {@value CommandPlan#MAX_WAIT} tick - a line in the log, and the steps go further.
     */
    private void holdForNuke() {
        var known = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
        if (tick == nukeGate) known.forEach(a -> nukeGateSeen.add(a.d.id()));
        boolean arrived = known.stream().anyMatch(a -> !nukeGateSeen.contains(a.d.id()));
        if (arrived || nukeGateWaited >= CommandPlan.MAX_WAIT) {
            if (arrived) Incoming.LOG.info("SCENARIO commands: the explosion came, the steps were waiting {} tick", nukeGateWaited);
            else Incoming.LOG.warn("SCENARIO commands: no detonation for {} tick - steps go further", nukeGateWaited);
            nukeGate = -1;
            return;
        }
        nukeGateWaited++;
        holdLater();
    }

    private String clientBlastLast;
    private int clientBlastCount;

    /** Blasts the client has received since the first call: each change of the newest distant blast ({@code FarBlasts.describeLast}). */
    private int clientBlasts() {
        String last = ua.zentix.incoming.client.far.FarBlasts.describeLast();
        if (clientBlastLast != null && !last.equals(clientBlastLast)) clientBlastCount++;
        clientBlastLast = last;
        return clientBlastCount;
    }

    /**
     * {@code wait:blast}: Until a new explosion has started on the embedded server (on a joined
     * server: until the client has received a new blast's packet), all steps after this tick (and the following
     *  waiting points) are shifted by tick; the light of the explosion reaches the client with the next package. There is no explosion for
     * {@link #BLAST_WAIT} tick - a line in the log, and the steps move on.
     */
    private void holdForBlast() {
        int now = JOIN == null ? serverBlasts.get() : clientBlasts();
        if (blastGateSeen < 0) blastGateSeen = now;
        boolean arrived = now > blastGateSeen;
        if (arrived || blastGateWaited >= BLAST_WAIT) {
            if (arrived) Incoming.LOG.info("SCENARIO commands: explosion, steps were waiting {} tick", blastGateWaited);
            else Incoming.LOG.warn("SCENARIO commands: no explosion after {} tick - steps go further", blastGateWaited);
            blastGates.removeFirst();
            blastGateSeen = -1;
            blastGateWaited = 0;
            return;
        }
        blastGateWaited++;
        holdLater();
    }

    /**
     * {@code wait:front}: until the newest detonation's in-game front has passed the camera's ground point (the burst's distance to
     * the ground under the player), all later steps shift by a tick: frames at fixed times after the front passes the camera.
     * No detonation or no passage within {@value CommandPlan#MAX_WAIT} ticks: a line in the log, and the steps go on.
     */
    private void holdForFront() {
        var p = Minecraft.getInstance().player;
        var newest = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().stream()
                .min(java.util.Comparator.comparingDouble(a -> a.ticks(0)));
        if (newest.isPresent() && p != null) {
            var a = newest.get();
            var level = Minecraft.getInstance().level;
            int x = net.minecraft.util.Mth.floor(p.getX()), z = net.minecraft.util.Mth.floor(p.getZ());
            double ground = level != null && level.getChunkSource().hasChunk(x >> 4, z >> 4)
                    ? level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, x, z) : p.getY();
            double r = a.d.burst().distanceTo(new net.minecraft.world.phys.Vec3(p.getX(), ground, p.getZ()));
            if (a.ticks(0) >= a.d.arrivalTicks(r)) {
                Incoming.LOG.info("SCENARIO commands: the front passed the camera's ground point ({} m from the burst, {} s after it, "
                        + "world game time {}); the steps were waiting {} tick", Math.round(r), String.format(java.util.Locale.ROOT, "%.2f", a.ticks(0) / 20),
                        level == null ? -1 : level.getGameTime(), frontGateWaited);
                frontGate = -1;
                return;
            }
        }
        if (frontGateWaited >= CommandPlan.MAX_WAIT) {
            Incoming.LOG.warn("SCENARIO commands: no front passage for {} tick - steps go further", frontGateWaited);
            frontGate = -1;
            return;
        }
        frontGateWaited++;
        holdLater();
    }

    /**
     * One tick of waiting at a gate: every later step and every later gate ({@code wait:nuke}, {@code wait:front}, the next
     * {@code wait:blast}) move a tick, so a gate planned after this one still comes after the steps before it.
     */
    private void holdLater() {
        steps.replaceAll(s -> s.at >= tick ? new Step(s.at + 1, s.action) : s);
        nukeGate = CommandPlan.later(nukeGate, tick);
        frontGate = CommandPlan.later(frontGate, tick);
        java.util.List<Integer> gates = new ArrayList<>(blastGates);
        blastGates.clear();
        for (int g : gates) blastGates.add(CommandPlan.later(g, tick));
    }

    /** Longest wait for an explosion ({@code wait:blast}): Shahed's flight at 5 km, tick. */
    private static final int BLAST_WAIT = 3600;

    /**
     * Step {@code pause:on|off}: the single-player pause without its menu (as F3+Esc), so a frame shows the held world; the
     * scenario keeps counting client ticks (they run under the pause), the integrated server and the client level stop.
     * Vanilla's "Game Paused" title stays at the top of the frame. {@code pause:off} closes only that screen.
     */
    private void pauseGame(boolean on) {
        Minecraft mc = Minecraft.getInstance();
        if (on) mc.pauseGame(true);
        else if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen) mc.setScreen(null);
        // vanilla decides the pause in the next frame's tick: read what it decided (a published world or another open screen
        // does not pause)
        at(tick + 2, () -> Incoming.LOG.info("SCENARIO pause {}: paused {}, screen {}", on ? "on" : "off", mc.isPaused(),
                mc.screen == null ? "none" : mc.screen.getClass().getSimpleName()));
    }

    /**
     * Step {@code sleep}: the camera player lies down, through vanilla's own check ({@code ServerPlayer.startSleepInBed}), in a
     * bed placed at its feet facing south; vanilla skips the night once the sleep is deep if the day runs. The outcome
     * ({@code asleep} or vanilla's refusal) goes to the log as {@code SCENARIO sleep}, the skip itself as {@code SCENARIO sleep
     * finished} (old and new day time). The two blocks at and south of the feet become the bed, which stays, with the
     * respawn point.
     */
    /** The night-skip listener is registered once, at the first {@code sleep} step. */
    private static boolean sleepWatched;

    private static void sleepInBed() {
        Minecraft mc = Minecraft.getInstance();
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            net.minecraft.server.level.ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            // vanilla's sleep share counts no spectator: lying down would skip nothing
            if (p.isSpectator()) {
                Incoming.LOG.warn("SCENARIO sleep refused: the player is a spectator, vanilla skips no night for one");
                return;
            }
            if (!sleepWatched) {
                sleepWatched = true;
                NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.SleepFinishedTimeEvent e) ->
                        Incoming.LOG.info("SCENARIO sleep finished: night skipped, day time {} -> {}", e.getLevel().getLevelData().getDayTime(), e.getNewTime()));
            }
            var level = p.serverLevel();
            BlockPos foot = p.blockPosition();
            BlockPos head = foot.relative(net.minecraft.core.Direction.SOUTH);
            var bed = net.minecraft.world.level.block.Blocks.RED_BED.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.SOUTH);
            level.setBlock(foot, bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 3);
            level.setBlock(head, bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
            var r = p.startSleepInBed(head);
            Incoming.LOG.info("SCENARIO sleep at {} (day time {}): {}", head.toShortString(), level.getDayTime(),
                    r.left().map(Object::toString).orElse("asleep"));
        });
    }

    private void at(int t, Runnable r) {
        steps.add(new Step(t, r));
    }

    private void shot(int t, String name) {
        at(t, () -> {
            Minecraft mc = Minecraft.getInstance();
            if (name.equals("nuke") || name.equals("fallout")) {
                var list = ua.zentix.incoming.client.nuclear.ClientNuclear.detonations();
                Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
                String rain = list.isEmpty() ? "-" : String.format(java.util.Locale.ROOT, "trail=%b sky=%b",
                        list.getLast().d.blackRainAt(cam.x, cam.z, list.getLast().parcelClock(list.getLast().ticks(0))),
                        ua.zentix.incoming.nuclear.Detonation.underOpenSky(mc.level, cam));
                Incoming.LOG.info("SCENARIO {} white={} rain={} {} fps={}", name, ua.zentix.incoming.client.nuclear.NukeFlash.whiteness(0),
                        ua.zentix.incoming.client.nuclear.NukeSky.blackRain(), rain, mc.getFps());
            }
            // every frame with the pall's state behind it: detail rung, GPU time by part, block light in the window (lamps), moving
            // light (LambDynamicLights) — what the frame shows can be read without guessing
            Incoming.LOG.info("SCENARIO shot {}: pall {}", name, ua.zentix.incoming.client.fx.layer.NukePass.describe());
            if (!ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().isEmpty()) {
                Incoming.LOG.info("SCENARIO shot {} nuke: {}", name, ua.zentix.incoming.client.nuclear.NukePall.describe());
                Incoming.LOG.info("SCENARIO shot {} wall: {}", name, ua.zentix.incoming.client.nuclear.WallProbe.describe());
            }
            Screenshot.grab(mc.gameDirectory, String.format("%s_%04d.png", name, tick), mc.getMainRenderTarget(), c -> {});
        });
    }

    /** Consecutive-frame run (commands step {@code frames:}): name, frames left, yaw per frame, blocks forward per frame. */
    private String frameName;
    private int frameLeft, frameIndex;
    private float frameYaw;
    private double frameMove;
    private boolean frameHooked;

    private void frameRun(String arg) {
        String[] f = arg.split(":");
        frameName = f[0].strip();
        frameLeft = f.length > 1 ? Integer.parseInt(f[1].strip()) : 8;
        frameYaw = f.length > 2 ? Float.parseFloat(f[2].strip()) : 0f;
        frameMove = f.length > 3 ? Double.parseDouble(f[3].strip()) : 0.0;
        frameIndex = 0;
        if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.getAbilities().flying = true;
        if (!frameHooked) {
            frameHooked = true;
            NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.RenderFrameEvent.Post e) -> frameStep());
        }
    }

    /** After each rendered frame of a run: grab it, then turn and move the player for the next one. */
    private void frameStep() {
        if (frameLeft <= 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        String name = String.format("%s_f%02d", frameName, frameIndex);
        Incoming.LOG.info("SCENARIO frame {} yaw {} pitch {} at {}: pall {}", name, String.format(java.util.Locale.ROOT, "%.1f", mc.player.getYRot()),
                String.format(java.util.Locale.ROOT, "%.1f", mc.player.getXRot()), xyz(mc.gameRenderer.getMainCamera().getPosition()),
                ua.zentix.incoming.client.fx.layer.NukePass.describe());
        Screenshot.grab(mc.gameDirectory, name + ".png", mc.getMainRenderTarget(), c -> {});
        frameIndex++;
        frameLeft--;
        var p = mc.player;
        float yaw = p.getYRot() + frameYaw;
        p.setYRot(yaw);
        p.yRotO = yaw;
        p.yHeadRot = yaw;
        p.yHeadRotO = yaw;
        if (frameMove != 0.0) {
            double r = Math.toRadians(yaw);
            p.setPos(p.getX() - Math.sin(r) * frameMove, p.getY(), p.getZ() + Math.cos(r) * frameMove);
            p.xo = p.getX();
            p.zo = p.getZ();
        }
    }

    private static void cmd(String c) {
        Minecraft.getInstance().player.connection.sendCommand(c);
        Incoming.LOG.info("SCENARIO /{}", c);
    }

    /** Flights according to server data: weapon, phase, time before impact - they show that the launch and flight are going according to plan. */
    private static void logFlights() {
        StringBuilder sb = new StringBuilder();
        for (var f : ua.zentix.incoming.client.hud.ClientFlights.all()) {
            sb.append(String.format(java.util.Locale.ROOT, " %s#%d %s eta=%.0fs", f.weapon().getSerializedName(), f.number,
                    f.phase().getSerializedName(), f.etaSeconds(0)));
            if (f.entity() != null) sb.append(" at ").append(xyz(f.entity().position()));
            sb.append(';');
        }
        var cam = Minecraft.getInstance().getCameraEntity();
        Incoming.LOG.info("SCENARIO flights{} camera={} filming={} eye={}", sb, ua.zentix.incoming.client.cam.ProjectileCamera.isViewing(),
                ua.zentix.incoming.client.cam.ProjectileCamera.isFilming(), cam == null ? "-" : xyz(cam.position()));
    }

    private static String xyz(Vec3 v) {
        return String.format(java.util.Locale.ROOT, "%.0f %.0f %.0f", v.x, v.y, v.z);
    }

    /** What is flying now and how loud/what tone it sounds (to check Doppler and log delay). */
    private void logSound() {
        Minecraft mc = Minecraft.getInstance();
        StringBuilder sb = new StringBuilder();
        for (var e : mc.level.entitiesForRendering()) {
            if (e instanceof StrikeProjectile p) {
                sb.append(String.format(" %s d=%.0f v=%.1f ph=%s;", p.getType().toShortString(), p.distanceTo(mc.player), p.speed(), p.flightPhase().getSerializedName()));
            }
        }
        Incoming.LOG.info("SCENARIO t={} [{}] flying:{} engines:{}", tick, mc.getSoundManager().getDebugString(), sb, ClientSounds.describe());
    }
}
