package ua.zentix.incoming.client.nuclear;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/** A detonation's terrain map ({@link PallGround}) as files, for the scenario's step {@code diag:ground=<name>}. */
public final class GroundDump {
    private GroundDump() {}

    /**
     * The map as filled and as known, little-endian float32: {@code <prefix>_filled.f32} (height, water, hard per cell) and
     * {@code <prefix>_known.f32} (height; NaN unknown), with its place in {@code <prefix>.json}.
     */
    public static void write(ClientNuclear.Active burst, String prefix) throws IOException {
        PallGround g = burst.ground;
        PallGround.Filled filled = g.filled;
        Files.createDirectories(Path.of(prefix).toAbsolutePath().getParent());
        floats(prefix + "_filled.f32", filled.map());
        floats(prefix + "_known.f32", g.known);
        int n = 0;
        for (float k : g.known) if (!Float.isNaN(k)) n++;
        Files.writeString(Path.of(prefix + ".json"), String.format(Locale.ROOT,
                "{\"side\": %d, \"cx\": %.3f, \"cz\": %.3f, \"groundY\": %.3f, \"half\": %.3f, \"cell\": %.3f, \"lo\": %.3f, \"hi\": %.3f, \"known\": %d, \"version\": %d}",
                PallGround.SIDE, g.cx, g.cz, g.groundY, filled.half(), filled.cell(), filled.lo(), filled.hi(), n, g.version()));
    }

    private static void floats(String file, float[] values) throws IOException {
        ByteBuffer b = ByteBuffer.allocate(values.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        b.asFloatBuffer().put(values);
        Files.write(Path.of(file), b.array());
    }
}
