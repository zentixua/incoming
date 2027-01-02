package ua.zentix.blast.client;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;
import ua.zentix.base.api.Material;
import ua.zentix.destruction.law.Cells;
import ua.zentix.destruction.law.Stuff;

/** What muffles a burst: what stands after it, not what stood before. */
class BlastWayTest {
    /** Nine by nine by five of air in walls a block thick, and a field round it. */
    private static Cells house(Material walls) {
        Stuff wall = Stuff.of(walls, 1).even(), soil = Stuff.of(Material.SOIL, 1);
        return (x, y, z) -> y < 0 ? soil : Math.max(Math.abs(x), Math.abs(z)) == 5 && y < 5 || y == 5 && Math.max(Math.abs(x), Math.abs(z)) <= 5 ? wall : Stuff.AIR;
    }

    private static double past(Cells cells, double kg) {
        return BlastSound.past(cells, new Vec3(.5, 2, .5), new Vec3(35, 3, 4), kg);
    }

    @Test
    void aWallItBreaksMufflesNothing() {
        assertTrue(past(house(Material.BRICK), 19) > 6, "a block of TNT in a brick house");
        assertTrue(past(house(Material.BRICK), .05) < 4, "a squib is over before the wall");
        assertEquals(0, past(house(Material.FIRM), 5000), "what never breaks");
    }

    @Test
    void aHillStaysAHill() {
        Stuff rock = Stuff.of(Material.ROCK, 1);
        assertEquals(0, past((x, y, z) -> x > 3 && x < 20 ? rock : Stuff.AIR, 5000));
    }
}
