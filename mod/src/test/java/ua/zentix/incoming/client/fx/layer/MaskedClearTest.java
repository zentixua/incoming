package ua.zentix.incoming.client.fx.layer;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * No clear of some colour channels alone: NVIDIA's 595.84 then gives the empty parts of every texture the frame's colour, and each fireball stood in a white rectangle ({@code SeeThrough.uncovered}). Such a channel is
 * drawn. What runs is watched by {@code tools/gl_rubbish/run.sh game "" zeros}.
 */
class MaskedClearTest {
    private static final Pattern STEP = Pattern.compile("olorMask\\(([^;]*)\\);|(?:_clear|glClear)\\(([^;]*COLOR_BUFFER_BIT[^;]*)\\);|glClearBufferfv\\(GL\\w+\\.GL_COLOR");

    /** Clears of colour between a mask that holds back some channels, by its own words, and the next mask. */
    private static List<String> faults(String name, String text) {
        List<String> out = new ArrayList<>(); boolean some = false; Matcher m = STEP.matcher(text);
        while (m.find()) {
            if (m.group(1) != null) some = m.group(1).contains("true") && m.group(1).contains("false");
            else if (some) out.add(name + ": " + m.group());
        }
        return out;
    }

    @Test
    void noChannelIsClearedAlone() throws IOException {
        List<String> faults = new ArrayList<>(); int read = 0;
        for (String root : new String[]{"src/main/java", "effects/src", "matter/src/main/java", "fires/src/main", "explosions/src/main"}) {
            assertTrue(Files.isDirectory(Path.of(root)), root);
            try (Stream<Path> files = Files.walk(Path.of(root))) {
                for (Path p : files.filter(f -> f.toString().endsWith(".java")).toList()) { faults.addAll(faults(p.toString(), Files.readString(p))); read++; }
            }
        }
        assertTrue(read > 500, "only " + read + " files were read"); assertEquals(List.of(), faults);
    }

    @Test
    void theOldWayIsSeen() {
        assertEquals(1, faults("old", "GlStateManager._colorMask(false, false, false, true);\nGL11.glClearColor(0, 0, 0, 0);\nGL11.glClear(GL11.GL_COLOR_BUFFER_BIT);").size());
        assertEquals(0, faults("whole", "GlStateManager._colorMask(true, true, true, true);\nGL11.glClear(GL11.GL_COLOR_BUFFER_BIT);").size());
    }
}
