package ua.zentix.incoming.client.map;

import me.cortex.voxy.common.world.WorldEngine;
import me.cortex.voxy.common.world.other.Mapper;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** Voxy's world is held open while it is read, and one that has closed is left alone. */
class VoxyCellsTest {
    @Test
    void theWorldIsHeldWhileItIsRead() {
        VoxyCells.engine(null);
        WorldEngine world = new WorldEngine();
        assertTrue(VoxyCells.enter(world));
        assertEquals(1, world.refs);
        VoxyCells.leave(world);
        assertEquals(0, world.refs);
        world.live = false;
        assertFalse(VoxyCells.enter(world));
        assertEquals(0, world.refs);
    }

    /** Voxy goes on to the eight sections of a finer level while a section covers more of the screen than 64 by 64 pixels (its default): a voxel is one to two pixels. */
    @Test
    void theLevelIsTheOneVoxyDraws() {
        // 1080 lines, field of view 70
        double pixels = 771;
        Vec3 eye = new Vec3(8, 70, 0);
        assertEquals(0, VoxyCells.drawn(new Vec3(8, 70, -300), eye, pixels, 57.6));
        assertEquals(1, VoxyCells.drawn(new Vec3(8, 70, -1000), eye, pixels, 57.6));
        assertEquals(2, VoxyCells.drawn(new Vec3(8, 70, -2000), eye, pixels, 57.6));
        assertEquals(0, VoxyCells.drawn(new Vec3(8, 70, -1000), eye, pixels * 8, 57.6), "through a spyglass");
        assertEquals(2, VoxyCells.drawn(new Vec3(8, 70, -1000), eye, pixels, 115.2), "its owner has set it coarser");
        assertEquals(4, VoxyCells.drawn(new Vec3(8, 70, -60000), eye, pixels, 57.6));
        assertEquals(0, VoxyCells.drawn(eye, eye, pixels, 57.6));
        // 720 lines, the far end of the lab street: 63.5 pixels by this sum, and Voxy splits it
        assertEquals(1, VoxyCells.drawn(new Vec3(8, 70, -1100), new Vec3(8, 130, 8), 514, 57.6));
    }

    /** Leaves and grass far away have the colour of the biome Voxy noted, whatever the client knows of the place. */
    @Test
    void theBiomeIsTheOneVoxyHolds() {
        VoxyCells.engine(null);
        WorldEngine world = new WorldEngine();
        world.mapper.biomes.add(new Mapper.BiomeEntry(0, "minecraft:plains"));
        world.mapper.biomes.add(new Mapper.BiomeEntry(1, "incoming:charred"));
        long[] section = new long[32768];
        section[5] = Mapper.voxel(1, 1);
        section[6] = Mapper.voxel(1, 0);
        section[7] = Mapper.voxel(1, 9);
        world.sections.put(WorldEngine.key(0, 0, 0, 0), section);
        List<String> asked = new ArrayList<>();
        VoxyCells cells = VoxyCells.of(world, 0);
        for (int x = 4; x < 8; x++) cells.biome(x, 0, 0, name -> {
            asked.add(name.toString());
            return null;
        });
        assertEquals(List.of("incoming:charred", "minecraft:plains"), asked, "air has none, and a number not known none either");
    }
}
