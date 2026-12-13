package ua.zentix.incoming.client.fx.probe;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class RoomsTest {
    static final int N = 16, H = 10;

    /** A 5 x 3 x 5 inner room with stone walls, a roof, and one doorway (2 high) in the x = 4 wall at z = 7. */
    static byte[] house(byte door) {
        byte[] f = new byte[N * H * N];
        for (int y = 1; y <= 5; y++)
            for (int z = 5; z <= 11; z++)
                for (int x = 4; x <= 10; x++) {
                    boolean wall = x == 4 || x == 10 || z == 5 || z == 11 || y == 1 || y == 5;
                    if (wall) f[(y * N + z) * N + x] = Rooms.SOLID;
                }
        f[(2 * N + 7) * N + 4] = door;
        f[(3 * N + 7) * N + 4] = door;
        return f;
    }

    @Test
    void closedDoorSealsTheRoom() {
        Rooms r = Rooms.find(house((byte) Rooms.BLOCK_X), N, H, N, 64);
        // the room, and the door blocks' own pocket: neither opens to the outside
        Rooms.Room room = r.rooms.stream().max(java.util.Comparator.comparingInt(Rooms.Room::volume)).orElseThrow();
        assertEquals(5 * 3 * 5, room.volume());
        for (Rooms.Room x : r.rooms) assertEquals(0, x.openings());
    }

    @Test
    void glassSealsTheRoom() {
        Rooms r = Rooms.find(house((byte) Rooms.SOLID), N, H, N, 64);
        assertEquals(0, r.rooms.getFirst().openings());
    }

    @Test
    void openDoorIsATwoSquareMetreOpening() {
        // an open door lies along the doorway's side: it blocks z, not x
        Rooms r = Rooms.find(house((byte) Rooms.BLOCK_Z), N, H, N, 64);
        Rooms.Room room = r.rooms.getFirst();
        assertEquals(2, room.openings());
        assertEquals(5 * 3 * 5 + 2, room.volume(), "the doorway's two blocks are under the roof line");
        assertEquals(4.0, room.ox(), 0.51);
    }

    @Test
    void openSkyIsNoRoomAndRoomsTouchingTheEdgeAreOutdoors() {
        Rooms r = Rooms.find(new byte[N * H * N], N, H, N, 64);
        assertTrue(r.rooms.isEmpty());
        byte[] f = new byte[N * H * N];
        // a roof over the whole window: everything under it touches the edge
        for (int z = 0; z < N; z++) for (int x = 0; x < N; x++) f[(8 * N + z) * N + x] = Rooms.SOLID;
        assertTrue(Rooms.find(f, N, H, N, 64).rooms.isEmpty());
    }
}
