package ua.zentix.together.api;

/** What the world allows an event, taken when it is ordered: a rule switched off in the middle must not split it. */
public record WorldRules(boolean breaks, boolean burns) {
    public static final WorldRules ALL = new WorldRules(true, true);
}
