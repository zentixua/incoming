package ua.zentix.incoming;

/** World flight scale for unit tests: the settings in memory with the CUSTOM preset, without starting a server. */
public final class TestFlightScale {
    private TestFlightScale() {}

    /** The default settings with flight scale {@code x}; undo with {@link #unload}. */
    public static void set(double x) {
        try {
            TestConfig.load();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
        IncomingConfig.SERVER.scalePreset.set(IncomingConfig.ScalePreset.CUSTOM);
        IncomingConfig.SERVER.flightSpeed.set(x);
    }

    public static void unload() {
        TestConfig.unload();
    }
}
