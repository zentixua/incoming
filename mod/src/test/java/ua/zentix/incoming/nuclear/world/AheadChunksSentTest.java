package ua.zentix.incoming.nuclear.world;

import io.netty.channel.embedded.EmbeddedChannel;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** A client that says again and again that it begins anew ({@code C2S.BuildsAhead}) does not take the few chunks a tick from the others. */
class AheadChunksSentTest {
    @Test
    void beginningAnewIsAnsweredAtOnceButNotEveryTime() {
        AheadChunks.Sent first = AheadChunks.Sent.of(null, 1, 1000);
        assertSame(first, AheadChunks.Sent.of(first, 1, 1010), "nothing new was said");
        AheadChunks.Sent renderer = AheadChunks.Sent.of(first, 2, 1020);
        assertNotSame(first, renderer, "a new renderer gets its chunks at once");
        AheadChunks.Sent flood = renderer;
        int resent = 0;
        for (int tick = 0; tick < 10 * AheadChunks.ANEW; tick++) {
            AheadChunks.Sent had = flood;
            flood = AheadChunks.Sent.of(had, 3 + tick, 1021 + tick);
            if (flood != had) resent++;
        }
        assertTrue(resent <= 10, resent + " times everything again");
        // nothing is lost by the wait: what was said last is answered when its time comes
        int last = 3 + 10 * AheadChunks.ANEW;
        assertEquals(last, AheadChunks.Sent.of(flood, last, 1021 + 12 * AheadChunks.ANEW).start());
    }

    /** A player leaves and comes back: the new connection's first beginning is not the old one's, though each began once; what they were sent is gone with the old client. */
    @Test
    void aNewLoginIsANewBeginning() {
        EmbeddedChannel before = new EmbeddedChannel(), after = new EmbeddedChannel();
        assertNull(AheadChunks.beginning(before), "a client that has not said it builds ahead");
        AheadChunks.begins(before);
        AheadChunks.Sent sent = AheadChunks.Sent.of(null, AheadChunks.beginning(before), 1000);
        AheadChunks.begins(after);
        assertNotSame(sent, AheadChunks.Sent.of(sent, AheadChunks.beginning(after), 1100));
        assertSame(sent, AheadChunks.Sent.of(sent, AheadChunks.beginning(before), 1100));
    }
}
