package ua.zentix.scene.view;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlConst;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.mockito.MockedStatic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * The copies of the world's depth are of this frame or empty. A driver copies depth only between equal formats, and else writes nothing and tells only who asks for an
 * error: smoke was cut for minutes by the contours of a hill seen long ago, after a mod had turned the stencil of the game's target on (same size, same name, another
 * format). GL is a small driver of its own here: formats and what a texture holds, one number.
 */
class FrameCopyTest {
    private static final int WORLD = 5, FRAME = 9;
    /** The card's own, as long as the copies, which are static too. */
    private static final Map<Integer, Integer> formats = new HashMap<>(), attached = new HashMap<>(), bound = new HashMap<>();
    private static final Map<Integer, Float> holds = new HashMap<>();
    private static int names = 20;
    private final RenderTarget main = mock(RenderTarget.class);
    private int texture;
    private boolean refuses;
    private MockedStatic<GlStateManager> gsm;
    private MockedStatic<GL11> gl11;
    private MockedStatic<GL30> gl30;

    @BeforeEach
    void driver() {
        main.width = 64;
        main.height = 32;
        main.frameBufferId = FRAME;
        when(main.getDepthTextureId()).thenReturn(WORLD);
        attached.put(FRAME, WORLD);
        gsm = mockStatic(GlStateManager.class);
        gl11 = mockStatic(GL11.class);
        gl30 = mockStatic(GL30.class);
        gsm.when(GlStateManager::_genTexture).thenAnswer(i -> names++);
        gsm.when(GlStateManager::glGenFramebuffers).thenAnswer(i -> names++);
        gsm.when(() -> GlStateManager.glCheckFramebufferStatus(anyInt())).thenReturn(GlConst.GL_FRAMEBUFFER_COMPLETE);
        gsm.when(() -> GlStateManager._bindTexture(anyInt())).thenAnswer(i -> texture = i.getArgument(0));
        gsm.when(() -> GlStateManager._glBindFramebuffer(anyInt(), anyInt())).thenAnswer(i -> {
            int to = i.getArgument(0);
            if (to != GL30.GL_READ_FRAMEBUFFER) bound.put(GL30.GL_DRAW_FRAMEBUFFER, i.getArgument(1));
            if (to != GL30.GL_DRAW_FRAMEBUFFER) bound.put(GL30.GL_READ_FRAMEBUFFER, i.getArgument(1));
            return null;
        });
        gsm.when(() -> GlStateManager._glFramebufferTexture2D(anyInt(), anyInt(), anyInt(), anyInt(), anyInt()))
                .thenAnswer(i -> attached.put(bound.get(GL30.GL_DRAW_FRAMEBUFFER), i.getArgument(3)));
        gl30.when(() -> GL30.glFramebufferTexture2D(anyInt(), anyInt(), anyInt(), anyInt(), anyInt()))
                .thenAnswer(i -> attached.put(bound.get((int) i.getArgument(0)), i.getArgument(3)));
        gl11.when(() -> GL11.glGetTexLevelParameteri(anyInt(), anyInt(), anyInt())).thenAnswer(i -> formats.get(texture));
        gl11.when(() -> GL11.glTexImage2D(anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), (ByteBuffer) isNull()))
                .thenAnswer(i -> formats.put(texture, i.getArgument(2)));
        gl30.when(() -> GL30.glClearBufferfv(anyInt(), anyInt(), any(float[].class)))
                .thenAnswer(i -> holds.put(attached.get(bound.get(GL30.GL_DRAW_FRAMEBUFFER)), ((float[]) i.getArgument(2))[0]));
        gl30.when(() -> GL30.glBlitFramebuffer(anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt(), anyInt())).thenAnswer(i -> {
            int from = attached.get(bound.get(GL30.GL_READ_FRAMEBUFFER)), to = attached.get(bound.get(GL30.GL_DRAW_FRAMEBUFFER));
            if (!refuses && formats.get(from).equals(formats.get(to))) holds.put(to, holds.get(from));
            return null;
        });
    }

    @AfterEach
    void restore() {
        gl30.close();
        gl11.close();
        gsm.close();
    }

    /** The world's depth texture as it is now: its name and size stay. */
    private void world(int format, float depth) {
        formats.put(WORLD, format);
        holds.put(WORLD, depth);
    }

    private float copied() {
        assertTrue(SeeThrough.copyDepth(main));
        return holds.get(SeeThrough.opaque());
    }

    @Test
    void theDepthIsOfThisFrameAfterTheStencilIsTurnedOnAndOff() {
        world(GL30.GL_DEPTH_COMPONENT24, .25f);
        assertEquals(.25f, copied());
        world(GL30.GL_DEPTH32F_STENCIL8, .5f);
        assertEquals(.5f, copied(), "a copy in the old format takes nothing and keeps the old frame");
        world(GL30.GL_DEPTH32F_STENCIL8, .75f);
        assertEquals(.75f, copied());
        world(GL30.GL_DEPTH_COMPONENT24, .5f);
        assertEquals(.5f, copied());
    }

    @Test
    void aRefusedCopyLeavesNothingOfAnOlderFrame() {
        world(GL30.GL_DEPTH_COMPONENT24, .25f);
        copied();
        refuses = true;
        world(GL30.GL_DEPTH_COMPONENT24, .5f);
        assertEquals(1f, copied(), "empty, not the older frame's");
    }
}
