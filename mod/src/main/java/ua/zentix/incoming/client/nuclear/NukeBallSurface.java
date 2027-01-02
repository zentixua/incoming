package ua.zentix.incoming.client.nuclear;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL30;
import org.lwjgl.stb.STBImage;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.fx.layer.Empty3D;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.ShortBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

/**
 * Nuclear fireball surface pattern ({@code textures/fx/nukeball.png} and {@code .json}, {@code tools/bake_fx}: Blender bake
 * and {@code pack.py}): each frame maps directions from the ball center (octahedral, y axis up); each texel
 * holds how many times the local surface-temperature variation exceeds the mean; mean p⁴ over the sphere is 1 (Stefan–Boltzmann:
 * the ball emits the model power). Brightness and color are a black body at the {@code MushroomModel} temperature; the pattern only sets where
 * the surface is hotter or colder. Frames follow the ball's rise distance in ball radii ({@code FireballModel.surfaceRise}).
 * Uploaded as a 3D R16 texture (u, v, frame): linear between frames. Drawn by the pall pass
 * ({@code fx_pall}: {@code PallBall}); if not loaded, the ball has no pattern, as before ({@link #ready}).
 */
public final class NukeBallSurface extends SimplePreparableReloadListener<NukeBallSurface.Data> {
    public static final NukeBallSurface INSTANCE = new NukeBallSurface();
    private static final ResourceLocation FILE = Incoming.id("textures/fx/nukeball.png"), SHAPE = Incoming.id("textures/fx/nukeball.json");
    /** Image pattern is p / {@link #P_MAX} in 16 bits ({@code pack.py}: BALL_P). */
    public static final double P_MAX = 2.0;
    /** Texture unit: ShaderInstance does not bind 3D textures (all its textures are 2D); own unit, own binding. */
    static final int UNIT = 15;

    /** Loaded file: map size, frame rise distance in ball radii, 16-bit pattern (frame, v, u). */
    public record Data(int side, float[] rises, short[] values) {
        /** Pattern in texel (u, v) of frame k. */
        public double at(int k, int u, int v) {
            return (values[(k * side + v) * side + u] & 0xFFFF) / 65535.0 * P_MAX;
        }
    }

    private static volatile Data data;
    private static int texture = -1;

    private NukeBallSurface() {
    }

    /**
     * {@code image}: a 16-bit greyscale PNG of the frames' square maps, left to right and top to bottom; {@code shape}: a map's
     * side, maps in a row, and each frame's rise distance. The 16 bits are kept whole (the game's own image class has 8).
     */
    public static Data parse(InputStream image, InputStream shape) throws IOException {
        JsonObject json = JsonParser.parseReader(new InputStreamReader(shape, StandardCharsets.UTF_8)).getAsJsonObject();
        int side = json.get("side").getAsInt(), columns = json.get("columns").getAsInt();
        JsonArray list = json.getAsJsonArray("rises");
        float[] rises = new float[list.size()];
        for (int i = 0; i < rises.length; i++) rises[i] = list.get(i).getAsFloat();
        int frames = rises.length;
        if (side < 2 || side > 1024 || frames < 2 || frames > 1024 || columns < 1) throw new IOException("bad shape " + side + "×" + frames);
        ByteBuffer file = TextureUtil.readResource(image);
        ShortBuffer pixels = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer w = stack.mallocInt(1), h = stack.mallocInt(1), channels = stack.mallocInt(1);
            file.flip();
            if (!STBImage.stbi_is_16_bit_from_memory(file)) throw new IOException("not a 16-bit image");
            pixels = STBImage.stbi_load_16_from_memory(file, w, h, channels, 1);
            if (pixels == null) throw new IOException("image not read: " + STBImage.stbi_failure_reason());
            int width = w.get(0), rows = (frames + columns - 1) / columns;
            if (width != side * columns || h.get(0) != side * rows) throw new IOException("image of " + width + "×" + h.get(0));
            short[] values = new short[side * side * frames];
            for (int k = 0; k < frames; k++) {
                for (int v = 0; v < side; v++) pixels.get((k / columns * side + v) * width + k % columns * side, values, (k * side + v) * side, side);
            }
            return new Data(side, rises, values);
        } finally {
            if (pixels != null) STBImage.stbi_image_free(pixels);
            MemoryUtil.memFree(file);
        }
    }

    @Override
    protected Data prepare(ResourceManager resources, ProfilerFiller profiler) {
        Optional<Resource> image = resources.getResource(FILE), shape = resources.getResource(SHAPE);
        if (image.isEmpty() || shape.isEmpty()) {
            Incoming.LOG.warn("{} not found: the nuclear fireball has no baked surface", image.isEmpty() ? FILE : SHAPE);
            return null;
        }
        try (InputStream in = image.get().open(); InputStream with = shape.get().open()) {
            return parse(in, with);
        } catch (IOException | RuntimeException e) {
            Incoming.LOG.warn("{} could not be read: the nuclear fireball has no baked surface", FILE, e);
            return null;
        }
    }

    /** Render thread: upload to video memory (reuse the texture on resource reload). */
    @Override
    protected void apply(Data d, ResourceManager resources, ProfilerFiller profiler) {
        if (d == null) {
            data = null;
            return;
        }
        if (texture < 0) texture = GlStateManager._genTexture();
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, texture);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_S, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_WRAP_T, GL12.GL_CLAMP_TO_EDGE);
        GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL12.GL_TEXTURE_WRAP_R, GL12.GL_CLAMP_TO_EDGE);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL11.glPixelStorei(GL12.GL_UNPACK_IMAGE_HEIGHT, 0);
        GL11.glPixelStorei(GL12.GL_UNPACK_SKIP_IMAGES, 0);
        ByteBuffer buf = MemoryUtil.memAlloc(d.values.length * 2);
        try {
            buf.asShortBuffer().put(d.values);
            GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R16, d.side, d.side, d.rises.length, 0, GL11.GL_RED,
                    GL11.GL_UNSIGNED_SHORT, buf);
        } finally {
            MemoryUtil.memFree(buf);
        }
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GlStateManager._activeTexture(unit);
        data = d;
    }

    /** Pattern loaded and in video memory: the ball uses it ({@code MushroomField}: pattern share), otherwise the previous billow tongues. */
    public static boolean ready() {
        return data != null;
    }

    /**
     * Frame position for rise distance {@code rise} (ball radii): index plus fraction along the frame distance (linear between frames,
     * clamped at the ends).
     */
    public static double frame(double rise) {
        Data d = data;
        return d == null ? 0 : frame(d.rises, rise);
    }

    public static double frame(float[] rises, double rise) {
        if (rise <= rises[0]) return 0;
        for (int i = 0; i < rises.length - 1; i++) {
            if (rise <= rises[i + 1]) return i + (rise - rises[i]) / Math.max(rises[i + 1] - rises[i], 1e-9);
        }
        return rises.length - 1;
    }

    /** Frame rise distance in ball radii; null — pattern not loaded. */
    public static float[] rises() {
        Data d = data;
        return d == null ? null : d.rises;
    }

    /** Frames in the texture (0 — not loaded). */
    public static int frames() {
        Data d = data;
        return d == null ? 0 : d.rises.length;
    }

    /** Bind to the pall ray pass after shader {@code apply()}: unit {@link #UNIT}, sampler {@code PallBall}. */
    public static void bind(ShaderInstance s) {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, data != null ? texture : Empty3D.texture());
        GlStateManager._activeTexture(unit);
        com.mojang.blaze3d.shaders.Uniform.uploadInteger(com.mojang.blaze3d.shaders.Uniform.glGetUniformLocation(s.getId(), "PallBall"), UNIT);
    }

    /** Unbind after rendering. */
    public static void unbind() {
        int unit = GlStateManager._getActiveTexture();
        GlStateManager._activeTexture(GL13.GL_TEXTURE0 + UNIT);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GlStateManager._activeTexture(unit);
    }

    /**
     * Octahedral direction map (x, y, z; y up) → u 0..1 (as in {@code mushOctU} in {@code mushroom.glsl} and
     * {@code octa_decode} in {@code pack.py}): upper hemisphere — diamond in the center; lower — its corners.
     */
    public static double octU(double x, double y, double z) {
        double s = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (y < 0) return 0.5 * ((1 - Math.abs(z / s)) * Math.signum(x) + 1);
        return 0.5 * (x / s + 1);
    }

    /** Same for v ({@code mushOctV}). */
    public static double octV(double x, double y, double z) {
        double s = Math.abs(x) + Math.abs(y) + Math.abs(z);
        if (y < 0) return 0.5 * ((1 - Math.abs(x / s)) * Math.signum(z) + 1);
        return 0.5 * (z / s + 1);
    }
}
