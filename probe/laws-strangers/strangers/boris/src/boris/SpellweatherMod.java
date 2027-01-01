package boris;

import java.util.*;
import ua.zentix.laws.v1.*;

/** Cold, heat, lightness, weight and wind. */
public final class SpellweatherMod {
    public interface SpellweatherGame {
        String world();
        /** Eye of a player, and the unit direction they look in. */
        Place eye(UUID player);
        double[] look(UUID player);
        /** What the player looks at within reach: a creature or craft gives a place in its own frame. */
        Place target(UUID player, double reach);
        /** Machines and carts of other mods near a place. */
        List<Place> machines(Place near);
        void setMachineSpeed(Place machine, double factor);
        void picture(Place at, String name);
        void sound(Place at, String name);
    }

    public enum Spell { COLD, HEAT, LIGHTNESS, WEIGHT, WIND }

    private static final String MOD = "spellweather";
    private static final double FREEZE_BLOCK = 334e6;  // J, latent heat of 1 m3 of water
    private static final long MARK_TICKS = 3 * 24000;  // three days

    private static final class Stream {
        final Spell spell;
        final double power;
        Deed deed;
        Stream(Spell spell, double power) { this.spell = spell; this.power = power; }
    }

    private record Path(UUID caster, Place start, double[] dir, Cause cause, long from) {}

    private final Laws laws;
    private final SpellweatherGame game;
    private final Map<UUID, Stream> streams = new HashMap<>();
    private final List<Path> paths = new ArrayList<>();
    private final Map<String, Integer> use = new HashMap<>();
    /** Share of the way from the first caster to the second at which two streams meet. */
    private final Map<String, Double> meetings = new HashMap<>();
    private long ticks;

    public SpellweatherMod(Laws laws, SpellweatherGame game) {
        this.laws = laws;
        this.game = game;
        // Nothing is ended here: a held stream's gift sleeps after a start, and the rules of a mark hold on
        // until their time is up. A Deed does not say which it is.
    }

    public void cast(UUID player, Spell spell) {
        Cause cause = Cause.of(MOD, UUID.randomUUID(), player).spares(player.toString());
        Place at = game.target(player, 30);
        if (at == null) return;
        switch (spell) {
            case COLD -> {
                shock(at, cause);
                paths.add(new Path(player, at, game.look(player), cause, ticks));
            }
            case HEAT -> laws.give(Gift.at(at, 1, cause).heat(FREEZE_BLOCK).over(3), 0);
            case LIGHTNESS -> {
                laws.hold(Rule.at(at, reach(at), cause).times("density", 0.01).times("shear", 0.05).sticks().over(20));
            }
            case WEIGHT -> laws.hold(Rule.at(at, reach(at), cause).times("density", 5).sticks().over(20));
            case WIND -> {
                double[] d = game.look(player);
                laws.hold(Rule.at(at, 4, cause).plus("wind", d[0] * 20, d[1] * 20, d[2] * 20).over(4)); // 20 m/s: a gale
            }
        }
        mark(at);
    }

    /** A creature or craft: radius 0 so the floor under it is left alone. */
    private double reach(Place at) { return at.frame() != null ? 0 : 1.2; }

    /** Cold on very hot stone or lava cracks it. Thermal shock is not a law of the library, so the mod says it. */
    private void shock(Place at, Cause cause) {
        Reading r = laws.read(at);
        if (!r.known() || !(r.get("warmth") > 600)) return;
        laws.hold(Rule.at(at, 0, cause).times("pull", 0.02).times("shear", 0.02).over(2));
        laws.give(Gift.at(at, 0, cause).heat(2e6), 0); // the bang: half a kilogram of TNT
        game.sound(at, "crack");
    }

    /** A held stream of cold or heat. */
    public void startStream(UUID player, Spell spell, double power) {
        if (spell != Spell.COLD && spell != Spell.HEAT) return;
        stopStream(player);
        Stream s = new Stream(spell, power);
        Cause cause = Cause.of(MOD, UUID.randomUUID(), player).spares(player.toString());
        s.deed = laws.give(head(player, s, 8, cause), 0);
        streams.put(player, s);
    }

    public void stopStream(UUID player) {
        Stream s = streams.remove(player);
        if (s != null) s.deed.end();
        meetings.keySet().removeIf(k -> k.contains(player.toString()));
    }

    private Gift head(UUID player, Stream s, double distance, Cause cause) {
        Place eye = game.eye(player);
        double[] d = game.look(player);
        Place at = Place.of(eye.world(), null, eye.x() + d[0] * distance, eye.y() + d[1] * distance, eye.z() + d[2] * distance);
        double watts = 20e6 * s.power * (s.spell == Spell.COLD ? -1 : 1);
        return Gift.at(at, 1, cause).heat(watts).steady();
    }

    public void tick() {
        ticks++;
        if (ticks % 2 == 0) duels();
        if (ticks % 4 == 0) grow();
        if (ticks % 20 == 0) machines();
    }

    private void duels() {
        Set<UUID> met = new HashSet<>();
        List<UUID> casters = new ArrayList<>(streams.keySet());
        for (int i = 0; i < casters.size(); i++) {
            for (int j = i + 1; j < casters.size(); j++) {
                UUID a = casters.get(i), b = casters.get(j);
                Stream sa = streams.get(a), sb = streams.get(b);
                if (sa.spell == sb.spell || !facing(a, b)) continue;
                String key = a + "/" + b;
                double m = meetings.getOrDefault(key, 0.5);
                m = Math.clamp(m + (sa.power - sb.power) / (sa.power + sb.power) * 0.01, 0.05, 0.95);
                meetings.put(key, m);
                Place pa = game.eye(a), pb = game.eye(b);
                Place fog = Place.of(pa.world(), null, pa.x() + (pb.x() - pa.x()) * m,
                        pa.y() + (pb.y() - pa.y()) * m, pa.z() + (pb.z() - pa.z()) * m);
                double length = distance(pa, pb);
                sa.deed.change(head(a, sa, length * m, sa.deed.cause()));
                sb.deed.change(head(b, sb, length * (1 - m), sb.deed.cause()));
                laws.give(Gift.at(fog, 2, sa.deed.cause()).put("steam", 0.5), 0); // 5 kg/s of vapour
                met.add(a);
                met.add(b);
            }
        }
        streams.forEach((p, s) -> {
            if (!met.contains(p)) s.deed.change(head(p, s, 8, s.deed.cause()));
        });
    }

    private boolean facing(UUID a, UUID b) {
        Place pa = game.eye(a), pb = game.eye(b);
        double len = distance(pa, pb);
        if (len < 2 || len > 30) return false;
        double[] da = game.look(a), db = game.look(b);
        double[] ab = {(pb.x() - pa.x()) / len, (pb.y() - pa.y()) / len, (pb.z() - pa.z()) / len};
        return dot(da, ab) > 0.95 && dot(db, ab) < -0.95;
    }

    private static double dot(double[] a, double[] b) { return a[0] * b[0] + a[1] * b[1] + a[2] * b[2]; }

    private static double distance(Place a, Place b) {
        return Math.sqrt(Math.pow(a.x() - b.x(), 2) + Math.pow(a.y() - b.y(), 2) + Math.pow(a.z() - b.z(), 2));
    }

    /** The ice grows outward from the hit, one block every 0.2 s, 10 blocks. */
    private void grow() {
        for (Iterator<Path> it = paths.iterator(); it.hasNext(); ) {
            Path p = it.next();
            long step = (ticks - p.from()) / 4;
            if (step >= 10) { it.remove(); continue; }
            Place at = Place.of(p.start().world(), p.start().frame(), p.start().x() + p.dir()[0] * step,
                    p.start().y(), p.start().z() + p.dir()[2] * step);
            laws.give(Gift.at(at, 0, p.cause()).heat(-2 * FREEZE_BLOCK).over(1), 0);
        }
    }

    /** Much magic in one 8 m cell leaves it marked: pebbles hang and frost stays. */
    private void mark(Place at) {
        if (at.frame() != null) return;
        String key = (int) Math.floor(at.x() / 8) + "," + (int) Math.floor(at.y() / 8) + "," + (int) Math.floor(at.z() / 8);
        if (use.merge(key, 1, Integer::sum) != 12) return;
        Cause cause = Cause.of(MOD, UUID.randomUUID(), null);
        double seconds = MARK_TICKS / 20.0;
        laws.hold(Rule.at(at, 4, cause).times("weight", 0).sticks().over(seconds));
        // No rule can keep a block cold, so a steady cold stands in. It sleeps after a restart.
        laws.give(Gift.at(at, 4, cause).heat(-50_000).steady(), 0);
        game.picture(at, "frost_mark");
    }

    /** What other mods' machines do with cold is theirs and the game's; the library only tells the warmth. */
    private void machines() {
        for (Path p : paths) {
            for (Place m : game.machines(p.start())) {
                double warmth = laws.read(m).get("warmth");
                if (Double.isNaN(warmth)) continue;
                game.setMachineSpeed(m, Math.clamp((warmth - 200) / 73, 0, 1)); // stops at 200 K, full from 273 K
            }
        }
    }
}
