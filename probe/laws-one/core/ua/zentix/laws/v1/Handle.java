package ua.zentix.laws.v1;

/** Ends an ear or a guard. */
public interface Handle extends AutoCloseable {
    @Override void close();
}
