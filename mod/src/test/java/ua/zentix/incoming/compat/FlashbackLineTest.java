package ua.zentix.incoming.compat;

import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The line of Flashback NeoForge Fixed is found in the replay server by its name and what it takes. */
class FlashbackLineTest {
    /** As its mixin makes the replay server (1.0.27). */
    public static class Fixed {
        final List<Packet<?>> line = new ArrayList<>();

        public boolean flashbackNeoForgeFixed$deferUntilSnapshotDelivered(Packet<?> packet) {
            return line.add(packet);
        }
    }

    @Test
    void markerTakesItsPlaceInTheLine() throws ReflectiveOperationException {
        Fixed server = new Fixed();
        Packet<?> marker = new ClientboundSetCarriedItemPacket(1);
        var line = FlashbackReplay.line(Fixed.class);
        assertNotNull(line);
        assertEquals(true, line.invoke(server, marker));
        assertEquals(List.of(marker), server.line);
        assertNull(FlashbackReplay.line(Object.class), "an older version");
    }
}
