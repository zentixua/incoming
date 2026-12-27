package ua.zentix.base.api;

import org.jetbrains.annotations.Nullable;

/** On an {@code Explosion} that is none: a question to claim protection ({@link OwnExplosions#question}), whoever asks it. */
public interface ClaimAsk {
    /** Null: its asker has not said. */
    @Nullable Cause cause();
}
