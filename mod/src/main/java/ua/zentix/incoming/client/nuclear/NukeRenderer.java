package ua.zentix.incoming.client.nuclear;

import ua.zentix.base.api.BlackBody;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.far.FarSprites;
import ua.zentix.incoming.client.far.FarView;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.client.fx.layer.FxLights;
import ua.zentix.incoming.client.matter.Detonated;
import ua.zentix.scene.view.FxViews;
import ua.zentix.incoming.client.render.FarDraw;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Nuclear strike visuals in the world (DESIGN-nuke §6): amber sky and black rain use their own
 * pass; the fireball, mushroom and water column ({@link NukeBall}), dust wall ({@link BlastWall}) and rings of mist ({@link NukeRings}) are
 * volumes in the effects layer pall pass; light around the ball uses particle lighting and glare with veiling light there ({@link #fireballs}).
 * <p>
 * The far clipping plane in 1.21.1 is 4 × render distance, while a 15 kt mushroom is 10 km tall. Everything
 * beyond {@code 0.97·far} is moved to that distance along the same ray and scaled down by the same factor (angular
 * size is preserved). Everything is drawn after the world ({@code AFTER_LEVEL}), with depth testing but no depth writes: closer terrain
 * and clouds occlude the mushroom, the sky does not. Under Iris shaders only this stage is visible: the shader pack runs everything drawn
 * earlier through its own passes — fog at the render distance consumes the entire mushroom. Vanilla fog
 * also has no effect — own haze based on true distance.
 */
public final class NukeRenderer {
    private static final ResourceLocation RAIN = Incoming.id("textures/nuke/rain.png");
    /** Frame ball light ({@link BlackBody#light}), the same as the picture shows it, glare parameters ({@link Sight#light}). */
    private static final double[] BALL = new double[4], PICTURE = new double[4], GLARE = new double[5];

    /** Analytic circular glow ({@code nuke_flare}): flash afterimage. */
    @Nullable
    static ShaderInstance flare;

    private NukeRenderer() {}

    /** Mod bus: glow shader (also on resource reload). */
    public static void registerShaders(RegisterShadersEvent e) {
        try {
            e.registerShader(new ua.zentix.scene.view.OwnShader(e.getResourceProvider(), Incoming.id("nuke_flare"), DefaultVertexFormat.POSITION_TEX_COLOR, ua.zentix.incoming.client.fx.layer.LayerUnits.ALL), s -> flare = s);
        } catch (IOException ex) {
            flare = null;
            Incoming.LOG.error("Nuclear glow shader failed to load: no flash afterimage", ex);
        }
    }

    /** Analytic glow, additive light; false if the shader is absent (do not draw). */
    static boolean setupFlare() {
        ShaderInstance s = flare;
        if (s == null) return false;
        // what hides the afterimage (NukeFlash) hides nothing here
        s.safeGetUniform("NukeSeenOn").set(0f); s.safeGetUniform("MatterFrontOn").set(0f);
        RenderSystem.setShader(() -> s);
        FarDraw.blend(true);
        return true;
    }

    public static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || ClientNuclear.isEmpty()) return;
        if (FxViews.secondary(e.getCamera())) return;
        if (ClientNuclear.DIAG) ClientNuclear.traceFrame(e.getPartialTick().getGameTimeDeltaPartialTick(false));
        renderView(e);
    }

    /** Called inside a secondary scope with that invocation's captured matrices. */
    public static void renderView(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float far = mc.gameRenderer.getDepthFar() * 0.97f;

        Vec3 eye = FarDraw.eye(e);
        FarDraw.begin(e, eye);
        try {
            drawSkyGlow(eye, partial, far);
            if (!ClientNuclear.approaches().supported()) drawReentry(level, e.getCamera(), eye, partial, far);
        } finally {
            FarDraw.end();
        }
    }

    /** Black rain after the effects layer: drops right at the camera are closer than any smoke. */
    public static void renderRain(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL || NukeSky.blackRain() <= 0) return;
        if (FxViews.secondary(e.getCamera())) return;
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 eye = FarDraw.eye(e);
        FarDraw.begin(e, eye);
        try {
            drawBlackRain(level, eye, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        } finally {
            FarDraw.end();
        }
    }

    /** Secondary rain samples the camera's location before its scope is restored. */
    public static void renderRainView(RenderLevelStageEvent e) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        Vec3 eye = FarDraw.eye(e);
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float rain = NukeSky.viewRain(eye, partial);
        if (rain <= 0) return;
        FarDraw.begin(e, eye);
        try {
            drawBlackRain(level, eye, partial, rain);
        } finally {
            FarDraw.end();
        }
    }

    // ---------------------------------------------------------------- fireball

    /**
     * Light around the fireball and cap (DESIGN-nuke, step M2) — the mushroom volume draws their body ({@link NukeBall}): the ball
     * lights frame particles and trails ({@link FxLights}: dust and smoke near the ball), and produces glare and veiling light in the eye
     * ({@link FarSprites#eyeLight}), with body visibility probes (occlusion by terrain and buildings, with Distant Horizons LOD,
     * pall and dust wall, other mushrooms' caps and stems). Brightness is a black body at the cap's
     * visible outer temperature ({@link FlashLight#source}): while still a ball, it is brighter than the daytime sky for
     * seconds, longer at night (the eye adapts to darkness, {@link Sight#adapted}); the rolled cap's outside mixes
     * with air and fades. Air haze uses true distance (in model meters). The on-screen ball uses exposure set for
     * fire ({@link NukeExposure}): glare and veiling light do not exceed it there ({@link NukeExposure#capShown}); their sizes
     * follow the brightness seen by the frame: with ball exposure and frame overexposure during the flash
     * ({@link NukeFlash#overexposure}) — half-frame glare during the flash; once the frame catches up, a halo around the ball edge.
     */
    public static void fireballs(FarView view, FarSprites out, FxLights lights) {
        List<ClientNuclear.Active> all = ClientNuclear.detonations();
        if (all.isEmpty()) return;
        Vec3 cam = view.camera();
        for (ClientNuclear.Active a : all) {
            NukeBall.Now now = NukeBall.now(a, view.partial());
            if (now == null) continue;
            Detonation d = a.d;
            MushroomModel.Shape s = now.shape();
            FlashLight.source(s, d.yieldKt(), d.surface(), BALL);
            double adapt = NukeLight.bodyExposure(), exposure = NukeLight.exposure(), surface = BALL[3] * exposure;
            // the ball as it stands on the picture ({@link NukeBall#shown}), its glare is of it: on film of Grable a wide white halo stays round it to about 5 s; as it rolls up, more and more of its skin alone
            BlackBody.light(NukeBall.shown(s, d.yieldKt(), d.surface()), PICTURE); double left = 1 - MushroomModel.rollUp(s.t(), d.yieldKt(), d.surface());
            for (int c = 0; c < 4; c++) PICTURE[c] = BALL[c] + (PICTURE[c] - BALL[c]) * left;
            if (PICTURE[3] * exposure < 1e-3) continue;
            double dx = now.centre().x - cam.x, dy = now.centre().y - cam.y, dz = now.centre().z - cam.z, r = d.blocks(s.capR());
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            // color: particle light is linear per unit brightness; glare and veiling light use screen color, with the brightest channel at 1
            double[] world = now.light();
            double bright = Math.max(world[3], 1e-12); float lr = (float) (world[0] / bright), lg = (float) (world[1] / bright), lb = (float) (world[2] / bright);
            double top = Math.max(PICTURE[0], Math.max(PICTURE[1], PICTURE[2]));
            float cr = (float) Math.pow(PICTURE[0] / top, 1 / 2.2), cg = (float) Math.pow(PICTURE[1] / top, 1 / 2.2), cb = (float) Math.pow(PICTURE[2] / top, 1 / 2.2);
            double air = NukeBall.air(d, cam, view.range()).transmittance(d.metres(dist), d.metres(dy)), seen = PICTURE[3] * exposure * air;
            // ball fire on screen (fraction of white), with fire exposure: glare and veiling light do not exceed it
            double shown = NukeExposure.capShown(PICTURE[0] * adapt * air, PICTURE[1] * adapt * air, PICTURE[2] * adapt * air, adapt) * NukeLight.rise(a, view.partial());
            // the ball's light on layer particles and smoke at the frame's one exposure, as on the world and the pall; in a mine none comes to them
            double framed = world[3] * NukeLight.frameExposure() * NukeLight.rise(a, view.partial()) * NukeLight.reached();
            // with the flash off as the engine's smoke has it (Detonated.wide): no brighter than the ceiling, of a ball so much wider
            double most = NukeLight.ceiling(a.seconds(view.partial()) * d.scale()), over = most > 0 ? Math.max(1, framed * Math.max(lr, Math.max(lg, lb)) / (Detonated.FAR * most)) : 1;
            if (world[3] * exposure >= 1e-3) lights.add(dx, dy, dz, r * Math.sqrt(over), framed / over, Math.min(1, Math.pow(framed / over, 1 / 2.2)), lr, lg, lb);
            // glare follows how the frame sees the surface: with ball exposure set by it through the air (fx_nuke_ball), and overexposure
            double body = PICTURE[3] * adapt * air;
            double exposed = body * NukeExposure.gain(body, adapt) * (FxViews.secondary() ? 1 : NukeFlash.overexposure(a, view.partial())) + NukeExposure.halo(PICTURE[3]);
            // by day the pall composite draws the eye's veil (flashVeil, scaled by the Flash setting itself); this quad keeps
            // the glare and the night veil: the handoff follows the sky alone, so a lower setting never sums the two
            if (NukeLight.camera(a).seen() && seen > Sight.THRESHOLD)
                out.eyeLight(dx, dy, dz, r, exposed, view.pixel(), cr, cg, cb, shown, 1 - NukeLight.daySky(), GLARE);
        }
    }

    // ---------------------------------------------------------------- sky

    /**
     * Amber sky after the flash ({@link NukeSky#amber}): a dome near the far plane — closer world geometry occludes it,
     * so only the sky is colored, most strongly toward the detonation.
     */
    private static void drawSkyGlow(Vec3 cam, float partial, float far) {
        for (ClientNuclear.Active a : ClientNuclear.detonations()) {
            float amber = NukeSky.amber(a, cam, partial);
            if (amber <= 0.004f) continue;
            Vector3f dir = a.d.burst().subtract(cam).normalize().toVector3f();
            // the eye in the very place of the burst
            if (dir.equals(0, 0, 0)) dir.y = 1;
            if (dome == null) dome = dome();
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            RenderSystem.setShaderColor(1, 1, 1, amber * DOME_MOST);
            FarDraw.blend(false);
            dome.bind();
            dome.drawWithShader(new Matrix4f(RenderSystem.getModelViewMatrix()).rotate(new Quaternionf().rotationTo(0, 1, 0, dir.x, dir.y, dir.z)).scale(far), RenderSystem.getProjectionMatrix(), RenderSystem.getShader());
            VertexBuffer.unbind();
            RenderSystem.setShaderColor(1, 1, 1, 1);
        }
    }

    /** Share of the amber the dome has right toward the detonation, its most. */
    private static final float DOME_MOST = 0.7f;
    /** The dome on the card, kept for good: a unit sphere, its glow strongest straight up, turned to the detonation as it is drawn. */
    @Nullable
    private static VertexBuffer dome;

    private static VertexBuffer dome() {
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (Vector3f v : icosphere(3)) {
            float toward = Math.max(0, v.y);
            b.addVertex(v.x, v.y, v.z).setColor(1f, 0.55f, 0.22f, (0.2f + 0.5f * toward * toward * toward) / DOME_MOST);
        }
        VertexBuffer made = new VertexBuffer(VertexBuffer.Usage.STATIC);
        made.bind();
        made.upload(b.buildOrThrow());
        return made;
    }

    /** A unit sphere of triangles: an icosahedron, each triangle parted in four so many times. */
    private static List<Vector3f> icosphere(int parted) {
        float p = (1 + Mth.sqrt(5)) / 2;
        float[][] v = {{-1, p, 0}, {1, p, 0}, {-1, -p, 0}, {1, -p, 0}, {0, -1, p}, {0, 1, p}, {0, -1, -p}, {0, 1, -p},
                {p, 0, -1}, {p, 0, 1}, {-p, 0, -1}, {-p, 0, 1}};
        int[][] f = {{0, 11, 5}, {0, 5, 1}, {0, 1, 7}, {0, 7, 10}, {0, 10, 11}, {1, 5, 9}, {5, 11, 4}, {11, 10, 2}, {10, 7, 6},
                {7, 1, 8}, {3, 9, 4}, {3, 4, 2}, {3, 2, 6}, {3, 6, 8}, {3, 8, 9}, {4, 9, 5}, {2, 4, 11}, {6, 2, 10}, {8, 6, 7}, {9, 8, 1}};
        List<Vector3f> tris = new ArrayList<>();
        for (int[] t : f) for (int k : t) tris.add(new Vector3f(v[k]).normalize());
        for (int s = 0; s < parted; s++) {
            List<Vector3f> next = new ArrayList<>(tris.size() * 4);
            for (int i = 0; i < tris.size(); i += 3) {
                Vector3f a = tris.get(i), b = tris.get(i + 1), c = tris.get(i + 2);
                Vector3f ab = new Vector3f(a).add(b).normalize(), bc = new Vector3f(b).add(c).normalize(), ca = new Vector3f(c).add(a).normalize();
                next.addAll(List.of(a, ab, ca, b, bc, ab, c, ca, bc, ab, bc, ca));
            }
            tris = next;
        }
        return tris;
    }

    // ---------------------------------------------------------------- warhead reentry

    /** Legacy recordings without authoritative approach packets: last 3 s before detonation, a glowing streak with a star-shaped head descending toward the target. */
    private static void drawReentry(ClientLevel level, Camera camera, Vec3 cam, float partial, float far) {
        double now = TickTime.at(level.getGameTime(), partial);
        for (S2C.NukeWarning w : ClientNuclear.warnings()) {
            double left = w.detonateTime() - now;
            if (left < 0 || left > 60) continue;
            Vec3 end = w.target().add(0, w.airBurst() ? w.burstHeight() : 0, 0);
            Vec3 dir = reentryDirection(w);
            double f = left / 60; // 1 → 0
            // Historical graphic: 60 km in 3 seconds (not physical). Kept only for old recordings.
            double path = 60_000 * w.scale();
            Vec3 head = end.add(dir.scale(-path * f));
            Vec3 tail = head.add(dir.scale(-Math.min(path * 0.25, path * (1 - f) + 2000 * w.scale())));
            if (!setupFlare()) return;
            Vector3f l = camera.getLeftVector(), up = camera.getUpVector();
            BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            int steps = 24;
            for (int i = 0; i <= steps; i++) {
                Vec3 p = head.lerp(tail, i / (double) steps).subtract(cam);
                double dist = p.length();
                double k = dist > far ? far / dist : 1;
                // angular size: star-shaped head ~2°, tapering tail; incandescent plasma from white to orange
                float size = (float) (dist * k * (i == 0 ? 0.035 : 0.012 * (1 - 0.7 * i / (double) steps)));
                float a = (float) (i == 0 ? 1 : 0.8 * (1 - i / (double) steps));
                FarDraw.billboard(b, l, up, (float) (p.x * k), (float) (p.y * k), (float) (p.z * k), size, 0, 0, 0, 1, 1, 1f, 0.9f - 0.4f * i / steps, 0.7f - 0.5f * i / steps, a);
            }
            FarDraw.draw(b);
        }
    }

    /** Reentry direction: from the launch side, at a steep angle (~70° to the horizon). */
    static Vec3 reentryDirection(S2C.NukeWarning w) {
        Vec3 h = w.target().subtract(w.launchPos());
        Vec3 flat = new Vec3(h.x, 0, h.z);
        flat = flat.lengthSqr() < 1 ? new Vec3(1, 0, 0) : flat.normalize();
        return flat.scale(0.34).add(0, -0.94, 0).normalize();
    }

    // ---------------------------------------------------------------- black rain

    /**
     * Strips nearer than the first distance, blocks, are not drawn; from the second they have their full strength: a drop is a texel wide, a 64th of a block, so beside the eye
     * its streak was a grey bar across the frame.
     */
    private static final double RAIN_FROM = 1, RAIN_WHOLE = 4;

    /** Dark heavy drops around the player in the fallout plume: like vanilla rain, but separate and local. */
    private static void drawBlackRain(ClientLevel level, Vec3 cam, float partial) {
        drawBlackRain(level, cam, partial, NukeSky.blackRain());
    }

    private static void drawBlackRain(ClientLevel level, Vec3 cam, float partial, float k) {
        if (k <= 0) return;
        int cx = Mth.floor(cam.x), cz = Mth.floor(cam.z);
        int radius = 10;
        float time = (level.getGameTime() % 100_000) + partial;
        FarDraw.setup(RAIN, false);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        for (int x = cx - radius; x <= cx + radius; x++) {
            for (int z = cz - radius; z <= cz + radius; z++) {
                double ddx = x + 0.5 - cam.x, ddz = z + 0.5 - cam.z;
                double hd = Math.sqrt(ddx * ddx + ddz * ddz);
                if (hd > radius || hd < RAIN_FROM) continue;
                int ground = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                float top = (float) Math.max(ground, cam.y + 12), bottom = (float) Math.max(ground, cam.y - 6);
                if (top <= bottom) continue;
                long seed = BlockPos.asLong(x, 0, z) * 3129871L;
                float off = (seed & 0xFF) / 255f;
                // one block wide, facing the camera, like vanilla rain; the texture has many thin drops
                float nx = (float) (-ddz / Math.max(hd, 0.01)) * 0.5f, nz = (float) (ddx / Math.max(hd, 0.01)) * 0.5f;
                float px = (float) ddx, pz = (float) ddz;
                float v0 = -(time * 0.045f + off * 7), v1 = v0 + (top - bottom) / 8;
                float a = (float) (0.55 * k * (1 - hd / (radius + 1)) * Mth.smoothstep(Mth.clamp((hd - RAIN_FROM) / (RAIN_WHOLE - RAIN_FROM), 0, 1)));
                float y0 = (float) (bottom - cam.y), y1 = (float) (top - cam.y);
                b.addVertex(px - nx, y1, pz - nz).setUv(0, v0).setColor(0.12f, 0.11f, 0.10f, a);
                b.addVertex(px + nx, y1, pz + nz).setUv(1, v0).setColor(0.12f, 0.11f, 0.10f, a);
                b.addVertex(px + nx, y0, pz + nz).setUv(1, v1).setColor(0.12f, 0.11f, 0.10f, a);
                b.addVertex(px - nx, y0, pz - nz).setUv(0, v1).setColor(0.12f, 0.11f, 0.10f, a);
            }
        }
        FarDraw.draw(b);
    }
}
