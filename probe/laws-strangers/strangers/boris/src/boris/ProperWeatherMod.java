package boris;

import java.util.*;
import ua.zentix.laws.v1.*;

/** Fronts that travel, wet and snow the land, and leave traces. */
public final class ProperWeatherMod {
    public interface ProperWeatherGame {
        String world();
        List<Place> players();
        /** Ground and path blocks near players that are open to the sky. */
        List<Place> openGround();
        boolean isPath(Place block);
        boolean isMud(Place block);
        void setPath(Place block, boolean mud);
        boolean sunny();
        /** The first solid block over a player's head, or null. */
        Place roofAbove(Place player);
        List<Place> hearths();
        /** Blocks of snowy slopes, each with the unit direction downhill. */
        List<Slope> snowySlopes();
        void showCurtain(double x, double z, double dirX, double dirZ, double halfWidth);
        /** Banners, leaves, smoke and sails drawn with this wind. */
        void showWind(Place at, double[] wind);
        void sound(Place at, String name, float volume);
    }

    public record Slope(Place block, double downX, double downZ) {}

    private static final String MOD = "properweather";
    private static final double SKY = 192;          // m, vanilla cloud height
    private static final double CELL = 16;          // m, one cloud cell: a chunk
    private static final int ACROSS = 8;            // cells across the front
    private static final int DEEP = 8;              // cells from its front edge to its back
    private static final double RAIN = 20.0 / 3600; // kg/m2/s: heavy rain, 20 mm/h
    private static final double SNOWFALL = 5.0 / 3600; // kg/m2/s: heavy snow, 5 mm/h water

    private final Laws laws;
    private final ProperWeatherGame game;
    private final Random random = new Random();
    private final List<Deed> cells = new ArrayList<>();
    private Deed wind;
    private Cause storm;
    private boolean snow;
    private double x, z, vx, vz;
    private int stayed;
    private long ticks, calmUntil = 2400;

    public ProperWeatherMod(Laws laws, ProperWeatherGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed old : laws.deeds(MOD)) old.end();
    }

    public void tick() {
        ticks++;
        if (storm == null && ticks >= calmUntil && !game.players().isEmpty()) arrive();
        if (storm != null && ticks % 20 == 0) travel();
        if (ticks % 20 == 0) ground();
        if (ticks % 10 == 0) shelter();
        if (ticks % 100 == 0) { slides(); hearths(); }
    }

    private void arrive() {
        Place home = game.players().get(0);
        double from = random.nextDouble() * 2 * Math.PI;
        double speed = 4 + random.nextDouble() * 10;   // m/s, moderate breeze to near gale
        vx = -Math.cos(from) * speed;
        vz = -Math.sin(from) * speed;
        x = home.x() - vx * 180;                       // 3 minutes away
        z = home.z() - vz * 180;
        stayed = 0;
        Place ground = Place.of(game.world(), null, home.x(), home.y(), home.z());
        double warmth = laws.read(ground).get("warmth");
        snow = warmth < 274;                           // K; NaN counts as rain
        storm = Cause.of(MOD, UUID.randomUUID(), null);
        double kgPerCell = (snow ? SNOWFALL : RAIN) * CELL * CELL;
        for (int i = 0; i < ACROSS * DEEP; i++) {
            cells.add(laws.give(cell(i, kgPerCell), 0));
        }
        wind = laws.hold(windRule());
    }

    private Gift cell(int i, double kgPerSecond) {
        double speed = Math.hypot(vx, vz);
        double side = (i % ACROSS - (ACROSS - 1) / 2.0) * CELL;
        double back = (i / ACROSS) * CELL;
        Place at = Place.of(game.world(), null, x - (vz * side + vx * back) / speed, SKY,
                z + (vx * side - vz * back) / speed);
        // radius 9: a disc of about the cell's 256 m2
        return Gift.at(at, 9, storm).put(snow ? "snow" : "water", kgPerSecond).steady();
    }

    private Rule windRule() {
        return Rule.at(Place.of(game.world(), null, x, 80, z), 200, storm).plus("wind", vx, 0, vz);
    }

    private void travel() {
        Place home = game.players().isEmpty() ? null : game.players().get(0);
        double speed = Math.hypot(vx, vz);
        // Over the base the cloud lingers for ten minutes, then moves on; the wind stays.
        boolean over = home != null && (home.x() - x) * vx + (home.z() - z) * vz < speed * 32 && stayed < 600;
        if (over) stayed++;
        x += over ? vx * 0.01 : vx;
        z += over ? vz * 0.01 : vz;
        double kg = (snow ? SNOWFALL : RAIN) * CELL * CELL;
        for (int i = 0; i < cells.size(); i++) cells.get(i).change(cell(i, kg));
        wind.change(windRule());
        game.showCurtain(x, z, vx / speed, vz / speed, ACROSS * CELL / 2);
        if (home != null && (home.x() - x) * vx + (home.z() - z) * vz < -speed * 600) leave();
    }

    private void leave() {
        cells.forEach(Deed::end);
        cells.clear();
        wind.end();
        storm = null;
        calmUntil = ticks + 12000;
    }

    /** Puddles dry in the sun, paths turn to mud and back. */
    private void ground() {
        Cause sun = Cause.of(MOD, UUID.randomUUID(), null);
        for (Place block : game.openGround()) {
            Reading r = laws.read(block);
            if (!r.known()) continue;
            double water = r.get("lies/water");
            if (storm == null && game.sunny() && water > 0) {
                // 0.5 mm of water an hour of full sun is typical; sped up 20 times for the game
                laws.give(Gift.at(block, 0, sun).put("water", -10.0 / 3600), 0);
            }
            if (game.isPath(block) && water > 2) mud(block, true, sun);
            else if (game.isMud(block) && !(water > 0.2)) mud(block, false, sun);
        }
        for (Place p : game.players()) game.showWind(p, laws.read(p).way("wind"));
    }

    private void mud(Place block, boolean wet, Cause by) {
        game.setPath(block, wet);
        laws.touched(block, block, by);
    }

    /** The library keeps rain off whatever is roofed; only the drumming is ours. */
    private void shelter() {
        if (storm == null || snow) return;
        for (Place player : game.players()) {
            Place roof = game.roofAbove(player);
            if (roof == null) continue;
            Reading r = laws.read(roof);
            if (!r.known() || !(r.get("lies/water") > 0)) continue;
            String matter = r.text("matter");
            float volume = matter.contains("iron") || matter.contains("copper") ? 1.0f
                    : matter.contains("wool") || matter.contains("hay") ? 0.15f : 0.5f;
            game.sound(roof, "drumming", volume);
        }
    }

    /** Deep snow that has begun to thaw loses strength and is nudged downhill; the fall is the library's. */
    private void slides() {
        for (Slope slope : game.snowySlopes()) {
            Reading r = laws.read(slope.block());
            if (!r.known()) continue;
            double lies = r.get("lies/snow");
            if (!(lies > 150) || !(r.get("warmth") > 272)) continue; // 0.5 m of settled snow at 300 kg/m3
            Cause slide = Cause.of(MOD, UUID.randomUUID(), null);
            laws.hold(Rule.at(slope.block(), 3, slide).times("bears/snow", 0.2).sticks().over(5));
            double momentum = lies * 9 * 2;  // kg/m2 over a 3x3 m slab, started at 2 m/s
            laws.give(Gift.at(slope.block(), 2, slide).push(slope.downX() * momentum, 0, slope.downZ() * momentum), 1);
        }
    }

    /** Snow blown onto a fire takes its heat: 334 kJ to melt a kilogram. */
    private void hearths() {
        for (Place hearth : game.hearths()) {
            Reading r = laws.read(hearth);
            if (!r.known() || !(r.get("lies/snow") > 0)) continue;
            double kg = Math.min(1, r.get("lies/snow"));
            Cause melt = Cause.of(MOD, UUID.randomUUID(), null);
            laws.give(Gift.at(hearth, 0, melt).heat(-334_000 * kg).over(5), 0);
        }
    }
}
