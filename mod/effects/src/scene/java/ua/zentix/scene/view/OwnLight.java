package ua.zentix.scene.view;

import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL44;
import ua.zentix.matter.Matter;

/**
 * Flames of the frame kept apart as well: smoke is laid later over the finished frame, and only knows by this what of a pixel is a flame, how much of
 * what is behind it lets through and how far it is. Two layers a pixel: a flame before the smoke of another one behind it. Who draws such light among the
 * world ({@code Scene.painted}) draws between {@link #begin} and {@link #end}, and its shader puts what it drew into the images 0 to 2 (draw.fsh), with
 * {@link #next} before what may lie over it. Its depth stays in the frame's, so that water, glass and particles behind do not draw over it; smoke goes on
 * to the world behind by {@link SceneDepth#bare}, which knows a flame's depth by the copies of before and after. Each view has its own
 * ({@link FxViews}): a screen of another size would else make them anew twice a frame, and its flames would lie in the player's smoke.
 */
public final class OwnLight {
    private static View now = new View();

    private OwnLight() {}

    /** What one view keeps. */
    private static final class View {
        final Depth before = new Depth(), after = new Depth();
        int nearer, further, place, width, height;
        boolean drawn;

        void fit(FxViews.Surface s) {
            if (nearer != 0 && width == s.width() && height == s.height()) return;
            FxViews.textures(nearer, further, place);
            width = s.width();
            height = s.height();
            nearer = texture(GL11.GL_RGBA8);
            further = texture(GL11.GL_RGBA8);
            place = texture(GL30.GL_RGBA16F);
        }

        private int texture(int format) {
            int its = GlStateManager._genTexture();
            GlStateManager._bindTexture(its);
            GL42.glTexStorage2D(GL11.GL_TEXTURE_2D, 1, format, width, height);
            nearest();
            return its;
        }

        void close() {
            FxViews.textures(nearer, further, place);
            nearer = further = place = 0;
            before.close();
            after.close();
        }
    }

    /** A copy of a view's depth. */
    private static final class Depth {
        int texture, framebuffer, width, height, format;

        void copy(FxViews.Surface s) {
            GlStateManager._bindTexture(s.depth());
            // depth is copied only between the same formats
            int its = GL11.glGetTexLevelParameteri(GL11.GL_TEXTURE_2D, 0, GL11.GL_TEXTURE_INTERNAL_FORMAT);
            if (texture == 0 || width != s.width() || height != s.height() || format != its) {
                close();
                width = s.width();
                height = s.height();
                format = its;
                texture = GlStateManager._genTexture();
                GlStateManager._bindTexture(texture);
                nearest();
                GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL14.GL_TEXTURE_COMPARE_MODE, 0);
                boolean stencil = its == GL30.GL_DEPTH24_STENCIL8 || its == GL30.GL_DEPTH32F_STENCIL8 || its == GL30.GL_DEPTH_STENCIL;
                int type = !stencil ? GL11.GL_FLOAT : its == GL30.GL_DEPTH32F_STENCIL8 ? GL30.GL_FLOAT_32_UNSIGNED_INT_24_8_REV : GL30.GL_UNSIGNED_INT_24_8;
                GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, its, width, height, 0, stencil ? GL30.GL_DEPTH_STENCIL : GL11.GL_DEPTH_COMPONENT, type, (ByteBuffer) null);
                framebuffer = GlStateManager.glGenFramebuffers();
                GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, framebuffer);
                GlStateManager._glFramebufferTexture2D(GL30.GL_FRAMEBUFFER, stencil ? GL30.GL_DEPTH_STENCIL_ATTACHMENT : GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, texture, 0);
                GL11.glDrawBuffer(GL11.GL_NONE);
                GL11.glReadBuffer(GL11.GL_NONE);
            }
            GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, s.framebuffer());
            GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
            GlStateManager._glBlitFrameBuffer(0, 0, width, height, 0, 0, width, height, GL11.GL_DEPTH_BUFFER_BIT, GL11.GL_NEAREST);
            s.bind();
        }

        void close() {
            FxViews.textures(texture);
            FxViews.framebuffers(framebuffer);
            texture = framebuffer = 0;
        }
    }

    /** What a secondary view keeps of its own ({@link FxViews}). */
    public static final class ViewState {
        private View its = new View();

        public void swap() {
            View v = now;
            now = its;
            its = v;
        }

        public void close() {
            its.close();
        }
    }

    private static void nearest() {
        for (int filter : new int[] {GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_TEXTURE_MAG_FILTER}) GlStateManager._texParameter(GL11.GL_TEXTURE_2D, filter, GL11.GL_NEAREST);
        for (int way : new int[] {GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T}) GlStateManager._texParameter(GL11.GL_TEXTURE_2D, way, GL15.GL_CLAMP_TO_EDGE);
    }

    /** Empty layers for the frame of this view, which is bound to be drawn into. OpenGL 4.4. Returns a copy of the depth there is. */
    public static int begin(FxViews.Surface view) {
        now.before.copy(view);
        now.fit(view);
        int[] all = {now.nearer, now.further, now.place};
        for (int i = 0; i < 3; i++) {
            GL44.glClearTexImage(all[i], 0, GL11.GL_RGBA, GL11.GL_FLOAT, (float[]) null);
            GL42.glBindImageTexture(i, all[i], 0, false, 0, GL15.GL_READ_WRITE, i < 2 ? GL11.GL_RGBA8 : GL30.GL_RGBA16F);
        }
        view.bind();
        now.drawn = true;
        return now.before.texture;
    }

    /** What is drawn from here on sees what was drawn. */
    public static void next() {
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT);
    }

    public static void end(FxViews.Surface view) {
        GL42.glMemoryBarrier(GL42.GL_SHADER_IMAGE_ACCESS_BARRIER_BIT | GL42.GL_TEXTURE_FETCH_BARRIER_BIT);
        for (int i = 0; i < 3; i++) GL42.glBindImageTexture(i, 0, 0, false, 0, GL15.GL_READ_ONLY, GL11.GL_RGBA8);
        now.after.copy(view);
    }

    /** The depth right after this frame's flames, if they are kept and of this size; 0: no. */
    static int after(int w, int h) {
        return now.drawn && now.after.width == w && now.after.height == h ? now.after.texture : 0;
    }

    static int before() {
        return now.before.texture;
    }

    /** What was drawn, once, after {@link SceneDepth#update}: it is of the frame now drawn; null: nothing in it shines. */
    public static @Nullable Matter.Shine take() {
        Matter.Shine its = now.drawn ? new Matter.Shine(now.nearer, now.further, now.place, SceneDepth.bare()) : null;
        now.drawn = false;
        return its;
    }
}
