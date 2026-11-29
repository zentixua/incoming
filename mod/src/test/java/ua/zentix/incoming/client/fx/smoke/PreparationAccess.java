package ua.zentix.incoming.client.fx.smoke;

import java.util.List;
import java.util.Set;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/** Tests in other packages: {@link SmokePreparation} with a given clock, and its extrapolation switch. */
public final class PreparationAccess {
    private PreparationAccess() {}

    public static void draw(SmokePreparation p, List<SmokeGrid.Source> sources, double seconds, double x, double y, double z,
                            Predicate<SmokeBounds> visible, SmokePreparation.Draw draw, LongSupplier timer) {
        p.draw(sources, Set.of(), seconds, x, y, z, visible, draw, timer);
    }

    public static void extrapolate(boolean on) {
        SmokePreparation.probeExtrapolate = on;
    }
}
