package ua.zentix.matter.blocks;

import net.minecraft.SharedConstants;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.server.Bootstrap;
import net.neoforged.fml.loading.LoadingModList;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

/** The ground an event tells is known when its blocks are opened, whatever came between; another world has its own. */
class ClientGasDatumTest {
    @BeforeAll
    static void blocks() {
        SharedConstants.tryDetectVersion();
        if (LoadingModList.get() == null) LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        Bootstrap.bootStrap();
    }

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
