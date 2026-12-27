package ua.zentix.incoming.client.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.Keys;
import ua.zentix.incoming.client.aim.Designator;
import ua.zentix.incoming.client.cam.ProjectileCamera;
import ua.zentix.incoming.client.render.ScreenProjection;
import ua.zentix.incoming.client.screen.MapScreen;
import ua.zentix.incoming.client.ui.KeyHints;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.entity.FlightPhase;

import java.util.ArrayList;
import java.util.List;

/**
 * Own projectiles in flight for their launcher: {@link FlightList} in the upper left corner and corner frames in the world
 * around each projectile and what it flies at. Server knows the ETA (detour route and flight outside the loaded world);
 * client only counts it down between packets.
 */
public final class StrikesHud {
    private static final String CAMERA_HINT = "camera";
    private static final int CAMERA_TIMES = 3;
    /** Ticks the present flights have been on the screen: the hint counts as seen after two seconds. */
    private static int seen;

    private StrikesHud() {}

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui || mc.level == null || mc.player == null || !IncomingConfig.CLIENT.hud.get() || ProjectileCamera.isActive()) return;
        List<FlightList.Kind> kinds = FlightList.kinds();
        List<ClientFlights.Tracked> flights = ClientFlights.all();
        if (!flights.isEmpty()) markers(g, mc.font, flights, delta.getGameTimeDeltaPartialTick(false));
        // the map lists them itself, with what can be done about them
        if (kinds.isEmpty() || mc.screen instanceof MapScreen) return;
        boolean narrow = Ui.MARGIN + FlightList.WIDTH + Ui.GAP > g.guiWidth() / 2 - 91;
        FlightList.draw(g, kinds, Ui.MARGIN, narrow ? Math.max(Ui.MARGIN, BossBars.bottom()) : Ui.MARGIN, FlightList.WIDTH);
        if (!flights.isEmpty() && !Designator.isScoping() && mc.screen == null && FirstUseHints.offers(CAMERA_HINT, CAMERA_TIMES)) KeyHints.draw(g, KeyHints.Hint.of(Keys.CAMERA, "incoming.hud.camera"));
    }

    /** Client tick: counts how long the camera's key has been offered. */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (ClientFlights.all().isEmpty() || ProjectileCamera.isActive()) seen = 0;
        else if (mc.screen == null && !Designator.isScoping() && ++seen == 40 && FirstUseHints.offers(CAMERA_HINT, CAMERA_TIMES)) FirstUseHints.offered(CAMERA_HINT, CAMERA_TIMES);
    }

    /** Target label: who or what, "target lost" if gone. Null for a point. */
    @Nullable
    static Component targetText(ClientFlights.Tracked f) {
        return f.targetLost() ? Component.translatable("incoming.hud.target_lost") : f.targetLabel();
    }

    public static String clock(double seconds) {
        return Countdown.clock(seconds);
    }

    /**
     * Corner frames sized by the body's angular size in this frame (frame matrix, including zoom): yellow around the
     * projectile where the client draws it, red around its target, grey if that is lost, with its name below. Zoom scales
     * a frame exactly with the body; the smallest one ({@link #MIN_FRAME}) and the words stay in GUI pixels, clear of it.
     * A visible target entity uses its smoothed position (the server's point every 5 ticks lags); a point, a block around
     * it. Targets within 4 blocks share one frame. Nothing drawn behind the viewer.
     */
    private static void markers(GuiGraphics g, Font font, List<ClientFlights.Tracked> flights, float pt) {
        int w = g.guiWidth(), h = g.guiHeight();
        List<Target> targets = new ArrayList<>();
        for (ClientFlights.Tracked f : flights) {
            if (f.phase() == FlightPhase.READY) continue;
            AABB box = targetBox(f, pt);
            Vec3 at = box.getCenter();
            if (targets.stream().noneMatch(t -> t.lost == f.targetLost() && t.box.getCenter().distanceToSqr(at) < 16)) targets.add(new Target(box, f.targetLost(), targetText(f)));
            Vec3 body = f.position(pt);
            corners(g, frameOf(ScreenProjection.rect(body, 0.5 * f.bodySize()), body, w, h), w, h, Ui.YELLOW);
        }
        for (Target t : targets) {
            float[] fr = frameOf(ScreenProjection.rect(t.box), t.box.getCenter(), w, h);
            if (!corners(g, fr, w, h, t.lost ? Ui.DIM : Ui.RED) || t.name == null) continue;
            g.drawString(font, t.name, Math.round(0.5f * (fr[0] + fr[2])) - font.width(t.name) / 2, labelBelow(fr), t.lost ? Ui.DIM : Ui.WHITE);
        }
    }

    /** Frame around {@code r}; around the point {@code at} when a corner of the box is behind the eye; null behind the viewer. */
    @Nullable
    public static float[] frameOf(@Nullable float[] r, Vec3 at, int w, int h) {
        if (r == null) r = point(ScreenProjection.project(at));
        return r == null ? null : frame(r, w, h);
    }

    /** Whether the frame is on the screen, and drawn. */
    public static boolean corners(GuiGraphics g, @Nullable float[] fr, int w, int h, int color) {
        if (fr == null || !onScreen(fr, w, h)) return false;
        HudDraw.corners(g, Math.round(fr[0]), Math.round(fr[1]), Math.round(fr[2]), Math.round(fr[3]), color);
        return true;
    }

    private record Target(AABB box, boolean lost, @Nullable Component name) {}

    /** Minimum on-screen frame, GUI pixels: distant target is smaller than a pixel, but its frame must remain visible. */
    static final int MIN_FRAME = 7;
    /** Gap between a frame and its words, GUI pixels. */
    static final int LABEL_GAP = 3;

    /**
     * Body frame in GUI pixels of width {@code w} and height {@code h}, from screen-fraction rectangle {@code r}
     * ({@link ScreenProjection#rect}): actual body angular size, at least {@link #MIN_FRAME} around its centre.
     */
    static float[] frame(float[] r, int w, int h) {
        float x0 = r[0] * w, y0 = r[1] * h, x1 = r[2] * w, y1 = r[3] * h;
        float cx = 0.5f * (x0 + x1), cy = 0.5f * (y0 + y1), half = 0.5f * MIN_FRAME;
        return new float[]{Math.min(x0, cx - half), Math.min(y0, cy - half), Math.max(x1, cx + half), Math.max(y1, cy + half)};
    }

    /** Label line below frame {@code fr} (target). */
    public static int labelBelow(float[] fr) {
        return (int) Math.ceil(fr[3]) + LABEL_GAP;
    }

    /** On-screen point (fractions): zero-size rectangle, expanded by {@link #frame} to the minimum frame. */
    @Nullable
    private static float[] point(@Nullable float[] c) {
        return c == null ? null : new float[]{c[0], c[1], c[0], c[1]};
    }

    private static boolean onScreen(float[] fr, int w, int h) {
        return fr[2] > 0 && fr[0] < w && fr[3] > 0 && fr[1] < h;
    }

    /**
     * Target box in the world at partial tick {@code pt}: visible entity uses its box at its smoothed position;
     * otherwise a block around the target point.
     */
    public static AABB targetBox(ClientFlights.Tracked f, float pt) {
        net.minecraft.world.entity.Entity e = f.targetEntity();
        if (e != null) return e.getBoundingBox().move(e.getPosition(pt).subtract(e.position()));
        return AABB.ofSize(f.target(), 1, 1, 1);
    }
}
