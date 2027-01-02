package ua.zentix.matter;

import net.minecraft.client.multiplayer.ClientLevel;
import org.jetbrains.annotations.Nullable;
import ua.zentix.matter.blocks.Land;

/** What the engine asks of who uses it: the clock, the wind, the light, the ground beyond the loaded chunks and what it may spend. Render thread. */
public interface Surroundings extends Land {
    /**
     * The air's clock, s, {@code partial} of a tick after the last one. It stands when the world stands; a jump of it over a second is not
     * caught up, the matter goes on from there ({@link Matter#again}).
     */
    double now(float partial);

    /** Wind near the ground now, or {@code ago} seconds before. */
    default Wind wind(ClientLevel level, double ago) { return Wind.STILL; }

    /** Way of the air to the east and the south 10 m up, m/s; the lowest air is mixed to {@code stirred} m above the ground, as by a great cloud that draws it in. */
    record Wind(double x, double z, double stirred) {
        public static final Wind STILL = new Wind(0, 0);

        public Wind(double x, double z) { this(x, z, 0); }
    }

    /** The light of the view about to be drawn; asked only when there is matter to draw. */
    Sky sky(Matter.Frame frame);

    /**
     * Light on the matter; brightness linear, a white wall at noon is 1.
     *
     * @param toSun   unit vector to the sun or the moon, whichever shines
     * @param sun     its light, adapted to the eye; black: none, and no shadows
     * @param sky     light of the whole sky on a level surface
     * @param haze    colour of the far air, linear
     * @param round   what that colour is more or less by the way it is seen, for the {@link MatterPicture#WAYS} ways of {@link MatterPicture#way}, three numbers each; null: the same all round
     * @param air     what hides the distance: haze, clean air and weather, each 1/m, and 1/height of the haze, 1/m; where a fifth is given, how much of that air has the far air's light near the eye too, 0 to 1
     * @param open    light at the blocks near the eye, null: unknown, and matter in a room is lit as outside
     * @param white   the share of its daylight that white matter shows in this picture, by colour: a shader pack has a white of its own. Dark matter keeps all of its light; null: white does too
     */
    record Sky(org.joml.Vector3f toSun, float[] sun, float[] sky, float[] haze, @Nullable float[] round, float[] air, @Nullable Near open, @Nullable float[] white) {}

    /**
     * Light at the blocks near the eye, a texel a block, wrapped: sky, lamps, and 1 where nothing but leaves is above.
     *
     * @param x,y,z  low corner of the box it holds, blocks
     * @param across its size, blocks: {@code across} × {@code up} × {@code across}
     * @param day    light of the open sky on a surface, lamps' brightest being 1
     * @param lamps  whether any lamp shines in it: they light the matter too
     */
    record Near(int texture, int x, int y, int z, int across, int up, float day, boolean lamps) {}

    /** Lights that belong to no event of the engine's, at world places: a wall at noon is 1. */
    default void lights(Lamps to) {}

    /** Takes a ball of light at a world place. */
    interface Lamps { void at(double x, double y, double z, double radius, double red, double green, double blue); }

    /** What it may spend now. */
    default MatterSettings settings() { return MatterSettings.MEDIUM; }

    /** False: the player wants no matter but what is kept for him ({@link Matter#keep}); the rest goes at the next client tick. */
    default boolean on() { return true; }

    /** False while frames are not shown as they are made (a video export): their time says nothing, they keep the setting's cells. */
    default boolean live() { return true; }

    /** Events of the past are still on their way to a joiner: the first matter waits for them a while. */
    default boolean waits() { return false; }

    /** Seconds since all matter was taken out of the player's world; infinite: never. Whoever does it calls {@link Matter#again} then; no event gives what it gave before. */
    default double cleared() { return Double.POSITIVE_INFINITY; }

    /** Checks: a line of its state in the log each second as long as there is matter, not only while an event is young. */
    default boolean tells() { return false; }

    /** Whether somebody wants to be {@link #told}. */
    default boolean watched() { return false; }

    /** Something of the engine's own: its figures each second, its clock standing or jumping, no room left, a new beginning. The text begins with what the numbers are. */
    default void told(String what, double a, double b, String text) {}

    /** The engine is off until the game restarts, or {@link Failure#RESTS} for a while; the log says why. */
    default void off(Failure why) {}

    /** It takes sources again after {@link Failure#RESTS}: what its user still knows to be there is to be told of anew. */
    default void back() {}

    /** Why the engine cannot go on: no OpenGL 4.3, or a driver that has it in name only ({@link Card}); a frame came near the driver's reset, too often; one did, and the engine comes back by itself; an error. */
    enum Failure { NO_GL, STALLED, RESTS, BROKEN }
}
