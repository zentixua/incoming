package felix;

import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.News;
import ua.zentix.laws.v1.Place;

/** Guns: a bullet is a few grams of loose lead given a momentum; flight, drop, penetration and harm are the library's. */
public final class IronsightsMod {
    public interface IronsightsGame {
        Place eye(UUID player);
        double[] look(UUID player);                       // unit vector
        List<UUID> players();
        /** First block on the straight line, or null. */
        Hit ray(Place from, double[] dir, double range);
        boolean takeRound(UUID player, Gun gun);          // magazine bookkeeping
        boolean reload(UUID player, Gun gun);             // turns empty cases and powder into rounds
        void action(UUID player, Gun gun, String part);   // bolt, hammer, cylinder animation
        void recoil(UUID player, double newtonSeconds);
        void muzzleFlash(Place at, double[] dir);
        void sound(UUID listener, String id, Place from, double volume);
        void sparks(Place at);
        void splash(Place at);
        void ejectCase(Place at, double[] velocity);      // a game item: falls, can be picked up
        double barrelWater(Place barrel);                 // kg, and the barrel is emptied of it
        void primeTnt(Place at, UUID by);
    }

    /** What a ray met: the block's id, where, how far, and the face's outward normal. */
    public record Hit(String block, Place at, double distance, double[] normal, boolean water) {}

    /** Bullet kg and muzzle m/s of the real cartridges (.30-06; .44 Magnum); propellant kg likewise. */
    public enum Gun {
        RIFLE(0.0095, 820, 0.0032, 24), REVOLVER(0.0156, 430, 0.0014, 10);
        final double bullet, speed, powder; final int cycle;
        Gun(double bullet, double speed, double powder, int cycle) {
            this.bullet = bullet; this.speed = speed; this.powder = powder; this.cycle = cycle;
        }
    }

    private static final String MOD = "ironsights";
    private static final double SOUND = 343;

    private record Later(long at, Runnable run) {}

    private final Laws laws;
    private final IronsightsGame game;
    private final PriorityQueue<Later> later = new PriorityQueue<>((a, b) -> Long.compare(a.at, b.at));
    private final Map<UUID, Long> readyAt = new ConcurrentHashMap<>();
    private final Map<UUID, Place> shotFrom = new ConcurrentHashMap<>(); // by cause id
    private final java.util.Set<String> primed = ConcurrentHashMap.newKeySet();
    private long now;

    public IronsightsMod(Laws laws, IronsightsGame game) {
        this.laws = laws;
        this.game = game;
        laws.hear("struck", this::met);
        laws.hear("broken", this::met);
    }

    public boolean fire(UUID player, Gun gun) {
        if (now < readyAt.getOrDefault(player, 0L) || !game.takeRound(player, gun)) return false;
        readyAt.put(player, now + gun.cycle);
        double[] dir = game.look(player);
        Place muzzle = along(game.eye(player), dir, 0.8);
        UUID shot = UUID.randomUUID();
        Cause cause = Cause.of(MOD, shot, player).spares(player.toString());
        shotFrom.put(shot, muzzle);
        after(1200, () -> shotFrom.remove(shot));

        double momentum = gun.bullet * gun.speed;
        laws.give(Gift.at(muzzle, 0, cause).put("lead", gun.bullet)
                .push(dir[0] * momentum, dir[1] * momentum, dir[2] * momentum), 0);
        // Muzzle blast: propellant holds about 3.7 MJ/kg, about 30 % leaves the muzzle as hot gas.
        laws.give(Gift.at(muzzle, 0, cause).heat(gun.powder * 3.7e6 * 0.3), 0);

        game.action(player, gun, "fire");
        game.recoil(player, momentum);
        game.muzzleFlash(muzzle, dir);
        hearShot(muzzle, dir, gun);
        glance(muzzle, dir, gun, cause);
        after(gun.cycle / 2, () -> {
            game.action(player, gun, "cycle");
            // 12 g brass case thrown right and up at a few m/s.
            game.ejectCase(along(game.eye(player), dir, 0.3), new double[] {-dir[2] * 2.5, 2.0, dir[0] * 2.5});
        });
        return true;
    }

    public boolean reload(UUID player, Gun gun) {
        if (!game.reload(player, gun)) return false;
        game.action(player, gun, "reload");
        readyAt.put(player, now + 50);
        return true;
    }

    /** The game calls this when an ejected case lands. */
    public void caseLanded(Place at, String block) {
        if (block.endsWith("_wool") || block.endsWith("_carpet")) return;
        for (UUID p : game.players()) {
            double d = distance(game.eye(p), at);
            if (d < 16) game.sound(p, "ironsights:case_clink", at, 1 - d / 16);
        }
    }

    /** Flash at once; crack of a supersonic bullet as it passes; the report at the speed of sound. */
    private void hearShot(Place muzzle, double[] dir, Gun gun) {
        for (UUID p : game.players()) {
            Place ear = game.eye(p);
            if (!ear.world().equals(muzzle.world())) continue;
            double d = distance(muzzle, ear);
            after(seconds(d / SOUND), () -> game.sound(p, "ironsights:report", muzzle, Math.min(1, 50 / Math.max(d, 1))));
            double s = (ear.x() - muzzle.x()) * dir[0] + (ear.y() - muzzle.y()) * dir[1] + (ear.z() - muzzle.z()) * dir[2];
            double miss = Math.sqrt(Math.max(0, d * d - s * s));
            if (gun.speed <= SOUND || s <= 0 || miss > 30) continue;
            Place near = along(muzzle, dir, s);
            double mach = SOUND / gun.speed;
            double at = s / gun.speed + miss * Math.sqrt(1 - mach * mach) / SOUND;
            after(seconds(at), () -> game.sound(p, "ironsights:crack", near, 1 - miss / 30));
        }
    }

    /**
     * The library does not say it bounces or splashes anything, and tells nothing of a bullet in flight: so a straight line
     * from the muzzle (drop left out) finds metal met at a shallow angle, where a second, slower piece of lead is said
     * ahead with the reflected velocity, and water, where a splash is drawn.
     */
    private void glance(Place muzzle, double[] dir, Gun gun, Cause cause) {
        Hit hit = game.ray(muzzle, dir, 600);
        if (hit == null) return;
        double time = hit.distance() / gun.speed;
        if (hit.water()) {
            after(seconds(time), () -> game.splash(hit.at()));
            return;
        }
        if (!hit.block().endsWith("iron_block") && !hit.block().endsWith("anvil")) return;
        double[] n = hit.normal();
        double into = dir[0] * n[0] + dir[1] * n[1] + dir[2] * n[2]; // negative
        if (-into > Math.sin(Math.toRadians(20))) return;            // steeper than 20 degrees: it stops
        double[] out = new double[3];
        for (int i = 0; i < 3; i++) out[i] = (dir[i] - into * n[i]) * 0.7 - into * n[i] * 0.3; // keeps 70 % along, 30 % off
        Place from = along(hit.at(), n, 0.6);
        double m = gun.bullet * 0.8 * gun.speed;
        laws.give(Gift.at(from, 0, cause).put("lead", gun.bullet * 0.8).push(out[0] * m, out[1] * m, out[2] * m), time);
        // The bullet itself goes on into the metal: the lead of the ricochet is a second one, a fiction.
        after(seconds(time), () -> game.sparks(hit.at()));
    }

    private void met(News news) {
        if (!news.cause().mod().equals(MOD)) return;
        String was = news.text("was");
        if (was.contains("iron_block") || was.contains("anvil")) game.sparks(news.at());
        Place at = news.at();
        // "struck" and "broken" may both tell of one block: one charge.
        if (was.contains("tnt") && primed.add(at.world() + " " + at.x() + " " + at.y() + " " + at.z() + " " + news.cause().id())) {
            game.primeTnt(at, news.cause().player());
        }
        if (was.contains("barrel")) leak(news);
    }

    private void leak(News news) {
        double kg = game.barrelWater(news.at());
        Place gun = shotFrom.get(news.cause().id());
        if (kg <= 0 || gun == null) return;
        Place b = news.at();
        double dx = gun.x() - b.x(), dz = gun.z() - b.z();
        double len = Math.max(Math.hypot(dx, dz), 1e-6);
        // The block next to the barrel on the shooter's side; a 1 cm hole under 0.5 m of water lets out about 0.2 kg/s.
        Place hole = Place.of(b.world(), b.frame(), b.x() + Math.round(dx / len), b.y(), b.z() + Math.round(dz / len));
        laws.give(Gift.at(hole, 0, news.cause()).put("water", kg).over(kg / 0.2), 0);
    }

    public void tick() {
        now++;
        while (true) {
            Runnable run;
            synchronized (later) {
                if (later.isEmpty() || later.peek().at > now) return;
                run = later.poll().run;
            }
            run.run();
        }
    }

    private void after(long ticks, Runnable run) {
        synchronized (later) { later.add(new Later(now + ticks, run)); }
    }

    private static long seconds(double s) { return Math.round(s * 20); }

    private static Place along(Place p, double[] d, double m) {
        return Place.of(p.world(), p.frame(), p.x() + d[0] * m, p.y() + d[1] * m, p.z() + d[2] * m);
    }

    private static double distance(Place a, Place b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }
}
