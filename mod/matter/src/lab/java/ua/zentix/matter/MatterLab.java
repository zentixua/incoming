package ua.zentix.matter;

import org.joml.Matrix4f;
import org.lwjgl.BufferUtils;
import org.lwjgl.glfw.GLFW;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL12C;
import org.lwjgl.opengl.GL13C;
import org.lwjgl.opengl.GL15C;
import org.lwjgl.opengl.GL20C;
import org.lwjgl.opengl.GL30C;
import org.lwjgl.opengl.GL42C;
import org.lwjgl.opengl.GL43C;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

/**
 * The matter engine without the game: the same classes and shaders on a hidden window (tools/matter_lab/run.sh, also on a CPU).
 * Arguments: scene, output folder, key=value settings.
 */
public final class MatterLab {
    /** Unit way to the light, its light, the sky's and the horizon's; exposure 0: shown as the game shows. */
    record Light(float[] to, float[] sun, float[] sky, float[] horizon, float exposure) {
        static final Map<String, Light> ALL = new HashMap<>();

        static Light make(String name, float x, float y, float z, float[] sun, float[] sky, float[] horizon, float exposure) {
            Light l = new Light(norm(x, y, z), sun, sky, horizon, exposure); ALL.put(name, l); return l;
        }

        /** The same to an eye dazzled by a ball: so much of all its light. */
        Light dimmed(float by) { return new Light(to, times(sun, by), times(sky, by), times(horizon, by), exposure); }
        private static float[] times(float[] of, float by) { return new float[]{of[0] * by, of[1] * by, of[2] * by}; }
        static Light of(String name) { return Objects.requireNonNull(ALL.get(name.toLowerCase(Locale.ROOT)), "no light " + name); }

        static final Light DAY = make("day", .45f, .72f, -.53f, new float[]{3.4f, 3.1f, 2.6f}, new float[]{.42f, .52f, .68f}, new float[]{.57f, .62f, .71f}, 1.15f),
                BACK = make("back", .35f, .55f, .75f, new float[]{3.4f, 3.1f, 2.6f}, new float[]{.42f, .52f, .68f}, new float[]{.57f, .62f, .71f}, 1.15f),
                DULL = make("dull", .1f, .98f, -.1f, new float[]{.2f, .2f, .2f}, new float[]{.8f, .84f, .9f}, new float[]{.9f, .93f, .97f}, 1.1f),
                LOW = make("low", .93f, .12f, .25f, new float[]{2.6f, 1.45f, .62f}, new float[]{.25f, .3f, .42f}, new float[]{.62f, .45f, .33f}, 1.5f),
                // an evening whose light comes from behind the burst, as in the reference of the nuclear wave (docs/design/wave-passport.md)
                GLOW = make("glow", -.5f, .2f, .85f, new float[]{1.5f, .68f, .2f}, new float[]{.2f, .17f, .14f}, new float[]{.45f, .33f, .2f}, 1),
                // the game's own evening at 12700 ticks, the sun a degree and a half high behind the burst (Daylight.part): its films of the wave are taken by it
                DUSK = make("dusk", -.3f, .024f, .95f, new float[]{.63f, .25f, .024f}, new float[]{.217f, .218f, .236f}, new float[]{.6f, .25f, .09f}, 0),
                // the sun of the film of Fizeau: from the right, behind the cloud
                FIZEAU = make("fizeau", .75f, .33f, .57f, new float[]{3.4f, 2.8f, 2.1f}, new float[]{.30f, .42f, .66f}, new float[]{.36f, .46f, .62f}, 1.05f),
                // as the game has it by day at 3000 ticks
                MORNING = make("morning", .707f, .707f, 0, new float[]{1.74f, 1.65f, 1.46f}, new float[]{.23f, .27f, .36f}, new float[]{.5f, .67f, 1}, 0),
                NIGHT = make("night", -.4f, .6f, .5f, new float[]{.035f, .042f, .055f}, new float[]{.012f, .016f, .024f}, new float[]{.012f, .015f, .022f}, 9f);
    }

    static float[] norm(float x, float y, float z) { float l = (float) Math.sqrt(x * x + y * y + z * z); return new float[]{x / l, y / l, z / l}; }

    final MatterEngine engine; final LabWorld world; final File out;
    int width = Integer.getInteger("lab.w", 960), height = Integer.getInteger("lab.h", 540), program, colour, dist, image, blocks, frames = 8; boolean relight; float flat;
    MatterPicture.Screen screen; Light light = Light.DAY; MatterPicture.Ball ball;
    /** Moving boxes in the picture: rows world to box, half sizes. */
    float[] boxes = {};
    /** Albedo of the ground. */
    float[] turf = {.12f, .19f, .055f};
    /** Of the air, 1/m. */
    float haze = 1e-4f;
    /** A picture of a cloud that is not the engine's (light, transmittance) and where it stands, as the game's fireball; 0: none. */
    int among; float[] places;
    /** Lights among the matter that no picture shows as balls. */
    List<MatterPicture.Ball> lamps = List.of();
    final List<BufferedImage> sheet = new ArrayList<>();

    MatterLab(LabWorld world, int slots, File out) throws Exception {
        this.world = world; this.out = out; engine = new MatterEngine(slots, world); engine.wait = true; Unwritten.engine = engine;
        String text = new String(MatterLab.class.getResourceAsStream("/matter/scene.csh").readAllBytes(), StandardCharsets.UTF_8);
        int s = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER); GL20C.glShaderSource(s, text); GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20C.glGetShaderInfoLog(s));
        program = GL20C.glCreateProgram(); GL20C.glAttachShader(program, s); GL20C.glLinkProgram(program);
        blocks = GL11C.glGenTextures(); upload();
        open = MatterGl.volume(GL11C.GL_RGBA8, world.nx, world.ny, world.nz, false); GL12C.glTexSubImage3D(GL12C.GL_TEXTURE_3D, 0, 0, 0, 0, world.nx, world.ny, world.nz, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, world.light());
    }

    private final int open;

    void upload() {
        GL11C.glPixelStorei(GL11C.GL_UNPACK_ALIGNMENT, 1); GL11C.glBindTexture(GL12C.GL_TEXTURE_3D, blocks);
        ByteBuffer b = BufferUtils.createByteBuffer(world.block.length);
        for (int z = 0; z < world.nz; z++) for (int y = 0; y < world.ny; y++) for (int x = 0; x < world.nx; x++) b.put(world.block[x + world.nx * (z + world.nz * y)]);
        b.flip(); GL12C.glTexImage3D(GL12C.GL_TEXTURE_3D, 0, GL30C.GL_R8UI, world.nx, world.ny, world.nz, 0, GL30C.GL_RED_INTEGER, GL11C.GL_UNSIGNED_BYTE, b);
        GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_NEAREST); GL11C.glTexParameteri(GL12C.GL_TEXTURE_3D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_NEAREST);
    }

    static int picture(int format, int w, int h) {
        int t = GL11C.glGenTextures(); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, t); GL42C.glTexStorage2D(GL11C.GL_TEXTURE_2D, 1, format, w, h);
        GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MIN_FILTER, GL11C.GL_LINEAR); GL11C.glTexParameteri(GL11C.GL_TEXTURE_2D, GL11C.GL_TEXTURE_MAG_FILTER, GL11C.GL_LINEAR); return t;
    }

    /** The last solution becomes the later one of the picture, lit by this light and these lamps. */
    void shine(List<MatterPicture.Ball> among) { engine.picture.shine(light.to[0], light.to[1], light.to[2], among); }

    /** Eye, point it looks at, field of view: a still picture of still matter gathered over {@link #frames}. */
    BufferedImage shoot(float ex, float ey, float ez, float tx, float ty, float tz, float fov) {
        screen().forget(); BufferedImage i = null;
        // what was lit last may be seconds old, and between that and now is no picture: the matter as it is after the steps nobody looked at
        if (engine.picture.to() != engine.time()) { engine.picture.shine(light.to[0], light.to[1], light.to[2], ball == null ? List.of() : List.of(ball)); engine.picture.since(0); }
        float[] none = null; for (int k = 0; k < frames; k++) i = frame(new float[]{ex, ey, ez, tx, ty, tz, fov}, k == 0 ? none : new float[]{ex, ey, ez, tx, ty, tz, fov}, k, 0, k == frames - 1);
        sheet.add(i); return i;
    }

    /** Shares of its rays that a picture has, each for {@link #EACH} frames in turn, {@code -Dlab.rays=1:.7:.5:.7}: what a slow card gives up ({@code Relief.rays}). */
    private static final double[] RAYS = Arrays.stream(System.getProperty("lab.rays", "1").split(":")).mapToDouble(Double::parseDouble).toArray(); private static final int EACH = 15;

    MatterPicture.Screen screen() {
        if (screen == null) { colour = picture(GL30C.GL_RGBA16F, width, height); dist = picture(GL30C.GL_R32F, width, height); image = picture(GL11C.GL_RGBA8, width, height); screen = new MatterPicture.Screen(width, height); screen.rays(RAYS[0]); }
        return screen;
    }

    private Object[] other = new Object[4];
    /** Changes between two views, each with a past of its own. */
    void turn() { Object[] now = {screen, colour, dist, image}; screen = (MatterPicture.Screen) other[0]; if (other[1] != null) { colour = (Integer) other[1]; dist = (Integer) other[2]; image = (Integer) other[3]; } other = now; }

    /** Frames of another size from now on, 16 to 9. */
    void size(int across) {
        if (screen != null && across == width) return;
        if (screen != null) { screen.close(); screen = null; GL11C.glDeleteTextures(new int[]{colour, dist, image}); } width = across; height = across * 9 / 16;
    }

    private Matrix4f clip(float[] c) { return new Matrix4f().perspective((float) Math.toRadians(c[6]), (float) width / height, .1f, 40000).mul(new Matrix4f().lookAlong(c[3] - c[0], c[4] - c[1], c[5] - c[2], 0, 1, 0)); }

    /** The world's distances are drawn from another place within their pixel each frame, this many pixels wide, as under a shader pack that smooths its edges over time ({@code -Dlab.sway=1}). */
    private static final float SWAY = Float.parseFloat(System.getProperty("lab.sway", "0"));

    /** The land ends so many m off, as the terrain a game draws, and over the last tenth of that goes over to the sky's colour in its fog, of which the matter is told; 0: nowhere. {@link #blind}: the same land, but the matter is told of no world at all. */
    float ends; boolean blind;

    /** One frame of a camera (eye, target, field of view) after the camera {@code was}; the picture only if asked for. */
    BufferedImage frame(float[] c, float[] was, int n, float seconds, boolean read) {
        screen(); if (RAYS.length > 1) screen.rays(RAYS[n / EACH % RAYS.length]); float ex = c[0], ey = c[1], ez = c[2];
        float[] r = clip(c).invert().get(new float[16]), before = was == null ? null : clip(was).translate(c[0] - was[0], c[1] - was[1], c[2] - was[2]).get(new float[16]);
        scene(0, ex, ey, ez, SWAY == 0 ? r : new Matrix4f().translation(SWAY * (Math.floorMod(n * 5, 8) / 4f - .875f) / width, SWAY * (Math.floorMod(n * 3, 8) / 4f - .875f) / height, 0).mul(clip(c)).invert().get(new float[16]));
        if (flat > 0) { float[] d = new float[width * height]; java.util.Arrays.fill(d, flat); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, dist); GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, width, height, GL11C.GL_RED, GL11C.GL_FLOAT, d); }
        if (was == null || relight) engine.picture.shine(light.to[0], light.to[1], light.to[2], ball == null ? lamps : List.of(ball));
        engine.edge(new float[]{.9f * ends, blind ? 0 : ends, 1});
        engine.picture.draw(new MatterPicture.View(ex, ey, ez, r, before, (float) (2 * Math.tan(Math.toRadians(c[6] / 2)) / (height / 2.)), light.sun, light.sky, new float[]{.62f, .5f, .37f},
                new float[]{haze, .2f * haze, 0, 1 / 1200f}, light.horizon, null, 1, new float[3], seconds, n), new MatterPicture.Behind(dist, 0, 0, 0, new MatterPicture.Open(open, world.x0, world.floor, world.z0, 0, 0, 0, 1), among, places, null), screen);
        if (flat > 0) return null;
        if (!read) return null;
        scene(1, ex, ey, ez, r);
        ByteBuffer b = BufferUtils.createByteBuffer(width * height * 4); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, image); GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 1);
        GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, b);
        BufferedImage i = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) { int k = (x + (height - 1 - y) * width) * 4; i.setRGB(x, y, (b.get(k) & 255) << 16 | (b.get(k + 1) & 255) << 8 | b.get(k + 2) & 255); }
        return i;
    }

    private int hills; private float highest; /** The hills are not drawn, so nothing hides what stands on them. */ boolean bare;
    /** The land beyond the box as the picture shows it. */
    private void hilly() {
        if (world.hills == null || bare) { GL20C.glUniform4f(at("HILLY"), 0, 0, 0, 0); return; } int n = 2048; float half = 6000, x = world.x0 + world.nx / 2f, z = world.z0 + world.nz / 2f;
        if (hills == 0) {
            var h = BufferUtils.createFloatBuffer(n * n); highest = -1e9f; for (int j = 0; j < n; j++) for (int i = 0; i < n; i++) { float v = world.hills.applyAsInt(Math.round(x - half + (i + .5f) * 2 * half / n), Math.round(z - half + (j + .5f) * 2 * half / n)); h.put(v); highest = Math.max(highest, v); } h.flip();
            hills = picture(GL30C.GL_R32F, n, n); GL11C.glTexSubImage2D(GL11C.GL_TEXTURE_2D, 0, 0, 0, n, n, GL11C.GL_RED, GL11C.GL_FLOAT, h);
        }
        GL13C.glActiveTexture(GL13C.GL_TEXTURE3); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, hills); GL20C.glUniform4f(at("HILLY"), x, z, half, highest + 1);
    }

    private void scene(int pass, float ex, float ey, float ez, float[] rays) {
        GL20C.glUseProgram(program); GL20C.glUniform1i(at("PASS"), pass); GL20C.glUniform2f(at("ENDS"), ends, blind ? 1 : 0); GL20C.glUniform3f(at("EYE"), ex, ey, ez); GL20C.glUniform3fv(at("SUN"), light.to); GL20C.glUniform3fv(at("TURF"), turf); GL20C.glUniform3fv(at("SUNC"), light.sun); GL20C.glUniform3fv(at("SKYC"), light.sky); GL20C.glUniform3fv(at("HOR"), light.horizon); GL20C.glUniform1f(at("EXPO"), light.exposure);
        if (ball != null) { GL20C.glUniform4f(at("BALL"), ball.x(), ball.y(), ball.z(), ball.radius()); GL20C.glUniform3f(at("BALLC"), ball.r(), ball.g(), ball.b()); } else GL20C.glUniform4f(at("BALL"), 0, 0, 0, 0);
        GL20C.glUniform1f(at("GROUND"), world.plain); GL20C.glUniform4fv(at("LAKE"), world.lake); GL20C.glUniform3f(at("LO"), world.x0, world.floor, world.z0); GL20C.glUniformMatrix4fv(at("RAYS"), false, rays); GL20C.glUniform4f(at("PIX"), width, height, 0, 0);
        GL20C.glUniform1i(at("BOXES"), boxes.length / 16); if (boxes.length > 0) GL20C.glUniform4fv(at("BOX"), boxes);
        hilly(); MatterGl.read(0, blocks); GL13C.glActiveTexture(GL13C.GL_TEXTURE1); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, screen.picture); GL13C.glActiveTexture(GL13C.GL_TEXTURE2); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, screen.shadow);
        GL42C.glBindImageTexture(0, colour, 0, false, 0, GL15C.GL_READ_WRITE, GL30C.GL_RGBA16F); GL42C.glBindImageTexture(1, dist, 0, false, 0, GL15C.GL_READ_WRITE, GL30C.GL_R32F); GL42C.glBindImageTexture(2, image, 0, false, 0, GL15C.GL_WRITE_ONLY, GL11C.GL_RGBA8);
        GL43C.glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1); GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS);
    }

    private int at(String u) { return GL20C.glGetUniformLocation(program, u); }

    void save(String name, int across) throws Exception {
        int rows = (sheet.size() + across - 1) / across; across = Math.min(across, sheet.size()); BufferedImage s = new BufferedImage(width * across, height * rows, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < sheet.size(); i++) s.getGraphics().drawImage(sheet.get(i), i % across * width, i / across * height, null);
        ImageIO.write(s, "jpg", new File(out, name + ".jpg")); 
    }

    void log(String s) {
        MatterEngine e = engine; System.out.printf(Locale.ROOT, "%s t=%.2f bricks=%d %s soot=%.1f dust=%.1f coarse=%.1f heat=%.0f top=%.0f div=%.2f speed=%.0f height=%.1f refused=%d%n", s, e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.totals[3], e.top, e.worstDivergence, e.topSpeed, e.height, e.grid.refused);
        int err = GL11C.glGetError(); if (err != 0) System.out.println("GL error " + Integer.toHexString(err));
    }

    /** A hidden window with OpenGL 4.3 for this thread. */
    static void window() {
        GLFW.glfwInit(); GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3); GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long w = GLFW.glfwCreateWindow(64, 64, "matter", 0, 0); GLFW.glfwMakeContextCurrent(w); GL.createCapabilities();
        System.out.println(GL11C.glGetString(GL11C.GL_RENDERER));
        if (Boolean.getBoolean("lab.bound")) Bound.watch();
        if (System.getProperty("lab.unwritten") != null) Unwritten.watch(System.getProperty("lab.unwritten"));
    }

    /** Arguments from the third on. */
    static Map<String, String> settings(String[] args) {
        Map<String, String> set = new HashMap<>(); for (int i = 2; i < args.length; i++) set.put(args[i].split("=")[0], args[i].split("=")[1]);
        return set;
    }

    public static void main(String[] args) throws Exception {
        window(); File out = new File(args[1]); out.mkdirs();
        switch (args[0]) {
            case "examples" -> LabExamples.run(out, settings(args));
            case "bodies" -> LabBodies.run(out, settings(args));
            case "rooms" -> LabRooms.run(out, settings(args));
            case "hour" -> { if (!LabHour.run(out, settings(args))) System.exit(1); }
            case "battle" -> { if (!LabBattle.run(out, settings(args))) System.exit(1); }
            case "account" -> { if (!LabAccount.run(out, settings(args))) System.exit(1); }
            case "puff" -> LabPuff.run(out, settings(args));
            default -> throw new IllegalArgumentException("the engine's own lab has the scenes examples, bodies and rooms");
        }
    }
}
