package ua.zentix.matter;

import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import java.nio.ByteBuffer;
import java.util.Locale;

/**
 * For the log: whether missing smoke is lost or only not drawn ({@code sight.csh}). Asked for with one frame, told with a later one: nothing waits for the card.
 */
final class MatterSight {
    static final int ACROSS = 48, UP = 32, WORDS = 6;

    private final MatterGl.Program q = MatterGl.program("sight");
    private final int sums = MatterGl.buffer(GL43C.GL_SHADER_STORAGE_BUFFER, WORDS * 4, GL15C.GL_DYNAMIC_COPY);
    private final MatterStream stream = new MatterStream();
    private final ByteBuffer into = BufferUtils.createByteBuffer(WORDS * 4);
    private MatterStream.@org.jetbrains.annotations.Nullable Answer asked;
    private String line = "";
    private @org.jetbrains.annotations.Nullable MatterEngine of;
    private long at;

    /** Makes the memory of its answer ahead; false: there is more to make. */
    boolean stock() { return stream.stock(WORDS * 4, 1, 0); }

    /** The frame just drawn; {@code line}: what else the log says of it. Not while the one before is still under way. */
    void ask(MatterEngine e, MatterPicture.View v, int distance, MatterPicture.Screen s, String line) {
        if (asked != null) return;
        this.line = line; of = e; at = System.nanoTime(); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, sums);
        GL43C.glClearBufferData(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.GL_R32UI, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_INT, (ByteBuffer) null);
        e.pictured(q); e.picture.sight(q, v, distance, s); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 0, e.bricks); GL30C.glBindBufferBase(GL43C.GL_SHADER_STORAGE_BUFFER, 3, sums);
        GL20C.glUniform2f(q.at("RAYED"), ACROSS, UP); MatterGl.run(ACROSS / 8, UP / 8, 1);
        GL42C.glMemoryBarrier(GL42C.GL_BUFFER_UPDATE_BARRIER_BIT); asked = stream.ask(sums, WORDS * 4);
    }

    /** The line of a frame just before with its numbers, once the card has them; else null. One asked of another engine, or before a time without matter, is dropped. */
    @org.jetbrains.annotations.Nullable String tell(MatterEngine e) {
        if (asked == null || !asked.ready(false)) return null;
        asked.take(into); asked = null; boolean old = of != e || System.nanoTime() - at > 2e9; of = null; if (old) return null; int[] n = new int[WORDS]; into.asIntBuffer().get(n); return line + " " + words(n);
    }

    /** Shares of the view, in hundredths. */
    static String words(int[] n) {
        double k = 10. * Math.max(n[0], 1), rays = n[0] / 100.;
        return String.format(Locale.ROOT, "sight=%.1f/%.1f/%.1f%% missing=%.1f%% shut=%.1f%%", n[1] / k, n[2] / k, n[3] / k, n[4] / Math.max(rays, .01), n[5] / Math.max(rays, .01));
    }

    void close() { if (asked != null) asked.free(); asked = null; stream.close(); MatterGl.freeBuffers(sums); }
}
