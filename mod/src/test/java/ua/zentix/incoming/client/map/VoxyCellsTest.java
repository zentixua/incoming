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
        Vec3 ahead = new Vec3(0, 0, -1);
        assertEquals(0, VoxyCells.drawn(ahead.scale(300), pixels, 64));
        assertEquals(1, VoxyCells.drawn(ahead.scale(1000), pixels, 64));
        assertEquals(2, VoxyCells.drawn(ahead.scale(2000), pixels, 64));
        assertEquals(1, VoxyCells.drawn(new Vec3(-1, 0, -1).normalize().scale(1500), pixels, 64), "a corner towards the eye covers more");
        assertEquals(0, VoxyCells.drawn(ahead.scale(1000), pixels * 8, 64), "through a spyglass");
        assertEquals(2, VoxyCells.drawn(ahead.scale(1000), pixels, 128), "its owner has set it coarser");
        assertEquals(4, VoxyCells.drawn(ahead.scale(60000), pixels, 64));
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
