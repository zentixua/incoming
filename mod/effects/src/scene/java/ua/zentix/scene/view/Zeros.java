package ua.zentix.scene.view;

import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL42;
import org.lwjgl.opengl.GL43;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/** Not to be merged: after which clear a texture of zeros reads as something else, by a shader ("[zeros]" in the log). */
public final class Zeros {
    private Zeros() {}
    private static final Logger LOG = LoggerFactory.getLogger("zeros");
    private static int texture, buffer, program, told, value, seen; private static String last = "the start";
    private static final Map<String, Integer> CLEARS = new HashMap<>();

    /** Another clear is done, or is about to be ({@code when}). */
    public static void clear(String when) {
        String what = when + colour();
        if (CLEARS.merge(what, 1, Integer::sum) == 1 && CLEARS.size() < 200) LOG.info("[zeros] a new clear: {}", what);
        look(what);
    }

    private static String colour() {
        float[] c = new float[4]; GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, c); java.nio.ByteBuffer m = org.lwjgl.BufferUtils.createByteBuffer(16); GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, m);
        return String.format(Locale.ROOT, " of frame buffer %d to %.3f %.3f %.3f %.3f, mask %d%d%d%d", GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING), c[0], c[1], c[2], c[3], m.get(0), m.get(1), m.get(2), m.get(3));
    }

    public static void look(String now) {
        if (told >= 40 || !GL.getCapabilities().OpenGL43) return;
        int bound = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D), ssbo = GL11.glGetInteger(GL43.GL_SHADER_STORAGE_BUFFER_BINDING), was = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM), at0 = GL30.glGetIntegeri(GL43.GL_SHADER_STORAGE_BUFFER_BINDING, 0);
        if (texture == 0) {
            texture = GL11.glGenTextures(); GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture); GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL12.GL_TEXTURE_MAX_LEVEL, 0); GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
            GL11.glPixelStorei(GL11.GL_UNPACK_ROW_LENGTH, 0); GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_PIXELS, 0); GL11.glPixelStorei(GL11.GL_UNPACK_SKIP_ROWS, 0);
            GL11.glTexImage2D(GL11.GL_TEXTURE_2D, 0, GL11.GL_RGBA8, 512, 512, 0, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, org.lwjgl.BufferUtils.createByteBuffer(512 * 512 * 4));
            int s = GL20.glCreateShader(GL43.GL_COMPUTE_SHADER);
            GL20.glShaderSource(s, "#version 430\nlayout(local_size_x=1) in; layout(std430,binding=0) writeonly buffer B{uint b;}; uniform sampler2D T;\nvoid main(){uint v=0u; for(int i=0;i<4096&&v==0u;i++) v=packUnorm4x8(texelFetch(T,ivec2(i%64,i/64)*8+3,0)); b=v;}");
            GL20.glCompileShader(s); program = GL20.glCreateProgram(); GL20.glAttachShader(program, s); GL20.glLinkProgram(program); buffer = GL15.glGenBuffers();
            GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, buffer); GL15.glBufferData(GL43.GL_SHADER_STORAGE_BUFFER, 4, GL15.GL_STREAM_READ);
        }
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture); GL20.glUseProgram(program); GL20.glUniform1i(GL20.glGetUniformLocation(program, "T"), GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0);
        int sampler = GL11.glGetInteger(org.lwjgl.opengl.GL33.GL_SAMPLER_BINDING), unit = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE) - GL13.GL_TEXTURE0; org.lwjgl.opengl.GL33.glBindSampler(unit, 0);
        GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, buffer); GL43.glDispatchCompute(1, 1, 1); GL42.glMemoryBarrier(GL42.GL_ALL_BARRIER_BITS); int[] v = new int[1]; GL15.glGetBufferSubData(GL43.GL_SHADER_STORAGE_BUFFER, 0, v);
        org.lwjgl.opengl.GL33.glBindSampler(unit, sampler); GL20.glUseProgram(was); GL11.glBindTexture(GL11.GL_TEXTURE_2D, bound); GL30.glBindBufferBase(GL43.GL_SHADER_STORAGE_BUFFER, 0, at0); GL15.glBindBuffer(GL43.GL_SHADER_STORAGE_BUFFER, ssbo);
        seen++;
        if (v[0] != value) { told++; LOG.info("[zeros] look {}: zeros now read {} (abgr), before {}; between <{}> and <{}>", seen, String.format("%08x", v[0]), String.format("%08x", value), last, now); value = v[0]; }
        else if (seen % 20000 == 0) LOG.info("[zeros] look {}: still {}", seen, String.format("%08x", value));
        last = now;
    }
}
