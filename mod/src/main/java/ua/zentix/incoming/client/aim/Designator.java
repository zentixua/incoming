package ua.zentix.incoming.client.aim;

import ua.zentix.base.api.Sightline;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.ryanhcode.sable.companion.SubLevelAccess;
import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.CalculatePlayerTurnEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import ua.zentix.base.api.Craft;
import ua.zentix.incoming.IncomingConfig;
import ua.zentix.incoming.client.Keys;
import ua.zentix.incoming.client.LeftWorld;
import ua.zentix.incoming.client.far.FarTerrain;
import ua.zentix.scene.light.Sight;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.screen.NuclearHold;
import ua.zentix.incoming.client.screen.Order;
import ua.zentix.incoming.item.DesignatorItem;
import ua.zentix.incoming.net.C2S;
import ua.zentix.incoming.registry.ModSounds;
import ua.zentix.incoming.strike.Loadout;
import ua.zentix.incoming.strike.TargetMode;
import ua.zentix.incoming.strike.Waypoints;
import ua.zentix.incoming.target.Target;
import ua.zentix.incoming.target.TargetPicker;
import ua.zentix.incoming.util.Terrain;

import java.util.Optional;
import java.util.OptionalInt;

/**
 * Binocular designator: hold RMB with the remote for zoom, reticle, range and what's under the crosshair (block,
 * mob, player, Create craft, framed); LMB launches, wheel selects weapon. It flies where you look:
 * the client sends its target, the server finds and validates it on its side.
 */
public final class Designator {
    static {
        LeftWorld.session(Designator::reset);
    }

    @Nullable
    private static TargetPicker.Pick pick;
    private static Object lastLocked;
    /** Ticks the binoculars have been up. */
    private static int raised;
    /** Where the eye was at the press of a held launch. */
    @Nullable
    private static Vec3 heldLook;
    /** Cosine of the angle the eye may wander from a held launch: about four degrees. */
    private static final double HOLD_LOOK = 0.9976;
    private static final int[] YIELDS = {1, 2, 3, 5, 7, 10, 15, 20, 30, 50, 70, 100, 150, 200, 300, 500, 700, 1000};

    /** What stands in loaded chunks within this, blocks, is looked at block by block even where {@code aim_range} is less: a wall out of reach is no far ground. */
    private static final double NEAR = 400;

    /** Step along the look by which {@link #loadedUntil} finds the border of the loaded chunks, blocks. */
    private static final double BORDER_STEP = 8;

    private Designator() {}

    /** Block-accurate sight range (blocks, entities, craft): the world's {@code aim_range}, by which the server checks the same order. Farther ground: {@link #far}. */
    static double range() {
        return IncomingConfig.SERVER.aimRange.get();
    }

    @Nullable
    public static InteractionHand scopingHand() {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || !p.isUsingItem() || !(p.getUseItem().getItem() instanceof DesignatorItem)) return null;
        return p.getUsedItemHand();
    }

    public static boolean isScoping() {
        return scopingHand() != null;
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        if (p == null || mc.level == null || !isScoping()) {
            if (raised > 0) NuclearHold.release();
            reset();
            return;
        }
        raised++;
        holdTick(p);
        pick = TargetPicker.pick(mc.level, p, p.getEyePosition(), p.getLookAngle(), range());
        if (pick == null || pick.kind() == TargetPicker.Kind.SURFACE) {
            if (range() < NEAR && blocked(mc.level, p)) pick = null;
            else {
                TargetPicker.Pick far = farSeen(mc.level, p.getEyePosition(), p.getLookAngle());
                if (far != null) pick = far;
            }
        }
        // Target acquisition: short cue when an entity or craft appears under the crosshair.
        Object locked = pick == null ? null : pick.entity() != null ? pick.entity() : pick.kind() == TargetPicker.Kind.AIRCRAFT ? pick.label().getString() : null;
        if (locked != null && !locked.equals(lastLocked)) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(ModSounds.DESIGNATOR_LOCK.get(), 1.0f, 0.6f));
        }
        lastLocked = locked;
        Zone zone = zone();
        if (zone != null) TerrainTiles.sight(zone.centre().x, zone.centre().z, zone.radius());
    }

    /** A block stands on the look ray within {@link #NEAR}; asked where none does within reach. */
    private static boolean blocked(ClientLevel level, LocalPlayer p) {
        Vec3 eye = p.getEyePosition(), end = Terrain.readyUntil(level, eye, eye.add(p.getLookAngle().scale(NEAR)));
        return level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.ANY, p)).getType() != HitResult.Type.MISS;
    }

    /**
     * Ground the crosshair rests on beyond loaded chunks: the look ray over distant terrain ({@link FarTerrain}: client
     * chunks, then LOD Server Support, Voxy or Distant Horizons columns), as far as the eye can make out terrain in this
     * weather ({@link Sight#range}, Koschmieder: 20 km clear, 5 km rain, 1 km thunderstorm) and the server's
     * {@code map_range}. A laser rangefinder is limited the same way, by line of sight and visibility. Without distant
     * terrain only loaded chunks count. Launched as a map site, so the server checks it like one.
     */
    @Nullable
    static TargetPicker.Pick far(ClientLevel level, Vec3 eye, Vec3 look) {
        if (level.dimensionType().hasCeiling()) return null;
        double to = farthest(level);
        if (look.y > 0) to = Math.min(to, (level.getMaxBuildHeight() - eye.y) / look.y);
        // The block ray already covered loaded chunks within the range: start where it stopped seeing blocks.
        double d = Sightline.ground(FarTerrain.of(level), eye.x, eye.y, eye.z, look.x, look.y, look.z, loadedUntil(level, eye, look), to);
        if (Double.isNaN(d)) return null;
        int x = Mth.floor(eye.x + look.x * d), z = Mth.floor(eye.z + look.z * d);
        OptionalInt top = surface(level, x, z);
        return top.isEmpty() ? null : site(x, top.getAsInt(), z);
    }

    /**
     * {@link #far} with the sight up: the land under the crosshair as it is drawn ({@link SightPass}), so the order goes where the eye rests. {@link FarTerrain}
     * knows only the land round the player and lets a ray through what it does not know. It is asked where no mod draws the far land, or before the first answer.
     */
    @Nullable
    private static TargetPicker.Pick farSeen(ClientLevel level, Vec3 eye, Vec3 look) {
        SightPass.Seen seen = SightPass.seen();
        if (seen == null || !seen.farLand()) return far(level, eye, look);
        Vec3 at = level.dimensionType().hasCeiling() ? null : farSeen(seen, eye, loadedUntil(level, eye, look), farthest(level));
        if (at == null) return null;
        // a hair past the face, into the column it belongs to
        Vec3 in = at.add(look.scale(0.05));
        int x = Mth.floor(in.x), z = Mth.floor(in.z);
        OptionalInt top = surface(level, x, z);
        return cloud(at.y, top, level.effects().getCloudHeight(), level.getMaxBuildHeight()) ? null : site(x, top.orElse(Mth.ceil(at.y - 0.05)), z);
    }

    /** Land seen beyond the blocks already looked at ({@code from}) and no farther than the sight reaches ({@code to}): the water's top, not its bed, but not the pane before the eye. */
    @Nullable
    static Vec3 farSeen(SightPass.Seen seen, Vec3 eye, double from, double to) {
        // the border of the loaded chunks lies up to a step before the first place found past it
        double near = from - BORDER_STEP - 1;
        Vec3 at = seen.surface() != null && seen.surface().distanceTo(eye) > near ? seen.surface() : seen.land();
        if (at == null) return null;
        double d = at.distanceTo(eye);
        return d > near && d <= to ? at : null;
    }

    /** The far land's mod draws clouds into its picture too: what stands over the world, or over the clouds' height with no land known up there. */
    static boolean cloud(double y, OptionalInt top, float clouds, int world) {
        return y >= world || y > clouds - 2 && (top.isEmpty() || y > top.getAsInt() + 8);
    }

    /** How far ground is made out in this weather, within the server's {@code map_range}. */
    private static double farthest(ClientLevel level) {
        return Math.min(Sight.range(level.getRainLevel(1f), level.getThunderLevel(1f)), IncomingConfig.SERVER.mapRange.get());
    }

    private static TargetPicker.Pick site(int x, int top, int z) {
        Vec3 at = new Vec3(x + 0.5, top, z + 0.5);
        return new TargetPicker.Pick(new Target.Point(at), at, TargetPicker.Kind.FAR,
                Component.translatable("incoming.target.map_point", x, z), null);
    }

    /** Place the player looks at, near or over distant terrain; null for the sky. */
    @Nullable
    public static Vec3 look(ClientLevel level, LocalPlayer p) {
        TargetPicker.Pick at = TargetPicker.pick(level, p, p.getEyePosition(), p.getLookAngle(), Math.max(range(), NEAR));
        if (at == null || at.kind() == TargetPicker.Kind.SURFACE) {
            TargetPicker.Pick beyond = far(level, p.getEyePosition(), p.getLookAngle());
            if (beyond != null) at = beyond;
        }
        return at == null ? null : at.point();
    }

    /** Distance along the look ray covered by the block-accurate pick: up to {@link #range}, {@link #NEAR} at least, or the first unloaded chunk. */
    private static double loadedUntil(ClientLevel level, Vec3 eye, Vec3 look) {
        double range = Math.max(range(), NEAR);
        for (double s = 0; s < range; s += BORDER_STEP) {
            if (level.getChunkSource().getChunk(Mth.floor(eye.x + look.x * s) >> 4, Mth.floor(eye.z + look.z * s) >> 4, false) == null) return s;
        }
        return range;
    }

    /** First air above ground, as the targeting map reports it (server refines once the chunk loads). */
    private static OptionalInt surface(ClientLevel level, int x, int z) {
        LevelChunk chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, false);
        return chunk != null ? OptionalInt.of(chunk.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15)) : TerrainTiles.height(x, z);
    }

    /** The binoculars are down or the world is left. Forget target: holds an entity of the current world and must not retain it after leaving. */
    public static void reset() {
        if (raised > 0) {
            ScopeHud.close();
            SightPass.close();
        }
        pick = null;
        lastLocked = null;
        raised = 0;
    }

    /** The order as shown and sent: within this world's limits. */
    private static Loadout loadout() {
        InteractionHand hand = scopingHand();
        LocalPlayer p = Minecraft.getInstance().player;
        return hand == null || p == null ? Loadout.DEFAULT : new Order(true).loadout();
    }

    /**
     * LMB in binoculars: launch at the crosshair (the map's route and launch site apply only to launches from the map). A nuclear
     * one is held: the target is what the crosshair rested on at the press, and looking away lets go.
     */
    public static void fire() {
        TargetPicker.Pick pk = pick;
        if (!isScoping()) return;
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null || NuclearHold.active()) return;
        if (pk == null) {
            // Nothing under the crosshair (sky, beyond sight): say so instead of a click that does nothing.
            p.displayClientMessage(Component.translatable("incoming.target_not_found.aim").withStyle(ChatFormatting.RED), true);
            return;
        }
        Loadout l = loadout().withMode(TargetMode.LOOK);
        C2S.Fire packet = new C2S.Fire(l, Optional.of(hint(pk)), Optional.empty(), Waypoints.NONE, Optional.empty());
        if (l.nuclear()) {
            if (new Order(true).problem(p.position(), pk.point()) != null) return;
            heldLook = p.getLookAngle();
            NuclearHold.begin(packet, () -> {});
        } else {
            PacketDistributor.sendToServer(packet);
        }
    }

    /** What the server is told of the place or body picked: it finds and checks it on its side. */
    public static C2S.AimHint hint(TargetPicker.Pick pk) {
        if (pk.entity() != null) return new C2S.AimHint(C2S.AimHint.ENTITY, pk.point(), pk.entity().getId(), Vec3.ZERO);
        if (pk.target() instanceof Target.OfSubLevel s) return new C2S.AimHint(C2S.AimHint.AIRCRAFT, pk.point(), 0, s.plotPos());
        if (pk.kind() == TargetPicker.Kind.FAR) return C2S.AimHint.ground(pk.point().x, pk.point().z, OptionalInt.of(Mth.floor(pk.point().y)));
        return new C2S.AimHint(C2S.AimHint.POINT, pk.point(), 0, Vec3.ZERO);
    }

    private static void holdTick(LocalPlayer p) {
        if (!NuclearHold.active()) return;
        if (heldLook == null || !Keys.FIRE.isDown() || p.getLookAngle().dot(heldLook) < HOLD_LOOK) NuclearHold.release();
        else NuclearHold.tick();
    }

    /** Wheel in binoculars: the weapon; with Shift the count or the yield, with Ctrl the spread or the burst's height (kept in the remote). */
    public static void scroll(double delta) {
        InteractionHand hand = scopingHand();
        LocalPlayer p = Minecraft.getInstance().player;
        if (hand == null || p == null) return;
        NuclearHold.release();
        Loadout l = loadout();
        int d = delta < 0 ? -1 : 1;
        Order order = new Order(true);
        if (Screen.hasShiftDown()) {
            l = order.nuclear() ? l.withNuke(l.nuke().withYield(step(YIELDS, l.nuke().yieldKt(), d, IncomingConfig.SERVER.nukeMaxYield.get())))
                    : l.withCount(Mth.clamp(l.count() + d, 1, Math.max(l.count(), order.maxCount())));
        } else if (Screen.hasControlDown()) {
            if (!order.nuclear()) l = l.withSpread(Mth.clamp((l.spread() / 5 + d) * 5, 0, order.maxSpread()));
            else if (order.spec().warhead().chooseBurst()) l = l.withNuke(l.nuke().withAirBurst(d > 0));
        } else l = l.withWeapon(d < 0 ? l.weapon().next() : l.weapon().previous());
        order.set(l);
    }

    /** Next of {@code steps} above or below {@code now}, within 1..{@code cap}; the cap itself is a step. */
    static int step(int[] steps, int now, int d, int cap) {
        int to = d > 0 ? cap : 1;
        for (int s : steps) if (s < cap && (d > 0 ? s > now && s < to : s < now && s > to)) to = s;
        return to;
    }

    // ---------------------------------------------------------------- zoom and sensitivity

    public static void fov(ComputeFovModifierEvent e) {
        if (isScoping()) e.setNewFovModifier((float) (1.0 / IncomingConfig.CLIENT.zoom.get()));
    }

    /** Zoom slows the mouse by the same factor, as with a spyglass. */
    public static void turn(CalculatePlayerTurnEvent e) {
        if (!isScoping()) return;
        double s = e.getMouseSensitivity() * 0.6 + 0.2;
        double scaled = s / Math.cbrt(IncomingConfig.CLIENT.zoom.get());
        e.setMouseSensitivity(Math.max(0, (scaled - 0.2) / 0.6));
    }

    /** Hide the hand holding the remote while using binoculars. */
    public static void hideHand(RenderHandEvent e) {
        if (isScoping()) e.setCanceled(true);
    }

    /** Hearts, armour, food and air of this frame are drawn: the next frame's words stand over them. */
    public static void barsDrawn() {
        ScopeHud.bars = Math.max(Minecraft.getInstance().gui.leftHeight, Minecraft.getInstance().gui.rightHeight);
    }

    /** Where a salvo's rounds may land: the server scatters them over a circle of this radius round the point aimed at. */
    record Zone(Vec3 centre, double radius) {}

    /** The zone of the order as it stands; null with the sight down, on the sky, for one point or for a nuclear one. */
    @Nullable
    static Zone zone() {
        if (pick == null || !isScoping()) return null;
        Loadout l = loadout();
        return l.spread() > 0 && !l.nuclear() ? new Zone(pick.point(), l.spread()) : null;
    }

    // ---------------------------------------------------------------- target frame in the world

    public static void renderWorld(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || pick == null || !isScoping()) return;
        if (ua.zentix.scene.view.FxViews.secondary(e.getCamera())) return;
        AABB box = null;
        if (pick.entity() != null) {
            box = pick.entity().getBoundingBox().inflate(0.25);
        } else if (pick.kind() == TargetPicker.Kind.AIRCRAFT) {
            SubLevelAccess sub = Craft.containing(Minecraft.getInstance().level, ((Target.OfSubLevel) pick.target()).plotPos());
            if (sub != null) box = sub.boundingBox().toMojang().inflate(0.5);
        }
        if (box == null) return;
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        MultiBufferSource.BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
        VertexConsumer lines = buffers.getBuffer(RenderType.lines());
        LevelRenderer.renderLineBox(pose, lines, box, 1.0f, 0.25f, 0.2f, 1.0f);
        buffers.endBatch(RenderType.lines());
        pose.popPose();
    }

    public static void renderHud(GuiGraphics g, DeltaTracker delta) {
        if (isScoping() && !Minecraft.getInstance().options.hideGui) ScopeHud.render(g, pick, raised);
    }

    /** Pixels by which the line over the hotbar stands higher while the binoculars are up ({@link ScopeHud#lift}). */
    public static int messageLift() {
        LocalPlayer p = Minecraft.getInstance().player;
        return p == null || !isScoping() ? 0 : ScopeHud.lift(ScopeHud.bars, p.hasInfiniteMaterials() || p.isSpectator());
    }

    /** Layers of the game's own HUD that the weapons and the order take the place of. */
    public static boolean covers(ResourceLocation layer) {
        return isScoping() && (layer.equals(VanillaGuiLayers.CROSSHAIR) || layer.equals(VanillaGuiLayers.HOTBAR) || layer.equals(VanillaGuiLayers.EXPERIENCE_BAR)
                || layer.equals(VanillaGuiLayers.EXPERIENCE_LEVEL) || layer.equals(VanillaGuiLayers.JUMP_METER) || layer.equals(VanillaGuiLayers.SELECTED_ITEM_NAME));
    }
}
