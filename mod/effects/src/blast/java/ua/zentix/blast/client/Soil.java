package ua.zentix.blast.client;

import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;

/**
 * Ground as a charge digs it.
 *
 * @param dust         what its dust is to the light
 * @param density      as it lies, kg/m³
 * @param fines        share of the broken mass that is dust: of what is hard all the dust it gives
 * @param lumps        share of the thrown mass in lumps, too few to be a curtain
 * @param grain        grain of the curtain, m; 0: none
 * @param grainDensity kg/m³
 * @param loose        dug and thrown; else crushed, only its dust and pieces fly
 */
public record Soil(Dust dust, double density, double fines, double lumps, double grain, double grainDensity, boolean loose) {
    /** Dust of the smallest grains in the air of what is crushed, share of its mass: measured on concrete, a gram of PM10 a kilogram (Costa and others 2025), a fifth of the mixture. */
    public static final double CRUSHED = .005;
    static final Soil EARTH = new Soil(Dust.EARTH, 1600, .02, .5, 1e-3, 2650, true), SAND = new Soil(Dust.SAND, 1600, .02, 0, 3.5e-4, 2650, true),
            SNOW = new Soil(Dust.SNOW, 400, .02, 0, 1e-3, 917, true), ROCK = new Soil(Dust.GREY, 2300, CRUSHED, 1, 0, 2650, false);
    /** What water is to a charge over it: nothing is dug. */
    public static final Soil WATER = new Soil(Dust.WATER, 1000, 0, 0, 0, 1000, false);

    Soil of(Dust kind) {
        return new Soil(kind, density, fines, lumps, grain, grainDensity, loose);
    }

    /** Its dust, m² of extinction; that of snow is white powder. */
    Amounts air(double fine, double coarse) {
        return dust.white() ? Amounts.matter(0, 0, 0, fine + coarse) : Amounts.matter(0, fine, coarse, 0);
    }
}
