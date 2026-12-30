package ua.zentix.incoming.net;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.HandlerThread;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.Answers;
import org.mockito.Mockito;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Packets handled on the network's thread overtake those before them that wait for the game's. */
class PacketOrderTest {
    @Tag("regression")
    @Test
    void theLastWordOfAFlashComesAfterItsLand() {
        Set<Object> game = new HashSet<>(), network = new HashSet<>();
        PayloadRegistrar second = registrar(network, null), first = registrar(game, second);
        RegisterPayloadHandlersEvent event = Mockito.mock(RegisterPayloadHandlersEvent.class, inv -> inv.getMethod().getReturnType() == PayloadRegistrar.class ? first : Answers.RETURNS_DEFAULTS.answer(inv));
        IncomingNetwork.register(event, "1");
        assertTrue(network.contains(S2C.FlashBurnt.TYPE), "read there, put in by the game's queue");
        assertTrue(game.contains(S2C.NukeDetonation.TYPE));
        assertTrue(game.contains(S2C.FlashDone.TYPE), "said on the network's thread it was there before the burst and the land, and was lost");
        assertFalse(network.contains(S2C.FlashDone.TYPE));
    }

    private static PayloadRegistrar registrar(Set<Object> types, PayloadRegistrar network) {
        return Mockito.mock(PayloadRegistrar.class, inv -> {
            if (inv.getMethod().getName().equals("executesOn")) return inv.getArgument(0) == HandlerThread.NETWORK ? network : inv.getMock();
            if (inv.getMethod().getName().startsWith("play")) types.add(inv.getArgument(0));
            return inv.getMethod().getReturnType() == PayloadRegistrar.class ? inv.getMock() : null;
        });
    }
}
