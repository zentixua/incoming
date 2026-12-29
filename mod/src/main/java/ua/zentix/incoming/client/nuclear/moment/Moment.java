package ua.zentix.incoming.client.nuclear.moment;

import net.minecraft.world.phys.Vec3;

/**
 * One live detonation as the camera has it in this frame.
 *
 * @param id        the detonation's
 * @param age       s since the flash, shown age (stands still in a pause and under {@code /tick freeze})
 * @param strength  0..1, its light at the eye now: shelter, haze, distance and the way the eye looks are in it, a hill or a house under the open sky are not: the sky and the land are white behind them too; it does not fade as the ball cools
 * @param felt      0..1, the strongest that has met this eye while the ball burned: what the {@link Weights} go by
 * @param ears      0..1, the light its blow came with ({@link Struck#ears}); 0: no blow
 * @param seen      most of the ball's disc is in free sight, wherever the eye looks
 * @param ball      centre of the ball, later of the cap, in the world
 * @param distance  from the camera to it, blocks
 * @param right     degrees from the middle of the view to it, right positive, 180 straight behind
 * @param up        degrees above the middle of the view
 * @param x         its place on screen, shares of width and height from the top left; NaN: behind the view
 * @param y         see {@code x}
 * @param untilWave s until the front meets this camera by its law, right as the player moves; below 0: s since it met it
 * @param met       the front has really met the camera ({@code FrontMeeting})
 */
public record Moment(int id, double age, double strength, double felt, double ears, boolean seen, Vec3 ball, double distance, double right, double up, double x, double y,
                     double untilWave, boolean met) {}
