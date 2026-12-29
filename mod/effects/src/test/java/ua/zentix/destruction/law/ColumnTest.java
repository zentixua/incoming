package ua.zentix.destruction.law;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class ColumnTest {
    private static int up(Cells c, int y) {
        return Column.up(c, (x, h, z) -> c.at(x, h, z).solid(), 0, y, 0);
    }

    @Test
    void aClimbEndsWhereNothingIsKnownAndHasAnEnd() {
        assertEquals(3, up((x, y, z) -> y < 3 ? Stuffs.BRICK : Stuff.AIR, 0));
        assertEquals(Column.NOWHERE, up((x, y, z) -> y < 3 ? Stuffs.BRICK : Stuff.UNKNOWN, 0), "rubble under the unknown");
        assertEquals(Column.NOWHERE, up((x, y, z) -> Stuff.UNKNOWN, 0));
        assertEquals(Column.NOWHERE, up((x, y, z) -> Stuffs.BRICK, 0), "a column without a top");
    }

    @Test
    void theWayDownStopsOnWhatIsUnknownAndHasAnEnd() {
        assertEquals(0, Column.down((x, y, z) -> y < 0, 0, 9, 0));
        assertEquals(9 - 384, Column.down((x, y, z) -> false, 0, 9, 0));
    }
}
