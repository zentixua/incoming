package ua.zentix.incoming.nuclear.world;

import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** In which order a burst nobody saw coming has its ruins planned, and from where a player is told of its land. */
class FarOrderOfPlansTest {
    private static final long[] ZONE = ChunkPos.rangeClosed(ChunkPos.ZERO, 40).mapToLong(ChunkPos::toLong).toArray();

    @Test
    void theZoneIsPlannedFromTheEyeOnSquareBySquare() {
        long[] turns = NuclearPrep.turns(ZONE, List.of(new ChunkPos(150, 0)));
        assertArrayEquals(LongStream.of(ZONE).sorted().toArray(), LongStream.of(turns).sorted().toArray(), "a chunk lost or planned twice");
        assertEquals(40, ChunkPos.getX(turns[0]), "the side of the eye goes first");
        assertEquals(-40, Arrays.stream(turns, turns.length - 200, turns.length).mapToInt(ChunkPos::getX).min().orElseThrow());
        // squares whole inside the zone are not torn: their windows are read once
        int whole = 0;
        for (int i = 0; i + 64 <= turns.length; i++) {
            int at = i;
            if (LongStream.of(turns).skip(at).limit(64).map(c -> ChunkPos.asLong(ChunkPos.getX(c) >> 3, ChunkPos.getZ(c) >> 3)).distinct().count() == 1) whole++;
        }
        assertTrue(whole >= 80, "only " + whole + " squares go in one piece");
    }

    @Test
    void withoutEyesTheWaveLeads() {
        assertSame(ZONE, NuclearPrep.turns(ZONE, List.of()));
    }

    @Test
    void aSquareIsTakenOnlyWhereAllOfItIsReached() {
        assertTrue(FarTold.reaches(new ChunkPos(0, 0), ChunkPos.asLong(7, 0)));
        assertFalse(FarTold.reaches(new ChunkPos(0, 0), ChunkPos.asLong(8, 0)), "its far side is past the reach");
        assertTrue(FarTold.reaches(new ChunkPos(0, 0), ChunkPos.asLong(-8, 0)));
    }
}
