package edith;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Queue;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.ConcurrentLinkedQueue;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;

/** 19. Glass that light needs days to pass. The queue of pictures and of light is ours; the light that leaves it is the library's. */
public final class SlowGlassMod {

    /** One second of what fell on the front: the game's picture of it, W/m2, and where the light came from (of length 1, into the pane, in the pane's own axes; z through it). */
    public record Moment(long picture, double watts, double[] from) {}

    /** What is kept with the save. {@code held}: by the second at which it went in. */
    public record Kept(UUID id, int sixteenths, TreeMap<Long, Moment> held, UUID frame, double[] at, int[] front) {}

    public interface SlowGlassGame {
        String world();
        /** Draws what is before this face (players, boats and sky too) and stores it with the save; its number. 0: black. */
        long capture(Place block, int[] front, UUID pane);
        void forget(long picture);
        /** True: an opaque block or cloth lies on this face. */
        boolean covered(Place block, int[] front);
        /** The game's light from the sky and from lamps on this face, 0 to 15, sky already dimmed by night and rain. */
        double lightOn(Place block, int[] front);
        /** Direction of the sun's or moon's light, in the world. */
        double[] sunlight();
        /** Shows a picture on the back of the pane; blended with the next, so that one a second is enough. 0: black. */
        void show(UUID pane, long picture, long next, double blend);
        /** The game's light level behind the pane, so that wheat there grows and monsters do not come, and the slanted patch on the floor. */
        void shine(Place block, int[] back, double level, double[] direction);
        /** White before the eyes of all who see this place. */
        void dazzle(Place at, double joulesPerSquareMetreAtOneMetre);
        Collection<Kept> load();
        void save(Kept pane);
        /** Our own count of ticks as last saved, 0 in a new world. */
        long loadTicks();
        void saveTicks(long ticks);
        void delete(UUID pane);
    }

    private static final String MOD = "slowglass";
    /** W/m2 of the noon sun on the ground. */
    private static final double NOON = 1000;
    /** s for 1/16 of a block: one hour of the day. */
    private static final double THIN = 50;
    /** A full block holds 3 days (3600 s), so the time grows a little faster than the thickness: ln 72 / ln 16. */
    private static final double GROWTH = Math.log(3600 / THIN) / Math.log(16);

    private final Laws laws;
    private final SlowGlassGame game;
    private final Map<UUID, Pane> panes = new HashMap<>();
    private final Queue<News> heard = new ConcurrentLinkedQueue<>();
    private final Map<UUID, Deed> asleep = new HashMap<>();
    /** Ticks of the save. Kept by the mod, for the news count by the engine's clock and nothing else tells it. */
    private long ticks;

    public SlowGlassMod(Laws laws, SlowGlassGame game) {
        this.laws = laws;
        this.game = game;
        this.ticks = game.loadTicks();
        // Endless light sleeps after a start, until it is said again: found by the pane's id, which is its cause's.
        for (Deed d : laws.deeds(MOD)) asleep.put(d.cause().id(), d);
        for (Kept k : game.load()) panes.put(k.id, new Pane(k));
        asleep.forEach((id, d) -> {
            if (!panes.containsKey(id)) d.end();
        });
        laws.hear("broken", heard::add);
    }

    /** Fresh glass, black all through. Sixteenths of a block, 1 to 32: two blocks deep holds about nine days. */
    public UUID make(int sixteenths) {
        UUID id = UUID.randomUUID();
        panes.put(id, new Pane(new Kept(id, Math.max(1, Math.min(32, sixteenths)), new TreeMap<>(), null, null, null)));
        return id;
    }

    /** Hung: its block (on a craft too, by the frame) and the way its front looks, one of the six. */
    public void hang(UUID pane, Place block, int[] front) {
        Pane p = panes.get(pane);
        if (p == null) return;
        p.kept = new Kept(pane, p.kept.sixteenths, p.kept.held, block.frame(), new double[] {block.x(), block.y(), block.z()}, front.clone());
        p.place = block;
    }

    /** Taken down whole. In a bag no light goes in, and what is in it runs on. */
    public void take(UUID pane) {
        Pane p = panes.get(pane);
        if (p == null || p.place == null) return;
        p.dark();
        p.kept = new Kept(pane, p.kept.sixteenths, p.kept.held, null, null, null);
        p.place = null;
    }

    /** Broken by a player's hand, which is the game's doing and no news of the library's. */
    public void smash(UUID pane, UUID player) {
        Pane p = panes.get(pane);
        if (p != null && p.place != null) p.burst(Cause.of(MOD, pane, player));
    }

    public void tick() {
        ticks++;
        if (ticks % 20 == 0) game.saveTicks(ticks);
        for (News n; (n = heard.poll()) != null; ) {
            for (Pane p : List.copyOf(panes.values())) if (p.isAt(n.at())) p.burst(n.cause());
        }
        for (Pane p : panes.values()) p.tick();
    }

    private final class Pane {
        Kept kept;
        Place place;
        Deed light;
        double lastWatts = -1;
        final int phase;

        Pane(Kept k) {
            kept = k;
            place = k.at == null ? null : Place.of(game.world(), k.frame, k.at[0], k.at[1], k.at[2]);
            light = asleep.get(k.id);
            phase = Math.floorMod(k.id.hashCode(), 20); // not all panes in one tick
        }

        long delay() {
            return Math.round(THIN * Math.pow(kept.sixteenths, GROWTH)) * 20;
        }

        void tick() {
            long out = ticks - delay();
            if (place == null) {
                if (ticks % 200 == phase) drop(out);
                return;
            }
            if (ticks % 20 == phase) {
                if (!game.covered(place, kept.front)) {
                    double level = game.lightOn(place, kept.front);
                    // The game's level falls by one for each block; 15 is the noon sun and every step down leaves about 2/3.
                    double watts = level <= 0 ? 0 : NOON * Math.pow(0.66, 15 - level);
                    kept.held.put(ticks, new Moment(game.capture(place, kept.front, kept.id), watts, intoPane(game.sunlight())));
                } // covered: nothing goes in, and a gap comes out as darkness when its time has come
                drop(out);
                leave(out);
                if (ticks % 1200 == phase) game.save(kept);
            }
            picture(out);
        }

        /** The moment that comes out now; null where it was covered, in a bag, or younger than its glass. */
        Moment at(long tick) {
            Map.Entry<Long, Moment> e = kept.held.floorEntry(tick);
            return e == null || tick - e.getKey() > 25 ? null : e.getValue();
        }

        void picture(long out) {
            Moment a = at(out), b = at(out + 20);
            Long went = kept.held.floorKey(out);
            double blend = a == null ? 0 : Math.min(1, (out - went) / 20.0);
            game.show(kept.id, a == null ? 0 : a.picture, b == null ? 0 : b.picture, blend);
        }

        void leave(long out) {
            Moment m = at(out);
            double watts = m == null ? 0 : m.watts; // the pane is 1 m2
            int[] back = {-kept.front[0], -kept.front[1], -kept.front[2]};
            double level = watts < 1 ? 0 : Math.max(0, 15 + Math.log(watts / NOON) / -Math.log(0.66));
            game.shine(place, back, level, m == null ? new double[3] : outOfPane(m.from));
            if (Math.abs(watts - lastWatts) < 0.02 * NOON && (watts == 0) == (lastWatts == 0)) return;
            lastWatts = watts;
            if (watts == 0) {
                if (light != null) light.end();
                light = null;
                return;
            }
            // Before its back and not in it, or the pane itself would be the first thing that the light meets.
            Gift g = Gift.at(Place.of(game.world(), kept.frame, place.x() + back[0], place.y() + back[1], place.z() + back[2]), 0, by(null))
                    .light(watts).steady();
            if (light == null) light = laws.give(g, 0);
            else light.change(g);
        }

        /** What has come out is over. */
        void drop(long out) {
            while (!kept.held.isEmpty() && kept.held.firstKey() < out - 40) game.forget(kept.held.pollFirstEntry().getValue().picture);
        }

        boolean isAt(Place p) {
            return place != null && Objects.equals(p.frame(), kept.frame) && Math.floor(p.x()) == Math.floor(place.x())
                    && Math.floor(p.y()) == Math.floor(place.y()) && Math.floor(p.z()) == Math.floor(place.z());
        }

        void burst(Cause whose) {
            double joules = 0;
            long out = ticks - delay();
            for (Moment m : kept.held.tailMap(out, true).values()) joules += m.watts; // one second and 1 m2 each
            dark();
            if (joules > 0) {
                // A day of light is about 0.4 MJ here. At one metre that would singe; the idea wants it harmless, so it is spared, not made less.
                laws.give(Gift.at(place, 0, whose.spares("creatures").spares("fire").spares("blocks")).light(joules), 0);
                game.dazzle(place, joules / (4 * Math.PI));
            }
            for (Moment m : kept.held.values()) game.forget(m.picture);
            panes.remove(kept.id);
            game.delete(kept.id);
        }

        void dark() {
            if (light != null) light.end();
            light = null;
            lastWatts = -1;
            game.show(kept.id, 0, 0, 0);
            game.shine(place, new int[] {-kept.front[0], -kept.front[1], -kept.front[2]}, 0, new double[3]);
        }

        Cause by(UUID player) {
            return Cause.of(MOD, kept.id, player);
        }

        // The pane's own axes: z goes in by the front, y up (north for a pane that lies), x across. So the sun of the seaside comes slanting into the cellar.
        double[][] axes() {
            double[] z = {-kept.front[0], -kept.front[1], -kept.front[2]};
            double[] y = z[1] == 0 ? new double[] {0, 1, 0} : new double[] {0, 0, -1};
            return new double[][] {{y[1] * z[2] - y[2] * z[1], y[2] * z[0] - y[0] * z[2], y[0] * z[1] - y[1] * z[0]}, y, z};
        }

        double[] intoPane(double[] d) {
            double[][] a = axes();
            double[] r = new double[3];
            for (int i = 0; i < 3; i++) r[i] = a[i][0] * d[0] + a[i][1] * d[1] + a[i][2] * d[2];
            r[2] = Math.abs(r[2]); // light from behind the pane is skylight on its front
            return r;
        }

        double[] outOfPane(double[] d) {
            double[][] a = axes();
            double[] r = new double[3];
            for (int i = 0; i < 3; i++) r[i] = a[0][i] * d[0] + a[1][i] * d[1] + a[2][i] * d[2];
            return r;
        }
    }

    /** What to write into the save when the world closes. */
    public List<Kept> all() {
        List<Kept> out = new ArrayList<>();
        for (Pane p : panes.values()) out.add(p.kept);
        return out;
    }
}
