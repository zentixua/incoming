package ua.zentix.incoming.client.aim;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import ua.zentix.incoming.Incoming;
import ua.zentix.incoming.client.Keys;
import ua.zentix.incoming.client.hud.FirstUseHints;
import ua.zentix.incoming.client.map.BurstPlan;
import ua.zentix.incoming.client.map.MapProjection;
import ua.zentix.incoming.client.map.MapSymbols;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.screen.NuclearHold;
import ua.zentix.incoming.client.screen.Order;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.nuclear.model.ImpactPreview;
import ua.zentix.incoming.strike.WeaponType;
import ua.zentix.incoming.target.TargetPicker;

import java.util.List;

/**
 * What the binoculars show over the world: the eyepiece, the point aimed at with its distance, the order in two lines over the
 * weapons, and for a nuclear one the hold's ring and a small map of what the burst would reach.
 */
final class ScopeHud {
    private static final ResourceLocation EYEPIECE = Incoming.id("textures/gui/eyepiece.png"),
            BAR = ResourceLocation.withDefaultNamespace("hud/hotbar"), PICKED = ResourceLocation.withDefaultNamespace("hud/hotbar_selection");
    /** The hint of the wheel and the keys: shown the first times the binoculars are raised. */
    private static final String KEYS_HINT = "scope";
    private static final int KEYS_TIMES = 5, INSET = 90;
    private static final BurstPlan PLAN = new BurstPlan("scope");

    private ScopeHud() {}

    static void close() {
        PLAN.close();
    }

    static void render(GuiGraphics g, @Nullable TargetPicker.Pick pick, int raised) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null) return;
        int w = g.guiWidth(), h = g.guiHeight(), cx = w / 2, cy = h / 2;
        eyepiece(g, w, h);
        Order order = new Order(true);
        Vec3 aim = pick == null ? null : pick.point();
        boolean nuclear = order.nuclear();
        double way = aim == null ? 0 : Math.hypot(aim.x - p.getX(), aim.z - p.getZ());
        if (nuclear) PLAN.set(order.loadout().nuke().yieldKt(), order.airBurst());
        double reach = nuclear ? PLAN.radius("glass") : order.loadout().spread() > 0 ? order.loadout().spread() + 10 : 0;

        cross(g, cx, cy);
        float hold = NuclearHold.progress();
        if (hold >= 0) ring(g, cx + 0.5f, cy + 0.5f, 18, 24, hold);
        if (aim != null) {
            boolean named = pick.entity() != null || pick.kind() == TargetPicker.Kind.AIRCRAFT, struck = way < reach;
            Component said = Ui.distance(pick.point().distanceTo(p.getEyePosition()));
            if (named) said = Component.translatable("incoming.map.named_distance", pick.label(), said);
            if (struck) said = Component.translatable("incoming.map.you_hit", said);
            Ui.label(g, said, cx, cy + (hold >= 0 ? 30 : 13), struck ? Ui.BAD : Ui.WHITE);
        }
        int bar = h - 22, words = bar - 22 - (p.hasInfiniteMaterials() || p.isSpectator() ? 0 : Math.max(mc.gui.leftHeight, mc.gui.rightHeight) - 22);
        order(g, mc.font, order, p, aim, cx, words);
        weapons(g, order.weapon(), cx, bar);
        if (nuclear && aim != null) inset(g, p, aim, order.seconds(p.position(), aim), h);
        if (FirstUseHints.offers(KEYS_HINT, KEYS_TIMES)) {
            keys(g, mc.font, order, w, h);
            if (raised == 40) FirstUseHints.offered(KEYS_HINT, KEYS_TIMES);
        }
    }

    /** Soft round edge, dark beyond it. */
    private static void eyepiece(GuiGraphics g, int w, int h) {
        int r = Math.round(h * 0.72f), x0 = w / 2 - r, x1 = w / 2 + r, y0 = h / 2 - r;
        RenderSystem.enableBlend();
        g.blit(EYEPIECE, x0, y0, 2 * r, 2 * r, 0, 0, 256, 256, 256, 256);
        g.fill(0, 0, x0, h, 0xB0080A0E);
        g.fill(x1, 0, w, h, 0xB0080A0E);
        RenderSystem.disableBlend();
    }

    private static void cross(GuiGraphics g, int cx, int cy) {
        g.fill(cx - 5, cy - 1, cx + 6, cy + 2, 0x90000000);
        g.fill(cx - 1, cy - 5, cx + 2, cy + 6, 0x90000000);
        g.fill(cx - 4, cy, cx + 5, cy + 1, Ui.WHITE);
        g.fill(cx, cy - 4, cx + 1, cy + 5, Ui.WHITE);
    }

    /** The hold: filled from the top clockwise. */
    private static void ring(GuiGraphics g, float cx, float cy, float r0, float r1, float share) {
        g.flush();
        Matrix4f m = g.pose().last().pose();
        RenderSystem.enableBlend();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        arc(b, m, cx, cy, r0 - 1, r1 + 1, 0, 1, 0xFF000000);
        arc(b, m, cx, cy, r0, r1, 0, 1, 0xFF4A4C4F);
        arc(b, m, cx, cy, r0, r1, 0, share, 0xFFE8402C);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.disableBlend();
    }

    private static void arc(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, float from, float to, int color) {
        int steps = Math.max(1, Math.round(64 * (to - from)));
        for (int i = 0; i < steps; i++) {
            double a = 2 * Math.PI * (from + (to - from) * i / steps), c = 2 * Math.PI * (from + (to - from) * (i + 1) / steps);
            float sa = (float) Math.sin(a), ca = (float) -Math.cos(a), sc = (float) Math.sin(c), cc = (float) -Math.cos(c);
            b.addVertex(m, cx + sa * r1, cy + ca * r1, 0).setColor(color);
            b.addVertex(m, cx + sa * r0, cy + ca * r0, 0).setColor(color);
            b.addVertex(m, cx + sc * r0, cy + cc * r0, 0).setColor(color);
            b.addVertex(m, cx + sc * r1, cy + cc * r1, 0).setColor(color);
        }
    }

    /** What will go, and when it is there; what stands in the way instead, in red. */
    private static void order(GuiGraphics g, Font font, Order order, LocalPlayer p, @Nullable Vec3 aim, int cx, int y) {
        int count = order.loadout().count();
        Component what = order.weapon().displayName();
        if (order.nuclear()) what = Component.translatable("incoming.scope.order", what, Component.translatable(order.airBurst() ? "incoming.scope.kt_air" : "incoming.scope.kt", order.loadout().nuke().yieldKt()));
        else if (order.pays()) what = Component.translatable("incoming.scope.order", what, Component.translatable("incoming.map.count", count, order.stock()));
        else if (count > 1) what = Component.translatable("incoming.scope.order", what, count);
        Ui.label(g, what, cx, y - 2, Ui.WHITE);
        Component problem = aim == null ? Component.translatable("incoming.target_not_found.aim") : order.problem(p.position(), aim);
        if (problem != null) {
            Ui.label(g, problem, cx, y + 8, Ui.BAD);
            return;
        }
        int linked = order.linked();
        Ui.label(g, linked > 0 ? Component.translatable("incoming.remote.assign", linked)
                : Component.translatable(order.nuclear() ? "incoming.scope.burst_in" : count > 1 ? "incoming.scope.arrive_many" : "incoming.scope.arrive_one",
                Ui.time(order.seconds(p.position(), aim))), cx, y + 8, Ui.DIM);
    }

    /** The game's own hotbar with the weapons in it. */
    private static void weapons(GuiGraphics g, WeaponType on, int cx, int y) {
        List<WeaponType> menu = WeaponType.menu();
        int w = menu.size() * 20 + 2, x = cx - w / 2;
        RenderSystem.enableBlend();
        g.blitSprite(BAR, 182, 22, 0, 0, x, y, w - 1, 22);
        g.blitSprite(BAR, 182, 22, 181, 0, x + w - 1, y, 1, 22);
        for (int i = 0; i < menu.size(); i++) {
            if (menu.get(i) == on) g.blitSprite(PICKED, x - 1 + i * 20, y - 1, 24, 23);
            g.renderItem(new ItemStack(menu.get(i).spec().munition().item().get()), x + 3 + i * 20, y + 3);
        }
        RenderSystem.disableBlend();
    }

    /** Small map with the burst in its middle: whether the player stands inside it is seen at once. */
    private static void inset(GuiGraphics g, LocalPlayer p, Vec3 aim, double seconds, int h) {
        int x = Ui.MARGIN + 3, y = h - Ui.MARGIN - 3 - INSET + 6, s = INSET - 6;
        Ui.panel(g, x - 3, y - 3, INSET, INSET);
        MapProjection map = new MapProjection(x + s / 2.0, y + s / 2.0, aim.x, aim.z, ImpactPreview.fitScale(PLAN.radius("glass"), s, s) * 1.1);
        g.enableScissor(x, y, x + s, y + s);
        g.fill(x, y, x + s, y + s, 0xFF0E1512);
        TerrainTiles.render(g, map, x, y, x + s, y + s);
        PLAN.fallout(g, map, x, y, x + s, y + s, aim, p.getY(), seconds);
        PLAN.rings(g, x + s / 2, y + s / 2, map.k());
        int[] me = map.at(p.position());
        MapSymbols.arrow(g, me[0], me[1], p.getYRot(), Ui.WHITE);
        g.disableScissor();
    }

    private static void keys(GuiGraphics g, Font font, Order order, int w, int h) {
        int x = w - Ui.MARGIN, y = h - 3 * 15 - 1;
        boolean click = Keys.FIRE.getKey().getType() == com.mojang.blaze3d.platform.InputConstants.Type.MOUSE && Keys.FIRE.getKey().getValue() == GLFW.GLFW_MOUSE_BUTTON_LEFT;
        Component fire = Component.translatable(order.nuclear() ? "incoming.scope.key.hold" : "incoming.scope.key.fire");
        int at = x - font.width(fire);
        g.drawString(font, fire, at, y, Ui.WHITE);
        if (click) mouse(g, at - 14, y - 1, false);
        else cap(g, font, Keys.FIRE.getTranslatedKeyMessage(), at - 8, y);
        line(g, font, "Shift", order.nuclear() ? "incoming.scope.key.yield" : "incoming.scope.key.count", x, y + 15);
        if (!order.nuclear() || order.spec().warhead().chooseBurst())
            line(g, font, "Ctrl", order.nuclear() ? "incoming.scope.key.burst" : "incoming.scope.key.spread", x, y + 30);
    }

    private static void line(GuiGraphics g, Font font, String key, String does, int x, int y) {
        Component text = Component.translatable(does);
        int at = x - font.width(text);
        g.drawString(font, text, at, y, Ui.WHITE);
        mouse(g, at - 14, y - 1, true);
        cap(g, font, Component.literal(key), at - 20, y);
    }

    /** Key cap with its right edge at {@code x}. */
    private static void cap(GuiGraphics g, Font font, Component name, int x, int y) {
        int w = font.width(name) + 5;
        g.fill(x - w - 1, y - 3, x + 1, y + 10, Ui.BLACK);
        g.fill(x - w, y - 2, x, y + 9, 0xFF6C6E71);
        g.fill(x - w + 1, y - 1, x, y + 9, 0xFF4A4C4F);
        g.drawString(font, name, x - w + 3, y, Ui.WHITE);
    }

    /** Mouse: the left button or the wheel is what the line is about. */
    private static void mouse(GuiGraphics g, int x, int y, boolean wheel) {
        g.fill(x - 1, y - 1, x + 7, y + 10, Ui.BLACK);
        g.fill(x, y, x + 6, y + 9, 0xFF8E9195);
        if (wheel) g.fill(x + 2, y + 1, x + 4, y + 4, Ui.WHITE);
        else g.fill(x, y, x + 3, y + 4, Ui.WHITE);
    }
}
