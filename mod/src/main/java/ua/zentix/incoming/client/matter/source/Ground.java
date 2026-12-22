package ua.zentix.incoming.client.matter.source;

import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.smoke.BlastTarget.Matter;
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
    /** Earth under grass: the wave gets a little soil where it tears the turf. */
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
    /** Red and blue of its dust's albedo as the engine takes it ({@link #albedo}); its green is their mean ({@code look.csh}). */
    public final float red, blue;

    Ground(Matter matter, CraterModel.Soil soil, @Nullable DustModel.Surface surface) {
        this.matter = matter;
        this.soil = soil;
        this.surface = surface;
        double top = Math.max(matter.r, Math.max(matter.g, matter.b));
        double r = albedo(matter.r, top), g = albedo(matter.g, top), b = albedo(matter.b, top);
        red = (float) r;
        // the engine carries two colours, green is their mean: blue shares the miss with it
        blue = (float) Math.clamp(0.5 * (b + 2 * g - r), 0.02, 0.97);
    }

    /**
     * Albedo of a channel whose thick layer shows as {@code shown}, the brightest channel as {@code top} (display values, {@link Matter}).
     * Light meets many grains in a thick cloud, so a cloud is more colourful than its grains, and a screen's values are not light: under
     * white light the engine's thick level layer gives light by albedo to the power 1.4 to 2 ({@code march.csh}), the screen shows it to the power
     * 1 / 2.2, so albedos stand as display values to the power {@link #THICK}. The brightest channel's albedo is its display value
     * (presentation: clouds as bright as in footage).
     */
    static double albedo(double shown, double top) {
        return top * Math.pow(shown / top, THICK);
    }

    /** Fits soil, sand, clay and wood to 0.03 of the solved albedo. */
    private static final double THICK = 1.4;

    /** Crushed by a charge rather than dug: its dust is the crushed fines, and nothing flies as a curtain of grains. */
    boolean hard() {
        return !matter.loose && this != WATER;
    }

    /** Surface under a nuclear wave: {@link #surface}, and for what is built its paving with the debris dust. */
    @Nullable
    DustModel.Surface nuclear() {
        return this == TOWN || this == BRICK || this == WOOD ? DustModel.Surface.PAVED : surface;
    }

    /** Dust of this ground, m² fine and coarse: snow's is white powder. */
    Amounts dust(double fine, double coarse) {
        return this == SNOW ? Amounts.matter(0, 0, 0, fine + coarse) : Amounts.matter(0, fine, coarse, 0);
    }

    /**
     * Soil the torn turf frees, kg/m², by the vertical optical depth of the dust it gives (est.; no measurement gives the soil a front
     * frees from turf). Seen along the ground through a layer a metre or two thick, more of it is an opaque bright strip, which footage
     * of fields does not show. Dust merely lying on the grass is as little as on paving, which gives none.
     */
    static final double TORN = 0.0125 / DustModel.K_MIX;
}
