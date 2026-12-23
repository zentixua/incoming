package ua.zentix.together.fire;

import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import java.nio.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.*;
import org.lwjgl.system.MemoryUtil;

/**
 * Flames of a whole fire as one body, not a picture on every block. Burning faces give off burning gas; it rises, lies under what is over it, leans
 * with the wind and burns out in half a second. The field is coarse (half a block); the tongues are cut out of it by rising noise when it is drawn.
 */
public final class Flames {
    /** seconds the gas burns; how fast it rises, m/s; what a face gives, 1/s */
    private static final double LIVES = .42, RISES = 4.6, GIVES = 5.6; private static final int SIDE = 6, OVER = 8, UNDER = 2;
    private float[] f = new float[0], g = f; private boolean[] solid = new boolean[0]; private int nx, ny, nz, x0, y0, z0, sinceBlocks = 99; public double windX, windZ, fieldMs, passMs; private double time;
    private List<long[]> faces = List.of();
    /** Tells where burning faces are: block and its open sides (bits by {@code Direction}), 0..1 how high it burns. */
    public interface Burning { void face(BlockPos p, int open, double much); }

    private int at(int x, int y, int z) { return x + nx * (z + nz * y); }

    /** {@code fires}: marks of the client. Moves the field on. */
    public void step(double dt) {
        long t0 = System.nanoTime(); time += dt; var level = Minecraft.getInstance().level;
        if (++sinceBlocks >= 5) { sinceBlocks = 0; frame(level); } if (nx == 0) return;
        for (long[] a : faces) {
            int o = (int) a[3]; double much = a[4] / 1000. * GIVES * dt; int bx = ((int) a[0] - x0) * 2, by = ((int) a[1] - y0) * 2, bz = ((int) a[2] - z0) * 2;
            for (var d : net.minecraft.core.Direction.values()) {
                if ((o & 1 << d.ordinal()) == 0 || d == net.minecraft.core.Direction.DOWN) continue; double k = much * (d == net.minecraft.core.Direction.UP ? 1.7 : 1);
                for (int i = 0; i < 2; i++) for (int j = 0; j < 2; j++) {
                    int x = bx + (d.getStepX() > 0 ? 2 : d.getStepX() < 0 ? -1 : i), y = by + (d.getStepY() > 0 ? 2 : j), z = bz + (d.getStepZ() > 0 ? 2 : d.getStepZ() < 0 ? -1 : d.getStepX() != 0 ? i : d.getStepY() != 0 ? j : i); if (d.getStepY() != 0) { x = bx + i; z = bz + j; }
                    int c = at(x, y, z); if (!solid[c]) f[c] += (float) (k * Math.max(0, 1.1 - f[c]));
                }
            }
        }
        double up = Math.min(.9, RISES * dt * 2), wx = Math.clamp(windX * .55 * dt * 2, -.4, .4), wz = Math.clamp(windZ * .55 * dt * 2, -.4, .4); float keep = (float) Math.exp(-dt / LIVES), mix = (float) (.9 * dt); Arrays.fill(g, 0);
        int sx = wx > 0 ? 1 : -1, sz = wz > 0 ? 1 : -1; double ax = Math.abs(wx), az = Math.abs(wz);
        for (int y = 0; y < ny - 1; y++) for (int z = 1; z < nz - 1; z++) for (int x = 1; x < nx - 1; x++) {
            int c = at(x, y, z); float v = f[c]; if (v < .004f) continue; v *= keep; int over = c + nx * nz; double left = 1;
            if (!solid[over]) { g[over] += (float) (v * up); left -= up; }
            else { int n = 0; for (int s : new int[]{-1, 1, -nx, nx}) if (!solid[c + s]) n++; if (n > 0) { double share = up * .55 / n; for (int s : new int[]{-1, 1, -nx, nx}) if (!solid[c + s]) g[c + s] += (float) (v * share); left -= up * .55; } }
            if (!solid[c + sx]) { double m = Math.min(left * .8, ax); g[c + sx] += (float) (v * m); left -= m; } if (!solid[c + sz * nx]) { double m = Math.min(left * .8, az); g[c + sz * nx] += (float) (v * m); left -= m; }
            for (int s : new int[]{-1, 1, -nx, nx}) if (!solid[c + s]) { g[c + s] += v * mix; left -= mix; } g[c] += (float) (v * Math.max(0, left));
        }
        float[] s = f; f = g; g = s; fieldMs = (System.nanoTime() - t0) / 1e6;
    }
    /** The box round what burns, kept as it is while the fire stays inside. */
    private void frame(net.minecraft.world.level.Level level) {
        int[] lo = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MAX_VALUE}, hi = {Integer.MIN_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}; List<long[]> now = new ArrayList<>();
        Marks.burning((p, open, much) -> { int[] c = {p.getX(), p.getY(), p.getZ()}; for (int i = 0; i < 3; i++) { lo[i] = Math.min(lo[i], c[i]); hi[i] = Math.max(hi[i], c[i]); } now.add(new long[]{c[0], c[1], c[2], open, (long) (much * 1000)}); });
        faces = now; if (now.isEmpty() && nx == 0) return;
        if (!now.isEmpty() && (nx == 0 || lo[0] - 2 < x0 || lo[1] - 1 < y0 || lo[2] - 2 < z0 || hi[0] + 3 > x0 + nx / 2 || hi[1] + 4 > y0 + ny / 2 || hi[2] + 3 > z0 + nz / 2)) {
            int X = lo[0] - SIDE, Y = lo[1] - UNDER, Z = lo[2] - SIDE, NX = (hi[0] + SIDE + 1 - X) * 2, NY = (hi[1] + OVER + 1 - Y) * 2, NZ = (hi[2] + SIDE + 1 - Z) * 2; float[] n = new float[NX * NY * NZ];
            for (int y = 0; y < ny; y++) for (int z = 0; z < nz; z++) for (int x = 0; x < nx; x++) { int a = x + (x0 - X) * 2, b = y + (y0 - Y) * 2, c = z + (z0 - Z) * 2; if (a >= 0 && b >= 0 && c >= 0 && a < NX && b < NY && c < NZ) n[a + NX * (c + NZ * b)] = f[at(x, y, z)]; }
            f = n; g = new float[n.length]; solid = new boolean[n.length]; nx = NX; ny = NY; nz = NZ; x0 = X; y0 = Y; z0 = Z;
        }
        var p = new BlockPos.MutableBlockPos();
        for (int y = 0; y < ny; y += 2) for (int z = 0; z < nz; z += 2) for (int x = 0; x < nx; x += 2) {
            var s = level.getBlockState(p.set(x0 + x / 2, y0 + y / 2, z0 + z / 2)); var shape = s.isAir() ? null : s.getCollisionShape(level, p);
            for (int i = 0; i < 8; i++) { int c = at(x + (i & 1), y + (i >> 1 & 1), z + (i >> 2)); double a = .25 + .5 * (i & 1), b = .25 + .5 * (i >> 1 & 1), d = .25 + .5 * (i >> 2); boolean in = false; if (shape != null) for (var q : shape.toAabbs()) if (q.contains(a, b, d)) in = true; solid[c] = in; if (in) f[c] = 0; }
        }
    }

    // ---- the pass: before the smoke, which then hides what is behind it ----
    private static final String CODE = """
        #version 330
        uniform sampler3D F, N; uniform sampler2D D; uniform mat4 I, M; uniform vec3 lo, size; uniform float t; out vec4 o;
        float n(vec3 p){ return texture(N, p / 32.).r; }
        vec3 aces(vec3 x){ x *= .62; return clamp(x * (2.51 * x + .03) / (x * (2.43 * x + .59) + .14), 0., 1.); }
        void main(){
          vec2 u = gl_FragCoord.xy / vec2(textureSize(D, 0)); float z = texelFetch(D, ivec2(gl_FragCoord.xy), 0).r;
          vec4 a = I * vec4(u * 2. - 1., z * 2. - 1., 1.), b = I * vec4(u * 2. - 1., 0., 1.); vec3 d = normalize(b.xyz / b.w); float far = z >= 1. ? 1e9 : length(a.xyz / a.w);
          vec3 inv = 1. / d, p0 = lo * inv, p1 = (lo + size) * inv, mn = min(p0, p1), mx = max(p0, p1); float s = max(max(mn.x, mn.y), max(mn.z, .05)), e = min(min(mx.x, mx.y), min(mx.z, far)); if (s >= e) discard;
          float st = .22, T = 1., front = -1.; vec3 c = vec3(0.); s += st * fract(52.9829189 * fract(dot(gl_FragCoord.xy, vec2(.06711056, .00583715))));
          for (int i = 0; i < 260 && s < e && T > .02; i++, s += st) {
            vec3 q = d * s - lo; float f = texture(F, q / size).r; if (f < .03) { continue; }
            float w1 = n(vec3(q.x * 2.2, q.y * 1.5 - t * 5.5, q.z * 2.2 + t * .7)), w2 = n(vec3(q.x * 5.5 + 3., q.y * 3.4 - t * 9., q.z * 5.5));
            float g = clamp((f * 1.25 - (.62 * w1 + .38 * w2) * .85) * 1.5, 0., 1.); if (g <= 0.) continue;
            float k = .35 * g, r = exp(-k * st * 4.); c += vec3(1., .22 + .40 * g, .02 + .17 * g * g) * (g * 4.2 / k) * (1. - exp(-k * st)) * T; T *= r; if (T < .75 && front < 0.) front = s;
          }
          if (T > .995) discard; vec3 col = pow(aces(c), vec3(1. / 2.2)); float cover = clamp(max(1. - T, max(col.r, col.g) * .9), 0., 1.); o = vec4(col * cover, cover);
          vec4 h = M * vec4(d * front, 1.); gl_FragDepth = front < 0. ? z : min(z, h.z / h.w * .5 + .5);
        }""";
    private int program, field, noise, vao; private TextureTarget behind; private ByteBuffer up; private final Map<String, Integer> names = new HashMap<>();
    private int name(String n) { return names.computeIfAbsent(n, k -> GL20.glGetUniformLocation(program, k)); }

    @SubscribeEvent public void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER || nx == 0) return; boolean any = false; for (float v : f) if (v > .03f) { any = true; break; } if (!any) return;
        long t0 = System.nanoTime(); var main = Minecraft.getInstance().getMainRenderTarget(); if (program == 0) make();
        if (behind == null || behind.width != main.width || behind.height != main.height) { if (behind != null) behind.destroyBuffers(); behind = new TextureTarget(main.width, main.height, true, false); }
        behind.copyDepthFrom(main); main.bindWrite(true); Matrix4f m = new Matrix4f(e.getProjectionMatrix()).mul(e.getModelViewMatrix()); Vec3 cam = e.getCamera().getPosition();
        int size = nx * ny * nz * 4; if (up == null || up.capacity() < size) { if (up != null) MemoryUtil.memFree(up); up = MemoryUtil.memAlloc(size * 2); } up.clear(); up.asFloatBuffer().put(f); up.limit(size);
        GlStateManager._glUseProgram(program); GlStateManager._glBindVertexArray(vao); GlStateManager._activeTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL12.GL_TEXTURE_3D, field);
        for (int k : new int[]{GL11.GL_UNPACK_ROW_LENGTH, GL11.GL_UNPACK_SKIP_ROWS, GL11.GL_UNPACK_SKIP_PIXELS, GL12.GL_UNPACK_IMAGE_HEIGHT, GL12.GL_UNPACK_SKIP_IMAGES}) GlStateManager._pixelStore(k, 0); GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R16F, nx, nz, ny, 0, GL11.GL_RED, GL11.GL_FLOAT, up);
        GlStateManager._activeTexture(GL13.GL_TEXTURE1); GL11.glBindTexture(GL12.GL_TEXTURE_3D, noise); GlStateManager._activeTexture(GL13.GL_TEXTURE2); GlStateManager._bindTexture(behind.getDepthTextureId());
        GL20.glUniform1i(name("F"), 0); GL20.glUniform1i(name("N"), 1); GL20.glUniform1i(name("D"), 2); GL20.glUniform1f(name("t"), (float) (time % 64)); GL20.glUniform3f(name("lo"), (float) (x0 - cam.x), (float) (y0 - cam.y), (float) (z0 - cam.z)); GL20.glUniform3f(name("size"), nx / 2f, ny / 2f, nz / 2f);
        GL20.glUniformMatrix4fv(name("M"), false, m.get(new float[16])); GL20.glUniformMatrix4fv(name("I"), false, new Matrix4f(m).invert().get(new float[16]));
        GlStateManager._enableBlend(); GlStateManager._blendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE); GlStateManager._enableDepthTest(); GlStateManager._depthFunc(GL11.GL_ALWAYS); GlStateManager._depthMask(true); GlStateManager._disableCull();
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, 3);
        GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0); GlStateManager._activeTexture(GL13.GL_TEXTURE1); GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0); GlStateManager._activeTexture(GL13.GL_TEXTURE0); GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
        GlStateManager._depthFunc(GL11.GL_LEQUAL); GlStateManager._disableBlend(); com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc(); GlStateManager._enableCull(); GlStateManager._glUseProgram(0); GlStateManager._glBindVertexArray(0); com.mojang.blaze3d.vertex.BufferUploader.invalidate(); passMs = (System.nanoTime() - t0) / 1e6;
    }
    private void make() {
        program = GL20.glCreateProgram();
        for (int k = 0; k < 2; k++) {
            int s = GL20.glCreateShader(k == 0 ? GL20.GL_VERTEX_SHADER : GL20.GL_FRAGMENT_SHADER); GL20.glShaderSource(s, k == 0 ? "#version 330\nvoid main(){vec2 p=vec2(gl_VertexID==1?3.:-1.,gl_VertexID==2?3.:-1.);gl_Position=vec4(p,0.,1.);}" : CODE.replace("q / size", "vec3(q.x, q.z, q.y) / size.xzy")); GL20.glCompileShader(s);
            if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == 0) throw new IllegalStateException(GL20.glGetShaderInfoLog(s)); GL20.glAttachShader(program, s);
        }
        GL20.glLinkProgram(program); if (GL20.glGetProgrami(program, GL20.GL_LINK_STATUS) == 0) throw new IllegalStateException(GL20.glGetProgramInfoLog(program)); vao = GL30.glGenVertexArrays(); field = GL11.glGenTextures(); noise = GL11.glGenTextures(); GlStateManager._activeTexture(GL13.GL_TEXTURE0);
        for (int x : new int[]{field, noise}) { GL11.glBindTexture(GL12.GL_TEXTURE_3D, x); GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR); GL11.glTexParameteri(GL12.GL_TEXTURE_3D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR); for (int w : new int[]{GL11.GL_TEXTURE_WRAP_S, GL11.GL_TEXTURE_WRAP_T, GL12.GL_TEXTURE_WRAP_R}) GL11.glTexParameteri(GL12.GL_TEXTURE_3D, w, x == noise ? GL11.GL_REPEAT : GL12.GL_CLAMP_TO_EDGE); }
        ByteBuffer b = MemoryUtil.memAlloc(32 * 32 * 32); Random r = new Random(9); for (int i = 0; i < b.capacity(); i++) b.put(i, (byte) r.nextInt(256)); GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 1);
        GL12.glTexImage3D(GL12.GL_TEXTURE_3D, 0, GL30.GL_R8, 32, 32, 32, 0, GL11.GL_RED, GL11.GL_UNSIGNED_BYTE, b); MemoryUtil.memFree(b); GL11.glBindTexture(GL12.GL_TEXTURE_3D, 0);
    }
}
