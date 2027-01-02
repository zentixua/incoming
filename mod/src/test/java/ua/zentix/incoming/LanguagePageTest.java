package ua.zentix.incoming;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The page for other mods' authors ({@code docs/dev/engine-language.md}) shows the examples that are compiled and played ({@code stranger.ExamplesGameTests}). */
class LanguagePageTest {
    @Test
    void pageShowsThePlayedExamples() throws Exception {
        String page = Files.readString(Path.of("../docs/dev/engine-language.md"));
        for (String name : List.of("ClockBomb", "Woodworm", "Safe")) {
            String code = Files.readString(Path.of("effects/src/lab/java/stranger", name + ".java"));
            String shown = code.substring(code.indexOf("/**"));
            assertTrue(page.contains("```java\n" + shown + "```"), "the page does not show " + name + ".java as it is:\n" + shown);
        }
    }
}
