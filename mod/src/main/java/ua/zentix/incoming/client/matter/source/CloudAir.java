package ua.zentix.incoming.client.matter.source;

import ua.zentix.incoming.util.StandardAtmosphere;

/** Air at the ground. */
final class CloudAir {
    /** Density, kg/m³ (ISO 2533 at sea level), and speed of sound, m/s. */
    static final double RHO = StandardAtmosphere.density(0), SOUND = 340.3;

    private CloudAir() {}
}
