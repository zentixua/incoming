package ua.zentix.incoming.client.matter;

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
import java.util.List;
import java.util.Locale;

/**
 * The matter engine without the game: the same classes and shaders on a hidden window (tools/matter_lab/run.sh, also on a CPU).
 * Arguments: scene, output folder, key=value settings.
 */
public final class MatterLab {
    static final float[] SUN = norm(.45f, .72f, -.53f);
    static float[] norm(float x, float y, float z) { float l = (float) Math.sqrt(x * x + y * y + z * z); return new float[]{x / l, y / l, z / l}; }

    final MatterEngine engine; final LabWorld world; final File out;
    int width = 960, height = 540, program, colour, dist, matter, depth, image, blocks;
    /** Albedo of the ground and of the matter's dust. */
    float[] turf = {.12f, .19f, .055f}, dust = {.62f, .53f, .42f};
    final List<BufferedImage> sheet = new ArrayList<>();

    MatterLab(LabWorld world, int slots, File out) throws Exception {
        this.world = world; this.out = out; engine = new MatterEngine(slots, world); engine.wait = true;
        String text = new String(MatterLab.class.getResourceAsStream("/matter/scene.csh").readAllBytes(), StandardCharsets.UTF_8);
        int s = GL20C.glCreateShader(GL43C.GL_COMPUTE_SHADER); GL20C.glShaderSource(s, text); GL20C.glCompileShader(s);
        if (GL20C.glGetShaderi(s, GL20C.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20C.glGetShaderInfoLog(s));
        program = GL20C.glCreateProgram(); GL20C.glAttachShader(program, s); GL20C.glLinkProgram(program);
        blocks = GL11C.glGenTextures(); upload();
    }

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

    BufferedImage shoot(float ex, float ey, float ez, float tx, float ty, float tz, float fov) {
        if (colour == 0) { colour = picture(GL30C.GL_RGBA16F, width, height); dist = picture(GL30C.GL_R32F, width, height); matter = picture(GL30C.GL_RGBA16F, width / 2, height / 2); depth = picture(GL30C.GL_R32F, width / 2, height / 2); image = picture(GL11C.GL_RGBA8, width, height); }
        Matrix4f rays = new Matrix4f().perspective((float) Math.toRadians(fov), (float) width / height, .1f, 1000).mul(new Matrix4f().lookAlong(tx - ex, ty - ey, tz - ez, 0, 1, 0)).invert();
        float[] r = rays.get(new float[16]), sunLight = {3.4f, 3.1f, 2.6f}, sky = {.42f, .52f, .68f};
        scene(0, ex, ey, ez, r, sunLight, sky);
        engine.shine(SUN[0], SUN[1], SUN[2]);
        engine.draw(new MatterEngine.View(width / 2, height / 2, ex, ey, ez, r, (float) (2 * Math.tan(Math.toRadians(fov / 2)) / (height / 2.)), SUN, sunLight, sky, dust, 0), dist, matter, depth);
        scene(1, ex, ey, ez, r, sunLight, sky);
        ByteBuffer b = BufferUtils.createByteBuffer(width * height * 4); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, image); GL11C.glPixelStorei(GL11C.GL_PACK_ALIGNMENT, 1);
        GL11C.glGetTexImage(GL11C.GL_TEXTURE_2D, 0, GL11C.GL_RGBA, GL11C.GL_UNSIGNED_BYTE, b);
        BufferedImage i = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) { int k = (x + (height - 1 - y) * width) * 4; i.setRGB(x, y, (b.get(k) & 255) << 16 | (b.get(k + 1) & 255) << 8 | b.get(k + 2) & 255); }
        sheet.add(i); return i;
    }

    private void scene(int pass, float ex, float ey, float ez, float[] rays, float[] sun, float[] sky) {
        GL20C.glUseProgram(program); GL20C.glUniform1i(at("PASS"), pass); GL20C.glUniform3f(at("EYE"), ex, ey, ez); GL20C.glUniform3fv(at("SUN"), SUN); GL20C.glUniform3fv(at("TURF"), turf); GL20C.glUniform3fv(at("SUNC"), sun); GL20C.glUniform3fv(at("SKYC"), sky);
        GL20C.glUniform3f(at("LO"), world.x0, world.floor, world.z0); GL20C.glUniformMatrix4fv(at("RAYS"), false, rays); GL20C.glUniform4f(at("PIX"), width, height, 0, 0);
        MatterGl.read(0, blocks); GL13C.glActiveTexture(GL13C.GL_TEXTURE1); GL11C.glBindTexture(GL11C.GL_TEXTURE_2D, matter);
        GL42C.glBindImageTexture(0, colour, 0, false, 0, GL15C.GL_READ_WRITE, GL30C.GL_RGBA16F); GL42C.glBindImageTexture(1, dist, 0, false, 0, GL15C.GL_READ_WRITE, GL30C.GL_R32F); GL42C.glBindImageTexture(2, image, 0, false, 0, GL15C.GL_WRITE_ONLY, GL11C.GL_RGBA8);
        GL43C.glDispatchCompute((width + 7) / 8, (height + 7) / 8, 1); GL42C.glMemoryBarrier(GL42C.GL_ALL_BARRIER_BITS);
    }

    private int at(String u) { return GL20C.glGetUniformLocation(program, u); }

    void save(String name, int across) throws Exception {
        int rows = (sheet.size() + across - 1) / across; BufferedImage s = new BufferedImage(width * across, height * rows, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < sheet.size(); i++) s.getGraphics().drawImage(sheet.get(i), i % across * width, i / across * height, null);
        ImageIO.write(s, "jpg", new File(out, name + ".jpg")); 
    }

    void log(String s) {
        MatterEngine e = engine; System.out.printf(Locale.ROOT, "%s t=%.2f bricks=%d %s soot=%.1f dust=%.1f coarse=%.1f heat=%.0f top=%.0f div=%.2f speed=%.0f%n", s, e.time(), e.bricksInUse(), Arrays.toString(e.bricksByLevel()), e.totals[0], e.totals[1], e.totals[2], e.totals[3], e.top, e.worstDivergence, e.topSpeed);
        int err = GL11C.glGetError(); if (err != 0) System.out.println("GL error " + Integer.toHexString(err));
    }

    public static void main(String[] args) throws Exception {
        GLFW.glfwInit(); GLFW.glfwWindowHint(GLFW.GLFW_VISIBLE, 0); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MAJOR, 4); GLFW.glfwWindowHint(GLFW.GLFW_CONTEXT_VERSION_MINOR, 3); GLFW.glfwWindowHint(GLFW.GLFW_OPENGL_PROFILE, GLFW.GLFW_OPENGL_CORE_PROFILE);
        long w = GLFW.glfwCreateWindow(64, 64, "matter", 0, 0); GLFW.glfwMakeContextCurrent(w); GL.createCapabilities();
        System.out.println(GL11C.glGetString(GL11C.GL_RENDERER));
        File out = new File(args[1]); out.mkdirs();
        java.util.Map<String, String> set = new java.util.HashMap<>(); for (int i = 2; i < args.length; i++) set.put(args[i].split("=")[0], args[i].split("=")[1]);
        LabScenes.run(args[0], out, set);
    }
}
