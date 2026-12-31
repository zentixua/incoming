package ua.zentix.laws.v1;

/** Something given that goes on. Found again by its cause's id after a restart. */
public interface Deed {
    java.util.UUID id();
    /** From now on so: a flame that moves, a wind that turns. */
    void change(Object giftOrRule);
    /** No more is given; what was given lives on. */
    void end();
}
