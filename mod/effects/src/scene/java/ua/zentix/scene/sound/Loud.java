package ua.zentix.scene.sound;

/**
 * A sound that may play louder than its file. The game ends every volume at 1, the loudness of the file itself, and
 * the peaks of a loud recording leave no room to build the file any higher. The speakers do have that room: a point
 * source gives a sound at the side whole to one ear and nothing to the other. So a loud sound is wide ({@link #width}:
 * both ears, each some 3 dB lower) and plays up to {@link #most} instead (mixin {@code SoundEngineMixin}). Without the mixin
 * it ends at its file, as before.
 */
public interface Loud {
    /** Greatest volume, 1: that of the file. */
    float most();

    /** How wide it is now ({@link #width}). Also read on the sound thread. */
    float wide();

    /** Radius of a source three blocks from the ear at which it is heard by both ears alike, blocks. */
    float WIDE = 6;

    /** Radius of a source playing at {@code volume}: a quiet one is a point, one near its file's own loudness stands all round. */
    static float width(float volume) {
        double t = Math.max(0, Math.min(1, (volume - 0.4) / 0.5));
        return (float) (WIDE * t * t * (3 - 2 * t));
    }

    /**
     * Least radius, at three blocks, of a sound that goes on: a head shades its far ear by some 10 dB at most in the low notes of an engine, while a point
     * at the side leaves that ear 30-60 dB down, and a drone coming in for half a minute was heard in one ear only.
     */
    float HEAD = 3;

    /** The same for a source that stands {@code distance} blocks off, in its real place, and goes on sounding: as wide to the ear as one at three. */
    static float width(float volume, double distance) {
        return (float) (Math.max(HEAD, width(volume)) * distance / 3);
    }
}
