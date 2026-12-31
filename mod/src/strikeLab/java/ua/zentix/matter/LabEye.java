package ua.zentix.matter;

import ua.zentix.incoming.client.nuclear.NukeLight;
import ua.zentix.incoming.nuclear.model.FlashLight;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.incoming.nuclear.model.ThermalModel;
import ua.zentix.scene.light.Sight;

/** How bright the lab's picture shows a ball's light and the day's: by the game's own law ({@link NukeLight#frameExposure}, {@link NukeLight#daylight}), for an eye that has watched it since it began. */
public final class LabEye {
    private LabEye() {}

    /**
     * @param t        s since the burst
     * @param distance m from the ball to the eye
     * @param ambient  the sky's light, day 1, clear night .17 ({@code WorldLight.ambient})
     */
    public static double[] exposure(double t, double kt, double hob, boolean surface, double distance, double visibility, double ambient) {
        MushroomModel.Shape shape = MushroomModel.shape(t, kt, Math.max(0, hob), surface); if (shape == null) return new double[]{1, 1};
        double[] rgb = new double[4]; FlashLight.world(shape, kt, surface, rgb); double fire = rgb[3] * FlashLight.dilution(shape.capR(), distance) * ThermalModel.transmittance(distance, visibility);
        double seen = Sight.exposure(ambient, fire), r = NukeLight.ratio(seen, Sight.exposure(ambient, 0)), slow = Math.log(1 / r) > NukeLight.ABOVE_DAY ? 1 - Math.exp(-t / NukeLight.SLOW_UP_S) : 0;
        return new double[]{seen * NukeLight.ballGain(r, NukeLight.dayShare(ambient), slow, 1), NukeLight.daylightGain(r, NukeLight.dayShare(ambient), slow, 1)};
    }
}
