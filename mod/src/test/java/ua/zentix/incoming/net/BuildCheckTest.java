package ua.zentix.incoming.net;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A candidate and its release share version and protocol: only the build id tells them apart. */
class BuildCheckTest {
    private static final BuildCheck.Build RELEASE = new BuildCheck.Build("3.14.0", "99fb1ee1aaaa");

    @Test
    void candidateWithTheReleaseVersionDiffers() {
        assertTrue(new BuildCheck.Build("3.14.0", "537b2e603bbb").differs(RELEASE));
        assertFalse(new BuildCheck.Build("3.14.0", "99fb1ee1aaaa").differs(RELEASE));
        assertTrue(new BuildCheck.Build("3.14.1", "99fb1ee1aaaa").differs(RELEASE));
    }

    @Test
    void unknownBuildComparesByVersionOnly() {
        assertFalse(new BuildCheck.Build("3.14.0", "unknown").differs(RELEASE));
        assertTrue(new BuildCheck.Build("3.13.0", "unknown").differs(RELEASE));
        assertEquals("3.14.0", new BuildCheck.Build("3.14.0", "unknown").toString());
        assertEquals("3.14.0 (99fb1ee1aaaa)", RELEASE.toString());
    }

    @Test
    void readsBuildProperties() throws IOException {
        var props = "# comment\nversion=3.14.0\nbuild=99fb1ee1aaaa+dirty\n";
        var b = BuildCheck.Build.read(new ByteArrayInputStream(props.getBytes(StandardCharsets.ISO_8859_1)));
        assertEquals(new BuildCheck.Build("3.14.0", "99fb1ee1aaaa+dirty"), b);
    }

    /** The jar under test carries the build file written by build.gradle, with the mod version. */
    @Test
    void ownBuildIsWritten() {
        var own = BuildCheck.own();
        assertFalse(own.version().equals("unknown"), "build.properties missing from resources");
        assertTrue(own.id().equals("unknown") || own.id().matches("[0-9a-f]{12}(\\+dirty)?"), own.id());
    }

    @Test
    void helloRoundTrips() {
        ByteBuf buf = Unpooled.buffer();
        BuildCheck.Hello.CODEC.encode(buf, new BuildCheck.Hello(RELEASE));
        assertEquals(RELEASE, BuildCheck.Hello.CODEC.decode(buf).build());
        assertFalse(buf.isReadable());
    }
}
