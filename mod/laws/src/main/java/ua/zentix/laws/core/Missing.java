package ua.zentix.laws.core;

import ua.zentix.laws.core.Laws.Ask;

import java.util.*;

/** A step asked for something that is not there yet. It is thrown away as if it had never begun and taken up again when that has come; so nobody waits, and there is no half answer. */
final class Missing extends RuntimeException {
    /** Land that was never handed over or is behind. */
    final transient Collection<Long> land;
    /** Land the step has to have for itself. */
    final boolean own;
    /** Blocks that a guard has to be asked about. */
    final transient List<Ask> asks;


    private Missing(Collection<Long> land, boolean own, List<Ask> asks) { super(null, null, false, false); this.land = land; this.own = own; this.asks = asks; }
    static Missing land(Collection<Long> land) { return new Missing(land, false, List.of()); }
    static Missing own(Collection<Long> land) { return new Missing(land, true, List.of()); }
    static Missing answers(List<Ask> asks) { return new Missing(List.of(), false, asks); }
}
