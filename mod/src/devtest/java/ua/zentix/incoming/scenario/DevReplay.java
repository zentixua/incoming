package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import ua.zentix.incoming.client.nuclear.ClientNuclear;
import ua.zentix.incoming.client.replay.Replay;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * A Flashback recording by hand ({@link DevHands}, word {@code replay}): {@code record}, then {@code leave}; {@code open} (the newest one), {@code seek <tick>}, {@code play}, {@code pause},
 * {@code state}, {@code export <from> <to>} (pictures in {@code dev_export/}, from the camera where it stands). The game needs Flashback with Connector: a launcher's folder.
 */
final class DevReplay {
    private static final String FLASHBACK = "com.moulberry.flashback.";

    private DevReplay() {}

    static String run(Minecraft mc, String[] words) throws ReflectiveOperationException, IOException {
        switch (words[0]) {
            case "record" -> call("startRecordingReplay");
            case "open" -> {
                Path newest;
                try (Stream<Path> all = Files.list((Path) call("getReplayFolder"))) {
                    newest = all.filter(p -> p.toString().endsWith(".zip")).max(Comparator.comparing(p -> p.toFile().lastModified())).orElseThrow();
                }
                Path open = newest;
                mc.tell(() -> {
                    try {
                        Class.forName(FLASHBACK + "Flashback").getMethod("openReplayWorld", Path.class).invoke(null, open);
                    } catch (ReflectiveOperationException e) {
                        throw new IllegalStateException(e);
                    }
                });
                return newest + " " + (Files.size(newest) >> 10) + " KB";
            }
            case "seek" -> {
                pause(true);
                server().getClass().getMethod("goToReplayTick", int.class).invoke(server(), Integer.parseInt(words[1]));
            }
            case "play", "pause" -> pause(words[0].equals("pause"));
            case "state" -> {
                if (server() == null || mc.level == null) return "no replay";
                StringBuilder nukes = new StringBuilder(), events = new StringBuilder();
                for (var a : ClientNuclear.detonations()) nukes.append(String.format(Locale.ROOT, " %.1f s%s", a.seconds(0), a.live ? " live" : ""));
                Replay.counts().forEach((kind, n) -> events.append(' ').append(kind).append('=').append(n[0]).append('/').append(n[1]));
                return String.format(Locale.ROOT, "tick %s of %s%s, bursts%s, events live/past%s", server().getClass().getMethod("getReplayTick").invoke(server()),
                        server().getClass().getMethod("getTotalReplayTicks").invoke(server()), Replay.steady() ? "" : " (seeking)", nukes, events);
            }
            case "export" -> export(mc, Integer.parseInt(words[1]), Integer.parseInt(words[2]));
            default -> throw new IllegalArgumentException("replay record|open|seek|play|pause|state|export");
        }
        return "";
    }

    private static Object call(String name) throws ReflectiveOperationException {
        return Class.forName(FLASHBACK + "Flashback").getMethod(name).invoke(null);
    }

    private static Object server() throws ReflectiveOperationException {
        return call("getReplayServer");
    }

    private static void pause(boolean on) throws ReflectiveOperationException {
        server().getClass().getField("replayPaused").setBoolean(server(), on);
    }

    private static void export(Minecraft mc, int from, int to) throws ReflectiveOperationException, IOException {
        Path into = Files.createDirectories(mc.gameDirectory.toPath().resolve("dev_export"));
        Object meta = server().getClass().getMethod("getMetadata").invoke(server());
        Method get = Class.forName(FLASHBACK + "state.EditorStateManager").getMethod("get", UUID.class);
        Object editor = get.invoke(null, meta.getClass().getField("replayIdentifier").get(meta));
        var make = Class.forName(FLASHBACK + "exporting.ExportSettings").getDeclaredConstructors()[0];
        Class<?>[] kinds = make.getParameterTypes();
        Object pictures = Arrays.stream(kinds[11].getEnumConstants()).filter(c -> ((Enum<?>) c).name().equals("PNG_SEQUENCE")).findFirst().orElseThrow();
        Object job = make.newInstance("dev", editor, mc.player.position(), mc.player.getYRot(), mc.player.getXRot(), 640, 360, from, to, 10.0, false, pictures, kinds[12].getEnumConstants()[0], "",
                1_000_000, false, false, true, false, false, kinds[20].getEnumConstants()[0], into, "%04d");
        Class<?> queue = Class.forName(FLASHBACK + "exporting.ExportJobQueue");
        @SuppressWarnings("unchecked") List<Object> jobs = (List<Object>) queue.getField("queuedJobs").get(null);
        jobs.add(job);
        queue.getField("drainingQueue").setBoolean(null, true);
    }

    /** What this client has in the square round a place: its chunks, blocks but air and fire, their sum and the biomes' sum; the same land gives the same words. */
    static String land(ClientLevel level, int x, int z, int r) {
        int chunks = 0, solid = 0;
        long blocks = 0, biomes = 0;
        for (int cx = x - r >> 4; cx <= x + r >> 4; cx++) {
            for (int cz = z - r >> 4; cz <= z + r >> 4; cz++) {
                if (!level.getChunkSource().hasChunk(cx, cz)) continue;
                chunks++;
                for (BlockPos p : BlockPos.betweenClosed(cx << 4, 40, cz << 4, (cx << 4) + 15, 140, (cz << 4) + 15)) {
                    var state = level.getBlockState(p);
                    if ((p.getX() & 3) == 0 && (p.getY() & 3) == 0 && (p.getZ() & 3) == 0) {
                        Holder<Biome> biome = level.getChunk(cx, cz).getNoiseBiome(p.getX() >> 2, p.getY() >> 2, p.getZ() >> 2);
                        biomes = biomes * 31 + biome.getRegisteredName().hashCode();
                    }
                    if (state.isAir() || state.getBlock() instanceof net.minecraft.world.level.block.BaseFireBlock) continue;
                    solid++;
                    blocks = blocks * 31 + p.asLong() * 17 + state.toString().hashCode();
                }
            }
        }
        return chunks + " chunks, " + solid + " blocks, " + Long.toHexString(blocks) + ", biomes " + Long.toHexString(biomes) + ", top " + level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
    }
}
