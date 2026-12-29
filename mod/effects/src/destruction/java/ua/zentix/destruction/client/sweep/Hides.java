package ua.zentix.destruction.client.sweep;

import java.nio.FloatBuffer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;
import ua.zentix.matter.Matter;
import ua.zentix.scene.Scene;
import ua.zentix.scene.view.FxViews;
import ua.zentix.scene.view.SceneDepth;

/**
 * What the last picture hid, so that a piece behind a wall or in thick smoke is not drawn: the farthest distance in squares of the picture ({@code hide.csh}, the usual
 * depth pyramid) and the smoke before any distance. A piece uncovered by what has just moved comes a frame later.
 */
final class Hides {
    /** Squares of 8, 16, 32 and 64 pixels. */
    private static final int LEVELS = 4, DEPTH_UNIT = 1, SMOKE_UNIT = 2;

    final FloatBuffer view = BufferUtils.createFloatBuffer(16);
    Vec3 eye = Vec3.ZERO;
    int width, height;
    float pixels, smokes;
    private int pyramid, wide, high, smoke;
    private long kept = -1;
    private boolean made;
    private int pyramidWas, smokeWas, samplerDepth, samplerSmoke, unitWas;

    /** After this view's draw: the picture made next will be of it. */
    void keep(Matrix4f whole, Vec3 at, Matrix4f projection) {
        kept = FxViews.secondary() ? -1 : SceneDepth.made();
        whole.get(view);
        eye = at;
        pixels = projection.m11() / 2;
    }

    /** From the last picture, if it was of the view kept. */
    void make(int program) {
        made = false;
        if (kept < 0 || FxViews.secondary() || SceneDepth.made() != kept + 1) return;
        int from = SceneDepth.bare();
        if (from <= 0) return;
        int program0 = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), unit = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0);
        int texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), sampler = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        GL33C.glBindSampler(0, 0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, from);
        width = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_WIDTH);
        height = GL11C.glGetTexLevelParameteri(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_TEXTURE_HEIGHT);
        int w = (width + 63) / 64 * 8, h = (height + 63) / 64 * 8;
        if (pyramid == 0 || w != wide || h != high) {
            if (pyramid != 0) GL11C.glDeleteTextures(pyramid);
            pyramid = GL11C.glGenTextures();
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, pyramid);
            GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, LEVELS, GL30C.GL_R32F, wide = w, high = h);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST_MIPMAP_NEAREST);
            GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
        }
        GL20C.glUseProgram(program);
        GL20C.glUniform2i(GL20C.glGetUniformLocation(program, "size"), width, height);
        int level = GL20C.glGetUniformLocation(program, "level");
        for (int l = 0; l < LEVELS; l++) {
            GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, l == 0 ? from : pyramid);
            GL20C.glUniform1i(level, l - 1);
            GL42C.glBindImageTexture(0, pyramid, l, false, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R32F);
            GL43C.glDispatchCompute((w >> l) + 7 >> 3, (h >> l) + 7 >> 3, 1);
            GL42C.glMemoryBarrier(GL42C.GL_TEXTURE_FETCH_BARRIER_BIT);
        }
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL33C.glBindSampler(0, sampler);
        GL13C.glActiveTexture(unit);
        GL20C.glUseProgram(program0);
        Matter.@Nullable Seen seen = Scene.seen();
        smoke = seen == null ? 0 : seen.front();
        smokes = seen == null ? 0 : seen.shown();
        made = true;
    }

    /** The program run once on one square of any picture, for nobody: a driver finishes it then. */
    void rehearse(int program, int picture) {
        int before = GL11C.glGetInteger(GL20C.GL_CURRENT_PROGRAM), texture = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D), to = GL11C.glGenTextures();
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, to);
        GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, GL30C.GL_R32F, 8, 8);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, picture);
        GL20C.glUseProgram(program);
        GL42C.glBindImageTexture(0, to, 0, false, 0, GL15C.GL_WRITE_ONLY, GL30C.GL_R32F);
        GL43C.glDispatchCompute(1, 1, 1);
        GL20C.glUseProgram(before);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, texture);
        GL11C.glDeleteTextures(to);
    }

    /** For the program that asks; false: nothing is known. */
    boolean bind() {
        if (!made) return false;
        unitWas = GL11C.glGetInteger(GL13C.GL_ACTIVE_TEXTURE);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + DEPTH_UNIT);
        pyramidWas = GL11C.glGetInteger(GL11C.GL_TEXTURE_BINDING_2D);
        samplerDepth = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        GL33C.glBindSampler(DEPTH_UNIT, 0);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, pyramid);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + SMOKE_UNIT);
        smokeWas = GL11C.glGetInteger(GL12C.GL_TEXTURE_BINDING_3D);
        samplerSmoke = GL11C.glGetInteger(GL33C.GL_SAMPLER_BINDING);
        GL33C.glBindSampler(SMOKE_UNIT, 0);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, smoke);
        GL13C.glActiveTexture(unitWas);
        return true;
    }

    void unbind() {
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + DEPTH_UNIT);
        GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, pyramidWas);
        GL33C.glBindSampler(DEPTH_UNIT, samplerDepth);
        GL13C.glActiveTexture(GL13C.GL_TEXTURE0 + SMOKE_UNIT);
        GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, smokeWas);
        GL33C.glBindSampler(SMOKE_UNIT, samplerSmoke);
        GL13C.glActiveTexture(unitWas);
    }

    @Override
    public String toString() {
        return made ? "hidden left out, smoke " + smokes : "last picture not known";
    }

    void free() {
        if (pyramid != 0) GL11C.glDeleteTextures(pyramid);
        pyramid = 0;
        kept = -1;
        made = false;
    }
}
