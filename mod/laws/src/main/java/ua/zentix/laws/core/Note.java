package ua.zentix.laws.core;

/**
 * What came to a block in a step and what became of it, as the law saw it: for whoever asks why, and for no law. It hangs on nothing and nothing hangs on it, so it stands in no record: after a start nobody remembers what was before.
 *
 * @param tick     when it goes, or was met
 * @param pressure the highest that came to it, Pa; 0: none did
 * @param push     all of it, N·s
 * @param bears    what it takes to break it, Pa
 * @param from     where the charge went off that did most to what it was part of
 * @param substance of that charge, {@code kg} of it; "": none did
 */
public record Note(long at, long tick, long deed, Why why, double pressure, double push, double bears, long from, String substance, double kg) {
    public enum Why {
        /** It was met with at least what it bears; whether it went another note says. */ STRUCK,
        /** What came to it took it. */ PUSHED,
        /** What held it is gone. */ FELL,
        /** What is said of this place makes it bear less than it has to, or something that held it. */ WEAKENED,
        /** It lay loose, and what it lay on is gone. */ SLID,
        /** A charge that touched it crushed it. */ CRUSHED,
        BURNT,
        /** It is a charge itself and went off. */ WENT_OFF
    }
}
