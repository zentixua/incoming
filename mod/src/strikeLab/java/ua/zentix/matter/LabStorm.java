package ua.zentix.matter;

import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.incoming.client.nuclear.FireStorm;
import ua.zentix.incoming.client.nuclear.FireStorms;
import ua.zentix.incoming.client.nuclear.PallField;
import ua.zentix.matter.source.Emitter;

import java.util.List;

/** The game's firestorm of a detonation without the game: all its zone has something to burn. */
public final class LabStorm {
    private final Detonation d;
    private final FireStorm.Grid grid;
    private final float[] map;

    public LabStorm(Detonation d) { this.d = d; grid = FireStorm.build(d, new PallField(d).fireReach()); map = new float[grid.side() * grid.side() * FireStorm.CHANNELS]; }

    /** Middle of the first whirl's life, s after the burst. */
    public double whirl() { FireStorm.Whirl w = grid.whirls().getFirst(); return w.startS() + .5 * w.lengthS(); }

    public List<Emitter> give(double t, double seconds, long seed) { FireStorm.fill(grid, t * 20, null, map); return FireStorms.give(d, map, grid.side(), grid.cell(), grid.whirls(), 1, t, seconds, seed); }

    public void shine(double t, Surroundings.Lamps to) { FireStorms.shine(d, NuclearHaze.gather(map, FireStorm.CHANNELS, grid.side(), grid.cell(), 1, FireStorms.LAMPS), grid.whirls(), 1, t, to); }
}
