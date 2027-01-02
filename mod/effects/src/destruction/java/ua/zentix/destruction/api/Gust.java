package ua.zentix.destruction.api;

/** What a wave of air gives a thing in the air that it goes round. */
@FunctionalInterface
public interface Gust {
    /** Push on a square metre of the face it meets at this place of the world, Pa·s. */
    double push(double x, double y, double z);
}
