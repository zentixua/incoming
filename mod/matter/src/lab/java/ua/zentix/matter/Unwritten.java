package ua.zentix.matter;

import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GL44C;

/**
 * Whether anything reads of a new brick what its birth did not fill ({@code LAB_OPTS=-Dlab.unwritten=1000}, any scene of a strike): the place it takes holds that value in every volume the birth writes, where a run of the
 * engine finds what an earlier brick left. The pictures and states have to be those of a run without, to the byte: {@code tools/gl_rubbish/run.sh}, which does the same to all memory that is new.
 */
final class Unwritten {
    private Unwritten() {}

    /** Whose bricks these are: the lab's last. */
    static @org.jetbrains.annotations.Nullable MatterEngine engine;
    private static float value; private static int bricks;

    static void watch(String of) {
        value = Float.parseFloat(of);
        var other = MatterGl.runs; MatterGl.runs = p -> { if (other != null) other.accept(p); if (p.name.equals("birth") || p.name.equals("halves")) born(p); };
        Runtime.getRuntime().addShutdownHook(new Thread(() -> System.out.printf("unwritten: %d bricks began as %s%n", bricks, of)));
    }

    /** The new bricks of a dispatch, in what it is about to write: images 0 and on, a brick 18 cells or 10 nodes wide. */
    private static void born(MatterGl.Program p) {
        if (p.name.equals("birth") && GL20C.glGetUniformi(p.id, p.at("SEAM")) == 1) return;
        if (engine == null) return; MatterEngine e = engine;
        int[] first = new int[1]; int was = GL11C.glGetInteger(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, GL30C.glGetIntegeri(GL43C.GL_SHADER_STORAGE_BUFFER_BINDING, 1)); GL15C.glGetBufferSubData(GL43C.GL_SHADER_STORAGE_BUFFER, 0, first); GL15C.glBindBuffer(GL43C.GL_SHADER_STORAGE_BUFFER, was);
        boolean nodes = p.key.endsWith("NODES"), picture = p.name.equals("halves"); int wide = nodes ? MatterPicture.NODES : MatterEngine.PAD, level = e.grid.at[first[0]].level;
        for (Brick b : e.grid.fresh) if (b.level == level) {
            if (!picture) bricks++;
            for (int i = 0; i < (nodes ? 7 : picture ? 1 : 4); i++) for (int half = 0; half < (picture ? 2 : 1); half++)
                GL44C.glClearTexSubImage(GL30C.glGetIntegeri(GL42C.GL_IMAGE_BINDING_NAME, i), 0, b.slot % e.ax * wide, b.slot / e.ax % e.ay * wide, (b.slot / (e.ax * e.ay) + half * e.az) * wide, wide, wide, wide, GL11C.GL_RGBA, GL11C.GL_FLOAT, new float[]{value, value, value, value});
        }
        GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS);
    }
}
