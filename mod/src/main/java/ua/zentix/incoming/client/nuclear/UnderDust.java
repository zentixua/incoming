package ua.zentix.incoming.client.nuclear;

import org.jetbrains.annotations.Nullable;
import org.joml.Vector4f;
import ua.zentix.incoming.client.matter.source.Ground;
import ua.zentix.incoming.client.matter.source.NuclearHaze;
import ua.zentix.incoming.nuclear.Detonation;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Front;

/**
 * The dust a detonation's wave has lifted over the land, as its ball's light goes through it to what lies under ({@code ball_light.glsl}: ballDust). The numbers are the wave's own, those the matter
 * engine makes the dust of ({@link NuclearHaze#wave}); how light goes through is the shader's.
 */
final class UnderDust {
    private final Detonation d;
    @Nullable private Front wave;
    private boolean sea;

    UnderDust(Detonation d) { this.d = d; }

    /**
     * {@code out}: how far the dust has come from ground zero, over what length behind its edge the wind is still lifting it, optical depth from above where it has done so, top of the layer, blocks. All 0: none yet.
     * Depth is grass's, the thinnest of the wave's grounds beyond a town (est.: the ground at each place is not asked).
     *
     * @param drift way of the ball from over ground zero, blocks: the shader measures from the ball, and the edge must not run ahead of the wave on any side
     */
    void at(BlastWall wall, double seconds, boolean overWater, double drift, Vector4f out) {
        out.zero();
        if (seconds <= 0) return;
        if (wave == null || sea != overWater) wave = NuclearHaze.wave(d, sea = overWater).wave();
        double edge = d.blocks(wall.shock(seconds)), length = d.blocks(wall.length(seconds)), behind = Math.max(edge - length, wave.r()[0]);
        if (edge <= behind || edge <= drift) return;
        Amounts dust = wave.lifted((sea ? Ground.WATER : Ground.TURF).dust, behind, 0, wave.end());
        out.set((float) (edge - drift), (float) (edge - behind), (float) (dust.fine() + dust.coarse() + dust.mist()), (float) wave.topAt(behind));
    }
}
