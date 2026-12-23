package ua.zentix.incoming.client.fx.smoke;

import org.junit.jupiter.api.Test;
import ua.zentix.incoming.nuclear.model.CraterModel;
import ua.zentix.incoming.warhead.GroundMaterial;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The law clods fly by from a crater ({@link Ejecta}) and the mass of a target shared among what flies. */
class EjectaTest {
    private static final double[] CHARGES = {6.4, 50, 150};

    /** One law for lumps: the speed at the edge of the crater is C₂√(gR), faster at the middle. */
    @Test
    void lumpsFlyFasterFromTheMiddle() {
        Ejecta e = new Ejecta(CraterModel.chargeRadius(50, CraterModel.Soil.DRY));
        assertEquals(Ejecta.C2 * Math.sqrt(ua.zentix.incoming.warhead.EjectaLaw.G * e.radius), e.speed(1), 1e-9);
        assertTrue(e.speed(0.01) > e.speed(0.5));
        assertEquals(e.radius, e.from(1), 1e-9);
    }

    /**
     * The entire balance of destruction for each target: pieces near ({@link BlastTarget#clods}, particles) + grains of loose soil + dust in the air ({@link BlastTarget#dust}) = mass of the bowl or breach; in pieces - not the entire volume, but
     *  its share (review of the front F: the lumps took the entire volume of the bowl on top of the curtain and dust).
     */
    @Test
    void wholeMassIsSharedOnce() {
        for (double tnt : CHARGES) {
            for (GroundMaterial m : new GroundMaterial[]{GroundMaterial.DIRT, GroundMaterial.SAND, GroundMaterial.GRAVEL, GroundMaterial.STONE,
                    GroundMaterial.BRICK, GroundMaterial.WOOD}) {
                BlastTarget t = BlastTarget.of(m, tnt, 0);
                double grains = t.family() == BlastTarget.Family.SOIL ? t.ballistic(tnt) * (1 - t.matter().clods) : 0;
                assertEquals(t.mass(tnt), t.clods(tnt) + grains + t.dust(tnt), 1e-9 * t.mass(tnt), m + ", " + tnt + " kg");
                assertEquals(t.clods(tnt), t.clodVolume(tnt) * t.matter().density, 1e-9 * t.mass(tnt));
                assertTrue(t.clodVolume(tnt) < t.volume(tnt), m + ": in pieces - less than the entire bowl");
            }
            // slab over the void: the entire gap without dust - in pieces (there is no curtain); the small chip goes into the void behind the slab
            double r = ua.zentix.incoming.warhead.BreachModel.Material.POOR.radius(tnt, ua.zentix.incoming.warhead.BreachModel.UNTAMPED);
            BlastTarget slab = BlastTarget.of(GroundMaterial.WOOD, false, 0.5, r);
            assertEquals(BlastTarget.Family.SLAB, slab.family());
            double behind = slab.mass(tnt) * slab.matter().fines * (1 - BlastTarget.SLAB_FRONT);
            assertEquals(slab.mass(tnt), slab.clods(tnt) + slab.dust(tnt) + behind, 1e-9 * slab.mass(tnt));
        }
    }
}
