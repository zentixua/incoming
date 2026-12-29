package ua.zentix.incoming.net;

import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What goes ahead of a wave is many packets a tick: the line stops them when it is full, not because one of them is still being counted. */
class ChunkLineTest {
    @Test
    void whatIsBeingCountedDoesNotStopTheNextPacketAhead() {
        var channel = new EmbeddedChannel();
        ChunkLine.narrow(channel, 1000);
        ChunkLine line = ChunkLine.of(channel);
        line.begin();
        assertTrue(line.takes(), "one packet a tick, on any line");
        assertFalse(line.free(), "whole chunks go once a tick");
    }
}
