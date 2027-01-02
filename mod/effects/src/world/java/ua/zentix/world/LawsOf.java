package ua.zentix.world;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.laws.core.At;
import ua.zentix.laws.said.Voice;
import ua.zentix.laws.v1.Cause;
import ua.zentix.laws.v1.Deed;
import ua.zentix.laws.v1.Laws;
import ua.zentix.laws.v1.Place;

/**
 * From this version of the game to the language of the laws ({@link ua.zentix.laws.v1}) and back: worlds, places, whose doing. All else a mod says and hears in the language itself.
 * <pre>{@code
 * Laws laws = LawsOf.level(level);
 * Cause cause = Cause.of("mymod", UUID.randomUUID(), player.getUUID());
 * laws.give(Gift.at(LawsOf.spot(level, at), 0, cause).put("tnt", 19), 4);   // in four seconds
 * }</pre>
 */
public final class LawsOf {
    private LawsOf() {}

    /** Who answers for that world; null: the engine is off there. From its loading to its closing it is the same. Any thread. */
    public static @Nullable Laws level(ServerLevel level) {
        LevelLaws l = WorldLaws.of(level);
        return l == null ? null : l.voice;
    }

    /** The world's name, as places have it. */
    public static String name(ServerLevel level) {
        return level.dimension().location().toString();
    }

    public static Place spot(ServerLevel level, Vec3 at) {
        return Place.of(name(level), null, at.x, at.y, at.z);
    }

    /** The middle of that block. */
    public static Place spot(ServerLevel level, BlockPos at) {
        return Place.of(name(level), null, at.getX() + .5, at.getY() + .5, at.getZ() + .5);
    }

    /** The body itself, wherever it goes. */
    public static Place spot(Entity body) {
        return Place.of(name((ServerLevel) body.level()), body.getUUID(), 0, 0, 0);
    }

    /** One of our causes: what did it and what the world's rules allow it go along, for claims and drops. */
    public static Cause cause(ServerLevel level, ua.zentix.base.api.Cause cause) {
        LevelLaws l = WorldLaws.of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        return l.speaks(cause);
    }

    /**
     * A charge of so many kg of TNT has gone off so deep in that ground by another way than the engine's: the engine shakes all that stands there, and does nothing else. One that is given to the engine shakes the ground by itself. Nothing where the engine is off.
     */
    public static void heaved(ServerLevel level, Vec3 at, double kg, double depth, ua.zentix.destruction.law.GroundShock.Medium in, ua.zentix.base.api.Cause cause) {
        LevelLaws l = WorldLaws.of(level);
        if (l != null) l.voice.heave(spot(level, at), l.speaks(cause), kg, depth, in);
    }

    /**
     * What has been given goes through these blocks on its way, or crushes them where it touches them: they go in the tick before it, its front finds the hole, and they are called off with it. What was to come at once comes a tick
     * later. Of this version of the game, and not of the language: there a mod takes such blocks away by itself and says {@link Laws#touched}.
     */
    public static void pierced(ServerLevel level, Deed deed, Collection<BlockPos> blocks) {
        LevelLaws l = WorldLaws.of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        l.voice.bored(deed, blocks.stream().mapToLong(p -> At.of(p.getX(), p.getY(), p.getZ())).sorted().toArray());
    }

    /** What of these blocks has bent so far already, 0 to 1: what has been given finds them the weaker. Of this version of the game, as {@link #pierced}. */
    public static void worn(ServerLevel level, Deed deed, Map<BlockPos, Float> share) {
        LevelLaws l = WorldLaws.of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        if (share.isEmpty()) return;
        Map<Long, Float> at = new HashMap<>();
        share.forEach((p, v) -> at.put(At.of(p.getX(), p.getY(), p.getZ()), v));
        l.voice.worn(deed, at);
    }

    /** Of which deeds something is still to be worked, or to leave its place in land that is in memory; its pieces may fly yet, and what it shook is awake for some time. As it is now, for many questions. */
    public static Predicate<Deed> works(ServerLevel level) {
        LevelLaws l = WorldLaws.of(level);
        return l == null ? d -> false : l.works();
    }

    /** The engine's own tick that is under way. */
    public static long tick(ServerLevel level) {
        LevelLaws l = WorldLaws.of(level);
        return l == null ? 0 : l.engine.world() + 1;
    }

    /** Of those deeds of which all answers are known, what goes out of its place by them, with the engine's tick in which it does: some seconds ahead. The others are not there. */
    public static Map<Deed, Map<BlockPos, Long>> goes(ServerLevel level, Collection<Deed> of) {
        LevelLaws l = WorldLaws.of(level);
        Map<Deed, Map<BlockPos, Long>> all = new HashMap<>();
        if (l == null) return all;
        Map<Long, Deed> by = new HashMap<>();
        for (Deed d : of) by.put(Voice.number(d), d);
        l.engine.goes(by.keySet()).forEach((n, goes) -> {
            Map<BlockPos, Long> m = new HashMap<>();
            goes.forEach((at, tick) -> m.put(Hand.pos(at), tick));
            all.put(by.get(n), m);
        });
        return all;
    }
}
