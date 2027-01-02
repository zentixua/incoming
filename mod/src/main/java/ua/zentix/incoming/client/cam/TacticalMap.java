package ua.zentix.incoming.client.cam;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import ua.zentix.incoming.client.hud.ClientFlights;
import ua.zentix.incoming.client.map.MapProjection;
import ua.zentix.incoming.client.map.MapSymbols;
import ua.zentix.incoming.client.map.TerrainTiles;
import ua.zentix.incoming.client.ui.Ui;
import ua.zentix.incoming.entity.FlightPhase;
import ua.zentix.incoming.registry.ModEntities;


/**
 * Operator map: the camera display while the client has no projectile. The server sends the entity to the player
 * only within {@code min(clientTrackingRange, render distance)} horizontally and while its chunk is tracked by
 * the player ({@code ChunkMap.TrackedEntity.updatePlayer}); a projectile outside entity-ticking chunks flies outside
 * the world ({@code VirtualFlights}) and is never sent.
 * Vanilla allows distant viewing only through a spectator camera, which moves the player to the target, so this
 * shows what is available instead of a picture: a north-up map with terrain ({@link TerrainTiles}), the way behind and
 * ahead, target and operator, in the signs of the map ({@link MapSymbols}), and how near there is a picture again. Scale and centre smoothly follow the
 * projectile, target and operator.
 */
final class TacticalMap {
    /** Fraction of the transition to the new scale and centre per tick. */
    private static final double FOLLOW = 0.15;

    private static final int TRAIL = 0xFFE4E6E8;

    /** Map view: centre (world x, z) and pixels per block, current and previous tick (for smooth partial ticks). */
    private static double cx, cz, scale, cxO, czO, scaleO;
    private static boolean placed;

    private TacticalMap() {}

    /** Map opens again without zooming in from the old view. */
    static void reset() {
        placed = false;
    }

    /** Once per tick: map view that keeps projectile, target and operator in frame. */
    static void tick(ClientFlights.Tracked f) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Vec3 craft = f.position(0), target = f.target(), me = mc.player.position();
        double minX = Math.min(craft.x, Math.min(target.x, me.x)), maxX = Math.max(craft.x, Math.max(target.x, me.x));
        double minZ = Math.min(craft.z, Math.min(target.z, me.z)), maxZ = Math.max(craft.z, Math.max(target.z, me.z));
        double w = mc.getWindow().getGuiScaledWidth(), h = mc.getWindow().getGuiScaledHeight();
        // Margins: the flight above, the time to impact and the hints below, and a name under a mark.
        double wantScale = Math.min((w - 80) / Math.max(60, maxX - minX), (h - 115) / Math.max(60, maxZ - minZ));
        double wantX = (minX + maxX) / 2, wantZ = (minZ + maxZ) / 2;
        cxO = cx;
        czO = cz;
        scaleO = scale;
        if (!placed) {
            cx = cxO = wantX;
            cz = czO = wantZ;
            scale = scaleO = wantScale;
            placed = true;
            return;
        }
        cx += (wantX - cx) * FOLLOW;
        cz += (wantZ - cz) * FOLLOW;
        // Logarithmic scale: zooming in and out are equally smooth.
        scale = Math.exp(Mth.lerp(FOLLOW, Math.log(scale), Math.log(wantScale)));
    }

    /**
     * Video range, blocks. Projectile is in the world only in entity-ticking chunks (server simulation distance;
     * otherwise it flies in {@code VirtualFlights}), and the server sends it within render distance and its type's
     * tracking range. The integrated server scales the latter by Entity Distance
     * ({@code IntegratedServer.getScaledTrackingDistance}); the dedicated server uses it as is.
     */
    static int videoRange(ClientFlights.Tracked f) {
        Minecraft mc = Minecraft.getInstance();
        double tracking = ModEntities.of(f.weapon()).clientTrackingRange() * 16;
        if (mc.hasSingleplayerServer()) tracking *= mc.options.entityDistanceScaling().get();
        int chunks = mc.options.getEffectiveRenderDistance();
        if (mc.level != null) chunks = Math.min(chunks, mc.level.getServerSimulationDistance());
        return (int) Math.min(tracking, chunks * 16);
    }

    static void render(GuiGraphics g, ClientFlights.Tracked f, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !placed) return;
        int w = g.guiWidth(), h = g.guiHeight();
        double k = Math.exp(Mth.lerp(pt, Math.log(scaleO), Math.log(scale)));
        MapProjection map = new MapProjection(w / 2.0, h / 2.0 - 12, Mth.lerp(pt, cxO, cx), Mth.lerp(pt, czO, cz), k);
        g.fill(0, 0, w, h, 0xFF0E1512);
        TerrainTiles.render(g, map, 0, 0, w, h);

        Vec3 me = mc.player.getPosition(pt), craft = f.position(pt), v = f.velocity();
        int[] own = map.at(me), c = map.at(craft), t = map.at(f.target()), prev = null;
        for (Vec3 p : f.trail()) {
            int[] q = map.at(p);
            if (prev != null) MapSymbols.line(g, prev[0], prev[1], q[0], q[1], TRAIL);
            prev = q;
        }
        if (prev != null) MapSymbols.line(g, prev[0], prev[1], c[0], c[1], TRAIL);
        MapSymbols.path(g, c[0], c[1], t[0], t[1], Ui.YELLOW);
        for (ClientFlights.Tracked o : ClientFlights.all()) {
            if (o == f || o.phase() == FlightPhase.READY) continue;
            int[] p = map.at(o.position(pt));
            MapSymbols.square(g, p[0], p[1], 2, Ui.YELLOW);
        }
        MapSymbols.arrow(g, own[0], own[1], mc.player.getViewYRot(pt), Ui.WHITE);
        MapSymbols.cross(g, t[0], t[1]);
        Component away = Ui.distance(craft.distanceTo(f.target())), who = f.targetLabel();
        Component there = who == null ? away : Component.translatable("incoming.map.named_distance", who, away), you = Component.translatable("incoming.map.you");
        Ui.label(g, there, t[0], t[1] + 13, Ui.WHITE);
        Ui.label(g, you, own[0], beside(own, mc.font.width(you), t[0], t[1] + 13, mc.font.width(there)), Ui.WHITE);
        MapSymbols.arrow(g, c[0], c[1], (float) Math.toDegrees(Math.atan2(-v.x, v.z)), Ui.YELLOW);

        int range = videoRange(f);
        if (Math.hypot(craft.x - me.x, craft.z - me.z) > range) Ui.label(g, Component.translatable("incoming.camera.picture_within", Ui.distance(range)), w / 2, h - 30, Ui.DIM);
    }

    /** Height of "you", {@code width} wide, at the player's mark: under it, or over it where the words at the target (from {@code y} down) would lie on it. */
    static int beside(int[] own, int width, int x, int y, int other) {
        int under = own[1] + 7;
        return Math.abs(own[0] - x) < (width + other) / 2 + 3 && Math.abs(under - y) < LINE ? Math.max(2, own[1] - 17) : under;
    }

    /** A line of outlined words, interface units. */
    private static final int LINE = 11;
}
