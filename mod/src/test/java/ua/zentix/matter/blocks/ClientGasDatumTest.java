package ua.zentix.matter.blocks;

import net.minecraft.client.multiplayer.ClientLevel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import ua.zentix.incoming.Vanilla;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/** The ground an event tells is known when its blocks are opened, whatever came between; another world has its own. */
@ExtendWith(Vanilla.class)
class ClientGasDatumTest {
    @Test
    void theEventsGroundOutlivesTheBlocks() {
        ClientLevel level = mock(ClientLevel.class), other = mock(ClientLevel.class);
        int sea = ClientGas.datum(level);
        ClientGas.datum(level, 65);
        ClientGas.close();
        ClientGas.datum(level, Double.NaN);
        assertEquals(65, ClientGas.datum(level));
        assertEquals(sea, ClientGas.datum(other));
    }
}
