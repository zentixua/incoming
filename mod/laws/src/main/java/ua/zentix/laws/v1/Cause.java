package ua.zentix.laws.v1;

import java.util.UUID;

/** Whose doing it is, through any chain of consequences and after any restart. Unchangeable. */
public interface Cause {
    /** The same id is the same event: chance is drawn from it and from the ticks since the deed began. Guards are asked anew for every deed. {@code player}: or null. */
    static Cause of(String mod, UUID id, UUID player) { return Values.cause(mod, id, player); }
    /** What it does not do, answered for that very word alone: "blocks" (nothing of it bears on them, and its rules do not hold for them), "creatures" (it deals them no harm and its rules do not hold for them; pushes stay, and "struck" is still asked and told), "fire", "falls" (what it takes away lets nothing come down), a mod's word {@code mod:word}, or the id of one body (neither harm nor push of it reaches that one: to move it, take a cause that does not spare it). */
    Cause spares(String what);
    UUID id();
    String mod();
    UUID player();
    boolean may(String what);
}
