package ua.zentix.incoming.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.nuclear.model.FalloutModel;

import java.util.concurrent.CompletableFuture;

/**
 * Fallout on the map as weather maps draw danger: filled bands by what staying outside does. Red: a deadly dose within an
 * hour from the time the dust lies there (or from now, once it does), orange: within a day, yellow: sickness within a day.
 * Only a ground burst's plume; black rain after a city's fires is not foretold.
 * <p>
 * The bands are a picture in world cells of a half to one interface pixel, computed off the render thread for the view with a
 * margin; until a new one is ready the last stays where it belongs.
 */
public final class FalloutLayer {
    /** Dose, gray, in the open: half of people die of 4 to 6 without care; sickness starts at about 1 (Glasstone 12.108). */
    public static final double DEADLY = 6, SICK = 1;
    private static final double GY_PER_R = 0.01;
    public static final int RED = 0xFFE8261C, ORANGE = 0xFFFF9A1F, YELLOW = 0xFFFFE34D;
    private static final int[] COLOR = {0, YELLOW, ORANGE, RED};
    private static final int[] FILL = {0, 0x73, 0xA5, 0xC3};
    /** View margin computed around the screen, share of its size. */
    private static final double MARGIN = 0.25;
    /** A burst's trace is computed again every this many client ticks: the front moves on, the dust decays. */
    private static final int REFRESH = 40;

    /** What a picture shows: any change means a new one. {@code step} — {@link #REFRESH} periods of a live trace. */
    private record Key(Object source, double cell, long step) {}

    private record Picture(Key key, double x, double z, int w, int h, int[] abgr) {
        boolean covers(double x0, double z0, double x1, double z1) {
            return x0 >= x && z0 >= z && x1 <= x + w * key.cell && z1 <= z + h * key.cell;
        }
    }

    private final ResourceLocation id;
    @Nullable
    private DynamicTexture texture;
    @Nullable
    private Picture shown;
    @Nullable
    private CompletableFuture<Picture> work;

    /** @param name tells layers apart: the forecast, each burst */
    public FalloutLayer(String name) {
        id = Incoming.id("map_fallout_" + name);
    }

    /** Band 0..3 at hourly rate {@code h1} (R/h an hour after the burst) for someone outside from ground age {@code from}, hours. */
    static int band(double h1, double from) {
        double hour = FalloutModel.groundDose(h1, from, from + 1) * GY_PER_R;
        if (hour >= DEADLY) return 3;
        double day = FalloutModel.groundDose(h1, from, from + 24) * GY_PER_R;
        return day >= DEADLY ? 2 : day >= SICK ? 1 : 0;
    }

    /**
     * Draws the trace of {@code d} in the rectangle.
     *
     * @param source what the trace depends on, for a forecast; the detonation itself for a burst
     * @param air    seconds since the burst on the air's clock; NaN for a forecast
     * @param ground the same on the ground's clock
     */
    public void draw(GuiGraphics g, MapProjection map, int left, int top, int right, int bottom, Detonation d, Object source, double air, double ground, long tick) {
        double cell = Math.pow(2, Mth.clamp(Math.floor(Math.log(1 / map.k()) / Math.log(2)), 0, 12));
        double x0 = map.worldX(left), x1 = map.worldX(right), z0 = map.worldZ(top), z1 = map.worldZ(bottom);
        boolean live = !Double.isNaN(air);
        Key want = new Key(source, cell, live ? tick / REFRESH : 0);
        if (work != null && work.isDone()) {
            if (!work.isCompletedExceptionally()) show(work.join());
            work = null;
        }
        boolean fresh = shown != null && shown.key.equals(want) && shown.covers(x0, z0, x1, z1);
        if (!fresh && work == null) {
            double mx = (x1 - x0) * MARGIN, mz = (z1 - z0) * MARGIN;
            double ox = Math.floor((x0 - mx) / cell) * cell, oz = Math.floor((z0 - mz) / cell) * cell;
            int w = (int) Math.ceil((x1 + mx - ox) / cell), h = (int) Math.ceil((z1 + mz - oz) / cell);
            work = CompletableFuture.supplyAsync(() -> compute(d, want, ox, oz, w, h, air, ground), Util.backgroundExecutor());
        }
        if (shown == null || !shown.key.source.equals(source)) return;
        double k = map.k() * shown.key.cell;
        g.flush();
        g.pose().pushPose();
        g.pose().translate(map.ox() + (shown.x - map.cx()) * map.k(), map.oy() + (shown.z - map.cz()) * map.k(), 0);
        g.pose().scale((float) k, (float) k, 1);
        RenderSystem.enableBlend();
        g.blit(id, 0, 0, 0, 0, shown.w, shown.h, shown.w, shown.h);
        g.pose().popPose();
    }

    private void show(Picture p) {
        if (texture == null || texture.getPixels() == null || texture.getPixels().getWidth() != p.w || texture.getPixels().getHeight() != p.h) {
            texture = new DynamicTexture(new NativeImage(p.w, p.h, false));
            Minecraft.getInstance().getTextureManager().register(id, texture);
        }
        NativeImage image = texture.getPixels();
        for (int i = 0, z = 0; z < p.h; z++) for (int x = 0; x < p.w; x++) image.setPixelRGBA(x, z, p.abgr[i++]);
        texture.upload();
        shown = p;
    }

    private static Picture compute(Detonation d, Key key, double ox, double oz, int w, int h, double air, double ground) {
        FalloutModel model = d.falloutModel();
        boolean live = !Double.isNaN(air);
        byte[] band = new byte[w * h];
        boolean[] landed = new boolean[w * h];
        for (int j = 0, i = 0; j < h; j++) {
            double z = d.metres(oz + (j + 0.5) * key.cell - d.burst().z);
            for (int n = 0; n < w; n++, i++) {
                double x = d.metres(ox + (n + 0.5) * key.cell - d.burst().x);
                double h1 = model.doseRateAtH1(x, z);
                // an hour at the freshest dust gives at most about twice the rate at one hour: nothing to see below this
                if (h1 < 1) continue;
                double arrival = model.arrivalHours(x, z);
                landed[i] = !live || air >= arrival * 3600;
                band[i] = (byte) band(h1, live && landed[i] ? Math.max(arrival, ground / 3600) : arrival);
            }
        }
        int[] out = new int[w * h];
        for (int j = 0, i = 0; j < h; j++) {
            for (int n = 0; n < w; n++, i++) {
                int b = band[i];
                if (b == 0) continue;
                boolean edge = false, front = false;
                for (int s = 0; s < 4; s++) {
                    int x = n + (s == 0 ? 1 : s == 1 ? -1 : 0), y = j + (s == 2 ? 1 : s == 3 ? -1 : 0);
                    if (x < 0 || y < 0 || x >= w || y >= h) continue;
                    int o = y * w + x;
                    edge |= band[o] < b;
                    front |= landed[i] && !landed[o] && band[o] > 0;
                }
                int c = front ? 0xFFFFFFFF : edge ? COLOR[b] : COLOR[b] & 0xFFFFFF | (landed[i] ? FILL[b] : FILL[b] / 3) << 24;
                out[i] = c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
            }
        }
        return new Picture(key, ox, oz, w, h, out);
    }

    /** Frees the picture (screen closed). */
    public void close() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(id);
        texture = null;
        shown = null;
    }
}
