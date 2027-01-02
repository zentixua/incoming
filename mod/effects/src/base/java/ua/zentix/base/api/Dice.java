package ua.zentix.base.api;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** What the chance in an event's fall and smoke is drawn from: its running number. Takes of one event that are compared with each other (lab/Burst) have the same. */
public final class Dice {
    /** By {@link Cause#event}; empty in every game. */
    public static final Map<UUID, Long> SAME = new ConcurrentHashMap<>();

    private Dice() {}

    public static long of(Cause cause, long number) {
        return SAME.isEmpty() ? number : SAME.getOrDefault(cause.event(), number);
    }
}
