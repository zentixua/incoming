package ua.zentix.world;

import java.util.Collection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import ua.zentix.laws.core.At;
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

    /**
     * As it bursts, what has been given lies on the face of the block that way from it, or has gone {@code deep} m into that: what then bursts where it went in, what in a cave or a bunker it comes through to and what the ground
     * takes, the laws say. Not said: on natural ground, if that is near under it. In the tick it was given in; of this version of the game, and not of the language.
     */
    public static void lies(ServerLevel level, Deed deed, Direction into, double deep) {
        LevelLaws l = WorldLaws.of(level);
        if (l == null) throw new IllegalStateException("the engine is off");
        l.voice.lies(deed, 2 * into.getAxis().ordinal() + (into.getAxisDirection() == Direction.AxisDirection.POSITIVE ? 0 : 1), deep);
    }
}
