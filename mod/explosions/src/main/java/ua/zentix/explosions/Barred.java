package ua.zentix.explosions;

/** On an explosion whose own mod has asked whether it may touch the world, by an event of its own, and may have been told no. */
public interface Barred {
    boolean zentix_explosions$barred();
}
