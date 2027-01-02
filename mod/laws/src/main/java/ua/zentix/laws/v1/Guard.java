package ua.zentix.laws.v1;

/** Implemented by mods; the only thing they implement. True: it stays as it is. The proposal is told as news are: what, where, whose, "was" and "now", "body". */
public interface Guard {
    boolean keeps(News proposed);
}
