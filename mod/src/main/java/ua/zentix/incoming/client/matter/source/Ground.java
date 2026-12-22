package ua.zentix.incoming.client.matter.source;

import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.smoke.BlastTarget.Matter;
import ua.zentix.incoming.client.fx.smoke.GroundDust;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.DustModel;

/**
 * Ground as a source of dust: what a charge digs out of it and what a wave's wind lifts off it. Densities, grains and dust colours are
 * the target matter's ({@link Matter}).
 */
public enum Ground {
    /** Loose sand: lifted most easily (threshold 0.28 m/s, Gillette 1988 in Gaj and Small 1991, table 1). */
    SAND(Matter.SAND, CraterModel.Soil.DRY, new DustModel.Surface(0.28, DustModel.Surface.FIELD.supply(), 0)),
    /** Bare dry earth, gravel. */
    SOIL(Matter.DIRT, CraterModel.Soil.DRY, DustModel.Surface.FIELD),
    /** Earth under grass: the wave gets the dust on the grass, and a little soil where it tears the turf. */
    TURF(Matter.DIRT, CraterModel.Soil.DRY, DustModel.Surface.COVERED),
    /** Rock, concrete, paving: no wave dust (the goal agreement; its settled dust, 0.6 g/m² by AP-42, is an optical depth under 0.07). */
    STONE(Matter.STONE, CraterModel.Soil.ROCK, null),
    /** Built-up ground: no dust from a conventional wave; a nuclear one frees the dust of what it destroys. */
    TOWN(Matter.STONE, CraterModel.Soil.ROCK, null),
    BRICK(Matter.BRICK, CraterModel.Soil.ROCK, null),
    WOOD(Matter.WOOD, CraterModel.Soil.DRY, null),
    /** Loose snow: white powder, not dust; lifted like loose soil (est.: thresholds of dry snow 0.2–0.4 m/s are soil's). */
    SNOW(Matter.SNOW, CraterModel.Soil.WET, DustModel.Surface.FIELD),
    WATER(Matter.WATER, CraterModel.Soil.WET, null);

    public final Matter matter;
    final CraterModel.Soil soil;
    @Nullable
    final DustModel.Surface surface;

    Ground(Matter matter, CraterModel.Soil soil, @Nullable DustModel.Surface surface) {
        this.matter = matter;
        this.soil = soil;
        this.surface = surface;
    }

    /** Crushed by a charge rather than dug: its dust is the crushed fines, and nothing flies as a curtain of grains. */
    boolean hard() {
        return !matter.loose && this != WATER;
    }

    /** Surface under a nuclear wave: {@link #surface}, and for a town its paving with the debris dust. */
    @Nullable
    DustModel.Surface nuclear() {
        return this == TOWN ? DustModel.Surface.PAVED : surface;
    }

    /** Dust of this ground, m² fine and coarse: snow's is white powder. */
    Amounts dust(double fine, double coarse) {
        return this == SNOW ? Amounts.matter(0, 0, 0, fine + coarse) : Amounts.matter(0, fine, coarse, 0);
    }

    /** Settled dust lying on grass, kg/m²: a quiet surface's inventory. */
    static final double LYING = DustModel.Surface.HARD.supply();
    /**
     * Soil the torn turf frees, kg/m² (est.): a third of {@link GroundDust#turfSoil}, whose depth was held to footage from above. Seen along
     * the ground through a layer a metre or two thick, all of it is an opaque white band, which footage of fields does not show.
     */
    static final double TORN = GroundDust.turfSoil() / 3;
}
