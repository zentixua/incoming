package ua.zentix.incoming.client.far;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A projectile trail's ribbon pieces are never shorter than the trail is wide ({@link FarFlightView#anchor}, frames round 1:
 * the missile's booster trail at the launcher and a SAM trail turning toward the camera fanned into white spikes, slivers of
 * pieces metres long across a strip 3–5σ wide each side); the grid is fixed on the path, so pieces do not slide as the trail ages.
 */
class RibbonPieceTest {
    @Test
    void piecesCloseOnAFixedGridOfTheTrailsWidth() {
        TrailPoints points = new TrailPoints();
        double sigma = 2;
        // points a metre apart along the path: a piece closes once per grid step (≥ 8σ = 16 m → 32 m)
        int closed = 0, last = 0, shortest = Integer.MAX_VALUE;
        for (int i = 1; i < 200; i++) {
            points.path[i - 1] = i - 1;
            points.path[i] = i;
            if (FarFlightView.anchor(points, i - 1, i, sigma)) {
                closed++;
                if (closed > 1) shortest = Math.min(shortest, i - last);
                last = i;
            }
        }
        assertTrue(closed >= 5, "pieces close: " + closed);
        assertTrue(shortest >= FarFlightView.PIECE_WIDTHS * sigma, "the shortest piece " + shortest + " m against the width " + FarFlightView.PIECE_WIDTHS * sigma);
        // the trail's last point always closes its piece
        points.last[50] = true;
        assertTrue(FarFlightView.anchor(points, 49, 50, sigma));
        points.last[50] = false;
        assertFalse(FarFlightView.anchor(points, 49, 50, sigma) && FarFlightView.anchor(points, 50, 51, sigma), "no two closing points a metre apart");
    }
}
