package ua.zentix.incoming.scenario;

import it.unimi.dsi.fastutil.longs.Long2LongMap;
import it.unimi.dsi.fastutil.longs.Long2LongOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.WorldSection;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.GenericMessageScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.VoxyIngest;
import ua.zentix.incoming.client.replay.Replay;
import ua.zentix.incoming.compat.FlashbackReplay;

import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * Voxy's far land in a Flashback replay ({@code far-land} scenario; the client needs Voxy with Roxy and Flashback with Connector, so a launcher's folder, not a Gradle run). Towers are
 * built {@link #AWAY} blocks off and looked at once, so that Voxy knows them; a recording is begun, a nuclear strike lands there, and what Voxy holds is summed section by section before
 * the burst and after the wave. Then the recording is opened and sought through: at each place Voxy must hold what it held then. A video is exported across the burst. Last, the
 * player's database on the disk must hold byte for byte what it held before the replay.
 * <p>
 * {@code -Dincoming.farland.kt=15}: the strike; {@code .after=2400}: ticks of the recording after it; {@code .flight=true}: the missile flies instead of bursting at once;
 * {@code .export=false}: no video; {@code .old=true}: the recording is made one of an
 * earlier version, which shows the ruins from its beginning, as it always did. Lines {@code SCENARIO far-land}, at the end
 * {@code SCENARIO far-land ok|FAIL}, frames {@code far_<name>.png}, the video's in {@code <game folder>/far_export/}.
 */
final class FarLandCheck {
    private static final int KT = Integer.getInteger("incoming.farland.kt", 15);
    private static final boolean OLD = Boolean.getBoolean("incoming.farland.old");
    /** The missile flies: Voxy gets its ruins ahead of the wave. */
    private static final boolean FLIGHT = Boolean.getBoolean("incoming.farland.flight");
    private static final int AFTER = Integer.getInteger("incoming.farland.after", 2400);
    private static final int AWAY = 900, AROUND = 240;
    /** Ticks a step may take. */
    private static final int PATIENCE = 12_000;

    private final Deque<BooleanSupplier> steps = new ArrayDeque<>();
    private final List<String> fails = new ArrayList<>();
    private int inStep, x, z, tickBefore, tickAfter;
    private long started;
    private Path saved, database;
    private Long2LongOpenHashMap before, after;
    private String disk;

    FarLandCheck() {
        // what the mod did in this tick is done
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, this::tick);
        steps.add(() -> Minecraft.getInstance().level != null && Minecraft.getInstance().player != null && inStep > 60);
        run(() -> {
            x = Minecraft.getInstance().player.getBlockX() + AWAY;
            z = Minecraft.getInstance().player.getBlockZ();
            command("gamemode spectator");
            command("time set noon");
        });
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int ax = dx * 190, az = dz * 190;
                run(() -> command(String.format(Locale.ROOT, "tp @s %d 180 %d", x + ax, z + az)));
                pause(120);
            }
        }
        run(() -> command(String.format(Locale.ROOT, "tp @s %d 180 %d", x, z)));
        pause(100);
        run(() -> {
            for (int i = -2; i <= 2; i++) command(String.format(Locale.ROOT, "fill %d 60 %d %d 130 %d minecraft:bricks", x + i * 40 - 5, z - 5, x + i * 40 + 5, z + 5));
        });
        pause(60);
        run(() -> command(String.format(Locale.ROOT, "tp @s %d 170 %d -90 12", x - AWAY, z)));
        pause(200);
        // whole columns: what Voxy saw only from above gets its depths together with the ruins, and that is not a change of the land (FarRecorder.arrives)
        run(() -> {
            var server = Minecraft.getInstance().getSingleplayerServer();
            server.execute(() -> server.saveEverything(false, true, true));
        });
        pause(100);
        run(() -> command("voxy import current"));
        pause(300);
        quiet();
        frame("live_before");
        run(() -> {
            database = base();
            call("com.moulberry.flashback.Flashback", "startRecordingReplay");
        });
        pause(100);
        run(() -> {
            before = sums();
            kept = keep(before);
            tickBefore = written();
            if (FLIGHT) ua.zentix.incoming.IncomingConfig.CLIENT.effectsQuality.set(ua.zentix.incoming.IncomingConfig.Client.EffectsQuality.OFF);
            command(String.format(Locale.ROOT, "incoming nuke %s %d 80 %d %d ground", FLIGHT ? "at" : "now at", x, z, KT));
        });
        if (FLIGHT) {
            steps.add(() -> !ua.zentix.incoming.client.nuclear.ClientNuclear.detonations().isEmpty());
            run(() -> {
                tickBefore = written() - 3;
                Incoming.LOG.info("SCENARIO far-land burst: Voxy already holds {} sections in ruins", differ(before, sums()));
            });
        }
        // nobody looks at the strike itself, and without a card its smoke takes seconds a frame; after a flight it is the frames that let go what was kept back
        run(() -> Minecraft.getInstance().noRender = !FLIGHT);
        pause(AFTER);
        quiet();
        run(() -> Minecraft.getInstance().noRender = false);
        run(() -> {
            after = sums();
            tickAfter = written();
            Incoming.LOG.info("SCENARIO far-land recorded: before at tick {}, after at tick {}, {} of {} sections differ", tickBefore, tickAfter, differ(before, after), after.size());
            if (differ(before, after) == 0) fails.add("the strike changed nothing far away");
        });
        frame("live_after");
        pause(40);
        run(() -> {
            started = System.currentTimeMillis();
            save();
            Minecraft mc = Minecraft.getInstance();
            mc.tell(() -> {
                mc.level.disconnect();
                mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
                mc.setScreen(new TitleScreen());
            });
        });
        steps.add(() -> Minecraft.getInstance().level == null && inStep >= 100 && (saved = replay(started)) != null);
        run(() -> {
            disk = digest();
            try {
                Incoming.LOG.info("SCENARIO far-land saved {}: {} KB", saved, Files.size(saved) >> 10);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            if (OLD) hide(saved);
            Path open = saved;
            Minecraft.getInstance().tell(() -> {
                try {
                    Class.forName("com.moulberry.flashback.Flashback").getMethod("openReplayWorld", Path.class).invoke(null, open);
                } catch (ReflectiveOperationException e) {
                    fails.add("replay not opened: " + e);
                    steps.clear();
                }
            });
        });
        steps.add(() -> Minecraft.getInstance().level != null && Minecraft.getInstance().player != null && Replay.active() && inStep > 100);
        at("opened", () -> tickBefore, () -> OLD ? after : before);
        at("after", () -> tickAfter, () -> after);
        at("back", () -> tickBefore, () -> OLD ? after : before);
        at("again", () -> tickAfter, () -> after);
        at("last", () -> tickBefore, () -> OLD ? after : before);
        if (!"false".equals(System.getProperty("incoming.farland.export"))) {
            run(() -> seek(tickAfter));
            pause(60);
            // from the tick before the burst, begun while the replay stands at the ruins
            run(() -> export("far_export", new Vec3(x - AWAY, 170, z), -90, 12, tickBefore, 60));
            steps.add(() -> exported);
        }
        run(() -> Minecraft.getInstance().tell(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.level.disconnect();
            mc.disconnect(new GenericMessageScreen(Component.translatable("menu.savingLevel")));
            mc.setScreen(new TitleScreen());
        }));
        steps.add(() -> Minecraft.getInstance().level == null && inStep > 100);
        run(() -> {
            String now = digest();
            Incoming.LOG.info("SCENARIO far-land database before the replay {}, after it {}", disk, now);
            if (!now.equals(disk)) fails.add("the player's database changed");
        });
    }

    // ---- steps

    private void run(Runnable what) {
        steps.add(() -> {
            what.run();
            return true;
        });
    }

    private static void command(String text) {
        Minecraft.getInstance().player.connection.sendCommand(text);
    }

    private void pause(int ticks) {
        steps.add(() -> inStep >= ticks);
    }

    /** Voxy has taken in all it was given. */
    private void quiet() {
        int[] calm = {0};
        steps.add(() -> (calm[0] = waiting() == 0 ? calm[0] + 1 : 0) > 100);
    }

    private void frame(String name) {
        steps.add(() -> {
            Minecraft mc = Minecraft.getInstance();
            mc.options.hideGui = true;
            if (inStep < 40) return false;
            Screenshot.grab(mc.gameDirectory, "far_" + name + ".png", mc.getMainRenderTarget(), m -> {});
            return true;
        });
    }

    /** The replay is sought to a tick; Voxy must come to hold what it held then. */
    private void at(String name, java.util.function.IntSupplier tick, java.util.function.Supplier<Long2LongOpenHashMap> held) {
        int[] first = {-1};
        run(() -> {
            seek(tick.getAsInt());
            Vec3 eye = new Vec3(x - AWAY, 170, z);
            Minecraft.getInstance().player.moveTo(eye.x, eye.y, eye.z, -90, 12);
        });
        steps.add(() -> {
            if (inStep < 40 || inStep % 20 != 0 || (int) Replay.position() != tick.getAsInt()) return false;
            int wrong = differ(held.get(), sums());
            if (first[0] < 0) first[0] = wrong;
            if (wrong > 0 && inStep < 400) return false;
            Incoming.LOG.info("SCENARIO far-land {} at tick {}: {} of {} sections wrong after {} ticks ({} at first)", name, tick.getAsInt(), wrong, held.get().size(), inStep, first[0]);
            if (wrong > 0) {
                fails.add(name + ": " + wrong + " sections");
                explain(held.get());
            }
            return true;
        });
        frame(name);
    }

    private void tick(ClientTickEvent.Post e) {
        if (FlashbackReplay.exporting()) {
            exportTick();
            return;
        }
        if (steps.isEmpty()) return;
        inStep++;
        try {
            while (!steps.isEmpty() && steps.peek().getAsBoolean()) {
                steps.poll();
                inStep = 0;
            }
            if (inStep > PATIENCE) {
                fails.add("a step took too long, " + steps.size() + " left");
                steps.clear();
            }
        } catch (RuntimeException | LinkageError x) {
            Incoming.LOG.error("SCENARIO far-land", x);
            fails.add(x.toString());
            steps.clear();
        }
        if (!steps.isEmpty()) return;
        Incoming.LOG.info("SCENARIO far-land {}", fails.isEmpty() ? "ok" : "FAIL " + String.join("; ", fails));
        Incoming.LOG.info("SCENARIO done");
        Minecraft.getInstance().stop();
    }

    // ---- Voxy

    /** Every section of every level around the strike, by its key, as a hash of its voxels; the sky's light in empty air left out ({@code FarRecorder.sameAir}). */
    private Long2LongOpenHashMap sums() {
        Long2LongOpenHashMap out = new Long2LongOpenHashMap();
        WorldEngine engine = engine();
        for (int level = 0; level <= WorldEngine.MAX_LOD_LAYER; level++) {
            int size = 5 + level;
            for (int sx = x - AROUND >> size; sx <= x + AROUND >> size; sx++) {
                for (int sz = z - AROUND >> size; sz <= z + AROUND >> size; sz++) {
                    for (int sy = -64 >> size; sy <= 319 >> size; sy++) {
                        WorldSection s = engine.acquireIfExists(level, sx, sy, sz);
                        if (s == null) continue;
                        try {
                            long h = s.getNonEmptyChildren();
                            for (long v : s._unsafeGetRawDataArray()) h = (Long.rotateLeft(h, 23) ^ (Mapper.isAir(v) ? v & 0xFL << 60 : v)) * 0x9E3779B97F4A7C15L;
                            out.put(s.key, h);
                        } finally {
                            s.release();
                        }
                    }
                }
            }
        }
        return out;
    }

    /** What the first of the wrong sections held before the strike and what they hold now. */
    private void explain(Long2LongOpenHashMap held) {
        if (held != before) return;
        Long2LongOpenHashMap now = sums();
        int[] levels = new int[WorldEngine.MAX_LOD_LAYER + 1];
        for (Long2LongMap.Entry e : before.long2LongEntrySet()) {
            long key = e.getLongKey();
            if (now.containsKey(key) && now.get(key) == e.getLongValue()) continue;
            int level = WorldEngine.getLevel(key);
            if (levels[level]++ >= 6) continue;
            WorldSection s = engine().acquireIfExists(key);
            if (s == null) {
                Incoming.LOG.info("SCENARIO far-land wrong {}: gone", WorldEngine.pprintPos(key));
                continue;
            }
            long[] is = s.copyData(), was = unpack(kept.get(key));
            java.util.Map<String, Integer> changes = new java.util.TreeMap<>();
            for (int i = 0; i < is.length; i++) {
                if (is[i] == was[i]) continue;
                String kind = Mapper.getBlockId(was[i]) + ">" + Mapper.getBlockId(is[i]) + (Mapper.getBiomeId(was[i]) == Mapper.getBiomeId(is[i]) ? "" : " biome") + (Mapper.getLightId(was[i]) == Mapper.getLightId(is[i]) ? "" : " light") + " y" + (i >> 10 >> 4);
                changes.merge(kind, 1, Integer::sum);
            }
            Incoming.LOG.info("SCENARIO far-land wrong {}, children {}: {}", WorldEngine.pprintPos(key), s.getNonEmptyChildren(),
                    changes.entrySet().stream().sorted((a, b) -> b.getValue() - a.getValue()).limit(6).toList());
            s.release();
        }
        Incoming.LOG.info("SCENARIO far-land wrong by level {}", Arrays.toString(levels));
    }

    private Long2ObjectOpenHashMap<byte[]> kept;

    private Long2ObjectOpenHashMap<byte[]> keep(Long2LongOpenHashMap of) {
        Long2ObjectOpenHashMap<byte[]> out = new Long2ObjectOpenHashMap<>();
        for (long key : of.keySet()) {
            WorldSection s = engine().acquireIfExists(key);
            if (s == null) continue;
            var bytes = new java.io.ByteArrayOutputStream();
            try (var to = new java.io.DataOutputStream(new java.util.zip.DeflaterOutputStream(bytes, new java.util.zip.Deflater(1)))) {
                for (long v : s._unsafeGetRawDataArray()) to.writeLong(v);
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            } finally {
                s.release();
            }
            out.put(key, bytes.toByteArray());
        }
        return out;
    }

    private static long[] unpack(byte[] bytes) {
        long[] out = new long[WorldSection.SECTION_VOLUME];
        try (var from = new java.io.DataInputStream(new java.io.BufferedInputStream(new java.util.zip.InflaterInputStream(new java.io.ByteArrayInputStream(bytes))))) {
            for (int i = 0; i < out.length; i++) out[i] = from.readLong();
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    private static int differ(Long2LongOpenHashMap a, Long2LongOpenHashMap b) {
        int n = 0;
        for (Long2LongMap.Entry e : a.long2LongEntrySet()) if (!b.containsKey(e.getLongKey()) || b.get(e.getLongKey()) != e.getLongValue()) n++;
        return n;
    }

    private static WorldEngine engine() {
        return (WorldEngine) call("me.cortex.voxy.commonImpl.WorldIdentifier", "ofEngine", Minecraft.getInstance().level);
    }

    private static Path base() {
        try {
            Object instance = call("me.cortex.voxy.commonImpl.VoxyCommon", "getInstance");
            return (Path) instance.getClass().getMethod("getStorageBasePath").invoke(instance);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static int waiting() {
        try {
            Method m = VoxyIngest.class.getDeclaredMethod("taskCount");
            m.setAccessible(true);
            return (int) m.invoke(null);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Everything the database on the disk holds, key after key; opened for reading, with nobody else in it. */
    private String digest() {
        StringBuilder out = new StringBuilder();
        try (var dirs = Files.newDirectoryStream(database, Files::isDirectory)) {
            Class<?> db = Class.forName("org.rocksdb.RocksDB"), options = Class.forName("org.rocksdb.Options"), dbOptions = Class.forName("org.rocksdb.DBOptions");
            Class<?> column = Class.forName("org.rocksdb.ColumnFamilyDescriptor"), handle = Class.forName("org.rocksdb.ColumnFamilyHandle"), iterator = Class.forName("org.rocksdb.RocksIterator");
            for (Path dir : dirs) {
                String path = dir.resolve("storage").toString();
                List<Object> columns = new ArrayList<>(), handles = new ArrayList<>();
                for (Object name : (List<?>) db.getMethod("listColumnFamilies", options, String.class).invoke(null, options.getConstructor().newInstance(), path))
                    columns.add(column.getConstructor(byte[].class).newInstance(name));
                try (AutoCloseable open = (AutoCloseable) db.getMethod("openReadOnly", dbOptions, String.class, List.class, List.class).invoke(null, dbOptions.getConstructor().newInstance(), path, columns, handles)) {
                    var crc = new java.util.zip.CRC32C();
                    int rows = 0;
                    for (Object h : handles) {
                        try (AutoCloseable i = (AutoCloseable) db.getMethod("newIterator", handle).invoke(open, h)) {
                            for (iterator.getMethod("seekToFirst").invoke(i); (boolean) iterator.getMethod("isValid").invoke(i); iterator.getMethod("next").invoke(i)) {
                                crc.update((byte[]) iterator.getMethod("key").invoke(i));
                                crc.update((byte[]) iterator.getMethod("value").invoke(i));
                                rows++;
                            }
                        }
                    }
                    for (Object h : handles) ((AutoCloseable) h).close();
                    out.append(rows).append(" rows ").append(Long.toHexString(crc.getValue())).append(' ');
                }
            }
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
        return out.toString().strip();
    }

    // ---- Flashback

    static Object call(String type, String method, Object... args) {
        try {
            for (Method m : Class.forName(type).getMethods()) if (m.getName().equals(method) && m.getParameterCount() == args.length && fits(m, args)) return m.invoke(null, args);
            throw new NoSuchMethodException(type + "." + method);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean fits(Method m, Object[] args) {
        for (int i = 0; i < args.length; i++) if (!m.getParameterTypes()[i].isInstance(args[i])) return false;
        return true;
    }

    static int written() {
        try {
            Object recorder = FlashbackReplay.recorder();
            var f = recorder.getClass().getDeclaredField("writtenTicks");
            f.setAccessible(true);
            return f.getInt(recorder);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Ends the recording and writes it without asking for a name; the setting is not saved. */
    static void save() {
        try {
            Object config = call("com.moulberry.flashback.Flashback", "getConfig"), controls = config.getClass().getField("recordingControls").get(config);
            controls.getClass().getField("quicksave").setBoolean(controls, true);
            call("com.moulberry.flashback.Flashback", "finishRecordingReplay");
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Our actions under a name nobody knows: Flashback passes over them, and so do we. */
    private static void hide(Path zip) {
        try (var files = java.nio.file.FileSystems.newFileSystem(zip)) {
            for (int i = 0; Files.exists(files.getPath("c" + i + ".flashback")); i++) {
                Path part = files.getPath("c" + i + ".flashback");
                var latin = java.nio.charset.StandardCharsets.ISO_8859_1;
                Files.write(part, new String(Files.readAllBytes(part), latin).replaceFirst("incoming:far_land_optional", "incoming:far_gone_optional").getBytes(latin));
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    /** The recording written since {@code started}, ms; null while it is being written. */
    static Path replay(long started) {
        try (var files = Files.newDirectoryStream((Path) call("com.moulberry.flashback.Flashback", "getReplayFolder"), "*.zip")) {
            for (Path p : files) {
                if (Files.getLastModifiedTime(p).toMillis() < started) continue;
                try (var zip = new java.util.zip.ZipFile(p.toFile())) {
                    if (zip.size() > 0) return p;
                } catch (java.io.IOException e) {
                    return null; // being written
                }
            }
        } catch (java.io.IOException e) {
            return null;
        }
        return null;
    }

    static void seek(int tick) {
        Object server = call("com.moulberry.flashback.Flashback", "getReplayServer");
        try {
            server.getClass().getField("replayPaused").setBoolean(server, true);
            server.getClass().getMethod("goToReplayTick", int.class).invoke(server, tick);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean exported, exportedFrom;

    /** A video of pictures of so many ticks from {@code from} into {@code folder}, by the eye given. */
    static void export(String folder, Vec3 eye, float yaw, float pitch, int from, int ticks) {
        try {
            Path to = Files.createDirectories(Minecraft.getInstance().gameDirectory.toPath().resolve(folder));
            Object server = call("com.moulberry.flashback.Flashback", "getReplayServer");
            Object meta = server.getClass().getMethod("getMetadata").invoke(server);
            Object editor = call("com.moulberry.flashback.state.EditorStateManager", "get", (UUID) meta.getClass().getField("replayIdentifier").get(meta));
            var make = Class.forName("com.moulberry.flashback.exporting.ExportSettings").getDeclaredConstructors()[0];
            Class<?>[] kinds = make.getParameterTypes();
            Object[] args = {"far", editor, eye, yaw, pitch, 320, 180, from, from + ticks, 4.0, false, constant(kinds[11], "PNG_SEQUENCE"), kinds[12].getEnumConstants()[0], "",
                    1_000_000, false, false, true, false, false, kinds[20].getEnumConstants()[0], to, "%04d"};
            Class<?> queue = Class.forName("com.moulberry.flashback.exporting.ExportJobQueue");
            @SuppressWarnings("unchecked") List<Object> jobs = (List<Object>) queue.getField("queuedJobs").get(null);
            jobs.add(make.newInstance(args));
            queue.getField("drainingQueue").setBoolean(null, true);
        } catch (ReflectiveOperationException | java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    static Object constant(Class<?> of, String name) {
        return Arrays.stream(of.getEnumConstants()).filter(c -> ((Enum<?>) c).name().equals(name)).findFirst().orElseThrow();
    }

    /** The first ticks of the video: the land is already the one of then. */
    private void exportTick() {
        if (exportedFrom || Replay.position() > tickBefore) return;
        exportedFrom = true;
        exported = true;
        int wrong = differ(OLD ? after : before, sums());
        Incoming.LOG.info("SCENARIO far-land export from tick {}: {} sections wrong at its first tick", tickBefore, wrong);
        if (wrong > 0) fails.add("export: " + wrong + " sections");
    }
}
