package ua.zentix.matter;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.vertex.BufferUploader;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;

/** Lays the finished picture over the frame: the one program of the pass that draws instead of computing. */
final class MatterLay {
    private MatterLay() {}

    static final String NAME = "lay";
    private static int shownAt, vao;

    private static int program() {
        int p = MatterGl.drawer(NAME); if (p != 0) return p;
        p = MatterGl.picture(NAME, "lay.vsh", "lay.fsh"); shownAt = GL20.glGetUniformLocation(p, "SHOWN"); return p;
    }

    static void prepare() { program(); }

    /**
     * @param shown how much of it, 0 to 1
     * @param width,height the frame's, which the picture fills even if it was made for another
     */
    static void lay(MatterPicture.Screen screen, float shown, int width, int height) {
        int program = program(); if (!MatterGl.FIRSTS.may(NAME)) return;
        if (vao == 0) vao = GL30.glGenVertexArrays();
        GL20.glUseProgram(program); GL20.glUniform1f(shownAt, shown); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 2); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.others); GL13.glActiveTexture(GL13.GL_TEXTURE0 + 1); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.shadow); GL13.glActiveTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL11.GL_TEXTURE_2D, screen.picture);
        GlStateManager._glBindVertexArray(vao); GlStateManager._disableDepthTest(); GlStateManager._depthMask(false); GlStateManager._disableCull(); GlStateManager._enableBlend();
        GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE); GlStateManager._colorMask(true, true, true, false); GlStateManager._viewport(0, 0, width, height);
        // the rest of the frame is as it was
        int[] a = screen.area; boolean cut = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST); int[] was = new int[4]; GL11.glGetIntegerv(GL11.GL_SCISSOR_BOX, was);
        if (!cut) GL11.glEnable(GL11.GL_SCISSOR_TEST); int x = Math.floorDiv(a[0] * width, screen.width), y = Math.floorDiv(a[1] * height, screen.height);
        GL11.glScissor(x, y, Math.max(Math.ceilDiv(a[2] * width, screen.width) - x, 0), Math.max(Math.ceilDiv(a[3] * height, screen.height) - y, 0));
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL11.glScissor(was[0], was[1], was[2], was[3]); if (!cut) GL11.glDisable(GL11.GL_SCISSOR_TEST);
        BufferUploader.invalidate();
    }
}
