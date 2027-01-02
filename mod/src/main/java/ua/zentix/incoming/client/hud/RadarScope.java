package ua.zentix.incoming.client.hud;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.client.TickTime;
import ua.zentix.incoming.client.cam.ProjectileCamera;
import ua.zentix.incoming.client.map.MapSymbols;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.net.S2C;
import ua.zentix.incoming.registry.ModItems;
import ua.zentix.incoming.strike.WeaponType;

/**
 * SAM radar at top right, for friendlies near the SAM ({@link S2C.RadarScope}, once per radar sweep): north-up circle of
 * its range with the circle it fires within, the moving sweep and what it sees: hostiles red (yellow if pursued by a
 * missile), friendlies blue; below, the missiles left and the hostiles. Packets from two SAMs show the nearer one.
 * No packets for {@link #STALE} ticks (moved away, SAM broken or unloaded) and it is gone.
 */
public final class RadarScope {
    static {
        LeftWorld.session(RadarScope::reset);
    }

    /** No scope after this many ticks without a packet. */
    static final int STALE = 40;
    private static final int RADIUS = 38, W = 91, H = 105;
    private static final int LINE = 0xFF8E9195, DIM = 0xFF5C5F63;
    /** Sweep makes one turn in this many ticks. */
    private static final float SWEEP = 40;

    @Nullable
    private static S2C.RadarScope scope;
    private static long received, ticks;

    private RadarScope() {}

    /** Radar packet: a SAM farther away than the currently displayed one does not replace it. */
    public static void received(S2C.RadarScope p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 me = mc.player.position();
        if (scope != null && ticks - received < STALE && p.radar().distanceToSqr(me) > scope.radar().distanceToSqr(me) + 1) return;
        scope = p;
        received = ticks;
    }

    /** Once per client tick (unpaused). */
    public static void tick() {
        ticks++;
        if (scope != null && ticks - received > STALE) scope = null;
    }

    public static void reset() {
        scope = null;
    }

    public static void render(GuiGraphics g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        S2C.RadarScope s = scope;
        if (s == null || mc.options.hideGui || mc.level == null || !IncomingConfig.CLIENT.hud.get() || ProjectileCamera.isActive()) return;
        int x = g.guiWidth() - Ui.MARGIN - W, y = top(g, mc);
        Ui.panel(g, x, y, W, H);
        g.fill(x + 4, y + 4, x + W - 4, y + H - 19, 0xFF232426);
        int cx = x + W / 2, cy = y + 4 + (H - 23) / 2;
        float scale = (float) RADIUS / Math.max(1, s.range());
        sweep(g, cx + 0.5f, cy + 0.5f, (float) (TickTime.at(ticks, delta.getGameTimeDeltaPartialTick(false)) / SWEEP % 1));
        HudDraw.circle(g, cx + 0.5f, cy + 0.5f, s.engageRange() * scale, 1, DIM);
        HudDraw.circle(g, cx + 0.5f, cy + 0.5f, RADIUS, 1, LINE);
        g.fill(cx - 1, cy - 1, cx + 1, cy + 1, Ui.WHITE);
        int hostile = 0;
        for (S2C.Blip b : s.blips()) {
            boolean foe = b.is(S2C.Blip.HOSTILE);
            if (foe) hostile++;
            MapSymbols.square(g, Math.round(cx + b.dx() * scale), Math.round(cy + b.dz() * scale), size(b.weapon()), !foe ? Ui.BLUE : b.is(S2C.Blip.ENGAGED) ? Ui.YELLOW : Ui.RED);
        }
        Font font = mc.font;
        g.renderItem(new ItemStack(ModItems.INTERCEPTOR.get()), x + 4, y + H - 19);
        g.drawString(font, Component.literal(Integer.toString(s.ready() + s.stock())), x + 21, y + H - 14, s.ready() + s.stock() > 0 ? Ui.WHITE : Ui.RED);
        if (hostile > 0) {
            Component foes = Component.translatable("incoming.sam.hostiles", hostile);
            g.drawString(font, foes, x + W - 6 - font.width(foes), y + H - 14, Ui.RED);
        }
    }

    /** Below the game's effect icons, and below the boss bars where the screen is too narrow for both. */
    private static int top(GuiGraphics g, Minecraft mc) {
        int y = Ui.MARGIN;
        if (mc.player != null) {
            for (MobEffectInstance e : mc.player.getActiveEffects()) if (e.showIcon()) y = Math.max(y, e.getEffect().value().isBeneficial() ? 28 : 54);
        }
        return g.guiWidth() - Ui.MARGIN - W < g.guiWidth() / 2 + 91 + Ui.GAP ? Math.max(y, BossBars.bottom()) : y;
    }

    /** The beam at {@code turn} of a circle from north, with its fading trail. */
    private static void sweep(GuiGraphics g, float cx, float cy, float turn) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int steps = 24;
        for (int i = 0; i < steps; i++) {
            double to = Mth.TWO_PI * (turn - 0.2 * i / steps), from = Mth.TWO_PI * (turn - 0.2 * (i + 1) / steps);
            int alpha = 0x70 * (steps - i) / steps << 24, c = alpha | 0xC8CACD;
            b.addVertex(m, cx, cy, 0).setColor(c);
            // counterclockwise on screen: the other way round the triangles are culled
            b.addVertex(m, cx + (float) Math.sin(to) * RADIUS, cy - (float) Math.cos(to) * RADIUS, 0).setColor(c);
            b.addVertex(m, cx + (float) Math.sin(from) * RADIUS, cy - (float) Math.cos(from) * RADIUS, 0).setColor(c);
        }
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
    }

    /** Half-size of a mark, px, its edge included: the body's length; Lancet and Shahed small, missile and B-2 larger. */
    static int size(int weapon) {
        WeaponType[] all = WeaponType.values();
        return weapon < 0 || weapon >= all.length || all[weapon].spec().airframe().noseLength() < 2.5 ? 2 : 3;
    }
}
