package ua.zentix.incoming.scenario;

import net.minecraft.client.Minecraft;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.EventPriority;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import ua.zentix.incoming.client.flight.FlightTrack;
import ua.zentix.incoming.client.flight.FlightTracks;
import ua.zentix.incoming.entity.StrikeProjectile;
import ua.zentix.incoming.strike.StrikeWorld;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * {@code diag flown=1}: every projectile as drawn, a line for each client tick in {@code flown.csv} of the game's folder: from where to where its frames
 * go this tick, by the entity or by the far view, and the same of its path, which the smoke trail and the sound follow. Beside it {@code flown-frames.csv}: where each
 * drawn frame had it, and at its end how far from its blast it was drawn last as the blast was shown. {@code tools/flown.py} reads both.
 */
final class FlownTrace {
    private static final StringBuilder LINES = new StringBuilder(), FRAMES = new StringBuilder();
    /** Flights drawn in the last frame, and those whose end is written. */
    private static final Map<UUID, Vec3> SEEN = new HashMap<>();
    private static final Set<UUID> ENDED = new HashSet<>();
    private static boolean on, hooked;

    private FlownTrace() {}

    static void set(boolean yes) {
        on = yes;
        if (!hooked) {
            hooked = true;
            // after the paths' own tick
            NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, false, ClientTickEvent.Post.class, e -> tick());
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> frame(e.getPartialTick().getGameTimeDeltaPartialTick(false)));
        }
        write("flown-frames.csv", yes ? "time,id,weapon,by,x,y,z,speed\n" : FRAMES.toString(), !yes);
        FRAMES.setLength(0);
        SEEN.clear();
        ENDED.clear();
        write("flown.csv", yes ? "tick,id,weapon,by,x0,y0,z0,x1,y1,z1,speed,px0,py0,pz0,px1,py1,pz1,phase,yaw,roll0,roll1,server_roll\n" : LINES.toString(), !yes);
        LINES.setLength(0);
    }

    private static void write(String name, String s, boolean append) {
        Path file = Minecraft.getInstance().gameDirectory.toPath().resolve(name);
        try {
            if (append) Files.writeString(file, s, java.nio.file.StandardOpenOption.CREATE, java.nio.file.StandardOpenOption.APPEND);
            else Files.writeString(file, s);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void tick() {
        var mc = Minecraft.getInstance();
        if (!on || mc.level == null || mc.isPaused()) return;
        Map<UUID, Entity> entities = new HashMap<>();
        for (Entity e : mc.level.entitiesForRendering()) entities.put(e.getUUID(), e);
        for (FlightTrack t : FlightTracks.all()) line(t, entities.get(t.id));
        for (FlightTrack t : FlightTracks.interceptors()) line(t, entities.get(t.id));
        if (LINES.length() > 1 << 16) {
            write("flown.csv", LINES.toString(), true);
            LINES.setLength(0);
        }
        if (FRAMES.length() > 1 << 16) {
            write("flown-frames.csv", FRAMES.toString(), true);
            FRAMES.setLength(0);
        }
    }

    /** A drawn frame: every flight where it stands in it, at the path's own time (ticks). */
    private static void frame(float partial) {
        var mc = Minecraft.getInstance();
        if (!on || mc.level == null || mc.isPaused()) return;
        Map<UUID, Entity> entities = new HashMap<>();
        for (Entity e : mc.level.entitiesForRendering()) entities.put(e.getUUID(), e);
        for (FlightTrack t : FlightTracks.all()) frame(t, entities.get(t.id), partial);
        for (FlightTrack t : FlightTracks.interceptors()) frame(t, entities.get(t.id), partial);
    }

    private static void frame(FlightTrack t, Entity e, float partial) {
        double time = FlightTracks.now() - 1 + partial;
        double[] p = new double[3];
        Vec3 at = null;
        if (e != null && t.byEntity()) at = e.getPosition(partial);
        else if (!(t.isDead() && time >= t.deathTick()) && t.predict(time, p)) at = new Vec3(p[0], p[1], p[2]);
        if (at != null) {
            SEEN.put(t.id, at);
            FRAMES.append(row(time, t, e != null && t.byEntity() ? "entity" : "far", at));
        } else if (t.confirmedEnd() && SEEN.containsKey(t.id) && ENDED.add(t.id)) {
            t.at(t.deathTick(), p);
            FRAMES.append(row(time, t, "end", new Vec3(p[0], p[1], p[2])));
        }
    }

    private static String row(double time, FlightTrack t, String by, Vec3 at) {
        return String.format(Locale.ROOT, "%.4f,%s,%s,%s%s,%.3f%n", time, t.id, t.weapon == null ? "sam" : t.weapon.getSerializedName() + (t.bomber ? "-carrier" : ""), by,
                at(new double[]{at.x, at.y, at.z}), t.velocity(time).length());
    }

    private static void line(FlightTrack t, Entity e) {
        if (t.isDead()) return;
        long now = FlightTracks.now();
        double[] from = new double[3], to = new double[3];
        boolean known = t.predict(now - 1, from) & t.predict(now, to);
        if (!known) java.util.Arrays.fill(from, Double.NaN);
        if (!known) java.util.Arrays.fill(to, Double.NaN);
        String path = at(from) + at(to), drawn = e == null ? path : at(new double[]{e.xo, e.yo, e.zo}) + at(new double[]{e.getX(), e.getY(), e.getZ()});
        LINES.append(now).append(',').append(t.id).append(',').append(t.weapon == null ? "sam" : t.weapon.getSerializedName()).append(t.bomber ? "-carrier" : "")
                .append(',').append(e != null ? "entity" : known ? "far" : "none").append(drawn).append(String.format(Locale.ROOT, ",%.3f", t.velocity(now).length()))
                .append(path).append(',').append(t.phase(now)).append(bank(t, e, now)).append('\n');
    }

    /** Heading, the bank this tick's frames go from and to, and the bank the server has now (NaN: it is not there), degrees. */
    private static String bank(FlightTrack t, Entity e, long now) {
        float[] from = new float[3], to = new float[3];
        t.angles(now - 1, from);
        t.angles(now, to);
        if (e instanceof StrikeProjectile p) {
            from[2] = p.roll(0);
            to[2] = p.roll(1);
        }
        float server = Float.NaN;
        var host = Minecraft.getInstance().getSingleplayerServer();
        ServerLevel level = host == null ? null : host.getLevel(Minecraft.getInstance().level.dimension());
        // read beside the server's own tick: a trace, one tick either way
        if (level != null) for (StrikeProjectile p : StrikeWorld.projectiles(level)) if (p.getUUID().equals(t.id)) server = p.roll();
        return String.format(Locale.ROOT, ",%.2f,%.2f,%.2f,%.2f", to[0], from[2], to[2], server);
    }

    private static String at(double[] p) {
        return String.format(Locale.ROOT, ",%.3f,%.3f,%.3f", p[0], p[1], p[2]);
    }
}
