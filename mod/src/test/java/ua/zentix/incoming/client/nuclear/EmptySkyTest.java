package ua.zentix.incoming.client.nuclear;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import ua.zentix.incoming.client.matter.MatterGame;
import ua.zentix.incoming.nuclear.model.MushroomModel;
import ua.zentix.matter.Matter;
import ua.zentix.matter.source.Amounts;
import ua.zentix.matter.source.Dust;
import ua.zentix.matter.source.Emitter;
import ua.zentix.matter.source.MatterSource;
import ua.zentix.matter.source.Shape;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A burst before the engine had met its programs, and one that a player joined, lost its ball at 3 s and had its cloud at 6: nothing was in the sky between. */
class EmptySkyTest {
    @AfterEach
    void clear() { MatterGame.MATTER.reset(); }

    /** The programs are not there yet: in a unit test they never are. */
    @Test
    void aCloudThatWaitsForItsProgramsIsNotInThePicture() {
        Matter.Event cloud = MatterGame.MATTER.add(MatterSource.of(Emitter.steady(Amounts.matter(0, 10, 0, 0), 0, 60, Shape.ball(0, 0, 0, 1), Dust.EARTH, 0, 1)), Vec3.ZERO);
        assertTrue(cloud.live()); assertEquals(0, cloud.seen());
        cloud.stop(); assertEquals(1, cloud.seen(), "nothing more comes of it: no ball waits for it");
    }

    /** Whenever the cloud comes, there is something where the burst is: the ball by its own law, then both, then the cloud. */
    @Test
    void theBallStaysUntilTheCloudIsThere() {
        for (double kt : new double[] {1, 15, 1000}) {
            double roll = MushroomModel.rollUpSeconds(kt, false);
            for (double comes = .05; comes < .55; comes += .1) for (double t = 0; t < roll; t += .01) {
                double seen = Math.clamp(t - comes * roll, 0, 1), left = NukeBall.left(t, kt, false, NukeBall.waits(seen)), sky = (1 - seen) * (1 - left);
                assertTrue(sky < .5, kt + " kt, cloud from " + comes * roll + " s: at " + t + " s " + sky + " of the place is empty sky");
                if (seen == 0) assertEquals(NukeBall.alone(t, kt, false), left, 1e-12, "no other ball than its own law's");
            }
        }
    }

    /** Who saw it from the start sees the same as ever. */
    @Test
    void anOrdinaryBurstIsTheSame() {
        for (double kt : new double[] {1, 15, 1000}) for (double t = 0; t < 40; t += .05) assertEquals(NukeBall.stands(t, kt, false), NukeBall.left(t, kt, false, NukeBall.waits(1)), 0);
    }
}
