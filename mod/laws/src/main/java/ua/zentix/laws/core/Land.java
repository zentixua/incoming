package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.*;

import java.util.List;

/** What a step reads: the account as it is, or as it will be if nothing comes between ({@link Ahead}). */
interface Land {
    Laws laws();
    /** Null: not handed over, or something may still come to it before that tick. */
    Page page(long chunk, long tick);
    List<Kept> kept(long chunk);
    Boolean answer(Ask a);
    boolean present(long chunk, long tick);
    boolean lost(Write.Piece p, long tick);
    boolean loose(long at, int code, long tick);
    boolean falls(long deed);
    List<Mail> rules(long tick);
    /** Works all of these, together with whoever has nothing else to do; none of them waits for another. */
    void share(List<Runnable> work);
    /** The step is begun anew when all these have been worked, by throwing {@link Parts.Later}; or nothing, if it has to work them itself. */
    default void later(Step s, List<Runnable> work, double[] weight, java.util.function.Supplier<Throwable> end) {}
    default boolean footed(Mail m) { return false; }
    /** Takes these chunks to the step's own if that needs no other step. */
    boolean owns(java.util.Set<Long> own, java.util.Collection<Long> more);
}
