package edith;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Gift;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;
import ua.zentix.laws.v1.Rule;

/** 7. Five spells. Each is one plain amount or number; what comes of it, alone or with another, is the library's. */
public final class SpellweatherMod {

    public enum Spell { COLD, HEAT, WIND, LIGHTNESS, WEIGHT }

    /** What a caster looks at. {@code body}: a creature, cart or craft, or null. {@code block}: the middle of the block hit, or null in empty air. */
    public record Aim(Place block, UUID body, double distance, boolean water) {}

    public interface SpellweatherGame {
        String world();
        boolean online(UUID player);
        double[] eyes(UUID player);
        /** Of length 1. */
        double[] look(UUID player);
        /** Water counts as a hit. */
        Aim aim(UUID player, double reach);
        /** The middles of the blocks of a loose boulder: all alike, joined, standing out of the ground; only the named one if there is none. */
        List<Place> boulder(Place block, int most);
        void beam(double[] from, double[] to, Spell spell);
        void frost(Place block, boolean on);
        void hangingPebbles(Place at, double seconds);
        /** Any block that works or turns, other mods' too. */
        boolean machine(Place block);
        /** 1: its own speed, 0: stands still. */
        void machineSpeed(Place block, double share);
        /** K inside a burning furnace or the like, whose fire only the game knows; 0: none. */
        double workingHeat(Place block);
    }

    private static final String MOD = "spellweather";
    private static final double REACH = 24;
    /** J to make ice of one block of water at 285 K: 1000 kg x (4186 x 12 K + 334 000). */
    private static final double FREEZE = 1000 * (4186 * 12 + 334_000);
    /** W into one solid block: stone holds about 2600 kg x 840 J/K = 2.2 MJ/K, so some 90 K a second. */
    private static final double SOLID = 2e8;
    /** W on a body of flesh or a cart: 80 kg x 3500 J/K, about 1 K a second. */
    private static final double BODY = 3e5;
    /** W in the air where streams meet: boils or freezes out 0.1 kg of water a second; more would be a blast. */
    private static final double AIR = 2.3e5;
    /** A share of its own density. Stone 26 kg/m3, a player 10: still heavier than air, so nothing floats away. */
    private static final double LIGHT = 0.01, HEAVY = 10;
    private static final double SPELL_SECONDS = 20;
    /** N·s: one good shove with the arms. */
    private static final double SHOVE = 150;
    /** m/s: a full gale, in which a grown person can just stand. */
    private static final double GALE = 20;
    /** Three days of the game: 3 x 24 000 ticks. */
    private static final double MARK_SECONDS = 3 * 1200;
    /** Seconds of casting in one spot of 4 m after which the place stays marked. */
    private static final double MUCH = 60;
    /** First half of the ids of what must not outlive a restart: streams and winds. Marks and lightness must. */
    private static final long FLEETING = 0x53504c4c53545245L;

    /** A block of the world as a key: Place promises no equals. */
    private record Spot(double x, double y, double z) {
        static Spot of(Place p) {
            return new Spot(Math.floor(p.x()) + 0.5, Math.floor(p.y()) + 0.5, Math.floor(p.z()) + 0.5);
        }
    }

    private final Laws laws;
    private final SpellweatherGame game;
    private final Map<UUID, Stream> streams = new HashMap<>();
    private final Map<String, Duel> duels = new HashMap<>();
    private final Map<Spot, Double> frosted = new HashMap<>();
    private final Map<Spot, Quench> quenches = new HashMap<>();
    private final Map<String, Double> used = new HashMap<>();
    private final Set<Spot> machines = new HashSet<>();
    private long now;

    public SpellweatherMod(Laws laws, SpellweatherGame game) {
        this.laws = laws;
        this.game = game;
        for (Deed d : laws.deeds(MOD)) if (d.cause().id().getMostSignificantBits() == FLEETING) d.end();
    }

    /** Cold, heat and wind flow until {@link #release}; lightness and weight are thrown once. {@code power} 1: an ordinary caster. */
    public void cast(UUID player, Spell spell, double power) {
        release(player);
        if (spell == Spell.LIGHTNESS || spell == Spell.WEIGHT) alter(player, spell, power);
        else streams.put(player, new Stream(player, spell, power));
    }

    public void release(UUID player) {
        Stream s = streams.remove(player);
        if (s != null) s.stop();
    }

    /** A push with the bare hand. */
    public void shove(UUID player) {
        Aim aim = game.aim(player, 4);
        double[] look = game.look(player);
        Cause by = Cause.of(MOD, UUID.randomUUID(), player);
        if (aim.body() != null) {
            // The axes of a body's own frame are not the world's, so the push is said in the world, where it is now.
            double[] e = game.eyes(player);
            Place at = world(e[0] + look[0] * aim.distance(), e[1] + look[1] * aim.distance(), e[2] + look[2] * aim.distance());
            laws.give(Gift.at(at, 0.5, by.spares(player.toString())).push(look[0] * SHOVE, look[1] * SHOVE, look[2] * SHOVE), 0);
        } else if (aim.block() != null) {
            laws.give(Gift.at(aim.block(), 0, by).push(look[0] * SHOVE, look[1] * SHOVE, look[2] * SHOVE), 0);
        }
    }

    public void tick() {
        now++;
        for (UUID gone : List.copyOf(streams.keySet())) if (!game.online(gone)) release(gone);
        meet();
        for (Stream s : streams.values()) s.tick();
        quenches.values().removeIf(Quench::over);
        if (now % 10 == 0) frostAndMachines();
    }

    /**
     * Density, not weight: with the weight alone gone a boulder would still be 20 t to get moving. With its density gone both go, and both come back in mid-air.
     */
    private void alter(UUID player, Spell spell, double power) {
        Aim aim = game.aim(player, REACH);
        double factor = Math.pow(spell == Spell.LIGHTNESS ? LIGHT : HEAVY, Math.min(1.5, power));
        Cause by = Cause.of(MOD, UUID.randomUUID(), player);
        if (aim.body() != null) {
            laws.hold(Rule.at(Place.of(game.world(), aim.body(), 0, 0, 0), 0.5, by).times("density", factor).over(SPELL_SECONDS));
        } else if (aim.block() != null && !aim.water()) {
            // One rule for each block: a ball would lighten the ground under the boulder too.
            for (Place block : game.boulder(aim.block(), 64)) {
                laws.hold(Rule.at(block, 0, by.spares("creatures")).times("density", factor).sticks().over(SPELL_SECONDS));
            }
        }
        if (aim.block() != null) mark(aim.block(), spell, 5);
    }

    // ---- two streams against each other ----

    private static final class Duel {
        double share = 0.5; // where they meet, from the cold one's eyes to the hot one's
        Deed fog;
        boolean seen;
        double[] at;
    }

    private void meet() {
        for (Duel d : duels.values()) d.seen = false;
        for (Stream s : streams.values()) s.stoppedAt = null;
        for (Stream cold : streams.values()) {
            if (cold.spell != Spell.COLD) continue;
            for (Stream hot : streams.values()) {
                if (hot.spell != Spell.HEAT || cold.stoppedAt != null || hot.stoppedAt != null) continue;
                double[] a = game.eyes(cold.player), b = game.eyes(hot.player), la = game.look(cold.player), lb = game.look(hot.player);
                double gap = Math.sqrt(sq(b[0] - a[0]) + sq(b[1] - a[1]) + sq(b[2] - a[2]));
                if (gap < 2 || gap > REACH) continue;
                double[] line = {(b[0] - a[0]) / gap, (b[1] - a[1]) / gap, (b[2] - a[2]) / gap};
                // Each aims at the other within 1 m: the streams are one line.
                if (miss(line, la) * gap > 1 || miss(new double[] {-line[0], -line[1], -line[2]}, lb) * gap > 1) continue;
                String key = cold.player + "/" + hot.player;
                Duel d = duels.computeIfAbsent(key, k -> new Duel());
                d.seen = true;
                d.share += (cold.power - hot.power) / (cold.power + hot.power) * 1.5 / 20 / gap; // the stronger wins at most 1.5 m a second
                if (d.share * gap < 1 || (1 - d.share) * gap < 1) continue; // pushed back into the caster: from here it strikes them
                d.at = new double[] {a[0] + line[0] * gap * d.share, a[1] + line[1] * gap * d.share, a[2] + line[2] * gap * d.share};
                cold.stoppedAt = hot.stoppedAt = d.at;
                // Vapour from the hot side, and what the cold takes out beyond what the heat brings. The fog of it is the library's.
                Gift clash = Gift.at(world(d.at[0], d.at[1], d.at[2]), 1.2, cold.cause)
                        .put("steam", 0.1 * (cold.power + hot.power)).heat(AIR * (hot.power - 2 * cold.power)).steady();
                if (d.fog == null) d.fog = laws.give(clash, 0);
                else if (now % 2 == 0) d.fog.change(clash);
            }
        }
        for (Iterator<Duel> it = duels.values().iterator(); it.hasNext(); ) {
            Duel d = it.next();
            if (d.seen) continue;
            if (d.fog != null) d.fog.end();
            it.remove();
        }
    }

    /** Sine of the angle between two directions; more than any gap when they look away from each other. */
    private static double miss(double[] a, double[] b) {
        double dot = a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
        return dot <= 0 ? 1e9 : Math.sqrt(Math.max(0, 1 - dot * dot));
    }

    // ---- a stream ----

    private final class Stream {
        final UUID player;
        final Spell spell;
        final double power;
        final Cause cause;
        final Deed[] wind = new Deed[4];
        Deed heat;
        Spot on; // the block under the stream, null for a body
        UUID body;
        double[] stoppedAt;
        double[] first; // where the path over the water begins, and its heading
        int row;

        Stream(UUID player, Spell spell, double power) {
            this.player = player;
            this.spell = spell;
            this.power = power;
            Cause by = Cause.of(MOD, new UUID(FLEETING, UUID.randomUUID().getLeastSignificantBits()), player);
            this.cause = spell == Spell.WIND ? by : by.spares(player.toString()); // one may blow oneself away
        }

        void tick() {
            double[] e = game.eyes(player), l = game.look(player);
            if (stoppedAt != null) {
                game.beam(e, stoppedAt, spell);
                rest();
                return;
            }
            Aim aim = game.aim(player, REACH);
            double d = aim.block() == null && aim.body() == null ? REACH : aim.distance();
            game.beam(e, new double[] {e[0] + l[0] * d, e[1] + l[1] * d, e[2] + l[2] * d}, spell);
            if (spell == Spell.WIND) {
                if (now % 4 == 0) gust(e, l);
            } else if (aim.body() != null) {
                warm(Place.of(game.world(), aim.body(), 0, 0, 0), aim.body(), BODY);
            } else if (aim.block() == null) {
                rest();
            } else if (spell == Spell.COLD && aim.water()) {
                rest();
                path(aim.block(), l);
            } else {
                solid(aim.block());
            }
            if (now % 20 == 0 && aim.block() != null) mark(aim.block(), spell, power);
        }

        /** The path grows from where it was hit, 3 wide, 5 rows a second. The thaw from its edges is the lake's. */
        void path(Place hit, double[] look) {
            double flat = Math.hypot(look[0], look[2]);
            if (first == null || Math.hypot(hit.x() - first[0], hit.z() - first[2]) > REACH) {
                first = new double[] {hit.x(), hit.y(), hit.z(), flat < 0.01 ? 1 : look[0] / flat, flat < 0.01 ? 0 : look[2] / flat};
                row = 0;
            }
            if (now % 4 != 0 || row >= 32 * power) return;
            for (int side = -1; side <= 1; side++) {
                Place cell = middle(first[0] + first[3] * row - first[4] * side, first[1], first[2] + first[4] * row + first[3] * side);
                // Over a second, not at once: "at once it is a blast". A tenth more than it needs: the water beside it gives warmth back.
                laws.give(Gift.at(cell, 0, cause).heat(-1.1 * FREEZE).over(1), 0);
            }
            row++;
        }

        void solid(Place block) {
            double warmth = laws.read(block).get("warmth");
            double inside = Math.max(Double.isNaN(warmth) ? 0 : warmth, game.workingHeat(block));
            if (spell == Spell.COLD) {
                quenches.computeIfAbsent(Spot.of(block), b -> new Quench(block, inside, cause));
                if (!Double.isNaN(warmth) && warmth < 273) frosted.putIfAbsent(Spot.of(block), warmth);
                if (game.machine(block)) machines.add(Spot.of(block));
            }
            // Enough is enough: 200 K is bitter frost, 1600 K is molten stone.
            if (spell == Spell.COLD ? warmth < 200 : warmth > 1600) rest();
            else warm(block, null, SOLID);
        }

        void warm(Place at, UUID body, double watts) {
            if (heat != null && Objects.equals(body == null ? Spot.of(at) : null, on) && Objects.equals(body, this.body)) return;
            Gift g = Gift.at(at, body == null ? 0 : 0.5, cause).heat((spell == Spell.COLD ? -watts : watts) * power).steady();
            if (heat == null) heat = laws.give(g, 0);
            else heat.change(g);
            on = body == null ? Spot.of(at) : null;
            this.body = body;
        }

        void gust(double[] e, double[] l) {
            double v = GALE * power;
            for (int i = 0; i < wind.length; i++) {
                double d = 3 + 4 * i; // balls of 2 m that touch: where they overlapped the wind would be double
                Rule r = Rule.at(world(e[0] + l[0] * d, e[1] + l[1] * d, e[2] + l[2] * d), 2, cause)
                        .plus("wind", l[0] * v, l[1] * v, l[2] * v).over(0.5);
                if (wind[i] == null) wind[i] = laws.hold(r);
                else wind[i].change(r);
            }
        }

        void rest() {
            if (heat != null) heat.end();
            heat = null;
            on = null;
            body = null;
        }

        void stop() {
            rest();
            for (Deed w : wind) if (w != null) w.end();
        }
    }

    // ---- cold on something hot ----

    /** Hot and suddenly cold cracks. The comments name no such law, so the tension is said as weakness, and the library breaks it by a small blast. */
    private final class Quench {
        final Place block;
        final double before;
        final Cause cause;
        final long since = now;

        Quench(Place block, double before, Cause cause) {
            this.block = block;
            this.before = before;
            this.cause = cause;
        }

        boolean over() {
            if (before < 600) return now - since > 200; // a warm stone: frost, no more
            double warmth = laws.read(block).get("warmth");
            // Stone: 30 GPa x 8e-6 /K = 0.24 MPa for each K between skin and heart, and it bears about 5 MPa of pull:
            // 20 K already crack its skin, 150 K go right through.
            if (warmth < before - 150) {
                laws.hold(Rule.at(block, 0, cause.spares("creatures")).times("pull", 0.05).times("shear", 0.05).over(1));
                // 0.2 MJ, as 50 g of TNT: a third of a litre of water on it turned to steam at once. A tick later than the weakness.
                laws.give(Gift.at(block, 0, cause).heat(2e5), 0.05);
                return true;
            }
            return now - since > 100; // the stream was taken away in time
        }
    }

    // ---- what stays ----

    private void frostAndMachines() {
        for (Iterator<Map.Entry<Spot, Double>> it = frosted.entrySet().iterator(); it.hasNext(); ) {
            Map.Entry<Spot, Double> f = it.next();
            double warmth = laws.read(place(f.getKey())).get("warmth");
            if (Double.isNaN(warmth)) continue;
            game.frost(place(f.getKey()), warmth < 273);
            if (warmth >= 273) it.remove();
        }
        // No number of the library's is the speed of a wheel, so the game is told: full at 273 K, nothing at 220 K (grease is stone there).
        machines.removeIf(m -> {
            double warmth = laws.read(place(m)).get("warmth");
            if (Double.isNaN(warmth)) return false;
            game.machineSpeed(place(m), Math.max(0, Math.min(1, (warmth - 220) / (273 - 220))));
            return warmth >= 273;
        });
    }

    private void mark(Place at, Spell spell, double seconds) {
        String spot = Math.floorDiv((int) Math.floor(at.x()), 4) + "," + Math.floorDiv((int) Math.floor(at.y()), 4) + "," + Math.floorDiv((int) Math.floor(at.z()), 4);
        if (used.merge(spot, seconds, Double::sum) < MUCH) return;
        used.put(spot, 0.0);
        Cause by = Cause.of(MOD, UUID.randomUUID(), null).spares("creatures");
        if (spell == Spell.COLD) {
            // "Will not melt" can only be said as a cold that never stops: 2 kW, what a warm day brings to one block.
            laws.give(Gift.at(at, 0, by).heat(-2000 * MARK_SECONDS).over(MARK_SECONDS), 0);
            frosted.putIfAbsent(Spot.of(at), 272.0);
        } else {
            Place above = world(at.x(), at.y() + 1.5, at.z());
            laws.hold(Rule.at(above, 1.2, by).times("weight", 0).over(MARK_SECONDS));
            // 5 kg of pebbles, with a breath upwards (0.3 m/s) so that they leave the ground; a tick later than the rule.
            laws.give(Gift.at(above, 0, by).put("stone", 5).push(0, 5 * 0.3, 0), 0.05);
            game.hangingPebbles(above, MARK_SECONDS);
        }
    }

    private static double sq(double v) {
        return v * v;
    }

    private Place world(double x, double y, double z) {
        return Place.of(game.world(), null, x, y, z);
    }

    private Place place(Spot s) {
        return world(s.x(), s.y(), s.z());
    }

    private Place middle(double x, double y, double z) {
        return world(Math.floor(x) + 0.5, Math.floor(y) + 0.5, Math.floor(z) + 0.5);
    }
}
