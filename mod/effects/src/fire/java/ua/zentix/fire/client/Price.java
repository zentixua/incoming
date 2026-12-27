package ua.zentix.fire.client;

import com.mojang.logging.LogUtils;
import java.util.ArrayDeque;
import java.util.Locale;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL33;
import org.slf4j.Logger;

/** For measuring, {@code -Dzentix.flames.cost=true}: the card's time for the flow and for the picture of the flames, a line a second. */
final class Price {
    static final boolean ON = Boolean.getBoolean("zentix.flames.cost");
    private static final Logger LOG = LogUtils.getLogger();

    private record Frame(int[] stamps, int boxes, int tiles) {}

    private final ArrayDeque<Frame> asked = new ArrayDeque<>();
    private int[] stamps;
    private int at, frames, boxes, tiles;
    private double flow, picture;
    private long told = System.nanoTime();

    /** Called three times a frame: before the flow, between it and the picture, after. */
    void stamp() {
        if (at == 0) GL15.glGenQueries(stamps = new int[3]);
        GL33.glQueryCounter(stamps[at++], GL33.GL_TIMESTAMP);
    }

    void end(int boxes, int tiles) {
        asked.add(new Frame(stamps, boxes, tiles));
        at = 0;
        // nothing waits for the card
        while (!asked.isEmpty() && GL15.glGetQueryObjecti(asked.peek().stamps[2], GL15.GL_QUERY_RESULT_AVAILABLE) != 0) {
            Frame f = asked.poll();
            long[] t = new long[3];
            for (int i = 0; i < 3; i++) t[i] = GL33.glGetQueryObjectui64(f.stamps[i], GL15.GL_QUERY_RESULT);
            GL15.glDeleteQueries(f.stamps);
            flow += (t[1] - t[0]) / 1e6;
            picture += (t[2] - t[1]) / 1e6;
            this.boxes = f.boxes;
            this.tiles = f.tiles;
            frames++;
        }
        if (frames == 0 || System.nanoTime() - told < 1_000_000_000L) return;
        LOG.info(String.format(Locale.ROOT, "[flames] card ms a frame: flow %.2f, picture %.2f; %d boxes, %d tiles, %d frames", flow / frames, picture / frames, boxes, tiles, frames));
        told = System.nanoTime();
        flow = picture = frames = 0;
    }
}
