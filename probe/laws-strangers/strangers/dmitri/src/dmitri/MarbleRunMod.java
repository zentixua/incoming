package dmitri;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;

public final class MarbleRunMod {
    public interface MarbleRunGame {
        /** What a ball of this radius at this spot overlaps in the blocks' real collision shapes; empty: nothing. */
        List<Touch> touches(Place centre, double radius);
        /** Ring a note block, press a plate, open a gate, tip a seesaw. Returns the blocks it changed. */
        List<Place> hit(Place block, double speed);
        void show(UUID marble, Place at);
        void placeBlock(UUID player, Place at);
        void note(UUID player, String text);
    }

    /** One contact: the unit normal out of the block, how deep, the block, and its surface from vanilla's block. */
    public record Touch(double nx, double ny, double nz, double depth, Place block, double bounce, double roll) { }

    /** Surfaces the game should answer with: {@code roll} is rolling resistance, {@code bounce} restitution. */
    public static double[] surface(String block) {
        return switch (block) {
            case "ice", "packed_ice", "blue_ice" -> new double[] {0.5, 0.005};
            case "wool" -> new double[] {0.2, 0.15};
            case "slime_block" -> new double[] {0.9, 0.05};
            case "honey_block" -> new double[] {0.0, 0.8};
            default -> new double[] {0.4, 0.02};
        };
    }

    public enum Kind {
        GLASS(2500), IRON(7870), WOOD(600); // kg/m3

        final double density;

        Kind(double density) {
            this.density = density;
        }
    }

    private static final String MOD = "marble_run";
    private static final double R = 0.3;
    private static final int SUBSTEPS = 10; // 5 ms: at 20 m/s a step is 0.1 m, less than the radius

    private static final class Marble {
        final UUID id;
        final double mass;
        final String world;
        double x, y, z, vx, vy, vz;
        Place last; // the block last rolled on

        Marble(UUID id, Kind kind, Place at) {
            this.id = id;
            this.mass = kind.density * 4 / 3 * Math.PI * R * R * R;
            this.world = at.world();
            x = at.x();
            y = at.y();
            z = at.z();
        }

        Place place() {
            return Place.of(world, null, x, y, z);
        }
    }

    private final Laws laws;
    private final MarbleRunGame game;
    private final Map<UUID, Marble> marbles = new LinkedHashMap<>(); // join order: same order every run
    private final List<UUID> placed = new ArrayList<>();
    private boolean racing, lastRound;

    public MarbleRunMod(Laws laws, MarbleRunGame game) {
        this.laws = laws;
        this.game = game;
    }

    public void join(UUID player, Kind kind, Place start) {
        marbles.put(player, new Marble(player, kind, start));
        game.show(player, start);
    }

    public void race(boolean last) {
        racing = true;
        lastRound = last;
        placed.clear();
    }

    public void stop() {
        racing = false;
    }

    /** True: the block went in. */
    public boolean place(UUID player, Place at) {
        if (racing && (!lastRound || placed.contains(player))) {
            game.note(player, "Hands off: the marbles are rolling");
            return false;
        }
        double bx = Math.floor(at.x()), by = Math.floor(at.y()), bz = Math.floor(at.z());
        for (Marble m : marbles.values()) {
            boolean over = m.x > bx - R && m.x < bx + 1 + R && m.z > bz - R && m.z < bz + 1 + R
                    && m.y > by - R && m.y < by + 2;
            if (racing && over) {
                game.note(player, "Not on a marble");
                return false;
            }
        }
        placed.add(player);
        game.placeBlock(player, at);
        laws.touched(at, at, Cause.of(MOD, UUID.randomUUID(), player));
        return true;
    }

    public void tick() {
        if (!racing) {
            return;
        }
        double dt = 0.05 / SUBSTEPS;
        for (int i = 0; i < SUBSTEPS; i++) {
            for (Marble m : marbles.values()) {
                roll(m, dt);
            }
            collide();
        }
        marbles.values().forEach(m -> game.show(m.id, m.place()));
    }

    private void roll(Marble m, double dt) {
        double[] g = laws.read(m.place()).way("weight");
        if (Double.isNaN(g[0])) {
            return; // not in memory: the marble waits rather than falls through
        }
        m.vx += g[0] * dt;
        m.vy += g[1] * dt;
        m.vz += g[2] * dt;
        m.x += m.vx * dt;
        m.y += m.vy * dt;
        m.z += m.vz * dt;
        boolean rolled = false;
        for (Touch t : game.touches(m.place(), R)) {
            m.x += t.nx() * t.depth();
            m.y += t.ny() * t.depth();
            m.z += t.nz() * t.depth();
            double vn = m.vx * t.nx() + m.vy * t.ny() + m.vz * t.nz();
            if (vn >= 0) {
                continue;
            }
            double back = -vn > 0.8 ? 1 + t.bounce() : 1; // slow contact rests, fast contact bounces
            m.vx -= back * vn * t.nx();
            m.vy -= back * vn * t.ny();
            m.vz -= back * vn * t.nz();
            if (!rolled) { // once a step, however many blocks it rests on
                rolled = true;
                // A solid ball that rolls gets only 5/7 of the pull along the slope: take the other 2/7 back.
                double gn = g[0] * t.nx() + g[1] * t.ny() + g[2] * t.nz();
                m.vx -= 2.0 / 7 * (g[0] - gn * t.nx()) * dt;
                m.vy -= 2.0 / 7 * (g[1] - gn * t.ny()) * dt;
                m.vz -= 2.0 / 7 * (g[2] - gn * t.nz()) * dt;
                double speed = Math.sqrt(m.vx * m.vx + m.vy * m.vy + m.vz * m.vz);
                if (speed > 0) {
                    double keep = Math.max(0, speed - t.roll() * Math.abs(gn) * dt) / speed;
                    m.vx *= keep;
                    m.vy *= keep;
                    m.vz *= keep;
                }
            }
            Place b = t.block();
            // A knock, or rolling on to another block: a resting marble must not ring a note block 200 times a second.
            if (-vn > 0.8 || m.last == null || b.x() != m.last.x() || b.y() != m.last.y() || b.z() != m.last.z()) {
                m.last = b;
                Cause cause = Cause.of(MOD, m.id, m.id);
                for (Place changed : game.hit(b, -vn)) {
                    laws.touched(changed, changed, cause);
                }
            }
        }
    }

    private void collide() {
        List<Marble> all = new ArrayList<>(marbles.values());
        for (int i = 0; i < all.size(); i++) {
            for (int j = i + 1; j < all.size(); j++) {
                Marble a = all.get(i), b = all.get(j);
                double dx = b.x - a.x, dy = b.y - a.y, dz = b.z - a.z;
                double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (d >= 2 * R || d == 0 || !a.world.equals(b.world)) {
                    continue;
                }
                double nx = dx / d, ny = dy / d, nz = dz / d;
                double closing = (a.vx - b.vx) * nx + (a.vy - b.vy) * ny + (a.vz - b.vz) * nz;
                if (closing <= 0) {
                    continue;
                }
                double impulse = 1.9 * closing / (1 / a.mass + 1 / b.mass); // restitution 0.9
                a.vx -= impulse / a.mass * nx;
                a.vy -= impulse / a.mass * ny;
                a.vz -= impulse / a.mass * nz;
                b.vx += impulse / b.mass * nx;
                b.vy += impulse / b.mass * ny;
                b.vz += impulse / b.mass * nz;
            }
        }
    }
}
