package dmitri;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Reading;
import ua.zentix.laws.v1.Rule;

public final class ProperWeatherMod {
    public interface ProperWeatherGame {
        String world();
        Map<UUID, Place> players();
        boolean sunny();
        /** A grey (rain) or white (snow) curtain whose near edge is at {@code edge}, moving along (dx, dz). */
        void curtain(Place edge, double dx, double dz, boolean snow);
        /** Open ground blocks the mod may wet or dry near a player, dirt paths among them. */
        List<Place> ground(UUID player);
        void mud(Place block, boolean muddy);
        /** The first block above the player that keeps the rain off, or null. */
        Place roof(UUID player);
        void drumming(UUID player, double loudness);
        /** Open-air things that lean with the wind: banners, leaves, sails of craft. */
        List<Place> windShown();
        void lean(Place thing, double vx, double vy, double vz);
        List<Slope> steepRoofs();
        List<Doorway> openDoors();
        List<Place> indoorFires();
        void flameHeight(Place fire, double share);
        void buried(UUID body);
        UUID savedWindRule();
        void saveWindRule(UUID deed);
    }

    /** A roof or hillside block and its downhill direction (unit, horizontal). */
    public record Slope(Place block, double downX, double downZ) { }

    /** The first air block inside an outer door, and the unit direction into the house. */
    public record Doorway(Place inside, double inX, double inZ) { }

    private static final String MOD = "weather";
    // Guesses: the library lists no substance names.
    private static final String WATER = "water";
    private static final String SNOW = "snow";

    private static final double RAIN_KG_M2_S = 50.0 / 3600;  // 50 mm/h, a cloudburst
    private static final double SNOW_KG_M2_S = 10.0 / 3600;  // 10 mm/h of water as snow, a blizzard
    private static final double DRY_KG_M2_S = 0.001;         // game rule: a puddle is gone in some minutes
    private static final double CLOUD_Y = 220;
    private static final double CELL = 8;                    // one gift per 8x8 m
    private static final int REACH = 4;                      // cells each side of a player
    private static final double SLIDES_KG = 150;             // 0.5 m of settled snow (300 kg/m3) on a square metre

    private static final class Storm {
        double x, z;
        final double vx, vz, depth;
        final boolean snow;
        final Cause cause = Cause.of(MOD, UUID.randomUUID(), null);

        Storm(double x, double z, double vx, double vz, double depth, boolean snow) {
            this.x = x;
            this.z = z;
            this.vx = vx;
            this.vz = vz;
            this.depth = depth;
            this.snow = snow;
        }
    }

    private record Sliding(Deed taken, Slope slope, long born) { }

    private final Laws laws;
    private final ProperWeatherGame game;
    private final List<Storm> storms = new ArrayList<>();
    private final List<Sliding> sliding = new ArrayList<>();
    private final Map<UUID, Boolean> muddy = new HashMap<>();
    private Deed wind;
    private long ticks;

    public ProperWeatherMod(Laws laws, ProperWeatherGame game) {
        this.laws = laws;
        this.game = game;
        UUID rule = game.savedWindRule();
        for (Deed deed : laws.deeds(MOD)) {
            if (deed.id().equals(rule)) {
                wind = deed;
            }
        }
        laws.hear("struck", news -> {
            if (MOD.equals(news.cause().mod()) && !news.text("body").isEmpty()) {
                game.buried(UUID.fromString(news.text("body")));
            }
        });
    }

    /** A front {@code depth} m long starts with its near edge at (x, z) and travels with its own wind (m/s). */
    public void storm(double x, double z, double vx, double vz, double depth, boolean snow) {
        storms.add(new Storm(x, z, vx, vz, depth, snow));
        blow(x, z, vx, vz);
    }

    private void blow(double x, double z, double vx, double vz) {
        Rule rule = Rule.at(Place.of(game.world(), null, x, 70, z), 1000, Cause.of(MOD, UUID.randomUUID(), null))
                .plus("wind", vx, 0, vz);
        if (wind == null) {
            wind = laws.hold(rule);
            game.saveWindRule(wind.id());
        } else {
            wind.change(rule);
        }
    }

    public void tick() {
        ticks++;
        finishSlides();
        if (ticks % 20 != 0) {
            return;
        }
        for (Storm s : storms) {
            s.x += s.vx;
            s.z += s.vz;
            fall(s);
        }
        storms.removeIf(s -> s.x * s.x + s.z * s.z > 9e14 || farFromAll(s));
        showWind();
        for (UUID player : game.players().keySet()) {
            ground(player);
            roof(player);
        }
        slides();
        doors();
    }

    private boolean farFromAll(Storm s) {
        double speed = Math.hypot(s.vx, s.vz);
        return game.players().values().stream()
                .allMatch(p -> ((s.x - p.x()) * s.vx + (s.z - p.z()) * s.vz) / speed > s.depth + 2000);
    }

    /** True: (x, z) lies under the front: behind its near edge by no more than its depth. */
    private static boolean under(Storm s, double x, double z) {
        double behind = ((s.x - x) * s.vx + (s.z - z) * s.vz) / Math.hypot(s.vx, s.vz);
        return behind >= 0 && behind <= s.depth;
    }

    private void fall(Storm s) {
        game.curtain(Place.of(game.world(), null, s.x, CLOUD_Y, s.z), s.vx, s.vz, s.snow);
        Map<Long, double[]> cells = new HashMap<>();
        for (Place p : game.players().values()) {
            for (int i = -REACH; i < REACH; i++) {
                for (int j = -REACH; j < REACH; j++) {
                    long cx = (long) Math.floor(p.x() / CELL) + i, cz = (long) Math.floor(p.z() / CELL) + j;
                    cells.put(cx << 32 ^ (cz & 0xffffffffL), new double[] {(cx + 0.5) * CELL, (cz + 0.5) * CELL});
                }
            }
        }
        double kg = (s.snow ? SNOW_KG_M2_S : RAIN_KG_M2_S) * CELL * CELL; // one second of one cell
        for (double[] c : cells.values()) {
            if (under(s, c[0], c[1])) {
                // A ball is the only shape: radius 4 covers most of the cell, high up, and what falls finds roofs.
                laws.give(Gift.at(Place.of(game.world(), null, c[0], CLOUD_Y, c[1]), CELL / 2, s.cause)
                        .put(s.snow ? SNOW : WATER, kg).over(1), 0);
            }
        }
    }

    private void showWind() {
        for (Place thing : game.windShown()) {
            double[] w = laws.read(thing).way("wind");
            if (!Double.isNaN(w[0])) {
                game.lean(thing, w[0], w[1], w[2]);
            }
        }
        for (Place fire : game.indoorFires()) {
            double v = laws.read(fire).get("wind");
            if (!Double.isNaN(v)) {
                game.flameHeight(fire, Math.max(0.25, 1 - v / 10));
            }
        }
    }

    private void ground(UUID player) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
        boolean dry = game.sunny();
        for (Place block : game.ground(player)) {
            double water = laws.read(block).get("lies/" + WATER);
            if (Double.isNaN(water)) {
                continue;
            }
            game.mud(block, water > 2); // 2 mm of standing water turns a path to mud
            if (dry && water > 0) {
                laws.give(Gift.at(block, 0.5, cause).put(WATER, -DRY_KG_M2_S).over(1), 0);
            }
        }
    }

    private void roof(UUID player) {
        Place roof = game.roof(player);
        Place head = game.players().get(player);
        boolean rain = storms.stream().anyMatch(s -> !s.snow && under(s, head.x(), head.z()));
        if (roof == null || !rain) {
            game.drumming(player, 0);
            return;
        }
        String matter = laws.read(roof).text("matter");
        double loud = matter.contains("iron") || matter.contains("copper") ? 1
                : matter.contains("wool") || matter.contains("straw") || matter.contains("hay") ? 0.2 : 0.5;
        game.drumming(player, loud);
    }

    private void slides() {
        for (Slope slope : game.steepRoofs()) {
            double snow = laws.read(slope.block()).get("lies/" + SNOW);
            if (snow > SLIDES_KG) {
                Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
                Deed taken = laws.give(Gift.at(slope.block(), 0.5, cause).put(SNOW, -snow), 0);
                sliding.add(new Sliding(taken, slope, ticks));
            }
        }
    }

    /** What was really taken off goes back a tick later, moving downhill: 6 m/s after a few metres of roof. */
    private void finishSlides() {
        sliding.removeIf(s -> {
            double kg = -s.taken().moved(SNOW);
            if (kg <= 0) {
                return ticks - s.born() > 40; // someone else took it first
            }
            Slope at = s.slope();
            Place b = at.block();
            Place edge = Place.of(b.world(), b.frame(), b.x() + at.downX(), b.y(), b.z() + at.downZ());
            laws.give(Gift.at(edge, 0.5, s.taken().cause())
                    .put(SNOW, kg).push(kg * 6 * at.downX(), -kg * 4, kg * 6 * at.downZ()), 0);
            return true;
        });
    }

    /** Blizzard through an open door: 2 m2 of doorway facing the wind lets its share of snow in. */
    private void doors() {
        for (Doorway door : game.openDoors()) {
            Reading r = laws.read(door.inside());
            for (Storm s : storms) {
                double in = s.vx * door.inX() + s.vz * door.inZ();
                if (s.snow && in > 0 && r.known() && under(s, door.inside().x(), door.inside().z())) {
                    double kg = 0.02 * in; // game rule: 2 g/m3 of blown snow through 2 m2, five times over
                    laws.give(Gift.at(door.inside(), 0.5, s.cause)
                            .put(SNOW, kg).push(kg * in * door.inX(), 0, kg * in * door.inZ()).over(1), 0);
                    // The cold that comes in with it: 2 m2 * in m/s * 1.3 kg/m3 * 1005 J/kgK * 20 K.
                    laws.give(Gift.at(door.inside(), 1.5, s.cause).heat(-52_000 * in).over(1), 0);
                }
            }
        }
    }
}
