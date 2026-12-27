package ua.zentix.incoming.client.matter.source;

import ua.zentix.blast.client.Soil;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.scene.Scene;
import org.jetbrains.annotations.Nullable;
import ua.zentix.incoming.client.fx.smoke.BlastTarget.Matter;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.nuclear.model.DustModel;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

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
    /** Rock, concrete, paving, and all below that is hard: a wave lifts the little dust that lies on it . */
    STONE(Matter.STONE, CraterModel.Soil.ROCK, null),
    /** Built-up ground: a nuclear wave frees the dust of what it destroys. */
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
    /** Its dust as the engine takes it. */
    public final Dust dust;
    /** It as a charge digs it. */
    final Soil dug;
    /** By ordinal: the kinds a wave of ours has rows for ({@link GroundWave}). */
    static final List<Dust> DUSTS = Arrays.stream(values()).map(g -> g.dust).toList();
    /** The kinds a charge's wave takes dust from, and how it lies there. */
    public static final Map<Dust, Scene.Lies> LIES = Arrays.stream(values()).filter(g -> g.lies() != null).collect(Collectors.toUnmodifiableMap(g -> g.dust, Ground::lies));

    Ground(Matter matter, CraterModel.Soil soil, @Nullable DustModel.Surface surface) {
        this.matter = matter;
        this.soil = soil;
        this.surface = surface;
        boolean water = matter == Matter.WATER;
        // drops are no dust: they take next to no light, a thick cloud of them is white
        dust = water ? Dust.WATER : Dust.of(name().toLowerCase(Locale.ROOT), matter.r, matter.g, matter.b, matter == Matter.SNOW, true, Dust.DAMP);
        dug = water ? Soil.WATER : new Soil(dust, matter.density, matter.fines, matter.clods, matter.grain, matter.grainDensity, matter.loose);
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

    /** How the libraries' waves take its dust; null: it gives none. */
    @Nullable
    public Scene.Lies lies() {
        return switch (this) {
            case SAND -> Scene.Lies.SAND;
            case SOIL -> Scene.Lies.LOOSE;
            case TURF -> Scene.Lies.TURF;
            case SNOW -> Scene.Lies.SNOW;
            case STONE, TOWN, BRICK, WOOD -> Scene.Lies.SETTLED;
            case WATER -> null;
        };
    }
}
